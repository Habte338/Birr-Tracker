package com.example.domain.repository

import com.example.domain.model.LoanEntry
import kotlinx.coroutines.flow.Flow

interface LoanRepository {
  fun observeAllLoans(): Flow<List<LoanEntry>>

  fun observeOpenLoans(): Flow<List<LoanEntry>>

  suspend fun getOpenLoansOnce(): List<LoanEntry>

  suspend fun insertLoan(loan: LoanEntry): Long

  suspend fun markAsPaid(loanId: Long, paidAtMillis: Long = System.currentTimeMillis())

  suspend fun markAsOpen(loanId: Long)

  suspend fun deleteLoan(loanId: Long)
}
