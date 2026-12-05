package com.example

import android.content.Context
import android.telephony.TelephonyManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.ai.ReceptionistResult
import com.example.answering.AnsweringMachineConfig
import com.example.answering.AnsweringMachineMode
import com.example.answering.AnsweringMachineStore
import com.example.answering.GreetingPreset
import com.example.data.local.CallEntity
import com.example.telephony.CallStateReceiver
import com.example.ui.components.AnsweringMachineDialog
import com.example.ui.components.AnsweringMachineQuickCard
import com.example.ui.components.isVoicemailCall
import com.example.ui.theme.OceanPalette
import com.example.ui.theme.ThemeProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnsweringMachineTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var context: Context

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    AnsweringMachineStore.saveConfig(context, AnsweringMachineConfig())
  }

  @Test
  fun answeringMachineConfigAndStore_persistSettingsAndEvaluateAfterHours() {
    val afterHoursCfg = AnsweringMachineConfig(
      isEnabled = true,
      mode = AnsweringMachineMode.AFTER_HOURS_ONLY,
      ringCountBeforeAnswer = 5,
      activePreset = GreetingPreset.AFTER_HOURS,
      afterHoursStartHour = 18,
      afterHoursEndHour = 9
    )
    assertEquals(25, afterHoursCfg.ringDelaySeconds())
    assertTrue(afterHoursCfg.shouldAnswerCallNow(hourOfDay = 21))
    assertTrue(afterHoursCfg.shouldAnswerCallNow(hourOfDay = 6))
    assertFalse(afterHoursCfg.shouldAnswerCallNow(hourOfDay = 13))

    val customCfg = afterHoursCfg.copy(
      mode = AnsweringMachineMode.AI_SCREEN_AND_TAKE_MESSAGE,
      activePreset = GreetingPreset.CUSTOM,
      customGreetingScript = "Aloha! Leave a voicemail after the beep.",
      customGreetingAudioUri = "content://audio/greeting.m4a",
      customGreetingAudioName = "greeting.m4a",
      maxMessageSeconds = 120,
      playBeepTone = false
    )
    AnsweringMachineStore.saveConfig(context, customCfg)
    val loaded = AnsweringMachineStore.loadConfig(context)
    assertEquals(AnsweringMachineMode.AI_SCREEN_AND_TAKE_MESSAGE, loaded.mode)
    assertEquals(5, loaded.ringCountBeforeAnswer)
    assertEquals("Aloha! Leave a voicemail after the beep.", loaded.effectiveGreetingText())
    assertEquals("greeting.m4a", loaded.customGreetingAudioName)
    assertEquals(120, loaded.maxMessageSeconds)
    assertFalse(loaded.playBeepTone)
  }

  @Test
  fun callStateReceiver_missedCallTriggersAnsweringMachineVoicemailTag() = runBlocking {
    AnsweringMachineStore.saveConfig(
      context,
      AnsweringMachineConfig(
        isEnabled = true,
        mode = AnsweringMachineMode.AI_SCREEN_AND_TAKE_MESSAGE,
        ringCountBeforeAnswer = 3
      )
    )

    suspend fun send(state: String) = CallStateReceiver.processPhoneStateChange(
      context = context,
      state = state,
      incomingNumber = "+1 (843) 870-4590",
      callerNameOverride = "Kalani Missed",
      transcriptOverride = "Hey please call me back about Wave Starter.",
      geminiSummarizer = { _, name, _, _, _, _ ->
        ReceptionistResult(
          responseText = "Aloha $name, Kai logged your missed-call message.",
          summary = "Topic: Missed Call Voicemail | Action Items: Call $name back | Sentiment: Positive",
          urgency = "MEDIUM",
          topic = "GENERAL",
          requiresImmediateEscalation = false
        )
      },
      supabaseSaver = { _, _ -> Result.success(Unit) }
    )

    // RINGING -> IDLE directly (no OFFHOOK) = missed call answered by Answering Machine
    send(TelephonyManager.EXTRA_STATE_RINGING)
    val saved = send(TelephonyManager.EXTRA_STATE_IDLE)

    assertNotNull(saved)
    assertEquals("VOICEMAIL", saved!!.topic)
    assertTrue(saved.transcription.contains("[Answering Machine • Missed Call Answered After 3 Rings]"))
    assertTrue(isVoicemailCall(saved))
  }

  @Test
  fun answeringMachineQuickCard_rendersUnreadBadgeAndOpensStudio() {
    val voicemail = CallEntity(
      id = 901L,
      callerNumber = "+1 (843) 217-7075",
      callerName = "Makena Wave",
      timestamp = 1_700_000_000_000L,
      durationSeconds = 28,
      status = "PENDING_REVIEW",
      urgency = "HIGH",
      topic = "VOICEMAIL",
      summary = "Voicemail (28s) • Wants Big Kahuna demo",
      transcription = "[Answering Machine Voicemail]",
      customerQuestion = "Please call me about Big Kahuna AI.",
      aiResponse = "Aloha Makena! Kai queued your Big Kahuna request."
    )

    var openedStudio = false

    composeTestRule.setContent {
      ThemeProvider(palette = OceanPalette.DEEP_SEA, animateTransitions = false) {
        AnsweringMachineQuickCard(
          config = AnsweringMachineConfig(isEnabled = true, ringCountBeforeAnswer = 4),
          voicemailCalls = listOf(voicemail),
          onToggleEnabled = {},
          onOpenStudio = { openedStudio = true }
        )
      }
    }

    composeTestRule.onNodeWithTag("answering_machine_quick_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("answering_machine_unread_badge").assertIsDisplayed()
    composeTestRule.onNodeWithTag("open_answering_machine_button").performClick()
    assertTrue(openedStudio)
  }

  @Test
  fun answeringMachineDialog_rendersControlsSavesVoicemailAndShowsInbox() {
    val voicemail = CallEntity(
      id = 901L,
      callerNumber = "+1 (843) 217-7075",
      callerName = "Makena Wave",
      timestamp = 1_700_000_000_000L,
      durationSeconds = 28,
      status = "PENDING_REVIEW",
      urgency = "HIGH",
      topic = "VOICEMAIL",
      summary = "Voicemail (28s) • Wants Big Kahuna demo",
      transcription = "[Answering Machine Voicemail]",
      customerQuestion = "Please call me about Big Kahuna AI.",
      aiResponse = "Aloha Makena! Kai queued your Big Kahuna request."
    )

    var savedVoicemailName = ""
    var savedVoicemailNotes = ""

    composeTestRule.setContent {
      ThemeProvider(palette = OceanPalette.DEEP_SEA, animateTransitions = false) {
        AnsweringMachineDialog(
          config = AnsweringMachineConfig(isEnabled = true, ringCountBeforeAnswer = 4),
          calls = listOf(voicemail),
          contactTagsByKey = emptyMap(),
          attachedRecordings = emptyMap(),
          onToggleEnabled = {},
          onSaveSettings = { _, _, _, _, _, _, _ -> },
          onSelectPreset = {},
          onSetGreetingAudio = { _, _ -> },
          onClearGreetingAudio = {},
          onSaveVoicemail = { name, _, notes, _, _, _ ->
            savedVoicemailName = name
            savedVoicemailNotes = notes
          },
          onMarkReviewed = {},
          onAttachRecording = { _, _, _ -> },
          onClearRecording = {},
          onAddContactTag = { _, _ -> },
          onRemoveContactTag = { _, _ -> },
          onDismiss = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("answering_machine_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("am_caller_name_input").performScrollTo().performTextInput("Koa Caller")
    composeTestRule.onNodeWithTag("am_voicemail_notes_input").performScrollTo().performTextInput("Call back at noon")
    composeTestRule.onNodeWithTag("am_save_text_voicemail_button").performScrollTo().performClick()

    assertEquals("Koa Caller", savedVoicemailName)
    assertEquals("Call back at noon", savedVoicemailNotes)

    composeTestRule.onNodeWithTag("am_voicemail_item_901").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Makena Wave").assertIsDisplayed()
    composeTestRule.onNodeWithTag("am_player_901").performScrollTo().assertIsDisplayed()
  }
}
