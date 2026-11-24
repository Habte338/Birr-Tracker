package com.example.core.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import com.example.core.logging.SecureLogger
import java.util.Locale

/**
 * Wraps an [Activity] (or base [Context]) while overriding ONLY [getResources] and [getAssets]
 * to serve localized strings (e.g. Amharic with English fallback).
 *
 * Unlike raw [Context.createConfigurationContext], this keeps the original [Activity] in the
 * [ContextWrapper] chain so [findActivity], [androidx.credentials.CredentialManager],
 * [androidx.biometric.BiometricPrompt], WindowManager, Display, and Material dialogs never fail
 * with ClassCastException or "Tried to obtain display from a Context not associated with one".
 */
class LocalizedResourcesContextWrapper(
  base: Context,
  private val localizedResources: Resources,
) : ContextWrapper(base) {

  override fun getResources(): Resources = localizedResources

  override fun getAssets(): AssetManager = localizedResources.assets
}

/**
 * Safely resolves an [Activity] through arbitrary layers of [ContextWrapper].
 */
tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }

/**
 * Builds a locale-aware [Context] that never strips the host [Activity] wrapper and gracefully
 * falls back to English/default resources on malformed tags or configuration errors.
 */
fun createSafeLocalizedContext(base: Context, languageTag: String?): Context {
  val cleanTag = languageTag?.trim().orEmpty()
  if (cleanTag.isEmpty()) return base

  return try {
    val primaryLocale =
      Locale.forLanguageTag(cleanTag).takeIf { it.language.isNotBlank() }
        ?: Locale.Builder().setLanguage(cleanTag).build()

    val config = Configuration(base.resources.configuration)
    config.setLocale(primaryLocale)
    // Explicitly prioritize selected locale with English fallback for any missing translations.
    val fallbackLocales =
      if (primaryLocale.language.equals(Locale.ENGLISH.language, ignoreCase = true)) {
        LocaleList(primaryLocale)
      } else {
        LocaleList(primaryLocale, Locale.ENGLISH)
      }
    config.setLocales(fallbackLocales)

    val localizedConfigContext = base.createConfigurationContext(config)
    LocalizedResourcesContextWrapper(base, localizedConfigContext.resources)
  } catch (t: Throwable) {
    SecureLogger.w("Locale", "Failed applying locale tag '$cleanTag'; falling back to default", t)
    base
  }
}

/**
 * Safely resolves a string resource with English/fallback text so missing translations never crash.
 */
fun Context.safeGetString(resId: Int, fallback: String): String =
  try {
    getString(resId)
  } catch (t: Throwable) {
    SecureLogger.w("Locale", "Failed resolving string resId=$resId; using fallback", t)
    fallback
  }
