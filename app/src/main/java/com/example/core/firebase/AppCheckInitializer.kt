package com.example.core.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

data class AppCheckStatusInfo(
  val isInitialized: Boolean = false,
  val isDebugBuild: Boolean = BuildConfig.DEBUG,
  val activeProviderName: String = if (BuildConfig.DEBUG) "Debug Provider" else "reCAPTCHA Enterprise",
  val hasDebugTokenPersisted: Boolean = false,
  val hasRecaptchaSiteKey: Boolean = false,
  val initError: String? = null,
)

data class AppCheckProbeResult(
  val isValid: Boolean,
  val providerName: String,
  val summary: String,
)

object AppCheckDiagnostics {
  @Volatile
  var lastStatus: AppCheckStatusInfo = AppCheckStatusInfo()
    internal set

  suspend fun probeAppCheckToken(forceRefresh: Boolean = false): AppCheckProbeResult {
    val provider = lastStatus.activeProviderName
    return try {
      val tokenResult =
        withTimeout(12_000L) {
          FirebaseAppCheck.getInstance().getAppCheckToken(forceRefresh).await()
        }
      val hasToken = tokenResult.token.isNotBlank()
      if (hasToken) {
        AppCheckProbeResult(
          isValid = true,
          providerName = provider,
          summary = "Valid App Check token issued by $provider (expires at epoch ${tokenResult.expireTimeMillis / 1000}s).",
        )
      } else {
        AppCheckProbeResult(
          isValid = false,
          providerName = provider,
          summary = "App Check returned an empty token from $provider.",
        )
      }
    } catch (e: TimeoutCancellationException) {
      AppCheckProbeResult(
        isValid = false,
        providerName = provider,
        summary = "App Check token exchange timed out. Check network connectivity.",
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      val raw = e.localizedMessage.orEmpty()
      val causeDetail =
        when {
          raw.contains("403") || raw.contains("attestation", ignoreCase = true) ->
            "App Check rejected attestation (403). Confirm SHA-256 & debug token in Firebase Console before enabling enforcement."
          raw.contains("network", ignoreCase = true) || raw.contains("Unable to resolve host", ignoreCase = true) ->
            "No internet connection to reach Firebase App Check."
          else -> raw.ifBlank { e::class.java.simpleName }
        }
      Log.w(TAG, "App Check token probe failed ($provider): $causeDetail")
      AppCheckProbeResult(
        isValid = false,
        providerName = provider,
        summary = causeDetail,
      )
    }
  }
}

/**
 * Configures Firebase App Check for Firebase AI Logic before any UI or Firebase calls.
 * Must be called from [android.app.Activity.onCreate] (and `onNewIntent`) with the launch [intent].
 */
fun configureAppCheck(context: Context, intent: Intent?) {
  try {
    if (FirebaseApp.getApps(context).isEmpty()) {
      FirebaseApp.initializeApp(context)
    }

    val resId =
      context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
    val siteKey = if (resId != 0) context.getString(resId).trim() else ""

    if (BuildConfig.DEBUG) {
      val persistenceKey = FirebaseApp.getInstance().persistenceKey
      val prefs =
        context.getSharedPreferences(
          "$DEBUG_STORE_PREFIX$persistenceKey",
          Context.MODE_PRIVATE,
        )
      val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
      if (!debugToken.isNullOrEmpty()) {
        // Synchronous commit() avoids race conditions with DebugAppCheckProviderFactory.
        prefs.edit().putString(DEBUG_SECRET_KEY, debugToken).commit()
        Log.d(TAG, "App Check debug secret configured from launch Intent extra.")
      } else {
        Log.w(TAG, "No FIREBASE_APPCHECK_DEBUG_TOKEN Intent extra found; using persisted/SDK debug token.")
      }

      val persistedTokenPresent = !prefs.getString(DEBUG_SECRET_KEY, null).isNullOrBlank()
      FirebaseAppCheck.getInstance()
        .installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
      Log.d(TAG, "DebugAppCheckProviderFactory installed.")

      AppCheckDiagnostics.lastStatus =
        AppCheckStatusInfo(
          isInitialized = true,
          isDebugBuild = true,
          activeProviderName = "DebugAppCheckProviderFactory (Test Build)",
          hasDebugTokenPersisted = persistedTokenPresent,
          hasRecaptchaSiteKey = siteKey.isNotEmpty(),
          initError = null,
        )
    } else {
      if (siteKey.isNotBlank()) {
        FirebaseAppCheck.getInstance()
          .installAppCheckProviderFactory(RecaptchaAppCheckProviderFactory.getInstance(siteKey))
        Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
        AppCheckDiagnostics.lastStatus =
          AppCheckStatusInfo(
            isInitialized = true,
            isDebugBuild = false,
            activeProviderName = "RecaptchaAppCheckProviderFactory (reCAPTCHA Enterprise)",
            hasDebugTokenPersisted = false,
            hasRecaptchaSiteKey = true,
            initError = null,
          )
      } else {
        val err = "recaptcha_site_key resource missing or blank; App Check attestation cannot run."
        Log.e(TAG, err)
        AppCheckDiagnostics.lastStatus =
          AppCheckStatusInfo(
            isInitialized = false,
            isDebugBuild = false,
            activeProviderName = "Unconfigured",
            hasDebugTokenPersisted = false,
            hasRecaptchaSiteKey = false,
            initError = err,
          )
      }
    }
  } catch (e: Exception) {
    Log.e(TAG, "Failed to initialize Firebase App Check", e)
    AppCheckDiagnostics.lastStatus =
      AppCheckStatusInfo(
        isInitialized = false,
        isDebugBuild = BuildConfig.DEBUG,
        activeProviderName = "Error",
        initError = e.localizedMessage ?: e::class.java.simpleName,
      )
  }
}
