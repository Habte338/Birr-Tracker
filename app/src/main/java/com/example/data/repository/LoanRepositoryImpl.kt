package com.example.data.repository

import com.example.data.local.db.dao.LoanDao
import com.example.data.local.db.entity.LoanEntity
import com.example.domain.model.LoanEntry
import com.example.domain.repository.LoanRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class LoanRepositoryImpl @Inject constructor(
  private val loanDao: LoanDao,
) : LoanRepository {
  override fun observeAllLoans(): Flow<List<LoanEntry>> =
    loanDao.observeAllLoans().map { entities -> entities.map { it.toDomain() } }

  override fun observeOpenLoans(): Flow<List<LoanEntry>> =
    loanDao.observeOpenLoans().map { entities -> entities.map { it.toDomain() } }

  override suspend fun getOpenLoansOnce(): List<LoanEntry> =
    loanDao.getOpenLoansOnce().map { it.toDomain() }

  override suspend fun insertLoan(loan: LoanEntry): Long =
    loanDao.insert(LoanEntity.fromDomain(loan))

  override suspend fun markAsPaid(loanId: Long, paidAtMillis: Long) =
    loanDao.markAsPaid(loanId, paidAtMillis)

  override suspend fun markAsOpen(loanId: Long) = loanDao.markAsOpen(loanId)

  override suspend fun deleteLoan(loanId: Long) = loanDao.deleteById(loanId)
}
