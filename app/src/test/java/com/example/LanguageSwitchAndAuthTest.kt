package com.example

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.fragment.app.FragmentActivity
import androidx.test.core.app.ApplicationProvider
import com.example.core.firebase.AppCheckDiagnostics
import com.example.core.firebase.configureAppCheck
import com.example.core.security.AppLanguage
import com.example.core.security.NotificationSettingsConfig
import com.example.core.security.SecuritySettingsConfig
import com.example.core.security.createSafeLocalizedContext
import com.example.core.security.findActivity
import com.example.core.security.safeGetString
import com.example.ui.auth.AuthErrorFormatter
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.GoogleSignInDelegate
import com.example.ui.phase3.BirrTrackerUiState
import com.example.ui.phase7.SecuritySettingsTab
import com.example.ui.theme.BirrTrackerTheme
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h915dp")
class LanguageSwitchAndAuthTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun localizedContext_preservesActivityWrapper_and_fallsBackForMissingAmharicStrings() {
    val activity = Robolectric.buildActivity(FragmentActivity::class.java).create().get()

    val amharicCtx = createSafeLocalizedContext(activity, "am")
    val englishCtx = createSafeLocalizedContext(activity, "en")
    val systemCtx = createSafeLocalizedContext(activity, null)
    val weirdCtx = createSafeLocalizedContext(activity, "%%%invalid%%%")

    // Must preserve host Activity so AuthScreen / Material dialogs / BiometricPrompt never get null findActivity().
    assertSame(activity, amharicCtx.findActivity())
    assertSame(activity, englishCtx.findActivity())
    assertSame(activity, systemCtx.findActivity())
    assertSame(activity, weirdCtx.findActivity())

