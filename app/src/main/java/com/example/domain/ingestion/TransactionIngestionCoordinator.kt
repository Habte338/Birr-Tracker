package com.example.domain.ingestion

import com.example.core.logging.SecureLogger
import com.example.core.security.SenderChannelCatalog
import com.example.data.local.preferences.UserPreferencesRepository
import com.example.data.notifications.ImportedTransactionAlertInfo
import com.example.domain.budget.BudgetAlertEvaluator
import com.example.domain.categorization.RuleCategorizer
import com.example.domain.model.Money
import com.example.domain.model.ParseConfidence
import com.example.domain.model.RawSmsParseStatus
import com.example.domain.model.RawSmsRecord
import com.example.domain.model.SenderConfiguration
import com.example.domain.model.SenderType
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionSource
import com.example.domain.model.TransactionType
import com.example.domain.model.UserIdentityConfig
import com.example.domain.parser.BoaParser
import com.example.domain.parser.CbeParser
import com.example.domain.parser.EthiopianBankAdapterParser
import com.example.domain.parser.GenericEthiopianBankParser
import com.example.domain.parser.ParseResult
import com.example.domain.parser.ParsedTransactionDraft
import com.example.domain.parser.TelebirrParser
import com.example.domain.parser.TextNormalizer
import com.example.domain.repository.AccountRepository
import com.example.domain.repository.CategoryRepository
import com.example.domain.repository.TransactionRepository
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

sealed interface IngestOutcome {
  data class Imported(
    val transactionId: Long,
    val parseConfidence: ParseConfidence,
    val alertInfo: ImportedTransactionAlertInfo? = null,
  ) : IngestOutcome

  data class Duplicate(val reason: String) : IngestOutcome

  data class Ignored(val reason: String) : IngestOutcome

  data class Unparsed(val rawSmsId: Long, val reason: String) : IngestOutcome
}

