package com.example.core.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class PinHashRecord(
  val hashB64: String,
  val saltB64: String,
)

enum class AppThemeMode(val storageKey: String, val label: String) {
  SYSTEM("system", "System"),
  LIGHT("light", "Light"),
  DARK("dark", "Dark");

  companion object {
    fun fromStorageKey(key: String?): AppThemeMode =
      entries.firstOrNull { it.storageKey == key } ?: SYSTEM
  }
}

enum class AppLanguage(val storageKey: String, val languageTag: String?, val nativeLabel: String) {
  SYSTEM("system", null, "System"),
  ENGLISH("en", "en", "English"),
  AMHARIC("am", "am", "አማርኛ");

  companion object {
    fun fromStorageKey(key: String?): AppLanguage =
      entries.firstOrNull { it.storageKey == key } ?: SYSTEM
  }
}

enum class AnimationMode(val storageKey: String, val label: String) {
  FULL("full", "Full"),
  REDUCED("reduced", "Reduced"),
  OFF("off", "Off");

  companion object {
    fun fromStorageKey(key: String?): AnimationMode? =
      entries.firstOrNull { it.storageKey == key }
  }
}

enum class BirrNumberFormat(val storageKey: String, val label: String, val example: String) {
  STANDARD("standard", "1,250.00 (Comma)", "ETB 1,250.00"),
  SPACE_GROUPED("space", "1 250.00 (Space)", "ETB 1 250.00"),
  COMPACT_WHOLE("whole", "1,250 (Whole Birr)", "ETB 1,250");

  companion object {
    fun fromStorageKey(key: String?): BirrNumberFormat =
      entries.firstOrNull { it.storageKey == key } ?: STANDARD
  }
}

enum class LedgerDefaultPeriod(val storageKey: String, val label: String) {
  DAILY("daily", "Daily"),
  WEEKLY("weekly", "Weekly"),
  MONTHLY("monthly", "Monthly"),
  YEARLY("yearly", "Yearly");

  companion object {
    fun fromStorageKey(key: String?): LedgerDefaultPeriod =
      entries.firstOrNull { it.storageKey == key } ?: MONTHLY
  }
}

data class SenderToggleOption(
  val id: String,
  val displayName: String,
  val shortTag: String,
  val aliases: Set<String> = emptySet(),
  val isCustom: Boolean = false,
)

object SenderChannelCatalog {
  val DEFAULT_OPTIONS: List<SenderToggleOption> =
    listOf(
      SenderToggleOption(
        id = "CBE",
        displayName = "Commercial Bank of Ethiopia",
        shortTag = "CBE",
        aliases = setOf("CBE", "Commercial Bank"),
      ),
      SenderToggleOption(
        id = "TELEBIRR",
        displayName = "Telebirr",
        shortTag = "127",
        aliases = setOf("127", "telebirr", "Telebirr"),
      ),
      SenderToggleOption(
        id = "BOA",
        displayName = "Bank of Abyssinia",
        shortTag = "BOA",
        aliases = setOf("BOA", "Bank of Abyssinia", "Abyssinia"),
      ),
      SenderToggleOption(
        id = "AWASH",
        displayName = "Awash Bank",
        shortTag = "Awash",
        aliases = setOf("AWASH", "Awash", "AwashBank", "AwashBirr"),
      ),
      SenderToggleOption(
        id = "DASHEN",
        displayName = "Dashen Bank",
        shortTag = "Dashen",
        aliases = setOf("DASHEN", "Dashen", "Amole"),
      ),
      SenderToggleOption(
        id = "CBE_BIRR",
        displayName = "CBE Birr",
        shortTag = "CBEBirr",
        aliases = setOf("CBE_BIRR", "CBE Birr", "CBEBirr"),
      ),
      SenderToggleOption(
        id = "MPESA",
        displayName = "M-Pesa",
        shortTag = "M-Pesa",
        aliases = setOf("MPESA", "M-Pesa", "M-PESA"),
      ),
    )

  fun normalizeKey(value: String): String =
    value.trim().uppercase().replace(' ', '_').replace('-', '_')

  fun buildOptions(
    configuredSenderIds: Set<String>,
    extraAccountKeys: Set<String> = emptySet(),
  ): List<SenderToggleOption> {
    val builtInNormalizedAliases =
      DEFAULT_OPTIONS.flatMap { option -> listOf(option.id) + option.aliases }.map(::normalizeKey).toSet()
    val customIds =
      (configuredSenderIds + extraAccountKeys)
        .map { it.trim() }
        .filter { it.isNotBlank() && normalizeKey(it) !in builtInNormalizedAliases }
        .distinctBy(::normalizeKey)
        .sorted()
        .map { raw ->
          SenderToggleOption(
            id = normalizeKey(raw),
            displayName = raw,
            shortTag = raw.take(8),
            aliases = setOf(raw),
            isCustom = true,
          )
        }
    return DEFAULT_OPTIONS + customIds
  }

