package com.example.domain.categorization

import com.example.domain.model.Category
import com.example.domain.model.CategoryRule
import com.example.domain.model.Money
import com.example.domain.model.RuleMatchType
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionType
import java.math.BigDecimal

data class PersonCategorySummary(
  val displayName: String,
  val normalizedKey: String,
  val transactionCount: Int,
  val uncategorizedCount: Int,
  val totalExpense: BigDecimal,
  val totalIncome: BigDecimal,
  val matchedCategory: Category?,
  val matchedRule: CategoryRule?,
  val latestTimestamp: Long,
  val sampleTransactions: List<Transaction>,
)

object PeopleDirectoryCalculator {

  fun buildDirectory(
    transactions: List<Transaction>,
    categories: List<Category>,
    rules: List<CategoryRule>,
  ): List<PersonCategorySummary> {
    val categoriesById = categories.associateBy { it.id }

    val groupedByPerson = linkedMapOf<String, MutableList<Transaction>>()
    val canonicalDisplay = linkedMapOf<String, String>()

    for (tx in transactions) {
      if (tx.type == TransactionType.OWN_ACCOUNT_TRANSFER || tx.isExcludedFromTotals) continue
      val rawName =
        tx.counterpartyName?.trim()?.takeIf { it.isNotEmpty() }
          ?: tx.billerName?.trim()?.takeIf { it.isNotEmpty() }
          ?: continue
      val key = rawName.lowercase()
      canonicalDisplay.putIfAbsent(key, rawName)
      groupedByPerson.getOrPut(key) { mutableListOf() }.add(tx)
    }

    // Include explicit user-learned person/biller rules even if no transactions exist yet
    val userPersonRules =
      rules.filter {
        it.isUserLearned &&
          (it.matchType == RuleMatchType.COUNTERPARTY_EXACT ||
            it.matchType == RuleMatchType.BILLER ||
            it.matchType == RuleMatchType.KEYWORD)
      }
    for (rule in userPersonRules) {
      val key = rule.pattern.trim().lowercase()
      if (key.isNotEmpty()) {
        canonicalDisplay.putIfAbsent(key, rule.pattern.trim())
        groupedByPerson.putIfAbsent(key, mutableListOf())
      }
    }

    val sortedRules =
      rules.filter { it.isEnabled }.sortedWith(compareBy({ it.priority }, { it.id }))

    return groupedByPerson
      .map { (key, personTxs) ->
        val displayName = canonicalDisplay[key] ?: key
        var totalExp = Money.ZERO
        var totalInc = Money.ZERO
        var uncategorized = 0
        for (tx in personTxs) {
          if (tx.categoryId == null) uncategorized++
          when (tx.type) {
            TransactionType.INCOME,
            TransactionType.TRANSFER_IN -> totalInc += tx.amount
            TransactionType.EXPENSE,
            TransactionType.TRANSFER_OUT -> totalExp += tx.totalDebited
            TransactionType.OWN_ACCOUNT_TRANSFER -> Unit
          }
        }

        val directRule =
          sortedRules.firstOrNull { rule ->
            rule.pattern.trim().equals(displayName, ignoreCase = true) ||
              (rule.matchType == RuleMatchType.KEYWORD &&
                displayName.contains(rule.pattern.trim(), ignoreCase = true))
          }

        val effectiveCategory =
          directRule?.categoryId?.let { categoriesById[it] }
            ?: personTxs
              .mapNotNull { it.categoryId }
              .groupingBy { it }
              .eachCount()
              .maxByOrNull { it.value }
              ?.key
              ?.let { categoriesById[it] }

        PersonCategorySummary(
          displayName = displayName,
          normalizedKey = key,
          transactionCount = personTxs.size,
          uncategorizedCount = uncategorized,
          totalExpense = Money.normalizeScale(totalExp),
          totalIncome = Money.normalizeScale(totalInc),
          matchedCategory = effectiveCategory,
          matchedRule = directRule,
          latestTimestamp = personTxs.maxOfOrNull { it.timestamp } ?: 0L,
          sampleTransactions = personTxs.sortedByDescending { it.timestamp }.take(5),
        )
      }
      .sortedWith(
        compareByDescending<PersonCategorySummary> { it.uncategorizedCount > 0 }
          .thenByDescending { it.transactionCount }
          .thenByDescending { it.totalExpense + it.totalIncome }
          .thenBy { it.displayName.lowercase() }
      )
  }
}
