package com.example

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppRepository
import com.example.data.local.AppDatabase
import com.example.data.local.CallEntity
import com.example.integrations.BusinessPhonesConfig
import com.example.integrations.EscalationAlertChannel
import com.example.integrations.EscalationTriggerConfig
import com.example.integrations.IntegrationPrefsStore
import com.example.notifications.CallNotificationPolicy
import com.example.notifications.CallNotificationPriorityScope
import com.example.notifications.CallNotificationSettings
import com.example.ui.OceanSurferViewModel
import com.example.ui.components.CallNotificationSettingsCard
import com.example.ui.components.CallPriorityFilter
import com.example.ui.components.CallPriorityMatcher
import com.example.ui.components.CallPriorityTag
import com.example.ui.components.CallSummaryWaveItemCard
import com.example.ui.theme.OceanPalette
import com.example.ui.theme.ThemeProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CallNotificationAndPriorityTagsTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var database: AppDatabase
  private lateinit var repository: AppRepository

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    repository = AppRepository(database)
  }

  @After
  fun teardown() {
    database.close()
  }

  private fun sampleCall(
    id: Long,
    urgency: String,
    receivingLine: String = "PHONE_1",
    timestamp: Long = 1000L,
    isEscalated: Boolean = false
  ): CallEntity {
    return CallEntity(
      id = id,
      callerNumber = "+1808555010$id",
      callerName = "Caller $id",
      timestamp = timestamp,
      durationSeconds = 40,
      status = if (isEscalated) "ESCALATED" else "PENDING_REVIEW",
      urgency = urgency,
      topic = "GENERAL",
      summary = "Summary $id",
      transcription = "Notes $id",
      customerQuestion = "Question $id",
      aiResponse = "Reply $id",
      receivingLine = receivingLine,
      isEscalated = isEscalated
    )
  }

  @Test
  fun callNotificationPolicy_enforcesMasterLinesPriorityScopeAndQuietHours() {
    val lowPhone1 = sampleCall(1L, urgency = "LOW", receivingLine = "PHONE_1")
    val highPhone2 = sampleCall(2L, urgency = "HIGH", receivingLine = "PHONE_2")
    val vipPhone1 = sampleCall(3L, urgency = "URGENT_VIP", receivingLine = "PHONE_1")

    // Master switch off blocks everything
    val paused = CallNotificationSettings(notificationsEnabled = false)
    assertFalse(CallNotificationPolicy.shouldNotify(vipPhone1, paused, currentHourOfDay = 14))

    // Line routing: Phone 2 muted blocks highPhone2, keeps lowPhone1
    val phone2Muted = CallNotificationSettings(notifyPhone1 = true, notifyPhone2 = false)
    assertTrue(CallNotificationPolicy.shouldNotify(lowPhone1, phone2Muted, currentHourOfDay = 14))
    assertFalse(CallNotificationPolicy.shouldNotify(highPhone2, phone2Muted, currentHourOfDay = 14))

    // Priority scope: HIGH_AND_VIP blocks LOW, allows HIGH and URGENT_VIP
    val highAndVip = CallNotificationSettings(priorityScope = CallNotificationPriorityScope.HIGH_AND_VIP)
    assertFalse(CallNotificationPolicy.shouldNotify(lowPhone1, highAndVip, currentHourOfDay = 14))
    assertTrue(CallNotificationPolicy.shouldNotify(highPhone2, highAndVip, currentHourOfDay = 14))
    assertTrue(CallNotificationPolicy.shouldNotify(vipPhone1, highAndVip, currentHourOfDay = 14))

    // Priority scope: VIP_ONLY blocks HIGH unless manual escalation
    val vipOnly = CallNotificationSettings(priorityScope = CallNotificationPriorityScope.VIP_ONLY)
    assertFalse(CallNotificationPolicy.shouldNotify(highPhone2, vipOnly, currentHourOfDay = 14))
    assertTrue(CallNotificationPolicy.shouldNotify(vipPhone1, vipOnly, currentHourOfDay = 14))
    assertTrue(CallNotificationPolicy.shouldNotify(highPhone2, vipOnly, isManualEscalation = true, currentHourOfDay = 14))

    // Overnight Quiet Hours 22..7 blocks HIGH at 23:00, allows VIP if bypass enabled, allows everything at 10:00
    val quiet = CallNotificationSettings(
      quietHoursEnabled = true,
      quietHoursStartHour = 22,
      quietHoursEndHour = 7,
      bypassQuietHoursForUrgentVip = true
    )
    assertFalse(CallNotificationPolicy.shouldNotify(highPhone2, quiet, currentHourOfDay = 23))
    assertTrue(CallNotificationPolicy.shouldNotify(vipPhone1, quiet, currentHourOfDay = 23))
    assertTrue(CallNotificationPolicy.shouldNotify(highPhone2, quiet, currentHourOfDay = 10))

    val quietNoVipBypass = quiet.copy(bypassQuietHoursForUrgentVip = false)
    assertFalse(CallNotificationPolicy.shouldNotify(vipPhone1, quietNoVipBypass, currentHourOfDay = 2))
  }

  @Test
  fun integrationPrefsStore_persistsCallNotificationSettingsRoundTrip() {
    val custom = CallNotificationSettings(
      notificationsEnabled = false,
      priorityScope = CallNotificationPriorityScope.VIP_ONLY,
      notifyPhone1 = true,
      notifyPhone2 = false,
      vibrateEnabled = false,
      quietHoursEnabled = true,
      quietHoursStartHour = 21,
      quietHoursEndHour = 8,
      bypassQuietHoursForUrgentVip = false
    )
    IntegrationPrefsStore.saveNotificationSettings(context, custom)
    val loaded = IntegrationPrefsStore.loadNotificationSettings(context)
    assertEquals(custom, loaded)
  }

  @Test
  fun callPriorityMatcher_filtersAndSortsByPriorityRankDescending() {
    val calls = listOf(
      sampleCall(1L, urgency = "LOW", timestamp = 5000L),
      sampleCall(2L, urgency = "URGENT_VIP", timestamp = 1000L),
      sampleCall(3L, urgency = "MEDIUM", timestamp = 4000L),
      sampleCall(4L, urgency = "HIGH", timestamp = 2000L)
    )

    val onlyHigh = CallPriorityMatcher.applyPriorityFilterAndSort(
      calls = calls,
      filter = CallPriorityFilter.HIGH,
      sortByPriority = false
    )
    assertEquals(listOf(4L), onlyHigh.map { it.id })

    val sortedAll = CallPriorityMatcher.applyPriorityFilterAndSort(
      calls = calls,
      filter = CallPriorityFilter.ALL,
      sortByPriority = true
    )
    assertEquals(listOf(2L, 4L, 3L, 1L), sortedAll.map { it.id })
  }

  @Test
  fun viewModel_updatesCallPriorityTagInRoomAndPersistsNotificationSettings() {
    val viewModel = OceanSurferViewModel(repository, context)
    val callId = runBlocking {
      repository.insertCall(sampleCall(501L, urgency = "LOW"))
    }

    viewModel.updateCallPriorityTag(callId, CallPriorityTag.URGENT_VIP)

    composeTestRule.waitUntil(timeoutMillis = 5000) {
      org.robolectric.shadows.ShadowLooper.idleMainLooper()
      runBlocking {
        database.callDao().getCallById(callId)?.urgency == "URGENT_VIP"
      }
    }
    val updated = runBlocking { database.callDao().getCallById(callId) }
    assertEquals("URGENT_VIP", updated?.urgency)
    assertFalse(updated?.supabaseSynced ?: true)

    val newSettings = CallNotificationSettings(
      notificationsEnabled = true,
      priorityScope = CallNotificationPriorityScope.HIGH_AND_VIP,
      notifyPhone1 = true,
      notifyPhone2 = false,
      vibrateEnabled = false,
      quietHoursEnabled = true,
      quietHoursStartHour = 23,
      quietHoursEndHour = 6,
      bypassQuietHoursForUrgentVip = true
    )
    viewModel.updateNotificationSettings(newSettings)
    assertEquals(newSettings, IntegrationPrefsStore.loadNotificationSettings(context))
  }

  @Test
  fun callNotificationSettingsCard_updatesTogglesAndScope() {
    var latestSettings = CallNotificationSettings()
    composeTestRule.setContent {
      ThemeProvider(palette = OceanPalette.DEEP_SEA, animateTransitions = false) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          CallNotificationSettingsCard(
            notificationSettings = latestSettings,
            escalationConfig = EscalationTriggerConfig(
              isEnabled = true,
              alertChannel = EscalationAlertChannel.BOTH,
              targetEmail = "oceantidedropservice@gmail.com"
            ),
            phonesConfig = BusinessPhonesConfig(),
            onUpdateNotificationSettings = { latestSettings = it },
            onUpdateEscalationConfig = { _, _, _, _, _ -> }
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("notif_scope_vip_only").performScrollTo().performClick()
    assertEquals(CallNotificationPriorityScope.VIP_ONLY, latestSettings.priorityScope)

    composeTestRule.onNodeWithTag("notif_quiet_hours_switch").performScrollTo().performClick()
    assertTrue(latestSettings.quietHoursEnabled)
  }

  @Test
  fun interactivePriorityTagBadge_opensMenuAndSelectsNewPriorityTag() {
    var selectedTag: CallPriorityTag? = null
    val call = sampleCall(701L, urgency = "MEDIUM")
    composeTestRule.setContent {
      ThemeProvider(palette = OceanPalette.DEEP_SEA, animateTransitions = false) {
        CallSummaryWaveItemCard(
          call = call,
          onClick = {},
          onMarkReviewed = {},
          onTriggerEscalation = {},
          onUpdatePriority = { selectedTag = it }
        )
      }
    }

    composeTestRule.onNodeWithTag("priority_tag_badge_701").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("priority_option_urgent_vip").assertIsDisplayed().performClick()
    assertEquals(CallPriorityTag.URGENT_VIP, selectedTag)
  }
}
