package com.example.ui.components

import com.example.data.local.CallEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class CallSentimentCategory(
  val id: String,
  val label: String,
  val shortLabel: String
) {
  POSITIVE("positive", "Positive", "Pos"),
  EXCITED_VIP("excited_vip", "Excited VIP", "VIP"),
  NEUTRAL("neutral", "Neutral", "Neu"),
  URGENT_FRUSTRATED("urgent_frustrated", "Urgent / Frustrated", "Urgent")
}

data class SwellDayPoint(
  val dayIndex: Int,
  val dateKey: String,
  val shortDateLabel: String,
  val axisLabel: String,
  val totalCalls: Int,
  val positiveCount: Int,
  val excitedVipCount: Int,
  val neutralCount: Int,
  val urgentFrustratedCount: Int,
  val avgDurationSeconds: Int
) {
  val positiveWaveCount: Int
    get() = positiveCount + excitedVipCount
}

data class SentimentDistributionSlice(
  val category: CallSentimentCategory,
  val count: Int,
  val percentage: Int,
  val fraction: Float
)

data class SwellTrendsSnapshot(
  val windowDays: Int,
  val dailyPoints: List<SwellDayPoint>,
  val totalCalls: Int,
  val averageCallsPerDay: Float,
  val positiveWaveRatePercent: Int,
  val peakDayLabel: String,
  val peakDayCount: Int,
  val periodDeltaPercent: Int,
  val sentimentSlices: List<SentimentDistributionSlice>,
  val dominantSentiment: CallSentimentCategory?
)

object SwellTrendsCalculator {

  fun classifySentiment(call: CallEntity): CallSentimentCategory {
    val summaryLower = call.summary.lowercase(Locale.US)
    val explicitSentiment = extractExplicitSentiment(call.summary)?.lowercase(Locale.US)

    if (!explicitSentiment.isNullOrBlank()) {
      return when {
        explicitSentiment.contains("frustrated") ||
          explicitSentiment.contains("urgent") ||
          explicitSentiment.contains("negative") ||
          explicitSentiment.contains("angry") ||
          explicitSentiment.contains("escalat") -> CallSentimentCategory.URGENT_FRUSTRATED
        explicitSentiment.contains("excited") ||
          explicitSentiment.contains("vip") -> CallSentimentCategory.EXCITED_VIP
        explicitSentiment.contains("neutral") -> CallSentimentCategory.NEUTRAL
        else -> CallSentimentCategory.POSITIVE
      }
    }

    val combinedLower = "$summaryLower ${call.customerQuestion.lowercase(Locale.US)}"
    return when {
      call.isEscalated ||
        call.status.equals("ESCALATED", ignoreCase = true) ||
        combinedLower.contains("frustrated") ||
        combinedLower.contains("refund") ||
        combinedLower.contains("outage") ||
        combinedLower.contains("broken") ||
        combinedLower.contains("down") -> CallSentimentCategory.URGENT_FRUSTRATED
      call.urgency.equals("URGENT_VIP", ignoreCase = true) -> CallSentimentCategory.EXCITED_VIP
      combinedLower.contains("positive") ||
        combinedLower.contains("high intent") ||
        combinedLower.contains("qualified") ||
        combinedLower.contains("booked") -> CallSentimentCategory.POSITIVE
      call.urgency.equals("LOW", ignoreCase = true) ||
        call.topic.equals("GENERAL", ignoreCase = true) -> CallSentimentCategory.NEUTRAL
      else -> CallSentimentCategory.POSITIVE
    }
  }

  private fun extractExplicitSentiment(summary: String): String? {
    if (summary.isBlank()) return null
    val match = Regex("Sentiment:\\s*([^|\\n]+)", RegexOption.IGNORE_CASE).find(summary)
    return match?.groupValues?.getOrNull(1)?.trim()
  }

