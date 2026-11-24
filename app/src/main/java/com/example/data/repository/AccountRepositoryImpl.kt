package com.example.data.repository

import com.example.data.local.db.dao.AccountDao
import com.example.data.local.db.entity.AccountEntity
import com.example.domain.model.Account
import com.example.domain.model.SenderType
import com.example.domain.repository.AccountRepository
import java.math.BigDecimal
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class AccountRepositoryImpl @Inject constructor(
  private val accountDao: AccountDao,
) : AccountRepository {

  override fun observeActiveAccounts(): Flow<List<Account>> =
    accountDao.observeActiveAccounts().map { entities -> entities.map { it.toDomain() } }

  override suspend fun getOrCreateAccount(
    senderType: SenderType,
    senderKey: String,
    maskedNumber: String?,
    defaultDisplayName: String,
  ): Account {
    val normalizedMask = maskedNumber?.trim()?.takeIf { it.isNotEmpty() }
    val accountKey = "${senderKey.uppercase()}:${normalizedMask ?: "DEFAULT"}"
    accountDao.findByAccountKey(accountKey)?.let { return it.toDomain() }

    val entity =
      AccountEntity(
        senderType = senderType,
        senderKey = senderKey.uppercase(),
        maskedNumber = normalizedMask,
        accountKey = accountKey,
        displayName = defaultDisplayName,
      )
    val insertedId = accountDao.insert(entity)
    return entity.copy(id = insertedId).toDomain()
  }

  override suspend fun renameAccount(accountId: Long, displayName: String) {
    val trimmed = displayName.trim()
    if (trimmed.isNotEmpty()) {
      accountDao.renameAccount(accountId, trimmed)
    }
  }

  override suspend fun updateBalance(
    accountId: Long,
    balance: BigDecimal?,
    updatedAt: Long,
    hasDiscrepancy: Boolean,
  ) {
    accountDao.updateBalance(accountId, balance, updatedAt, hasDiscrepancy)
  }

  override suspend fun countAccounts(): Int = accountDao.count()
}
