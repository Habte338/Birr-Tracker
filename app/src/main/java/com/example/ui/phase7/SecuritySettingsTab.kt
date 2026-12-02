package com.example.ui.phase7

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.security.AnimationMode
import com.example.core.security.AppLanguage
import com.example.core.security.AppThemeMode
import com.example.core.security.BiometricHardwareStatus
import com.example.core.security.BiometricPromptHelper
import com.example.core.security.PinHashManager
import com.example.domain.model.CalendarMode
import com.example.domain.model.Money
import com.example.domain.notifications.SummaryPeriod
import com.example.ui.phase3.BirrTrackerUiState
import com.example.ui.theme.BirrCard
import com.example.ui.theme.SemanticIncome
import com.example.ui.theme.rememberIsLowRamDevice
import com.example.ui.theme.rememberSystemReduceMotion
import java.math.BigDecimal

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecuritySettingsTab(
  state: BirrTrackerUiState,
  onSavePin: (String) -> String?,
  onRemovePin: (String) -> String?,
  onToggleAppLock: (Boolean) -> String?,
  onToggleBiometric: (Boolean) -> Unit,
  onToggleFlagSecure: (Boolean) -> Unit,
  onSelectAutoLockTimeout: (Int) -> Unit,
  onLockNow: () -> Unit,
  modifier: Modifier = Modifier,
  onToggleBalanceMask: () -> Unit = {},
  onSelectThemeMode: (AppThemeMode) -> Unit = {},
  onSelectAppLanguage: (AppLanguage) -> Unit = {},
  onToggleAutoScanOnOpen: (Boolean) -> Unit = {},
  onToggleTransactionAlerts: (Boolean) -> Unit = {},
  onToggleDailySummary: (Boolean) -> Unit = {},
  onToggleWeeklySummary: (Boolean) -> Unit = {},
  onToggleMonthlySummary: (Boolean) -> Unit = {},
  onSendSummaryNow: (SummaryPeriod) -> String = { "" },
  onToggleWeeklyLoanReminders: (Boolean) -> Unit = {},
  onSendLoanReminderNow: () -> String = { "" },
  calendarMode: CalendarMode = CalendarMode.GREGORIAN,
  onSelectCalendarMode: (CalendarMode) -> Unit = {},
  quickAddNotificationEnabled: Boolean = false,
  onToggleQuickAddNotification: (Boolean) -> Unit = {},
  listState: LazyListState = rememberLazyListState(),
  onToggleReduceMotion: (Boolean) -> Unit = {},
  onSelectAnimationMode: (AnimationMode) -> Unit = {},
  usdExchangeRateToEtb: BigDecimal = Money.DEFAULT_USD_RATE_ETB,
  onUpdateUsdExchangeRate: (BigDecimal) -> Unit = {},
) {
  val context = LocalContext.current
  val security = state.securitySettings
  val systemReduceMotion = rememberSystemReduceMotion()
  val isLowRam = rememberIsLowRamDevice()
  val notifications = state.notificationSettings
  val biometricStatus = remember(context) { BiometricPromptHelper.checkStatus(context) }

  var hasNotificationPermission by remember {
    mutableStateOf(
      Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
    )
  }
  val notifPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasNotificationPermission = granted
    }

  var showSetPinDialog by remember { mutableStateOf(false) }
  var showRemovePinDialog by remember { mutableStateOf(false) }
  var securityMessage by remember { mutableStateOf<String?>(null) }
  var summaryPreviewStatus by remember { mutableStateOf<String?>(null) }
  var usdRateText by remember(usdExchangeRateToEtb) { mutableStateOf(usdExchangeRateToEtb.toPlainString()) }
  var usdRateStatus by remember { mutableStateOf<String?>(null) }
  var usdRateError by remember { mutableStateOf<String?>(null) }

  Box(modifier = modifier.fillMaxSize()) {
    LazyColumn(
      state = listState,
      modifier = Modifier.fillMaxSize().testTag("security_list"),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
    // App Lock & Biometric Protection Card
    item {
      BirrCard(
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Filled.Lock,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(R.string.security_settings_title),
              style = MaterialTheme.typography.titleMedium,
              modifier = Modifier.semantics { heading() },
            )
          }

          Text(
            text =
              if (security.hasPinConfigured && security.appLockEnabled) {
                "Vault protection active (${security.pinLength}-digit PBKDF2 PIN" +
                  if (security.biometricEnabled) " + Biometrics)." else ")."
              } else if (security.hasPinConfigured) {
                "PIN is configured, but App Lock is currently paused."
              } else {
                "Set a ${PinHashManager.MIN_PIN_LENGTH} to ${PinHashManager.MAX_PIN_LENGTH} digit App PIN to lock Birr Tracker on launch and background resume."
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = { showSetPinDialog = true },
              modifier =
                Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("set_pin_btn"),
            ) {
              Icon(Icons.Filled.Password, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (security.hasPinConfigured) "Change PIN" else "Set App PIN")
            }

            if (security.hasPinConfigured) {
              OutlinedButton(
                onClick = { showRemovePinDialog = true },
                modifier =
                  Modifier.defaultMinSize(minHeight = 48.dp).testTag("remove_pin_btn"),
              ) {
                Text("Remove PIN")
              }
            }
          }

          HorizontalDivider()

          // Enable App Lock Switch
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
              Text("Require PIN on Launch & Resume", style = MaterialTheme.typography.bodyMedium)
              Text(
                text = "Locks after 5 wrong tries for 30 seconds",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = security.appLockEnabled && security.hasPinConfigured,
              onCheckedChange = { enabled ->
                if (enabled && !security.hasPinConfigured) {
                  showSetPinDialog = true
                } else {
                  securityMessage = onToggleAppLock(enabled)
                }
              },
              modifier = Modifier.testTag("app_lock_switch"),
            )
          }

          // Biometric Switch
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Filled.Fingerprint,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Biometric Unlock", style = MaterialTheme.typography.bodyMedium)
              }
              Text(
                text = biometricStatus.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = security.biometricEnabled,
              enabled = security.hasPinConfigured && biometricStatus == BiometricHardwareStatus.AVAILABLE,
              onCheckedChange = onToggleBiometric,
              modifier = Modifier.testTag("biometric_switch"),
            )
          }

          // Auto-Lock Timeout Chips
          Text("Auto-Lock Delay When Backgrounded", style = MaterialTheme.typography.labelLarge)
          val timeoutOptions =
            listOf(0 to "Immediate", 30 to "30s", 60 to "1 min", 300 to "5 min", 900 to "15 min")
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            timeoutOptions.forEach { (seconds, label) ->
              FilterChip(
                selected = security.autoLockTimeoutSeconds == seconds,
                onClick = { onSelectAutoLockTimeout(seconds) },
                enabled = security.hasPinConfigured,
                label = { Text(label) },
                modifier = Modifier.testTag("timeout_chip_$seconds"),
              )
            }
          }

          if (security.hasPinConfigured && security.appLockEnabled) {
            OutlinedButton(
              onClick = onLockNow,
              modifier =
                Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("lock_now_btn"),
            ) {
              Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text(stringResource(R.string.action_lock_now))
            }
          }

          securityMessage?.let { msg ->
            Text(
              text = msg,
              color = MaterialTheme.colorScheme.primary,
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.testTag("security_status_text"),
            )
          }
        }
      }
    }

    // FLAG_SECURE & Hardening Card
    item {
      BirrCard(
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              modifier = Modifier.weight(1f).padding(end = 12.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Icon(
                imageVector = Icons.Filled.ScreenshotMonitor,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 2.dp),
              )
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text(
                  text = stringResource(R.string.flag_secure_title),
                  style = MaterialTheme.typography.titleSmall,
                )
                Text(
                  text = stringResource(R.string.flag_secure_subtitle),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Switch(
              checked = security.flagSecureEnabled,
              onCheckedChange = onToggleFlagSecure,
              modifier = Modifier.testTag("flag_secure_switch"),
            )
          }

          HorizontalDivider()

          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Filled.Shield,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Vault Hardening Checklist",
              style = MaterialTheme.typography.titleSmall,
            )
          }

          HardeningAuditRow("SQLCipher AES-256 DB with Keystore AES-GCM wrapped key")
          HardeningAuditRow("noBackupFilesDir key isolation & android:allowBackup=\"false\"")
          HardeningAuditRow("Salted PBKDF2-HMAC-SHA256 PIN (120k iterations) + 5-try lockout")
          HardeningAuditRow("Release log stripping & zero storage permissions for CSV/PDF")
        }
      }
    }

    // Appearance, Balance Masking & Language Card (Habte-inspired Ethiopian UX)
    item {
      BirrCard(
        modifier = Modifier.fillMaxWidth().testTag("appearance_language_card"),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Filled.Palette,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(R.string.appearance_language_title),
              style = MaterialTheme.typography.titleMedium,
              modifier = Modifier.semantics { heading() },
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              modifier = Modifier.weight(1f).padding(end = 12.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Icon(
                imageVector = Icons.Filled.VisibilityOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 2.dp),
              )
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text(
                  text = stringResource(R.string.balance_masking_title),
                  style = MaterialTheme.typography.titleSmall,
                )
                Text(
                  text = stringResource(R.string.balance_masking_subtitle),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Switch(
              checked = security.balanceMasked,
              onCheckedChange = { onToggleBalanceMask() },
              modifier = Modifier.testTag("balance_masking_switch"),
            )
          }

          HorizontalDivider()

          Text(
            text = stringResource(R.string.theme_mode_label),
            style = MaterialTheme.typography.labelLarge,
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppThemeMode.entries.forEach { mode ->
              FilterChip(
                selected = security.themeMode == mode,
                onClick = { onSelectThemeMode(mode) },
                label = { Text(mode.label) },
                modifier = Modifier.testTag("theme_chip_${mode.storageKey}"),
              )
            }
          }

          HorizontalDivider()

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Translate,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = stringResource(R.string.language_mode_label),
              style = MaterialTheme.typography.labelLarge,
            )
          }
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppLanguage.entries.forEach { lang ->
              FilterChip(
                selected = security.appLanguage == lang,
                onClick = { onSelectAppLanguage(lang) },
                label = { Text(lang.nativeLabel) },
                modifier = Modifier.testTag("lang_chip_${lang.storageKey}"),
              )
            }
          }

          HorizontalDivider()

          Text(
            text = "Calendar Mode / የቀን መቁጠሪያ",
            style = MaterialTheme.typography.labelLarge,
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CalendarMode.entries.forEach { cal ->
              FilterChip(
                selected = calendarMode == cal,
                onClick = { onSelectCalendarMode(cal) },
                label = { Text(cal.label) },
                modifier = Modifier.testTag("calendar_chip_${cal.storageKey}"),
              )
            }
          }

          HorizontalDivider()

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              modifier = Modifier.weight(1f).padding(end = 12.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Icon(
                imageVector = Icons.Filled.Animation,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 2.dp),
              )
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text(
                  text = "Reduce Motion (In-App)",
                  style = MaterialTheme.typography.titleSmall,
                )
                Text(
                  text = "Disables count-up animations, staggered reveals, and spring effects inside Birr Tracker",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Switch(
              checked = security.isReduceMotionActive(systemReduceMotion, isLowRam),
              onCheckedChange = onToggleReduceMotion,
              modifier = Modifier.testTag("reduce_motion_switch"),
            )
          }

          val activeAnimationMode = security.effectiveAnimationMode(systemReduceMotion, isLowRam)
          Text(
            text =
              if (security.animationMode == null) {
                "Animation Level (Following system reduce-motion setting)"
              } else {
                "Animation Level"
              },
            style = MaterialTheme.typography.labelLarge,
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AnimationMode.entries.forEach { mode ->
              FilterChip(
                selected = activeAnimationMode == mode,
                onClick = { onSelectAnimationMode(mode) },
                label = { Text(mode.label) },
                modifier = Modifier.testTag("anim_mode_${mode.storageKey}"),
              )
            }
          }
        }
      }
    }

    // Currency & Exchange Rate Card
    item {
      BirrCard(
        modifier = Modifier.fillMaxWidth().testTag("usd_exchange_rate_card"),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Filled.CurrencyExchange,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Currency & USD Exchange Rate",
              style = MaterialTheme.typography.titleMedium,
              modifier = Modifier.semantics { heading() },
            )
          }
          Text(
            text = "Current default conversion for USD remittances & multi-currency totals: 1 USD = ${Money.formatEtb(usdExchangeRateToEtb)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedTextField(
              value = usdRateText,
              onValueChange = { raw ->
                if (raw.all { it.isDigit() || it == '.' }) {
                  usdRateText = raw
                  usdRateError = null
                  usdRateStatus = null
                }
              },
              label = { Text("1 USD in ETB") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              isError = usdRateError != null,
              modifier = Modifier.weight(1f).testTag("usd_rate_input"),
            )
            Button(
              onClick = {
                val parsed = usdRateText.trim().toBigDecimalOrNull()
                if (parsed == null || parsed <= BigDecimal.ZERO) {
                  usdRateError = "Enter a valid positive ETB rate."
                } else {
                  val normalized = Money.normalizeScale(parsed)
                  onUpdateUsdExchangeRate(normalized)
                  usdRateText = normalized.toPlainString()
                  usdRateError = null
                  usdRateStatus = "Saved exchange rate: 1 USD = ${Money.formatEtb(normalized)}"
                }
              },
              modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("save_usd_rate_btn"),
            ) {
              Text("Save Rate")
            }
          }
          usdRateError?.let { err ->
            Text(
              text = err,
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.bodySmall,
            )
          }
          usdRateStatus?.let { ok ->
            Text(
              text = ok,
              color = MaterialTheme.colorScheme.primary,
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.testTag("usd_rate_status_text"),
            )
          }
        }
      }
    }

    // Auto-Scan & Daily / Weekly / Monthly Summary Notifications Card
    item {
      BirrCard(
        modifier = Modifier.fillMaxWidth().testTag("notifications_summaries_card"),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Filled.NotificationsActive,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(R.string.alerts_summaries_title),
              style = MaterialTheme.typography.titleMedium,
              modifier = Modifier.semantics { heading() },
            )
          }

          if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            OutlinedButton(
              onClick = {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
              },
              modifier = Modifier.fillMaxWidth().testTag("grant_notif_permission_btn"),
            ) {
              Text("Enable Android Notification Permission")
            }
          }

          NotificationSettingSwitchRow(
            title = "Auto-Scan Incoming SMS on Open",
            subtitle = "Automatically scans new Telebirr, BOA & CBE SMS when you open or resume the app",
            checked = notifications.autoScanOnOpenEnabled,
            onCheckedChange = onToggleAutoScanOnOpen,
            switchTestTag = "auto_scan_switch",
          )

          NotificationSettingSwitchRow(
            title = "Instant Transaction Notifications",
            subtitle = "Shows an alert immediately whenever an SMS debit or deposit is recorded",
            checked = notifications.transactionAlertsEnabled,
            onCheckedChange = onToggleTransactionAlerts,
            switchTestTag = "tx_alerts_switch",
          )

          HorizontalDivider()

          NotificationSettingSwitchRow(
            title = "Daily Financial Summary",
            subtitle = "Today: +${Money.formatDisplayEtb(state.dailySummary.totalIncome, security.balanceMasked)} / -${Money.formatDisplayEtb(state.dailySummary.totalExpense, security.balanceMasked)}",
            checked = notifications.dailySummaryEnabled,
            onCheckedChange = onToggleDailySummary,
            switchTestTag = "daily_summary_switch",
          )

          NotificationSettingSwitchRow(
            title = "Weekly Financial Summary",
            subtitle = "This week: +${Money.formatDisplayEtb(state.weeklySummary.totalIncome, security.balanceMasked)} / -${Money.formatDisplayEtb(state.weeklySummary.totalExpense, security.balanceMasked)}",
            checked = notifications.weeklySummaryEnabled,
            onCheckedChange = onToggleWeeklySummary,
            switchTestTag = "weekly_summary_switch",
          )

          NotificationSettingSwitchRow(
            title = "Monthly Financial Summary",
            subtitle = "This month: +${Money.formatDisplayEtb(state.monthlySummary.totalIncome, security.balanceMasked)} / -${Money.formatDisplayEtb(state.monthlySummary.totalExpense, security.balanceMasked)}",
            checked = notifications.monthlySummaryEnabled,
            onCheckedChange = onToggleMonthlySummary,
            switchTestTag = "monthly_summary_switch",
          )

          NotificationSettingSwitchRow(
            title = "Weekly Open Loan Reminders",
            subtitle = "Every Monday morning: ${state.loanSummary.openCount} open entry(ies)",
            checked = notifications.weeklyLoanRemindersEnabled,
            onCheckedChange = onToggleWeeklyLoanReminders,
            switchTestTag = "weekly_loan_reminder_switch",
          )

          NotificationSettingSwitchRow(
            title = "Persistent Quick-Add Cash Notification",
            subtitle = "Pin a status-bar shortcut for instant 1-tap cash expense logging",
            checked = quickAddNotificationEnabled,
            onCheckedChange = { enabled ->
              if (enabled && !hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
              }
              onToggleQuickAddNotification(enabled)
            },
            switchTestTag = "quick_add_notification_switch",
          )

          Text(
            text = "Send Summary Notification Now",
            style = MaterialTheme.typography.labelLarge,
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SummaryPeriod.entries.forEach { period ->
              AssistChip(
                onClick = { summaryPreviewStatus = onSendSummaryNow(period) },
                label = { Text(period.label) },
                modifier = Modifier.testTag("preview_${period.storageKey}_summary_chip"),
              )
            }
            AssistChip(
              onClick = { summaryPreviewStatus = onSendLoanReminderNow() },
              label = { Text("Loans") },
              modifier = Modifier.testTag("preview_loan_reminder_chip"),
            )
          }

          summaryPreviewStatus?.takeIf { it.isNotBlank() }?.let { msg ->
            Text(
              text = msg,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.testTag("summary_preview_status"),
            )
          }
        }
      }
    }
    }

    if (showSetPinDialog) {
      SetPinDialog(
        onDismiss = { showSetPinDialog = false },
        onSave = { pin ->
          val err = onSavePin(pin)
          if (err == null) {
            securityMessage = "App PIN saved and App Lock enabled."
            showSetPinDialog = false
          }
          err
        },
      )
    }

    if (showRemovePinDialog) {
      VerifyPinToRemoveDialog(
        onDismiss = { showRemovePinDialog = false },
        onConfirmRemove = { currentPin ->
          val err = onRemovePin(currentPin)
          if (err == null) {
            securityMessage = "App PIN removed and App Lock disabled."
            showRemovePinDialog = false
          }
          err
        },
      )
    }
  }
}

