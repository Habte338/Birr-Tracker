package com.example.di

import com.example.data.notifications.BudgetNotificationHelper
import com.example.data.notifications.BudgetNotifier
import com.example.data.repository.AccountRepositoryImpl
import com.example.data.repository.BudgetRepositoryImpl
import com.example.data.repository.CategoryRepositoryImpl
import com.example.data.repository.LoanRepositoryImpl
import com.example.data.repository.TransactionRepositoryImpl
import com.example.domain.repository.AccountRepository
import com.example.domain.repository.BudgetRepository
import com.example.domain.repository.CategoryRepository
import com.example.domain.repository.LoanRepository
import com.example.domain.repository.TransactionRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

  @Binds
  @Singleton
  abstract fun bindAccountRepository(impl: AccountRepositoryImpl): AccountRepository

  @Binds
  @Singleton
  abstract fun bindCategoryRepository(impl: CategoryRepositoryImpl): CategoryRepository

  @Binds
  @Singleton
  abstract fun bindTransactionRepository(impl: TransactionRepositoryImpl): TransactionRepository

  @Binds
  @Singleton
  abstract fun bindBudgetRepository(impl: BudgetRepositoryImpl): BudgetRepository

  @Binds
  @Singleton
  abstract fun bindLoanRepository(impl: LoanRepositoryImpl): LoanRepository

  @Binds
  @Singleton
  abstract fun bindBudgetNotifier(impl: BudgetNotificationHelper): BudgetNotifier
}
