package com.example

import android.content.Context
import android.telephony.TelephonyManager
import androidx.test.core.app.ApplicationProvider
import com.example.ai.ReceptionistResult
import com.example.data.local.AppDatabase
import com.example.integrations.ChatGptConfig
import com.example.integrations.IntegrationPrefsStore
import com.example.telephony.CallInterceptionPipeline
import com.example.telephony.CallStateReceiver
import com.example.telephony.CallTranscriptionService
import com.example.telephony.InterceptedCallInput
import com.example.telephony.TranscriptionSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CallInterceptionPipelineTest {

  @Test
  fun transcriptionService_forwardsAudioToWhisperWhenOpenAiKeyEnabled() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    var capturedApiKey = ""
    var capturedBytesSize = 0

    val result = CallTranscriptionService.transcribeIncomingCall(
      context = context,
      input = InterceptedCallInput(
        callerNumber = "+1 (808) 555-2048",
        callerName = "Keoni",
        durationSeconds = 22,
        receivingLineId = "PHONE_1",
        receivingLineLabel = "Phone 1 • Main",
        audioBytes = byteArrayOf(1, 2, 3, 4, 5)
      ),
      chatGptConfig = ChatGptConfig(apiKey = "sk-test-whisper-key", isEnabled = true),
      whisperTranscriber = { apiKey, bytes, _, _ ->
        capturedApiKey = apiKey
        capturedBytesSize = bytes.size
        Result.success("Hi, I want to book the Wave Starter 497 sprint right away.")
      }
    )

    assertEquals("sk-test-whisper-key", capturedApiKey)
    assertEquals(5, capturedBytesSize)
    assertEquals(TranscriptionSource.WHISPER_API, result.source)
    assertTrue(result.isVerbatimSpeech)
    assertTrue(result.transcript.contains("Wave Starter"))
  }

  @Test
  fun transcriptionService_fallsBackToLiveSpeechAndMetadataAppropriately() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()

    val speechResult = CallTranscriptionService.transcribeIncomingCall(
      context = context,
      input = InterceptedCallInput(
        callerNumber = "+1 (808) 555-3300",
        callerName = "Moana",
        durationSeconds = 18,
        receivingLineId = "PHONE_1",
        receivingLineLabel = "Phone 1",
        transcriptOverride = "Can you send me the Calendly booking link?"
      ),
      chatGptConfig = ChatGptConfig(apiKey = "", isEnabled = false)
    )
    assertEquals(TranscriptionSource.LIVE_SPEECH_RECOGNIZER, speechResult.source)
    assertEquals("Can you send me the Calendly booking link?", speechResult.transcript)

    val metadataResult = CallTranscriptionService.transcribeIncomingCall(
      context = context,
      input = InterceptedCallInput(
        callerNumber = "+1 (808) 555-9911",
        callerName = "Kai Guest",
        durationSeconds = 12,
        receivingLineId = "PHONE_2",
        receivingLineLabel = "Phone 2"
      ),
      chatGptConfig = ChatGptConfig(apiKey = "", isEnabled = false)
    )
    assertEquals(TranscriptionSource.CALL_METADATA_FALLBACK, metadataResult.source)
    assertTrue(metadataResult.transcript.contains("Phone 2"))
  }

  @Test
  fun pipelineExecute_routesWhisperTranscriptToChatGptAndProducesOnBrandTrace() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    var aiPromptReceived = ""

    val output = CallInterceptionPipeline.execute(
      context = context,
      input = InterceptedCallInput(
        callerNumber = "+1 (808) 555-4455",
        callerName = "Nalu",
        durationSeconds = 35,
        receivingLineId = "PHONE_1",
        receivingLineLabel = "Phone 1 • Front Desk",
        audioBytes = byteArrayOf(10, 20, 30)
      ),
      products = AppDatabase.initialProducts,
      faqs = AppDatabase.initialFaqs,
      returningCallerPromptContext = "[Returning VIP Caller: 2 past calls]",
      chatGptConfig = ChatGptConfig(apiKey = "sk-test-chatgpt", model = "gpt-4o", isEnabled = true),
      whisperTranscriber = { _, _, _, _ ->
        Result.success("We need Big Kahuna multi-agent transformation ASAP!")
      },
      aiResponder = { callerName, _, question, _, _, _, _ ->
        aiPromptReceived = question
        ReceptionistResult(
          responseText = "Aloha $callerName! Stoked to help with Big Kahuna™.",
          summary = "Topic: Big Kahuna VIP | Action Items: Immediate VIP callback | Sentiment: Excited VIP",
          urgency = "URGENT_VIP",
          topic = "ENTERPRISE_AI",
          requiresImmediateEscalation = true,
          escalationReason = "VIP enterprise inquiry detected."
        )
      }
    )

    assertEquals(TranscriptionSource.WHISPER_API, output.transcription.source)
    assertTrue(aiPromptReceived.contains("[Returning VIP Caller"))
    assertTrue(aiPromptReceived.contains("Big Kahuna"))
    assertEquals("ENTERPRISE_AI", output.trace.detectedIntent)
    assertEquals("ChatGPT (gpt-4o)", output.trace.aiEngineUsed)
    assertTrue(output.trace.escalated)
  }

  @Test
  fun callStateReceiver_defaultFlowUsesPipelineAndPersistsResult() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IntegrationPrefsStore.saveChatGptConfig(context, ChatGptConfig(apiKey = "", isEnabled = false))

    suspend fun send(state: String) = CallStateReceiver.processPhoneStateChange(
      context = context,
      state = state,
      incomingNumber = "+1 (808) 555-8080",
      callerNameOverride = "Hana",
      transcriptOverride = "I want to buy Wave Starter for $497 via Stripe",
      supabaseSaver = { _, _ -> Result.success(Unit) }
    )

    send(TelephonyManager.EXTRA_STATE_RINGING)
    send(TelephonyManager.EXTRA_STATE_OFFHOOK)
    val saved = send(TelephonyManager.EXTRA_STATE_IDLE)

    assertNotNull(saved)
    assertEquals("PURCHASE_INTENT", saved!!.topic)
    assertTrue(saved.transcription.contains("Android SpeechRecognizer"))
    assertTrue(saved.aiResponse.contains("497") || saved.aiResponse.contains("Wave Starter"))
  }
}
