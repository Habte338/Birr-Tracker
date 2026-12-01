package com.example.domain.parser

import com.example.domain.model.Money
import com.example.domain.model.ParseConfidence
import com.example.domain.model.SenderType
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import com.example.domain.model.UserIdentityConfig
import java.math.BigDecimal

data class ParsedTransactionDraft(
  val senderType: SenderType,
  val senderKey: String,
  val defaultAccountDisplayName: String,
  val amount: BigDecimal,
  val fee: BigDecimal = Money.ZERO,
  val vatOnFee: BigDecimal = Money.ZERO,
  val otherCharges: BigDecimal = Money.ZERO,
  val totalDebited: BigDecimal,
  val currency: String = Money.DEFAULT_CURRENCY,
  val type: TransactionType,
  val subtype: TransactionSubtype,
  val balanceAfter: BigDecimal? = null,
  val counterpartyName: String? = null,
  val counterpartyAccount: String? = null,
  val accountMasked: String? = null,
  val referenceId: String? = null,
  val timestamp: Long,
  val receiptUrl: String? = null,
  val packageName: String? = null,
  val beneficiaryPhone: String? = null,
  val isForSomeoneElse: Boolean = false,
  val billerName: String? = null,
  val billReference: String? = null,
  val rawSender: String,
  val parseConfidence: ParseConfidence = ParseConfidence.HIGH,
  val parserVersion: Int = 1,
  val parseNotes: String? = null,
  val needsReview: Boolean = false,
  val isExplicitInternalTransfer: Boolean = false,
  val suggestedOwnName: String? = null,
)

sealed interface ParseResult {
  data class Success(val draft: ParsedTransactionDraft) : ParseResult

  data class Ignored(val reason: String) : ParseResult

  data class Unparsed(val reason: String) : ParseResult
}

interface TransactionParser {
  val senderType: SenderType
  val parserVersion: Int
    get() = 1

  fun canHandle(sender: String, normalizedBody: String, configuredSenders: Set<String>): Boolean

  fun parse(
    sender: String,
    rawBody: String,
    smsTimestampMillis: Long,
    userIdentity: UserIdentityConfig,
  ): ParseResult
}