@Composable
private fun InWindowModalDialog(
  onDismiss: () -> Unit,
  title: String,
  content: @Composable () -> Unit,
  actions: @Composable () -> Unit,
) {
  BackHandler(onBack = onDismiss)
  Box(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f))
          .pointerInput(onDismiss) { detectTapGestures { onDismiss() } },
    )
    Surface(
      shape = AlertDialogDefaults.shape,
      color = AlertDialogDefaults.containerColor,
      tonalElevation = AlertDialogDefaults.TonalElevation,
      shadowElevation = 6.dp,
      modifier =
        Modifier.padding(24.dp)
          .fillMaxWidth()
          .widthIn(max = 420.dp)
          .pointerInput(Unit) { detectTapGestures {} },
    ) {
      Column(
        modifier = Modifier.padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.headlineSmall,
          color = AlertDialogDefaults.titleContentColor,
        )
        content()
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          actions()
        }
      }
    }
  }
}

@Composable
private fun HardeningAuditRow(text: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(
      imageVector = Icons.Filled.CheckCircle,
      contentDescription = null,
      tint = SemanticIncome,
      modifier = Modifier.size(16.dp),
    )
    Text(
      text = text,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun NotificationSettingSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  switchTestTag: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(title, style = MaterialTheme.typography.bodyMedium)
      Text(
        text = subtitle,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(switchTestTag),
    )
  }
}

