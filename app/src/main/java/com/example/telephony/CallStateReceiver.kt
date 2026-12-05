package com.example.telephony

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import android.util.Log
import com.example.OceanSurferApp
import com.example.ai.ReceptionistResult
import com.example.answering.AnsweringMachineConfig
import com.example.answering.AnsweringMachineStore
import com.example.data.AppRepository
import com.example.data.local.AppDatabase
import com.example.data.local.CallEntity
import com.example.data.local.FaqEntity
import com.example.data.local.ProductEntity
import com.example.integrations.IntegrationPrefsStore
import com.example.integrations.SupabaseCallSyncWorker
import com.example.integrations.SupabaseClient
import com.example.integrations.SupabaseConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class CallStateReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

    val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
    @Suppress("DEPRECATION")
    val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
      ?: intent.getStringExtra("android.intent.extra.PHONE_NUMBER")
      ?: ""
    val extraCallerName = intent.getStringExtra(EXTRA_CALLER_NAME)
    val extraTranscript = intent.getStringExtra(EXTRA_CALL_TRANSCRIPT)
    val extraAudioBytes = intent.getByteArrayExtra(EXTRA_AUDIO_BYTES)

    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        processPhoneStateChange(
          context = context,
          state = state,
          incomingNumber = incomingNumber,
          callerNameOverride = extraCallerName,
          transcriptOverride = extraTranscript,
          audioBytesOverride = extraAudioBytes
        )
      } catch (e: Exception) {
        Log.e(TAG, "Error processing incoming call broadcast", e)
      } finally {
        pendingResult.finish()
      }
    }
  }

  companion object {
    private const val TAG = "CallStateReceiver"
    private const val PREFS_CALL_TRACKER = "ocean_surfer_call_tracker"
    private const val KEY_ACTIVE_NUMBER = "active_number"
    private const val KEY_ACTIVE_NAME = "active_name"
    private const val KEY_RING_TIME = "ring_time_ms"
    private const val KEY_OFFHOOK_TIME = "offhook_time_ms"
    private const val KEY_WAS_RINGING = "was_ringing"

    const val EXTRA_CALLER_NAME = "extra_caller_name"
    const val EXTRA_CALL_TRANSCRIPT = "extra_call_transcript"
    const val EXTRA_AUDIO_BYTES = "extra_audio_bytes"

    suspend fun processPhoneStateChange(
      context: Context,
      state: String,
      incomingNumber: String,
      callerNameOverride: String? = null,
      transcriptOverride: String? = null,
      audioBytesOverride: ByteArray? = null,
      geminiSummarizer: (suspend (
        ctx: Context,
        callerName: String,
        callerNumber: String,
        questionOrTranscript: String,
        products: List<ProductEntity>,
        faqs: List<FaqEntity>
      ) -> ReceptionistResult)? = null,
      supabaseSaver: suspend (SupabaseConfig, CallEntity) -> Result<Unit> = { cfg, call ->
        SupabaseClient.syncCallRecord(cfg, call)
      }
    ): CallEntity? {
      val prefs = context.getSharedPreferences(PREFS_CALL_TRACKER, Context.MODE_PRIVATE)
      val app = context.applicationContext as? OceanSurferApp
      val database = app?.database ?: AppDatabase.getDatabase(context)
      val repository = AppRepository(database)

      when (state) {
        TelephonyManager.EXTRA_STATE_RINGING -> {
          val resolvedNumber = incomingNumber.ifBlank {
            prefs.getString(KEY_ACTIVE_NUMBER, null) ?: "Unknown Caller"
          }
          val resolvedName = callerNameOverride?.takeIf { it.isNotBlank() } ?: "Cell Phone Caller"
          val now = System.currentTimeMillis()

          val tracking = prefs.getBoolean(KEY_WAS_RINGING, false)
          val editor = prefs.edit()
          if (!tracking) {
            editor.putLong(KEY_RING_TIME, now)
              .putLong(KEY_OFFHOOK_TIME, 0L)
              .putBoolean(KEY_WAS_RINGING, true)
          }
          if (!tracking || incomingNumber.isNotBlank()) editor.putString(KEY_ACTIVE_NUMBER, resolvedNumber)
          if (!tracking || !callerNameOverride.isNullOrBlank()) editor.putString(KEY_ACTIVE_NAME, resolvedName)
          if (!transcriptOverride.isNullOrBlank()) editor.putString("pending_transcript", transcriptOverride)
          editor.commit()
          return null
        }

        TelephonyManager.EXTRA_STATE_OFFHOOK -> {
          if (prefs.getBoolean(KEY_WAS_RINGING, false)) {
            prefs.edit()
              .putLong(KEY_OFFHOOK_TIME, System.currentTimeMillis())
              .commit()
          }
          return null
        }

        TelephonyManager.EXTRA_STATE_IDLE -> {
          val wasRinging = prefs.getBoolean(KEY_WAS_RINGING, false)
          val activeNumber = prefs.getString(KEY_ACTIVE_NUMBER, null)
          val activeName = prefs.getString(KEY_ACTIVE_NAME, "Cell Phone Caller") ?: "Cell Phone Caller"
          val offhookMs = prefs.getLong(KEY_OFFHOOK_TIME, 0L)
          val ringMs = prefs.getLong(KEY_RING_TIME, 0L)

          val pendingTranscript = prefs.getString("pending_transcript", null)
          prefs.edit()
            .remove("pending_transcript")
            .remove(KEY_ACTIVE_NUMBER)
            .remove(KEY_ACTIVE_NAME)
            .remove(KEY_WAS_RINGING)
            .remove(KEY_OFFHOOK_TIME)
            .commit()

          if (!wasRinging || activeNumber.isNullOrBlank()) return null

          val endMs = System.currentTimeMillis()
          val wasAnsweredByHuman = offhookMs > 0L
          val durationSec = if (wasAnsweredByHuman) {
            ((endMs - offhookMs) / 1000L).toInt().coerceAtLeast(1)
          } else {
            ((endMs - ringMs) / 1000L).toInt().coerceAtLeast(0)
          }

          val completedNotes = transcriptOverride?.takeIf { it.isNotBlank() } ?: pendingTranscript
          val amConfig = AnsweringMachineStore.loadConfig(context)
          val answeredByMachine = !wasAnsweredByHuman && amConfig.shouldAnswerCallNow()

          return summarizeWithPipelineAndSaveToSupabase(
            context = context,
            repository = repository,
            callerName = activeName,
            callerNumber = activeNumber,
            rawTranscript = completedNotes,
            audioBytes = audioBytesOverride,
            durationSeconds = durationSec,
            answeredByMachine = answeredByMachine,
            answeringConfig = amConfig,
            customSummarizer = geminiSummarizer,
            supabaseSaver = supabaseSaver
          )
        }

        else -> return null
      }
    }

    private suspend fun summarizeWithPipelineAndSaveToSupabase(
      context: Context,
      repository: AppRepository,
      callerName: String,
      callerNumber: String,
      rawTranscript: String?,
      audioBytes: ByteArray?,
      durationSeconds: Int,
      answeredByMachine: Boolean = false,
      answeringConfig: AnsweringMachineConfig = AnsweringMachineConfig(),
      customSummarizer: (suspend (
        ctx: Context,
        callerName: String,
        callerNumber: String,
        questionOrTranscript: String,
        products: List<ProductEntity>,
        faqs: List<FaqEntity>
      ) -> ReceptionistResult)?,
      supabaseSaver: suspend (SupabaseConfig, CallEntity) -> Result<Unit>
    ): CallEntity {
      val products = repository.getProductsSnapshot()
      val faqs = repository.getFaqsSnapshot()
      val returningCtx = repository.findReturningCallerContext(callerNumber)
      val resolvedCallerName = if ((callerName == "Cell Phone Caller" || callerName.isBlank()) && !returningCtx.matchedName.isNullOrBlank()) {
        returningCtx.matchedName
      } else {
        callerName
      }
      val escalationConfig = IntegrationPrefsStore.loadEscalationConfig(context)
      val phonesConfig = IntegrationPrefsStore.loadBusinessPhonesConfig(context)
      val activeLineId = phonesConfig.activeDeviceLine.id
      val activeLineDisplay = phonesConfig.activeLineDisplay()

      val aiResult: ReceptionistResult
      val finalQuestionOrTranscript: String
      val sourceTag: String

      if (customSummarizer != null) {
        val fallbackNotes = rawTranscript?.takeIf { it.isNotBlank() }
          ?: "Completed incoming call with $callerNumber (duration ${durationSeconds}s). Generate final post-call AI summary."
        val promptInput = if (returningCtx.isVipOrReturning) {
          "${returningCtx.toPromptContext()}\nCaller Message: $fallbackNotes"
        } else {
          fallbackNotes
        }
        aiResult = customSummarizer(
          context,
          resolvedCallerName,
          callerNumber,
          promptInput,
          products,
          faqs
        )
        finalQuestionOrTranscript = fallbackNotes
        sourceTag = "Custom AI Summarizer"
      } else {
        val pipelineOut = CallInterceptionPipeline.execute(
          context = context,
          input = InterceptedCallInput(
            callerNumber = callerNumber,
            callerName = resolvedCallerName,
            durationSeconds = durationSeconds,
            receivingLineId = activeLineId,
            receivingLineLabel = activeLineDisplay,
            transcriptOverride = rawTranscript,
            audioBytes = audioBytes
          ),
          products = products,
          faqs = faqs,
          returningCallerPromptContext = if (returningCtx.isVipOrReturning) returningCtx.toPromptContext() else ""
        )
        aiResult = pipelineOut.receptionistResult
        finalQuestionOrTranscript = pipelineOut.transcription.transcript
        sourceTag = "${pipelineOut.transcription.source.label} -> ${pipelineOut.trace.aiEngineUsed}"
      }

      val shouldEscalate = aiResult.requiresImmediateEscalation ||
        (escalationConfig.escalateOnHighUrgency && aiResult.urgency == "HIGH")
      val alertMinutes = if (shouldEscalate) 3 else 5
      val now = System.currentTimeMillis()
      val deadline = now + (alertMinutes * 60_000L)

      val machineTag = if (answeredByMachine) {
        "\n[Answering Machine • Missed Call Answered After ${answeringConfig.ringCountBeforeAnswer} Rings]"
      } else {
        ""
      }
      val resolvedTopic = if (answeredByMachine && (aiResult.topic == "GENERAL" || aiResult.topic == "PRODUCT_INQUIRY")) {
        "VOICEMAIL"
      } else {
        aiResult.topic
      }

      val unsavedCall = CallEntity(
        callerNumber = callerNumber,
        callerName = resolvedCallerName,
        timestamp = now,
        durationSeconds = durationSeconds,
        status = if (shouldEscalate) "ESCALATED" else "PENDING_REVIEW",
        urgency = aiResult.urgency,
        topic = resolvedTopic,
        summary = aiResult.summary,
        transcription = "Real Cell Call ($activeLineDisplay)\nPipeline: $sourceTag\nNotes: $finalQuestionOrTranscript\nAI Summary: ${aiResult.summary}\n[Line: $activeLineId]$machineTag",
        customerQuestion = finalQuestionOrTranscript,
        aiResponse = aiResult.responseText,
        escalationAlertMinutes = alertMinutes,
        escalationDeadline = deadline,
        isEscalated = shouldEscalate,
        escalatedAt = if (shouldEscalate) now else 0L,
        escalationNotes = if (shouldEscalate) {
          aiResult.escalationReason.ifBlank { "AI flagged real call on $activeLineDisplay for escalation." }
        } else "",
        receivingLine = activeLineId
      )

      // Step 2: Save the Gemini-summarized call to Supabase BEFORE/WITH local persistence
      val supabaseConfig = IntegrationPrefsStore.loadSupabaseConfig(context)
      val supabaseResult = supabaseSaver(supabaseConfig, unsavedCall)
      val syncNote = if (supabaseResult.isSuccess) {
        "Synced to Supabase public.calls"
      } else {
        "Queued locally (Supabase sync note: ${supabaseResult.exceptionOrNull()?.localizedMessage ?: "offline"})"
      }

      val persistedEntity = unsavedCall.copy(
        transcription = "${unsavedCall.transcription}\n[$syncNote]",
        supabaseSynced = supabaseResult.isSuccess
      )

      // Step 3: Persist locally in Room so Dashboard updates immediately
      val insertedId = repository.insertCall(persistedEntity)
      val savedCall = persistedEntity.copy(id = insertedId)

      if (!supabaseResult.isSuccess && supabaseConfig.autoSyncCalls) {
        SupabaseCallSyncWorker.enqueueImmediateSync(context)
      }

      if (shouldEscalate && escalationConfig.isEnabled) {
        val sendNotification = escalationConfig.alertChannel != com.example.integrations.EscalationAlertChannel.EMAIL
        repository.escalateCallNow(
          context = context,
          call = savedCall,
          reason = savedCall.escalationNotes,
          targetEmail = escalationConfig.targetEmail,
          sendNotification = sendNotification,
          webhookUrl = escalationConfig.webhookUrl,
          isManualEscalation = false
        )
      } else if (escalationConfig.isEnabled && escalationConfig.alertChannel != com.example.integrations.EscalationAlertChannel.EMAIL) {
        // Real incoming call alert notification respecting CallNotificationSettings policy
        CallEscalationManager.triggerEscalationAlert(
          context = context,
          call = savedCall,
          urgencyReason = "Real call received on $activeLineDisplay (${durationSeconds}s)",
          targetEmail = escalationConfig.targetEmail,
          isManualEscalation = false
        )
      }

      return savedCall
    }
  }
}
