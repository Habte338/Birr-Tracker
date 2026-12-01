package com.example.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.core.security.AppLanguage
import com.example.core.security.AppThemeMode
import com.example.data.local.db.BirrTrackerDatabase
import com.example.data.local.db.entity.AccountEntity
import com.example.data.local.db.entity.BudgetEntity
import com.example.data.local.db.entity.CategoryEntity
import com.example.data.local.db.entity.CategoryRuleEntity
import com.example.data.local.db.entity.EqubContributionEntity
import com.example.data.local.db.entity.EqubGroupEntity
import com.example.data.local.db.entity.LoanEntity
import com.example.data.local.db.entity.RawSmsRecordEntity
import com.example.data.local.db.entity.RecurringRuleEntity
import com.example.data.local.db.entity.SavingsGoalEntity
import com.example.data.local.db.entity.TransactionEntity
import com.example.data.local.db.entity.TransactionSplitEntity
import com.example.data.local.preferences.UserPreferencesRepository
import com.example.domain.model.CalendarMode
import com.example.domain.model.EqubFrequency
import com.example.domain.model.LoanDirection
import com.example.domain.model.Money
import com.example.domain.model.ParseConfidence
import com.example.domain.model.RawSmsParseStatus
import com.example.domain.model.RecurringFrequency
import com.example.domain.model.RuleMatchType
import com.example.domain.model.SenderConfiguration
import com.example.domain.model.SenderType
import com.example.domain.model.TransactionSource
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import dagger.hilt.android.qualifiers.ApplicationContext
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class EncryptedBackupEnvelope(
  val format: String = FORMAT_V1,
  val kdf: String = "PBKDF2WithHmacSHA256",
  val iterations: Int = PBKDF2_ITERATIONS,
  val saltB64: String,
  val ivB64: String,
  val ciphertextB64: String,
) {
  companion object {
    const val FORMAT_V1 = "birr-tracker-enc-v1"
    const val PBKDF2_ITERATIONS = 120_000
  }
}

@Serializable
data class BackupAccountDto(
  val id: Long,
  val senderType: String,
  val senderKey: String,
  val maskedNumber: String? = null,
  val accountKey: String,
  val displayName: String,
  val currentBalance: String? = null,
  val lastBalanceUpdatedAt: Long? = null,
  val currency: String,
  val hasBalanceDiscrepancy: Boolean,
  val isArchived: Boolean,
  val syncId: String,
  val clientUpdatedAtMillis: Long,
  val deletedAtMillis: Long? = null,
)

@Serializable
data class BackupCategoryDto(
  val id: Long,
  val name: String,
  val iconKey: String,
  val colorHex: Long,
  val isSystem: Boolean,
  val isInternalTransfer: Boolean,
  val isCustom: Boolean,
  val sortOrder: Int,
  val syncId: String,
  val clientUpdatedAtMillis: Long,
  val deletedAtMillis: Long? = null,
)

@Serializable
data class BackupRuleDto(
  val id: Long,
  val pattern: String,
  val matchType: String,
  val categoryId: Long,
  val priority: Int,
  val isUserLearned: Boolean,
  val isEnabled: Boolean,
  val syncId: String,
  val clientUpdatedAtMillis: Long,
  val deletedAtMillis: Long? = null,
)

@Serializable
data class BackupRawSmsDto(
  val id: Long,
  val senderAddress: String,
  val body: String,
  val receivedAt: Long,
  val contentHash: String,
  val parseStatus: String,
  val parseError: String? = null,
  val parsedTransactionId: Long? = null,
  val parserVersion: Int = 1,
  val confidenceLabel: String? = null,
)

@Serializable
data class BackupTransactionDto(
  val id: Long,
  val accountId: Long,
  val categoryId: Long? = null,
  val amount: String,
  val fee: String,
  val vatOnFee: String,
  val otherCharges: String,
  val totalDebited: String,
  val currency: String,
  val type: String,
  val subtype: String,
  val source: String,
  val balanceAfter: String? = null,
  val counterpartyName: String? = null,
  val counterpartyAccount: String? = null,
  val accountMasked: String? = null,
  val referenceId: String? = null,
  val dedupeHash: String,
  val timestamp: Long,
  val receiptUrl: String? = null,
  val packageName: String? = null,
  val beneficiaryPhone: String? = null,
  val isForSomeoneElse: Boolean,
  val billerName: String? = null,
  val billReference: String? = null,
  val rawSender: String,
  val parseConfidence: String,
  val parserVersion: Int = 1,
  val needsReview: Boolean,
  val isExcludedFromTotals: Boolean,
  val linkedTransferGroupId: String? = null,
  val isTransferConfirmed: Boolean,
  val rawSmsId: Long? = null,
  val notes: String? = null,
  val tagsCsv: String = "",
  val receiptImagePath: String? = null,
  val recurringRuleId: Long? = null,
  val exchangeRateToEtb: String? = null,
  val createdAt: Long,
  val syncId: String,
  val clientUpdatedAtMillis: Long,
  val deletedAtMillis: Long? = null,
)