@Composable
fun SetPinDialog(
  onDismiss: () -> Unit,
  onSave: (String) -> String?,
) {
  var pin by remember { mutableStateOf("") }
  var confirmPin by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }

  InWindowModalDialog(
    onDismiss = onDismiss,
    title = "Set App PIN",
    content = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Choose a ${PinHashManager.MIN_PIN_LENGTH} to ${PinHashManager.MAX_PIN_LENGTH} digit numeric PIN.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = pin,
          onValueChange = { input ->
            if (input.length <= PinHashManager.MAX_PIN_LENGTH && input.all { it.isDigit() }) {
              pin = input
              error = null
            }
          },
          label = { Text("New PIN") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          modifier = Modifier.fillMaxWidth().testTag("set_pin_input"),
        )
        OutlinedTextField(
          value = confirmPin,
          onValueChange = { input ->
            if (input.length <= PinHashManager.MAX_PIN_LENGTH && input.all { it.isDigit() }) {
              confirmPin = input
              error = null
            }
          },
          label = { Text("Confirm PIN") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          modifier = Modifier.fillMaxWidth().testTag("confirm_pin_input"),
        )
        error?.let {
          Text(
            text = it,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("set_pin_error"),
          )
        }
      }
    },
    actions = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
      Spacer(modifier = Modifier.width(8.dp))
      Button(
        onClick = {
          error =
            when {
              !PinHashManager.isValidPinFormat(pin) -> "PIN must be 4 to 7 numeric digits."
              pin != confirmPin -> "PIN entries do not match."
              else -> onSave(pin)
            }
        },
        modifier = Modifier.testTag("save_pin_confirm_btn"),
      ) {
        Text("Save PIN")
      }
    },
  )
}

@Composable
private fun VerifyPinToRemoveDialog(
  onDismiss: () -> Unit,
  onConfirmRemove: (String) -> String?,
) {
  var currentPin by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }

  InWindowModalDialog(
    onDismiss = onDismiss,
    title = "Verify Current PIN",
    content = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Enter your current App PIN to disable App Lock and clear stored PIN credentials.",
          style = MaterialTheme.typography.bodySmall,
        )
        OutlinedTextField(
          value = currentPin,
          onValueChange = { input ->
            if (input.length <= PinHashManager.MAX_PIN_LENGTH && input.all { it.isDigit() }) {
              currentPin = input
              error = null
            }
          },
          label = { Text("Current PIN") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          modifier = Modifier.fillMaxWidth().testTag("verify_remove_pin_input"),
        )
        error?.let {
          Text(
            text = it,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
          )
        }
      }
    },
    actions = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
      Spacer(modifier = Modifier.width(8.dp))
      Button(
        onClick = { error = onConfirmRemove(currentPin) },
        modifier = Modifier.testTag("confirm_remove_pin_btn"),
      ) {
        Text("Remove PIN")
      }
    },
  )
}
