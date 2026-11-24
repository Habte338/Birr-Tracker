package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.LoanDirection
import com.example.domain.model.LoanEntry
import java.math.BigDecimal

@Entity(
  tableName = "loans",
  indices = [
    Index(value = ["isPaid"]),
    Index(value = ["dueDateMillis"]),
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
      )
  }
}