@Serializable
data class BackupBudgetDto(
  val id: Long,
  val categoryId: Long,
  val yearMonth: String,
  val monthlyLimit: String,
  val alert80Triggered: Boolean,
  val alert100Triggered: Boolean,
  val syncId: String,
  val clientUpdatedAtMillis: Long,
  val deletedAtMillis: Long? = null,
)

@Serializable
data class BackupLoanDto(
  val id: Long,
  val personName: String,
  val amount: String,
  val direction: String,
  val loanDateMillis: Long,
  val dueDateMillis: Long? = null,
  val isPaid: Boolean,
  val paidAtMillis: Long? = null,
  val notes: String? = null,
  val createdAtMillis: Long,
  val syncId: String,
  val clientUpdatedAtMillis: Long,
  val deletedAtMillis: Long? = null,
)

@Serializable
data class BackupRecurringRuleDto(
  val id: Long,
  val title: String,
  val amount: String,
  val currency: String,
  val type: String,
  val categoryId: Long? = null,
  val accountId: Long? = null,
  val frequency: String,
  val customIntervalDays: Int,
  val nextDueMillis: Long,
  val reminderDaysBefore: Int,
  val autoCreateEntry: Boolean,
  val isEnabled: Boolean,
  val lastTriggeredMillis: Long? = null,
  val notes: String? = null,
  val createdAtMillis: Long,
)

@Serializable
data class BackupEqubGroupDto(
  val id: Long,
  val name: String,
  val contributionAmount: String,
  val currency: String,
  val memberCount: Int,
  val payoutTurn: Int,
  val frequency: String,
  val nextDueMillis: Long,
  val startMillis: Long,
  val hasReceivedPayout: Boolean,
  val payoutReceivedMillis: Long? = null,
  val isArchived: Boolean,
  val notes: String? = null,
  val createdAtMillis: Long,
)

@Serializable
data class BackupEqubContributionDto(
  val id: Long,
  val equbId: Long,
  val roundNumber: Int,
  val amount: String,
  val paidAtMillis: Long,
  val isPayoutReceived: Boolean,
  val notes: String? = null,
)

@Serializable
data class BackupSavingsGoalDto(
  val id: Long,
  val name: String,
  val targetAmount: String,
  val currentAmount: String,
  val currency: String,
  val targetDateMillis: Long? = null,
  val iconKey: String,
  val colorHex: Long,
  val isCompleted: Boolean,
  val notes: String? = null,
  val createdAtMillis: Long,
)

@Serializable
data class BackupTransactionSplitDto(
  val id: Long,
  val transactionId: Long,
  val categoryId: Long? = null,
  val amount: String,
  val note: String? = null,
)

@Serializable
data class BackupPreferencesDto(
  val themeModeKey: String = AppThemeMode.SYSTEM.storageKey,
  val appLanguageKey: String = AppLanguage.SYSTEM.storageKey,
  val calendarMode: String = CalendarMode.GREGORIAN.name,
  val usdRateEtb: String = Money.DEFAULT_USD_RATE_ETB.toPlainString(),
  val telebirrSenders: List<String> = emptyList(),
  val boaSenders: List<String> = emptyList(),
  val cbeSenders: List<String> = emptyList(),
  val ownPhoneNumbers: List<String> = emptyList(),
  val ownNameAliases: List<String> = emptyList(),
)

@Serializable
data class BirrEncryptedBackupPayload(
  val schemaVersion: Int = 4,
  val exportedAtMillis: Long,
  val includesRawSms: Boolean,
  val accounts: List<BackupAccountDto>,
  val categories: List<BackupCategoryDto>,
  val rules: List<BackupRuleDto>,
  val rawSmsRecords: List<BackupRawSmsDto> = emptyList(),
  val transactions: List<BackupTransactionDto>,
  val budgets: List<BackupBudgetDto>,
  val loans: List<BackupLoanDto>,
  val recurringRules: List<BackupRecurringRuleDto>,
  val equbGroups: List<BackupEqubGroupDto>,
  val equbContributions: List<BackupEqubContributionDto>,
  val savingsGoals: List<BackupSavingsGoalDto>,
  val transactionSplits: List<BackupTransactionSplitDto>,
  val preferences: BackupPreferencesDto,
)

data class BackupExportSummary(
  val totalRecords: Int,
  val includesRawSms: Boolean,
  val byteSize: Int,
)

