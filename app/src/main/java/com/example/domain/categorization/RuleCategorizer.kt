package com.example.domain.categorization

import com.example.domain.model.Category
import com.example.domain.model.CategoryRule
import com.example.domain.model.RuleMatchType
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import com.example.domain.parser.ParsedTransactionDraft
import javax.inject.Inject
import javax.inject.Singleton

data class CategorizationOutcome(
  val categoryId: Long?,
  val isInternalTransfer: Boolean,
  val needsReview: Boolean,
)

@Singleton
class RuleCategorizer @Inject constructor() {

  fun categorize(
    draft: ParsedTransactionDraft,
    normalizedBody: String,
    categories: List<Category>,
    rules: List<CategoryRule>,
  ): CategorizationOutcome {
    val categoriesById = categories.associateBy { it.id }
    val internalCategory = categories.firstOrNull { it.isInternalTransfer }

    if (draft.isExplicitInternalTransfer || draft.type == TransactionType.OWN_ACCOUNT_TRANSFER) {
      return CategorizationOutcome(
        categoryId = internalCategory?.id,
        isInternalTransfer = true,
        needsReview = false,
      )
    }

    val enabledRules = rules.filter { it.isEnabled }.sortedWith(compareBy({ it.priority }, { it.id }))
    val haystack =
      listOfNotNull(
          draft.billerName,
          draft.packageName,
          draft.counterpartyName,
          normalizedBody,
        )
        .joinToString(" ")

    for (rule in enabledRules) {
      val matched =
        when (rule.matchType) {
          RuleMatchType.COUNTERPARTY_EXACT ->
            !draft.counterpartyName.isNullOrBlank() &&
              draft.counterpartyName.equals(rule.pattern, ignoreCase = true)
          RuleMatchType.BILLER ->
            !draft.billerName.isNullOrBlank() &&
              draft.billerName.contains(rule.pattern, ignoreCase = true)
          RuleMatchType.SENDER ->
            draft.rawSender.contains(rule.pattern, ignoreCase = true)
          RuleMatchType.KEYWORD ->
            haystack.contains(rule.pattern, ignoreCase = true)
        }

      if (matched) {
        val cat = categoriesById[rule.categoryId]
        if (cat != null) {
          val isInternal = cat.isInternalTransfer
          // Rule 13: if package is for someone else, let user confirm/choose category
          val promptUser = draft.isForSomeoneElse && !rule.isUserLearned
          return CategorizationOutcome(
            categoryId = cat.id,
            isInternalTransfer = isInternal,
            needsReview = draft.needsReview || promptUser,
          )
        }
      }
    }

    val needsCategoryPrompt =
      draft.needsReview ||
        draft.counterpartyName.isNullOrBlank() ||
        (draft.subtype == TransactionSubtype.P2P_TRANSFER && draft.type == TransactionType.TRANSFER_OUT) ||
        draft.isForSomeoneElse

    return CategorizationOutcome(
      categoryId = null,
      isInternalTransfer = false,
      needsReview = needsCategoryPrompt,
    )
  }

  fun categorizeExistingTransaction(
    tx: com.example.domain.model.Transaction,
    categories: List<Category>,
    rules: List<CategoryRule>,
  ): Long? {
    if (tx.type == TransactionType.OWN_ACCOUNT_TRANSFER) {
      return categories.firstOrNull { it.isInternalTransfer }?.id
    }
    val categoriesById = categories.associateBy { it.id }
    val enabledRules = rules.filter { it.isEnabled }.sortedWith(compareBy({ it.priority }, { it.id }))
    val haystack =
      listOfNotNull(tx.billerName, tx.packageName, tx.counterpartyName, tx.notes)
        .joinToString(" ")

    for (rule in enabledRules) {
      val matched =
        when (rule.matchType) {
          RuleMatchType.COUNTERPARTY_EXACT ->
            !tx.counterpartyName.isNullOrBlank() &&
              tx.counterpartyName.equals(rule.pattern, ignoreCase = true)
          RuleMatchType.BILLER ->
            !tx.billerName.isNullOrBlank() &&
              tx.billerName.contains(rule.pattern, ignoreCase = true)
          RuleMatchType.SENDER ->
            tx.rawSender.contains(rule.pattern, ignoreCase = true)
          RuleMatchType.KEYWORD ->
            haystack.contains(rule.pattern, ignoreCase = true)
        }
      if (matched && categoriesById.containsKey(rule.categoryId)) {
        return rule.categoryId
      }
    }
    return null
  }
}
