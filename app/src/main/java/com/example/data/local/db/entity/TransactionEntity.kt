package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.Money
import com.example.domain.model.ParseConfidence
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionSource
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import java.math.BigDecimal

@Entity(
  tableName = "transactions",
  foreignKeys = [
    ForeignKey(
      entity = AccountEntity::class,
      parentColumns = ["id"],
      childColumns = ["accountId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = CategoryEntity::class,
      parentColumns = ["id"],
      childColumns = ["categoryId"],
      onDelete = ForeignKey.SET_NULL,
    ),
    ForeignKey(
      entity = RawSmsRecordEntity::class,
      parentColumns = ["id"],
      childColumns = ["rawSmsId"],
      onDelete = ForeignKey.SET_NULL,
    ),
  ],
  indices = [
    Index(value = ["dedupeHash"], unique = true),
    Index(value = ["referenceId"], unique = true),
    Index(value = ["accountId"]),
    Index(value = ["categoryId"]),
    Index(value = ["rawSmsId"]),
    Index(value = ["timestamp"]),
    Index(value = ["needsReview"]),
    Index(value = ["linkedTransferGroupId"]),
  ],
)
data class TransactionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val accountId: Long,
  val categoryId: Long? = null,
  val amount: BigDecimal,
  val fee: BigDecimal = Money.ZERO,
  val vatOnFee: BigDecimal = Money.ZERO,
  val otherCharges: BigDecimal = Money.ZERO,
  val totalDebited: BigDecimal,
  val currency: String = Money.DEFAULT_CURRENCY,
  val type: TransactionType,
  val subtype: TransactionSubtype,
  val source: TransactionSource = TransactionSource.SMS,
  val balanceAfter: BigDecimal? = null,
  val counterpartyName: String? = null,
  val counterpartyAccount: String? = null,
  val accountMasked: String? = null,
  val referenceId: String? = null,
  val dedupeHash: String,
  val timestamp: Long,
  val receiptUrl: String? = null,
  val packageName: String? = null,
  val beneficiaryPhone: String? = null,
  val isForSomeoneElse: Boolean = false,
  val billerName: String? = null,
  val billReference: String? = null,
  val rawSender: String,
  val parseConfidence: ParseConfidence = ParseConfidence.HIGH,
  val needsReview: Boolean = false,
  val isExcludedFromTotals: Boolean = false,
  val linkedTransferGroupId: String? = null,
  val isTransferConfirmed: Boolean = true,
  val rawSmsId: Long? = null,
  val notes: String? = null,
  val createdAt: Long = System.currentTimeMillis(),
) {
  fun toDomain(): Transaction =
    Transaction(
      id = id,
      accountId = accountId,
      categoryId = categoryId,
      amount = amount,
      fee = fee,
      vatOnFee = vatOnFee,
      otherCharges = otherCharges,
      totalDebited = totalDebited,
      currency = currency,
      type = type,
      subtype = subtype,
      source = source,
      balanceAfter = balanceAfter,
      counterpartyName = counterpartyName,
      counterpartyAccount = counterpartyAccount,
      accountMasked = accountMasked,
      referenceId = referenceId,
      dedupeHash = dedupeHash,
      timestamp = timestamp,
      receiptUrl = receiptUrl,
      packageName = packageName,
      beneficiaryPhone = beneficiaryPhone,
      isForSomeoneElse = isForSomeoneElse,
      billerName = billerName,
      billReference = billReference,
      rawSender = rawSender,
      parseConfidence = parseConfidence,
      needsReview = needsReview,
      isExcludedFromTotals = isExcludedFromTotals,
      linkedTransferGroupId = linkedTransferGroupId,
      isTransferConfirmed = isTransferConfirmed,
      rawSmsId = rawSmsId,
      notes = notes,
      createdAt = createdAt,
    )

  companion object {
    fun fromDomain(tx: Transaction): TransactionEntity =
      TransactionEntity(
        id = tx.id,
        accountId = tx.accountId,
        categoryId = tx.categoryId,
        amount = tx.amount,
        fee = tx.fee,
        vatOnFee = tx.vatOnFee,
        otherCharges = tx.otherCharges,
        totalDebited = tx.totalDebited,
        currency = tx.currency,
        type = tx.type,
        subtype = tx.subtype,
        source = tx.source,
        balanceAfter = tx.balanceAfter,
        counterpartyName = tx.counterpartyName,
        counterpartyAccount = tx.counterpartyAccount,
        accountMasked = tx.accountMasked,
        referenceId = tx.referenceId,
        dedupeHash = tx.dedupeHash,
        timestamp = tx.timestamp,
        receiptUrl = tx.receiptUrl,
        packageName = tx.packageName,
        beneficiaryPhone = tx.beneficiaryPhone,
        isForSomeoneElse = tx.isForSomeoneElse,
        billerName = tx.billerName,
        billReference = tx.billReference,
        rawSender = tx.rawSender,
        parseConfidence = tx.parseConfidence,
        needsReview = tx.needsReview,
        isExcludedFromTotals = tx.isExcludedFromTotals,
        linkedTransferGroupId = tx.linkedTransferGroupId,
        isTransferConfirmed = tx.isTransferConfirmed,
        rawSmsId = tx.rawSmsId,
        notes = tx.notes,
        createdAt = tx.createdAt,
      )
  }
}
