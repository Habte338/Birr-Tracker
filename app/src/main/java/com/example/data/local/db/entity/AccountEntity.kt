package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.Account
import com.example.domain.model.Money
import com.example.domain.model.SenderType
import com.example.domain.model.SyncIds
import java.math.BigDecimal

@Entity(
  tableName = "accounts",
  indices = [
    Index(value = ["accountKey"], unique = true),
    Index(value = ["senderType"]),
    Index(value = ["syncId"]),
  ],
)
data class AccountEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val senderType: SenderType,
  val senderKey: String,
  val maskedNumber: String? = null,
  val accountKey: String,
  val displayName: String,
  val currentBalance: BigDecimal? = null,
  val lastBalanceUpdatedAt: Long? = null,
  val currency: String = Money.DEFAULT_CURRENCY,
  val hasBalanceDiscrepancy: Boolean = false,
  val isArchived: Boolean = false,
  val syncId: String = SyncIds.accountSyncId(accountKey),
  val clientUpdatedAtMillis: Long = System.currentTimeMillis(),
  val deletedAtMillis: Long? = null,
  val syncPending: Boolean = true,
) {
  fun toDomain(): Account =
    Account(
      id = id,
      senderType = senderType,
      senderKey = senderKey,
      maskedNumber = maskedNumber,
      accountKey = accountKey,
      displayName = displayName,
      currentBalance = currentBalance,
      lastBalanceUpdatedAt = lastBalanceUpdatedAt,
      currency = currency,
      hasBalanceDiscrepancy = hasBalanceDiscrepancy,
      isArchived = isArchived,
      syncId = syncId.ifBlank { SyncIds.accountSyncId(accountKey) },
      clientUpdatedAtMillis = clientUpdatedAtMillis,
      deletedAtMillis = deletedAtMillis,
      syncPending = syncPending,
    )

  companion object {
    fun fromDomain(account: Account): AccountEntity =
      AccountEntity(
        id = account.id,
        senderType = account.senderType,
        senderKey = account.senderKey,
        maskedNumber = account.maskedNumber,
        accountKey = account.accountKey,
        displayName = account.displayName,
        currentBalance = account.currentBalance,
        lastBalanceUpdatedAt = account.lastBalanceUpdatedAt,
        currency = account.currency,
        hasBalanceDiscrepancy = account.hasBalanceDiscrepancy,
        isArchived = account.isArchived,
        syncId = account.syncId.ifBlank { SyncIds.accountSyncId(account.accountKey) },
        clientUpdatedAtMillis = account.clientUpdatedAtMillis,
        deletedAtMillis = account.deletedAtMillis,
        syncPending = account.syncPending,
      )
  }
}
