package com.example.domain.categorization

import com.example.domain.model.CategoryRule
import com.example.domain.model.EqubGroup
import com.example.domain.model.LoanEntry
import com.example.domain.model.RuleMatchType
import com.example.domain.model.Transaction
import java.util.Locale

object NameSuggestionHelper {

  private val multiSpaceRegex = Regex("\\s+")

  fun normalize(raw: String): String =
    raw.trim().replace(multiSpaceRegex, " ")

  fun buildSavedNames(
    transactions: List<Transaction>,
    loans: List<LoanEntry>,
    equbGroups: List<EqubGroup>,
    rules: List<CategoryRule>,
  ): List<String> {
    val seen = LinkedHashMap<String, String>()

    fun addCandidate(raw: String?) {
      val clean = raw?.let(::normalize).orEmpty()
      if (clean.length < 2) return
      val key = clean.lowercase(Locale.US)
      if (!seen.containsKey(key)) {
        seen[key] = clean
      }
    }

    transactions.forEach { tx ->
      addCandidate(tx.counterpartyName)
      addCandidate(tx.billerName)
    }
    loans.forEach { loan ->
      addCandidate(loan.personName)
    }
    equbGroups.forEach { group ->
      addCandidate(group.name)
    }
    rules.forEach { rule ->
      if (
        rule.isEnabled &&
          (rule.matchType == RuleMatchType.COUNTERPARTY_EXACT ||
            rule.matchType == RuleMatchType.BILLER ||
            rule.isUserLearned)
      ) {
        addCandidate(rule.pattern)
      }
    }

    return seen.values.sortedBy { it.lowercase(Locale.US) }
  }

  fun filterSuggestions(
    savedNames: List<String>,
    query: String,
    limit: Int = 5,
  ): List<String> {
    val normalizedQuery = normalize(query).lowercase(Locale.US)
    if (normalizedQuery.isEmpty() || limit <= 0) return emptyList()

    val prefixMatches = mutableListOf<String>()
    val containsMatches = mutableListOf<String>()

    for (candidate in savedNames) {
      val normalizedCandidate = normalize(candidate).lowercase(Locale.US)
      if (normalizedCandidate.startsWith(normalizedQuery)) {
        prefixMatches += candidate
      } else if (normalizedCandidate.contains(normalizedQuery)) {
        containsMatches += candidate
      }
    }

    return (prefixMatches + containsMatches).take(limit)
  }
}
