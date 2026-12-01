package com.example.domain.parser

import com.example.domain.model.Money
import com.example.domain.model.ParseConfidence
import com.example.domain.model.SenderType
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import com.example.domain.model.UserIdentityConfig
import java.math.BigDecimal
import java.util.Locale

/**
 * Fallback parser for Ethiopian banks and wallets beyond Telebirr/BOA/CBE (Awash, Dashen, Nib,
 * Zemen, CoopBank, Hibret, Enat, Berhan, Bunna, Oromia, Abay, Wegagen, Lion, CBE Birr, M-Pesa, etc.)
 * as well as unrecognized credit/debit SMS that clearly include an account, verb, and ETB/Birr amount.
 */
class GenericEthiopianBankParser : TransactionParser {

  override val senderType: SenderType = SenderType.CUSTOM

  override fun canHandle(
    sender: String,
    normalizedBody: String,
    configuredSenders: Set<String>,
  ): Boolean {
    val cleanSender = sender.trim()
    val lowerBody = normalizedBody.lowercase(Locale.US)
    val knownBankSender =
      KNOWN_BANK_MARKERS.any { marker ->
        cleanSender.contains(marker, ignoreCase = true) ||
          lowerBody.contains(marker.lowercase(Locale.US))
      }
    val hasBankAccountPattern = maskedAccountRegex.containsMatchIn(normalizedBody)
    val hasAmount = amountWithCurrencyRegex.containsMatchIn(normalizedBody)
    val hasTxVerb = txVerbRegex.containsMatchIn(normalizedBody)

    return hasAmount && hasTxVerb && (knownBankSender || hasBankAccountPattern)
  }

  override fun parse(
    sender: String,
    rawBody: String,
    smsTimestampMillis: Long,
    userIdentity: UserIdentityConfig,
  ): ParseResult {
    val normalized = TextNormalizer.normalize(rawBody)
    if (normalized.isBlank()) {
      return ParseResult.Unparsed("Empty bank SMS")
    }
    if (TextNormalizer.isOtpOrPromo(normalized)) {
      return ParseResult.Ignored("OTP or promotional bank SMS")
    }

    val bankIdentity = detectBankIdentity(sender, normalized)
    val suggestedOwnName = TextNormalizer.extractGreetingName(normalized)
    val receiptUrl = receiptUrlRegex.find(normalized)?.value?.trimEnd('.', ',', ';')
    val referenceId =
      receiptUrl
        ?.substringAfterLast('/')
        ?.substringBefore('&')
        ?.substringBefore('?')
        ?.takeIf { it.isNotBlank() }
        ?: refRegex.find(normalized)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }

