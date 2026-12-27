package com.example

import android.content.Context
import android.telephony.TelephonyManager
import androidx.test.core.app.ApplicationProvider
import com.example.ai.ReceptionistResult
import com.example.telephony.CallStateReceiver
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
class CallStateReceiverTest {

  @Test
  fun incomingCallSummarizesAndRemainsLocalInReviewBuild() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val executionOrder = mutableListOf<String>()
    var savedSummaryInSupabase = ""

    suspend fun event(state: String) = CallStateReceiver.processPhoneStateChange(
      context = context,
      state = state,
      incomingNumber = "+1 (808) 555-7744",
      callerNameOverride = "Koa Martinez",
      transcriptOverride = "Urgent VIP: Looking for Big Kahuna $3,997 multi-agent setup ASAP.",
      geminiSummarizer = { _, callerName, _, _, _, _ ->
        executionOrder.add("gemini_flash_summarize")
        ReceptionistResult(
          responseText = "Aloha $callerName! Flagged for VIP onboarding.",
          summary = "Topic: Big Kahuna VIP | Action Items: Call $callerName back ASAP | Sentiment: Positive (High Intent)",
          urgency = "URGENT_VIP",
          topic = "ENTERPRISE_AI",
          requiresImmediateEscalation = true,
          escalationReason = "Gemini Flash detected VIP enterprise request."
        )
      },
      supabaseSaver = { _, call ->
        executionOrder.add("supabase_save")
        savedSummaryInSupabase = call.summary
        Result.success(Unit)
      }
    )

    assertEquals(null, event(TelephonyManager.EXTRA_STATE_RINGING))
    assertEquals(null, event(TelephonyManager.EXTRA_STATE_RINGING))
    assertEquals(null, event(TelephonyManager.EXTRA_STATE_OFFHOOK))
    val resultCall = event(TelephonyManager.EXTRA_STATE_IDLE)
    assertEquals(null, event(TelephonyManager.EXTRA_STATE_IDLE))
    assertNotNull(resultCall)
    assertEquals(listOf("gemini_flash_summarize"), executionOrder)
    assertTrue(savedSummaryInSupabase.isEmpty())
    assertTrue(resultCall!!.summary.contains("Topic: Big Kahuna VIP"))
    assertEquals("ESCALATED", resultCall!!.status)
    assertTrue(resultCall.isEscalated)
    assertEquals("+1 (808) 555-7744", resultCall.callerNumber)
  }

  @Test
  fun incomingCallOnPhone2TagsCallAndTranscriptionWithPhone2Line() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    com.example.integrations.IntegrationPrefsStore.saveBusinessPhonesConfig(
      context,
      com.example.integrations.BusinessPhonesConfig(
        activeDeviceLine = com.example.integrations.BusinessLineId.PHONE_2,
        phone1Label = "Front Desk",
        phone2Label = "Owner Mobile"
      )
    )

    var syncedTranscription = ""
    suspend fun event(state: String) = CallStateReceiver.processPhoneStateChange(
      context = context,
      state = state,
      incomingNumber = "+1 (808) 555-8822",
      callerNameOverride = "Lani Real",
      transcriptOverride = "Real call received on second business phone.",
      geminiSummarizer = { _, callerName, _, _, _, _ ->
        ReceptionistResult(
          responseText = "Aloha $callerName!",
          summary = "Topic: General Inquiry | Action Items: Follow up | Sentiment: Positive",
          urgency = "MEDIUM",
          topic = "GENERAL",
          requiresImmediateEscalation = false,
          escalationReason = ""
        )
      },
      supabaseSaver = { _, call ->
        syncedTranscription = call.transcription
        Result.success(Unit)
      }
    )

    event(TelephonyManager.EXTRA_STATE_RINGING)
    event(TelephonyManager.EXTRA_STATE_OFFHOOK)
    val saved = event(TelephonyManager.EXTRA_STATE_IDLE)

    assertNotNull(saved)
    assertEquals("PHONE_2", saved!!.receivingLine)
    assertTrue(saved.transcription.contains("[Line: PHONE_2]"))
    assertTrue(syncedTranscription.isEmpty())
    assertTrue(saved.transcription.contains("Owner Mobile"))
  }
}
