package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.AppLanguage
import com.example.core.security.AppThemeMode
import com.example.data.local.db.BirrTrackerDatabase
import com.example.data.local.db.DatabaseSeeder
import com.example.data.local.db.entity.CategoryEntity
import com.example.data.local.db.entity.CategoryRuleEntity
import com.example.data.local.db.entity.LoanEntity
import com.example.data.local.preferences.UserPreferencesRepository
import com.example.data.remote.CloudAccount
import com.example.data.remote.CloudBudget
import com.example.data.remote.CloudCategory
import com.example.data.remote.CloudCategoryRule
import com.example.data.remote.CloudLoan
import com.example.data.remote.CloudProfilePreferences
import com.example.data.remote.CloudSyncMerger
import com.example.data.remote.CloudSyncResult
import com.example.data.remote.CloudTransaction
import com.example.data.remote.LwwDecision
import com.example.data.repository.BudgetRepositoryImpl
import com.example.data.repository.CategoryRepositoryImpl
import com.example.data.repository.LoanRepositoryImpl
import com.example.domain.model.LoanDirection
import com.example.domain.model.LoanEntry
import com.example.domain.model.RuleMatchType
import com.example.domain.model.SyncIds
import com.example.ui.phase2.CloudSyncUiState
import com.example.ui.phase2.Phase2ActionState
import com.example.ui.phase2.Phase2UiState
import com.example.ui.phase2.ReviewSyncAiTab
import com.example.ui.theme.BirrTrackerTheme
import com.google.firebase.firestore.FieldValue
import java.io.File
import java.math.BigDecimal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h915dp")
class CloudSyncAndMigrationTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `syncIds are deterministic and safe for firestore document ids`() {
    val validIdRegex = Regex("""^[a-zA-Z0-9_\-:.]+$""")
    val accountId = SyncIds.accountSyncId("CBE:1********5761")
    assertEquals("CBE:1________5761", accountId)
    assertTrue(validIdRegex.matches(accountId))

    val cat1 = SyncIds.categorySyncId("Food & Dining")
    val cat2 = SyncIds.categorySyncId("  food & dining  ")
    assertEquals(cat1, cat2)
    assertTrue(validIdRegex.matches(cat1))

    val rule1 = SyncIds.ruleSyncId(RuleMatchType.KEYWORD, "Ethio Telecom")
    val rule2 = SyncIds.ruleSyncId(RuleMatchType.KEYWORD, " ethio telecom ")
    assertEquals(rule1, rule2)
    assertTrue(validIdRegex.matches(rule1))