  fun compute(
    calls: List<CallEntity>,
    windowDays: Int = 30,
    nowMillis: Long = System.currentTimeMillis()
  ): SwellTrendsSnapshot {
    val safeDays = windowDays.coerceIn(7, 30)
    val keyFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val shortFormatter = SimpleDateFormat("MM/dd", Locale.US)

    val dayBuckets = (safeDays - 1 downTo 0).mapIndexed { index, offset ->
      val cal = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        add(Calendar.DAY_OF_YEAR, -offset)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
      val key = keyFormatter.format(Date(cal.timeInMillis))
      val shortLabel = shortFormatter.format(Date(cal.timeInMillis))
      val axisLabel = if (offset == 0) "Today" else shortLabel
      Triple(index, key, shortLabel to axisLabel)
    }

    val validKeys = dayBuckets.map { it.second }.toSet()
    val windowCalls = calls.filter { keyFormatter.format(Date(it.timestamp)) in validKeys }
    val callsByDay = windowCalls.groupBy { keyFormatter.format(Date(it.timestamp)) }

    val dailyPoints = dayBuckets.map { (index, key, labels) ->
      val dayCalls = callsByDay[key].orEmpty()
      var pos = 0
      var vip = 0
      var neu = 0
      var urg = 0
      dayCalls.forEach { call ->
        when (classifySentiment(call)) {
          CallSentimentCategory.POSITIVE -> pos++
          CallSentimentCategory.EXCITED_VIP -> vip++
          CallSentimentCategory.NEUTRAL -> neu++
          CallSentimentCategory.URGENT_FRUSTRATED -> urg++
        }
      }
      val avgDur = if (dayCalls.isEmpty()) 0 else dayCalls.sumOf { it.durationSeconds } / dayCalls.size
      SwellDayPoint(
        dayIndex = index,
        dateKey = key,
        shortDateLabel = labels.first,
        axisLabel = labels.second,
        totalCalls = dayCalls.size,
        positiveCount = pos,
        excitedVipCount = vip,
        neutralCount = neu,
        urgentFrustratedCount = urg,
        avgDurationSeconds = avgDur
      )
    }

    val totalCalls = windowCalls.size
    val avgPerDay = if (safeDays <= 0) 0f else totalCalls.toFloat() / safeDays.toFloat()

    val countsByCategory = mutableMapOf(
      CallSentimentCategory.POSITIVE to 0,
      CallSentimentCategory.EXCITED_VIP to 0,
      CallSentimentCategory.NEUTRAL to 0,
      CallSentimentCategory.URGENT_FRUSTRATED to 0
    )
    dailyPoints.forEach { pt ->
      countsByCategory[CallSentimentCategory.POSITIVE] =
        (countsByCategory[CallSentimentCategory.POSITIVE] ?: 0) + pt.positiveCount
      countsByCategory[CallSentimentCategory.EXCITED_VIP] =
        (countsByCategory[CallSentimentCategory.EXCITED_VIP] ?: 0) + pt.excitedVipCount
      countsByCategory[CallSentimentCategory.NEUTRAL] =
        (countsByCategory[CallSentimentCategory.NEUTRAL] ?: 0) + pt.neutralCount
      countsByCategory[CallSentimentCategory.URGENT_FRUSTRATED] =
        (countsByCategory[CallSentimentCategory.URGENT_FRUSTRATED] ?: 0) + pt.urgentFrustratedCount
    }

    val sentimentSlices = CallSentimentCategory.entries.map { category ->
      val count = countsByCategory[category] ?: 0
      val fraction = if (totalCalls == 0) 0f else count.toFloat() / totalCalls.toFloat()
      val percentage = if (totalCalls == 0) 0 else (fraction * 100f).roundToInt().coerceIn(0, 100)
      SentimentDistributionSlice(
        category = category,
        count = count,
        percentage = percentage,
        fraction = fraction
      )
    }

    val positiveCombined = (countsByCategory[CallSentimentCategory.POSITIVE] ?: 0) +
      (countsByCategory[CallSentimentCategory.EXCITED_VIP] ?: 0)
    val positiveRate = if (totalCalls == 0) {
      0
    } else {
      ((positiveCombined.toFloat() / totalCalls.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
    }

    val peakPoint = dailyPoints.maxByOrNull { it.totalCalls }
    val splitIdx = dailyPoints.size / 2
    val firstHalfCount = dailyPoints.take(splitIdx).sumOf { it.totalCalls }
    val secondHalfCount = dailyPoints.drop(splitIdx).sumOf { it.totalCalls }
    val periodDelta = when {
      firstHalfCount == 0 && secondHalfCount > 0 -> 100
      firstHalfCount == 0 -> 0
      else -> (((secondHalfCount - firstHalfCount).toFloat() / firstHalfCount.toFloat()) * 100f).roundToInt()
    }

    val dominant = sentimentSlices
      .filter { it.count > 0 }
      .maxByOrNull { it.count }
      ?.category

    return SwellTrendsSnapshot(
      windowDays = safeDays,
      dailyPoints = dailyPoints,
      totalCalls = totalCalls,
      averageCallsPerDay = avgPerDay,
      positiveWaveRatePercent = positiveRate,
      peakDayLabel = if ((peakPoint?.totalCalls ?: 0) > 0) peakPoint!!.axisLabel else "—",
      peakDayCount = peakPoint?.totalCalls ?: 0,
      periodDeltaPercent = periodDelta,
      sentimentSlices = sentimentSlices,
      dominantSentiment = dominant
    )
  }
}
