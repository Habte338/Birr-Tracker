package com.example.data.local.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.example.core.ai.AiProvider
import com.example.core.ai.AiProviderPreferences
import com.example.core.security.AppLanguage
import com.example.core.security.AppThemeMode
import com.example.core.security.NotificationSettingsConfig
import com.example.core.security.PinHashManager
import com.example.core.security.SecuritySettingsConfig
import com.example.domain.model.SenderConfiguration
import com.example.domain.model.UserIdentityConfig
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class UserPreferencesRepository @Inject constructor(
  private val dataStore: DataStore<Preferences>,
) {
  val senderConfiguration: Flow<SenderConfiguration> =
    dataStore.data.map { prefs ->
      SenderConfiguration(
        telebirrSenders = prefs[KEY_TELEBIRR_SENDERS] ?: SenderConfiguration.DEFAULT_TELEBIRR_SENDERS,
        boaSenders = prefs[KEY_BOA_SENDERS] ?: SenderConfiguration.DEFAULT_BOA_SENDERS,
        cbeSenders = prefs[KEY_CBE_SENDERS] ?: SenderConfiguration.DEFAULT_CBE_SENDERS,
      )
    }

  val userIdentityConfig: Flow<UserIdentityConfig> =
    dataStore.data.map { prefs ->
      UserIdentityConfig(
        ownPhoneNumbers = prefs[KEY_OWN_PHONES] ?: emptySet(),
        ownNameAliases = prefs[KEY_OWN_NAMES] ?: emptySet(),
        suggestedNamesFromSms = prefs[KEY_SUGGESTED_NAMES] ?: emptySet(),
        hasCompletedInitialScan = prefs[KEY_INITIAL_SCAN_DONE] ?: false,
      )
    }

  val securitySettings: Flow<SecuritySettingsConfig> =
    dataStore.data.map { prefs ->
      SecuritySettingsConfig(
        appLockEnabled = prefs[KEY_APP_LOCK_ENABLED] ?: false,
        biometricEnabled = prefs[KEY_BIOMETRIC_ENABLED] ?: false,
        flagSecureEnabled = prefs[KEY_FLAG_SECURE_ENABLED] ?: true,
        autoLockTimeoutSeconds = prefs[KEY_AUTO_LOCK_TIMEOUT_SEC] ?: 30,
        pinHashB64 = prefs[KEY_PIN_HASH_B64],
        pinSaltB64 = prefs[KEY_PIN_SALT_B64],
        pinLength = prefs[KEY_PIN_LENGTH] ?: 4,
        balanceMasked = prefs[KEY_BALANCE_MASKED] ?: false,
        maskedBalanceKeys = prefs[KEY_MASKED_BALANCE_KEYS] ?: emptySet(),
        revealedBalanceKeys = prefs[KEY_REVEALED_BALANCE_KEYS] ?: emptySet(),
        themeMode = AppThemeMode.fromStorageKey(prefs[KEY_THEME_MODE]),
        appLanguage = AppLanguage.fromStorageKey(prefs[KEY_APP_LANGUAGE]),
      )
    }

  val notificationSettings: Flow<NotificationSettingsConfig> =
    dataStore.data.map { prefs ->
      NotificationSettingsConfig(
        autoScanOnOpenEnabled = prefs[KEY_AUTO_SCAN_ON_OPEN] ?: true,
        transactionAlertsEnabled = prefs[KEY_TX_ALERTS_ENABLED] ?: true,
        dailySummaryEnabled = prefs[KEY_DAILY_SUMMARY_ENABLED] ?: true,
        weeklySummaryEnabled = prefs[KEY_WEEKLY_SUMMARY_ENABLED] ?: true,
        monthlySummaryEnabled = prefs[KEY_MONTHLY_SUMMARY_ENABLED] ?: true,
        weeklyLoanRemindersEnabled = prefs[KEY_WEEKLY_LOAN_REMINDERS_ENABLED] ?: true,
        lastAutoScanAtMillis = prefs[KEY_LAST_AUTO_SCAN_MS] ?: 0L,
      )
    }

  val aiProviderPreferences: Flow<AiProviderPreferences> =
    dataStore.data.map { prefs ->
      val order = AiProvider.decodeOrder(prefs[KEY_AI_PROVIDER_ORDER])
      val rawEnabled = prefs[KEY_AI_ENABLED_PROVIDERS]
      val enabled =
        if (rawEnabled == null) {
          setOf(AiProvider.GEMINI)
        } else {
          rawEnabled.mapNotNull { AiProvider.fromStorageKey(it) }.toSet()
        }
      AiProviderPreferences(
        providerOrder = order,
        enabledProviders = enabled,
      )
    }

  suspend fun updateSenderIds(
    telebirrSenders: Set<String>,
    boaSenders: Set<String>,
    cbeSenders: Set<String>,
  ) {
    dataStore.edit { prefs ->
      prefs[KEY_TELEBIRR_SENDERS] = telebirrSenders.filter { it.isNotBlank() }.map { it.trim() }.toSet()
      prefs[KEY_BOA_SENDERS] = boaSenders.filter { it.isNotBlank() }.map { it.trim() }.toSet()
      prefs[KEY_CBE_SENDERS] = cbeSenders.filter { it.isNotBlank() }.map { it.trim() }.toSet()
    }
  }

  suspend fun addOwnPhoneNumber(phone: String) {
    val normalized = phone.trim()
    if (normalized.isEmpty()) return
    dataStore.edit { prefs ->
      val current = prefs[KEY_OWN_PHONES] ?: emptySet()
      prefs[KEY_OWN_PHONES] = current + normalized
    }
  }

  suspend fun removeOwnPhoneNumber(phone: String) {
    dataStore.edit { prefs ->
      val current = prefs[KEY_OWN_PHONES] ?: emptySet()
      prefs[KEY_OWN_PHONES] = current - phone
    }
  }

  suspend fun addOwnNameAlias(name: String) {
    val normalized = name.trim()
    if (normalized.isEmpty()) return
    dataStore.edit { prefs ->
      val current = prefs[KEY_OWN_NAMES] ?: emptySet()
      prefs[KEY_OWN_NAMES] = current + normalized
    }
  }

  suspend fun removeOwnNameAlias(name: String) {
    dataStore.edit { prefs ->
      val current = prefs[KEY_OWN_NAMES] ?: emptySet()
      prefs[KEY_OWN_NAMES] = current - name
    }
  }

  suspend fun addSuggestedNameFromSms(name: String) {
    val normalized = name.trim()
    if (normalized.isEmpty()) return
    dataStore.edit { prefs ->
      val current = prefs[KEY_SUGGESTED_NAMES] ?: emptySet()
      prefs[KEY_SUGGESTED_NAMES] = current + normalized
    }
  }

  suspend fun setInitialScanCompleted(completed: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_INITIAL_SCAN_DONE] = completed }
  }

  suspend fun saveAppPin(pin: String, enableAppLock: Boolean = true) {
    val record = PinHashManager.hashPin(pin)
    dataStore.edit { prefs ->
      prefs[KEY_PIN_HASH_B64] = record.hashB64
      prefs[KEY_PIN_SALT_B64] = record.saltB64
      prefs[KEY_PIN_LENGTH] = pin.length
      prefs[KEY_APP_LOCK_ENABLED] = enableAppLock
    }
  }

  suspend fun clearAppPin() {
    dataStore.edit { prefs ->
      prefs.remove(KEY_PIN_HASH_B64)
      prefs.remove(KEY_PIN_SALT_B64)
      prefs.remove(KEY_PIN_LENGTH)
      prefs[KEY_APP_LOCK_ENABLED] = false
      prefs[KEY_BIOMETRIC_ENABLED] = false
    }
  }

  suspend fun setAppLockEnabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_APP_LOCK_ENABLED] = enabled }
  }

  suspend fun setBiometricEnabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_BIOMETRIC_ENABLED] = enabled }
  }

  suspend fun setFlagSecureEnabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_FLAG_SECURE_ENABLED] = enabled }
  }

  suspend fun setAutoLockTimeoutSeconds(seconds: Int) {
    dataStore.edit { prefs -> prefs[KEY_AUTO_LOCK_TIMEOUT_SEC] = seconds.coerceAtLeast(0) }
  }

  suspend fun setBalanceMasked(masked: Boolean) {
    dataStore.edit { prefs ->
      prefs[KEY_BALANCE_MASKED] = masked
      prefs.remove(KEY_MASKED_BALANCE_KEYS)
      prefs.remove(KEY_REVEALED_BALANCE_KEYS)
    }
  }

  suspend fun toggleItemBalanceMask(itemKey: String) {
    val cleanKey = itemKey.trim()
    if (cleanKey.isEmpty()) return
    dataStore.edit { prefs ->
      val globalMasked = prefs[KEY_BALANCE_MASKED] ?: false
      if (globalMasked) {
        val revealed = prefs[KEY_REVEALED_BALANCE_KEYS] ?: emptySet()
        prefs[KEY_REVEALED_BALANCE_KEYS] =
          if (cleanKey in revealed) revealed - cleanKey else revealed + cleanKey
      } else {
        val maskedSet = prefs[KEY_MASKED_BALANCE_KEYS] ?: emptySet()
        prefs[KEY_MASKED_BALANCE_KEYS] =
          if (cleanKey in maskedSet) maskedSet - cleanKey else maskedSet + cleanKey
      }
    }
  }

  suspend fun setThemeMode(mode: AppThemeMode) {
    dataStore.edit { prefs -> prefs[KEY_THEME_MODE] = mode.storageKey }
  }

  suspend fun setAppLanguage(language: AppLanguage) {
    dataStore.edit { prefs -> prefs[KEY_APP_LANGUAGE] = language.storageKey }
  }

  suspend fun setAutoScanOnOpenEnabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_AUTO_SCAN_ON_OPEN] = enabled }
  }

  suspend fun setTransactionAlertsEnabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_TX_ALERTS_ENABLED] = enabled }
  }

  suspend fun setDailySummaryEnabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_DAILY_SUMMARY_ENABLED] = enabled }
  }

  suspend fun setWeeklySummaryEnabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_WEEKLY_SUMMARY_ENABLED] = enabled }
  }

  suspend fun setMonthlySummaryEnabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_MONTHLY_SUMMARY_ENABLED] = enabled }
  }

  suspend fun setWeeklyLoanRemindersEnabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_WEEKLY_LOAN_REMINDERS_ENABLED] = enabled }
  }

  suspend fun setLastAutoScanAtMillis(timestampMillis: Long) {
    dataStore.edit { prefs -> prefs[KEY_LAST_AUTO_SCAN_MS] = timestampMillis }
  }

  suspend fun setAiProviderEnabled(provider: AiProvider, enabled: Boolean) {
    dataStore.edit { prefs ->
      val current =
        prefs[KEY_AI_ENABLED_PROVIDERS]
          ?.mapNotNull { AiProvider.fromStorageKey(it) }
          ?.toMutableSet()
          ?: mutableSetOf(AiProvider.GEMINI)
      if (enabled) current.add(provider) else current.remove(provider)
      prefs[KEY_AI_ENABLED_PROVIDERS] = current.map { it.storageKey }.toSet()
    }
  }

  suspend fun moveAiProvider(provider: AiProvider, delta: Int) {
    dataStore.edit { prefs ->
      val list = AiProvider.decodeOrder(prefs[KEY_AI_PROVIDER_ORDER]).toMutableList()
      val idx = list.indexOf(provider)
      if (idx == -1) return@edit
      val target = (idx + delta).coerceIn(0, list.lastIndex)
      if (target != idx) {
        val item = list.removeAt(idx)
        list.add(target, item)
        prefs[KEY_AI_PROVIDER_ORDER] = AiProvider.encodeOrder(list)
      }
    }
  }

  suspend fun setAiProviderOrder(order: List<AiProvider>) {
    dataStore.edit { prefs ->
      prefs[KEY_AI_PROVIDER_ORDER] = AiProvider.encodeOrder(order)
    }
  }

  private companion object {
    val KEY_TELEBIRR_SENDERS = stringSetPreferencesKey("sender_ids_telebirr")
    val KEY_BOA_SENDERS = stringSetPreferencesKey("sender_ids_boa")
    val KEY_CBE_SENDERS = stringSetPreferencesKey("sender_ids_cbe")
    val KEY_OWN_PHONES = stringSetPreferencesKey("own_phone_numbers")
    val KEY_OWN_NAMES = stringSetPreferencesKey("own_name_aliases")
    val KEY_SUGGESTED_NAMES = stringSetPreferencesKey("suggested_names_from_sms")
    val KEY_INITIAL_SCAN_DONE = booleanPreferencesKey("has_completed_initial_scan")
    val KEY_APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
    val KEY_BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_unlock_enabled")
    val KEY_FLAG_SECURE_ENABLED = booleanPreferencesKey("flag_secure_enabled")
    val KEY_AUTO_LOCK_TIMEOUT_SEC = intPreferencesKey("auto_lock_timeout_seconds")
    val KEY_PIN_HASH_B64 = stringPreferencesKey("pin_hash_b64")
    val KEY_PIN_SALT_B64 = stringPreferencesKey("pin_salt_b64")
    val KEY_PIN_LENGTH = intPreferencesKey("pin_length")
    val KEY_BALANCE_MASKED = booleanPreferencesKey("balance_masked")
    val KEY_MASKED_BALANCE_KEYS = stringSetPreferencesKey("masked_balance_keys")
    val KEY_REVEALED_BALANCE_KEYS = stringSetPreferencesKey("revealed_balance_keys")
    val KEY_THEME_MODE = stringPreferencesKey("app_theme_mode")
    val KEY_APP_LANGUAGE = stringPreferencesKey("app_language")
    val KEY_AUTO_SCAN_ON_OPEN = booleanPreferencesKey("auto_scan_on_open_enabled")
    val KEY_TX_ALERTS_ENABLED = booleanPreferencesKey("transaction_alerts_enabled")
    val KEY_DAILY_SUMMARY_ENABLED = booleanPreferencesKey("daily_summary_enabled")
    val KEY_WEEKLY_SUMMARY_ENABLED = booleanPreferencesKey("weekly_summary_enabled")
    val KEY_MONTHLY_SUMMARY_ENABLED = booleanPreferencesKey("monthly_summary_enabled")
    val KEY_WEEKLY_LOAN_REMINDERS_ENABLED = booleanPreferencesKey("weekly_loan_reminders_enabled")
    val KEY_LAST_AUTO_SCAN_MS = longPreferencesKey("last_auto_scan_at_millis")
    val KEY_AI_PROVIDER_ORDER = stringPreferencesKey("ai_provider_order")
    val KEY_AI_ENABLED_PROVIDERS = stringSetPreferencesKey("ai_enabled_providers")
  }
}
