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
import com.example.data.local.db.dao.EqubDao
import com.example.data.local.db.dao.LoanDao
import com.example.data.local.db.dao.RawSmsDao
import com.example.data.local.db.dao.RecurringRuleDao
import com.example.data.local.db.dao.SavingsGoalDao
import com.example.data.local.db.dao.TransactionDao
import com.example.data.local.db.dao.TransactionSplitDao
import com.example.data.local.db.entity.AccountEntity
import com.example.data.local.db.entity.BudgetEntity
import com.example.data.local.db.entity.CategoryEntity
import com.example.data.local.db.entity.CategoryRuleEntity
import com.example.data.local.db.entity.EqubContributionEntity
import com.example.data.local.db.entity.EqubGroupEntity
import com.example.data.local.db.entity.LoanEntity
import com.example.data.local.db.entity.RawSmsRecordEntity
import com.example.data.local.db.entity.RecurringRuleEntity
import com.example.data.local.db.entity.SavingsGoalEntity
import com.example.data.local.db.entity.TransactionEntity
import com.example.data.local.db.entity.TransactionSplitEntity

@Database(
  entities = [
    AccountEntity::class,
    CategoryEntity::class,
    CategoryRuleEntity::class,
    RawSmsRecordEntity::class,
    TransactionEntity::class,
    BudgetEntity::class,
    LoanEntity::class,
    RecurringRuleEntity::class,
    EqubGroupEntity::class,
    EqubContributionEntity::class,
    SavingsGoalEntity::class,
    TransactionSplitEntity::class,
  ],
  version = 4,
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

  abstract fun recurringRuleDao(): RecurringRuleDao

  abstract fun equbDao(): EqubDao

  abstract fun savingsGoalDao(): SavingsGoalDao

  abstract fun transactionSplitDao(): TransactionSplitDao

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

    val MIGRATION_2_3: Migration =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          val nowMs = System.currentTimeMillis()
          val tables =
            listOf("accounts", "categories", "category_rules", "transactions", "budgets", "loans")
          for (table in tables) {
            db.execSQL("ALTER TABLE `$table` ADD COLUMN `syncId` TEXT NOT NULL DEFAULT ''")
            db.execSQL(
              "ALTER TABLE `$table` ADD COLUMN `clientUpdatedAtMillis` INTEGER NOT NULL DEFAULT $nowMs"
            )
            db.execSQL("ALTER TABLE `$table` ADD COLUMN `deletedAtMillis` INTEGER")
            db.execSQL(
              "ALTER TABLE `$table` ADD COLUMN `syncPending` INTEGER NOT NULL DEFAULT 1"
            )
            db.execSQL(
              "CREATE INDEX IF NOT EXISTS `index_${table}_syncId` ON `$table` (`syncId`)"
            )
          }
          db.execSQL("UPDATE `accounts` SET `syncId` = UPPER(TRIM(`accountKey`))")
          db.execSQL("UPDATE `transactions` SET `syncId` = TRIM(`dedupeHash`)")
          db.execSQL("UPDATE `loans` SET `syncId` = 'loan_migrated_' || `id`")
          db.execSQL("UPDATE `budgets` SET `syncId` = `yearMonth` || '_cat_' || `categoryId`")
        }
      }

    val MIGRATION_3_4: Migration =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE `transactions` ADD COLUMN `parserVersion` INTEGER NOT NULL DEFAULT 1")
          db.execSQL("ALTER TABLE `transactions` ADD COLUMN `tagsCsv` TEXT NOT NULL DEFAULT ''")
          db.execSQL("ALTER TABLE `transactions` ADD COLUMN `receiptImagePath` TEXT")
          db.execSQL("ALTER TABLE `transactions` ADD COLUMN `recurringRuleId` INTEGER")
          db.execSQL("ALTER TABLE `transactions` ADD COLUMN `exchangeRateToEtb` TEXT")

          db.execSQL("ALTER TABLE `raw_sms_records` ADD COLUMN `parserVersion` INTEGER NOT NULL DEFAULT 1")
          db.execSQL("ALTER TABLE `raw_sms_records` ADD COLUMN `confidenceLabel` TEXT")

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `recurring_rules` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `title` TEXT NOT NULL,
              `amount` TEXT NOT NULL,
              `currency` TEXT NOT NULL,
              `type` TEXT NOT NULL,
              `categoryId` INTEGER,
              `accountId` INTEGER,
              `frequency` TEXT NOT NULL,
              `customIntervalDays` INTEGER NOT NULL,
              `nextDueMillis` INTEGER NOT NULL,
              `reminderDaysBefore` INTEGER NOT NULL,
              `autoCreateEntry` INTEGER NOT NULL,
              `isEnabled` INTEGER NOT NULL,
              `lastTriggeredMillis` INTEGER,
              `notes` TEXT,
              `createdAtMillis` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_rules_isEnabled` ON `recurring_rules` (`isEnabled`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_rules_nextDueMillis` ON `recurring_rules` (`nextDueMillis`)")

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `equb_groups` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `name` TEXT NOT NULL,
              `contributionAmount` TEXT NOT NULL,
              `currency` TEXT NOT NULL,
              `memberCount` INTEGER NOT NULL,
              `payoutTurn` INTEGER NOT NULL,
              `frequency` TEXT NOT NULL,
              `nextDueMillis` INTEGER NOT NULL,
              `startMillis` INTEGER NOT NULL,
              `hasReceivedPayout` INTEGER NOT NULL,
              `payoutReceivedMillis` INTEGER,
              `isArchived` INTEGER NOT NULL,
              `notes` TEXT,
              `createdAtMillis` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_equb_groups_isArchived` ON `equb_groups` (`isArchived`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_equb_groups_nextDueMillis` ON `equb_groups` (`nextDueMillis`)")

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `equb_contributions` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `equbId` INTEGER NOT NULL,
              `roundNumber` INTEGER NOT NULL,
              `amount` TEXT NOT NULL,
              `paidAtMillis` INTEGER NOT NULL,
              `isPayoutReceived` INTEGER NOT NULL,
              `notes` TEXT,
              FOREIGN KEY(`equbId`) REFERENCES `equb_groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
          )
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_equb_contributions_equbId` ON `equb_contributions` (`equbId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_equb_contributions_paidAtMillis` ON `equb_contributions` (`paidAtMillis`)")

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `savings_goals` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `name` TEXT NOT NULL,
              `targetAmount` TEXT NOT NULL,
              `currentAmount` TEXT NOT NULL,
              `currency` TEXT NOT NULL,
              `targetDateMillis` INTEGER,
              `iconKey` TEXT NOT NULL,
              `colorHex` INTEGER NOT NULL,
              `isCompleted` INTEGER NOT NULL,
              `notes` TEXT,
              `createdAtMillis` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_goals_isCompleted` ON `savings_goals` (`isCompleted`)")

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `transaction_splits` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `transactionId` INTEGER NOT NULL,
              `categoryId` INTEGER,
              `amount` TEXT NOT NULL,
              `note` TEXT,
              FOREIGN KEY(`transactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
              FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
            )
            """.trimIndent()
          )
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_transaction_splits_transactionId` ON `transaction_splits` (`transactionId`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_transaction_splits_categoryId` ON `transaction_splits` (`categoryId`)")
        }
      }
  }
}
