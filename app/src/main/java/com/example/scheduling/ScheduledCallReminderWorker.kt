package com.example.scheduling

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.OceanSurferApp
import com.example.integrations.IntegrationPrefsStore

class ScheduledCallReminderWorker(
  appContext: Context,
  params: WorkerParameters
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    val scheduleId = inputData.getString(KEY_SCHEDULE_ID).orEmpty()
    val callerName = inputData.getString(KEY_CALLER_NAME).orEmpty().ifBlank { "Scheduled Caller" }
    val callerNumber = inputData.getString(KEY_CALLER_NUMBER).orEmpty()
    val lineLabel = inputData.getString(KEY_LINE_LABEL).orEmpty().ifBlank { "Business Phone" }
    val topic = inputData.getString(KEY_TOPIC).orEmpty().ifBlank { "Scheduled Callback" }
    val notes = inputData.getString(KEY_NOTES).orEmpty()

    val notifSettings = IntegrationPrefsStore.loadNotificationSettings(applicationContext)
    if (!notifSettings.notificationsEnabled) {
      return Result.success()
    }

    try {
      val openAppIntent = Intent(applicationContext, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra("NAVIGATE_TO", "calls")
      }
      val notificationId = (scheduleId.hashCode().takeIf { it != 0 } ?: System.currentTimeMillis().toInt()) and 0x7FFFFFFF
      val openPending = PendingIntent.getActivity(
        applicationContext,
        notificationId,
        openAppIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )

      val builder = NotificationCompat.Builder(applicationContext, OceanSurferApp.CHANNEL_CALL_ALERTS)
        .setSmallIcon(android.R.drawable.ic_menu_call)
        .setContentTitle("Callback Due: $callerName")
        .setContentText("$lineLabel • $topic${if (callerNumber.isNotBlank()) " • $callerNumber" else ""}")
        .setStyle(
          NotificationCompat.BigTextStyle().bigText(
            buildString {
              append("Caller: $callerName")
              if (callerNumber.isNotBlank()) append(" ($callerNumber)")
              append("\nLine: $lineLabel")
              append("\nTopic: $topic")
              if (notes.isNotBlank()) append("\nNotes: $notes")
            }
          )
        )
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setContentIntent(openPending)

      if (notifSettings.vibrateEnabled) {
        builder.setVibrate(longArrayOf(0, 300, 150, 300))
      } else {
        builder.setVibrate(longArrayOf(0L))
      }

      if (callerNumber.isNotBlank()) {
        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$callerNumber"))
        val dialPending = PendingIntent.getActivity(
          applicationContext,
          notificationId + 5000,
          dialIntent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.addAction(
          android.R.drawable.ic_menu_call,
          "Dial Now",
          dialPending
        )
      }

      NotificationManagerCompat.from(applicationContext).notify(notificationId, builder.build())
    } catch (_: SecurityException) {
      // User may not have granted POST_NOTIFICATIONS yet; calendar & in-app queue still remain active.
    } catch (_: Exception) {
    }

    return Result.success()
  }

  companion object {
    const val KEY_SCHEDULE_ID = "schedule_id"
    const val KEY_CALLER_NAME = "caller_name"
    const val KEY_CALLER_NUMBER = "caller_number"
    const val KEY_LINE_LABEL = "line_label"
    const val KEY_TOPIC = "topic"
    const val KEY_NOTES = "notes"
  }
}
