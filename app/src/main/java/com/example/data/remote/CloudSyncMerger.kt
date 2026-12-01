package com.example.data.remote

import com.example.domain.model.Account
import com.example.domain.model.Budget
import com.example.domain.model.Category
import com.example.domain.model.CategoryRule
import com.example.domain.model.LoanDirection
import com.example.domain.model.LoanEntry
import com.example.domain.model.Money
import com.example.domain.model.ParseConfidence
import com.example.domain.model.RuleMatchType
import com.example.domain.model.SenderType
import com.example.domain.model.SyncIds
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionSource
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import java.math.BigDecimal

enum class LwwDecision {
  APPLY_REMOTE,
  PUSH_LOCAL,
  ALREADY_IN_SYNC,
}

object CloudSyncMerger {

  fun decideLww(
    localUpdatedAtMillis: Long,
    localSyncPending: Boolean,
    remoteUpdatedAtMillis: Long?,
  ): LwwDecision {
    if (remoteUpdatedAtMillis == null) return LwwDecision.PUSH_LOCAL
    return when {
      remoteUpdatedAtMillis > localUpdatedAtMillis -> LwwDecision.APPLY_REMOTE
      localUpdatedAtMillis > remoteUpdatedAtMillis || localSyncPending -> LwwDecision.PUSH_LOCAL
      else -> LwwDecision.ALREADY_IN_SYNC
    }
  }

  fun toDomainCategory(remote: CloudCategory, localId: Long = 0L): Category {
    val name = remote.name.trim().ifBlank { "Category" }
    val syncId = SyncIds.sanitizeDocId(remote.syncId.ifBlank { remote.id.ifBlank { SyncIds.categorySyncId(name) } }, "cat")
    return Category(
      id = localId,
      name = name,
      iconKey = remote.iconKey.ifBlank { "category" },
      colorHex = remote.colorHex,
      isSystem = remote.isSystem,
      isInternalTransfer = remote.isInternalTransfer,
      isCustom = remote.isCustom,
      sortOrder = remote.sortOrder,
      syncId = syncId,
      clientUpdatedAtMillis = remote.clientUpdatedAtMillis.coerceAtLeast(1L),
      deletedAtMillis = remote.deletedAtMillis,
      syncPending = false,
    )
  }

  fun toDomainAccount(remote: CloudAccount, localId: Long = 0L): Account {
    val accountKey = remote.accountKey.trim().ifBlank { remote.id }
    val senderType =
      runCatching { SenderType.valueOf(remote.senderType) }.getOrDefault(SenderType.CUSTOM)
    val senderKey =
      accountKey.substringBefore(':', "").ifBlank { senderType.name }.uppercase()
    val syncId = SyncIds.sanitizeDocId(remote.syncId.ifBlank { remote.id.ifBlank { SyncIds.accountSyncId(accountKey) } }, "acc")
    return Account(
      id = localId,
      senderType = senderType,
      senderKey = senderKey,
      maskedNumber = remote.maskedNumber?.takeIf { it.isNotBlank() },
      accountKey = accountKey,
      displayName = remote.displayName.ifBlank { senderKey },
      currentBalance = remote.currentBalance?.let { Money.parseEtb(it) },
      lastBalanceUpdatedAt = remote.lastBalanceUpdatedAtMillis,
      currency = remote.currency.ifBlank { Money.DEFAULT_CURRENCY },
      hasBalanceDiscrepancy = remote.balanceDiscrepancy,
      isArchived = remote.archived,
      syncId = syncId,
      clientUpdatedAtMillis = remote.clientUpdatedAtMillis.coerceAtLeast(1L),
      deletedAtMillis = remote.deletedAtMillis,
      syncPending = false,
    )
  }

  fun toDomainRule(
    remote: CloudCategoryRule,
    resolvedCategoryId: Long,
    localId: Long = 0L,
  ): CategoryRule {
    val matchType =
      runCatching { RuleMatchType.valueOf(remote.matchType) }.getOrDefault(RuleMatchType.KEYWORD)
    val pattern = remote.pattern.trim()
    val syncId =
      SyncIds.sanitizeDocId(
        remote.syncId.ifBlank { remote.id.ifBlank { SyncIds.ruleSyncId(matchType, pattern) } },
        "rule",
      )
    return CategoryRule(
      id = localId,
      pattern = pattern,
      matchType = matchType,
      categoryId = resolvedCategoryId,
      priority = remote.priority,
      isUserLearned = remote.isUserLearned,
      isEnabled = remote.isEnabled,
      syncId = syncId,
      clientUpdatedAtMillis = remote.clientUpdatedAtMillis.coerceAtLeast(1L),
      deletedAtMillis = remote.deletedAtMillis,
      syncPending = false,
    )
  }

  fun toDomainBudget(
    remote: CloudBudget,
    resolvedCategoryId: Long,
    localId: Long = 0L,
  ): Budget? {
    val limit = Money.parseEtb(remote.monthlyLimit) ?: return null
    if (limit <= BigDecimal.ZERO) return null
    val syncId =
      SyncIds.sanitizeDocId(
        remote.syncId.ifBlank { remote.id.ifBlank { SyncIds.budgetSyncId(remote.yearMonth, remote.categorySyncId) } },
        "bgt",
      )
    return Budget(
      id = localId,
      categoryId = resolvedCategoryId,
      yearMonth = remote.yearMonth,
      monthlyLimit = Money.normalizeScale(limit),
      alert80Triggered = remote.alert80Triggered,
      alert100Triggered = remote.alert100Triggered,
      syncId = syncId,
      clientUpdatedAtMillis = remote.clientUpdatedAtMillis.coerceAtLeast(1L),
      deletedAtMillis = remote.deletedAtMillis,
      syncPending = false,
    )
  }

