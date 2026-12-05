package com.example.ui.components

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.security.BiometricAuthManager
import com.example.security.BiometricHardwareStatus
import com.example.security.BiometricRelockPolicy
import com.example.security.BiometricSecuritySettings
import com.example.ui.theme.OceanTheme

@Composable
fun BiometricLockGate(
  title: String,
  subtitle: String,
  hardwareStatus: BiometricHardwareStatus,
  errorMessage: String?,
  onUnlockWithBiometrics: () -> Unit,
  modifier: Modifier = Modifier,
  inlineCard: Boolean = false,
  testTagPrefix: String = "biometric_gate"
) {
  val colors = OceanTheme.colors
  val context = LocalContext.current

  val cardContent: @Composable () -> Unit = {
    Card(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("${testTagPrefix}_card"),
      shape = RoundedCornerShape(22.dp),
      colors = CardDefaults.cardColors(containerColor = colors.deepBlue),
      border = BorderStroke(1.5.dp, colors.turquoise.copy(alpha = 0.65f))
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Surface(
          shape = CircleShape,
          color = colors.turquoise.copy(alpha = 0.16f),
          border = BorderStroke(1.5.dp, colors.turquoise.copy(alpha = 0.65f)),
          modifier = Modifier.size(68.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.Fingerprint,
              contentDescription = "Biometric Authentication Lock",
              tint = colors.turquoise,
              modifier = Modifier.size(38.dp)
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(8.dp),
          color = colors.card
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Icon(
              imageVector = Icons.Default.Lock,
              contentDescription = null,
              tint = colors.goldenSun,
              modifier = Modifier.size(14.dp)
            )
            Text(
              text = "BIOMETRIC SHIELD ACTIVE",
              color = colors.goldenSun,
              fontSize = 10.sp,
              fontWeight = FontWeight.ExtraBold,
              letterSpacing = 0.8.sp
            )
          }
        }

        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = colors.textPrimary,
          fontWeight = FontWeight.ExtraBold,
          textAlign = TextAlign.Center
        )

        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = colors.textSecondary,
          textAlign = TextAlign.Center,
          lineHeight = 18.sp
        )

        if (!errorMessage.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.coralAlert.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, colors.coralAlert.copy(alpha = 0.6f)),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("biometric_gate_error")
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = "Authentication error",
                tint = colors.coralAlert,
                modifier = Modifier.size(18.dp)
              )
              Text(
                text = errorMessage,
                color = colors.textPrimary,
                fontSize = 12.sp,
                lineHeight = 16.sp
              )
            }
          }
        }

        if (hardwareStatus == BiometricHardwareStatus.NONE_ENROLLED) {
          OutlinedButton(
            onClick = {
              try {
                context.startActivity(BiometricAuthManager.createEnrollBiometricIntent())
              } catch (_: Exception) {
                try {
                  context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                } catch (_: Exception) {
                }
              }
            },
            border = BorderStroke(1.dp, colors.goldenSun),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .defaultMinSize(minHeight = 48.dp)
              .testTag("biometric_enroll_settings_button")
          ) {
            Icon(
              imageVector = Icons.Default.Settings,
              contentDescription = null,
              tint = colors.goldenSun,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Enroll FaceID / Fingerprint in Settings",
              color = colors.goldenSun,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp
            )
          }
        }

        Button(
          onClick = onUnlockWithBiometrics,
          colors = ButtonDefaults.buttonColors(containerColor = colors.turquoise),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .testTag("biometric_unlock_button")
        ) {
          Icon(
            imageVector = Icons.Default.Fingerprint,
            contentDescription = null,
            tint = colors.abyss,
            modifier = Modifier.size(20.dp)
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Unlock with FaceID / Fingerprint",
            color = colors.abyss,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 13.sp
          )
        }
      }
    }
  }

  if (inlineCard) {
    Box(modifier = modifier.fillMaxWidth()) {
      cardContent()
    }
  } else {
    Box(
      modifier = modifier
        .fillMaxSize()
        .background(colors.abyss)
        .verticalScroll(rememberScrollState())
        .padding(20.dp),
      contentAlignment = Alignment.Center
    ) {
      cardContent()
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BiometricSecurityCard(
  settings: BiometricSecuritySettings,
  hardwareStatus: BiometricHardwareStatus,
  isSessionUnlocked: Boolean,
  onUpdateSettings: (BiometricSecuritySettings) -> Unit,
  onLockNow: () -> Unit,
  onVerifyNow: () -> Unit,
  modifier: Modifier = Modifier
) {
  val colors = OceanTheme.colors
  val context = LocalContext.current
  val isReady = hardwareStatus == BiometricHardwareStatus.READY
  val statusColor = when (hardwareStatus) {
    BiometricHardwareStatus.READY -> colors.seaGreen
    BiometricHardwareStatus.NONE_ENROLLED -> colors.goldenSun
    else -> colors.coralAlert
  }

  Card(
    modifier = modifier
      .fillMaxWidth()
      .testTag("biometric_security_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = colors.deepBlue),
    border = BorderStroke(
      1.dp,
      if (isReady) colors.turquoise.copy(alpha = 0.65f) else colors.goldenSun.copy(alpha = 0.55f)
    )
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Surface(
          shape = CircleShape,
          color = statusColor.copy(alpha = 0.18f),
          modifier = Modifier.size(40.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.Security,
              contentDescription = "Biometric Security Settings",
              tint = statusColor,
              modifier = Modifier.size(22.dp)
            )
          }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Biometric App Lock (FaceID / Fingerprint)",
            color = colors.textPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
          )
          Text(
            text = "Protect call logs, transcripts, and AI receptionist settings",
            color = colors.cyan,
            fontSize = 11.sp
          )
        }
      }

      // Status Chips Row
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = statusColor.copy(alpha = 0.16f),
          modifier = Modifier.testTag("biometric_hardware_status_badge")
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
          ) {
            Icon(
              imageVector = if (isReady) Icons.Default.VerifiedUser else Icons.Default.Warning,
              contentDescription = null,
              tint = statusColor,
              modifier = Modifier.size(14.dp)
            )
            Text(
              text = hardwareStatus.label,
              color = statusColor,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(8.dp),
          color = colors.card,
          modifier = Modifier.testTag("biometric_session_status_badge")
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
          ) {
            Icon(
              imageVector = if (isSessionUnlocked) Icons.Default.LockOpen else Icons.Default.Lock,
              contentDescription = null,
              tint = if (isSessionUnlocked) colors.seaGreen else colors.goldenSun,
              modifier = Modifier.size(14.dp)
            )
            Text(
              text = if (isSessionUnlocked) "Session Unlocked" else "Session Locked",
              color = if (isSessionUnlocked) colors.seaGreen else colors.goldenSun,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold
            )
          }
        }
      }

      if (hardwareStatus == BiometricHardwareStatus.NONE_ENROLLED) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = colors.goldenSun.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, colors.goldenSun.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = "No Fingerprint, Face Unlock, or Screen Lock enrolled on this device yet. Enroll in Android Security Settings to activate biometric locking.",
            color = colors.textPrimary,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(10.dp)
          )
        }
      }

      // Toggle: Lock Call Logs & Analytics
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Protect Call Logs, Trends & Exports",
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
          )
          Text(
            text = "Requires FaceID / Fingerprint before viewing Call Dashboard",
            color = colors.textSecondary,
            fontSize = 11.sp
          )
        }
        Switch(
          checked = settings.lockCallLogs,
          onCheckedChange = { checked ->
            onUpdateSettings(settings.copy(lockCallLogs = checked))
          },
          colors = SwitchDefaults.colors(
            checkedThumbColor = colors.abyss,
            checkedTrackColor = colors.turquoise,
            uncheckedThumbColor = colors.textSecondary,
            uncheckedTrackColor = colors.card
          ),
          modifier = Modifier.testTag("biometric_lock_calls_switch")
        )
      }

      // Toggle: Lock AI Receptionist Settings
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Protect AI Receptionist Settings",
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
          )
          Text(
            text = "Requires verification for API keys, triggers, voice & phone rules",
            color = colors.textSecondary,
            fontSize = 11.sp
          )
        }
        Switch(
          checked = settings.lockAiSettings,
          onCheckedChange = { checked ->
            onUpdateSettings(settings.copy(lockAiSettings = checked))
          },
          colors = SwitchDefaults.colors(
            checkedThumbColor = colors.abyss,
            checkedTrackColor = colors.turquoise,
            uncheckedThumbColor = colors.textSecondary,
            uncheckedTrackColor = colors.card
          ),
          modifier = Modifier.testTag("biometric_lock_ai_settings_switch")
        )
      }

      // Toggle: Opt-in Require Biometric Unlock on App Launch
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Require Unlock on App Launch",
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
          )
          Text(
            text = "Open the UnlockReceptionist BiometricPrompt guard immediately when the app starts",
            color = colors.textSecondary,
            fontSize = 11.sp
          )
        }
        Switch(
          checked = settings.requireUnlockOnLaunch,
          onCheckedChange = { checked ->
            onUpdateSettings(settings.copy(requireUnlockOnLaunch = checked))
          },
          colors = SwitchDefaults.colors(
            checkedThumbColor = colors.abyss,
            checkedTrackColor = colors.turquoise,
            uncheckedThumbColor = colors.textSecondary,
            uncheckedTrackColor = colors.card
          ),
          modifier = Modifier.testTag("biometric_launch_opt_in_switch")
        )
      }

      // Toggle: Allow Device PIN/Pattern/Password Fallback
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Allow PIN / Pattern / Password Fallback",
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
          )
          Text(
            text = "Let Android screen lock act as backup when biometrics aren't recognized",
            color = colors.textSecondary,
            fontSize = 11.sp
          )
        }
        Switch(
          checked = settings.allowDeviceCredential,
          onCheckedChange = { checked ->
            onUpdateSettings(settings.copy(allowDeviceCredential = checked))
          },
          colors = SwitchDefaults.colors(
            checkedThumbColor = colors.abyss,
            checkedTrackColor = colors.seaGreen,
            uncheckedThumbColor = colors.textSecondary,
            uncheckedTrackColor = colors.card
          ),
          modifier = Modifier.testTag("biometric_device_credential_switch")
        )
      }

      // Auto-Relock Policy Chips
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "Auto-Re-Lock Timeout:",
          color = colors.textSecondary,
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold
        )
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          BiometricRelockPolicy.entries.forEach { policy ->
            val selected = settings.relockPolicy == policy
            FilterChip(
              selected = selected,
              onClick = { onUpdateSettings(settings.copy(relockPolicy = policy)) },
              label = {
                Text(
                  text = policy.label,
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
              modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .testTag("biometric_relock_${policy.id}")
            )
          }
        }
      }

      // Bottom Actions
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        OutlinedButton(
          onClick = onLockNow,
          border = BorderStroke(1.dp, colors.goldenSun.copy(alpha = 0.75f)),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .weight(1f)
            .defaultMinSize(minHeight = 48.dp)
            .testTag("biometric_lock_now_button")
        ) {
          Icon(
            imageVector = Icons.Default.Lock,
            contentDescription = null,
            tint = colors.goldenSun,
            modifier = Modifier.size(16.dp)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "Lock Now",
            color = colors.goldenSun,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
        }

        Button(
          onClick = {
            if (isReady) {
              onVerifyNow()
            } else {
              try {
                context.startActivity(BiometricAuthManager.createEnrollBiometricIntent())
              } catch (_: Exception) {
                try {
                  context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                } catch (_: Exception) {
                }
              }
            }
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = if (isReady) colors.teal else colors.goldenSun
          ),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .weight(1f)
            .defaultMinSize(minHeight = 48.dp)
            .testTag("biometric_verify_or_enroll_button")
        ) {
          Icon(
            imageVector = if (isReady) Icons.Default.Fingerprint else Icons.Default.Settings,
            contentDescription = null,
            tint = if (isReady) Color.White else colors.abyss,
            modifier = Modifier.size(16.dp)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = if (isReady) "Verify Now" else "Enroll Biometrics",
            color = if (isReady) Color.White else colors.abyss,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }
    }
  }
}
