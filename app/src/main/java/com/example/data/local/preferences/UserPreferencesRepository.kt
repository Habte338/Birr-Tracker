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
import com.example.core.security.AnimationMode
import com.example.core.security.AppLanguage
import com.example.core.security.AppThemeMode
import com.example.core.security.BirrNumberFormat
import com.example.core.security.LedgerDefaultPeriod
import com.example.core.security.NotificationSettingsConfig
import com.example.core.security.PinHashManager
import com.example.core.security.SecuritySettingsConfig
import com.example.core.security.SenderChannelCatalog
import com.example.domain.model.CalendarMode
import com.example.domain.model.Money
import com.example.domain.model.SenderConfiguration
import com.example.domain.model.UserIdentityConfig
import java.math.BigDecimal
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
      val legacyReduceMotion = prefs[KEY_REDUCE_MOTION_ENABLED] ?: false
      val storedAnimMode =
        AnimationMode.fromStorageKey(prefs[KEY_ANIMATION_MODE])
          ?: if (prefs[KEY_REDUCE_MOTION_ENABLED] == true) AnimationMode.REDUCED else null
      val resolvedReduceMotion =
        when (storedAnimMode) {
          AnimationMode.FULL -> false
          AnimationMode.REDUCED,
          AnimationMode.OFF -> true
          null -> legacyReduceMotion
        }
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
        reduceMotionEnabled = resolvedReduceMotion,
        animationMode = storedAnimMode,
        hapticsEnabled = prefs[KEY_HAPTICS_ENABLED] ?: true,
        numberFormat = BirrNumberFormat.fromStorageKey(prefs[KEY_NUMBER_FORMAT]),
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
        summaryHour = (prefs[KEY_SUMMARY_HOUR] ?: 20).coerceIn(0, 23),
        summaryMinute = (prefs[KEY_SUMMARY_MINUTE] ?: 0).coerceIn(0, 59),
        budgetAlert80Enabled = prefs[KEY_BUDGET_ALERT_80_ENABLED] ?: true,
        budgetAlert100Enabled = prefs[KEY_BUDGET_ALERT_100_ENABLED] ?: true,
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

  val onboardingCompleted: Flow<Boolean> =
    dataStore.data.map { prefs -> prefs[KEY_ONBOARDING_COMPLETED] ?: false }

  val calendarMode: Flow<CalendarMode> =
    dataStore.data.map { prefs ->
      val raw = prefs[KEY_CALENDAR_MODE]
      CalendarMode.entries.firstOrNull { it.name == raw } ?: CalendarMode.GREGORIAN
    }

  val usdExchangeRateToEtb: Flow<BigDecimal> =
    dataStore.data.map { prefs ->
      prefs[KEY_USD_RATE_ETB]?.toBigDecimalOrNull()?.takeIf { it > BigDecimal.ZERO }
        ?: Money.DEFAULT_USD_RATE_ETB
    }

  val recentCashCategoryIds: Flow<List<Long>> =
    dataStore.data.map { prefs ->
      prefs[KEY_RECENT_CASH_CAT_IDS]
        ?.split(',')
        ?.mapNotNull { it.trim().toLongOrNull() }
        ?: emptyList()
    }

  val aiPrivacyOptOutProviders: Flow<Set<AiProvider>> =
    dataStore.data.map { prefs ->
      prefs[KEY_AI_OPT_OUT_PROVIDERS]
        ?.mapNotNull { AiProvider.fromStorageKey(it) }
        ?.toSet()
        ?: emptySet()
    }

  val quickAddNotificationEnabled: Flow<Boolean> =
    dataStore.data.map { prefs -> prefs[KEY_QUICK_ADD_NOTIFICATION] ?: false }

  val prefsUpdatedAtMillis: Flow<Long> =
    dataStore.data.map { prefs -> prefs[KEY_PREFS_UPDATED_AT_MS] ?: 0L }

  val lastCloudSyncAtMillis: Flow<Long> =
    dataStore.data.map { prefs -> prefs[KEY_LAST_CLOUD_SYNC_AT_MS] ?: 0L }

  val cloudSyncEnabled: Flow<Boolean> =
    dataStore.data.map { prefs -> prefs[KEY_CLOUD_SYNC_ENABLED] ?: true }

  val disabledSenders: Flow<Set<String>> =
    dataStore.data.map { prefs -> prefs[KEY_DISABLED_SENDERS] ?: emptySet() }

  val ownTransferMatchingEnabled: Flow<Boolean> =
    dataStore.data.map { prefs -> prefs[KEY_OWN_TRANSFER_MATCHING_ENABLED] ?: true }

  val ledgerDefaultPeriod: Flow<LedgerDefaultPeriod> =
    dataStore.data.map { prefs ->
      LedgerDefaultPeriod.fromStorageKey(prefs[KEY_LEDGER_DEFAULT_PERIOD])
    }

  val widgetEnabled: Flow<Boolean> =
    dataStore.data.map { prefs -> prefs[KEY_WIDGET_ENABLED] ?: true }

  val widgetAccountIds: Flow<Set<Long>> =
    dataStore.data.map { prefs ->
      prefs[KEY_WIDGET_ACCOUNT_IDS]?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()
    }

  suspend fun setOnboardingCompleted(completed: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_ONBOARDING_COMPLETED] = completed }
  }

  suspend fun setCalendarMode(mode: CalendarMode) {
    dataStore.edit { prefs -> prefs[KEY_CALENDAR_MODE] = mode.name }
  }

  suspend fun setUsdExchangeRateToEtb(rate: BigDecimal) {
    if (rate <= BigDecimal.ZERO) return
    dataStore.edit { prefs -> prefs[KEY_USD_RATE_ETB] = Money.normalizeScale(rate).toPlainString() }
  }

  suspend fun recordRecentCashCategory(categoryId: Long) {
    dataStore.edit { prefs ->
      val current =
        prefs[KEY_RECENT_CASH_CAT_IDS]
          ?.split(',')
          ?.mapNotNull { it.trim().toLongOrNull() }
          ?: emptyList()
      val updated = (listOf(categoryId) + current.filterNot { it == categoryId }).take(12)
      prefs[KEY_RECENT_CASH_CAT_IDS] = updated.joinToString(",")
    }
  }

  suspend fun setAiPrivacyOptOut(provider: AiProvider, optedOut: Boolean) {
    dataStore.edit { prefs ->
      val current =
        prefs[KEY_AI_OPT_OUT_PROVIDERS]
          ?.mapNotNull { AiProvider.fromStorageKey(it) }
          ?.toMutableSet()
          ?: mutableSetOf()
      if (optedOut) current.add(provider) else current.remove(provider)
      prefs[KEY_AI_OPT_OUT_PROVIDERS] = current.map { it.storageKey }.toSet()
    }
  }

  suspend fun setQuickAddNotificationEnabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_QUICK_ADD_NOTIFICATION] = enabled }
  }

  suspend fun setCloudSyncEnabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_CLOUD_SYNC_ENABLED] = enabled }
  }

  suspend fun setHapticsEnabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_HAPTICS_ENABLED] = enabled }
  }

  suspend fun setNumberFormat(format: BirrNumberFormat) {
    dataStore.edit { prefs -> prefs[KEY_NUMBER_FORMAT] = format.storageKey }
  }

  suspend fun setSenderEnabled(senderId: String, enabled: Boolean) {
    val normalized = SenderChannelCatalog.normalizeKey(senderId)
    if (normalized.isEmpty()) return
    dataStore.edit { prefs ->
      val current = prefs[KEY_DISABLED_SENDERS]?.map(SenderChannelCatalog::normalizeKey)?.toMutableSet()
        ?: mutableSetOf()
      if (enabled) current.remove(normalized) else current.add(normalized)
      prefs[KEY_DISABLED_SENDERS] = current
    }
  }

  suspend fun setOwnTransferMatchingEnabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_OWN_TRANSFER_MATCHING_ENABLED] = enabled }
  }

  suspend fun setSummaryDeliveryTime(hour: Int, minute: Int) {
    dataStore.edit { prefs ->
      prefs[KEY_SUMMARY_HOUR] = hour.coerceIn(0, 23)
      prefs[KEY_SUMMARY_MINUTE] = minute.coerceIn(0, 59)
    }
  }

  suspend fun setBudgetAlert80Enabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_BUDGET_ALERT_80_ENABLED] = enabled }
  }

  suspend fun setBudgetAlert100Enabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_BUDGET_ALERT_100_ENABLED] = enabled }
  }

  suspend fun setLedgerDefaultPeriod(period: LedgerDefaultPeriod) {
    dataStore.edit { prefs -> prefs[KEY_LEDGER_DEFAULT_PERIOD] = period.storageKey }
  }

  suspend fun setWidgetEnabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[KEY_WIDGET_ENABLED] = enabled }
  }

  suspend fun setWidgetAccountIds(accountIds: Set<Long>) {
    dataStore.edit { prefs ->
      prefs[KEY_WIDGET_ACCOUNT_IDS] = accountIds.map { it.toString() }.toSet()
    }
  }

  suspend fun toggleWidgetAccountId(accountId: Long, allAccountIds: Set<Long>) {
    dataStore.edit { prefs ->
      val current =
        prefs[KEY_WIDGET_ACCOUNT_IDS]?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()
      val effective = if (current.isEmpty()) allAccountIds else current
      val next =
        if (accountId in effective) effective - accountId else effective + accountId
      prefs[KEY_WIDGET_ACCOUNT_IDS] =
        if (allAccountIds.isNotEmpty() && next.containsAll(allAccountIds)) {
          emptySet()
        } else {
          next.map { it.toString() }.toSet()
        }
    }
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
      prefs[KEY_PREFS_UPDATED_AT_MS] = System.currentTimeMillis()
    }
  }

  suspend fun addOwnPhoneNumber(phone: String) {
    val normalized = phone.trim()
    if (normalized.isEmpty()) return
    dataStore.edit { prefs ->
      val current = prefs[KEY_OWN_PHONES] ?: emptySet()
      prefs[KEY_OWN_PHONES] = current + normalized
      prefs[KEY_PREFS_UPDATED_AT_MS] = System.currentTimeMillis()
    }
  }

  suspend fun removeOwnPhoneNumber(phone: String) {
    dataStore.edit { prefs ->
      val current = prefs[KEY_OWN_PHONES] ?: emptySet()
      prefs[KEY_OWN_PHONES] = current - phone
      prefs[KEY_PREFS_UPDATED_AT_MS] = System.currentTimeMillis()
    }
  }

  suspend fun addOwnNameAlias(name: String) {
    val normalized = name.trim()
    if (normalized.isEmpty()) return
    dataStore.edit { prefs ->
      val current = prefs[KEY_OWN_NAMES] ?: emptySet()
      prefs[KEY_OWN_NAMES] = current + normalized
      prefs[KEY_PREFS_UPDATED_AT_MS] = System.currentTimeMillis()
    }
  }

  suspend fun removeOwnNameAlias(name: String) {
    dataStore.edit { prefs ->
      val current = prefs[KEY_OWN_NAMES] ?: emptySet()
      prefs[KEY_OWN_NAMES] = current - name
      prefs[KEY_PREFS_UPDATED_AT_MS] = System.currentTimeMillis()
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
      prefs[KEY_PREFS_UPDATED_AT_MS] = System.currentTimeMillis()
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
      prefs[KEY_PREFS_UPDATED_AT_MS] = System.currentTimeMillis()
    }
  }

  suspend fun setThemeMode(mode: AppThemeMode) {
    dataStore.edit { prefs ->
      prefs[KEY_THEME_MODE] = mode.storageKey
      prefs[KEY_PREFS_UPDATED_AT_MS] = System.currentTimeMillis()
    }
  }

  suspend fun setAppLanguage(language: AppLanguage) {
    dataStore.edit { prefs ->
      prefs[KEY_APP_LANGUAGE] = language.storageKey
      prefs[KEY_PREFS_UPDATED_AT_MS] = System.currentTimeMillis()
    }
  }

  suspend fun setReduceMotionEnabled(enabled: Boolean) {
    dataStore.edit { prefs ->
      prefs[KEY_REDUCE_MOTION_ENABLED] = enabled
      prefs[KEY_ANIMATION_MODE] =
        if (enabled) AnimationMode.REDUCED.storageKey else AnimationMode.FULL.storageKey
    }
  }

  suspend fun setAnimationMode(mode: AnimationMode) {
    dataStore.edit { prefs ->
      prefs[KEY_ANIMATION_MODE] = mode.storageKey
      prefs[KEY_REDUCE_MOTION_ENABLED] = mode != AnimationMode.FULL
    }
  }

  suspend fun setAutoScanOnOpenEnabled(enabled: Boolean) {
    dataStore.edit { prefs ->
      prefs[KEY_AUTO_SCAN_ON_OPEN] = enabled
      prefs[KEY_PREFS_UPDATED_AT_MS] = System.currentTimeMillis()
    }
  }

  suspend fun setTransactionAlertsEnabled(enabled: Boolean) {
    dataStore.edit { prefs ->
      prefs[KEY_TX_ALERTS_ENABLED] = enabled
      prefs[KEY_PREFS_UPDATED_AT_MS] = System.currentTimeMillis()
    }
  }

  suspend fun setDailySummaryEnabled(enabled: Boolean) {
    dataStore.edit { prefs ->
      prefs[KEY_DAILY_SUMMARY_ENABLED] = enabled
      prefs[KEY_PREFS_UPDATED_AT_MS] = System.currentTimeMillis()
    }
  }

  suspend fun setWeeklySummaryEnabled(enabled: Boolean) {
    dataStore.edit { prefs ->
      prefs[KEY_WEEKLY_SUMMARY_ENABLED] = enabled
      prefs[KEY_PREFS_UPDATED_AT_MS] = System.currentTimeMillis()
    }
  }

  suspend fun setMonthlySummaryEnabled(enabled: Boolean) {
    dataStore.edit { prefs ->
      prefs[KEY_MONTHLY_SUMMARY_ENABLED] = enabled
      prefs[KEY_PREFS_UPDATED_AT_MS] = System.currentTimeMillis()
    }
  }

  suspend fun setWeeklyLoanRemindersEnabled(enabled: Boolean) {
    dataStore.edit { prefs ->
      prefs[KEY_WEEKLY_LOAN_REMINDERS_ENABLED] = enabled
      prefs[KEY_PREFS_UPDATED_AT_MS] = System.currentTimeMillis()
    }
  }

  suspend fun setLastAutoScanAtMillis(timestampMillis: Long) {
    dataStore.edit { prefs -> prefs[KEY_LAST_AUTO_SCAN_MS] = timestampMillis }
  }

  suspend fun setLastCloudSyncAtMillis(timestampMillis: Long) {
    dataStore.edit { prefs -> prefs[KEY_LAST_CLOUD_SYNC_AT_MS] = timestampMillis }
  }

  suspend fun applyCloudPreferencesSnapshot(
    telebirrSenders: Set<String>,
    boaSenders: Set<String>,
    cbeSenders: Set<String>,
    ownPhoneNumbers: Set<String>,
    ownNameAliases: Set<String>,
    themeModeKey: String,
    appLanguageKey: String,
    balanceMasked: Boolean,
    maskedBalanceKeys: Set<String>,
    revealedBalanceKeys: Set<String>,
    autoScanOnOpenEnabled: Boolean,
    transactionAlertsEnabled: Boolean,
    dailySummaryEnabled: Boolean,
    weeklySummaryEnabled: Boolean,
    monthlySummaryEnabled: Boolean,
    weeklyLoanRemindersEnabled: Boolean,
    clientUpdatedAtMillis: Long,
  ) {
    dataStore.edit { prefs ->
      if (telebirrSenders.isNotEmpty()) prefs[KEY_TELEBIRR_SENDERS] = telebirrSenders
      if (boaSenders.isNotEmpty()) prefs[KEY_BOA_SENDERS] = boaSenders
      if (cbeSenders.isNotEmpty()) prefs[KEY_CBE_SENDERS] = cbeSenders
      prefs[KEY_OWN_PHONES] = ownPhoneNumbers
      prefs[KEY_OWN_NAMES] = ownNameAliases
      prefs[KEY_THEME_MODE] = AppThemeMode.fromStorageKey(themeModeKey).storageKey
      prefs[KEY_APP_LANGUAGE] = AppLanguage.fromStorageKey(appLanguageKey).storageKey
      prefs[KEY_BALANCE_MASKED] = balanceMasked
      prefs[KEY_MASKED_BALANCE_KEYS] = maskedBalanceKeys
      prefs[KEY_REVEALED_BALANCE_KEYS] = revealedBalanceKeys
      prefs[KEY_AUTO_SCAN_ON_OPEN] = autoScanOnOpenEnabled
      prefs[KEY_TX_ALERTS_ENABLED] = transactionAlertsEnabled
      prefs[KEY_DAILY_SUMMARY_ENABLED] = dailySummaryEnabled
      prefs[KEY_WEEKLY_SUMMARY_ENABLED] = weeklySummaryEnabled
      prefs[KEY_MONTHLY_SUMMARY_ENABLED] = monthlySummaryEnabled
      prefs[KEY_WEEKLY_LOAN_REMINDERS_ENABLED] = weeklyLoanRemindersEnabled
      prefs[KEY_PREFS_UPDATED_AT_MS] = clientUpdatedAtMillis
    }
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
    val KEY_PREFS_UPDATED_AT_MS = longPreferencesKey("cloud_prefs_updated_at_millis")
    val KEY_LAST_CLOUD_SYNC_AT_MS = longPreferencesKey("last_cloud_sync_at_millis")
    val KEY_AI_PROVIDER_ORDER = stringPreferencesKey("ai_provider_order")
    val KEY_AI_ENABLED_PROVIDERS = stringSetPreferencesKey("ai_enabled_providers")
    val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    val KEY_CALENDAR_MODE = stringPreferencesKey("calendar_mode")
    val KEY_USD_RATE_ETB = stringPreferencesKey("usd_rate_etb")
    val KEY_RECENT_CASH_CAT_IDS = stringPreferencesKey("recent_cash_category_ids")
    val KEY_AI_OPT_OUT_PROVIDERS = stringSetPreferencesKey("ai_opt_out_providers")
    val KEY_QUICK_ADD_NOTIFICATION = booleanPreferencesKey("quick_add_notification_enabled")
    val KEY_REDUCE_MOTION_ENABLED = booleanPreferencesKey("reduce_motion_enabled")
    val KEY_ANIMATION_MODE = stringPreferencesKey("animation_mode")
    val KEY_CLOUD_SYNC_ENABLED = booleanPreferencesKey("cloud_sync_enabled")
    val KEY_HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
    val KEY_NUMBER_FORMAT = stringPreferencesKey("number_format")
    val KEY_DISABLED_SENDERS = stringSetPreferencesKey("disabled_senders")
    val KEY_OWN_TRANSFER_MATCHING_ENABLED = booleanPreferencesKey("own_transfer_matching_enabled")
    val KEY_SUMMARY_HOUR = intPreferencesKey("summary_delivery_hour")
    val KEY_SUMMARY_MINUTE = intPreferencesKey("summary_delivery_minute")
    val KEY_BUDGET_ALERT_80_ENABLED = booleanPreferencesKey("budget_alert_80_enabled")
    val KEY_BUDGET_ALERT_100_ENABLED = booleanPreferencesKey("budget_alert_100_enabled")
    val KEY_LEDGER_DEFAULT_PERIOD = stringPreferencesKey("ledger_default_period")
    val KEY_WIDGET_ENABLED = booleanPreferencesKey("widget_enabled")
    val KEY_WIDGET_ACCOUNT_IDS = stringSetPreferencesKey("widget_account_ids")
  }
}