    // Translated string comes from values-am/strings.xml
    assertEquals("መዝገብ", amharicCtx.getString(R.string.nav_ledger))
    // Untranslated string in values-am falls back cleanly to default English without crashing!
    assertEquals(
      "PHASE 1 · ENCRYPTED FOUNDATION",
      amharicCtx.safeGetString(R.string.phase_one_badge, "Fallback"),
    )
    assertFalse(amharicCtx.getString(R.string.privacy_pledge_body).isBlank())
    // Switching back to English works cleanly
    assertEquals("Ledger", englishCtx.getString(R.string.nav_ledger))
    assertEquals("Settings", englishCtx.getString(R.string.nav_rules_cloud))
    assertEquals("ቅንብሮች", amharicCtx.getString(R.string.nav_rules_cloud))
  }

  @Test
  fun securitySettingsTab_languageSwitch_betweenSystemAmharicEnglish_neverCrashes() {
    val activity = Robolectric.buildActivity(FragmentActivity::class.java).create().get()
    var resolvedActivityAfterSwitch: Activity? = null

    composeTestRule.setContent {
      var selectedLang by remember { mutableStateOf(AppLanguage.SYSTEM) }
      val localizedCtx =
        remember(activity, selectedLang) {
          createSafeLocalizedContext(activity, selectedLang.languageTag)
        }

      CompositionLocalProvider(
        LocalContext provides localizedCtx,
        LocalConfiguration provides localizedCtx.resources.configuration,
      ) {
        resolvedActivityAfterSwitch = LocalContext.current.findActivity()
        BirrTrackerTheme {
          SecuritySettingsTab(
            state =
              BirrTrackerUiState(
                securitySettings = SecuritySettingsConfig(appLanguage = selectedLang),
                notificationSettings = NotificationSettingsConfig(),
              ),
            onSavePin = { null },
            onRemovePin = { null },
            onToggleAppLock = { null },
            onToggleBiometric = {},
            onToggleFlagSecure = {},
            onSelectAutoLockTimeout = {},
            onLockNow = {},
            onSelectAppLanguage = { selectedLang = it },
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("lang_chip_am").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    // Localized section header in Amharic renders cleanly
    composeTestRule.onNodeWithText("ገጽታ፣ ግላዊነት እና ቋንቋ").assertIsDisplayed()
    assertSame(activity, resolvedActivityAfterSwitch)

    composeTestRule.onNodeWithTag("lang_chip_en").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Appearance, Privacy & Language").assertIsDisplayed()
    assertSame(activity, resolvedActivityAfterSwitch)

    composeTestRule.onNodeWithTag("lang_chip_system").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertSame(activity, resolvedActivityAfterSwitch)
  }

  @Test
  fun authScreen_validCredentials_invokesSignedInCallback_withoutError() {
    val activity = Robolectric.buildActivity(FragmentActivity::class.java).create().get()
    var signedInCalls = 0
    val delegate =
      object : GoogleSignInDelegate {
        override suspend fun signInInteractive(activity: Activity, clientId: String) {
          assertFalse(clientId.isBlank())
        }

        override suspend fun signInSilent(activity: Activity, clientId: String): Boolean = false
      }

    composeTestRule.setContent {
      CompositionLocalProvider(LocalContext provides activity) {
        BirrTrackerTheme {
          AuthScreen(
            auth = null,
            signInDelegate = delegate,
            attemptSilentRestore = false,
            onSignedIn = { signedInCalls++ },
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("google_sign_in_button").performClick()
    composeTestRule.waitForIdle()

    assertEquals(1, signedInCalls)
    composeTestRule.onNodeWithTag("auth_error_card").assertDoesNotExist()
  }

  @Test
  fun authScreen_invalidOrCancelledCredentials_staysOpenAndShowsExactReason() {
    val activity = Robolectric.buildActivity(FragmentActivity::class.java).create().get()
    var nextFailure: Throwable = GetCredentialCancellationException("User dismissed")
    val delegate =
      object : GoogleSignInDelegate {
        override suspend fun signInInteractive(activity: Activity, clientId: String) {
          throw nextFailure
        }

        override suspend fun signInSilent(activity: Activity, clientId: String): Boolean = false
      }

    composeTestRule.setContent {
      CompositionLocalProvider(LocalContext provides activity) {
        BirrTrackerTheme {
          AuthScreen(
            auth = null,
            signInDelegate = delegate,
            attemptSilentRestore = false,
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("google_sign_in_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("auth_error_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("auth_error_text").assertTextContains("cancelled", substring = true)

    nextFailure = NoCredentialException("No saved credentials")
    composeTestRule.onNodeWithTag("google_sign_in_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("auth_error_text").assertTextContains("No Google account", substring = true)

    nextFailure =
      FirebaseAuthInvalidCredentialsException(
        "ERROR_INVALID_CREDENTIAL",
        "Malformed Google ID token",
      )
    composeTestRule.onNodeWithTag("google_sign_in_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("auth_error_text").assertTextContains("ERROR_INVALID_CREDENTIAL", substring = true)
  }

  @Test
  fun authErrorFormatter_classifiesCredentialAndNetworkFailures() {
    assertTrue(
      AuthErrorFormatter.classify(GetCredentialProviderConfigurationException("missing"))
        .contains("Google Play Services")
    )
    assertTrue(
      AuthErrorFormatter.classify(IOException("timeout")).contains("Network error")
    )
  }

  @Test
  fun configureAppCheck_persistsDebugTokenSynchronously_andRecordsStatus() {
    val context: Context = ApplicationProvider.getApplicationContext()
    if (FirebaseApp.getApps(context).isEmpty()) {
      FirebaseApp.initializeApp(context)
    }
    val fakeDebugToken = "debug-token-verify-1234-abcd"
    val launchIntent =
      Intent(Intent.ACTION_MAIN).apply {
        putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", fakeDebugToken)
      }

    configureAppCheck(context, launchIntent)

    val status = AppCheckDiagnostics.lastStatus
    assertTrue(status.isInitialized)
    assertNull(status.initError)
    assertTrue(status.hasRecaptchaSiteKey)
    assertTrue(status.hasDebugTokenPersisted)

    val persistenceKey = FirebaseApp.getInstance().persistenceKey
    val stored =
      context
        .getSharedPreferences("com.google.firebase.appcheck.debug.store.$persistenceKey", Context.MODE_PRIVATE)
        .getString("com.google.firebase.appcheck.debug.DEBUG_SECRET", null)
    assertNotNull(stored)
    assertEquals(fakeDebugToken, stored)
  }
}
