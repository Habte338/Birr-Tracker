package com.example.data.ai

import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.CategoryRule
import com.example.domain.model.Money
import com.example.domain.model.RuleMatchType
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionType
import java.math.BigDecimal

/**
 * Fast, deterministic Ethiopian EN + አማርኛ transaction text parser & rule matcher.
 * Runs instantaneously offline and acts both as an always-available smart fill helper and
 * as an automatic safety fallback when Gemini AI cloud requests time out or experience high load.
 */
object SmartTransactionTextParser {

  private val amountRegex =
    Regex("""(?:ETB|birr|ብር)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*(?:ETB|birr|ብር)?""", RegexOption.IGNORE_CASE)

  private val incomeKeywords =
    listOf(
      "received",
      "income",
      "salary",
      "freelance",
      "deposit",
      "credited",
      "refund",
      "earned",
      "got paid",
      "ተቀበልኩ",
      "ደሞዝ",
      "ገቢ",
      "ተላከልኝ",
    )

  private val expenseKeywords =
    listOf(
      "paid",
      "spent",
      "bought",
      "expense",
      "sent",
      "debited",
      "ከፈልኩ",
      "ወጪ",
      "ገዛሁ",
      "ላኩ",
    )

  private val englishPayeeRegex =
    Regex(
      """\b(?:at|to|from|for|with)\s+([A-Za-z][A-Za-z0-9'’.\- ]{1,32})""",
      RegexOption.IGNORE_CASE,
    )

  private val amharicForRegex = Regex("""(?:ለ|ከ)\s*([\p{IsEthiopic}A-Za-z0-9'’\-]{2,28})""")

  private val builtInCategoryHints: Map<String, List<String>> =
    mapOf(
      "Food" to listOf("food", "lunch", "dinner", "breakfast", "coffee", "tea", "tomoca", "kaldi", "restaurant", "cafe", "burger", "pizza", "injera", "ምሳ", "እራት", "ቁርስ", "ቡና", "ምግብ"),
      "Transport" to listOf("transport", "taxi", "ride", "feres", "yango", "bus", "fuel", "bajaj", "uber", "ትራንስፖርት", "ታክሲ", "ራይድ", "ባስ", "ነዳጅ"),
      "Utilities" to listOf("electric", "electricity", "eeu", "water", "sewerage", "utility", "wifi", "internet", "መብራት", "ውሃ"),
      "Airtime & Data" to listOf("airtime", "package", "data", "ethio telecom", "safaricom", "card", "topup", "ካርድ", "ፓኬጅ", "ኢንተርኔት"),
      "Rent" to listOf("rent", "house", "apartment", "ኪራይ", "ቤት ኪራይ"),
      "Health" to listOf("pharmacy", "clinic", "hospital", "medicine", "doctor", "gym", "fitness", "workout", "ጤና", "ፋርማሲ", "ጂም", "ሆስፒታል"),
      "Education" to listOf("school", "tuition", "course", "book", "uni", "college", "ትምህርት", "መጽሐፍ"),
      "Shopping" to listOf("shop", "mall", "clothes", "shoes", "market", "supermarket", "shoa", "ግዢ", "ሱቅ"),
      "Entertainment" to listOf("movie", "cinema", "game", "netflix", "dstv", "music", "ሲኒማ"),
      "Salary" to listOf("salary", "payroll", "freelance", "bonus", "wage", "ደሞዝ"),
      "Business" to listOf("business", "client", "invoice", "supply", "ንግድ"),
      "Gifts" to listOf("gift", "wedding", "edir", "equb", "donation", "tithe", "ስጦታ", "እቁብ", "እድር"),
      "Savings" to listOf("saving", "savings", "equb", "deposit", "ቁጠባ"),
    )

  fun parseText(
    rawText: String,
    categories: List<Category>,
    accounts: List<Account>,
    rules: List<CategoryRule> = emptyList(),
  ): Result<VoiceParsedDraft> {
    val clean = rawText.trim()
    if (clean.isEmpty()) {
      return Result.failure(IllegalArgumentException("Enter a description and ETB amount first."))
    }

    val amount = extractAmount(clean)
      ?: return Result.failure(
        IllegalArgumentException("Include a positive ETB amount (for example \"350 birr at Tomoca\" or \"500 ለጂም\").")
      )

    val hasAmharic = clean.any { Character.UnicodeBlock.of(it) == Character.UnicodeBlock.ETHIOPIC }
    val hasLatin = clean.any { it in 'a'..'z' || it in 'A'..'Z' }
    val detectedLanguage =
      when {
        hasAmharic && hasLatin -> "Mixed (EN/አማ)"
        hasAmharic -> "Amharic"
        else -> "English"
      }

    val lower = clean.lowercase()
    val txType =
      when {
        incomeKeywords.any { lower.contains(it) } && !expenseKeywords.any { lower.contains(it) } ->
          TransactionType.INCOME
        else -> TransactionType.EXPENSE
      }

    val accountHint = detectAccountHint(lower)
    val matchedAccount = VoiceDraftJsonParser.resolveAccount(accountHint, accounts)

    val counterparty = extractCounterparty(clean, accountHint)
    val matchedCategory =
      matchCategory(
        fullText = clean,
        counterparty = counterparty,
        txType = txType,
        categories = categories,
        rules = rules,
      )

    return Result.success(
      VoiceParsedDraft(
        transcript = clean,
        detectedLanguage = detectedLanguage,
        amount = Money.normalizeScale(amount),
        transactionType = txType,
        counterpartyOrMerchant = counterparty,
        matchedCategoryId = matchedCategory?.id,
        matchedCategoryName = matchedCategory?.name ?: "Other",
        matchedAccountId = matchedAccount?.id,
        accountHint = accountHint,
        notes = clean,
        confidenceLabel = "OFFLINE_SMART",
      )
    )
  }

