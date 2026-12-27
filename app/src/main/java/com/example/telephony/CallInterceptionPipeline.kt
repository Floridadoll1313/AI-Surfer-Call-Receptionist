package com.example.telephony

import android.content.Context
import com.example.ai.OpenAiClient
import com.example.ai.ReceptionistResult
import com.example.ai.SurferAiReceptionist
import com.example.data.local.FaqEntity
import com.example.data.local.ProductEntity
import com.example.integrations.ChatGptConfig
import com.example.integrations.IntegrationPrefsStore

enum class TranscriptionSource(val label: String) {
  WHISPER_API("OpenAI Whisper API"),
  LIVE_SPEECH_RECOGNIZER("Android SpeechRecognizer"),
  CALL_METADATA_FALLBACK("Call State Metadata")
}

data class InterceptedCallInput(
  val callerNumber: String,
  val callerName: String,
  val durationSeconds: Int,
  val receivingLineId: String,
  val receivingLineLabel: String,
  val transcriptOverride: String? = null,
  val audioBytes: ByteArray? = null,
  val audioFileName: String = "incoming_call.m4a",
  val audioMimeType: String = "audio/mp4"
)

data class CallTranscriptionResult(
  val transcript: String,
  val source: TranscriptionSource,
  val isVerbatimSpeech: Boolean,
  val detailNote: String
)

data class CallPipelineTrace(
  val callerNumber: String,
  val callerName: String,
  val transcriptionSource: TranscriptionSource,
  val detectedIntent: String,
  val urgency: String,
  val aiEngineUsed: String,
  val escalated: Boolean,
  val timestampMillis: Long = System.currentTimeMillis()
)

data class PipelineExecutionOutput(
  val transcription: CallTranscriptionResult,
  val receptionistResult: ReceptionistResult,
  val trace: CallPipelineTrace
)

data class PipelineStageDescriptor(
  val stepNumber: Int,
  val title: String,
  val detail: String,
  val isActive: Boolean
)

object CallTranscriptionService {

  suspend fun transcribeIncomingCall(
    context: Context,
    input: InterceptedCallInput,
    chatGptConfig: ChatGptConfig = IntegrationPrefsStore.loadChatGptConfig(context),
    whisperTranscriber: suspend (
      apiKey: String,
      audioBytes: ByteArray,
      fileName: String,
      mimeType: String
    ) -> Result<String> = { apiKey, bytes, fileName, mimeType ->
      OpenAiClient.transcribeAudioBytes(
        apiKey = apiKey,
        audioBytes = bytes,
        fileName = fileName,
        mimeType = mimeType
      )
    }
  ): CallTranscriptionResult {
    val openAiKey = OpenAiClient.resolveEffectiveApiKey(
      overrideKey = chatGptConfig.apiKey,
      useOpenAi = chatGptConfig.isEnabled
    )

    // Priority 1: Forward captured call/voicemail audio to OpenAI Whisper transcription API
    val audio = input.audioBytes
    if (audio != null && audio.isNotEmpty() && !openAiKey.isNullOrBlank()) {
      val whisperResult = whisperTranscriber(openAiKey, audio, input.audioFileName, input.audioMimeType)
      val transcribed = whisperResult.getOrNull()?.trim().orEmpty()
      if (transcribed.isNotBlank()) {
        return CallTranscriptionResult(
          transcript = transcribed,
          source = TranscriptionSource.WHISPER_API,
          isVerbatimSpeech = true,
          detailNote = "Transcribed via OpenAI Whisper (whisper-1)"
        )
      }
    }

    // Priority 2: Use captured live SpeechRecognizer transcript / voicemail text if present
    val directTranscript = input.transcriptOverride?.trim().orEmpty()
    if (directTranscript.isNotBlank()) {
      return CallTranscriptionResult(
        transcript = directTranscript,
        source = TranscriptionSource.LIVE_SPEECH_RECOGNIZER,
        isVerbatimSpeech = true,
        detailNote = "Captured live speech transcript"
      )
    }

    // Priority 3: Carrier call-state metadata context (when OS blocks direct downlink audio)
    val metadataTranscript =
      "Completed incoming call with ${input.callerNumber} on ${input.receivingLineLabel} " +
        "(duration ${input.durationSeconds}s). Generate professional Ocean Tide Drop AI Surfer follow-up."
    return CallTranscriptionResult(
      transcript = metadataTranscript,
      source = TranscriptionSource.CALL_METADATA_FALLBACK,
      isVerbatimSpeech = false,
      detailNote = "Generated from carrier call-state metadata"
    )
  }
}

object CallInterceptionPipeline {

