package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.example.security.BiometricAuthManager
import com.example.security.BiometricHardwareStatus
import com.example.security.BiometricSecuritySettings
import com.example.ui.components.OceanWaveHeader
import com.example.ui.theme.OceanTheme

@Composable
fun UnlockReceptionist(
  settings: BiometricSecuritySettings,
  hardwareStatus: BiometricHardwareStatus,
  errorMessage: String?,
  onAuthenticated: () -> Unit,
  onAuthError: (String) -> Unit,
  onAuthCancelled: () -> Unit,
  modifier: Modifier = Modifier,
  onContinueWithProtectedTabsLocked: (() -> Unit)? = null,
  autoTriggerOnLaunch: Boolean = true,
  onLaunchPromptOverride: ((FragmentActivity?, BiometricPrompt.AuthenticationCallback) -> Unit)? = null
) {
  val colors = OceanTheme.colors
  val context = LocalContext.current
  val hostActivity = context as? FragmentActivity

  val launchBiometricPrompt = remember(
    hostActivity,
    settings,
    onAuthenticated,
    onAuthError,
    onAuthCancelled,
    onLaunchPromptOverride
  ) {
    {
      val callback = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
          super.onAuthenticationSucceeded(result)
          onAuthenticated()
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
          super.onAuthenticationError(errorCode, errString)
          val isCancel = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
            errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
            errorCode == BiometricPrompt.ERROR_CANCELED
          if (isCancel) {
            onAuthCancelled()
          } else {
            onAuthError(errString.toString().ifBlank { "Biometric authentication failed." })
          }
        }
      }

      if (onLaunchPromptOverride != null) {
        onLaunchPromptOverride(hostActivity, callback)
      } else if (hostActivity == null) {
        onAuthError("BiometricPrompt requires a FragmentActivity host.")
      } else {
        BiometricAuthManager.authenticateWithCallback(
          activity = hostActivity,
          title = "Unlock AI Receptionist",
          subtitle = "Verify FaceID or Fingerprint to access Call Logs & AI Settings",
          description = "Ocean Tide Drop AI Surfer guards call logs, recordings, AI API keys, and alert rules with BiometricPrompt.",
          allowDeviceCredential = settings.allowDeviceCredential,
          callback = callback
        )
      }
    }
  }

  var hasTriggeredLaunchPrompt by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(autoTriggerOnLaunch, hardwareStatus) {
    if (autoTriggerOnLaunch &&
      !hasTriggeredLaunchPrompt &&
      hardwareStatus == BiometricHardwareStatus.READY
    ) {
      hasTriggeredLaunchPrompt = true
      launchBiometricPrompt()
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          colors = listOf(colors.abyss, colors.deepBlue, colors.abyss)
        )
      )
      .systemBarsPadding()
      .testTag("unlock_receptionist_screen")
  ) {
    OceanWaveHeader(
      title = "Unlock Receptionist",
      subtitle = "BiometricPrompt Guard • Call Logs & AI Settings"
    )

    Box(
      modifier = Modifier
        .fillMaxWidth()
        .weight(1f)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 18.dp),
      contentAlignment = Alignment.Center
    ) {
      Card(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 520.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = colors.deepBlue),
        border = BorderStroke(1.5.dp, colors.turquoise.copy(alpha = 0.65f))
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          Surface(
            shape = CircleShape,
            color = colors.turquoise.copy(alpha = 0.16f),
            border = BorderStroke(1.5.dp, colors.turquoise.copy(alpha = 0.7f)),
            modifier = Modifier.size(74.dp)
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Default.Fingerprint,
                contentDescription = "Unlock Receptionist with Biometrics",
                tint = colors.turquoise,
                modifier = Modifier.size(42.dp)
              )
            }
          }

          Surface(
            shape = RoundedCornerShape(8.dp),
            color = colors.card
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              Icon(
                imageVector = Icons.Default.Shield,
                contentDescription = null,
                tint = colors.seaGreen,
                modifier = Modifier.size(14.dp)
              )
              Text(
                text = "BIOMETRICPROMPT VAULT",
                color = colors.seaGreen,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp
              )
            }
          }

          Text(
            text = "Verify Identity to Continue",
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center
          )

          Text(
            text = "FaceID, Fingerprint, or Android screen lock is required to unlock protected receptionist tools on launch.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            lineHeight = 18.sp
          )

          Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.card,
            border = BorderStroke(1.dp, colors.teal.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              GuardedAreaRow(
                icon = Icons.Default.PhoneInTalk,
                title = "Call Logs, Transcripts & Trends",
                isProtected = settings.lockCallLogs,
                accentColor = colors.turquoise
              )
              GuardedAreaRow(
                icon = Icons.Default.Tune,
                title = "AI Receptionist & Alert Settings",
                isProtected = settings.lockAiSettings,
                accentColor = colors.cyan
              )
            }
          }

          if (!errorMessage.isNullOrBlank()) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = colors.coralAlert.copy(alpha = 0.16f),
              border = BorderStroke(1.dp, colors.coralAlert.copy(alpha = 0.65f)),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("unlock_receptionist_error")
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.Warning,
                  contentDescription = "Biometric authentication error",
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
                .testTag("unlock_receptionist_enroll_button")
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
            onClick = launchBiometricPrompt,
            colors = ButtonDefaults.buttonColors(containerColor = colors.turquoise),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .defaultMinSize(minHeight = 48.dp)
              .testTag("unlock_receptionist_biometric_button")
          ) {
            Icon(
              imageVector = Icons.Default.Fingerprint,
              contentDescription = null,
              tint = colors.abyss,
              modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Unlock Receptionist",
              color = colors.abyss,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 14.sp
            )
          }

          if (onContinueWithProtectedTabsLocked != null) {
            OutlinedButton(
              onClick = onContinueWithProtectedTabsLocked,
              border = BorderStroke(1.dp, colors.teal.copy(alpha = 0.65f)),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("unlock_receptionist_limited_mode_button")
            ) {
              Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(16.dp)
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Continue with Call Logs & AI Settings Locked",
                color = colors.textSecondary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
              )
            }
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(8.dp))
  }
}

@Composable
private fun GuardedAreaRow(
  icon: ImageVector,
  title: String,
  isProtected: Boolean,
  accentColor: Color
) {
  val colors = OceanTheme.colors
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Surface(
      shape = CircleShape,
      color = accentColor.copy(alpha = 0.16f),
      modifier = Modifier.size(32.dp)
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(17.dp)
        )
      }
    }
    Text(
      text = title,
      color = colors.textPrimary,
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.weight(1f)
    )
    Surface(
      shape = RoundedCornerShape(6.dp),
      color = if (isProtected) colors.goldenSun.copy(alpha = 0.18f) else colors.deepBlue
    ) {
      Text(
        text = if (isProtected) "GUARDED" else "OPEN",
        color = if (isProtected) colors.goldenSun else colors.textSecondary,
        fontSize = 10.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
      )
    }
  }
}
