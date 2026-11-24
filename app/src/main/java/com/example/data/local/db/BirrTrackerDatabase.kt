package com.example.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.data.local.db.dao.AccountDao
import com.example.data.local.db.dao.BudgetDao
import com.example.data.local.db.dao.CategoryDao
import com.example.data.local.db.dao.CategoryRuleDao
import com.example.data.local.db.dao.RawSmsDao
import com.example.data.local.db.dao.TransactionDao
import com.example.data.local.db.entity.AccountEntity
import com.example.data.local.db.entity.BudgetEntity
import com.example.data.local.db.entity.CategoryEntity
import com.example.data.local.db.entity.CategoryRuleEntity
import com.example.data.local.db.entity.RawSmsRecordEntity
import com.example.data.local.db.entity.TransactionEntity

@Database(
  entities = [
    AccountEntity::class,
    CategoryEntity::class,
    CategoryRuleEntity::class,
    RawSmsRecordEntity::class,
    TransactionEntity::class,
    BudgetEntity::class,
  ],
  version = 1,
  exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class BirrTrackerDatabase : RoomDatabase() {
  abstract fun accountDao(): AccountDao

  abstract fun categoryDao(): CategoryDao

  abstract fun categoryRuleDao(): CategoryRuleDao

  abstract fun rawSmsDao(): RawSmsDao

  abstract fun transactionDao(): TransactionDao

  abstract fun budgetDao(): BudgetDao

  companion object {
    const val DATABASE_NAME = "birr_tracker_encrypted.db"
  }
}