data class BackupRestoreSummary(
  val transactionsRestored: Int,
  val categoriesRestored: Int,
  val equbGroupsRestored: Int,
  val recurringRestored: Int,
  val goalsRestored: Int,
  val rawSmsRestored: Int,
)

@Singleton
class EncryptedBackupManager @Inject constructor(
  @ApplicationContext private val context: Context,
  private val database: BirrTrackerDatabase,
  private val preferencesRepository: UserPreferencesRepository,
) {
  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  suspend fun exportEncryptedBackup(
    destinationUri: Uri,
    passphrase: String,
    includeRawSms: Boolean,
  ): BackupExportSummary =
    withContext(Dispatchers.IO) {
      require(passphrase.length >= 6) { "Use a passphrase of at least 6 characters." }
      val payload = buildPayload(includeRawSms)
      val plainJson = json.encodeToString(payload)
      val encryptedBytes = encryptJsonToEnvelopeBytes(plainJson, passphrase)
      context.contentResolver.openOutputStream(destinationUri)?.use { out ->
        out.write(encryptedBytes)
        out.flush()
      } ?: error("Unable to open destination file for backup.")

      val count =
        payload.accounts.size +
          payload.categories.size +
          payload.rules.size +
          payload.transactions.size +
          payload.budgets.size +
          payload.loans.size +
          payload.recurringRules.size +
          payload.equbGroups.size +
          payload.equbContributions.size +
          payload.savingsGoals.size +
          payload.transactionSplits.size +
          payload.rawSmsRecords.size
      BackupExportSummary(
        totalRecords = count,
        includesRawSms = includeRawSms,
        byteSize = encryptedBytes.size,
      )
    }

  suspend fun restoreEncryptedBackup(
    sourceUri: Uri,
    passphrase: String,
  ): BackupRestoreSummary =
    withContext(Dispatchers.IO) {
      require(passphrase.isNotBlank()) { "Enter your backup passphrase." }
      val envelopeBytes =
        context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
          ?: error("Unable to read selected backup file.")
      val plainJson = decryptEnvelopeBytesToJson(envelopeBytes, passphrase)
      val payload = json.decodeFromString<BirrEncryptedBackupPayload>(plainJson)
      restorePayloadIntoDatabase(payload)
    }

  suspend fun buildPayload(includeRawSms: Boolean): BirrEncryptedBackupPayload {
    val accounts = database.accountDao().getAllAccountsIncludingDeleted()
    val categories = database.categoryDao().getAllCategoriesIncludingDeleted()
    val rules = database.categoryRuleDao().getAllRulesIncludingDeleted()
    val transactions = database.transactionDao().getAllIncludingDeleted()
    val budgets = database.budgetDao().getAllIncludingDeleted()
    val loans = database.loanDao().getAllLoansIncludingDeleted()
    val recurring = database.recurringRuleDao().getAll()
    val equbGroups = database.equbDao().getAllGroups()
    val equbContribs = database.equbDao().getAllContributions()
    val goals = database.savingsGoalDao().getAll()
    val splits = database.transactionSplitDao().getAll()
    val rawSms = if (includeRawSms) database.rawSmsDao().getAllRecords() else emptyList()

    val sec = preferencesRepository.securitySettings.first()
    val senders = preferencesRepository.senderConfiguration.first()
    val identity = preferencesRepository.userIdentityConfig.first()
    val calendarMode = preferencesRepository.calendarMode.first()
    val usdRate = preferencesRepository.usdExchangeRateToEtb.first()

    return BirrEncryptedBackupPayload(
      exportedAtMillis = System.currentTimeMillis(),
      includesRawSms = includeRawSms,
      accounts =
        accounts.map {
          BackupAccountDto(
            id = it.id,
            senderType = it.senderType.name,
            senderKey = it.senderKey,
            maskedNumber = it.maskedNumber,
            accountKey = it.accountKey,
            displayName = it.displayName,
            currentBalance = it.currentBalance?.toPlainString(),
            lastBalanceUpdatedAt = it.lastBalanceUpdatedAt,
            currency = it.currency,
            hasBalanceDiscrepancy = it.hasBalanceDiscrepancy,
            isArchived = it.isArchived,
            syncId = it.syncId,
            clientUpdatedAtMillis = it.clientUpdatedAtMillis,
            deletedAtMillis = it.deletedAtMillis,
          )
        },
      categories =
        categories.map {
          BackupCategoryDto(
            id = it.id,
            name = it.name,
            iconKey = it.iconKey,
            colorHex = it.colorHex,
            isSystem = it.isSystem,
            isInternalTransfer = it.isInternalTransfer,
            isCustom = it.isCustom,
            sortOrder = it.sortOrder,
            syncId = it.syncId,
            clientUpdatedAtMillis = it.clientUpdatedAtMillis,
            deletedAtMillis = it.deletedAtMillis,
          )
        },
      rules =
        rules.map {
          BackupRuleDto(
            id = it.id,
            pattern = it.pattern,
            matchType = it.matchType.name,
            categoryId = it.categoryId,
            priority = it.priority,
            isUserLearned = it.isUserLearned,
            isEnabled = it.isEnabled,
            syncId = it.syncId,
            clientUpdatedAtMillis = it.clientUpdatedAtMillis,
            deletedAtMillis = it.deletedAtMillis,
          )
        },
      rawSmsRecords =
        rawSms.map {
          BackupRawSmsDto(
            id = it.id,
            senderAddress = it.senderAddress,
            body = it.body,
            receivedAt = it.receivedAt,
            contentHash = it.contentHash,
            parseStatus = it.parseStatus.name,
            parseError = it.parseError,
            parsedTransactionId = it.parsedTransactionId,
            parserVersion = it.parserVersion,
            confidenceLabel = it.confidenceLabel,
          )
        },
      transactions =
        transactions.map {
          BackupTransactionDto(
            id = it.id,
            accountId = it.accountId,
            categoryId = it.categoryId,
            amount = it.amount.toPlainString(),
            fee = it.fee.toPlainString(),
            vatOnFee = it.vatOnFee.toPlainString(),
            otherCharges = it.otherCharges.toPlainString(),
            totalDebited = it.totalDebited.toPlainString(),
            currency = it.currency,
            type = it.type.name,
            subtype = it.subtype.name,
            source = it.source.name,
            balanceAfter = it.balanceAfter?.toPlainString(),
            counterpartyName = it.counterpartyName,
            counterpartyAccount = it.counterpartyAccount,
            accountMasked = it.accountMasked,
            referenceId = it.referenceId,
            dedupeHash = it.dedupeHash,
            timestamp = it.timestamp,
            receiptUrl = it.receiptUrl,
            packageName = it.packageName,
            beneficiaryPhone = it.beneficiaryPhone,
            isForSomeoneElse = it.isForSomeoneElse,
            billerName = it.billerName,
            billReference = it.billReference,
            rawSender = it.rawSender,
            parseConfidence = it.parseConfidence.name,
            parserVersion = it.parserVersion,
            needsReview = it.needsReview,
            isExcludedFromTotals = it.isExcludedFromTotals,
            linkedTransferGroupId = it.linkedTransferGroupId,
            isTransferConfirmed = it.isTransferConfirmed,
            rawSmsId = it.rawSmsId,
            notes = it.notes,
            tagsCsv = it.tagsCsv,
            receiptImagePath = it.receiptImagePath,
            recurringRuleId = it.recurringRuleId,
            exchangeRateToEtb = it.exchangeRateToEtb?.toPlainString(),
            createdAt = it.createdAt,
            syncId = it.syncId,
            clientUpdatedAtMillis = it.clientUpdatedAtMillis,
            deletedAtMillis = it.deletedAtMillis,
          )
        },
      budgets =
        budgets.map {
          BackupBudgetDto(
            id = it.id,
            categoryId = it.categoryId,
            yearMonth = it.yearMonth,
            monthlyLimit = it.monthlyLimit.toPlainString(),
            alert80Triggered = it.alert80Triggered,
            alert100Triggered = it.alert100Triggered,
            syncId = it.syncId,
            clientUpdatedAtMillis = it.clientUpdatedAtMillis,
            deletedAtMillis = it.deletedAtMillis,
          )
        },
      loans =
        loans.map {
          BackupLoanDto(
            id = it.id,
            personName = it.personName,
            amount = it.amount.toPlainString(),
            direction = it.direction.name,
            loanDateMillis = it.loanDateMillis,
            dueDateMillis = it.dueDateMillis,
            isPaid = it.isPaid,
            paidAtMillis = it.paidAtMillis,
            notes = it.notes,
            createdAtMillis = it.createdAtMillis,
            syncId = it.syncId,
            clientUpdatedAtMillis = it.clientUpdatedAtMillis,
            deletedAtMillis = it.deletedAtMillis,
          )
        },
      recurringRules =
        recurring.map {
          BackupRecurringRuleDto(
            id = it.id,
            title = it.title,
            amount = it.amount.toPlainString(),
            currency = it.currency,
            type = it.type.name,
            categoryId = it.categoryId,
            accountId = it.accountId,
            frequency = it.frequency.name,
            customIntervalDays = it.customIntervalDays,
            nextDueMillis = it.nextDueMillis,
            reminderDaysBefore = it.reminderDaysBefore,
            autoCreateEntry = it.autoCreateEntry,
            isEnabled = it.isEnabled,
            lastTriggeredMillis = it.lastTriggeredMillis,
            notes = it.notes,
            createdAtMillis = it.createdAtMillis,
          )
        },
      equbGroups =
        equbGroups.map {
          BackupEqubGroupDto(
            id = it.id,
            name = it.name,
            contributionAmount = it.contributionAmount.toPlainString(),
            currency = it.currency,
            memberCount = it.memberCount,
            payoutTurn = it.payoutTurn,
            frequency = it.frequency.name,
            nextDueMillis = it.nextDueMillis,
            startMillis = it.startMillis,
            hasReceivedPayout = it.hasReceivedPayout,
            payoutReceivedMillis = it.payoutReceivedMillis,
            isArchived = it.isArchived,
            notes = it.notes,
            createdAtMillis = it.createdAtMillis,
          )
        },
      equbContributions =
        equbContribs.map {
          BackupEqubContributionDto(
            id = it.id,
            equbId = it.equbId,
            roundNumber = it.roundNumber,
            amount = it.amount.toPlainString(),
            paidAtMillis = it.paidAtMillis,
            isPayoutReceived = it.isPayoutReceived,
            notes = it.notes,
          )
        },
      savingsGoals =
        goals.map {
          BackupSavingsGoalDto(
            id = it.id,
            name = it.name,
            targetAmount = it.targetAmount.toPlainString(),
            currentAmount = it.currentAmount.toPlainString(),
            currency = it.currency,
            targetDateMillis = it.targetDateMillis,
            iconKey = it.iconKey,
            colorHex = it.colorHex,
            isCompleted = it.isCompleted,
            notes = it.notes,
            createdAtMillis = it.createdAtMillis,
          )
        },
      transactionSplits =
        splits.map {
          BackupTransactionSplitDto(
            id = it.id,
            transactionId = it.transactionId,
            categoryId = it.categoryId,
            amount = it.amount.toPlainString(),
            note = it.note,
          )
        },
      preferences =
        BackupPreferencesDto(
          themeModeKey = sec.themeMode.storageKey,
          appLanguageKey = sec.appLanguage.storageKey,
          calendarMode = calendarMode.name,
          usdRateEtb = usdRate.toPlainString(),
          telebirrSenders = senders.telebirrSenders.toList(),
          boaSenders = senders.boaSenders.toList(),
          cbeSenders = senders.cbeSenders.toList(),
          ownPhoneNumbers = identity.ownPhoneNumbers.toList(),
          ownNameAliases = identity.ownNameAliases.toList(),
        ),
    )
  }

  suspend fun restorePayloadIntoDatabase(payload: BirrEncryptedBackupPayload): BackupRestoreSummary {
    val validCategoryIds = payload.categories.map { it.id }.toSet()
    val validAccountIds = payload.accounts.map { it.id }.toSet()
    val validRawSmsIds = payload.rawSmsRecords.map { it.id }.toSet()

    database.withTransaction {
      val db = database.openHelper.writableDatabase
      db.execSQL("DELETE FROM `transaction_splits`")
      db.execSQL("DELETE FROM `equb_contributions`")
      db.execSQL("DELETE FROM `transactions`")
      db.execSQL("DELETE FROM `raw_sms_records`")
      db.execSQL("DELETE FROM `budgets`")
      db.execSQL("DELETE FROM `category_rules`")
      db.execSQL("DELETE FROM `recurring_rules`")
      db.execSQL("DELETE FROM `equb_groups`")
      db.execSQL("DELETE FROM `savings_goals`")
      db.execSQL("DELETE FROM `loans`")
      db.execSQL("DELETE FROM `accounts`")
      db.execSQL("DELETE FROM `categories`")

      for (cat in payload.categories) {
        database.categoryDao().insert(
          CategoryEntity(
            id = cat.id,
            name = cat.name,
            iconKey = cat.iconKey,
            colorHex = cat.colorHex,
            isSystem = cat.isSystem,
            isInternalTransfer = cat.isInternalTransfer,
            isCustom = cat.isCustom,
            sortOrder = cat.sortOrder,
            syncId = cat.syncId,
            clientUpdatedAtMillis = cat.clientUpdatedAtMillis,
            deletedAtMillis = cat.deletedAtMillis,
            syncPending = true,
          )
        )
      }

      for (acc in payload.accounts) {
        database.accountDao().insert(
          AccountEntity(
            id = acc.id,
            senderType = runCatching { SenderType.valueOf(acc.senderType) }.getOrDefault(SenderType.CUSTOM),
            senderKey = acc.senderKey,
            maskedNumber = acc.maskedNumber,
            accountKey = acc.accountKey,
            displayName = acc.displayName,
            currentBalance = acc.currentBalance?.toBigDecimalOrNull(),
            lastBalanceUpdatedAt = acc.lastBalanceUpdatedAt,
            currency = acc.currency,
            hasBalanceDiscrepancy = acc.hasBalanceDiscrepancy,
            isArchived = acc.isArchived,
            syncId = acc.syncId,
            clientUpdatedAtMillis = acc.clientUpdatedAtMillis,
            deletedAtMillis = acc.deletedAtMillis,
            syncPending = true,
          )
        )
      }

      for (sms in payload.rawSmsRecords) {
        database.rawSmsDao().insert(
          RawSmsRecordEntity(
            id = sms.id,
            senderAddress = sms.senderAddress,
            body = sms.body,
            receivedAt = sms.receivedAt,
            contentHash = sms.contentHash,
            parseStatus = runCatching { RawSmsParseStatus.valueOf(sms.parseStatus) }.getOrDefault(RawSmsParseStatus.PARSED),
            parseError = sms.parseError,
            parsedTransactionId = sms.parsedTransactionId,
            parserVersion = sms.parserVersion,
            confidenceLabel = sms.confidenceLabel,
          )
        )
      }

      for (rule in payload.rules) {
        if (rule.categoryId !in validCategoryIds) continue
        database.categoryRuleDao().insert(
          CategoryRuleEntity(
            id = rule.id,
            pattern = rule.pattern,
            matchType = runCatching { RuleMatchType.valueOf(rule.matchType) }.getOrDefault(RuleMatchType.KEYWORD),
            categoryId = rule.categoryId,
            priority = rule.priority,
            isUserLearned = rule.isUserLearned,
            isEnabled = rule.isEnabled,
            syncId = rule.syncId,
            clientUpdatedAtMillis = rule.clientUpdatedAtMillis,
            deletedAtMillis = rule.deletedAtMillis,
            syncPending = true,
          )
        )
      }

      for (b in payload.budgets) {
        if (b.categoryId !in validCategoryIds) continue
        database.budgetDao().upsert(
          BudgetEntity(
            id = b.id,
            categoryId = b.categoryId,
            yearMonth = b.yearMonth,
            monthlyLimit = b.monthlyLimit.toBigDecimalOrNull() ?: Money.ZERO,
            alert80Triggered = b.alert80Triggered,
            alert100Triggered = b.alert100Triggered,
            syncId = b.syncId,
            clientUpdatedAtMillis = b.clientUpdatedAtMillis,
            deletedAtMillis = b.deletedAtMillis,
            syncPending = true,
          )
        )
      }

      for (tx in payload.transactions) {
        if (tx.accountId !in validAccountIds) continue
        database.transactionDao().insert(
          TransactionEntity(
            id = tx.id,
            accountId = tx.accountId,
            categoryId = tx.categoryId?.takeIf { it in validCategoryIds },
            amount = tx.amount.toBigDecimalOrNull() ?: Money.ZERO,
            fee = tx.fee.toBigDecimalOrNull() ?: Money.ZERO,
            vatOnFee = tx.vatOnFee.toBigDecimalOrNull() ?: Money.ZERO,
            otherCharges = tx.otherCharges.toBigDecimalOrNull() ?: Money.ZERO,
            totalDebited = tx.totalDebited.toBigDecimalOrNull() ?: Money.ZERO,
            currency = tx.currency,
            type = runCatching { TransactionType.valueOf(tx.type) }.getOrDefault(TransactionType.EXPENSE),
            subtype = runCatching { TransactionSubtype.valueOf(tx.subtype) }.getOrDefault(TransactionSubtype.OTHER),
            source = runCatching { TransactionSource.valueOf(tx.source) }.getOrDefault(TransactionSource.SMS),
            balanceAfter = tx.balanceAfter?.toBigDecimalOrNull(),
            counterpartyName = tx.counterpartyName,
            counterpartyAccount = tx.counterpartyAccount,
            accountMasked = tx.accountMasked,
            referenceId = tx.referenceId,
            dedupeHash = tx.dedupeHash,
            timestamp = tx.timestamp,
            receiptUrl = tx.receiptUrl,
            packageName = tx.packageName,
            beneficiaryPhone = tx.beneficiaryPhone,
            isForSomeoneElse = tx.isForSomeoneElse,
            billerName = tx.billerName,
            billReference = tx.billReference,
            rawSender = tx.rawSender,
            parseConfidence = runCatching { ParseConfidence.valueOf(tx.parseConfidence) }.getOrDefault(ParseConfidence.HIGH),
            parserVersion = tx.parserVersion,
            needsReview = tx.needsReview,
            isExcludedFromTotals = tx.isExcludedFromTotals,
            linkedTransferGroupId = tx.linkedTransferGroupId,
            isTransferConfirmed = tx.isTransferConfirmed,
            rawSmsId = tx.rawSmsId?.takeIf { it in validRawSmsIds },
            notes = tx.notes,
            tagsCsv = tx.tagsCsv,
            receiptImagePath = tx.receiptImagePath,
            recurringRuleId = tx.recurringRuleId,
            exchangeRateToEtb = tx.exchangeRateToEtb?.toBigDecimalOrNull(),
            createdAt = tx.createdAt,
            syncId = tx.syncId,
            clientUpdatedAtMillis = tx.clientUpdatedAtMillis,
            deletedAtMillis = tx.deletedAtMillis,
            syncPending = true,
          )
        )
      }

      for (loan in payload.loans) {
        database.loanDao().insert(
          LoanEntity(
            id = loan.id,
            personName = loan.personName,
            amount = loan.amount.toBigDecimalOrNull() ?: Money.ZERO,
            direction = runCatching { LoanDirection.valueOf(loan.direction) }.getOrDefault(LoanDirection.LENT),
            loanDateMillis = loan.loanDateMillis,
            dueDateMillis = loan.dueDateMillis,
            isPaid = loan.isPaid,
            paidAtMillis = loan.paidAtMillis,
            notes = loan.notes,
            createdAtMillis = loan.createdAtMillis,
            syncId = loan.syncId,
            clientUpdatedAtMillis = loan.clientUpdatedAtMillis,
            deletedAtMillis = loan.deletedAtMillis,
            syncPending = true,
          )
        )
      }

      for (rr in payload.recurringRules) {
        database.recurringRuleDao().insert(
          RecurringRuleEntity(
            id = rr.id,
            title = rr.title,
            amount = rr.amount.toBigDecimalOrNull() ?: Money.ZERO,
            currency = rr.currency,
            type = runCatching { TransactionType.valueOf(rr.type) }.getOrDefault(TransactionType.EXPENSE),
            categoryId = rr.categoryId,
            accountId = rr.accountId,
            frequency = runCatching { RecurringFrequency.valueOf(rr.frequency) }.getOrDefault(RecurringFrequency.MONTHLY),
            customIntervalDays = rr.customIntervalDays,
            nextDueMillis = rr.nextDueMillis,
            reminderDaysBefore = rr.reminderDaysBefore,
            autoCreateEntry = rr.autoCreateEntry,
            isEnabled = rr.isEnabled,
            lastTriggeredMillis = rr.lastTriggeredMillis,
            notes = rr.notes,
            createdAtMillis = rr.createdAtMillis,
          )
        )
      }

      for (eg in payload.equbGroups) {
        database.equbDao().insertGroup(
          EqubGroupEntity(
            id = eg.id,
            name = eg.name,
            contributionAmount = eg.contributionAmount.toBigDecimalOrNull() ?: Money.ZERO,
            currency = eg.currency,
            memberCount = eg.memberCount,
            payoutTurn = eg.payoutTurn,
            frequency = runCatching { EqubFrequency.valueOf(eg.frequency) }.getOrDefault(EqubFrequency.MONTHLY),
            nextDueMillis = eg.nextDueMillis,
            startMillis = eg.startMillis,
            hasReceivedPayout = eg.hasReceivedPayout,
            payoutReceivedMillis = eg.payoutReceivedMillis,
            isArchived = eg.isArchived,
            notes = eg.notes,
            createdAtMillis = eg.createdAtMillis,
          )
        )
      }

      val validEqubIds = payload.equbGroups.map { it.id }.toSet()
      for (ec in payload.equbContributions) {
        if (ec.equbId !in validEqubIds) continue
        database.equbDao().insertContribution(
          EqubContributionEntity(
            id = ec.id,
            equbId = ec.equbId,
            roundNumber = ec.roundNumber,
            amount = ec.amount.toBigDecimalOrNull() ?: Money.ZERO,
            paidAtMillis = ec.paidAtMillis,
            isPayoutReceived = ec.isPayoutReceived,
            notes = ec.notes,
          )
        )
      }

      for (sg in payload.savingsGoals) {
        database.savingsGoalDao().insert(
          SavingsGoalEntity(
            id = sg.id,
            name = sg.name,
            targetAmount = sg.targetAmount.toBigDecimalOrNull() ?: Money.ZERO,
            currentAmount = sg.currentAmount.toBigDecimalOrNull() ?: Money.ZERO,
            currency = sg.currency,
            targetDateMillis = sg.targetDateMillis,
            iconKey = sg.iconKey,
            colorHex = sg.colorHex,
            isCompleted = sg.isCompleted,
            notes = sg.notes,
            createdAtMillis = sg.createdAtMillis,
          )
        )
      }

      val validTxIds = payload.transactions.map { it.id }.toSet()
      val validSplits =
        payload.transactionSplits
          .filter { it.transactionId in validTxIds }
          .map {
            TransactionSplitEntity(
              id = it.id,
              transactionId = it.transactionId,
              categoryId = it.categoryId?.takeIf { cid -> cid in validCategoryIds },
              amount = it.amount.toBigDecimalOrNull() ?: Money.ZERO,
              note = it.note,
            )
          }
      if (validSplits.isNotEmpty()) {
        database.transactionSplitDao().insertAll(validSplits)
      }
    }

    val p = payload.preferences
    if (p.telebirrSenders.isNotEmpty() || p.boaSenders.isNotEmpty() || p.cbeSenders.isNotEmpty()) {
      preferencesRepository.updateSenderIds(
        telebirrSenders = p.telebirrSenders.toSet().ifEmpty { SenderConfiguration.DEFAULT_TELEBIRR_SENDERS },
        boaSenders = p.boaSenders.toSet().ifEmpty { SenderConfiguration.DEFAULT_BOA_SENDERS },
        cbeSenders = p.cbeSenders.toSet().ifEmpty { SenderConfiguration.DEFAULT_CBE_SENDERS },
      )
    }
    preferencesRepository.setThemeMode(AppThemeMode.fromStorageKey(p.themeModeKey))
    preferencesRepository.setAppLanguage(AppLanguage.fromStorageKey(p.appLanguageKey))
    preferencesRepository.setCalendarMode(
      CalendarMode.entries.firstOrNull { it.name == p.calendarMode } ?: CalendarMode.GREGORIAN
    )
    p.usdRateEtb.toBigDecimalOrNull()?.let { rate ->
      if (rate > BigDecimal.ZERO) preferencesRepository.setUsdExchangeRateToEtb(rate)
    }
    for (phone in p.ownPhoneNumbers) preferencesRepository.addOwnPhoneNumber(phone)
    for (alias in p.ownNameAliases) preferencesRepository.addOwnNameAlias(alias)

    return BackupRestoreSummary(
      transactionsRestored = payload.transactions.count { it.deletedAtMillis == null },
      categoriesRestored = payload.categories.count { it.deletedAtMillis == null },
      equbGroupsRestored = payload.equbGroups.size,
      recurringRestored = payload.recurringRules.size,
      goalsRestored = payload.savingsGoals.size,
      rawSmsRestored = payload.rawSmsRecords.size,
    )
  }

  companion object {
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128

    private val json = Json {
      ignoreUnknownKeys = true
      encodeDefaults = true
    }

    fun encryptJsonToEnvelopeBytes(
      plainJson: String,
      passphrase: String,
      secureRandom: SecureRandom = SecureRandom(),
    ): ByteArray {
      require(passphrase.length >= 6) { "Passphrase must be at least 6 characters." }
      val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
      val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
      val key = deriveAesKey(passphrase, salt, EncryptedBackupEnvelope.PBKDF2_ITERATIONS)
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
      val ciphertext = cipher.doFinal(plainJson.toByteArray(StandardCharsets.UTF_8))
      val encoder = Base64.getEncoder()
      val envelope =
        EncryptedBackupEnvelope(
          saltB64 = encoder.encodeToString(salt),
          ivB64 = encoder.encodeToString(iv),
          ciphertextB64 = encoder.encodeToString(ciphertext),
        )
      return json.encodeToString(envelope).toByteArray(StandardCharsets.UTF_8)
    }

    fun decryptEnvelopeBytesToJson(envelopeBytes: ByteArray, passphrase: String): String {
      val envelope =
        runCatching {
          json.decodeFromString<EncryptedBackupEnvelope>(
            envelopeBytes.toString(StandardCharsets.UTF_8)
          )
        }
          .getOrElse { throw IllegalArgumentException("Unrecognized backup file format.") }
      require(envelope.format == EncryptedBackupEnvelope.FORMAT_V1) {
        "Unsupported backup format version: ${envelope.format}"
      }
      val decoder = Base64.getDecoder()
      val salt = decoder.decode(envelope.saltB64)
      val iv = decoder.decode(envelope.ivB64)
      val ciphertext = decoder.decode(envelope.ciphertextB64)
      val key = deriveAesKey(passphrase, salt, envelope.iterations)
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
      val plaintext =
        runCatching { cipher.doFinal(ciphertext) }
          .getOrElse { throw IllegalArgumentException("Wrong passphrase or corrupted backup file.") }
      return plaintext.toString(StandardCharsets.UTF_8)
    }

    private fun deriveAesKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
      val chars = passphrase.toCharArray()
      val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
      return try {
        val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        SecretKeySpec(raw, "AES")
      } finally {
        spec.clearPassword()
        chars.fill('\u0000')
      }
    }
  }
}
