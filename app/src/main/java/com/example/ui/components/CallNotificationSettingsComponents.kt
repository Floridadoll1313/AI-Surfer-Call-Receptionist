package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import com.example.ui.input.deduplicateHardwareKeyEvents
import com.example.ui.input.rememberDeduplicatedOnValueChange
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.OceanSurferApp
import com.example.integrations.BusinessPhonesConfig
import com.example.integrations.EscalationAlertChannel
import com.example.integrations.EscalationTriggerConfig
import com.example.notifications.CallNotificationPolicy
import com.example.notifications.CallNotificationPriorityScope
import com.example.notifications.CallNotificationSettings
import com.example.ui.theme.OceanTheme
import java.util.Locale

@Composable
fun CallNotificationSettingsCard(
  notificationSettings: CallNotificationSettings,
  escalationConfig: EscalationTriggerConfig,
  phonesConfig: BusinessPhonesConfig,
  onUpdateNotificationSettings: (CallNotificationSettings) -> Unit,
  onUpdateEscalationConfig: (Boolean, EscalationAlertChannel, String, String, Boolean) -> Unit,
  onFeedbackMessage: (String) -> Unit = {},
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val colors = OceanTheme.colors

  var hasNotificationPermission by remember {
    mutableStateOf(
      Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    )
  }

  val notificationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    hasNotificationPermission = granted || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
    onFeedbackMessage(
      if (hasNotificationPermission) {
        "Call notifications permission enabled!"
      } else {
        "Notification permission denied. Enable it in System Channel Settings."
      }
    )
  }

  var emailDraft by remember(escalationConfig.targetEmail) { mutableStateOf(escalationConfig.targetEmail) }

  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = colors.deepBlue),
    border = BorderStroke(
      1.dp,
      if (notificationSettings.notificationsEnabled) colors.turquoise.copy(alpha = 0.55f) else colors.teal.copy(alpha = 0.35f)
    ),
    modifier = modifier
      .fillMaxWidth()
      .testTag("call_notification_settings_card")
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Surface(
          shape = CircleShape,
          color = (if (notificationSettings.notificationsEnabled) colors.turquoise else colors.textSecondary).copy(alpha = 0.2f),
          modifier = Modifier.size(40.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (notificationSettings.notificationsEnabled) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
              contentDescription = "Call Notification Settings",
              tint = if (notificationSettings.notificationsEnabled) colors.turquoise else colors.textSecondary,
              modifier = Modifier.size(22.dp)
            )
          }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Call Notification Settings",
            color = colors.textPrimary,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp
          )
          Text(
            text = if (notificationSettings.notificationsEnabled) {
              "${notificationSettings.priorityScope.label} • ${escalationConfig.alertChannel.label}"
            } else {
              "Push & call alerts paused"
            },
            color = if (notificationSettings.notificationsEnabled) colors.cyan else colors.textSecondary,
            fontSize = 11.sp
          )
        }
        Switch(
          checked = notificationSettings.notificationsEnabled,
          onCheckedChange = { enabled ->
            onUpdateNotificationSettings(notificationSettings.copy(notificationsEnabled = enabled))
          },
          colors = SwitchDefaults.colors(
            checkedThumbColor = colors.abyss,
            checkedTrackColor = colors.turquoise
          ),
          modifier = Modifier.testTag("notifications_master_switch")
        )
      }

      if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Button(
          onClick = {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          },
          colors = ButtonDefaults.buttonColors(containerColor = colors.sunsetOrange),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .testTag("enable_notifications_permission_button")
        ) {
          Icon(imageVector = Icons.Default.Notifications, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Allow Call Alert Notifications", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
      }

      // Priority Threshold Filter for Notifications
      Text(
        text = "NOTIFY FOR CALL PRIORITY",
        color = colors.cyan,
        fontSize = 10.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.8.sp
      )
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        CallNotificationPriorityScope.entries.forEach { scope ->
          val selected = notificationSettings.priorityScope == scope
          FilterChip(
            selected = selected,
            onClick = {
              onUpdateNotificationSettings(notificationSettings.copy(priorityScope = scope))
            },
            label = {
              Text(
                text = scope.label,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
              )
            },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = colors.turquoise,
              selectedLabelColor = colors.abyss,
              containerColor = colors.card,
              labelColor = colors.textPrimary
            ),
            border = BorderStroke(1.dp, if (selected) Color.Transparent else colors.teal.copy(alpha = 0.45f)),
            modifier = Modifier
              .defaultMinSize(minHeight = 40.dp)
              .testTag("notif_scope_${scope.id.lowercase(Locale.US)}")
          )
        }
      }
      Text(
        text = notificationSettings.priorityScope.description,
        color = colors.textSecondary,
        fontSize = 11.sp
      )

      // Per-Phone Line Alert Toggles
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.card,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "2-PHONE ALERT ROUTING",
            color = colors.cyan,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.8.sp
          )
          NotificationToggleRow(
            title = "Phone 1 (${phonesConfig.phone1Label.take(18)})",
            subtitle = "Send call notifications when Phone 1 logs a call",
            checked = notificationSettings.notifyPhone1,
            onCheckedChange = {
              onUpdateNotificationSettings(notificationSettings.copy(notifyPhone1 = it))
            },
            switchTag = "notif_phone1_switch"
          )
          NotificationToggleRow(
            title = "Phone 2 (${phonesConfig.phone2Label.take(18)})",
            subtitle = "Send call notifications when Phone 2 logs a call",
            checked = notificationSettings.notifyPhone2,
            onCheckedChange = {
              onUpdateNotificationSettings(notificationSettings.copy(notifyPhone2 = it))
            },
            switchTag = "notif_phone2_switch"
          )
          NotificationToggleRow(
            title = "Auto-Escalate High Priority Calls",
            subtitle = "Escalate HIGH & Urgent VIP calls automatically",
            checked = escalationConfig.escalateOnHighUrgency,
            onCheckedChange = { enabled ->
              onUpdateEscalationConfig(
                escalationConfig.isEnabled,
                escalationConfig.alertChannel,
                emailDraft,
                escalationConfig.webhookUrl,
                enabled
              )
            },
            switchTag = "notif_auto_escalate_high_switch"
          )
          NotificationToggleRow(
            title = "Vibration on Call Alerts",
            subtitle = "Vibrate device when incoming or overdue call alerts trigger",
            checked = notificationSettings.vibrateEnabled,
            onCheckedChange = {
              onUpdateNotificationSettings(notificationSettings.copy(vibrateEnabled = it))
            },
            switchTag = "notif_vibrate_switch"
          )
        }
      }

      // Quiet Hours Controls
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.card,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Icon(
                imageVector = Icons.Default.Bedtime,
                contentDescription = null,
                tint = colors.goldenSun,
                modifier = Modifier.size(16.dp)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Column {
                Text(
                  text = "Quiet Hours",
                  color = colors.textPrimary,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold
                )
                Text(
                  text = "${CallNotificationPolicy.formatHourLabel(notificationSettings.quietHoursStartHour)} – ${CallNotificationPolicy.formatHourLabel(notificationSettings.quietHoursEndHour)}",
                  color = colors.textSecondary,
                  fontSize = 10.sp
                )
              }
            }
            Switch(
              checked = notificationSettings.quietHoursEnabled,
              onCheckedChange = {
                onUpdateNotificationSettings(notificationSettings.copy(quietHoursEnabled = it))
              },
              colors = SwitchDefaults.colors(
                checkedThumbColor = colors.abyss,
                checkedTrackColor = colors.goldenSun
              ),
              modifier = Modifier.testTag("notif_quiet_hours_switch")
            )
          }

          if (notificationSettings.quietHoursEnabled) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              listOf(
                Triple("10 PM – 7 AM", 22, 7),
                Triple("9 PM – 8 AM", 21, 8),
                Triple("11 PM – 6 AM", 23, 6)
              ).forEach { (label, start, end) ->
                val isPresetSelected = notificationSettings.quietHoursStartHour == start &&
                  notificationSettings.quietHoursEndHour == end
                FilterChip(
                  selected = isPresetSelected,
                  onClick = {
                    onUpdateNotificationSettings(
                      notificationSettings.copy(quietHoursStartHour = start, quietHoursEndHour = end)
                    )
                  },
                  label = { Text(label, fontSize = 11.sp) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.goldenSun,
                    selectedLabelColor = colors.abyss,
                    containerColor = colors.abyss.copy(alpha = 0.65f),
                    labelColor = colors.textPrimary
                  )
                )
              }
            }

            NotificationToggleRow(
              title = "Bypass Quiet Hours for Urgent VIP",
              subtitle = "Always alert immediately if caller is Urgent VIP or Escalated",
              checked = notificationSettings.bypassQuietHoursForUrgentVip,
              onCheckedChange = {
                onUpdateNotificationSettings(
                  notificationSettings.copy(bypassQuietHoursForUrgentVip = it)
                )
              },
              switchTag = "notif_vip_bypass_switch"
            )
          }
        }
      }

      // Alert Channel & Target Email
      Text(
        text = "DELIVERY CHANNEL & EMAIL",
        color = colors.cyan,
        fontSize = 10.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.8.sp
      )
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        EscalationAlertChannel.entries.forEach { channel ->
          val selected = escalationConfig.alertChannel == channel
          FilterChip(
            selected = selected,
            onClick = {
              onUpdateEscalationConfig(
                escalationConfig.isEnabled,
                channel,
                emailDraft,
                escalationConfig.webhookUrl,
                escalationConfig.escalateOnHighUrgency
              )
            },
            label = { Text(channel.label, fontSize = 11.sp) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = colors.coralAlert,
              selectedLabelColor = Color.White,
              containerColor = colors.card,
              labelColor = colors.textPrimary
            ),
            modifier = Modifier.testTag("notif_channel_${channel.name.lowercase(Locale.US)}")
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        val deduplicatedEmailChange = rememberDeduplicatedOnValueChange(emailDraft) { emailDraft = it }
        OutlinedTextField(
          value = emailDraft,
          onValueChange = deduplicatedEmailChange,
          label = { Text("Alert Email", fontSize = 11.sp) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Email,
            autoCorrectEnabled = false
          ),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.turquoise,
            unfocusedBorderColor = colors.teal.copy(alpha = 0.5f),
            focusedTextColor = colors.textPrimary,
            unfocusedTextColor = colors.textPrimary
          ),
          modifier = Modifier
            .weight(1f)
            .deduplicateHardwareKeyEvents()
            .testTag("notif_alert_email_input")
        )
        Button(
          onClick = {
            onUpdateEscalationConfig(
              escalationConfig.isEnabled,
              escalationConfig.alertChannel,
              emailDraft,
              escalationConfig.webhookUrl,
              escalationConfig.escalateOnHighUrgency
            )
          },
          colors = ButtonDefaults.buttonColors(containerColor = colors.teal),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag("save_notif_email_button")
        ) {
          Icon(imageVector = Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Save", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
      }

      OutlinedButton(
        onClick = {
          val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
              putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
              putExtra(Settings.EXTRA_CHANNEL_ID, OceanSurferApp.CHANNEL_CALL_ALERTS)
            }
          } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
              putExtra("app_package", context.packageName)
              putExtra("app_uid", context.applicationInfo.uid)
            }
          }
          try {
            context.startActivity(intent)
          } catch (_: Exception) {
            onFeedbackMessage("Open Android Settings -> Apps -> Ocean Surfer -> Notifications to change sound or banner style.")
          }
        },
        border = BorderStroke(1.dp, colors.cyan.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .defaultMinSize(minHeight = 48.dp)
          .testTag("open_os_notification_settings_button")
      ) {
        Icon(imageVector = Icons.Default.Settings, contentDescription = null, tint = colors.cyan, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Android Sound & Banner Channel Settings", color = colors.cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun NotificationToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  switchTag: String
) {
  val colors = OceanTheme.colors
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
      Text(
        text = title,
        color = colors.textPrimary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold
      )
      Text(
        text = subtitle,
        color = colors.textSecondary,
        fontSize = 10.sp,
        lineHeight = 13.sp
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors = SwitchDefaults.colors(
        checkedThumbColor = colors.abyss,
        checkedTrackColor = colors.turquoise
      ),
      modifier = Modifier.testTag(switchTag)
    )
  }
}

