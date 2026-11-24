package com.example.domain.repository

import com.example.domain.model.Account
import com.example.domain.model.SenderType
import java.math.BigDecimal
import kotlinx.coroutines.flow.Flow

interface AccountRepository {
  fun observeActiveAccounts(): Flow<List<Account>>

  suspend fun getOrCreateAccount(
    senderType: SenderType,
    senderKey: String,
    maskedNumber: String?,
    defaultDisplayName: String,
  ): Account

  suspend fun renameAccount(accountId: Long, displayName: String)

  suspend fun updateBalance(
    accountId: Long,
    balance: BigDecimal?,
    updatedAt: Long,
    hasDiscrepancy: Boolean,
  )

  suspend fun countAccounts(): Int
}
