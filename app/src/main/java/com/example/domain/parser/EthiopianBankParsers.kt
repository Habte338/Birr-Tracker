package com.example.domain.parser

import com.example.domain.model.Money
import com.example.domain.model.ParseConfidence
import com.example.domain.model.SenderType
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import com.example.domain.model.UserIdentityConfig
import java.math.BigDecimal
import java.util.Locale

data class BankParserProfile(
  val id: String,
  val senderKey: String,
  val displayName: String,
  val parserVersion: Int,
  val senderMarkers: List<String>,
  val bodyMarkers: List<String>,
  val isTemplateConfirmed: Boolean,
)

/**
 * Dedicated multi-bank parser for Ethiopian banks and wallets beyond Telebirr/BOA/CBE:
 * Awash Bank / AwashBirr, Dashen Bank / Amole, Zemen Bank, Nib Bank, Hibret Bank, and M-Pesa Ethiopia.
 *
 * NOTE: Live production SMS wording varies across bank gateway updates and several regional bank
 * formats here use unconfirmed heuristic templates. Any parse missing both a reference and balance
 * (or ambiguous direction) is flagged as [ParseConfidence.LOW] so it enters the Review Queue instead
 * of silently affecting totals.
 */
class EthiopianBankAdapterParser : TransactionParser {

  override val senderType: SenderType = SenderType.CUSTOM
  override val parserVersion: Int = 1

  override fun canHandle(
    sender: String,
    normalizedBody: String,
    configuredSenders: Set<String>,
  ): Boolean {
    if (TextNormalizer.isOtpOrPromo(normalizedBody)) return false
    val profile = matchProfile(sender, normalizedBody) ?: return false
    val hasAmount = amountWithCurrencyRegex.containsMatchIn(normalizedBody)
    val hasVerb = txVerbRegex.containsMatchIn(normalizedBody)
    return hasAmount && (hasVerb || profile.id == "mpesa")
  }

