package com.example.domain.parser

import com.example.domain.model.Money
import com.example.domain.model.ParseConfidence
import com.example.domain.model.SenderType
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import com.example.domain.model.UserIdentityConfig
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class TelebirrParser : TransactionParser {

  override val senderType: SenderType = SenderType.TELEBIRR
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
      lower.contains("telebirr") ||
        lower.contains("e-money account") ||
        lower.contains("ethiotelecom.et/receipt/")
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
      return ParseResult.Unparsed("Empty Telebirr message")
    }
    if (TextNormalizer.isOtpOrPromo(normalized)) {
      return ParseResult.Ignored("OTP or promotional Telebirr message")
    }

    val suggestedOwnName = TextNormalizer.extractGreetingName(normalized)
    val referenceId = txNumberRegex.find(normalized)?.groupValues?.getOrNull(1)?.trim()
    val receiptUrl = receiptUrlRegex.find(normalized)?.value?.trimEnd('.')
    val balanceAfter =
      balanceRegex.find(normalized)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) }
    val fee = feeRegex.find(normalized)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) } ?: Money.ZERO
    val vatOnFee =
      vatRegex.find(normalized)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) } ?: Money.ZERO

    receivedRegex.find(normalized)?.let { match ->
      val amount =
        Money.parseEtb(match.groupValues[1])
          ?: return ParseResult.Unparsed("Malformed Telebirr received amount")
      val counterparty = match.groupValues[2].trim()
      val counterpartyPhone = match.groupValues[3].trim().takeIf { it.isNotEmpty() }
      val timestamp = parseTelebirrTimestamp(match.groupValues[4]) ?: smsTimestampMillis
      val isSelf = isOwnName(counterparty, userIdentity)
      val confidence = if (referenceId != null) ParseConfidence.HIGH else ParseConfidence.MEDIUM
      return ParseResult.Success(
        ParsedTransactionDraft(
          senderType = SenderType.TELEBIRR,
          senderKey = "TELEBIRR",
          defaultAccountDisplayName = "Telebirr",
          amount = amount,
          fee = fee,
          vatOnFee = vatOnFee,
          totalDebited = amount,
          type = if (isSelf) TransactionType.OWN_ACCOUNT_TRANSFER else TransactionType.INCOME,
          subtype = TransactionSubtype.P2P_TRANSFER,
          balanceAfter = balanceAfter,
          counterpartyName = counterparty,
          counterpartyAccount = counterpartyPhone,
          referenceId = referenceId,
          timestamp = timestamp,
          receiptUrl = receiptUrl,
          rawSender = sender,
          parseConfidence = confidence,
          parserVersion = parserVersion,
          needsReview = confidence == ParseConfidence.LOW,
          isExplicitInternalTransfer = isSelf,
          suggestedOwnName = suggestedOwnName,
        )
      )
    }

    transferredRegex.find(normalized)?.let { match ->
      val amount =
        Money.parseEtb(match.groupValues[1])
          ?: return ParseResult.Unparsed("Malformed Telebirr transfer amount")
      val counterparty = match.groupValues[2].trim()
      val counterpartyPhone = match.groupValues[3].trim().takeIf { it.isNotEmpty() }
      val timestamp = parseTelebirrTimestamp(match.groupValues[4]) ?: smsTimestampMillis
      val totalDebited = amount + fee + vatOnFee
      val isSelf = isOwnName(counterparty, userIdentity)
      val confidence = if (referenceId != null) ParseConfidence.HIGH else ParseConfidence.MEDIUM
      return ParseResult.Success(
        ParsedTransactionDraft(
          senderType = SenderType.TELEBIRR,
          senderKey = "TELEBIRR",
          defaultAccountDisplayName = "Telebirr",
          amount = amount,
          fee = fee,
          vatOnFee = vatOnFee,
          totalDebited = totalDebited,
          type = if (isSelf) TransactionType.OWN_ACCOUNT_TRANSFER else TransactionType.TRANSFER_OUT,
          subtype = TransactionSubtype.P2P_TRANSFER,
          balanceAfter = balanceAfter,
          counterpartyName = counterparty,
          counterpartyAccount = counterpartyPhone,
          referenceId = referenceId,
          timestamp = timestamp,
          receiptUrl = receiptUrl,
          rawSender = sender,
          parseConfidence = confidence,
          parserVersion = parserVersion,
          needsReview = !isSelf,
          isExplicitInternalTransfer = isSelf,
          suggestedOwnName = suggestedOwnName,
        )
      )
    }

    packageRegex.find(normalized)?.let { match ->
      val amount =
        Money.parseEtb(match.groupValues[1])
          ?: return ParseResult.Unparsed("Malformed Telebirr package amount")
      val packageName = match.groupValues[2].trim()
      val beneficiaryPhone = match.groupValues[3].trim()
      val timestamp = parseTelebirrTimestamp(match.groupValues[4]) ?: smsTimestampMillis
      val totalDebited = amount + fee + vatOnFee
      val isForSomeoneElse = isForSomeoneElse(beneficiaryPhone, userIdentity)
      val confidence = if (referenceId != null) ParseConfidence.HIGH else ParseConfidence.MEDIUM
      return ParseResult.Success(
        ParsedTransactionDraft(
          senderType = SenderType.TELEBIRR,
          senderKey = "TELEBIRR",
          defaultAccountDisplayName = "Telebirr",
          amount = amount,
          fee = fee,
          vatOnFee = vatOnFee,
          totalDebited = totalDebited,
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.PACKAGE_PURCHASE,
          balanceAfter = balanceAfter,
          counterpartyName = packageName,
          referenceId = referenceId,
          timestamp = timestamp,
          receiptUrl = receiptUrl,
          packageName = packageName,
          beneficiaryPhone = beneficiaryPhone,
          isForSomeoneElse = isForSomeoneElse,
          rawSender = sender,
          parseConfidence = confidence,
          parserVersion = parserVersion,
          needsReview = isForSomeoneElse,
          suggestedOwnName = suggestedOwnName,
        )
      )
    }

    billPaymentRegex.find(normalized)?.let { match ->
      val amount =
        Money.parseEtb(match.groupValues[1])
          ?: return ParseResult.Unparsed("Malformed Telebirr bill amount")
      val billerName = match.groupValues[2].trim().trimEnd(',')
      val billReference = match.groupValues[3].trim()
      val timestamp = parseTelebirrTimestamp(match.groupValues[4]) ?: smsTimestampMillis
      val totalDebited = amount + fee + vatOnFee
      val confidence = if (referenceId != null) ParseConfidence.HIGH else ParseConfidence.MEDIUM
      return ParseResult.Success(
        ParsedTransactionDraft(
          senderType = SenderType.TELEBIRR,
          senderKey = "TELEBIRR",
          defaultAccountDisplayName = "Telebirr",
          amount = amount,
          fee = fee,
          vatOnFee = vatOnFee,
          totalDebited = totalDebited,
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.BILL_PAYMENT,
          balanceAfter = balanceAfter,
          counterpartyName = billerName,
          referenceId = referenceId,
          timestamp = timestamp,
          receiptUrl = receiptUrl,
          billerName = billerName,
          billReference = billReference,
          rawSender = sender,
          parseConfidence = confidence,
          parserVersion = parserVersion,
          needsReview = false,
          suggestedOwnName = suggestedOwnName,
        )
      )
    }

    billPaymentNoRefRegex.find(normalized)?.let { match ->
      val amount =
        Money.parseEtb(match.groupValues[1])
          ?: return ParseResult.Unparsed("Malformed Telebirr bill amount")
      val billerName = match.groupValues[2].trim().trimEnd(',')
      val timestamp = parseTelebirrTimestamp(match.groupValues[3]) ?: smsTimestampMillis
      val totalDebited = amount + fee + vatOnFee
      return ParseResult.Success(
        ParsedTransactionDraft(
          senderType = SenderType.TELEBIRR,
          senderKey = "TELEBIRR",
          defaultAccountDisplayName = "Telebirr",
          amount = amount,
          fee = fee,
          vatOnFee = vatOnFee,
          totalDebited = totalDebited,
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.BILL_PAYMENT,
          balanceAfter = balanceAfter,
          counterpartyName = billerName,
          referenceId = referenceId,
          timestamp = timestamp,
          receiptUrl = receiptUrl,
          billerName = billerName,
          rawSender = sender,
          parseConfidence = if (referenceId != null) ParseConfidence.HIGH else ParseConfidence.MEDIUM,
          parserVersion = parserVersion,
          needsReview = false,
          suggestedOwnName = suggestedOwnName,
        )
      )
    }

    depositOrWithdrawRegex.find(normalized)?.let { match ->
      val verb = match.groupValues[1].lowercase(Locale.US)
      val amount =
        Money.parseEtb(match.groupValues[2])
          ?: return ParseResult.Unparsed("Malformed Telebirr $verb amount")
      val isCredit = verb == "deposited" || verb == "received"
      val timestamp =
        match.groupValues.getOrNull(3)?.takeIf { it.isNotBlank() }?.let { parseTelebirrTimestamp(it) }
          ?: smsTimestampMillis
      val totalDebited = if (isCredit) amount else amount + fee + vatOnFee
      return ParseResult.Success(
        ParsedTransactionDraft(
          senderType = SenderType.TELEBIRR,
          senderKey = "TELEBIRR",
          defaultAccountDisplayName = "Telebirr",
          amount = amount,
          fee = if (isCredit) Money.ZERO else fee,
          vatOnFee = if (isCredit) Money.ZERO else vatOnFee,
          totalDebited = totalDebited,
          type = if (isCredit) TransactionType.INCOME else TransactionType.EXPENSE,
          subtype = TransactionSubtype.OTHER,
          balanceAfter = balanceAfter,
          counterpartyName = if (isCredit) "Telebirr Deposit" else "Telebirr Withdrawal",
          referenceId = referenceId,
          timestamp = timestamp,
          receiptUrl = receiptUrl,
          rawSender = sender,
          parseConfidence = if (referenceId != null) ParseConfidence.HIGH else ParseConfidence.MEDIUM,
          parserVersion = parserVersion,
          needsReview = !isCredit,
          suggestedOwnName = suggestedOwnName,
        )
      )
    }

    return ParseResult.Unparsed("Unrecognized Telebirr SMS format")
  }

  private fun parseTelebirrTimestamp(rawDateTime: String): Long? {
    return runCatching {
        val localDt = LocalDateTime.parse(rawDateTime.trim(), dateTimeFormatter)
        localDt.atZone(addisZone).toInstant().toEpochMilli()
      }
      .getOrNull()
  }

  private fun isForSomeoneElse(beneficiaryPhone: String, identity: UserIdentityConfig): Boolean {
    if (identity.ownPhoneNumbers.isEmpty()) return false
    val target = TextNormalizer.normalizePhoneLast9(beneficiaryPhone) ?: return false
    return identity.ownPhoneNumbers.none { own ->
      TextNormalizer.normalizePhoneLast9(own) == target
    }
  }

  private fun isOwnName(counterparty: String, identity: UserIdentityConfig): Boolean =
    identity.ownNameAliases.any { alias -> alias.equals(counterparty.trim(), ignoreCase = true) }

  companion object {
    private val addisZone: ZoneId = ZoneId.of("Africa/Addis_Ababa")
    private val dateTimeFormatter: DateTimeFormatter =
      DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss", Locale.US)

    private val receivedRegex =
      Regex(
        """You have received (?:ETB|Birr)\s*([^\s]+)\s+from\s+(.+?)\s*\(([^)]*)\)\s+on\s+(\d{2}/\d{2}/\d{4}\s+\d{2}:\d{2}:\d{2})""",
        RegexOption.IGNORE_CASE,
      )

    private val transferredRegex =
      Regex(
        """You have transferred (?:ETB|Birr)\s*([^\s]+)\s+to\s+(.+?)\s*\(([^)]*)\)\s+on\s+(\d{2}/\d{2}/\d{4}\s+\d{2}:\d{2}:\d{2})""",
        RegexOption.IGNORE_CASE,
      )

    private val packageRegex =
      Regex(
        """You have paid (?:ETB|Birr)\s*([^\s]+)\s+for package\s+(.+?)\s+purchase made for\s+([^\s]+)\s+on\s+(\d{2}/\d{2}/\d{4}\s+\d{2}:\d{2}:\d{2})""",
        RegexOption.IGNORE_CASE,
      )

    private val billPaymentRegex =
      Regex(
        """You have paid (?:ETB|Birr)\s*([^\s]+)\s+to\s+(.+?),\s*Bill reference number\s+([A-Za-z0-9\-_/]+)\s+on\s+(\d{2}/\d{2}/\d{4}\s+\d{2}:\d{2}:\d{2})""",
        RegexOption.IGNORE_CASE,
      )

    private val billPaymentNoRefRegex =
      Regex(
        """You have paid (?:ETB|Birr)\s*([^\s]+)\s+to\s+(.+?)\s+on\s+(\d{2}/\d{2}/\d{4}\s+\d{2}:\d{2}:\d{2})""",
        RegexOption.IGNORE_CASE,
      )

    private val depositOrWithdrawRegex =
      Regex(
        """You have (deposited|withdrawn)\s+(?:ETB|Birr)\s*([0-9,]+(?:\.\d+)?)(?:.*?on\s+(\d{2}/\d{2}/\d{4}\s+\d{2}:\d{2}:\d{2}))?""",
        RegexOption.IGNORE_CASE,
      )

    private val txNumberRegex =
      Regex("""transaction number is\s+([A-Z0-9]+)""", RegexOption.IGNORE_CASE)

    private val feeRegex =
      Regex("""service fee is\s+(?:ETB|Birr)\s*([\d,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

    private val vatRegex =
      Regex("""15%\s*VAT on the service fee is\s+(?:ETB|Birr)\s*([\d,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

    private val balanceRegex =
      Regex(
        """(?:current\s+E-Money\s+Account\s+balance|current\s+balance|telebirr\s+account\s+balance)\s+is\s+(?:ETB|Birr)\s*([\d,]+(?:\.\d+)?)""",
        RegexOption.IGNORE_CASE,
      )

    private val receiptUrlRegex =
      Regex("""https?://transactioninfo\.ethiotelecom\.et/receipt/[^\s]+""", RegexOption.IGNORE_CASE)
  }
}
