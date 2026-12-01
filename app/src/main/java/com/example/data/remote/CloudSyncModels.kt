package com.example.data.remote

import androidx.annotation.Keep
import com.example.domain.model.Account
import com.example.domain.model.Budget
import com.example.domain.model.Category
import com.example.domain.model.CategoryRule
import com.example.domain.model.LoanEntry
import com.example.domain.model.SyncIds
import com.example.domain.model.Transaction
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudCategory(
  @DocumentId val id: String = "",
  val userId: String = "",
  val syncId: String = "",
  val name: String = "",
  val iconKey: String = "category",
  val colorHex: Long = 0xFF64748BL,
  val isSystem: Boolean = false,
  val isInternalTransfer: Boolean = false,
  val isCustom: Boolean = false,
  val sortOrder: Int = 50,
  val clientUpdatedAtMillis: Long = 0L,
  val deletedAtMillis: Long? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  @Suppress("UNCHECKED_CAST")
  fun toCreateMap(): Map<String, Any> =
    mapOf(
        "userId" to userId,
        "syncId" to syncId.take(128),
        "name" to name.ifBlank { "Category" }.take(60),
        "iconKey" to iconKey.ifBlank { "category" }.take(40),
        "colorHex" to colorHex,
        "isSystem" to isSystem,
        "isInternalTransfer" to isInternalTransfer,
        "isCustom" to isCustom,
        "sortOrder" to sortOrder.coerceIn(0, 1000),
        "clientUpdatedAtMillis" to clientUpdatedAtMillis.coerceAtLeast(0L),
        "deletedAtMillis" to deletedAtMillis?.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      .filterValues { it != null } as Map<String, Any>

  fun toUpdateMap(): Map<String, Any?> =
    mapOf(
      "name" to name.ifBlank { "Category" }.take(60),
      "iconKey" to iconKey.ifBlank { "category" }.take(40),
      "colorHex" to colorHex,
      "sortOrder" to sortOrder.coerceIn(0, 1000),
      "clientUpdatedAtMillis" to clientUpdatedAtMillis.coerceAtLeast(0L),
      "deletedAtMillis" to (deletedAtMillis?.coerceAtLeast(0L) ?: FieldValue.delete()),
      "updatedAt" to FieldValue.serverTimestamp(),
    )

  companion object {
    fun fromDomain(userId: String, category: Category): CloudCategory {
      val resolvedSyncId =
        SyncIds.sanitizeDocId(category.syncId.ifBlank { SyncIds.categorySyncId(category.name) }, "cat")
      return CloudCategory(
        id = resolvedSyncId,
        userId = userId,
        syncId = resolvedSyncId,
        name = category.name,
        iconKey = category.iconKey,
        colorHex = category.colorHex,
        isSystem = category.isSystem,
        isInternalTransfer = category.isInternalTransfer,
        isCustom = category.isCustom,
        sortOrder = category.sortOrder,
        clientUpdatedAtMillis = category.clientUpdatedAtMillis.coerceAtLeast(0L),
        deletedAtMillis = category.deletedAtMillis,
      )
    }
  }
}

@Keep
@IgnoreExtraProperties
data class CloudCategoryRule(
  @DocumentId val id: String = "",
  val userId: String = "",
  val syncId: String = "",
  val pattern: String = "",
  val matchType: String = "KEYWORD",
  val categorySyncId: String = "",
  val priority: Int = 100,
  val isUserLearned: Boolean = false,
  val isEnabled: Boolean = true,
  val clientUpdatedAtMillis: Long = 0L,
  val deletedAtMillis: Long? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  @Suppress("UNCHECKED_CAST")
  fun toCreateMap(): Map<String, Any> =
    mapOf(
        "userId" to userId,
        "syncId" to syncId.take(128),
        "pattern" to pattern.ifBlank { "pattern" }.take(120),
        "matchType" to matchType,
        "categorySyncId" to categorySyncId.take(128),
        "priority" to priority.coerceIn(0, 10000),
        "isUserLearned" to isUserLearned,
        "isEnabled" to isEnabled,
        "clientUpdatedAtMillis" to clientUpdatedAtMillis.coerceAtLeast(0L),
        "deletedAtMillis" to deletedAtMillis?.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      .filterValues { it != null } as Map<String, Any>

  fun toUpdateMap(): Map<String, Any?> =
    mapOf(
      "pattern" to pattern.ifBlank { "pattern" }.take(120),
      "categorySyncId" to categorySyncId.take(128),
      "priority" to priority.coerceIn(0, 10000),
      "isUserLearned" to isUserLearned,
      "isEnabled" to isEnabled,
      "clientUpdatedAtMillis" to clientUpdatedAtMillis.coerceAtLeast(0L),
      "deletedAtMillis" to (deletedAtMillis?.coerceAtLeast(0L) ?: FieldValue.delete()),
      "updatedAt" to FieldValue.serverTimestamp(),
    )

  companion object {
    fun fromDomain(
      userId: String,
      rule: CategoryRule,
      categorySyncId: String,
    ): CloudCategoryRule {
      val resolvedSyncId =
        SyncIds.sanitizeDocId(
          rule.syncId.ifBlank { SyncIds.ruleSyncId(rule.matchType, rule.pattern) },
          "rule",
        )
      return CloudCategoryRule(
        id = resolvedSyncId,
        userId = userId,
        syncId = resolvedSyncId,
        pattern = rule.pattern,
        matchType = rule.matchType.name,
        categorySyncId = categorySyncId,
        priority = rule.priority,
        isUserLearned = rule.isUserLearned,
        isEnabled = rule.isEnabled,
        clientUpdatedAtMillis = rule.clientUpdatedAtMillis.coerceAtLeast(0L),
        deletedAtMillis = rule.deletedAtMillis,
      )
    }
  }
}

@Keep
@IgnoreExtraProperties
data class CloudAccount(
  @DocumentId val id: String = "",
  val userId: String = "",
  val syncId: String = "",
  val accountKey: String = "",
  val senderType: String = "",
  val maskedNumber: String? = null,
  val displayName: String = "",
  val currentBalance: String? = null,
  val lastBalanceUpdatedAtMillis: Long? = null,
  val currency: String = "ETB",
  val balanceDiscrepancy: Boolean = false,
  val archived: Boolean = false,
  val clientUpdatedAtMillis: Long = 0L,
  val deletedAtMillis: Long? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  @Suppress("UNCHECKED_CAST")
  fun toCreateMap(): Map<String, Any> =
    mapOf(
        "userId" to userId,
        "syncId" to syncId.ifBlank { SyncIds.accountSyncId(accountKey) }.take(128),
        "accountKey" to accountKey.take(80),
        "senderType" to senderType.ifBlank { "CUSTOM" },
        "maskedNumber" to maskedNumber?.take(40),
        "displayName" to displayName.ifBlank { "Account" }.take(60),
        "currentBalance" to currentBalance?.take(30),
        "lastBalanceUpdatedAtMillis" to lastBalanceUpdatedAtMillis?.coerceAtLeast(0L),
        "currency" to currency.ifBlank { "ETB" }.take(8),
        "balanceDiscrepancy" to balanceDiscrepancy,
        "archived" to archived,
        "clientUpdatedAtMillis" to clientUpdatedAtMillis.coerceAtLeast(0L),
        "deletedAtMillis" to deletedAtMillis?.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      .filterValues { it != null } as Map<String, Any>

  fun toUpdateMap(): Map<String, Any?> =
    mapOf(
      "syncId" to syncId.ifBlank { SyncIds.accountSyncId(accountKey) }.take(128),
      "displayName" to displayName.ifBlank { "Account" }.take(60),
      "currentBalance" to (currentBalance?.take(30) ?: FieldValue.delete()),
      "lastBalanceUpdatedAtMillis" to
        (lastBalanceUpdatedAtMillis?.coerceAtLeast(0L) ?: FieldValue.delete()),
      "balanceDiscrepancy" to balanceDiscrepancy,
      "archived" to archived,
      "clientUpdatedAtMillis" to clientUpdatedAtMillis.coerceAtLeast(0L),
      "deletedAtMillis" to (deletedAtMillis?.coerceAtLeast(0L) ?: FieldValue.delete()),
      "updatedAt" to FieldValue.serverTimestamp(),
    )

  companion object {
    fun fromDomain(userId: String, account: Account): CloudAccount {
      val resolvedSyncId =
        SyncIds.sanitizeDocId(account.syncId.ifBlank { SyncIds.accountSyncId(account.accountKey) }, "acc")
      return CloudAccount(
        id = resolvedSyncId,
        userId = userId,
        syncId = resolvedSyncId,
        accountKey = account.accountKey,
        senderType = account.senderType.name,
        maskedNumber = account.maskedNumber?.takeIf { it.isNotBlank() },
        displayName = account.displayName,
        currentBalance = account.currentBalance?.toPlainString(),
        lastBalanceUpdatedAtMillis = account.lastBalanceUpdatedAt,
        currency = account.currency,
        balanceDiscrepancy = account.hasBalanceDiscrepancy,
        archived = account.isArchived,
        clientUpdatedAtMillis = account.clientUpdatedAtMillis.coerceAtLeast(0L),
        deletedAtMillis = account.deletedAtMillis,
      )
    }
  }
}

@Keep
@IgnoreExtraProperties
data class CloudTransaction(
  @DocumentId val id: String = "",
  val userId: String = "",
  val syncId: String = "",
  val accountKey: String = "",
  val categorySyncId: String? = null,
  val categoryName: String? = null,
  val amount: String = "0.00",
  val fee: String = "0.00",
  val vatOnFee: String = "0.00",
  val otherCharges: String = "0.00",
  val totalDebited: String = "0.00",
  val currency: String = "ETB",
  val type: String = "EXPENSE",
  val subtype: String = "OTHER",
  val source: String = "SMS",
  val balanceAfter: String? = null,
  val counterpartyName: String? = null,
  val referenceId: String? = null,
  val dedupeHash: String = "",
  val occurredAtMillis: Long = 0L,
  val rawSender: String = "",
  val parseConfidence: String = "HIGH",
  val needsReview: Boolean = false,
  val excludedFromTotals: Boolean = false,
  val forSomeoneElse: Boolean = false,
  val notes: String? = null,
  val receiptUrl: String? = null,
  val packageName: String? = null,
  val beneficiaryPhone: String? = null,
  val billerName: String? = null,
  val billReference: String? = null,
  val linkedTransferGroupId: String? = null,
  val isTransferConfirmed: Boolean = true,
  val clientUpdatedAtMillis: Long = 0L,
  val deletedAtMillis: Long? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  @Suppress("UNCHECKED_CAST")
  fun toCreateMap(): Map<String, Any> =
    mapOf(
        "userId" to userId,
        "syncId" to syncId.ifBlank { SyncIds.transactionSyncId(dedupeHash) }.take(128),
        "accountKey" to accountKey.take(80),
        "categorySyncId" to categorySyncId?.take(128),
        "categoryName" to categoryName?.take(60),
        "amount" to amount.take(30),
        "fee" to fee.take(30),
        "vatOnFee" to vatOnFee.take(30),
        "otherCharges" to otherCharges.take(30),
        "totalDebited" to totalDebited.take(30),
        "currency" to currency.ifBlank { "ETB" }.take(8),
        "type" to type,
        "subtype" to subtype,
        "source" to source,
        "balanceAfter" to balanceAfter?.take(30),
        "counterpartyName" to counterpartyName?.take(120),
        "referenceId" to referenceId?.take(80),
        "dedupeHash" to dedupeHash.take(128),
        "occurredAtMillis" to occurredAtMillis.coerceAtLeast(0L),
        "rawSender" to rawSender.ifBlank { "SMS" }.take(60),
        "parseConfidence" to parseConfidence,
        "needsReview" to needsReview,
        "excludedFromTotals" to excludedFromTotals,
        "forSomeoneElse" to forSomeoneElse,
        "notes" to notes?.take(500),
        "receiptUrl" to receiptUrl?.take(500),
        "packageName" to packageName?.take(120),
        "beneficiaryPhone" to beneficiaryPhone?.take(40),
        "billerName" to billerName?.take(120),
        "billReference" to billReference?.take(80),
        "linkedTransferGroupId" to linkedTransferGroupId?.take(120),
        "isTransferConfirmed" to isTransferConfirmed,
        "clientUpdatedAtMillis" to clientUpdatedAtMillis.coerceAtLeast(0L),
        "deletedAtMillis" to deletedAtMillis?.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      .filterValues { it != null } as Map<String, Any>

  fun toUpdateMap(): Map<String, Any?> =
    mapOf(
      "syncId" to syncId.ifBlank { SyncIds.transactionSyncId(dedupeHash) }.take(128),
      "categorySyncId" to (categorySyncId?.take(128) ?: FieldValue.delete()),
      "categoryName" to (categoryName?.take(60) ?: FieldValue.delete()),
      "type" to type,
      "needsReview" to needsReview,
      "excludedFromTotals" to excludedFromTotals,
      "notes" to (notes?.take(500) ?: FieldValue.delete()),
      "linkedTransferGroupId" to (linkedTransferGroupId?.take(120) ?: FieldValue.delete()),
      "isTransferConfirmed" to isTransferConfirmed,
      "clientUpdatedAtMillis" to clientUpdatedAtMillis.coerceAtLeast(0L),
      "deletedAtMillis" to (deletedAtMillis?.coerceAtLeast(0L) ?: FieldValue.delete()),
      "updatedAt" to FieldValue.serverTimestamp(),
    )

  companion object {
    fun fromDomain(
      userId: String,
      accountKey: String,
      categorySyncId: String?,
      categoryName: String?,
      tx: Transaction,
    ): CloudTransaction {
      val resolvedSyncId =
        SyncIds.sanitizeDocId(tx.syncId.ifBlank { SyncIds.transactionSyncId(tx.dedupeHash) }, "tx")
      return CloudTransaction(
        id = resolvedSyncId,
        userId = userId,
        syncId = resolvedSyncId,
        accountKey = accountKey,
        categorySyncId = categorySyncId?.takeIf { it.isNotBlank() },
        categoryName = categoryName?.takeIf { it.isNotBlank() },
        amount = tx.amount.toPlainString(),
        fee = tx.fee.toPlainString(),
        vatOnFee = tx.vatOnFee.toPlainString(),
        otherCharges = tx.otherCharges.toPlainString(),
        totalDebited = tx.totalDebited.toPlainString(),
        currency = tx.currency,
        type = tx.type.name,
        subtype = tx.subtype.name,
        source = tx.source.name,
        balanceAfter = tx.balanceAfter?.toPlainString(),
        counterpartyName = tx.counterpartyName?.takeIf { it.isNotBlank() },
        referenceId = tx.referenceId?.takeIf { it.isNotBlank() },
        dedupeHash = tx.dedupeHash,
        occurredAtMillis = tx.timestamp,
        rawSender = tx.rawSender,
        parseConfidence = tx.parseConfidence.name,
        needsReview = tx.needsReview,
        excludedFromTotals = tx.isExcludedFromTotals,
        forSomeoneElse = tx.isForSomeoneElse,
        notes = tx.notes?.takeIf { it.isNotBlank() },
        receiptUrl = tx.receiptUrl?.takeIf { it.isNotBlank() },
        packageName = tx.packageName?.takeIf { it.isNotBlank() },
        beneficiaryPhone = tx.beneficiaryPhone?.takeIf { it.isNotBlank() },
        billerName = tx.billerName?.takeIf { it.isNotBlank() },
        billReference = tx.billReference?.takeIf { it.isNotBlank() },
        linkedTransferGroupId = tx.linkedTransferGroupId?.takeIf { it.isNotBlank() },
        isTransferConfirmed = tx.isTransferConfirmed,
        clientUpdatedAtMillis = tx.clientUpdatedAtMillis.coerceAtLeast(0L),
        deletedAtMillis = tx.deletedAtMillis,
      )
    }
  }
}

@Keep
@IgnoreExtraProperties
data class CloudBudget(
  @DocumentId val id: String = "",
  val userId: String = "",
  val syncId: String = "",
  val categorySyncId: String = "",
  val yearMonth: String = "",
  val monthlyLimit: String = "0.00",
  val alert80Triggered: Boolean = false,
  val alert100Triggered: Boolean = false,
  val clientUpdatedAtMillis: Long = 0L,
  val deletedAtMillis: Long? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  @Suppress("UNCHECKED_CAST")
  fun toCreateMap(): Map<String, Any> =
    mapOf(
        "userId" to userId,
        "syncId" to syncId.take(128),
        "categorySyncId" to categorySyncId.take(128),
        "yearMonth" to yearMonth.take(7),
        "monthlyLimit" to monthlyLimit.take(30),
        "alert80Triggered" to alert80Triggered,
        "alert100Triggered" to alert100Triggered,
        "clientUpdatedAtMillis" to clientUpdatedAtMillis.coerceAtLeast(0L),
        "deletedAtMillis" to deletedAtMillis?.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      .filterValues { it != null } as Map<String, Any>

  fun toUpdateMap(): Map<String, Any?> =
    mapOf(
      "monthlyLimit" to monthlyLimit.take(30),
      "alert80Triggered" to alert80Triggered,
      "alert100Triggered" to alert100Triggered,
      "clientUpdatedAtMillis" to clientUpdatedAtMillis.coerceAtLeast(0L),
      "deletedAtMillis" to (deletedAtMillis?.coerceAtLeast(0L) ?: FieldValue.delete()),
      "updatedAt" to FieldValue.serverTimestamp(),
    )

  companion object {
    fun fromDomain(
      userId: String,
      budget: Budget,
      categorySyncId: String,
    ): CloudBudget {
      val resolvedSyncId =
        SyncIds.sanitizeDocId(
          budget.syncId.ifBlank { SyncIds.budgetSyncId(budget.yearMonth, categorySyncId) },
          "bgt",
        )
      return CloudBudget(
        id = resolvedSyncId,
        userId = userId,
        syncId = resolvedSyncId,
        categorySyncId = categorySyncId,
        yearMonth = budget.yearMonth,
        monthlyLimit = budget.monthlyLimit.toPlainString(),
        alert80Triggered = budget.alert80Triggered,
        alert100Triggered = budget.alert100Triggered,
        clientUpdatedAtMillis = budget.clientUpdatedAtMillis.coerceAtLeast(0L),
        deletedAtMillis = budget.deletedAtMillis,
      )
    }
  }
}

@Keep
@IgnoreExtraProperties
data class CloudLoan(
  @DocumentId val id: String = "",
  val userId: String = "",
  val syncId: String = "",
  val personName: String = "",
  val amount: String = "0.00",
  val direction: String = "LENT",
  val loanDateMillis: Long = 0L,
  val dueDateMillis: Long? = null,
  val isPaid: Boolean = false,
  val paidAtMillis: Long? = null,
  val notes: String? = null,
  val createdAtMillis: Long = 0L,
  val clientUpdatedAtMillis: Long = 0L,
  val deletedAtMillis: Long? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  @Suppress("UNCHECKED_CAST")
  fun toCreateMap(): Map<String, Any> =
    mapOf(
        "userId" to userId,
        "syncId" to syncId.take(128),
        "personName" to personName.ifBlank { "Loan" }.take(80),
        "amount" to amount.take(30),
        "direction" to direction,
        "loanDateMillis" to loanDateMillis.coerceAtLeast(0L),
        "dueDateMillis" to dueDateMillis?.coerceAtLeast(0L),
        "isPaid" to isPaid,
        "paidAtMillis" to paidAtMillis?.coerceAtLeast(0L),
        "notes" to notes?.take(300),
        "createdAtMillis" to createdAtMillis.coerceAtLeast(0L),
        "clientUpdatedAtMillis" to clientUpdatedAtMillis.coerceAtLeast(0L),
        "deletedAtMillis" to deletedAtMillis?.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      .filterValues { it != null } as Map<String, Any>

  fun toUpdateMap(): Map<String, Any?> =
    mapOf(
      "personName" to personName.ifBlank { "Loan" }.take(80),
      "amount" to amount.take(30),
      "direction" to direction,
      "loanDateMillis" to loanDateMillis.coerceAtLeast(0L),
      "dueDateMillis" to (dueDateMillis?.coerceAtLeast(0L) ?: FieldValue.delete()),
      "isPaid" to isPaid,
      "paidAtMillis" to (paidAtMillis?.coerceAtLeast(0L) ?: FieldValue.delete()),
      "notes" to (notes?.take(300) ?: FieldValue.delete()),
      "clientUpdatedAtMillis" to clientUpdatedAtMillis.coerceAtLeast(0L),
      "deletedAtMillis" to (deletedAtMillis?.coerceAtLeast(0L) ?: FieldValue.delete()),
      "updatedAt" to FieldValue.serverTimestamp(),
    )

  companion object {
    fun fromDomain(userId: String, loan: LoanEntry): CloudLoan {
      val resolvedSyncId =
        SyncIds.sanitizeDocId(loan.syncId.ifBlank { SyncIds.newLoanSyncId() }, "loan")
      return CloudLoan(
        id = resolvedSyncId,
        userId = userId,
        syncId = resolvedSyncId,
        personName = loan.personName,
        amount = loan.amount.toPlainString(),
        direction = loan.direction.name,
        loanDateMillis = loan.loanDateMillis,
        dueDateMillis = loan.dueDateMillis,
        isPaid = loan.isPaid,
        paidAtMillis = loan.paidAtMillis,
        notes = loan.notes?.takeIf { it.isNotBlank() },
        createdAtMillis = loan.createdAtMillis,
        clientUpdatedAtMillis = loan.clientUpdatedAtMillis.coerceAtLeast(0L),
        deletedAtMillis = loan.deletedAtMillis,
      )
    }
  }
}

@Keep
@IgnoreExtraProperties
data class CloudProfilePreferences(
  @DocumentId val id: String = "preferences",
  val userId: String = "",
  val telebirrSenders: List<String> = emptyList(),
  val boaSenders: List<String> = emptyList(),
  val cbeSenders: List<String> = emptyList(),
  val ownPhoneNumbers: List<String> = emptyList(),
  val ownNameAliases: List<String> = emptyList(),
  val themeMode: String = "system",
  val appLanguage: String = "system",
  val balanceMasked: Boolean = false,
  val maskedBalanceKeys: List<String> = emptyList(),
  val revealedBalanceKeys: List<String> = emptyList(),
  val autoScanOnOpenEnabled: Boolean = true,
  val transactionAlertsEnabled: Boolean = true,
  val dailySummaryEnabled: Boolean = true,
  val weeklySummaryEnabled: Boolean = true,
  val monthlySummaryEnabled: Boolean = true,
  val weeklyLoanRemindersEnabled: Boolean = true,
  val clientUpdatedAtMillis: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun toCreateMap(): Map<String, Any> =
    mapOf(
      "userId" to userId,
      "telebirrSenders" to telebirrSenders.take(25),
      "boaSenders" to boaSenders.take(25),
      "cbeSenders" to cbeSenders.take(25),
      "ownPhoneNumbers" to ownPhoneNumbers.take(25),
      "ownNameAliases" to ownNameAliases.take(25),
      "themeMode" to themeMode,
      "appLanguage" to appLanguage,
      "balanceMasked" to balanceMasked,
      "maskedBalanceKeys" to maskedBalanceKeys.take(100),
      "revealedBalanceKeys" to revealedBalanceKeys.take(100),
      "autoScanOnOpenEnabled" to autoScanOnOpenEnabled,
      "transactionAlertsEnabled" to transactionAlertsEnabled,
      "dailySummaryEnabled" to dailySummaryEnabled,
      "weeklySummaryEnabled" to weeklySummaryEnabled,
      "monthlySummaryEnabled" to monthlySummaryEnabled,
      "weeklyLoanRemindersEnabled" to weeklyLoanRemindersEnabled,
      "clientUpdatedAtMillis" to clientUpdatedAtMillis.coerceAtLeast(0L),
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp(),
    )

  fun toUpdateMap(): Map<String, Any> =
    mapOf(
      "telebirrSenders" to telebirrSenders.take(25),
      "boaSenders" to boaSenders.take(25),
      "cbeSenders" to cbeSenders.take(25),
      "ownPhoneNumbers" to ownPhoneNumbers.take(25),
      "ownNameAliases" to ownNameAliases.take(25),
      "themeMode" to themeMode,
      "appLanguage" to appLanguage,
      "balanceMasked" to balanceMasked,
      "maskedBalanceKeys" to maskedBalanceKeys.take(100),
      "revealedBalanceKeys" to revealedBalanceKeys.take(100),
      "autoScanOnOpenEnabled" to autoScanOnOpenEnabled,
      "transactionAlertsEnabled" to transactionAlertsEnabled,
      "dailySummaryEnabled" to dailySummaryEnabled,
      "weeklySummaryEnabled" to weeklySummaryEnabled,
      "monthlySummaryEnabled" to monthlySummaryEnabled,
      "weeklyLoanRemindersEnabled" to weeklyLoanRemindersEnabled,
      "clientUpdatedAtMillis" to clientUpdatedAtMillis.coerceAtLeast(0L),
      "updatedAt" to FieldValue.serverTimestamp(),
    )
}

fun sanitizeFirestoreDocId(raw: String): String = SyncIds.sanitizeDocId(raw)
