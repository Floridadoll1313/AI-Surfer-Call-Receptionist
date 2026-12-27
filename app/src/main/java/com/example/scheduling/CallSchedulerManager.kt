package com.example.scheduling

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.integrations.BusinessPhonesConfig
import java.util.concurrent.TimeUnit

object CallSchedulerManager {

  fun validateScheduleRequest(
    callerName: String,
    callerNumber: String,
    scheduledAtMillis: Long,
    nowMillis: Long = System.currentTimeMillis()
  ): String? {
    if (callerName.trim().isEmpty()) {
      return "Enter the caller or client name to schedule a call."
    }
    if (callerNumber.trim().length < 7) {
      return "Enter a valid callback phone number."
    }
    if (scheduledAtMillis <= nowMillis - 60_000L) {
      return "Pick a current or future date and time for this callback."
    }
    return null
  }

  fun scheduleReminder(
    context: Context,
    scheduledCall: ScheduledCall,
    phonesConfig: BusinessPhonesConfig
  ) {
    if (scheduledCall.status != ScheduledCallStatus.UPCOMING) {
      cancelReminder(context, scheduledCall.id)
      return
    }
    val delayMillis = (scheduledCall.scheduledAtMillis - System.currentTimeMillis()).coerceAtLeast(1_000L)
    val lineLabel = phonesConfig.displayLabelFor(scheduledCall.receivingLine)
    try {
      val data = workDataOf(
        ScheduledCallReminderWorker.KEY_SCHEDULE_ID to scheduledCall.id,
        ScheduledCallReminderWorker.KEY_CALLER_NAME to scheduledCall.callerName,
        ScheduledCallReminderWorker.KEY_CALLER_NUMBER to scheduledCall.callerNumber,
        ScheduledCallReminderWorker.KEY_LINE_LABEL to lineLabel,
        ScheduledCallReminderWorker.KEY_TOPIC to scheduledCall.topic,
        ScheduledCallReminderWorker.KEY_NOTES to scheduledCall.notes
      )
      val request = OneTimeWorkRequestBuilder<ScheduledCallReminderWorker>()
        .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
        .setInputData(data)
        .build()

      WorkManager.getInstance(context).enqueueUniqueWork(
        uniqueWorkName(scheduledCall.id),
        ExistingWorkPolicy.REPLACE,
        request
      )
    } catch (_: Exception) {
      // Safe fallback in unit-test environments without initialized WorkManager
    }
  }

  fun cancelReminder(context: Context, scheduleId: String) {
    try {
      WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName(scheduleId))
    } catch (_: Exception) {
    }
  }

  fun createCalendarInsertIntent(
    scheduledCall: ScheduledCall,
    phonesConfig: BusinessPhonesConfig
  ): Intent {
    val lineLabel = phonesConfig.displayLabelFor(scheduledCall.receivingLine)
    val endMillis = scheduledCall.scheduledAtMillis + (30L * 60L * 1000L)
    val description = buildString {
      appendLine("Callback with ${scheduledCall.callerName}")
      appendLine("Phone: ${scheduledCall.callerNumber}")
      appendLine("Assigned Line: $lineLabel")
      appendLine("Topic: ${scheduledCall.topic}")
      if (scheduledCall.notes.isNotBlank()) {
        appendLine("Notes: ${scheduledCall.notes}")
      }
    }.trim()

    return Intent(Intent.ACTION_INSERT).apply {
      data = CalendarContract.Events.CONTENT_URI
      putExtra(CalendarContract.Events.TITLE, "Callback: ${scheduledCall.callerName} (${scheduledCall.topic})")
      putExtra(CalendarContract.Events.DESCRIPTION, description)
      putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, scheduledCall.scheduledAtMillis)
      putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
    }
  }

  private fun uniqueWorkName(scheduleId: String): String = "ocean_scheduled_call_$scheduleId"
}
