package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppRepository
import com.example.data.local.AppDatabase
import com.example.data.local.CallEntity
import com.example.export.CallExporter
import com.example.integrations.BusinessLineId
import com.example.integrations.BusinessPhonesConfig
import com.example.scheduling.CallSchedulerManager
import com.example.scheduling.ScheduledCall
import com.example.scheduling.ScheduledCallStatus
import com.example.scheduling.ScheduledCallsStore
import com.example.ui.OceanSurferViewModel
import com.example.ui.components.CallTrendsCalculator
import com.example.ui.components.CallTrendsCard
import com.example.ui.components.ScheduleCallDialog
import com.example.ui.theme.OceanPalette
import com.example.ui.theme.ThemeProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class CallExportScheduleTrendsTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var database: AppDatabase
  private lateinit var repository: AppRepository

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    context.getSharedPreferences("ocean_surfer_scheduled_calls", Context.MODE_PRIVATE).edit().clear().commit()
    database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    repository = AppRepository(database)
  }

  @After
  fun teardown() {
    database.close()
  }

  @Test
  fun callExporter_escapesCsvFieldsAndFormatsDigestCleanly() {
    val calls = listOf(
      CallEntity(
        id = 11L,
        callerNumber = "+1 (808) 555-7701",
        callerName = "Koa \"The Surfer\", LLC",
        timestamp = 1_760_000_000_000L,
        durationSeconds = 95,
        status = "REVIEWED",
        urgency = "HIGH",
        topic = "WAVE_CHECK",
        summary = "Quoted \"Wave Builder\", requested follow-up\nMonday morning.",
        transcription = "Line 1",
        customerQuestion = "Can we automate 2 lines, email alerts, and \"VIP\" routing?",
        aiResponse = "Yes, Ocean Tide handles both.",
        receivingLine = BusinessLineId.PHONE_2.id,
        isEscalated = false
      )
    )
    val phonesConfig = BusinessPhonesConfig(
      phone1Label = "Main Desk",
      phone2Label = "Owner Mobile"
    )

    val csv = CallExporter.buildCsv(calls, phonesConfig)
    val lines = csv.trimEnd().lines()
    assertEquals(2, lines.size)
    assertTrue(lines[0].contains("\"Call ID\",\"Caller Name\""))
    assertTrue(lines[1].contains("\"Koa \"\"The Surfer\"\", LLC\""))
    assertTrue(lines[1].contains("\"Quoted \"\"Wave Builder\"\", requested follow-up Monday morning.\""))
    assertTrue(lines[1].contains("\"Phone 2 • Owner Mobile\""))

    val digest = CallExporter.buildTextDigest(calls, phonesConfig = phonesConfig)
    assertTrue(digest.contains("Total Calls: 1"))
    assertTrue(digest.contains("Phone 2 (Owner Mobile) = 1"))
    assertTrue(digest.contains("Koa \"The Surfer\", LLC"))
  }

  @Test
  fun callTrendsCalculator_computesSevenDayVolumePhoneSplitAndResolutionRate() {
    val now = 1_764_000_000_000L
    val oneDayMs = 24L * 60L * 60L * 1000L

    val calls = listOf(
      CallEntity(
        id = 1L,
        callerNumber = "+18085550001",
        callerName = "A",
        timestamp = now,
        durationSeconds = 40,
        status = "REVIEWED",
        urgency = "LOW",
        topic = "BOOKING",
        summary = "S1",
        transcription = "T1",
        customerQuestion = "Q1",
        aiResponse = "A1",
        receivingLine = BusinessLineId.PHONE_1.id
      ),
      CallEntity(
        id = 2L,
        callerNumber = "+18085550002",
        callerName = "B",
        timestamp = now - 10_000L,
        durationSeconds = 80,
        status = "ESCALATED",
        urgency = "URGENT_VIP",
        topic = "BOOKING",
        summary = "S2",
        transcription = "T2",
        customerQuestion = "Q2",
        aiResponse = "A2",
        receivingLine = BusinessLineId.PHONE_2.id,
        isEscalated = true
      ),
      CallEntity(
        id = 3L,
        callerNumber = "+18085550003",
        callerName = "C",
        timestamp = now - (2 * oneDayMs),
        durationSeconds = 60,
        status = "PENDING_REVIEW",
        urgency = "MEDIUM",
        topic = "LEAD_WAVE_CHECK",
        summary = "S3",
        transcription = "T3",
        customerQuestion = "Q3",
        aiResponse = "A3",
        receivingLine = BusinessLineId.PHONE_1.id
      )
    )

    val snapshot = CallTrendsCalculator.compute(calls, days = 7, nowMillis = now)
    assertEquals(7, snapshot.dailyPoints.size)
    assertEquals(3, snapshot.totalCalls)
    assertEquals(2, snapshot.phone1Count)
    assertEquals(1, snapshot.phone2Count)
    assertEquals(1, snapshot.reviewedCount)
    assertEquals(1, snapshot.escalatedCount)
    assertEquals(1, snapshot.pendingCount)
    assertEquals(33, snapshot.resolutionRatePercent)
    assertEquals(60, snapshot.avgDurationSeconds)
    assertEquals("Today", snapshot.peakDayLabel)
    assertEquals(2, snapshot.peakDayCount)
    assertEquals("Booking", snapshot.topTopics.first().first)
    assertEquals(2, snapshot.topTopics.first().second)
  }

  @Test
  fun scheduledCallsStoreAndViewModel_persistCompleteCancelAndValidateCallbacks() {
    val vm = OceanSurferViewModel(repository, context)
    val futureMillis = System.currentTimeMillis() + 3_600_000L

    // Validation rejects blank name or short number
    val badNameErr = vm.scheduleCall("", "+18085551234", BusinessLineId.PHONE_1.id, futureMillis, "Follow-up", "")
    assertNotNull(badNameErr)
    val badPhoneErr = vm.scheduleCall("Malia", "123", BusinessLineId.PHONE_1.id, futureMillis, "Follow-up", "")
    assertNotNull(badPhoneErr)

    val err = vm.scheduleCall(
      callerName = "Malia Reef",
      callerNumber = "+1 (808) 555-8822",
      receivingLine = BusinessLineId.PHONE_2.id,
      scheduledAtMillis = futureMillis,
      topic = "Enterprise Onboarding",
      notes = "Confirm Phone 2 routing"
    )
    assertNull(err)
    assertEquals(1, vm.scheduledCalls.value.size)

    // Verify durable persistence across store reload
    val persisted = ScheduledCallsStore.loadAll(context)
    assertEquals(1, persisted.size)
    assertEquals("Malia Reef", persisted.first().callerName)
    assertEquals(BusinessLineId.PHONE_2.id, persisted.first().receivingLine)
    assertEquals(ScheduledCallStatus.UPCOMING, persisted.first().status)

    // Verify zero-permission Calendar Intent carries event extras
    val calendarIntent = CallSchedulerManager.createCalendarInsertIntent(persisted.first(), BusinessPhonesConfig())
    assertTrue(calendarIntent.getStringExtra(android.provider.CalendarContract.Events.TITLE)?.contains("Malia Reef") == true)
    assertEquals(futureMillis, calendarIntent.getLongExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0L))

    val scheduleId = persisted.first().id
    vm.markScheduledCallCompleted(scheduleId)
    assertEquals(ScheduledCallStatus.COMPLETED, ScheduledCallsStore.loadAll(context).first().status)

    vm.deleteScheduledCall(scheduleId)
    assertTrue(ScheduledCallsStore.loadAll(context).isEmpty())
  }

  @Test
  fun callTrendsCard_rendersAndSwitchesChartModes() {
    val sampleCall = CallEntity(
      id = 77L,
      callerNumber = "+1 (808) 555-7777",
      callerName = "Kaiola Client",
      timestamp = System.currentTimeMillis(),
      durationSeconds = 50,
      status = "REVIEWED",
      urgency = "HIGH",
      topic = "BOOKING",
      summary = "Booked follow-up consultation.",
      transcription = "Q",
      customerQuestion = "Can we call back tomorrow?",
      aiResponse = "Sure!",
      receivingLine = BusinessLineId.PHONE_1.id
    )

    composeTestRule.setContent {
      ThemeProvider(palette = OceanPalette.DEEP_SEA, animateTransitions = false) {
        CallTrendsCard(calls = listOf(sampleCall))
      }
    }

    composeTestRule.onNodeWithTag("visual_call_trends_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("call_trends_canvas").assertIsDisplayed()
    composeTestRule.onNodeWithTag("trend_mode_status").performClick()
    composeTestRule.onNodeWithTag("trend_mode_lines").performClick()
    composeTestRule.onNodeWithTag("trend_mode_volume").performClick()
  }

  @Test
  fun scheduleCallDialog_validatesAndSubmitsNewCallback() {
    var confirmedCaller = ""
    composeTestRule.setContent {
      ThemeProvider(palette = OceanPalette.DEEP_SEA, animateTransitions = false) {
        ScheduleCallDialog(
          initialCall = null,
          phonesConfig = BusinessPhonesConfig(),
          onDismiss = {},
          onConfirmSchedule = { name, phone, line, ts, _, _, _ ->
            val validation = CallSchedulerManager.validateScheduleRequest(name, phone, ts)
            if (validation == null) {
              confirmedCaller = "$name|$line"
            }
            validation
          }
        )
      }
    }

    composeTestRule.onNodeWithTag("schedule_call_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("confirm_schedule_call_button").performClick()
    composeTestRule.onNodeWithTag("schedule_validation_error").assertIsDisplayed()

    composeTestRule.onNodeWithTag("schedule_caller_name_input").performTextInput("Lani Surf")
    composeTestRule.onNodeWithTag("schedule_caller_phone_input").performTextInput("8085559012")
    composeTestRule.onNodeWithTag("schedule_line_phone_2").performClick()
    composeTestRule.onNodeWithTag("confirm_schedule_call_button").performClick()

    assertEquals("Lani Surf|PHONE_2", confirmedCaller)
  }
}
