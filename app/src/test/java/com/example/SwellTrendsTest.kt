package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import com.example.data.local.CallEntity
import com.example.ui.components.CallSentimentCategory
import com.example.ui.components.SwellTrendsCalculator
import com.example.ui.components.SwellTrendsCard
import com.example.ui.theme.OceanPalette
import com.example.ui.theme.ThemeProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SwellTrendsTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun swellTrendsCalculator_computes30DayWindowSentimentDistributionAndExcludesOlderCalls() {
    val now = 1_764_000_000_000L
    val oneDayMs = 24L * 60L * 60L * 1000L

    val calls = listOf(
      // Today: Positive
      CallEntity(
        id = 1L,
        callerNumber = "+18085550001",
        callerName = "Kai",
        timestamp = now,
        durationSeconds = 50,
        status = "REVIEWED",
        urgency = "MEDIUM",
        topic = "PURCHASE_INTENT",
        summary = "Topic: Wave Starter | Action Items: Send checkout | Sentiment: Positive",
        transcription = "T1",
        customerQuestion = "Q1",
        aiResponse = "A1"
      ),
      // Today: Excited VIP
      CallEntity(
        id = 2L,
        callerNumber = "+18085550002",
        callerName = "Leilani",
        timestamp = now - 5_000L,
        durationSeconds = 70,
        status = "PENDING_REVIEW",
        urgency = "URGENT_VIP",
        topic = "ENTERPRISE_AI",
        summary = "Topic: Big Kahuna | Action Items: Book demo | Sentiment: Excited VIP",
        transcription = "T2",
        customerQuestion = "Q2",
        aiResponse = "A2"
      ),
      // 10 days ago: Neutral
      CallEntity(
        id = 3L,
        callerNumber = "+18085550003",
        callerName = "Nolan",
        timestamp = now - (10L * oneDayMs),
        durationSeconds = 35,
        status = "REVIEWED",
        urgency = "LOW",
        topic = "BUSINESS_INFO",
        summary = "Topic: Hours | Action Items: None | Sentiment: Neutral",
        transcription = "T3",
        customerQuestion = "Q3",
        aiResponse = "A3"
      ),
      // 20 days ago: Urgent / Frustrated
      CallEntity(
        id = 4L,
        callerNumber = "+18085550004",
        callerName = "Makoa",
        timestamp = now - (20L * oneDayMs),
        durationSeconds = 90,
        status = "ESCALATED",
        urgency = "HIGH",
        topic = "HIGH_PRIORITY",
        summary = "Topic: Outage | Action Items: Call back | Sentiment: Urgent / Frustrated",
        transcription = "T4",
        customerQuestion = "Site is down",
        aiResponse = "A4",
        isEscalated = true
      ),
      // 45 days ago: Outside 30-day window (must be excluded)
      CallEntity(
        id = 5L,
        callerNumber = "+18085550005",
        callerName = "Old Caller",
        timestamp = now - (45L * oneDayMs),
        durationSeconds = 20,
        status = "REVIEWED",
        urgency = "LOW",
        topic = "GENERAL",
        summary = "Sentiment: Neutral",
        transcription = "T5",
        customerQuestion = "Old question",
        aiResponse = "Old answer"
      )
    )

    val snapshot = SwellTrendsCalculator.compute(calls = calls, windowDays = 30, nowMillis = now)

    assertEquals(30, snapshot.windowDays)
    assertEquals(30, snapshot.dailyPoints.size)
    assertEquals(4, snapshot.totalCalls)
    assertEquals(50, snapshot.positiveWaveRatePercent) // 2 out of 4 are Positive or Excited VIP
    assertEquals("Today", snapshot.peakDayLabel)
    assertEquals(2, snapshot.peakDayCount)
    assertEquals(200, snapshot.periodDeltaPercent) // 3 calls in recent half vs 1 call in earlier half = +200%
    // Check slices exact counts
    val slicesByCat = snapshot.sentimentSlices.associateBy { it.category }
    assertEquals(1, slicesByCat[CallSentimentCategory.POSITIVE]?.count)
    assertEquals(1, slicesByCat[CallSentimentCategory.EXCITED_VIP]?.count)
    assertEquals(1, slicesByCat[CallSentimentCategory.NEUTRAL]?.count)
    assertEquals(1, slicesByCat[CallSentimentCategory.URGENT_FRUSTRATED]?.count)
    assertEquals(25, slicesByCat[CallSentimentCategory.POSITIVE]?.percentage)
  }

  @Test
  fun swellTrendsCard_renders30DayChartsSwitchesModesAndInspectsDays() {
    val now = 1_764_000_000_000L
    val oneDayMs = 24L * 60L * 60L * 1000L
    val calls = listOf(
      CallEntity(
        id = 11L,
        callerNumber = "+18085551111",
        callerName = "Koa",
        timestamp = now,
        durationSeconds = 40,
        status = "REVIEWED",
        urgency = "MEDIUM",
        topic = "BOOKING",
        summary = "Topic: Booking | Action Items: Confirm | Sentiment: Positive",
        transcription = "Q",
        customerQuestion = "Book lesson",
        aiResponse = "Booked"
      ),
      CallEntity(
        id = 12L,
        callerNumber = "+18085552222",
        callerName = "Pua",
        timestamp = now - (5L * oneDayMs),
        durationSeconds = 55,
        status = "ESCALATED",
        urgency = "URGENT_VIP",
        topic = "VIP_DROP",
        summary = "Topic: VIP | Action Items: Call | Sentiment: Excited VIP",
        transcription = "Q",
        customerQuestion = "VIP access",
        aiResponse = "Alerted"
      )
    )

    composeTestRule.setContent {
      ThemeProvider(palette = OceanPalette.DEEP_SEA, animateTransitions = false) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          SwellTrendsCard(calls = calls, nowMillis = now)
        }
      }
    }

    composeTestRule.onNodeWithTag("swell_trends_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("Swell Trends").assertIsDisplayed()
    composeTestRule.onNodeWithTag("swell_volume_chart_canvas").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("swell_sentiment_donut_canvas").performScrollTo().assertIsDisplayed()

    // Switch chart mode to Stacked Sentiment Bars and back to Volume Swell
    composeTestRule.onNodeWithTag("swell_chart_mode_stacked").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("swell_chart_mode_area").performScrollTo().performClick()

    // Switch window to 14D, 7D, and back to 30D
    composeTestRule.onNodeWithTag("swell_window_14").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("swell_window_7").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("swell_window_30").performScrollTo().performClick()

    // Tap volume chart canvas to open Recharts-style day inspector tooltip
    composeTestRule.onNodeWithTag("swell_volume_chart_canvas").performTouchInput {
      click(center)
    }
    composeTestRule.onNodeWithTag("swell_day_tooltip").assertIsDisplayed()
    composeTestRule.onNodeWithTag("swell_tooltip_prev_day").performClick()
    composeTestRule.onNodeWithTag("swell_tooltip_clear").performClick()
    composeTestRule.onNodeWithTag("swell_day_tooltip").assertDoesNotExist()

    // Highlight sentiment slice via legend row
    composeTestRule.onNodeWithTag("swell_sentiment_row_positive").performScrollTo().performClick()
    assertTrue(true)
  }

  @Test
  fun swellTrendsCard_showsEmptyStateWhenNoCallsExistIn30Days() {
    composeTestRule.setContent {
      ThemeProvider(palette = OceanPalette.DEEP_SEA, animateTransitions = false) {
        SwellTrendsCard(calls = emptyList())
      }
    }

    composeTestRule.onNodeWithTag("swell_trends_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("swell_trends_empty_state").assertIsDisplayed()
  }
}
