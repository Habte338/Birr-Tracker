package com.example.domain.parser

import com.example.domain.model.Money
import com.example.domain.model.ParseConfidence
import com.example.domain.model.SenderType
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import com.example.domain.model.UserIdentityConfig
import java.util.Locale

class CbeParser : TransactionParser {

  override val senderType: SenderType = SenderType.CBE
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
      lower.contains("banking with cbe") || lower.contains("cbe.com.et")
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
      return ParseResult.Unparsed("Empty CBE message")
    }
    if (TextNormalizer.isOtpOrPromo(normalized)) {
      return ParseResult.Ignored("OTP or promotional CBE message")
    }

    val suggestedOwnName = TextNormalizer.extractGreetingName(normalized)
    val receiptUrl = receiptUrlRegex.find(normalized)?.value?.trimEnd('.', ',', ';')
    val referenceId =
      extractReferenceId(receiptUrl, normalized)
    val balanceAfter =
      balanceRegex.find(normalized)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) }

    val serviceCharge =
      serviceChargeRegex.find(normalized)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) }
        ?: Money.ZERO
    val vat =
      vatRegex.find(normalized)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) }
        ?: Money.ZERO
    val disasterRecovery =
      disasterRegex.find(normalized)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) }
        ?: Money.ZERO

    transferredRegex.find(normalized)?.let { match ->
      val amount =
        Money.parseEtb(match.groupValues[1])
          ?: return ParseResult.Unparsed("Malformed CBE transferred amount")
      val fromAccount = match.groupValues[2].trim()
      val toAccount = match.groupValues[3].trim()
      val counterparty = match.groupValues.getOrNull(4)?.trim()?.takeIf { it.isNotEmpty() }

      val totalDebited =
        totalRegex.find(normalized)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) }
          ?: (amount + serviceCharge + vat + disasterRecovery)

      val isSelf =
        counterparty != null &&
          userIdentity.ownNameAliases.any { it.equals(counterparty, ignoreCase = true) }

      return ParseResult.Success(
        ParsedTransactionDraft(
          senderType = SenderType.CBE,
          senderKey = "CBE",
          defaultAccountDisplayName = "CBE $fromAccount",
          amount = amount,
          fee = serviceCharge,
          vatOnFee = vat,
          otherCharges = disasterRecovery,
          totalDebited = totalDebited,
          type = if (isSelf) TransactionType.OWN_ACCOUNT_TRANSFER else TransactionType.TRANSFER_OUT,
          subtype = TransactionSubtype.P2P_TRANSFER,
          balanceAfter = balanceAfter,
          counterpartyName = counterparty,
          counterpartyAccount = toAccount,
          accountMasked = fromAccount,
          referenceId = referenceId,
          timestamp = smsTimestampMillis,
          receiptUrl = receiptUrl,
          rawSender = sender,
          parseConfidence = if (referenceId != null) ParseConfidence.HIGH else ParseConfidence.MEDIUM,
          parserVersion = parserVersion,
          needsReview = !isSelf,
          isExplicitInternalTransfer = isSelf,
          suggestedOwnName = suggestedOwnName,
        )
      )
    }

    receivedRegex.find(normalized)?.let { match ->
      val amount =
        Money.parseEtb(match.groupValues[1])
          ?: return ParseResult.Unparsed("Malformed CBE received amount")
      val fromAccount = match.groupValues[2].trim()
      val counterparty = match.groupValues[3].trim()
      val toAccount = match.groupValues[4].trim()

      val isSelf =
        userIdentity.ownNameAliases.any { it.equals(counterparty, ignoreCase = true) }

      return ParseResult.Success(
        ParsedTransactionDraft(
          senderType = SenderType.CBE,
          senderKey = "CBE",
          defaultAccountDisplayName = "CBE $toAccount",
          amount = amount,
          fee = Money.ZERO,
          vatOnFee = Money.ZERO,
          otherCharges = Money.ZERO,
          totalDebited = amount,
          type = if (isSelf) TransactionType.OWN_ACCOUNT_TRANSFER else TransactionType.INCOME,
          subtype = TransactionSubtype.P2P_TRANSFER,
          balanceAfter = balanceAfter,
          counterpartyName = counterparty,
          counterpartyAccount = fromAccount,
          accountMasked = toAccount,
          referenceId = referenceId,
          timestamp = smsTimestampMillis,
          receiptUrl = receiptUrl,
          rawSender = sender,
          parseConfidence = if (referenceId != null) ParseConfidence.HIGH else ParseConfidence.MEDIUM,
          parserVersion = parserVersion,
          needsReview = false,
          isExplicitInternalTransfer = isSelf,
          suggestedOwnName = suggestedOwnName,
        )
      )
    }

    creditedOrDebitedByRegex.find(normalized)?.let { match ->
      val accountMasked = match.groupValues[1].trim()
      val action = match.groupValues[2].lowercase(Locale.US)
      val counterparty = match.groupValues[3].trim().trimEnd('.', ',').takeIf { it.isNotEmpty() }
      val amount =
        Money.parseEtb(match.groupValues[4])
          ?: return ParseResult.Unparsed("Malformed CBE $action amount")
      return buildAccountActionDraft(
        sender = sender,
        accountMasked = accountMasked,
        isCredit = action == "credited",
        amount = amount,
        serviceCharge = serviceCharge,
        vat = vat,
        disasterRecovery = disasterRecovery,
        balanceAfter = balanceAfter,
        counterparty = counterparty,
        referenceId = referenceId,
        receiptUrl = receiptUrl,
        smsTimestampMillis = smsTimestampMillis,
        suggestedOwnName = suggestedOwnName,
        userIdentity = userIdentity,
        normalized = normalized,
      )
    }

    creditedOrDebitedWithRegex.find(normalized)?.let { match ->
      val accountMasked = match.groupValues[1].trim()
      val action = match.groupValues[2].lowercase(Locale.US)
      val amount =
        Money.parseEtb(match.groupValues[3])
          ?: return ParseResult.Unparsed("Malformed CBE $action amount")
      val counterparty = match.groupValues.getOrNull(4)?.trim()?.trimEnd('.', ',')?.takeIf { it.isNotEmpty() }
      return buildAccountActionDraft(
        sender = sender,
        accountMasked = accountMasked,
        isCredit = action == "credited",
        amount = amount,
        serviceCharge = serviceCharge,
        vat = vat,
        disasterRecovery = disasterRecovery,
        balanceAfter = balanceAfter,
        counterparty = counterparty,
        referenceId = referenceId,
        receiptUrl = receiptUrl,
        smsTimestampMillis = smsTimestampMillis,
        suggestedOwnName = suggestedOwnName,
        userIdentity = userIdentity,
        normalized = normalized,
      )
    }

    genericActionAmountRegex.find(normalized)?.let { match ->
      val verb = match.groupValues[1].lowercase(Locale.US)
      val amount = Money.parseEtb(match.groupValues[2])
      if (amount != null) {
        val accountMasked = maskedAccountRegex.find(normalized)?.groupValues?.getOrNull(1)
        val isCredit = verb in setOf("credited", "received", "deposited")
        return buildAccountActionDraft(
          sender = sender,
          accountMasked = accountMasked ?: "MAIN",
          isCredit = isCredit,
          amount = amount,
          serviceCharge = serviceCharge,
          vat = vat,
          disasterRecovery = disasterRecovery,
          balanceAfter = balanceAfter,
          counterparty = null,
          referenceId = referenceId,
          receiptUrl = receiptUrl,
          smsTimestampMillis = smsTimestampMillis,
          suggestedOwnName = suggestedOwnName,
          userIdentity = userIdentity,
          normalized = normalized,
        )
      }
    }

    return ParseResult.Unparsed("Unrecognized CBE SMS format")
  }

  private fun buildAccountActionDraft(
    sender: String,
    accountMasked: String,
    isCredit: Boolean,
    amount: java.math.BigDecimal,
    serviceCharge: java.math.BigDecimal,
    vat: java.math.BigDecimal,
    disasterRecovery: java.math.BigDecimal,
    balanceAfter: java.math.BigDecimal?,
    counterparty: String?,
    referenceId: String?,
    receiptUrl: String?,
    smsTimestampMillis: Long,
    suggestedOwnName: String?,
    userIdentity: UserIdentityConfig,
    normalized: String,
  ): ParseResult.Success {
    val isSelf =
      counterparty != null &&
        userIdentity.ownNameAliases.any { it.equals(counterparty, ignoreCase = true) }
    val totalDebited =
      if (isCredit) {
        amount
      } else {
        totalRegex.find(normalized)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) }
          ?: (amount + serviceCharge + vat + disasterRecovery)
      }
    val type =
      when {
        isSelf -> TransactionType.OWN_ACCOUNT_TRANSFER
        isCredit -> TransactionType.INCOME
        else -> TransactionType.EXPENSE
      }
    return ParseResult.Success(
      ParsedTransactionDraft(
        senderType = SenderType.CBE,
        senderKey = "CBE",
        defaultAccountDisplayName = if (accountMasked == "MAIN") "CBE Account" else "CBE $accountMasked",
        amount = amount,
        fee = if (isCredit) Money.ZERO else serviceCharge,
        vatOnFee = if (isCredit) Money.ZERO else vat,
        otherCharges = if (isCredit) Money.ZERO else disasterRecovery,
        totalDebited = totalDebited,
        type = type,
        subtype = if (isSelf) TransactionSubtype.P2P_TRANSFER else TransactionSubtype.OTHER,
        balanceAfter = balanceAfter,
        counterpartyName = counterparty,
        accountMasked = accountMasked.takeIf { it != "MAIN" },
        referenceId = referenceId,
        timestamp = smsTimestampMillis,
        receiptUrl = receiptUrl,
        rawSender = sender,
        parseConfidence = if (referenceId != null) ParseConfidence.HIGH else ParseConfidence.MEDIUM,
        parserVersion = parserVersion,
        needsReview = !isCredit && !isSelf,
        isExplicitInternalTransfer = isSelf,
        suggestedOwnName = suggestedOwnName,
      )
    )
  }

  private fun extractReferenceId(receiptUrl: String?, normalized: String): String? {
    val fromUrl =
      receiptUrl
        ?.substringAfterLast('/')
        ?.substringBefore('&')
        ?.substringBefore('?')
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
    if (fromUrl != null) return fromUrl
    return inlineRefRegex.find(normalized)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
  }

  companion object {
    private val transferredRegex =
      Regex(
        """transferred\s+(?:ETB|Birr)\s*([0-9,]+(?:\.\d+)?)\s+from\s+(?:your\s+)?account\s+([A-Za-z0-9*]+)\s+to\s+(?:account\s+)?([A-Za-z0-9*]+)(?:\s*\(([^)]+)\))?""",
        RegexOption.IGNORE_CASE,
      )

    private val receivedRegex =
      Regex(
        """received\s+(?:ETB|Birr)\s*([0-9,]+(?:\.\d+)?)\s+from\s+(?:account\s+)?([A-Za-z0-9*]+)\s*\(([^)]+)\)\s+to\s+(?:your\s+)?account\s+([A-Za-z0-9*]+)""",
        RegexOption.IGNORE_CASE,
      )

    private val creditedOrDebitedByRegex =
      Regex(
        """account\s+(?:no\.?\s*)?([A-Za-z0-9*]+)\s+(?:has\s+been|was|is)\s+(credited|debited)\s+by\s+(.+?)\s+with\s+(?:ETB|Birr)\s*([0-9,]+(?:\.\d+)?)""",
        RegexOption.IGNORE_CASE,
      )

    private val creditedOrDebitedWithRegex =
      Regex(
        """account\s+(?:no\.?\s*)?([A-Za-z0-9*]+)\s+(?:has\s+been|was|is)\s+(credited|debited)\s+(?:with\s+)?(?:ETB|Birr)\s*([0-9,]+(?:\.\d+)?)(?:\s+(?:by|from|to|at|for)\s+(.+?))?(?=\s*[\.,]\s*(?:Your|Current|Available|Service|Thank|for\s+Rec|https?://|$)|\s*$)""",
        RegexOption.IGNORE_CASE,
      )

    private val genericActionAmountRegex =
      Regex(
        """\b(credited|debited|received|transferred|withdrawn|deposited|paid)\b[^.\n]{0,45}?(?:of\s+|with\s+)?(?:ETB|Birr)\s*([0-9,]+(?:\.\d+)?)""",
        RegexOption.IGNORE_CASE,
      )

    private val maskedAccountRegex =
      Regex("""account\s+(?:no\.?\s*)?([A-Za-z0-9*]{4,})""", RegexOption.IGNORE_CASE)

    private val serviceChargeRegex =
      Regex("""Service\s*charge\s*(?:of\s+)?(?:ETB|Birr)\s*([\d,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

    private val vatRegex =
      Regex("""VAT\s*\(?\d*%?\)?\s*(?:of\s+)?(?:ETB|Birr)?\s*([\d,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

    private val disasterRegex =
      Regex(
        """Disaster\s*Recovery\s*\(?\d*%?\)?\s*(?:of\s+)?(?:ETB|Birr)?\s*([\d,]+(?:\.\d+)?)""",
        RegexOption.IGNORE_CASE,
      )

    private val totalRegex =
      Regex("""(?:with\s+)?total\s+(?:of\s+)?(?:ETB|Birr)\s*([\d,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

    private val balanceRegex =
      Regex("""(?:Your\s+)?(?:current|available|new)?\s*balance\s+is\s+(?:ETB|Birr)\s*([\d,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

    private val receiptUrlRegex =
      Regex("""https?://[^\s]*cbe\.com\.et(?::\d+)?/[^\s]+""", RegexOption.IGNORE_CASE)

    private val inlineRefRegex =
      Regex("""\b(?:Ref(?:erence)?\s*(?:No\.?|ID)?[:#\s]+)(FT[A-Z0-9]+|[A-Z0-9-]{8,})\b""", RegexOption.IGNORE_CASE)
  }
}
