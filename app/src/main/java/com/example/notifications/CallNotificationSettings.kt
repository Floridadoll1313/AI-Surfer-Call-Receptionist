package com.example.notifications

import com.example.data.local.CallEntity
import com.example.integrations.BusinessLineId
import java.util.Calendar

enum class CallNotificationPriorityScope(
  val id: String,
  val label: String,
  val description: String
) {
  ALL_CALLS(
    id = "ALL_CALLS",
    label = "All Real Calls",
    description = "Alert on every incoming and synced call"
  ),
  HIGH_AND_VIP(
    id = "HIGH_AND_VIP",
    label = "High & Urgent VIP",
    description = "Alert only for High or Urgent VIP priority calls"
  ),
  VIP_ONLY(
    id = "VIP_ONLY",
    label = "Urgent VIP Only",
    description = "Alert only for Urgent VIP or escalated calls"
  );

  companion object {
    fun fromId(raw: String?): CallNotificationPriorityScope {
      return entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: ALL_CALLS
    }
  }
}

data class CallNotificationSettings(
  val notificationsEnabled: Boolean = true,
  val priorityScope: CallNotificationPriorityScope = CallNotificationPriorityScope.ALL_CALLS,
  val notifyPhone1: Boolean = true,
  val notifyPhone2: Boolean = true,
  val vibrateEnabled: Boolean = true,
  val quietHoursEnabled: Boolean = false,
  val quietHoursStartHour: Int = 22,
  val quietHoursEndHour: Int = 7,
  val bypassQuietHoursForUrgentVip: Boolean = true
)

object CallNotificationPolicy {

  fun shouldNotify(
    call: CallEntity,
    settings: CallNotificationSettings,
    isManualEscalation: Boolean = false,
    currentHourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
  ): Boolean {
    if (!settings.notificationsEnabled) return false

    val isPhone2 = call.receivingLine.equals(BusinessLineId.PHONE_2.id, ignoreCase = true)
    if (isPhone2 && !settings.notifyPhone2) return false
    if (!isPhone2 && !settings.notifyPhone1) return false

    val normalizedUrgency = call.urgency.trim().uppercase()
    val isUrgentVip = normalizedUrgency == "URGENT_VIP" || call.isEscalated || call.status == "ESCALATED"
    val isHighOrAbove = isUrgentVip || normalizedUrgency == "HIGH"

    val passesPriorityScope = if (isManualEscalation) {
      true
    } else {
      when (settings.priorityScope) {
        CallNotificationPriorityScope.ALL_CALLS -> true
        CallNotificationPriorityScope.HIGH_AND_VIP -> isHighOrAbove
        CallNotificationPriorityScope.VIP_ONLY -> isUrgentVip
      }
    }
    if (!passesPriorityScope) return false

    if (settings.quietHoursEnabled &&
      isWithinQuietHours(settings.quietHoursStartHour, settings.quietHoursEndHour, currentHourOfDay)
    ) {
      val canBypass = settings.bypassQuietHoursForUrgentVip && (isUrgentVip || isManualEscalation)
      if (!canBypass) return false
    }

    return true
  }

  fun isWithinQuietHours(
    startHour: Int,
    endHour: Int,
    currentHour: Int
  ): Boolean {
    val start = startHour.coerceIn(0, 23)
    val end = endHour.coerceIn(0, 23)
    val hour = currentHour.coerceIn(0, 23)
    if (start == end) return false
    return if (start < end) {
      hour in start until end
    } else {
      hour >= start || hour < end
    }
  }

  fun formatHourLabel(hour24: Int): String {
    val h = hour24.coerceIn(0, 23)
    return when {
      h == 0 -> "12 AM"
      h < 12 -> "$h AM"
      h == 12 -> "12 PM"
      else -> "${h - 12} PM"
    }
  }
}
