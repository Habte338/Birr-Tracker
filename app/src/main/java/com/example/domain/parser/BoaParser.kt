package com.example.domain.parser

import com.example.domain.model.Money
import com.example.domain.model.ParseConfidence
import com.example.domain.model.SenderType
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import com.example.domain.model.UserIdentityConfig
import java.util.Locale

class BoaParser : TransactionParser {

  override val senderType: SenderType = SenderType.BOA
  override val parserVersion: Int = 2

  override fun canHandle(
    sender: String,
    normalizedBody: String,
    configuredSenders: Set<String>,
  ): Boolean {
    val senderMatch =
      configuredSenders.any { configured ->
        sender.equals(configured, ignoreCase = true) ||
          sender.contains(configured, ignoreCase = true)
      }
    val lower = normalizedBody.lowercase(Locale.US)
    val bodyMatch =
      lower.contains("bank of abyssinia") || lower.contains("cs.bankofabyssinia.com")
    return senderMatch || bodyMatch
  }

  override fun parse(
    sender: String,
    rawBody: String,
    smsTimestampMillis: Long,
    userIdentity: UserIdentityConfig,
  ): ParseResult {
    val normalized = TextNormalizer.normalize(rawBody)
    if (normalized.isBlank()) {
      return ParseResult.Unparsed("Empty BOA message")
    }
    if (TextNormalizer.isOtpOrPromo(normalized)) {
      return ParseResult.Ignored("OTP or promotional BOA message")
    }

    val suggestedOwnName = TextNormalizer.extractGreetingName(normalized)
    val receiptUrl = receiptUrlRegex.find(normalized)?.groupValues?.getOrNull(1)?.trimEnd('.')
    val referenceId =
      receiptUrl?.let { trxParamRegex.find(it)?.groupValues?.getOrNull(1) }
        ?: trxParamRegex.find(normalized)?.groupValues?.getOrNull(1)
    val balanceAfter =
      balanceRegex.find(normalized)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) }

    val match = debitOrCreditRegex.find(normalized)
      ?: byFirstRegex.find(normalized)
      ?: return ParseResult.Unparsed("Unrecognized BOA SMS format")

    val isByFirst = byFirstRegex.matches(match.value)
    val accountMasked = match.groupValues[1].trim()
    val direction = match.groupValues[2].lowercase(Locale.US)
    val amountStr = if (isByFirst) match.groupValues[4] else match.groupValues[3]
    val amount =
      Money.parseEtb(amountStr)
        ?: return ParseResult.Unparsed("Malformed BOA transaction amount")
    val rawCounterparty =
      (if (isByFirst) match.groupValues[3] else match.groupValues.getOrNull(4))
        ?.trim()
        ?.trimEnd('.')
        ?.takeIf { it.isNotBlank() }

    val isInternalKeyword =
      rawCounterparty != null &&
        (rawCounterparty.contains("A/r Tele Birr", ignoreCase = true) ||
          rawCounterparty.contains("A/r TeleBirr", ignoreCase = true) ||
          userIdentity.ownNameAliases.any { it.equals(rawCounterparty, ignoreCase = true) })

    val type =
      when {
        isInternalKeyword -> TransactionType.OWN_ACCOUNT_TRANSFER
        direction == "credited" -> TransactionType.INCOME
        else -> TransactionType.EXPENSE
      }

    val subtype =
      when {
        isInternalKeyword -> TransactionSubtype.P2P_TRANSFER
        rawCounterparty != null -> TransactionSubtype.OTHER
        else -> TransactionSubtype.OTHER
      }

    // Rule 5: BOA debit without counterparty requires category prompt
    val needsReview = (type == TransactionType.EXPENSE && rawCounterparty == null)

    return ParseResult.Success(
      ParsedTransactionDraft(
        senderType = SenderType.BOA,
        senderKey = "BOA",
        defaultAccountDisplayName = "BOA $accountMasked",
        amount = amount,
        fee = Money.ZERO,
        vatOnFee = Money.ZERO,
        otherCharges = Money.ZERO,
        totalDebited = amount,
        type = type,
        subtype = subtype,
        balanceAfter = balanceAfter,
        counterpartyName = rawCounterparty,
        accountMasked = accountMasked,
        referenceId = referenceId,
        timestamp = smsTimestampMillis,
        receiptUrl = receiptUrl,
        rawSender = sender,
        parseConfidence = if (referenceId != null) ParseConfidence.HIGH else ParseConfidence.MEDIUM,
        parserVersion = parserVersion,
        needsReview = needsReview,
        isExplicitInternalTransfer = isInternalKeyword,
        suggestedOwnName = suggestedOwnName,
      )
    )
  }

  companion object {
    private val debitOrCreditRegex =
      Regex(
        """your\s+account\s+([A-Za-z0-9*]+)\s+(?:was|has\s+been)\s+(debited|credited)\s+with\s+(?:ETB|Birr)\s*([^\s.]+(?:\.\d+)?)(?:\s+(?:by|from|to)\s+(.+?))?(?=\.\s*(?:Available|Current|Receipt|Feedback|$)|\s*$)""",
        RegexOption.IGNORE_CASE,
      )

    private val byFirstRegex =
      Regex(
        """your\s+account\s+([A-Za-z0-9*]+)\s+(?:was|has\s+been)\s+(debited|credited)\s+by\s+(.+?)\s+with\s+(?:ETB|Birr)\s*([^\s.]+(?:\.\d+)?)""",
        RegexOption.IGNORE_CASE,
      )

    private val balanceRegex =
      Regex("""(?:Available|Current)\s+Balance:\s*(?:ETB|Birr)\s*([\d,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

    private val receiptUrlRegex =
      Regex("""Receipt:\s*(https?://[^\s]+)""", RegexOption.IGNORE_CASE)

    private val trxParamRegex =
      Regex("""trx=([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE)
  }
}