  override fun parse(
    sender: String,
    rawBody: String,
    smsTimestampMillis: Long,
    userIdentity: UserIdentityConfig,
  ): ParseResult {
    val normalized = TextNormalizer.normalize(rawBody)
    if (normalized.isBlank()) return ParseResult.Unparsed("Empty bank SMS")
    if (TextNormalizer.isOtpOrPromo(normalized)) {
      return ParseResult.Ignored("OTP or promotional bank SMS")
    }

    val profile = matchProfile(sender, normalized)
      ?: return ParseResult.Unparsed("No Ethiopian bank adapter matched sender $sender")

    val suggestedOwnName = TextNormalizer.extractGreetingName(normalized)
    val receiptUrl = receiptUrlRegex.find(normalized)?.value?.trimEnd('.', ',', ';')
    val referenceId =
      mpesaRefRegex.find(normalized)?.groupValues?.getOrNull(1)?.trim()
        ?: refRegex.find(normalized)?.groupValues?.getOrNull(1)?.trim()
        ?: receiptUrl?.substringAfterLast('/')?.substringBefore('?')?.takeIf { it.isNotBlank() }

    val accountMasked =
      maskedAccountRegex.find(normalized)?.groupValues?.getOrNull(1)?.trim()
        ?: if (profile.id == "mpesa") "M-Pesa" else null

    val balanceAfter =
      balanceRegex.find(normalized)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) }
    val fee = feeRegex.find(normalized)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) } ?: Money.ZERO
    val vat = vatRegex.find(normalized)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) } ?: Money.ZERO
    val totalMsg = totalRegex.find(normalized)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) }

    val txAmount = extractPrimaryAmount(normalized)
      ?: return ParseResult.Unparsed("Missing ETB/Birr amount in ${profile.displayName} message")

    val verb = txVerbRegex.find(normalized)?.value?.lowercase(Locale.US).orEmpty()
    val isCredit =
      verb in setOf("credited", "received", "deposited", "credit", "confirmed_in") ||
        normalized.contains("you have received", ignoreCase = true) ||
        normalized.contains("was credited", ignoreCase = true) ||
        normalized.contains("has been credited", ignoreCase = true)

    val isDebit =
      verb in setOf("debited", "transferred", "withdrawn", "paid", "sent", "debit", "bought") ||
        normalized.contains("was debited", ignoreCase = true) ||
        normalized.contains("has been debited", ignoreCase = true)

    val counterparty = extractCounterparty(normalized, isCredit)
    val isSelf =
      counterparty != null &&
        userIdentity.ownNameAliases.any { it.equals(counterparty, ignoreCase = true) }

    val type =
      when {
        isSelf -> TransactionType.OWN_ACCOUNT_TRANSFER
        isCredit && !isDebit -> TransactionType.INCOME
        verb in setOf("transferred", "sent") -> TransactionType.TRANSFER_OUT
        else -> TransactionType.EXPENSE
      }

    val subtype =
      when {
        normalized.contains("airtime", ignoreCase = true) ||
          normalized.contains("bundle", ignoreCase = true) ||
          normalized.contains("package", ignoreCase = true) -> TransactionSubtype.PACKAGE_PURCHASE
        normalized.contains("bill", ignoreCase = true) ||
          normalized.contains("utility", ignoreCase = true) -> TransactionSubtype.BILL_PAYMENT
        counterparty != null && verb in setOf("transferred", "sent", "received") ->
          TransactionSubtype.P2P_TRANSFER
        normalized.contains("merchant", ignoreCase = true) ||
          normalized.contains("till", ignoreCase = true) ||
          normalized.contains("pos", ignoreCase = true) -> TransactionSubtype.MERCHANT
        else -> TransactionSubtype.OTHER
      }

    // Confidence rubric: unconfirmed live bank templates require both reference and balance or unambiguous verb+balance
    val ambiguousDirection = isCredit == isDebit
    val confidence =
      when {
        ambiguousDirection -> ParseConfidence.LOW
        referenceId == null && balanceAfter == null -> ParseConfidence.LOW
        !profile.isTemplateConfirmed && (referenceId == null || balanceAfter == null) -> ParseConfidence.LOW
        referenceId != null && balanceAfter != null -> ParseConfidence.HIGH
        else -> ParseConfidence.MEDIUM
      }

    val totalDebited =
      if (type == TransactionType.INCOME) txAmount else (totalMsg ?: (txAmount + fee + vat))

    val displayName =
      if (accountMasked != null && accountMasked != profile.displayName) {
        "${profile.displayName} $accountMasked"
      } else {
        profile.displayName
      }

    val parseNotes =
      buildString {
        append("${profile.displayName} parser v${profile.parserVersion}")
        if (!profile.isTemplateConfirmed) {
          append(" · Unconfirmed live template heuristic; verify details before finalizing.")
        }
        if (ambiguousDirection) {
          append(" · Direction unclear; flagged for review.")
        }
      }

    return ParseResult.Success(
      ParsedTransactionDraft(
        senderType = SenderType.CUSTOM,
        senderKey = profile.senderKey,
        defaultAccountDisplayName = displayName,
        amount = txAmount,
        fee = if (type == TransactionType.INCOME) Money.ZERO else fee,
        vatOnFee = if (type == TransactionType.INCOME) Money.ZERO else vat,
        totalDebited = totalDebited,
        type = type,
        subtype = subtype,
        balanceAfter = balanceAfter,
        counterpartyName = counterparty,
        accountMasked = accountMasked?.takeIf { it != "M-Pesa" },
        referenceId = referenceId,
        timestamp = smsTimestampMillis,
        receiptUrl = receiptUrl,
        rawSender = sender,
        parseConfidence = confidence,
        parserVersion = profile.parserVersion,
        parseNotes = parseNotes,
        needsReview = confidence != ParseConfidence.HIGH || type != TransactionType.INCOME,
        isExplicitInternalTransfer = isSelf,
        suggestedOwnName = suggestedOwnName,
      )
    )
  }

  private fun matchProfile(sender: String, body: String): BankParserProfile? {
    val cleanSender = sender.trim().lowercase(Locale.US)
    val lowerBody = body.lowercase(Locale.US)
    return PROFILES.firstOrNull { profile ->
      profile.senderMarkers.any { marker ->
        cleanSender == marker || cleanSender.contains(marker)
      } ||
        profile.bodyMarkers.any { marker -> lowerBody.contains(marker) }
    }
  }

  private fun extractPrimaryAmount(normalized: String): BigDecimal? {
    val head =
      normalized
        .substringBefore("current balance", missingDelimiterValue = normalized)
        .substringBefore("Current Balance", missingDelimiterValue = normalized)
        .substringBefore("Available Balance", missingDelimiterValue = normalized)
        .substringBefore("available balance", missingDelimiterValue = normalized)
        .substringBefore("New M-Pesa balance", missingDelimiterValue = normalized)
        .substringBefore("new balance", missingDelimiterValue = normalized)
    return amountWithCurrencyRegex.find(head)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) }
      ?: amountWithCurrencyRegex.find(normalized)?.groupValues?.getOrNull(1)?.let { Money.parseEtb(it) }
  }

  private fun extractCounterparty(normalized: String, isCredit: Boolean): String? {
    parenNameRegex.find(normalized)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }?.let {
      return it
    }
    val candidates =
      if (isCredit) {
        listOfNotNull(
          fromRegex.find(normalized)?.groupValues?.getOrNull(1),
          creditedWithByRegex.find(normalized)?.groupValues?.getOrNull(1),
        )
      } else {
        listOfNotNull(
          toRegex.find(normalized)?.groupValues?.getOrNull(1),
          debitedWithTargetRegex.find(normalized)?.groupValues?.getOrNull(1),
        )
      }

    for (rawCandidate in candidates) {
      val cleaned =
        rawCandidate
          .replace(trailingPhoneRegex, "")
          .trim()
          .trimEnd('.', ',', ';')
      if (cleaned.length in 2..48 &&
        !cleaned.startsWith("account", ignoreCase = true) &&
        !cleaned.startsWith("your account", ignoreCase = true) &&
        !cleaned.startsWith("ETB", ignoreCase = true) &&
        !cleaned.startsWith("Birr", ignoreCase = true)
      ) {
        return cleaned
      }
    }
    return null
  }

  companion object {
    val PROFILES: List<BankParserProfile> =
      listOf(
        BankParserProfile(
          id = "mpesa",
          senderKey = "MPESA",
          displayName = "M-Pesa Ethiopia",
          parserVersion = 1,
          senderMarkers = listOf("mpesa", "m-pesa", "safaricom"),
          bodyMarkers = listOf("m-pesa", "mpesa", "safaricom ethiopia", "m-pesa balance"),
          isTemplateConfirmed = false,
        ),
        BankParserProfile(
          id = "awash",
          senderKey = "AWASH",
          displayName = "Awash Bank",
          parserVersion = 1,
          senderMarkers = listOf("awash", "awashbirr", "awash bank"),
          bodyMarkers = listOf("awash bank", "awashbirr"),
          isTemplateConfirmed = false,
        ),
        BankParserProfile(
          id = "dashen",
          senderKey = "DASHEN",
          displayName = "Dashen Bank",
          parserVersion = 1,
          senderMarkers = listOf("dashen", "dashenbank", "amole"),
          bodyMarkers = listOf("dashen bank", "amole"),
          isTemplateConfirmed = false,
        ),
        BankParserProfile(
          id = "zemen",
          senderKey = "ZEMEN",
          displayName = "Zemen Bank",
          parserVersion = 1,
          senderMarkers = listOf("zemen", "zemenbank"),
          bodyMarkers = listOf("zemen bank"),
          isTemplateConfirmed = false,
        ),
        BankParserProfile(
          id = "nib",
          senderKey = "NIB",
          displayName = "Nib Bank",
          parserVersion = 1,
          senderMarkers = listOf("nib", "nib bank", "nibbank"),
          bodyMarkers = listOf("nib international bank", "nib bank"),
          isTemplateConfirmed = false,
        ),
        BankParserProfile(
          id = "hibret",
          senderKey = "HIBRET",
          displayName = "Hibret Bank",
          parserVersion = 1,
          senderMarkers = listOf("hibret", "hibretbank", "united bank"),
          bodyMarkers = listOf("hibret bank", "united bank"),
          isTemplateConfirmed = false,
        ),
      )

    private val amountWithCurrencyRegex =
      Regex("""(?:ETB|Birr)\s*([0-9,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

    private val txVerbRegex =
      Regex(
        """\b(credited|debited|transferred|received|withdrawn|deposited|paid|sent|bought|credit|debit)\b""",
        RegexOption.IGNORE_CASE,
      )

    private val maskedAccountRegex =
      Regex("""(?:account\s+(?:no\.?\s*)?)?([A-Za-z0-9]*\d[*X#]+\d[A-Za-z0-9*]*)""", RegexOption.IGNORE_CASE)

    private val balanceRegex =
      Regex(
        """(?:new\s+m-pesa|current|available|new|ledger|account)?\s*balance(?:\s+is|:)?\s*(?:ETB|Birr)\s*([0-9,]+(?:\.\d+)?)""",
        RegexOption.IGNORE_CASE,
      )

    private val feeRegex =
      Regex("""(?:transaction|service)?\s*(?:charge|fee|cost)\s*(?:of|was|is|:)?\s*(?:ETB|Birr)\s*([0-9,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

    private val vatRegex =
      Regex("""VAT[^0-9]{0,12}(?:ETB|Birr)?\s*([0-9,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

    private val totalRegex =
      Regex("""total\s*(?:of|is|:)?\s*(?:ETB|Birr)\s*([0-9,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

    private val receiptUrlRegex = Regex("""https?://[^\s]+""", RegexOption.IGNORE_CASE)

    private val mpesaRefRegex =
      Regex("""^([A-Z0-9]{8,12})\s+Confirmed\b""", RegexOption.IGNORE_CASE)

    private val refRegex =
      Regex(
        """\b(?:Ref(?:erence)?|Txn|Transaction)\s*(?:No\.?|ID|Number|Code)?[:#\s]+([A-Z0-9-]{5,})\b""",
        RegexOption.IGNORE_CASE,
      )

    private val parenNameRegex = Regex("""\(([A-Za-z][A-Za-z .'-]{2,45})\)""")

    private val fromRegex =
      Regex(
        """\b(?:received\s+from|credited\s+by|from)\s+([A-Za-z][A-Za-z0-9 .,'&-]{2,45})(?=\s+(?:on|with|to|for|at|ETB|Birr|Ref|Txn|\.)|$)""",
        RegexOption.IGNORE_CASE,
      )

    private val creditedWithByRegex =
      Regex(
        """\bcredited\s+(?:with\s+)?(?:ETB|Birr)\s*[0-9,]+(?:\.\d+)?\s+(?:by|from)\s+([A-Za-z][A-Za-z0-9 .,'&-]{2,45})(?=\s+(?:on|with|to|for|at|ETB|Birr|Ref|Txn|\.)|$)""",
        RegexOption.IGNORE_CASE,
      )

    private val toRegex =
      Regex(
        """\b(?:sent\s+to|transferred\s+to|paid\s+to|debited\s+(?:for|to))\s+([A-Za-z][A-Za-z0-9 .,'&-]{2,45})(?=\s+(?:on|with|for|at|ETB|Birr|from|Ref|Txn|\.)|$)""",
        RegexOption.IGNORE_CASE,
      )

    private val debitedWithTargetRegex =
      Regex(
        """\b(?:debited|paid|transferred|sent|withdrawn)\s+(?:with\s+)?(?:ETB|Birr)\s*[0-9,]+(?:\.\d+)?\s+(?:to|for|at)\s+([A-Za-z][A-Za-z0-9 .,'&-]{2,45})(?=\s+(?:on|with|for|at|ETB|Birr|from|Ref|Txn|\.)|$)""",
        RegexOption.IGNORE_CASE,
      )

    private val trailingPhoneRegex = Regex("""\s+(?:\+?251|0)\d{8,10}$""")
  }
}