  fun isSenderDisabled(
    senderKeyOrAddress: String,
    disabledSenders: Set<String>,
    rawSenderAddress: String? = null,
  ): Boolean {
    if (disabledSenders.isEmpty()) return false
    val normalizedDisabled = disabledSenders.map(::normalizeKey).toSet()
    val candidates =
      buildList {
        add(senderKeyOrAddress)
        if (!rawSenderAddress.isNullOrBlank()) add(rawSenderAddress)
      }.map(::normalizeKey)

    for (candidate in candidates) {
      if (candidate in normalizedDisabled) return true
      val matchedOption =
        DEFAULT_OPTIONS.firstOrNull { option ->
          normalizeKey(option.id) == candidate ||
            option.aliases.any { alias ->
              val normAlias = normalizeKey(alias)
              candidate == normAlias || candidate.contains(normAlias)
            }
        }
      if (matchedOption != null && normalizeKey(matchedOption.id) in normalizedDisabled) {
        return true
      }
    }
    return false
  }
}

object BalanceMaskKeys {
  const val HERO_LEDGER = "hero_ledger"
  const val GLANCE_DAILY = "glance_daily"
  const val GLANCE_WEEKLY = "glance_weekly"
  const val GLANCE_MONTHLY = "glance_monthly"
  const val HERO_ACCOUNTS = "hero_accounts"
  const val HERO_INSIGHTS = "hero_insights"
  const val HERO_REPORTS = "hero_reports"
  const val HERO_LOANS = "hero_loans"
  const val HERO_CASH = "hero_cash"

  fun accountKey(accountId: Long): String = "account_$accountId"
}

data class SecuritySettingsConfig(
  val appLockEnabled: Boolean = false,
  val biometricEnabled: Boolean = false,
  val flagSecureEnabled: Boolean = true,
  val autoLockTimeoutSeconds: Int = 30,
  val pinHashB64: String? = null,
  val pinSaltB64: String? = null,
  val pinLength: Int = 4,
  val balanceMasked: Boolean = false,
  val maskedBalanceKeys: Set<String> = emptySet(),
  val revealedBalanceKeys: Set<String> = emptySet(),
  val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
  val appLanguage: AppLanguage = AppLanguage.SYSTEM,
  val reduceMotionEnabled: Boolean = false,
  val animationMode: AnimationMode? = null,
  val hapticsEnabled: Boolean = true,
  val numberFormat: BirrNumberFormat = BirrNumberFormat.STANDARD,
) {
  val hasPinConfigured: Boolean
    get() = !pinHashB64.isNullOrBlank() && !pinSaltB64.isNullOrBlank()

  fun effectiveAnimationMode(
    systemReduceMotion: Boolean,
    isLowRam: Boolean = false,
  ): AnimationMode =
    animationMode
      ?: if (reduceMotionEnabled || systemReduceMotion || isLowRam) {
        AnimationMode.REDUCED
      } else {
        AnimationMode.FULL
      }

  fun isReduceMotionActive(
    systemReduceMotion: Boolean,
    isLowRam: Boolean = false,
  ): Boolean =
    effectiveAnimationMode(systemReduceMotion, isLowRam) != AnimationMode.FULL

  fun isItemMasked(itemKey: String): Boolean =
    if (balanceMasked) itemKey !in revealedBalanceKeys else itemKey in maskedBalanceKeys
}

data class NotificationSettingsConfig(
  val autoScanOnOpenEnabled: Boolean = true,
  val transactionAlertsEnabled: Boolean = true,
  val dailySummaryEnabled: Boolean = true,
  val weeklySummaryEnabled: Boolean = true,
  val monthlySummaryEnabled: Boolean = true,
  val weeklyLoanRemindersEnabled: Boolean = true,
  val lastAutoScanAtMillis: Long = 0L,
  val summaryHour: Int = 20,
  val summaryMinute: Int = 0,
  val budgetAlert80Enabled: Boolean = true,
  val budgetAlert100Enabled: Boolean = true,
)

object PinHashManager {
  const val MIN_PIN_LENGTH = 4
  const val MAX_PIN_LENGTH = 7
  private const val SALT_BYTES = 16
  private const val KEY_BITS = 256
  private const val ITERATIONS = 120_000
  private const val ALGORITHM = "PBKDF2WithHmacSHA256"

  fun isValidPinFormat(pin: String): Boolean =
    pin.length in MIN_PIN_LENGTH..MAX_PIN_LENGTH && pin.all { it.isDigit() }

  fun hashPin(pin: String, secureRandom: SecureRandom = SecureRandom()): PinHashRecord {
    require(isValidPinFormat(pin)) { "PIN must be 4 to 7 numeric digits." }
    val salt = ByteArray(SALT_BYTES)
    secureRandom.nextBytes(salt)
    val chars = pin.toCharArray()
    return try {
      val derived = deriveKey(chars, salt)
      PinHashRecord(
        hashB64 = Base64.getEncoder().encodeToString(derived),
        saltB64 = Base64.getEncoder().encodeToString(salt),
      )
    } finally {
      chars.fill('\u0000')
    }
  }

