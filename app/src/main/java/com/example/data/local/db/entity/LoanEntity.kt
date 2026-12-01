package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.LoanDirection
import com.example.domain.model.LoanEntry
import com.example.domain.model.SyncIds
import java.math.BigDecimal

@Entity(
  tableName = "loans",
  indices = [
    Index(value = ["isPaid"]),
    Index(value = ["dueDateMillis"]),
    Index(value = ["syncId"]),
  ],
)
data class LoanEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val personName: String,
  val amount: BigDecimal,
  val direction: LoanDirection,
  val loanDateMillis: Long,
  val dueDateMillis: Long? = null,
  val isPaid: Boolean = false,
  val paidAtMillis: Long? = null,
  val notes: String? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val syncId: String = SyncIds.newLoanSyncId(),
  val clientUpdatedAtMillis: Long = createdAtMillis,
  val deletedAtMillis: Long? = null,
  val syncPending: Boolean = true,
) {
  fun toDomain(): LoanEntry =
    LoanEntry(
      id = id,
      personName = personName,
      amount = amount,
      direction = direction,
      loanDateMillis = loanDateMillis,
      dueDateMillis = dueDateMillis,
      isPaid = isPaid,
      paidAtMillis = paidAtMillis,
      notes = notes,
      createdAtMillis = createdAtMillis,
      syncId = syncId.ifBlank { "loan_$id" },
      clientUpdatedAtMillis = clientUpdatedAtMillis,
      deletedAtMillis = deletedAtMillis,
      syncPending = syncPending,
    )

  companion object {
    fun fromDomain(loan: LoanEntry): LoanEntity =
      LoanEntity(
        id = loan.id,
        personName = loan.personName,
        amount = loan.amount,
        direction = loan.direction,
        loanDateMillis = loan.loanDateMillis,
        dueDateMillis = loan.dueDateMillis,
        isPaid = loan.isPaid,
        paidAtMillis = loan.paidAtMillis,
        notes = loan.notes,
        createdAtMillis = loan.createdAtMillis,
        syncId = loan.syncId.ifBlank { SyncIds.newLoanSyncId() },
        clientUpdatedAtMillis = loan.clientUpdatedAtMillis,
        deletedAtMillis = loan.deletedAtMillis,
        syncPending = loan.syncPending,
      )
  }
}