  fun toDomainLoan(remote: CloudLoan, localId: Long = 0L): LoanEntry? {
    val amount = Money.parseEtb(remote.amount) ?: return null
    if (amount <= BigDecimal.ZERO) return null
    val direction =
      runCatching { LoanDirection.valueOf(remote.direction) }.getOrDefault(LoanDirection.LENT)
    val syncId =
      SyncIds.sanitizeDocId(
        remote.syncId.ifBlank { remote.id.ifBlank { SyncIds.newLoanSyncId() } },
        "loan",
      )
    return LoanEntry(
      id = localId,
      personName = remote.personName.trim().ifBlank { "Loan" },
      amount = Money.normalizeScale(amount),
      direction = direction,
      loanDateMillis = remote.loanDateMillis.coerceAtLeast(0L),
      dueDateMillis = remote.dueDateMillis,
      isPaid = remote.isPaid,
      paidAtMillis = remote.paidAtMillis,
      notes = remote.notes?.takeIf { it.isNotBlank() },
      createdAtMillis = remote.createdAtMillis.coerceAtLeast(1L),
      syncId = syncId,
      clientUpdatedAtMillis = remote.clientUpdatedAtMillis.coerceAtLeast(1L),
      deletedAtMillis = remote.deletedAtMillis,
      syncPending = false,
    )
  }

  fun toDomainTransaction(
    remote: CloudTransaction,
    resolvedAccountId: Long,
    resolvedCategoryId: Long?,
    existingLocal: Transaction? = null,
  ): Transaction? {
    val amount = Money.parseEtb(remote.amount) ?: return null
    val totalDebited = Money.parseEtb(remote.totalDebited) ?: amount
    val fee = Money.parseEtb(remote.fee) ?: Money.ZERO
    val vatOnFee = Money.parseEtb(remote.vatOnFee) ?: Money.ZERO
    val otherCharges = Money.parseEtb(remote.otherCharges) ?: Money.ZERO
    val balanceAfter = remote.balanceAfter?.let { Money.parseEtb(it) }
    val dedupeHash = remote.dedupeHash.ifBlank { remote.id }
    if (dedupeHash.isBlank()) return null

    val type = runCatching { TransactionType.valueOf(remote.type) }.getOrDefault(TransactionType.EXPENSE)
    val subtype =
      runCatching { TransactionSubtype.valueOf(remote.subtype) }.getOrDefault(TransactionSubtype.OTHER)
    val source =
      runCatching { TransactionSource.valueOf(remote.source) }.getOrDefault(TransactionSource.SMS)
    val confidence =
      runCatching { ParseConfidence.valueOf(remote.parseConfidence) }.getOrDefault(ParseConfidence.HIGH)
    val syncId =
      SyncIds.sanitizeDocId(
        remote.syncId.ifBlank { remote.id.ifBlank { SyncIds.transactionSyncId(dedupeHash) } },
        "tx",
      )

    return Transaction(
      id = existingLocal?.id ?: 0L,
      accountId = resolvedAccountId,
      categoryId = resolvedCategoryId,
      amount = Money.normalizeScale(amount),
      fee = Money.normalizeScale(fee),
      vatOnFee = Money.normalizeScale(vatOnFee),
      otherCharges = Money.normalizeScale(otherCharges),
      totalDebited = Money.normalizeScale(totalDebited),
      currency = remote.currency.ifBlank { Money.DEFAULT_CURRENCY },
      type = type,
      subtype = subtype,
      source = source,
      balanceAfter = balanceAfter?.let { Money.normalizeScale(it) },
      counterpartyName = remote.counterpartyName?.takeIf { it.isNotBlank() },
      counterpartyAccount = existingLocal?.counterpartyAccount,
      accountMasked = existingLocal?.accountMasked,
      referenceId = remote.referenceId?.takeIf { it.isNotBlank() },
      dedupeHash = dedupeHash,
      timestamp = remote.occurredAtMillis.coerceAtLeast(0L),
      receiptUrl = remote.receiptUrl?.takeIf { it.isNotBlank() },
      packageName = remote.packageName?.takeIf { it.isNotBlank() },
      beneficiaryPhone = remote.beneficiaryPhone?.takeIf { it.isNotBlank() },
      isForSomeoneElse = remote.forSomeoneElse,
      billerName = remote.billerName?.takeIf { it.isNotBlank() },
      billReference = remote.billReference?.takeIf { it.isNotBlank() },
      rawSender = remote.rawSender.ifBlank { "SMS" },
      parseConfidence = confidence,
      needsReview = remote.needsReview,
      isExcludedFromTotals = remote.excludedFromTotals,
      linkedTransferGroupId = remote.linkedTransferGroupId?.takeIf { it.isNotBlank() },
      isTransferConfirmed = remote.isTransferConfirmed,
      rawSmsId = existingLocal?.rawSmsId,
      notes = remote.notes?.takeIf { it.isNotBlank() },
      createdAt = existingLocal?.createdAt ?: remote.occurredAtMillis.coerceAtLeast(1L),
      syncId = syncId,
      clientUpdatedAtMillis = remote.clientUpdatedAtMillis.coerceAtLeast(1L),
      deletedAtMillis = remote.deletedAtMillis,
      syncPending = false,
    )
  }
}
