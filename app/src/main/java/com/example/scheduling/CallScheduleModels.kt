package com.example.scheduling

import com.example.integrations.BusinessLineId

enum class ScheduledCallStatus(val id: String, val label: String) {
  UPCOMING("UPCOMING", "Upcoming"),
  COMPLETED("COMPLETED", "Completed"),
  CANCELLED("CANCELLED", "Cancelled");

  companion object {
    fun fromId(id: String): ScheduledCallStatus {
      return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: UPCOMING
    }
  }
}

data class ScheduledCall(
  val id: String,
  val callerName: String,
  val callerNumber: String,
  val receivingLine: String = BusinessLineId.PHONE_1.id,
  val scheduledAtMillis: Long,
  val topic: String = "Callback",
  val notes: String = "",
  val status: ScheduledCallStatus = ScheduledCallStatus.UPCOMING,
  val sourceCallId: Long? = null,
  val createdAtMillis: Long = System.currentTimeMillis()
) {
  fun isUpcoming(): Boolean = status == ScheduledCallStatus.UPCOMING
}