    val budgetId = SyncIds.budgetSyncId("2026-11", cat1)
    assertTrue(validIdRegex.matches(budgetId))
  }

  @Test
  fun `migration 2 to 3 preserves all v2 rows and populates sync columns`() = runTest {
    val context: Context = ApplicationProvider.getApplicationContext()
    val dbFile = File(context.cacheDir, "migration_v2_v3_test_${System.nanoTime()}.db")
    if (dbFile.exists()) dbFile.delete()

    // Create v2 schema manually and seed legacy rows
    val config =
      SupportSQLiteOpenHelper.Configuration.builder(context)
        .name(dbFile.absolutePath)
        .callback(
          object : SupportSQLiteOpenHelper.Callback(2) {
            override fun onCreate(db: SupportSQLiteDatabase) {
              db.execSQL(
                "CREATE TABLE IF NOT EXISTS `accounts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `senderType` TEXT NOT NULL, `senderKey` TEXT NOT NULL, `maskedNumber` TEXT, `accountKey` TEXT NOT NULL, `displayName` TEXT NOT NULL, `currentBalance` TEXT, `lastBalanceUpdatedAt` INTEGER, `currency` TEXT NOT NULL, `hasBalanceDiscrepancy` INTEGER NOT NULL, `isArchived` INTEGER NOT NULL)"
              )
              db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_accounts_accountKey` ON `accounts` (`accountKey`)"
              )
              db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_accounts_senderType` ON `accounts` (`senderType`)"
              )
              db.execSQL(
                "CREATE TABLE IF NOT EXISTS `categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `iconKey` TEXT NOT NULL, `colorHex` INTEGER NOT NULL, `isSystem` INTEGER NOT NULL, `isInternalTransfer` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL)"
              )
              db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_categories_name` ON `categories` (`name`)"
              )
              db.execSQL(
                "CREATE TABLE IF NOT EXISTS `category_rules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `pattern` TEXT NOT NULL, `matchType` TEXT NOT NULL, `categoryId` INTEGER NOT NULL, `priority` INTEGER NOT NULL, `isUserLearned` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
              )
              db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_category_rules_categoryId` ON `category_rules` (`categoryId`)"
              )
              db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_category_rules_priority` ON `category_rules` (`priority`)"
              )
              db.execSQL(
                "CREATE TABLE IF NOT EXISTS `raw_sms_records` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `senderAddress` TEXT NOT NULL, `body` TEXT NOT NULL, `receivedAt` INTEGER NOT NULL, `contentHash` TEXT NOT NULL, `parseStatus` TEXT NOT NULL, `parseError` TEXT, `parsedTransactionId` INTEGER)"
              )
              db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_raw_sms_records_contentHash` ON `raw_sms_records` (`contentHash`)"
              )
              db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_raw_sms_records_parseStatus` ON `raw_sms_records` (`parseStatus`)"
              )
              db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_raw_sms_records_receivedAt` ON `raw_sms_records` (`receivedAt`)"
              )
              db.execSQL(
                "CREATE TABLE IF NOT EXISTS `transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `accountId` INTEGER NOT NULL, `categoryId` INTEGER, `amount` TEXT NOT NULL, `fee` TEXT NOT NULL, `vatOnFee` TEXT NOT NULL, `otherCharges` TEXT NOT NULL, `totalDebited` TEXT NOT NULL, `currency` TEXT NOT NULL, `type` TEXT NOT NULL, `subtype` TEXT NOT NULL, `source` TEXT NOT NULL, `balanceAfter` TEXT, `counterpartyName` TEXT, `counterpartyAccount` TEXT, `accountMasked` TEXT, `referenceId` TEXT, `dedupeHash` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `receiptUrl` TEXT, `packageName` TEXT, `beneficiaryPhone` TEXT, `isForSomeoneElse` INTEGER NOT NULL, `billerName` TEXT, `billReference` TEXT, `rawSender` TEXT NOT NULL, `parseConfidence` TEXT NOT NULL, `needsReview` INTEGER NOT NULL, `isExcludedFromTotals` INTEGER NOT NULL, `linkedTransferGroupId` TEXT, `isTransferConfirmed` INTEGER NOT NULL, `rawSmsId` INTEGER, `notes` TEXT, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`accountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL, FOREIGN KEY(`rawSmsId`) REFERENCES `raw_sms_records`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)"
              )
              db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_transactions_dedupeHash` ON `transactions` (`dedupeHash`)"
              )
              db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_transactions_referenceId` ON `transactions` (`referenceId`)"
              )
              db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_transactions_accountId` ON `transactions` (`accountId`)"
              )
              db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_transactions_categoryId` ON `transactions` (`categoryId`)"
              )
              db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_transactions_rawSmsId` ON `transactions` (`rawSmsId`)"
              )
              db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_transactions_timestamp` ON `transactions` (`timestamp`)"
              )
              db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_transactions_needsReview` ON `transactions` (`needsReview`)"
              )
              db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_transactions_linkedTransferGroupId` ON `transactions` (`linkedTransferGroupId`)"
              )
              db.execSQL(
                "CREATE TABLE IF NOT EXISTS `budgets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `categoryId` INTEGER NOT NULL, `yearMonth` TEXT NOT NULL, `monthlyLimit` TEXT NOT NULL, `alert80Triggered` INTEGER NOT NULL, `alert100Triggered` INTEGER NOT NULL, FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
              )
              db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_budgets_categoryId_yearMonth` ON `budgets` (`categoryId`, `yearMonth`)"
              )
              BirrTrackerDatabase.MIGRATION_1_2.migrate(db)

              db.execSQL(
                "INSERT INTO `categories` (`id`, `name`, `iconKey`, `colorHex`, `isSystem`, `isInternalTransfer`, `isCustom`, `sortOrder`) VALUES (1, 'Coffee', 'restaurant', 4294901760, 0, 0, 1, 50)"
              )
              db.execSQL(
                "INSERT INTO `accounts` (`id`, `senderType`, `senderKey`, `maskedNumber`, `accountKey`, `displayName`, `currentBalance`, `lastBalanceUpdatedAt`, `currency`, `hasBalanceDiscrepancy`, `isArchived`) VALUES (1, 'CBE', 'CBE', '1****5761', 'CBE:1****5761', 'CBE Legacy', '1500.00', 1700000000000, 'ETB', 0, 0)"
              )
              db.execSQL(
                "INSERT INTO `category_rules` (`id`, `pattern`, `matchType`, `categoryId`, `priority`, `isUserLearned`, `isEnabled`) VALUES (1, 'Tomoca', 'KEYWORD', 1, 20, 1, 1)"
              )
              db.execSQL(
                "INSERT INTO `budgets` (`id`, `categoryId`, `yearMonth`, `monthlyLimit`, `alert80Triggered`, `alert100Triggered`) VALUES (1, 1, '2026-11', '3000.00', 0, 0)"
              )
              db.execSQL(
                "INSERT INTO `loans` (`id`, `personName`, `amount`, `direction`, `loanDateMillis`, `dueDateMillis`, `isPaid`, `paidAtMillis`, `notes`, `createdAtMillis`) VALUES (1, 'Abebe', '400.00', 'LENT', 1700000000000, 1700500000000, 0, NULL, 'Lunch', 1700000000000)"
              )
              db.execSQL(
                "INSERT INTO `transactions` (`id`, `accountId`, `categoryId`, `amount`, `fee`, `vatOnFee`, `otherCharges`, `totalDebited`, `currency`, `type`, `subtype`, `source`, `balanceAfter`, `counterpartyName`, `counterpartyAccount`, `accountMasked`, `referenceId`, `dedupeHash`, `timestamp`, `receiptUrl`, `packageName`, `beneficiaryPhone`, `isForSomeoneElse`, `billerName`, `billReference`, `rawSender`, `parseConfidence`, `needsReview`, `isExcludedFromTotals`, `linkedTransferGroupId`, `isTransferConfirmed`, `rawSmsId`, `notes`, `createdAt`) VALUES (1, 1, 1, '120.00', '0.00', '0.00', '0.00', '120.00', 'ETB', 'EXPENSE', 'MERCHANT', 'SMS', '1500.00', 'Tomoca', NULL, '1****5761', 'REF123', 'dedupe_hash_v2', 1700000000000, NULL, NULL, NULL, 0, NULL, NULL, 'CBE', 'HIGH', 0, 0, NULL, 1, NULL, NULL, 1700000000000)"
              )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
          }
        )
        .build()

    val legacyHelper = FrameworkSQLiteOpenHelperFactory().create(config)
    legacyHelper.writableDatabase.close()
    legacyHelper.close()

    val migratedDb =
      Room.databaseBuilder(context, BirrTrackerDatabase::class.java, dbFile.absolutePath)
        .addMigrations(
          BirrTrackerDatabase.MIGRATION_1_2,
          BirrTrackerDatabase.MIGRATION_2_3,
          BirrTrackerDatabase.MIGRATION_3_4,
        )
        .allowMainThreadQueries()
        .build()

    try {
      val acc = migratedDb.accountDao().findByAccountKey("CBE:1****5761")
      assertNotNull(acc)
      assertEquals("CBE:1****5761", acc?.syncId)
      assertTrue(acc?.syncPending == true)
      assertNull(acc?.deletedAtMillis)

      val tx = migratedDb.transactionDao().findByDedupeHash("dedupe_hash_v2")
      assertNotNull(tx)
      assertEquals("dedupe_hash_v2", tx?.syncId)
      assertEquals(BigDecimal("120.00"), tx?.amount)
      assertTrue(tx?.syncPending == true)

      val loan = migratedDb.loanDao().findBySyncId("loan_migrated_1")
      assertNotNull(loan)
      assertEquals("Abebe", loan?.personName)
      assertTrue(loan?.syncPending == true)

      val budget = migratedDb.budgetDao().findByCategoryAndMonth(1L, "2026-11")
      assertNotNull(budget)
      assertEquals("2026-11_cat_1", budget?.syncId)
      assertTrue(budget?.syncPending == true)
    } finally {
      migratedDb.close()
      dbFile.delete()
    }
  }

  @Test
  fun `soft delete tombstones hide deleted rows from ui while preserving syncPending until markSynced`() =
    runTest {
      val context: Context = ApplicationProvider.getApplicationContext()
      val db =
        Room.inMemoryDatabaseBuilder(context, BirrTrackerDatabase::class.java)
          .allowMainThreadQueries()
          .build()

      try {
        val catRepo = CategoryRepositoryImpl(db.categoryDao(), db.categoryRuleDao(), DatabaseSeeder(db.categoryDao(), db.categoryRuleDao()))
        val budgetRepo = BudgetRepositoryImpl(db.budgetDao(), db.categoryDao())
        val loanRepo = LoanRepositoryImpl(db.loanDao())

        val catId = catRepo.createCustomCategory("Travel", "directions_car", 0xFF0284C7)
        val ruleId = catRepo.addOrUpdateRule("Ride", RuleMatchType.KEYWORD, catId, priority = 10, isUserLearned = true)
        val budgetId = budgetRepo.upsertBudgetLimit(catId, "2026-11", BigDecimal("5000.00"))
        val loanId =
          loanRepo.insertLoan(
            LoanEntry(
              personName = "Dawit",
              amount = BigDecimal("750.00"),
              direction = LoanDirection.LENT,
              loanDateMillis = 1_700_000_000_000L,
            )
          )

        assertEquals(1, db.categoryRuleDao().observePendingSyncCount().first())
        assertEquals(1, db.budgetDao().observePendingSyncCount().first())
        assertEquals(1, db.loanDao().observePendingSyncCount().first())

        // Soft delete rule, budget, loan
        catRepo.deleteRule(ruleId)
        budgetRepo.deleteBudget(budgetId)
        loanRepo.deleteLoan(loanId)

        assertEquals(0, db.categoryRuleDao().observeAllRules().first().size)
        assertEquals(0, db.budgetDao().observeByMonth("2026-11").first().size)
        assertEquals(0, db.loanDao().observeAllLoans().first().size)

        val tombstoneRule = db.categoryRuleDao().getAllRulesIncludingDeleted().first()
        val tombstoneBudget = db.budgetDao().getAllIncludingDeleted().first()
        val tombstoneLoan = db.loanDao().getAllLoansIncludingDeleted().first()
        assertNotNull(tombstoneRule.deletedAtMillis)
        assertNotNull(tombstoneBudget.deletedAtMillis)
        assertNotNull(tombstoneLoan.deletedAtMillis)

        // Marking synced at future timestamp clears syncPending
        val futureTs = System.currentTimeMillis() + 60_000L
        db.categoryRuleDao().markSynced(ruleId, futureTs)
        db.budgetDao().markSynced(budgetId, futureTs)
        db.loanDao().markSynced(loanId, futureTs)
        assertEquals(0, db.categoryRuleDao().observePendingSyncCount().first())
        assertEquals(0, db.budgetDao().observePendingSyncCount().first())
        assertEquals(0, db.loanDao().observePendingSyncCount().first())

        // Reviving budget clears deletedAtMillis and re-marks syncPending
        budgetRepo.upsertBudgetLimit(catId, "2026-11", BigDecimal("6500.00"))
        assertEquals(1, db.budgetDao().observeByMonth("2026-11").first().size)
        assertEquals(1, db.budgetDao().observePendingSyncCount().first())
      } finally {
        db.close()
      }
    }

  @Test
  fun `last write wins merger and cloud maps exclude raw sms and secrets`() {
    assertEquals(LwwDecision.PUSH_LOCAL, CloudSyncMerger.decideLww(100L, false, null))
    assertEquals(LwwDecision.APPLY_REMOTE, CloudSyncMerger.decideLww(100L, true, 200L))
    assertEquals(LwwDecision.PUSH_LOCAL, CloudSyncMerger.decideLww(200L, false, 100L))
    assertEquals(LwwDecision.PUSH_LOCAL, CloudSyncMerger.decideLww(200L, true, 200L))
    assertEquals(LwwDecision.ALREADY_IN_SYNC, CloudSyncMerger.decideLww(200L, false, 200L))

    val cloudTx =
      CloudTransaction(
        id = "tx_1",
        userId = "uid_1",
        syncId = "tx_1",
        accountKey = "CBE:1________5761",
        categorySyncId = "cat_food_1",
        categoryName = "Food",
        amount = "250.00",
        totalDebited = "250.00",
        dedupeHash = "tx_1",
        occurredAtMillis = 1_700_000_000_000L,
        rawSender = "CBE",
        clientUpdatedAtMillis = 1_700_000_000_500L,
      )
    val createMap = cloudTx.toCreateMap()
    val updateMap = cloudTx.toUpdateMap()
    assertFalse(createMap.containsKey("rawSmsBody"))
    assertFalse(createMap.containsKey("body"))
    assertFalse(createMap.containsKey("apiKey"))
    assertTrue(createMap.containsKey("clientUpdatedAtMillis"))
    assertEquals(FieldValue.delete(), updateMap["deletedAtMillis"])
    assertEquals(FieldValue.delete(), updateMap["notes"])

    val cloudLoan =
      CloudLoan(
        id = "loan_1",
        userId = "uid_1",
        syncId = "loan_1",
        personName = "Hanna",
        amount = "900.00",
        direction = "BORROWED",
        loanDateMillis = 1_700_000_000_000L,
        isPaid = false,
        createdAtMillis = 1_700_000_000_000L,
        clientUpdatedAtMillis = 1_700_000_001_000L,
      )
    val loanUpdate = cloudLoan.toUpdateMap()
    assertEquals(FieldValue.delete(), loanUpdate["paidAtMillis"])
    assertEquals(FieldValue.delete(), loanUpdate["dueDateMillis"])
    assertEquals(FieldValue.delete(), loanUpdate["deletedAtMillis"])
  }

  @Test
  fun `user preferences snapshot restore preserves local pin and restores non secret prefs`() =
    runTest {
      val context: Context = ApplicationProvider.getApplicationContext()
      val dsFile = File(context.cacheDir, "prefs_sync_test_${System.nanoTime()}.preferences_pb")
      val dataStore = PreferenceDataStoreFactory.create { dsFile }
      val repo = UserPreferencesRepository(dataStore)

      try {
        repo.saveAppPin("2580", enableAppLock = true)
        repo.applyCloudPreferencesSnapshot(
          telebirrSenders = setOf("127", "TelebirrCustom"),
          boaSenders = setOf("BOA"),
          cbeSenders = setOf("CBE"),
          ownPhoneNumbers = setOf("0911223344"),
          ownNameAliases = setOf("Yonas"),
          themeModeKey = "dark",
          appLanguageKey = "am",
          balanceMasked = true,
          maskedBalanceKeys = setOf("k1"),
          revealedBalanceKeys = emptySet(),
          autoScanOnOpenEnabled = false,
          transactionAlertsEnabled = true,
          dailySummaryEnabled = false,
          weeklySummaryEnabled = true,
          monthlySummaryEnabled = false,
          weeklyLoanRemindersEnabled = true,
          clientUpdatedAtMillis = 1_700_000_123_456L,
        )

        val sec = repo.securitySettings.first()
        val id = repo.userIdentityConfig.first()
        val senders = repo.senderConfiguration.first()
        val notif = repo.notificationSettings.first()

        // Local PIN remains untouched
        assertTrue(sec.appLockEnabled)
        assertTrue(sec.hasPinConfigured)
        // Cloud prefs restored
        assertEquals(AppThemeMode.DARK, sec.themeMode)
        assertEquals(AppLanguage.AMHARIC, sec.appLanguage)
        assertTrue(sec.balanceMasked)
        assertTrue(id.ownPhoneNumbers.contains("0911223344"))
        assertTrue(id.ownNameAliases.contains("Yonas"))
        assertTrue(senders.telebirrSenders.contains("TelebirrCustom"))
        assertFalse(notif.autoScanOnOpenEnabled)
        assertFalse(notif.dailySummaryEnabled)
        assertEquals(1_700_000_123_456L, repo.prefsUpdatedAtMillis.first())
      } finally {
        dsFile.delete()
      }
    }

  @Test
  fun `reviewSyncAiTab displays full backup counts status badge and triggers sync`() {
    var syncedUserId: String? = null
    val syncResult =
      CloudSyncResult(
        categoriesSynced = 15,
        rulesSynced = 8,
        accountsSynced = 3,
        transactionsSynced = 42,
        budgetsSynced = 4,
        loansSynced = 2,
        preferencesSynced = true,
        restoredCount = 12,
      )
    val state =
      Phase2UiState(
        cloudCategoriesCount = 15,
        cloudRulesCount = 8,
        cloudAccountsCount = 3,
        cloudTransactionsCount = 42,
        cloudBudgetsCount = 4,
        cloudLoansCount = 2,
        lastCloudSyncAtMillis = 1_700_000_000_000L,
        actions =
          Phase2ActionState(
            cloudSyncState = CloudSyncUiState.Success(syncResult),
          ),
      )

    composeTestRule.setContent {
      BirrTrackerTheme {
        ReviewSyncAiTab(
          currentUserId = "uid_abc12345",
          state = state,
          onSyncCloud = { syncedUserId = it },
          onAskGemini = {},
          onSuggestCategoryWithAi = {},
          onApplyCategory = { _, _ -> },
        )
      }
    }

    composeTestRule.onNodeWithTag("cloud_sync_status_badge").assertIsDisplayed()
    composeTestRule.onNodeWithTag("cloud_sync_counts_row").assertIsDisplayed()
    composeTestRule.onNodeWithText("Auto-sync on").assertIsDisplayed()
    composeTestRule.onNodeWithTag("cloud_sync_feedback").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sync_cloud_button").performScrollTo().performClick()
    assertEquals("uid_abc12345", syncedUserId)
  }
}
