package com.example.security

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

enum class BiometricHardwareStatus(val label: String) {
  READY("FaceID / Fingerprint Active"),
  NONE_ENROLLED("Not Enrolled"),
  NO_HARDWARE("No Biometric Hardware"),
  UNAVAILABLE("Sensor Unavailable"),
  SECURITY_UPDATE_REQUIRED("Security Update Required")
}

enum class BiometricRelockPolicy(
  val id: String,
  val label: String,
  val timeoutMillis: Long
) {
  IMMEDIATE_ON_BACKGROUND("immediate", "On Background", 0L),
  ONE_MINUTE("1m", "1 Min", 60_000L),
  FIVE_MINUTES("5m", "5 Min", 300_000L),
  MANUAL_ONLY("manual", "Manual Only", -1L);

  companion object {
    fun fromId(raw: String?): BiometricRelockPolicy {
      return entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) }
        ?: ONE_MINUTE
    }
  }
}

data class BiometricSecuritySettings(
  val lockCallLogs: Boolean = true,
  val lockAiSettings: Boolean = true,
  val allowDeviceCredential: Boolean = true,
  val requireUnlockOnLaunch: Boolean = false,
  val relockPolicy: BiometricRelockPolicy = BiometricRelockPolicy.ONE_MINUTE
)

object BiometricAuthManager {

  fun checkAvailability(
    context: Context,
    allowDeviceCredential: Boolean
  ): BiometricHardwareStatus {
    val manager = BiometricManager.from(context)
    val result = when {
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
        val authenticators = if (allowDeviceCredential) {
          BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
          BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        }
        manager.canAuthenticate(authenticators)
      }
      Build.VERSION.SDK_INT == Build.VERSION_CODES.Q -> {
        val authenticators = if (allowDeviceCredential) {
          BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
          BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        }
        manager.canAuthenticate(authenticators)
      }
      else -> {
        val bioStatus = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
        if (bioStatus == BiometricManager.BIOMETRIC_SUCCESS) {
          BiometricManager.BIOMETRIC_SUCCESS
        } else if (allowDeviceCredential) {
          val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
          if (km?.isDeviceSecure == true) {
            BiometricManager.BIOMETRIC_SUCCESS
          } else {
            bioStatus
          }
        } else {
          bioStatus
        }
      }
    }

    return when (result) {
      BiometricManager.BIOMETRIC_SUCCESS -> BiometricHardwareStatus.READY
      BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricHardwareStatus.NONE_ENROLLED
      BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
      BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED -> BiometricHardwareStatus.NO_HARDWARE
      BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> BiometricHardwareStatus.SECURITY_UPDATE_REQUIRED
      else -> BiometricHardwareStatus.UNAVAILABLE
    }
  }

  fun shouldRequireUnlock(
    isSectionProtected: Boolean,
    isSessionUnlocked: Boolean,
    lastUnlockedAtMillis: Long,
    settings: BiometricSecuritySettings,
    hardwareStatus: BiometricHardwareStatus,
    nowMillis: Long = System.currentTimeMillis()
  ): Boolean {
    if (!isSectionProtected) return false
    if (hardwareStatus != BiometricHardwareStatus.READY) return false
    if (!isSessionUnlocked) return true

    val timeout = settings.relockPolicy.timeoutMillis
    if (timeout > 0L && lastUnlockedAtMillis > 0L && (nowMillis - lastUnlockedAtMillis) > timeout) {
      return true
    }
    return false
  }

  fun isSessionTimedOut(
    isSessionUnlocked: Boolean,
    lastUnlockedAtMillis: Long,
    relockPolicy: BiometricRelockPolicy,
    nowMillis: Long = System.currentTimeMillis()
  ): Boolean {
    if (!isSessionUnlocked) return false
    val timeout = relockPolicy.timeoutMillis
    if (timeout <= 0L || lastUnlockedAtMillis <= 0L) return false
    return (nowMillis - lastUnlockedAtMillis) > timeout
  }

  fun shouldShowLaunchUnlockScreen(
    isSessionUnlocked: Boolean,
    lastUnlockedAtMillis: Long,
    settings: BiometricSecuritySettings,
    hardwareStatus: BiometricHardwareStatus,
    dismissedForSession: Boolean,
    nowMillis: Long = System.currentTimeMillis()
  ): Boolean {
    if (!settings.requireUnlockOnLaunch) return false
    if (!settings.lockCallLogs && !settings.lockAiSettings) return false
    if (hardwareStatus != BiometricHardwareStatus.READY) return false
    if (dismissedForSession) return false
    if (!isSessionUnlocked) return true
    return isSessionTimedOut(
      isSessionUnlocked = isSessionUnlocked,
      lastUnlockedAtMillis = lastUnlockedAtMillis,
      relockPolicy = settings.relockPolicy,
      nowMillis = nowMillis
    )
  }

  fun authenticate(
    activity: FragmentActivity,
    title: String,
    subtitle: String,
    description: String,
    allowDeviceCredential: Boolean,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
    onCancelled: () -> Unit = {}
  ) {
    val executor = ContextCompat.getMainExecutor(activity)
    val callback = object : BiometricPrompt.AuthenticationCallback() {
      override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
        super.onAuthenticationSucceeded(result)
        onSuccess()
      }

      override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
        super.onAuthenticationError(errorCode, errString)
        val isCancel = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
          errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
          errorCode == BiometricPrompt.ERROR_CANCELED
        if (isCancel) {
          onCancelled()
        } else {
          val msg = errString.toString().ifBlank { "Biometric authentication failed." }
          onError(msg)
        }
      }

      override fun onAuthenticationFailed() {
        super.onAuthenticationFailed()
        // System BiometricPrompt keeps UI open for retry; no hard failure yet.
      }
    }

    authenticateWithCallback(
      activity = activity,
      title = title,
      subtitle = subtitle,
      description = description,
      allowDeviceCredential = allowDeviceCredential,
      callback = callback,
      onError = onError
    )
  }

  fun authenticateWithCallback(
    activity: FragmentActivity,
    title: String,
    subtitle: String,
    description: String,
    allowDeviceCredential: Boolean,
    callback: BiometricPrompt.AuthenticationCallback,
    onError: (String) -> Unit = {}
  ) {
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(activity, executor, callback)
    val infoBuilder = BiometricPrompt.PromptInfo.Builder()
      .setTitle(title)
      .setSubtitle(subtitle)
      .setDescription(description)
      .setConfirmationRequired(false)

    when {
      allowDeviceCredential && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
        infoBuilder.setAllowedAuthenticators(
          BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
      }
      allowDeviceCredential && Build.VERSION.SDK_INT == Build.VERSION_CODES.Q -> {
        infoBuilder.setAllowedAuthenticators(
          BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
      }
      allowDeviceCredential -> {
        @Suppress("DEPRECATION")
        infoBuilder.setDeviceCredentialAllowed(true)
      }
      else -> {
        infoBuilder.setAllowedAuthenticators(
          BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        )
        infoBuilder.setNegativeButtonText("Cancel")
      }
    }

    try {
      prompt.authenticate(infoBuilder.build())
    } catch (e: Exception) {
      val msg = e.localizedMessage ?: "Unable to launch biometric prompt."
      callback.onAuthenticationError(BiometricPrompt.ERROR_HW_UNAVAILABLE, msg)
      onError(msg)
    }
  }

  fun createEnrollBiometricIntent(): Intent {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
        putExtra(
          Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
          BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        )
      }
    } else {
      Intent(Settings.ACTION_SECURITY_SETTINGS)
    }
  }
}
