package com.example.ui.components

import com.example.data.local.CallEntity
import com.example.integrations.BusinessLineId
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class DailyCallTrendPoint(
  val dateKey: String,
  val dayLabel: String,
  val total: Int,
  val pending: Int,
  val reviewed: Int,
  val escalated: Int,
  val phone1Count: Int,
  val phone2Count: Int,
  val avgDurationSeconds: Int
)

data class CallTrendsSnapshot(
  val dailyPoints: List<DailyCallTrendPoint>,
  val phone1Count: Int,
  val phone2Count: Int,
  val totalCalls: Int,
  val pendingCount: Int,
  val reviewedCount: Int,
  val escalatedCount: Int,
  val resolutionRatePercent: Int,
  val avgDurationSeconds: Int,
  val peakDayLabel: String,
  val peakDayCount: Int,
  val topTopics: List<Pair<String, Int>>
)

object CallTrendsCalculator {

  fun compute(
    calls: List<CallEntity>,
    days: Int = 7,
    nowMillis: Long = System.currentTimeMillis()
  ): CallTrendsSnapshot {
    val safeDays = days.coerceIn(1, 30)
    val keyFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val dayLabelFormatter = SimpleDateFormat("EEE", Locale.US)

    val dayBuckets = (safeDays - 1 downTo 0).map { offset ->
      val cal = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        add(Calendar.DAY_OF_YEAR, -offset)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
      val key = keyFormatter.format(Date(cal.timeInMillis))
      val label = if (offset == 0) "Today" else dayLabelFormatter.format(Date(cal.timeInMillis))
      key to label
    }

    val callsByDayKey = calls.groupBy { keyFormatter.format(Date(it.timestamp)) }

    val dailyPoints = dayBuckets.map { (key, label) ->
      val dayCalls = callsByDayKey[key].orEmpty()
      val escalated = dayCalls.count { it.status == "ESCALATED" || it.isEscalated }
      val pending = dayCalls.count { it.status == "PENDING_REVIEW" && !it.isEscalated }
      val reviewed = dayCalls.count { it.status == "REVIEWED" }
      val p2 = dayCalls.count { it.receivingLine.equals(BusinessLineId.PHONE_2.id, ignoreCase = true) }
      val p1 = dayCalls.size - p2
      val avgDur = if (dayCalls.isEmpty()) 0 else dayCalls.sumOf { it.durationSeconds } / dayCalls.size

      DailyCallTrendPoint(
        dateKey = key,
        dayLabel = label,
        total = dayCalls.size,
        pending = pending,
        reviewed = reviewed,
        escalated = escalated,
        phone1Count = p1,
        phone2Count = p2,
        avgDurationSeconds = avgDur
      )
    }

    val phone2Count = calls.count { it.receivingLine.equals(BusinessLineId.PHONE_2.id, ignoreCase = true) }
    val phone1Count = calls.size - phone2Count
    val escalatedCount = calls.count { it.status == "ESCALATED" || it.isEscalated }
    val pendingCount = calls.count { it.status == "PENDING_REVIEW" && !it.isEscalated }
    val reviewedCount = calls.count { it.status == "REVIEWED" }
    val resolutionRatePercent = if (calls.isEmpty()) {
      0
    } else {
      ((reviewedCount * 100f) / calls.size.toFloat()).roundToInt().coerceIn(0, 100)
    }
    val avgDurationSeconds = if (calls.isEmpty()) 0 else calls.sumOf { it.durationSeconds } / calls.size
    val peakPoint = dailyPoints.maxByOrNull { it.total }
    val topTopics = calls
      .groupingBy { normalizeTopicLabel(it.topic) }
      .eachCount()
      .entries
      .sortedByDescending { it.value }
      .take(4)
      .map { it.key to it.value }

    return CallTrendsSnapshot(
      dailyPoints = dailyPoints,
      phone1Count = phone1Count,
      phone2Count = phone2Count,
      totalCalls = calls.size,
      pendingCount = pendingCount,
      reviewedCount = reviewedCount,
      escalatedCount = escalatedCount,
      resolutionRatePercent = resolutionRatePercent,
      avgDurationSeconds = avgDurationSeconds,
      peakDayLabel = if ((peakPoint?.total ?: 0) > 0) peakPoint!!.dayLabel else "—",
      peakDayCount = peakPoint?.total ?: 0,
      topTopics = topTopics
    )
  }

  private fun normalizeTopicLabel(rawTopic: String): String {
    return rawTopic
      .trim()
      .ifBlank { "GENERAL" }
      .replace('_', ' ')
      .lowercase(Locale.US)
      .split(' ')
      .filter { it.isNotBlank() }
      .joinToString(" ") { word ->
        word.replaceFirstChar { ch -> ch.uppercase(Locale.US) }
      }
  }
}
