package com.example.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.db.dao.AccountDao
import com.example.data.local.db.dao.BudgetDao
import com.example.data.local.db.dao.CategoryDao
import com.example.data.local.db.dao.CategoryRuleDao
import com.example.data.local.db.dao.LoanDao
import com.example.data.local.db.dao.RawSmsDao
import com.example.data.local.db.dao.TransactionDao
import com.example.data.local.db.entity.AccountEntity
import com.example.data.local.db.entity.BudgetEntity
import com.example.data.local.db.entity.CategoryEntity
import com.example.data.local.db.entity.CategoryRuleEntity
import com.example.data.local.db.entity.LoanEntity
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
    LoanEntity::class,
  ],
  version = 2,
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

  abstract fun loanDao(): LoanDao

  companion object {
    const val DATABASE_NAME = "birr_tracker_encrypted.db"

    val MIGRATION_1_2: Migration =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `loans` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `personName` TEXT NOT NULL,
              `amount` TEXT NOT NULL,
              `direction` TEXT NOT NULL,
              `loanDateMillis` INTEGER NOT NULL,
              `dueDateMillis` INTEGER,
              `isPaid` INTEGER NOT NULL DEFAULT 0,
              `paidAtMillis` INTEGER,
              `notes` TEXT,
              `createdAtMillis` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_loans_isPaid` ON `loans` (`isPaid`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_loans_dueDateMillis` ON `loans` (`dueDateMillis`)")
        }
      }
  }
}