  suspend fun execute(
    context: Context,
    input: InterceptedCallInput,
    products: List<ProductEntity>,
    faqs: List<FaqEntity>,
    returningCallerPromptContext: String = "",
    chatGptConfig: ChatGptConfig = IntegrationPrefsStore.loadChatGptConfig(context),
    whisperTranscriber: suspend (
      apiKey: String,
      audioBytes: ByteArray,
      fileName: String,
      mimeType: String
    ) -> Result<String> = { apiKey, bytes, fileName, mimeType ->
      OpenAiClient.transcribeAudioBytes(
        apiKey = apiKey,
        audioBytes = bytes,
        fileName = fileName,
        mimeType = mimeType
      )
    },
    aiResponder: suspend (
      callerName: String,
      callerNumber: String,
      question: String,
      products: List<ProductEntity>,
      faqs: List<FaqEntity>,
      config: ChatGptConfig,
      returningContext: String
    ) -> ReceptionistResult = { name, number, q, prods, faqList, cfg, retCtx ->
      SurferAiReceptionist.respondToCall(
        callerName = name,
        callerNumber = number,
        callerQuestion = q,
        products = prods,
        faqs = faqList,
        config = cfg,
        returningContext = retCtx
      )
    }
  ): PipelineExecutionOutput {
    // Stage 2: Forward call audio or live speech to transcription service
    val transcription = CallTranscriptionService.transcribeIncomingCall(
      context = context,
      input = input,
      chatGptConfig = chatGptConfig,
      whisperTranscriber = whisperTranscriber
    )

    // Stage 3: Enrich with returning VIP history and classify caller intent + craft on-brand ChatGPT response
    val promptQuery = if (returningCallerPromptContext.isNotBlank()) {
      "$returningCallerPromptContext\nCaller Message: ${transcription.transcript}"
    } else {
      transcription.transcript
    }

    val result = aiResponder(
      input.callerName,
      input.callerNumber,
      promptQuery,
      products,
      faqs,
      chatGptConfig,
      returningCallerPromptContext
    )

    val effectiveOpenAiKey = OpenAiClient.resolveEffectiveApiKey(
      overrideKey = chatGptConfig.apiKey,
      useOpenAi = chatGptConfig.isEnabled
    )
    val engineLabel = if (!effectiveOpenAiKey.isNullOrBlank()) {
      "ChatGPT (${chatGptConfig.model})"
    } else {
      "Gemini / Surfer Intent Engine"
    }

    val trace = CallPipelineTrace(
      callerNumber = input.callerNumber,
      callerName = input.callerName,
      transcriptionSource = transcription.source,
      detectedIntent = result.topic,
      urgency = result.urgency,
      aiEngineUsed = engineLabel,
      escalated = result.requiresImmediateEscalation
    )

    return PipelineExecutionOutput(
      transcription = transcription,
      receptionistResult = result,
      trace = trace
    )
  }

  fun buildStageDescriptors(context: Context): List<PipelineStageDescriptor> {
    val chatGptConfig = IntegrationPrefsStore.loadChatGptConfig(context)
    val effectiveKey = OpenAiClient.resolveEffectiveApiKey(
      overrideKey = chatGptConfig.apiKey,
      useOpenAi = chatGptConfig.isEnabled
    )
    val openAiReady = !effectiveKey.isNullOrBlank()
    return listOf(
      PipelineStageDescriptor(
        stepNumber = 1,
        title = "1. Call Interception",
        detail = "CallStateReceiver captures RINGING -> OFFHOOK -> IDLE events, active business line (Phone 1/2), and returning VIP caller history.",
        isActive = true
      ),
      PipelineStageDescriptor(
        stepNumber = 2,
        title = "2. Transcription Service",
        detail = if (openAiReady) {
          "Forwards captured call audio to OpenAI Whisper (whisper-1) with live Android SpeechRecognizer fallback."
        } else {
          "Uses live Android SpeechRecognizer / call notes (add OpenAI key to unlock Whisper audio transcription)."
        },
        isActive = true
      ),
      PipelineStageDescriptor(
        stepNumber = 3,
        title = "3. Intent & ChatGPT Response",
        detail = if (openAiReady) {
          "ChatGPT (${chatGptConfig.model}) classifies caller intent against catalog & FAQs to craft Kai's stoked, on-brand reply + action items."
        } else {
          "Fallback Gemini / Surfer Intent Engine active until ChatGPT API key is enabled."
        },
        isActive = openAiReady
      ),
      PipelineStageDescriptor(
        stepNumber = 4,
        title = "4. Persist, Sync & Escalate",
        detail = "Logs transcript + ChatGPT reply to Room & Supabase, then triggers priority alerts & email/webhooks if urgent.",
        isActive = true
      )
    )
  }
}
