package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.LockoutPolicy
import com.example.core.security.PinHashManager
import com.example.core.security.SecuritySettingsConfig
import com.example.data.local.preferences.UserPreferencesRepository
import com.example.ui.phase7.AppLockViewModel
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class SecurityHardeningTest {

  private lateinit var context: Context
  private lateinit var tempDir: File
  private val testDispatcher = UnconfinedTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    context = ApplicationProvider.getApplicationContext()
    tempDir = Files.createTempDirectory("birr_sec_test").toFile()
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
    tempDir.deleteRecursively()
  }

  @Test
  fun `pbkdf2 pin hashing uses unique random salts and constant-time verification`() {
    assertTrue(PinHashManager.isValidPinFormat("2580"))
    assertTrue(PinHashManager.isValidPinFormat("123456"))
    assertFalse(PinHashManager.isValidPinFormat("123"))
    assertFalse(PinHashManager.isValidPinFormat("12345678"))
    assertFalse(PinHashManager.isValidPinFormat("12ab"))

    val rec1 = PinHashManager.hashPin("2580")
    val rec2 = PinHashManager.hashPin("2580")

    assertNotEquals("Salts must be random per hash", rec1.saltB64, rec2.saltB64)
    assertNotEquals("Salted hashes must differ", rec1.hashB64, rec2.hashB64)
    assertFalse("Hash must never equal raw PIN", rec1.hashB64.contains("2580"))

    assertTrue(PinHashManager.verifyPin("2580", rec1.hashB64, rec1.saltB64))
    assertTrue(PinHashManager.verifyPin("2580", rec2.hashB64, rec2.saltB64))
    assertFalse(PinHashManager.verifyPin("9999", rec1.hashB64, rec1.saltB64))
  }

  @Test
  fun `lockout policy enforces 5-attempt cooldown and auto-lock timeout thresholds`() {
    val t0 = 1_700_000_000_000L
    var count = 0
    repeat(4) {
      val outcome = LockoutPolicy.evaluateFailedAttempt(count, t0)
      assertFalse(outcome.triggeredLockout)
      count = outcome.failedCount
    }
    val fifth = LockoutPolicy.evaluateFailedAttempt(count, t0)
    assertTrue(fifth.triggeredLockout)
    assertEquals(5, fifth.failedCount)
    assertEquals(30, LockoutPolicy.remainingCooldownSeconds(fifth.lockoutUntilMillis, t0))
    assertEquals(15, LockoutPolicy.remainingCooldownSeconds(fifth.lockoutUntilMillis, t0 + 15_000L))
    assertEquals(0, LockoutPolicy.remainingCooldownSeconds(fifth.lockoutUntilMillis, t0 + 30_000L))

    val cfg =
      SecuritySettingsConfig(
        appLockEnabled = true,
        pinHashB64 = "hash",
        pinSaltB64 = "salt",
        autoLockTimeoutSeconds = 30,
      )
    assertFalse(LockoutPolicy.shouldAutoLockOnResume(cfg, t0, t0 + 10_000L))
    assertTrue(LockoutPolicy.shouldAutoLockOnResume(cfg, t0, t0 + 30_000L))
    assertFalse(LockoutPolicy.shouldAutoLockOnResume(cfg.copy(appLockEnabled = false), t0, t0 + 99_000L))
  }

  @Test
  fun `app lock viewmodel locks on cold start, handles 5-try lockout, unlocks with valid pin, and auto-locks`() =
    runBlocking {
      val dsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
      try {
        val dataStore =
          PreferenceDataStoreFactory.create(
            scope = dsScope,
            produceFile = { File(tempDir, "sec.preferences_pb") },
          )
        val prefs = UserPreferencesRepository(dataStore)
        prefs.saveAppPin("2580", enableAppLock = true)
        prefs.setFlagSecureEnabled(true)
        prefs.setAutoLockTimeoutSeconds(30)

        val stored = prefs.securitySettings.first()
        assertTrue(stored.appLockEnabled)
        assertTrue(stored.flagSecureEnabled)
        assertTrue(stored.hasPinConfigured)

        val vm = AppLockViewModel(prefs)
        val loadedState = withTimeout(5_000L) { vm.uiState.first { it.hasLoadedSettings } }
        assertTrue("Settings should load from DataStore", loadedState.hasLoadedSettings)
        assertTrue("Cold launch with configured PIN must start locked", loadedState.isLocked)

        // 5 bad PIN entries trigger 30s lockout
        val now = System.currentTimeMillis()
        repeat(5) {
          "9999".forEach { d -> vm.onDigitPressed(d, nowMillis = now) }
        }
        assertTrue(vm.uiState.value.isLocked)
        assertEquals(5, vm.uiState.value.failedAttempts)
        assertEquals(30, vm.uiState.value.cooldownRemainingSeconds)

        // After cooldown expires (now + 31s), correct PIN unlocks cleanly
        val afterCooldown = now + 31_000L
        "2580".forEach { d -> vm.onDigitPressed(d, nowMillis = afterCooldown) }
        assertFalse(vm.uiState.value.isLocked)
        assertEquals(0, vm.uiState.value.failedAttempts)

        // Suppress next background lock works once (e.g. SAF/Share chooser)
        vm.suppressNextBackgroundLock()
        vm.onAppBackgrounded(afterCooldown)
        vm.onAppResumed(afterCooldown + 60_000L)
        assertFalse(vm.uiState.value.isLocked)

        // Next real background > 30s re-locks automatically
        vm.onAppBackgrounded(afterCooldown + 70_000L)
        vm.onAppResumed(afterCooldown + 105_000L)
        assertTrue(vm.uiState.value.isLocked)
      } finally {
        dsScope.cancel()
      }
    }

  @Test
  fun `manifest declares USE_BIOMETRIC and disables Android cloud backup`() {
    val pm = context.packageManager
    @Suppress("DEPRECATION")
    val pkgInfo = pm.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
    val permissions = pkgInfo.requestedPermissions?.toList().orEmpty()
    assertTrue(permissions.contains(Manifest.permission.USE_BIOMETRIC))

    val appInfo = pm.getApplicationInfo(context.packageName, 0)
    assertEquals(0, appInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
  }
}
