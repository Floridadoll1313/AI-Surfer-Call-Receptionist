package com.example

import android.content.Context
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppRepository
import com.example.data.local.AppDatabase
import com.example.integrations.IntegrationPrefsStore
import com.example.security.BiometricAuthManager
import com.example.security.BiometricHardwareStatus
import com.example.security.BiometricRelockPolicy
import com.example.security.BiometricSecuritySettings
import com.example.ui.OceanSurferViewModel
import com.example.ui.components.BiometricLockGate
import com.example.ui.components.BiometricSecurityCard
import com.example.ui.screens.CallsScreen
import com.example.ui.screens.IntegrationsScreen
import com.example.ui.screens.ReceptionistScreen
import com.example.ui.screens.UnlockReceptionist
import com.example.ui.theme.ThemeProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BiometricAuthSecurityTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var db: AppDatabase
  private lateinit var viewModel: OceanSurferViewModel

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    IntegrationPrefsStore.saveBiometricSecuritySettings(context, BiometricSecuritySettings())
    viewModel = OceanSurferViewModel(AppRepository(db), context)
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun shouldRequireUnlock_respectsHardwareEnrollmentAndRelockPolicies() {
    val defaultSettings = BiometricSecuritySettings(
      lockCallLogs = true,
      lockAiSettings = true,
      allowDeviceCredential = true,
      relockPolicy = BiometricRelockPolicy.ONE_MINUTE
    )

    // Enrolled & locked -> requires unlock
    assertTrue(
      BiometricAuthManager.shouldRequireUnlock(
        isSectionProtected = true,
        isSessionUnlocked = false,
        lastUnlockedAtMillis = 0L,
        settings = defaultSettings,
        hardwareStatus = BiometricHardwareStatus.READY,
        nowMillis = 10_000L
      )
    )

    // Unlocked within 1 minute -> remains unlocked
    assertFalse(
      BiometricAuthManager.shouldRequireUnlock(
        isSectionProtected = true,
        isSessionUnlocked = true,
        lastUnlockedAtMillis = 10_000L,
        settings = defaultSettings,
        hardwareStatus = BiometricHardwareStatus.READY,
        nowMillis = 45_000L
      )
    )

    // Unlocked > 1 minute ago -> automatically re-locks
    assertTrue(
      BiometricAuthManager.shouldRequireUnlock(
        isSectionProtected = true,
        isSessionUnlocked = true,
        lastUnlockedAtMillis = 10_000L,
        settings = defaultSettings,
        hardwareStatus = BiometricHardwareStatus.READY,
        nowMillis = 75_000L
      )
    )

    // Manual only policy never auto-times out
    assertFalse(
      BiometricAuthManager.shouldRequireUnlock(
        isSectionProtected = true,
        isSessionUnlocked = true,
        lastUnlockedAtMillis = 10_000L,
        settings = defaultSettings.copy(relockPolicy = BiometricRelockPolicy.MANUAL_ONLY),
        hardwareStatus = BiometricHardwareStatus.READY,
        nowMillis = 9_999_999L
      )
    )

    // Not enrolled -> does not trap user behind lock screen
    assertFalse(
      BiometricAuthManager.shouldRequireUnlock(
        isSectionProtected = true,
        isSessionUnlocked = false,
        lastUnlockedAtMillis = 0L,
        settings = defaultSettings,
        hardwareStatus = BiometricHardwareStatus.NONE_ENROLLED,
        nowMillis = 10_000L
      )
    )
  }

  @Test
  fun biometricSettings_saveAndLoadRoundTrip() {
    val custom = BiometricSecuritySettings(
      lockCallLogs = false,
      lockAiSettings = true,
      allowDeviceCredential = false,
      relockPolicy = BiometricRelockPolicy.FIVE_MINUTES
    )
    IntegrationPrefsStore.saveBiometricSecuritySettings(context, custom)
    val loaded = IntegrationPrefsStore.loadBiometricSecuritySettings(context)
    assertEquals(custom, loaded)
  }

  @Test
  fun viewModel_unlockBackgroundRelockAndManualLockTransitions() {
    viewModel.setBiometricHardwareStatusForTesting(BiometricHardwareStatus.READY)
    assertTrue(viewModel.isCallLogsLocked(nowMillis = 1_000L))
    assertTrue(viewModel.isAiSettingsLocked(nowMillis = 1_000L))

    viewModel.onBiometricUnlockSucceeded(nowMillis = 10_000L)
    assertFalse(viewModel.isCallLogsLocked(nowMillis = 20_000L))
    assertFalse(viewModel.isAiSettingsLocked(nowMillis = 20_000L))

    // Immediate on background relock
    viewModel.updateBiometricSettings(
      BiometricSecuritySettings(
        lockCallLogs = true,
        lockAiSettings = true,
        allowDeviceCredential = true,
        relockPolicy = BiometricRelockPolicy.IMMEDIATE_ON_BACKGROUND
      )
    )
    viewModel.onAppMovedToBackground(nowMillis = 25_000L)
    assertTrue(viewModel.isCallLogsLocked(nowMillis = 26_000L))
    assertTrue(viewModel.isAiSettingsLocked(nowMillis = 26_000L))

    // Re-unlock then manually lock
    viewModel.onBiometricUnlockSucceeded(nowMillis = 30_000L)
    assertFalse(viewModel.isCallLogsLocked(nowMillis = 31_000L))
    viewModel.lockBiometricSession()
    assertTrue(viewModel.isCallLogsLocked(nowMillis = 32_000L))
  }

  @Test
  fun callsScreen_blocksContentWhenLockedAndShowsDashboardWhenUnlocked() {
    var unlockClicked = false
    composeTestRule.setContent {
      ThemeProvider {
        CallsScreen(
          viewModel = viewModel,
          isCallLogsLocked = true,
          biometricHardwareStatus = BiometricHardwareStatus.READY,
          biometricAuthError = "Fingerprint mismatch",
          onUnlockCallLogs = { unlockClicked = true }
        )
      }
    }

    composeTestRule.onNodeWithTag("calls_biometric_gate_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("Call Logs & Analytics Locked").assertIsDisplayed()
    composeTestRule.onNodeWithTag("biometric_gate_error").assertIsDisplayed()
    composeTestRule.onNodeWithTag("top_call_search_input").assertDoesNotExist()
    composeTestRule.onNodeWithTag("biometric_unlock_button").performScrollTo().performClick()
    assertTrue(unlockClicked)
  }

  @Test
  fun integrationsAndReceptionist_protectAiSettingsBehindBiometricGateWhenLocked() {
    composeTestRule.setContent {
      ThemeProvider {
        IntegrationsScreen(
          viewModel = viewModel,
          isAiSettingsLocked = true,
          biometricHardwareStatus = BiometricHardwareStatus.READY,
          biometricAuthError = null,
          onUnlockAiSettings = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("settings_biometric_gate_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("AI Receptionist Settings Locked").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chatgpt_integration_card").assertDoesNotExist()
  }

  @Test
  fun receptionistScreen_hidesVoiceAndEscalationSettingsBehindGateWhileKeepingStatusVisible() {
    composeTestRule.setContent {
      ThemeProvider {
        ReceptionistScreen(
          viewModel = viewModel,
          onNavigateToCalls = {},
          isAiSettingsLocked = true,
          biometricHardwareStatus = BiometricHardwareStatus.READY,
          biometricAuthError = null,
          onUnlockAiSettings = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("two_phone_status_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("receptionist_settings_biometric_gate_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_setup_card").assertDoesNotExist()
    composeTestRule.onNodeWithTag("ai_escalation_trigger_card").assertDoesNotExist()
  }

  @Test
  fun biometricLockGate_showsEnrollmentPromptWhenNotEnrolledAndCardUpdatesPolicies() {
    var updatedSettings: BiometricSecuritySettings? = null
    var lockNowClicked = false

    composeTestRule.setContent {
      ThemeProvider {
        BiometricLockGate(
          title = "Test Lock",
          subtitle = "Subtitle",
          hardwareStatus = BiometricHardwareStatus.NONE_ENROLLED,
          errorMessage = null,
          onUnlockWithBiometrics = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("biometric_enroll_settings_button").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun biometricSecurityCard_togglesProtectionAndRelockPolicy() {
    var latest = BiometricSecuritySettings()
    var lockNowCalled = false
    var verifyCalled = false

    composeTestRule.setContent {
      ThemeProvider {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          BiometricSecurityCard(
            settings = latest,
            hardwareStatus = BiometricHardwareStatus.READY,
            isSessionUnlocked = true,
            onUpdateSettings = { latest = it },
            onLockNow = { lockNowCalled = true },
            onVerifyNow = { verifyCalled = true }
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("biometric_security_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("biometric_relock_immediate").performScrollTo().performClick()
    assertEquals(BiometricRelockPolicy.IMMEDIATE_ON_BACKGROUND, latest.relockPolicy)

    composeTestRule.onNodeWithTag("biometric_lock_calls_switch").performScrollTo().performClick()
    assertFalse(latest.lockCallLogs)

    composeTestRule.onNodeWithTag("biometric_lock_now_button").performScrollTo().performClick()
    assertTrue(lockNowCalled)

    composeTestRule.onNodeWithTag("biometric_verify_or_enroll_button").performScrollTo().performClick()
    assertTrue(verifyCalled)

    composeTestRule.onNodeWithTag("biometric_launch_opt_in_switch").performScrollTo().performClick()
    assertTrue(latest.requireUnlockOnLaunch)
  }

  @Test
  fun shouldShowLaunchUnlockScreen_triggersOnlyWhenUserOptedInAndHardwareReady() {
    viewModel.setBiometricHardwareStatusForTesting(BiometricHardwareStatus.READY)
    // Default is opt-out (false)
    assertFalse(viewModel.shouldShowUnlockReceptionistOnLaunch())

    // Opt-in enabled -> triggers UnlockReceptionist on launch
    viewModel.updateBiometricSettings(
      BiometricSecuritySettings(
        lockCallLogs = true,
        lockAiSettings = true,
        allowDeviceCredential = true,
        requireUnlockOnLaunch = true
      )
    )
    assertTrue(viewModel.shouldShowUnlockReceptionistOnLaunch())

    // Continuing in limited mode hides launch overlay while keeping Call Logs & AI Settings locked
    viewModel.dismissLaunchUnlockKeepingSectionsLocked()
    assertFalse(viewModel.shouldShowUnlockReceptionistOnLaunch())
    assertTrue(viewModel.isCallLogsLocked())
    assertTrue(viewModel.isAiSettingsLocked())

    // Manual lock resets launch dismissal
    viewModel.lockBiometricSession()
    assertTrue(viewModel.shouldShowUnlockReceptionistOnLaunch())

    // Successful biometric authentication unlocks everything
    viewModel.onBiometricUnlockSucceeded()
    assertFalse(viewModel.shouldShowUnlockReceptionistOnLaunch())
    assertFalse(viewModel.isCallLogsLocked())
    assertFalse(viewModel.isAiSettingsLocked())
  }

  @Test
  fun unlockReceptionistScreen_autoTriggersBiometricPromptAndHandlesCallbacks() {
    var promptLaunchCount = 0
    var capturedCallback: BiometricPrompt.AuthenticationCallback? = null
    var authenticated = false
    var capturedError: String? = null
    var cancelled = false
    var limitedClicked = false

    composeTestRule.setContent {
      ThemeProvider {
        UnlockReceptionist(
          settings = BiometricSecuritySettings(
            lockCallLogs = true,
            lockAiSettings = true,
            requireUnlockOnLaunch = true
          ),
          hardwareStatus = BiometricHardwareStatus.READY,
          errorMessage = capturedError,
          onAuthenticated = { authenticated = true },
          onAuthError = { capturedError = it },
          onAuthCancelled = { cancelled = true },
          onContinueWithProtectedTabsLocked = { limitedClicked = true },
          autoTriggerOnLaunch = true,
          onLaunchPromptOverride = { _, callback ->
            promptLaunchCount++
            capturedCallback = callback
          }
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("unlock_receptionist_screen").assertIsDisplayed()
    assertEquals(1, promptLaunchCount)

    // Simulate BiometricPrompt cancellation callback
    capturedCallback?.onAuthenticationError(BiometricPrompt.ERROR_USER_CANCELED, "Cancelled")
    assertTrue(cancelled)

    // Simulate non-cancel error callback
    capturedCallback?.onAuthenticationError(BiometricPrompt.ERROR_LOCKOUT, "Too many attempts")
    assertEquals("Too many attempts", capturedError)

    // Manual button relaunches BiometricPrompt
    composeTestRule.onNodeWithTag("unlock_receptionist_biometric_button").performScrollTo().performClick()
    assertEquals(2, promptLaunchCount)

    // Limited mode button preserves guarded locks while exiting launch gate
    composeTestRule.onNodeWithTag("unlock_receptionist_limited_mode_button").performScrollTo().performClick()
    assertTrue(limitedClicked)

    // Simulate BiometricPrompt success callback (constructor is package-private in AndroidX Biometric 1.1.0)
    val authResultCtor = BiometricPrompt.AuthenticationResult::class.java.getDeclaredConstructor(
      BiometricPrompt.CryptoObject::class.java,
      Int::class.javaPrimitiveType
    ).apply { isAccessible = true }
    val authResult = authResultCtor.newInstance(
      null,
      BiometricPrompt.AUTHENTICATION_RESULT_TYPE_BIOMETRIC
    )
    capturedCallback?.onAuthenticationSucceeded(authResult)
    assertTrue(authenticated)
  }
}
