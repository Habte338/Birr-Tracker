package com.example

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.BirrTrackerDatabase
import com.example.data.local.db.DatabaseSeeder
import com.example.data.local.preferences.UserPreferencesRepository
import com.example.data.notifications.BudgetNotifier
import com.example.data.repository.AccountRepositoryImpl
import com.example.data.repository.BudgetRepositoryImpl
import com.example.data.repository.CategoryRepositoryImpl
import com.example.data.repository.TransactionRepositoryImpl
import com.example.domain.budget.BudgetAlertEvaluator
import com.example.domain.categorization.RuleCategorizer
import com.example.domain.ingestion.IngestOutcome
import com.example.domain.ingestion.TransactionIngestionCoordinator
import com.example.domain.model.ParseConfidence
import com.example.domain.model.RawSmsParseStatus
import com.example.domain.model.TransactionType
import com.example.domain.parser.SmsFixturesCatalog
import java.io.File
import java.math.BigDecimal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class IngestionCoordinatorRobolectricTest {

  private lateinit var context: Context
  private lateinit var database: BirrTrackerDatabase
  private lateinit var prefsFile: File
  private lateinit var prefsScope: CoroutineScope
  private lateinit var preferencesRepository: UserPreferencesRepository
  private lateinit var coordinator: TransactionIngestionCoordinator

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    database =
      Room.inMemoryDatabaseBuilder(context, BirrTrackerDatabase::class.java)
        .allowMainThreadQueries()
        .build()

    prefsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    prefsFile = File(context.filesDir, "test_prefs_${System.nanoTime()}.preferences_pb")
    val dataStore =
      PreferenceDataStoreFactory.create(scope = prefsScope) { prefsFile }
    preferencesRepository = UserPreferencesRepository(dataStore)

    val seeder = DatabaseSeeder(database.categoryDao(), database.categoryRuleDao())
    val accountRepo = AccountRepositoryImpl(database.accountDao())
    val categoryRepo = CategoryRepositoryImpl(database.categoryDao(), database.categoryRuleDao(), seeder)
    val txRepo = TransactionRepositoryImpl(database.transactionDao(), database.rawSmsDao())
    val budgetRepo = BudgetRepositoryImpl(database.budgetDao())
    val noOpNotifier = BudgetNotifier { _, _, _, _, _, _, _ -> }
    val budgetEvaluator = BudgetAlertEvaluator(budgetRepo, categoryRepo, txRepo, noOpNotifier)
    coordinator =
      TransactionIngestionCoordinator(
        accountRepository = accountRepo,
        categoryRepository = categoryRepo,
        transactionRepository = txRepo,
        preferencesRepository = preferencesRepository,
        ruleCategorizer = RuleCategorizer(),
        budgetAlertEvaluator = budgetEvaluator,
      )
  }

  @After
  fun tearDown() {
    database.close()
    prefsScope.cancel()
    prefsFile.delete()
  }

  @Test
  fun `ingests all 8 real SMS fixtures assigns rules extracts identity and deduplicates`() = runTest {
    for (fixture in SmsFixturesCatalog.realFixtures) {
      val outcome =
        coordinator.ingestSms(fixture.senderAddress, fixture.rawBody, fixture.receivedAtMillis)
      assertTrue("Expected Imported for ${fixture.id}, got $outcome", outcome is IngestOutcome.Imported)
    }

    assertEquals(8, database.transactionDao().count())
    assertEquals(3, database.accountDao().count())

    val identity = preferencesRepository.userIdentityConfig.first()
    assertTrue(identity.suggestedNamesFromSms.contains("Abebe"))

    // Re-ingest exact duplicate -> Duplicate outcome, count stays 8
    val first = SmsFixturesCatalog.realFixtures.first()
    val dupOutcome = coordinator.ingestSms(first.senderAddress, first.rawBody, first.receivedAtMillis + 5000L)
    assertTrue(dupOutcome is IngestOutcome.Duplicate)
    assertEquals(8, database.transactionDao().count())

    // Check category assignment on package and bill payments
    val airtimeCategory = database.categoryDao().findByName("Airtime & Data")!!
    val utilitiesCategory = database.categoryDao().findByName("Utilities")!!
    val allTx = database.transactionDao().observeAll().first()

    val packageTx = allTx.first { it.referenceId == "CD12N45RT9" }
    assertEquals(airtimeCategory.id, packageTx.categoryId)

    val billTx = allTx.first { it.referenceId == "CE77P11XY2" }
    assertEquals(utilitiesCategory.id, billTx.categoryId)

    val boaCredit = allTx.first { it.referenceId == "FT25077ABCD1" }
    assertEquals(TransactionType.OWN_ACCOUNT_TRANSFER, boaCredit.type)
    assertTrue(boaCredit.isExcludedFromTotals)
  }

  @Test
  fun `flags balance sanity discrepancy when balanceAfter mismatches prior balance`() = runTest {
    val firstSms =
      "Dear Abebe, your account 1*****03 was credited with ETB 1,000.00 by Hana. Available Balance: ETB 5,000.00. Receipt: https://cs.bankofabyssinia.com/slip/?trx=FT1001"
    val secondMismatchedSms =
      "Dear Abebe, your account 1*****03 was debited with ETB 200.00. Available Balance: ETB 4,100.00. Receipt: https://cs.bankofabyssinia.com/slip/?trx=FT1002"

    coordinator.ingestSms("BOA", firstSms, 1_742_500_000_000L)
    val secondOutcome = coordinator.ingestSms("BOA", secondMismatchedSms, 1_742_500_060_000L)

    assertTrue(secondOutcome is IngestOutcome.Imported)
    val imported = secondOutcome as IngestOutcome.Imported
    assertEquals(ParseConfidence.LOW, imported.parseConfidence)

    val saved = database.transactionDao().findById(imported.transactionId)!!
    assertTrue(saved.needsReview)
    assertEquals(BigDecimal("4100.00"), saved.balanceAfter)

    val rawSms = database.rawSmsDao().findById(saved.rawSmsId!!)!!
    assertEquals(RawSmsParseStatus.LOW_CONFIDENCE, rawSms.parseStatus)
    assertTrue(database.accountDao().findByAccountKey("BOA:1*****03")!!.hasBalanceDiscrepancy)
  }

  @Test
  fun `pairs opposite-direction same-amount transactions within 10 minutes as OWN_ACCOUNT_TRANSFER`() = runTest {
    val telebirrOut =
      "Dear Abebe, You have transferred ETB 3,000.00 to Own Bank (251911223344) on 20/03/2025 10:00:00. The service fee is ETB 5.00 and 15% VAT on the service fee is ETB 0.75. Your transaction number is CB100001. Your current balance is ETB 5,000.00."
    val cbeIn =
      "Dear Abebe, You have received ETB 3,000.00 from account 1********0000 (Telebirr Topup) to your account 1********5761. Your current balance is ETB 8,000.00. https://mbreciept.cbe.com.et/v2-pairTest01"

    val firstTs =
      java.time.LocalDateTime.of(2025, 3, 20, 10, 0, 0)
        .atZone(java.time.ZoneId.of("Africa/Addis_Ababa"))
        .toInstant()
        .toEpochMilli()
    val secondTs = firstTs + 4L * 60L * 1000L // +4 minutes

    val outRes = coordinator.ingestSms("127", telebirrOut, firstTs) as IngestOutcome.Imported
    val inRes = coordinator.ingestSms("CBE", cbeIn, secondTs) as IngestOutcome.Imported

    val outTx = database.transactionDao().findById(outRes.transactionId)!!
    val inTx = database.transactionDao().findById(inRes.transactionId)!!

    assertEquals(TransactionType.OWN_ACCOUNT_TRANSFER, outTx.type)
    assertEquals(TransactionType.OWN_ACCOUNT_TRANSFER, inTx.type)
    assertTrue(outTx.isExcludedFromTotals)
    assertTrue(inTx.isExcludedFromTotals)
    assertNotNull(outTx.linkedTransferGroupId)
    assertEquals(outTx.linkedTransferGroupId, inTx.linkedTransferGroupId)
  }
}