    val accountMasked = maskedAccountRegex.find(normalized)?.groupValues?.getOrNull(1)?.trim()
    val balanceAfter =
      balanceRegex.find(normalized)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) }
    val fee = feeRegex.find(normalized)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) } ?: Money.ZERO
    val vat = vatRegex.find(normalized)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) } ?: Money.ZERO
    val totalFromMsg = totalRegex.find(normalized)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) }

    val txAmount = extractPrimaryTransactionAmount(normalized)
      ?: return ParseResult.Unparsed("Could not extract ETB transaction amount from $bankIdentity SMS")

    val verbMatch = txVerbRegex.find(normalized)?.value?.lowercase(Locale.US).orEmpty()
    val isCredit =
      verbMatch in setOf("credited", "received", "deposited", "credit") ||
        normalized.contains("has been credited", ignoreCase = true) ||
        normalized.contains("was credited", ignoreCase = true)

    val counterparty = extractCounterparty(normalized)
    val isSelf =
      counterparty != null &&
        userIdentity.ownNameAliases.any { it.equals(counterparty, ignoreCase = true) }

    val type =
      when {
        isSelf -> TransactionType.OWN_ACCOUNT_TRANSFER
        isCredit -> TransactionType.INCOME
        verbMatch.contains("transfer") || normalized.contains("transferred", ignoreCase = true) ->
          TransactionType.TRANSFER_OUT
        else -> TransactionType.EXPENSE
      }

    val totalDebited =
      if (isCredit) txAmount else (totalFromMsg ?: (txAmount + fee + vat))

    val displayName =
      if (accountMasked != null) "$bankIdentity $accountMasked" else bankIdentity

    val confidence =
      when {
        referenceId != null && balanceAfter != null -> ParseConfidence.MEDIUM
        referenceId != null || balanceAfter != null -> ParseConfidence.LOW
        else -> ParseConfidence.LOW
      }

    return ParseResult.Success(
      ParsedTransactionDraft(
        senderType = SenderType.CUSTOM,
        senderKey = bankIdentity.uppercase(Locale.US).replace(" ", "_"),
        defaultAccountDisplayName = displayName,
        amount = txAmount,
        fee = if (isCredit) Money.ZERO else fee,
        vatOnFee = if (isCredit) Money.ZERO else vat,
        totalDebited = totalDebited,
        type = type,
        subtype = if (counterparty != null && verbMatch.contains("transfer")) TransactionSubtype.P2P_TRANSFER else TransactionSubtype.OTHER,
        balanceAfter = balanceAfter,
        counterpartyName = counterparty,
        accountMasked = accountMasked,
        referenceId = referenceId,
        timestamp = smsTimestampMillis,
        receiptUrl = receiptUrl,
        rawSender = sender,
        parseConfidence = confidence,
        parserVersion = parserVersion,
        parseNotes = "Generic Ethiopian bank parser v$parserVersion",
        needsReview = confidence != ParseConfidence.HIGH || (!isCredit && !isSelf),
        isExplicitInternalTransfer = isSelf,
        suggestedOwnName = suggestedOwnName,
      )
    )
  }

  private fun extractPrimaryTransactionAmount(normalized: String): BigDecimal? {
    // Strip trailing balance / total / fee clauses before grabbing the main transaction amount.
    val head =
      normalized
        .substringBefore("current balance", missingDelimiterValue = normalized)
        .substringBefore("Current Balance", missingDelimiterValue = normalized)
        .substringBefore("Available Balance", missingDelimiterValue = normalized)
        .substringBefore("available balance", missingDelimiterValue = normalized)
    return amountWithCurrencyRegex.find(head)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) }
      ?: amountWithCurrencyRegex.find(normalized)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) }
  }

  private fun extractCounterparty(normalized: String): String? {
    parenNameRegex.find(normalized)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }?.let {
      return it
    }
    byFromToRegex.find(normalized)?.groupValues?.getOrNull(1)?.trim()?.trimEnd('.', ',')?.takeIf {
      it.length in 2..48 &&
        !it.startsWith("account", ignoreCase = true) &&
        !it.startsWith("ETB", ignoreCase = true) &&
        !it.startsWith("Birr", ignoreCase = true)
    }?.let { return it }
    return null
  }

  private fun detectBankIdentity(sender: String, body: String): String {
    val combined = "$sender $body".lowercase(Locale.US)
    BANK_DISPLAY_NAMES.forEach { (needle, label) ->
      if (combined.contains(needle)) return label
    }
    val cleanedSender = sender.trim().replace(Regex("""[^A-Za-z0-9 ]"""), "").trim()
    return cleanedSender.takeIf { it.isNotBlank() && it.length <= 20 } ?: "Bank Account"
  }

  companion object {
    private val KNOWN_BANK_MARKERS =
      listOf(
        "awash",
        "awashbirr",
        "dashen",
        "amole",
        "nib",
        "zemen",
        "coopbank",
        "coop",
        "hibret",
        "united bank",
        "enat",
        "berhan",
        "bunna",
        "oromia",
        "abay",
        "wegagen",
        "anbessa",
        "lion",
        "addis int",
        "tsehay",
        "hijra",
        "zamzam",
        "siinqee",
        "goh betoch",
        "cbebirr",
        "cbe birr",
        "mpesa",
        "m-pesa",
        "kacha",
      )

    private val BANK_DISPLAY_NAMES =
      listOf(
        "cbebirr" to "CBE Birr",
        "cbe birr" to "CBE Birr",
        "awashbirr" to "AwashBirr",
        "awash" to "Awash Bank",
        "dashen" to "Dashen Bank",
        "amole" to "Amole",
        "zemen" to "Zemen Bank",
        "nib" to "Nib Bank",
        "coopbank" to "CoopBank",
        "coop" to "CoopBank",
        "hibret" to "Hibret Bank",
        "enat" to "Enat Bank",
        "berhan" to "Berhan Bank",
        "bunna" to "Bunna Bank",
        "oromia" to "Oromia Bank",
        "abay" to "Abay Bank",
        "wegagen" to "Wegagen Bank",
        "anbessa" to "Lion Bank",
        "lion" to "Lion Bank",
        "hijra" to "Hijra Bank",
        "zamzam" to "ZamZam Bank",
        "siinqee" to "Siinqee Bank",
        "mpesa" to "M-Pesa",
        "m-pesa" to "M-Pesa",
        "kacha" to "Kacha",
      )

    private val amountWithCurrencyRegex =
      Regex("""(?:ETB|Birr)\s*([0-9,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

    private val txVerbRegex =
      Regex(
        """\b(credited|debited|transferred|received|withdrawn|deposited|paid|credit|debit)\b""",
        RegexOption.IGNORE_CASE,
      )

    private val maskedAccountRegex =
      Regex("""(?:account\s+(?:no\.?\s*)?)?([A-Za-z0-9]*\d[*X#]+\d[A-Za-z0-9*]*)""", RegexOption.IGNORE_CASE)

    private val balanceRegex =
      Regex(
        """(?:current|available|new|ledger|account)?\s*balance(?:\s+is|:)?\s*(?:ETB|Birr)\s*([0-9,]+(?:\.\d+)?)""",
        RegexOption.IGNORE_CASE,
      )

    private val feeRegex =
      Regex("""(?:service\s*)?(?:charge|fee)\s*(?:of|is|:)?\s*(?:ETB|Birr)\s*([0-9,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

    private val vatRegex =
      Regex("""VAT[^0-9]{0,12}(?:ETB|Birr)?\s*([0-9,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

    private val totalRegex =
      Regex("""total\s*(?:of|is|:)?\s*(?:ETB|Birr)\s*([0-9,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

    private val receiptUrlRegex =
      Regex("""https?://[^\s]+""", RegexOption.IGNORE_CASE)

    private val refRegex =
      Regex("""\b(?:Ref(?:erence)?|Txn|Transaction)\s*(?:No\.?|ID|Number)?[:#\s]+([A-Z0-9-]{6,})\b""", RegexOption.IGNORE_CASE)

    private val parenNameRegex =
      Regex("""\(([A-Za-z][A-Za-z .'-]{2,45})\)""")

    private val byFromToRegex =
      Regex(
        """\b(?:credited\s+by|received\s+from|transferred\s+to|paid\s+to|by)\s+([A-Za-z][A-Za-z0-9 .,'&-]{2,45})(?=\s+(?:with|on|for|at|ETB|Birr|from|to|\.)|$)""",
        RegexOption.IGNORE_CASE,
      )
  }
}
