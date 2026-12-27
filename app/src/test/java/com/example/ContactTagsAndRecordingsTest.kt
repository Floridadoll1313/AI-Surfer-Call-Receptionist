package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CallEntity
import com.example.recordings.AttachedCallRecording
import com.example.recordings.CallPlaybackFormatter
import com.example.recordings.CallRecordingStore
import com.example.tags.ContactTagsStore
import com.example.ui.components.CallFilterMatcher
import com.example.ui.components.CallRecordingPlayer
import com.example.ui.components.ContactTagsRow
import com.example.ui.theme.OceanPalette
import com.example.ui.theme.ThemeProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ContactTagsAndRecordingsTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var context: Context

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
  }

  private fun sampleCall(
    id: Long = 501L,
    number: String = "+1 (843) 870-4590",
    name: String = "Koa Vance"
  ): CallEntity = CallEntity(
    id = id,
    callerNumber = number,
    callerName = name,
    timestamp = 1_700_000_000_000L,
    durationSeconds = 95,
    status = "PENDING_REVIEW",
    urgency = "HIGH",
    topic = "BOOKING",
    summary = "Interested in Ocean Tide Drop AI Receptionist.",
    transcription = "Caller: Can we hook up HubSpot and recordings?",
    customerQuestion = "Can we hook up HubSpot and recordings?",
    aiResponse = "Yes, Kai handles both automatically!"
  )

  @Test
  fun contactTagsStore_normalizesKeysSanitizesDeduplicatesAndPersists() {
    val keyPhone = ContactTagsStore.normalizeContactKey("+1 (843) 870-4590", "Koa Vance")
    val keyRawDigits = ContactTagsStore.normalizeContactKey("8438704590", "Other Spelling")
    assertEquals("phone:8438704590", keyPhone)
    assertEquals(keyPhone, keyRawDigits)

    val keyNameFallback = ContactTagsStore.normalizeContactKey("N/A", "  Nani   Hale ")
    assertEquals("name:nani hale", keyNameFallback)

    val sanitized = ContactTagsStore.sanitizeTag("   Surf   Shop   Owner Extra Long Tag Name  ")
    assertEquals(24, sanitized.length)
    assertFalse(sanitized.contains("  "))

    val call = sampleCall()
    var map = emptyMap<String, List<String>>()
    map = ContactTagsStore.addTag(map, call, "VIP")
    map = ContactTagsStore.addTag(map, call, "vip") // case-insensitive duplicate ignored
    map = ContactTagsStore.addTag(map, call, "Hot Lead")
    assertEquals(listOf("VIP", "Hot Lead"), ContactTagsStore.tagsForCall(map, call))

    ContactTagsStore.saveAll(context, map)
    val reloaded = ContactTagsStore.loadAll(context)
    assertEquals(listOf("VIP", "Hot Lead"), ContactTagsStore.tagsForCall(reloaded, call))

    val afterRemove = ContactTagsStore.removeTag(reloaded, call, "vip")
    assertEquals(listOf("Hot Lead"), ContactTagsStore.tagsForCall(afterRemove, call))

    assertTrue(CallFilterMatcher.matchesSearch(call, "Hot Lead", contactTags = ContactTagsStore.tagsForCall(reloaded, call)))
    assertTrue(CallFilterMatcher.matchesContactTag(listOf("VIP", "Hot Lead"), "hot lead"))
    assertFalse(CallFilterMatcher.matchesContactTag(listOf("VIP"), "Partner"))
  }

  @Test
  fun contactTagsRow_allowsAddingPresetCustomAndRemovingTags() {
    val call = sampleCall(id = 777L)
    val addedTags = mutableListOf<String>()
    val removedTags = mutableListOf<String>()

    composeTestRule.setContent {
      ThemeProvider(palette = OceanPalette.DEEP_SEA, animateTransitions = false) {
        ContactTagsRow(
          call = call,
          tags = listOf("VIP"),
          onAddTag = { addedTags.add(it) },
          onRemoveTag = { removedTags.add(it) }
        )
      }
    }

    composeTestRule.onNodeWithTag("contact_tags_777_chip_vip").assertIsDisplayed()
    composeTestRule.onNodeWithTag("add_contact_tag_button_777").performClick()
    composeTestRule.onNodeWithTag("add_contact_tag_dialog").assertIsDisplayed()

    composeTestRule.onNodeWithTag("custom_contact_tag_input").performTextInput("Wave Client")
    composeTestRule.onNodeWithTag("save_custom_contact_tag_button").performClick()

    assertEquals(listOf("Wave Client"), addedTags)

    composeTestRule.onNodeWithTag("contact_tags_777_remove_vip").performClick()
    assertEquals(listOf("VIP"), removedTags)
  }

  @Test
  fun callRecordingStoreAndFormatter_persistAndFormatCorrectly() {
    assertEquals("00:00", CallPlaybackFormatter.formatMillis(-500))
    assertEquals("01:35", CallPlaybackFormatter.formatMillis(95_000))
    assertEquals(1.25f, CallPlaybackFormatter.nextSpeed(1.0f))
    assertEquals(1.5f, CallPlaybackFormatter.nextSpeed(1.25f))
    assertEquals(1.0f, CallPlaybackFormatter.nextSpeed(1.5f))
    assertEquals("1.0x", CallPlaybackFormatter.formatSpeed(1.0f))
    assertEquals("1.25x", CallPlaybackFormatter.formatSpeed(1.25f))
    assertEquals("1.5x", CallPlaybackFormatter.formatSpeed(1.5f))

    val updated = CallRecordingStore.attach(
      context = context,
      callId = 501L,
      uriString = "content://media/external/audio/501",
      displayName = "koa_intake.m4a"
    )
    assertEquals("koa_intake.m4a", updated[501L]?.displayName)

    val loaded = CallRecordingStore.loadAll(context)
    assertEquals("content://media/external/audio/501", loaded[501L]?.uriString)

    val cleared = CallRecordingStore.remove(context, 501L)
    assertNull(cleared[501L])
  }

  @Test
  fun callRecordingPlayer_rendersTranscriptAndAttachedModesWithSpeedCycle() {
    val call = sampleCall(id = 888L)

    composeTestRule.setContent {
      ThemeProvider(palette = OceanPalette.DEEP_SEA, animateTransitions = false) {
        CallRecordingPlayer(
          call = call,
          attachedRecording = AttachedCallRecording(
            callId = 888L,
            uriString = "content://recordings/888.m4a",
            displayName = "surf_intake_888.m4a"
          ),
          onAttachRecording = { _, _ -> },
          onClearRecording = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("recording_player_888").assertIsDisplayed()
    composeTestRule.onNodeWithText("CALL RECORDING").assertIsDisplayed()
    composeTestRule.onNodeWithText("surf_intake_888.m4a").assertIsDisplayed()
    composeTestRule.onNodeWithTag("recording_player_888_play_pause").assertIsDisplayed()
    composeTestRule.onNodeWithTag("recording_player_888_speed").assertTextContains("1.0x")

    composeTestRule.onNodeWithTag("recording_player_888_speed").performClick()
    composeTestRule.onNodeWithTag("recording_player_888_speed").assertTextContains("1.25x")

    composeTestRule.onNodeWithTag("recording_player_888_speed").performClick()
    composeTestRule.onNodeWithTag("recording_player_888_speed").assertTextContains("1.5x")
  }
}
