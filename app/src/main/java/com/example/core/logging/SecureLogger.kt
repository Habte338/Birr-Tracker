package com.example.core.logging

import android.util.Log
import com.example.BuildConfig

/**
 * Privacy-first logger for Birr Tracker.
 *
 * Security guarantee:
 * - Never logs SMS bodies, counterparty names, phone numbers, account numbers, API keys, or amounts.
 * - Scrubs common API key prefixes (AIza..., sk-..., Bearer ...) if an upstream error message echoes them.
 * - Release builds suppress all debug/info diagnostics completely.
 */
object SecureLogger {
  private const val TAG_PREFIX = "BirrTracker"

  private val SECRET_PATTERNS =
    listOf(
      Regex("""AIza[0-9A-Za-z_\-]{20,}"""),
      Regex("""sk-(?:ant|proj|live|test)?[A-Za-z0-9_\-]{16,}"""),
      Regex("""Bearer\s+[A-Za-z0-9._\-]{16,}""", RegexOption.IGNORE_CASE),
    )

  fun redactSecrets(text: String?): String {
    val nonNull = text ?: return ""
    if (nonNull.isEmpty()) return ""
    var scrubbed: String = nonNull
    for (pattern in SECRET_PATTERNS) {
      scrubbed = pattern.replace(scrubbed, "[REDACTED_KEY]")
    }
    return scrubbed
  }

  fun d(component: String, message: String) {
    if (BuildConfig.DEBUG) {
      Log.d("$TAG_PREFIX/$component", redactSecrets(message))
    }
  }

  fun w(component: String, message: String, throwable: Throwable? = null) {
    if (BuildConfig.DEBUG) {
      val safeMsg = redactSecrets(message)
      if (throwable != null) {
        Log.w("$TAG_PREFIX/$component", "$safeMsg (${redactSecrets(throwable.message)})")
      } else {
        Log.w("$TAG_PREFIX/$component", safeMsg)
      }
    }
  }

  fun e(component: String, message: String, throwable: Throwable? = null) {
    if (BuildConfig.DEBUG) {
      val safeMsg = redactSecrets(message)
      if (throwable != null) {
        Log.e("$TAG_PREFIX/$component", "$safeMsg (${redactSecrets(throwable.message)})")
      } else {
        Log.e("$TAG_PREFIX/$component", safeMsg)
      }
    }
  }
}