  fun suggestCategoryHeuristic(
    tx: Transaction,
    categories: List<Category>,
    rules: List<CategoryRule> = emptyList(),
  ): AiCategorySuggestion {
    val combined =
      listOfNotNull(
          tx.counterpartyName,
          tx.billerName,
          tx.packageName,
          tx.notes,
        )
        .joinToString(" ")
    val matched =
      matchCategory(
        fullText = combined,
        counterparty = tx.counterpartyName ?: tx.billerName,
        txType = tx.type,
        categories = categories,
        rules = rules,
      )
    val catName = matched?.name ?: "Other"
    val rationale =
      if (tx.counterpartyName != null && matched != null) {
        "Matched \"${tx.counterpartyName}\" locally to $catName."
      } else {
        "Fast offline match based on transaction details."
      }
    return AiCategorySuggestion(
      categoryName = catName,
      confidenceLabel = if (matched != null && catName != "Other") "MEDIUM" else "LOW",
      rationale = rationale,
    )
  }

  private fun extractAmount(text: String): BigDecimal? {
    val matches =
      amountRegex.findAll(text).mapNotNull { match ->
        Money.parseEtb(match.groupValues[1])?.takeIf { it > BigDecimal.ZERO }
      }.toList()
    return matches.firstOrNull()
  }

  private fun detectAccountHint(lower: String): String? =
    when {
      lower.contains("telebirr") || lower.contains("tele birr") || lower.contains("ቴሌብር") || lower.contains("127") -> "Telebirr"
      lower.contains("cbe") || lower.contains("commercial bank") || lower.contains("ንግድ ባንክ") -> "CBE"
      lower.contains("boa") || lower.contains("abyssinia") || lower.contains("አቢሲኒያ") -> "BOA"
      lower.contains("cash") || lower.contains("wallet") || lower.contains("ጥሬ") -> "Cash Wallet"
      else -> null
    }

  private fun extractCounterparty(clean: String, accountHint: String?): String? {
    val ignoredWords =
      setOf(
        "birr",
        "etb",
        "br",
        "telebirr",
        "cbe",
        "boa",
        "cash",
        "wallet",
        "lunch",
        "dinner",
        "coffee",
        "transport",
        "salary",
        "freelance",
        "income",
        "expense",
        "gym",
        "ብር",
        "ቴሌብር",
      )

    for (match in englishPayeeRegex.findAll(clean)) {
      val candidate =
        match.groupValues[1]
          .split(Regex("""\b(?:from|into|on|via|for|with|birr|etb)\b""", RegexOption.IGNORE_CASE))
          .firstOrNull()
          ?.trim()
          .orEmpty()
      if (candidate.isNotBlank() &&
        !ignoredWords.contains(candidate.lowercase()) &&
        (accountHint == null || !candidate.equals(accountHint, ignoreCase = true))
      ) {
        return candidate
      }
    }

    for (match in amharicForRegex.findAll(clean)) {
      val candidate = match.groupValues[1].trim()
      if (candidate.length >= 2 && !ignoredWords.contains(candidate.lowercase())) {
        return candidate
      }
    }

    return null
  }

  private fun matchCategory(
    fullText: String,
    counterparty: String?,
    txType: TransactionType,
    categories: List<Category>,
    rules: List<CategoryRule>,
  ): Category? {
    val selectable = categories.filter { !it.isInternalTransfer }.ifEmpty { categories }
    val categoriesById = selectable.associateBy { it.id }

    // 1. Check user-defined & seeded CategoryRules first (so "Abeba -> Gym" always wins!)
    val sortedRules = rules.filter { it.isEnabled }.sortedWith(compareBy({ it.priority }, { it.id }))
    for (rule in sortedRules) {
      val pattern = rule.pattern.trim()
      if (pattern.isEmpty()) continue
      val hit =
        when (rule.matchType) {
          RuleMatchType.COUNTERPARTY_EXACT ->
            (!counterparty.isNullOrBlank() && counterparty.equals(pattern, ignoreCase = true)) ||
              Regex("""\b${Regex.escape(pattern)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(fullText)
          RuleMatchType.BILLER,
          RuleMatchType.KEYWORD -> fullText.contains(pattern, ignoreCase = true)
          RuleMatchType.SENDER -> false
        }
      if (hit && categoriesById.containsKey(rule.categoryId)) {
        return categoriesById[rule.categoryId]
      }
    }

    // 2. Direct category name mention in the text (handles custom categories like "Gym")
    selectable
      .sortedByDescending { it.name.length }
      .firstOrNull { cat ->
        fullText.contains(cat.name, ignoreCase = true)
      }
      ?.let { return it }

    // 3. Built-in EN + Amharic keyword heuristics
    val lower = fullText.lowercase()
    for ((catName, keywords) in builtInCategoryHints) {
      if (keywords.any { lower.contains(it) }) {
        selectable.firstOrNull { it.name.equals(catName, ignoreCase = true) }?.let { return it }
      }
    }

    if (txType == TransactionType.INCOME) {
      selectable.firstOrNull { it.name.equals("Salary", ignoreCase = true) }?.let { return it }
    }
    return selectable.firstOrNull { it.name.equals("Other", ignoreCase = true) }
      ?: selectable.firstOrNull()
  }
}