@Singleton
class TransactionIngestionCoordinator @Inject constructor(
  private val accountRepository: AccountRepository,
  private val categoryRepository: CategoryRepository,
  private val transactionRepository: TransactionRepository,
  private val preferencesRepository: UserPreferencesRepository,
  private val ruleCategorizer: RuleCategorizer,
  private val budgetAlertEvaluator: BudgetAlertEvaluator,
) {
  private val telebirrParser = TelebirrParser()
  private val boaParser = BoaParser()
  private val cbeParser = CbeParser()
  private val ethiopianBankParser = EthiopianBankAdapterParser()
  private val genericBankParser = GenericEthiopianBankParser()

  suspend fun ingestSms(
    senderAddress: String,
    rawBody: String,
    receivedAtMillis: Long,
  ): IngestOutcome {
    categoryRepository.seedDefaultsIfEmpty()
    val senderConfig = preferencesRepository.senderConfiguration.first()
    val disabledSenders = preferencesRepository.disabledSenders.first()
    val ownTransferMatchingEnabled = preferencesRepository.ownTransferMatchingEnabled.first()
    val userIdentity = preferencesRepository.userIdentityConfig.first()

    val normalized = TextNormalizer.normalize(rawBody)
    val parser = selectParser(senderAddress, normalized, senderConfig)
      ?: return IngestOutcome.Ignored("Sender not configured for Birr Tracker")

    val primaryChannelKey =
      when (parser.senderType) {
        SenderType.TELEBIRR -> "TELEBIRR"
        SenderType.BOA -> "BOA"
        SenderType.CBE -> "CBE"
        SenderType.CUSTOM -> senderAddress
      }
    if (SenderChannelCatalog.isSenderDisabled(primaryChannelKey, disabledSenders, senderAddress)) {
      return IngestOutcome.Ignored("Sender disabled in Settings")
    }

    val parsedPreview = parser.parse(senderAddress, rawBody, receivedAtMillis, userIdentity)
    if (parsedPreview is ParseResult.Success &&
      SenderChannelCatalog.isSenderDisabled(parsedPreview.draft.senderKey, disabledSenders, senderAddress)
    ) {
      return IngestOutcome.Ignored("Sender disabled in Settings")
    }

    val contentHash = TextNormalizer.sha256("$senderAddress|$receivedAtMillis|$normalized")
    val rawSmsId =
      transactionRepository.insertRawSms(
        RawSmsRecord(
          senderAddress = senderAddress,
          body = rawBody,
          receivedAt = receivedAtMillis,
          contentHash = contentHash,
          parseStatus = RawSmsParseStatus.PENDING,
          parserVersion = parser.parserVersion,
        )
      )

    return when (parsedPreview) {
      is ParseResult.Ignored -> {
        transactionRepository.updateRawSmsOutcome(
          rawSmsId = rawSmsId,
          status = RawSmsParseStatus.IGNORED_OTP_OR_PROMO,
          error = parsedPreview.reason,
          transactionId = null,
          parserVersion = parser.parserVersion,
          confidenceLabel = "IGNORED",
        )
        IngestOutcome.Ignored(parsedPreview.reason)
      }

      is ParseResult.Unparsed -> {
        transactionRepository.updateRawSmsOutcome(
          rawSmsId = rawSmsId,
          status = RawSmsParseStatus.UNPARSED,
          error = parsedPreview.reason,
          transactionId = null,
          parserVersion = parser.parserVersion,
          confidenceLabel = "UNPARSED",
        )
        SecureLogger.w("Ingest", "Unparsed SMS stored for review from ${parser.senderType}")
        IngestOutcome.Unparsed(rawSmsId, parsedPreview.reason)
      }

      is ParseResult.Success -> {
        persistParsedDraft(
          rawSmsId = rawSmsId,
          normalizedBody = normalized,
          draft = parsedPreview.draft,
          ownTransferMatchingEnabled = ownTransferMatchingEnabled,
        )
      }
    }
  }

  private suspend fun persistParsedDraft(
    rawSmsId: Long,
    normalizedBody: String,
    draft: ParsedTransactionDraft,
    ownTransferMatchingEnabled: Boolean = true,
  ): IngestOutcome {
    val dedupeKey =
      draft.referenceId?.takeIf { it.isNotBlank() }
        ?: "${draft.senderKey}|${draft.amount.toPlainString()}|${draft.timestamp}"
    val dedupeHash = TextNormalizer.sha256(dedupeKey)

    val existing = transactionRepository.findExistingTransaction(draft.referenceId, dedupeHash)
    if (existing != null) {
      transactionRepository.updateRawSmsOutcome(
        rawSmsId = rawSmsId,
        status = RawSmsParseStatus.DUPLICATE,
        error = "Duplicate reference or hash",
        transactionId = existing.id,
        parserVersion = draft.parserVersion,
        confidenceLabel = "DUPLICATE",
      )
      return IngestOutcome.Duplicate("Duplicate transaction")
    }

    draft.suggestedOwnName?.let { suggested ->
      preferencesRepository.addSuggestedNameFromSms(suggested)
    }

    val account =
      accountRepository.getOrCreateAccount(
        senderType = draft.senderType,
        senderKey = draft.senderKey,
        maskedNumber = draft.accountMasked,
        defaultDisplayName = draft.defaultAccountDisplayName,
      )

    var finalConfidence = draft.parseConfidence
    var hasDiscrepancy = false
    val previousTx = transactionRepository.findLatestWithBalanceBefore(account.id, draft.timestamp)
    if (previousTx?.balanceAfter != null && draft.balanceAfter != null) {
      val expectedBalance =
        when (draft.type) {
          TransactionType.INCOME,
          TransactionType.TRANSFER_IN -> previousTx.balanceAfter + draft.amount
          TransactionType.EXPENSE,
          TransactionType.TRANSFER_OUT -> previousTx.balanceAfter - draft.totalDebited
          TransactionType.OWN_ACCOUNT_TRANSFER -> {
            if (draft.senderType == SenderType.BOA && normalizedBody.contains("credited", ignoreCase = true)) {
              previousTx.balanceAfter + draft.amount
            } else {
              previousTx.balanceAfter - draft.totalDebited
            }
          }
        }
      if (!Money.approximatelyEqual(expectedBalance, draft.balanceAfter)) {
        finalConfidence = ParseConfidence.LOW
        hasDiscrepancy = true
      }
    }

    val categories = categoryRepository.observeCategories().first()
    val rules = categoryRepository.observeRules().first()
    val categorization = ruleCategorizer.categorize(draft, normalizedBody, categories, rules)

    var finalCategoryId = categorization.categoryId
    var finalType =
      if (categorization.isInternalTransfer) TransactionType.OWN_ACCOUNT_TRANSFER else draft.type
    var excludedFromTotals = finalType == TransactionType.OWN_ACCOUNT_TRANSFER
    var linkedGroupId: String? = null
    val internalCategoryId = categories.firstOrNull { it.isInternalTransfer }?.id

    // Pair opposite-direction same-amount transactions within +/- 10 minutes across different accounts
    val matchingCounterpart =
      if (ownTransferMatchingEnabled) {
        val candidates =
          transactionRepository.findTransferCandidates(
            accountId = account.id,
            amount = draft.amount,
            minTimestamp = draft.timestamp - INTERNAL_TRANSFER_WINDOW_MS,
            maxTimestamp = draft.timestamp + INTERNAL_TRANSFER_WINDOW_MS,
            targetTimestamp = draft.timestamp,
          )
        candidates.firstOrNull { candidate -> isOppositeDirection(finalType, candidate.type) }
      } else {
        null
      }
    if (matchingCounterpart != null) {
      val groupId = matchingCounterpart.linkedTransferGroupId ?: UUID.randomUUID().toString()
      linkedGroupId = groupId
      finalType = TransactionType.OWN_ACCOUNT_TRANSFER
      finalCategoryId = internalCategoryId ?: finalCategoryId
      excludedFromTotals = true
      transactionRepository.linkInternalTransfer(matchingCounterpart.id, groupId, internalCategoryId)
      transactionRepository.setTransferConfirmation(groupId, confirmed = true, excluded = true)
    }

    val needsReview =
      if (matchingCounterpart != null) {
        hasDiscrepancy || finalConfidence == ParseConfidence.LOW
      } else {
        draft.needsReview || categorization.needsReview || hasDiscrepancy || finalConfidence == ParseConfidence.LOW
      }

    // Hold parser-level low-confidence drafts out of spend/income totals until confirmed in review queue.
    val holdOutOfTotals =
      excludedFromTotals || (finalConfidence == ParseConfidence.LOW && draft.parseConfidence == ParseConfidence.LOW)

    val transaction =
      Transaction(
        accountId = account.id,
        categoryId = finalCategoryId,
        amount = draft.amount,
        fee = draft.fee,
        vatOnFee = draft.vatOnFee,
        otherCharges = draft.otherCharges,
        totalDebited = draft.totalDebited,
        currency = draft.currency,
        type = finalType,
        subtype = draft.subtype,
        source = TransactionSource.SMS,
        balanceAfter = draft.balanceAfter,
        counterpartyName = draft.counterpartyName,
        counterpartyAccount = draft.counterpartyAccount,
        accountMasked = draft.accountMasked,
        referenceId = draft.referenceId,
        dedupeHash = dedupeHash,
        timestamp = draft.timestamp,
        receiptUrl = draft.receiptUrl,
        packageName = draft.packageName,
        beneficiaryPhone = draft.beneficiaryPhone,
        isForSomeoneElse = draft.isForSomeoneElse,
        billerName = draft.billerName,
        billReference = draft.billReference,
        rawSender = draft.rawSender,
        parseConfidence = finalConfidence,
        parserVersion = draft.parserVersion,
        needsReview = needsReview,
        isExcludedFromTotals = holdOutOfTotals,
        linkedTransferGroupId = linkedGroupId,
        isTransferConfirmed = true,
        rawSmsId = rawSmsId,
        notes = draft.parseNotes,
      )

    val insertedId = transactionRepository.insertTransaction(transaction)
    if (insertedId <= 0L) {
      transactionRepository.updateRawSmsOutcome(
        rawSmsId = rawSmsId,
        status = RawSmsParseStatus.DUPLICATE,
        error = "Duplicate key constraint",
        transactionId = null,
        parserVersion = draft.parserVersion,
        confidenceLabel = "DUPLICATE",
      )
      return IngestOutcome.Duplicate("Duplicate transaction")
    }

    if (draft.balanceAfter != null &&
      (account.lastBalanceUpdatedAt == null || draft.timestamp >= account.lastBalanceUpdatedAt)
    ) {
      accountRepository.updateBalance(
        accountId = account.id,
        balance = draft.balanceAfter,
        updatedAt = draft.timestamp,
        hasDiscrepancy = hasDiscrepancy,
      )
    }

    val smsStatus =
      if (finalConfidence == ParseConfidence.LOW) {
        RawSmsParseStatus.LOW_CONFIDENCE
      } else {
        RawSmsParseStatus.PARSED
      }
    val smsNote =
      when {
        hasDiscrepancy -> "Balance sanity check mismatch"
        finalConfidence == ParseConfidence.LOW -> draft.parseNotes ?: "Low-confidence parse quarantined for review"
        else -> null
      }
    transactionRepository.updateRawSmsOutcome(
      rawSmsId = rawSmsId,
      status = smsStatus,
      error = smsNote,
      transactionId = insertedId,
      parserVersion = draft.parserVersion,
      confidenceLabel = finalConfidence.name,
    )

    budgetAlertEvaluator.evaluateForTimestamp(draft.timestamp)

    val resolvedCategoryName =
      finalCategoryId?.let { id -> categories.firstOrNull { it.id == id }?.name }
    val alertInfo =
      ImportedTransactionAlertInfo(
        transactionId = insertedId,
        amount = draft.amount,
        totalDebited = draft.totalDebited,
        type = finalType,
        counterpartyName = draft.counterpartyName,
        billerName = draft.billerName,
        accountName = account.displayName,
        categoryName = resolvedCategoryName,
        isExcludedFromTotals = holdOutOfTotals,
      )

    SecureLogger.d("Ingest", "Imported ${draft.senderType} v${draft.parserVersion} (confidence=$finalConfidence)")
    return IngestOutcome.Imported(insertedId, finalConfidence, alertInfo)
  }

  private fun isOppositeDirection(a: TransactionType, b: TransactionType): Boolean {
    val aOut = a == TransactionType.TRANSFER_OUT || a == TransactionType.EXPENSE
    val aIn = a == TransactionType.INCOME || a == TransactionType.TRANSFER_IN || a == TransactionType.OWN_ACCOUNT_TRANSFER
    val bOut = b == TransactionType.TRANSFER_OUT || b == TransactionType.EXPENSE
    val bIn = b == TransactionType.INCOME || b == TransactionType.TRANSFER_IN || b == TransactionType.OWN_ACCOUNT_TRANSFER
    return (aOut && bIn) || (aIn && bOut)
  }

  private fun selectParser(
    sender: String,
    normalizedBody: String,
    config: SenderConfiguration,
  ) =
    when {
      matchesSender(sender, config.telebirrSenders) -> telebirrParser
      matchesSender(sender, config.boaSenders) -> boaParser
      matchesSender(sender, config.cbeSenders) -> cbeParser
      cbeParser.canHandle(sender, normalizedBody, config.cbeSenders) -> cbeParser
      boaParser.canHandle(sender, normalizedBody, config.boaSenders) -> boaParser
      telebirrParser.canHandle(sender, normalizedBody, config.telebirrSenders) -> telebirrParser
      ethiopianBankParser.canHandle(sender, normalizedBody, emptySet()) -> ethiopianBankParser
      genericBankParser.canHandle(sender, normalizedBody, emptySet()) -> genericBankParser
      else -> null
    }

  private fun matchesSender(sender: String, configuredSenders: Set<String>): Boolean =
    configuredSenders.any { configured ->
      sender.equals(configured, ignoreCase = true) ||
        sender.contains(configured, ignoreCase = true)
    }

  companion object {
    const val INTERNAL_TRANSFER_WINDOW_MS = 10L * 60L * 1000L
  }
}