@Composable
fun CallNotificationSettingsDialog(
  notificationSettings: CallNotificationSettings,
  escalationConfig: EscalationTriggerConfig,
  phonesConfig: BusinessPhonesConfig,
  onUpdateNotificationSettings: (CallNotificationSettings) -> Unit,
  onUpdateEscalationConfig: (Boolean, EscalationAlertChannel, String, String, Boolean) -> Unit,
  onFeedbackMessage: (String) -> Unit,
  onDismiss: () -> Unit
) {
  val colors = OceanTheme.colors
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.deduplicateHardwareKeyEvents(),
    containerColor = colors.abyss,
    title = null,
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .testTag("call_notification_settings_dialog")
      ) {
        CallNotificationSettingsCard(
          notificationSettings = notificationSettings,
          escalationConfig = escalationConfig,
          phonesConfig = phonesConfig,
          onUpdateNotificationSettings = onUpdateNotificationSettings,
          onUpdateEscalationConfig = onUpdateEscalationConfig,
          onFeedbackMessage = onFeedbackMessage
        )
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        colors = ButtonDefaults.buttonColors(containerColor = colors.turquoise),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
          .defaultMinSize(minHeight = 48.dp)
          .testTag("close_notification_settings_dialog_button")
      ) {
        Text("Done", color = colors.abyss, fontWeight = FontWeight.Bold)
      }
    }
  )
}
