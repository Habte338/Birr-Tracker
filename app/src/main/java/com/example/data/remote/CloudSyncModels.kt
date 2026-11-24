package com.example.data.remote

import androidx.annotation.Keep
import com.example.domain.model.Account
import com.example.domain.model.Transaction
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudAccount(
  @DocumentId val id: String = "",
  val userId: String = "",
  val accountKey: String = "",
  val senderType: String = "",
  val maskedNumber: String? = null,
  val displayName: String = "",
  val currentBalance: String? = null,
  val currency: String = "ETB",
  val balanceDiscrepancy: Boolean = false,
  val archived: Boolean = false,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  @Suppress("UNCHECKED_CAST")
  fun toCreateMap(): Map<String, Any> =
    mapOf(
        "userId" to userId,
        "accountKey" to accountKey.take(80),
        "senderType" to senderType,
        "maskedNumber" to maskedNumber?.take(40),
        "displayName" to displayName.take(60),
        "currentBalance" to currentBalance?.take(30),
        "currency" to currency.take(8),
        "balanceDiscrepancy" to balanceDiscrepancy,
        "archived" to archived,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      .filterValues { it != null } as Map<String, Any>

  @Suppress("UNCHECKED_CAST")
  fun toUpdateMap(): Map<String, Any?> =
    mapOf(
      "displayName" to displayName.take(60),
      "currentBalance" to currentBalance?.take(30),
      "balanceDiscrepancy" to balanceDiscrepancy,
      "archived" to archived,
      "updatedAt" to FieldValue.serverTimestamp(),
    ).let { raw ->
      if (currentBalance == null) raw.filterKeys { it != "currentBalance" } else raw
    }

  companion object {
    fun fromDomain(userId: String, account: Account): CloudAccount =
      CloudAccount(
        id = sanitizeFirestoreDocId(account.accountKey),
        userId = userId,
        accountKey = account.accountKey,
        senderType = account.senderType.name,
        maskedNumber = account.maskedNumber,
        displayName = account.displayName,
        currentBalance = account.currentBalance?.toPlainString(),
        currency = account.currency,
        balanceDiscrepancy = account.hasBalanceDiscrepancy,
        archived = account.isArchived,
      )
  }
}

@Keep
@IgnoreExtraProperties
data class CloudTransaction(
  @DocumentId val id: String = "",
  val userId: String = "",
  val accountKey: String = "",
  val categoryName: String? = null,
  val amount: String = "0.00",
  val fee: String = "0.00",
  val vatOnFee: String = "0.00",
  val otherCharges: String = "0.00",
  val totalDebited: String = "0.00",
  val currency: String = "ETB",
  val type: String = "EXPENSE",
  val subtype: String = "OTHER",
  val source: String = "SMS",
  val balanceAfter: String? = null,
  val counterpartyName: String? = null,
  val referenceId: String? = null,
  val dedupeHash: String = "",
  val occurredAtMillis: Long = 0L,
  val rawSender: String = "",
  val parseConfidence: String = "HIGH",
  val needsReview: Boolean = false,
  val excludedFromTotals: Boolean = false,
  val forSomeoneElse: Boolean = false,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  @Suppress("UNCHECKED_CAST")
  fun toCreateMap(): Map<String, Any> =
    mapOf(
        "userId" to userId,
        "accountKey" to accountKey.take(80),
        "categoryName" to categoryName?.take(60),
        "amount" to amount.take(30),
        "fee" to fee.take(30),
        "vatOnFee" to vatOnFee.take(30),
        "otherCharges" to otherCharges.take(30),
        "totalDebited" to totalDebited.take(30),
        "currency" to currency.take(8),
        "type" to type,
        "subtype" to subtype,
        "source" to source,
        "balanceAfter" to balanceAfter?.take(30),
        "counterpartyName" to counterpartyName?.take(120),
        "referenceId" to referenceId?.take(80),
        "dedupeHash" to dedupeHash.take(128),
        "occurredAtMillis" to occurredAtMillis.coerceAtLeast(0L),
        "rawSender" to rawSender.ifBlank { "SMS" }.take(60),
        "parseConfidence" to parseConfidence,
        "needsReview" to needsReview,
        "excludedFromTotals" to excludedFromTotals,
        "forSomeoneElse" to forSomeoneElse,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      .filterValues { it != null } as Map<String, Any>

  fun toUpdateMap(): Map<String, Any?> {
    val base =
      mutableMapOf<String, Any?>(
        "type" to type,
        "needsReview" to needsReview,
        "excludedFromTotals" to excludedFromTotals,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
    if (!categoryName.isNullOrBlank()) {
      base["categoryName"] = categoryName.take(60)
    }
    return base
  }

  companion object {
    fun fromDomain(
      userId: String,
      accountKey: String,
      categoryName: String?,
      tx: Transaction,
    ): CloudTransaction =
      CloudTransaction(
        id = sanitizeFirestoreDocId(tx.dedupeHash),
        userId = userId,
        accountKey = accountKey,
        categoryName = categoryName,
        amount = tx.amount.toPlainString(),
        fee = tx.fee.toPlainString(),
        vatOnFee = tx.vatOnFee.toPlainString(),
        otherCharges = tx.otherCharges.toPlainString(),
        totalDebited = tx.totalDebited.toPlainString(),
        currency = tx.currency,
        type = tx.type.name,
        subtype = tx.subtype.name,
        source = tx.source.name,
        balanceAfter = tx.balanceAfter?.toPlainString(),
        counterpartyName = tx.counterpartyName,
        referenceId = tx.referenceId,
        dedupeHash = tx.dedupeHash,
        occurredAtMillis = tx.timestamp,
        rawSender = tx.rawSender,
        parseConfidence = tx.parseConfidence.name,
        needsReview = tx.needsReview,
        excludedFromTotals = tx.isExcludedFromTotals,
        forSomeoneElse = tx.isForSomeoneElse,
      )
  }
}

fun sanitizeFirestoreDocId(raw: String): String {
  val cleaned = raw.replace(Regex("""[^a-zA-Z0-9_\-:.]"""), "_").take(128)
  return cleaned.ifBlank { "doc_default" }
}