  fun verifyPin(pin: String, expectedHashB64: String?, saltB64: String?): Boolean {
    if (!isValidPinFormat(pin) || expectedHashB64.isNullOrBlank() || saltB64.isNullOrBlank()) {
      return false
    }
    val salt = runCatching { Base64.getDecoder().decode(saltB64) }.getOrNull() ?: return false
    val expected =
      runCatching { Base64.getDecoder().decode(expectedHashB64) }.getOrNull() ?: return false
    val chars = pin.toCharArray()
    return try {
      val candidate = deriveKey(chars, salt)
      MessageDigest.isEqual(candidate, expected)
    } finally {
      chars.fill('\u0000')
    }
  }

  private fun deriveKey(chars: CharArray, salt: ByteArray): ByteArray {
    val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_BITS)
    return try {
      SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
    } finally {
      spec.clearPassword()
    }
  }
}

data class FailedAttemptOutcome(
  val failedCount: Int,
  val lockoutUntilMillis: Long,
  val triggeredLockout: Boolean,
)

object LockoutPolicy {
  const val MAX_ATTEMPTS_BEFORE_LOCKOUT = 5
  const val LOCKOUT_DURATION_MS = 30_000L

  fun evaluateFailedAttempt(currentFailedCount: Int, nowMillis: Long): FailedAttemptOutcome {
    val nextCount = currentFailedCount + 1
    return if (nextCount >= MAX_ATTEMPTS_BEFORE_LOCKOUT) {
      FailedAttemptOutcome(
        failedCount = nextCount,
        lockoutUntilMillis = nowMillis + LOCKOUT_DURATION_MS,
        triggeredLockout = true,
      )
    } else {
      FailedAttemptOutcome(
        failedCount = nextCount,
        lockoutUntilMillis = 0L,
        triggeredLockout = false,
      )
    }
  }

  fun remainingCooldownSeconds(lockoutUntilMillis: Long, nowMillis: Long): Int {
    if (lockoutUntilMillis <= nowMillis) return 0
    val remainingMs = lockoutUntilMillis - nowMillis
    return ((remainingMs + 999L) / 1000L).toInt()
  }

  fun shouldAutoLockOnResume(
    config: SecuritySettingsConfig,
    backgroundedAtMillis: Long?,
    nowMillis: Long,
  ): Boolean {
    if (!config.appLockEnabled || !config.hasPinConfigured) return false
    if (backgroundedAtMillis == null) return false
    val timeoutMs = config.autoLockTimeoutSeconds.coerceAtLeast(0) * 1000L
    return (nowMillis - backgroundedAtMillis) >= timeoutMs
  }
}

enum class BiometricHardwareStatus(val label: String) {
  AVAILABLE("Fingerprint / Face ready"),
  NO_HARDWARE("No biometric sensor on device"),
  NOT_ENROLLED("No biometrics enrolled in Android Settings"),
  UNAVAILABLE("Biometric hardware temporarily unavailable"),
}

object BiometricPromptHelper {

  private const val ALLOWED_AUTHENTICATORS = BIOMETRIC_STRONG or BIOMETRIC_WEAK

  fun checkStatus(context: Context): BiometricHardwareStatus {
    return when (BiometricManager.from(context).canAuthenticate(ALLOWED_AUTHENTICATORS)) {
      BiometricManager.BIOMETRIC_SUCCESS -> BiometricHardwareStatus.AVAILABLE
      BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricHardwareStatus.NOT_ENROLLED
      BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
      BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED -> BiometricHardwareStatus.NO_HARDWARE
      else -> BiometricHardwareStatus.UNAVAILABLE
    }
  }

  fun launchPrompt(
    activity: FragmentActivity,
    title: String,
    subtitle: String,
    negativeButtonText: String,
    onSuccess: () -> Unit,
    onFallbackToPin: () -> Unit,
    onError: (String) -> Unit,
  ) {
    val executor = ContextCompat.getMainExecutor(activity)
    val callback =
      object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
          super.onAuthenticationSucceeded(result)
          onSuccess()
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
          super.onAuthenticationError(errorCode, errString)
          when (errorCode) {
            BiometricPrompt.ERROR_NEGATIVE_BUTTON,
            BiometricPrompt.ERROR_USER_CANCELED,
            BiometricPrompt.ERROR_CANCELED -> onFallbackToPin()
            else -> onError(errString.toString())
          }
        }
      }

    val prompt = BiometricPrompt(activity, executor, callback)
    val info =
      BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setSubtitle(subtitle)
        .setNegativeButtonText(negativeButtonText)
        .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
        .build()

    prompt.authenticate(info)
  }
}
