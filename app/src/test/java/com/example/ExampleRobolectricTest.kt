package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.BirrTrackerDatabase
import com.example.data.local.db.DatabaseSeeder
import com.example.data.local.db.entity.AccountEntity
import com.example.data.local.db.entity.RawSmsRecordEntity
import com.example.data.local.db.entity.TransactionEntity
import com.example.domain.model.ParseConfidence
import com.example.domain.model.RawSmsParseStatus
import com.example.domain.model.SenderType
import com.example.domain.model.TransactionSource
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import java.math.BigDecimal
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ExampleRobolectricTest {

  private lateinit var context: Context
  private lateinit var database: BirrTrackerDatabase

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    database =
      Room.inMemoryDatabaseBuilder(context, BirrTrackerDatabase::class.java)
        .allowMainThreadQueries()
        .build()
  }

  @After
  fun tearDown() {
    database.close()
  }

  @Test
  fun `app name matches Birr Tracker and Phase 2 SMS permissions are declared`() {
    assertEquals("Birr Tracker", context.getString(R.string.app_name))
    val pkgInfo =
      context.packageManager.getPackageInfo(
        context.packageName,
        PackageManager.GET_PERMISSIONS,
      )
    val permissions = pkgInfo.requestedPermissions?.toList().orEmpty()
    assertTrue("READ_SMS permission required", permissions.contains(Manifest.permission.READ_SMS))
    assertTrue(
      "RECEIVE_SMS permission required",
      permissions.contains(Manifest.permission.RECEIVE_SMS),
    )
    assertTrue(
      "POST_NOTIFICATIONS permission required",
      permissions.contains(Manifest.permission.POST_NOTIFICATIONS),
    )
    assertTrue(
      "RECORD_AUDIO permission required",
      permissions.contains(Manifest.permission.RECORD_AUDIO),
    )
  }

  @Test
  fun `seeder populates 15 categories and 7 default rules idempotently`() = runTest {
    val seeder = DatabaseSeeder(database.categoryDao(), database.categoryRuleDao())
    seeder.seedIfEmpty()
    seeder.seedIfEmpty()

    val categories = database.categoryDao().getAllCategories()
    val rules = database.categoryRuleDao().getEnabledRules()

    assertEquals(15, categories.size)
    assertEquals(7, rules.size)
    assertNotNull(database.categoryDao().findByName("Airtime & Data"))
    assertNotNull(database.categoryDao().findByName("Utilities"))
    assertTrue(database.categoryDao().findInternalTransferCategory()?.isInternalTransfer == true)
  }

  @Test
  fun `room preserves BigDecimal precision and enforces deduplication`() = runTest {
    val accountId =
      database.accountDao().insert(
        AccountEntity(
          senderType = SenderType.CBE,
          senderKey = "CBE",
          maskedNumber = "1********5761",
          accountKey = "CBE:1********5761",
          displayName = "CBE main",
          currentBalance = BigDecimal("1192.28"),
          lastBalanceUpdatedAt = 1_700_000_000_000L,
        )
      )

    val rawSmsId =
      database.rawSmsDao().insert(
        RawSmsRecordEntity(
          senderAddress = "CBE",
          body = "Sample CBE SMS",
          receivedAt = 1_700_000_000_000L,
          contentHash = "hash_cbe_1",
          parseStatus = RawSmsParseStatus.PARSED,
        )
      )

    val tx =
      TransactionEntity(
        accountId = accountId,
        amount = BigDecimal("1000.00"),
        fee = BigDecimal("0.50"),
        vatOnFee = BigDecimal("0.08"),
        otherCharges = BigDecimal("0.03"),
        totalDebited = BigDecimal("1000.61"),
        type = TransactionType.TRANSFER_OUT,
        subtype = TransactionSubtype.P2P_TRANSFER,
        source = TransactionSource.SMS,
        balanceAfter = BigDecimal("1192.28"),
        counterpartyName = "Kebede Alemu",
        counterpartyAccount = "1********5687",
        accountMasked = "1********5761",
        referenceId = "v2-hfHCxO8Bx1QgMUhiUlnd",
        dedupeHash = "dedupe_cbe_1",
        timestamp = 1_700_000_000_000L,
        receiptUrl = "https://mbreciept.cbe.com.et/v2-hfHCxO8Bx1QgMUhiUlnd",
        rawSender = "CBE",
        parseConfidence = ParseConfidence.HIGH,
        rawSmsId = rawSmsId,
      )

    val insertedId = database.transactionDao().insert(tx)
    val duplicateId = database.transactionDao().insert(tx.copy(dedupeHash = "dedupe_cbe_duplicate"))

    assertTrue(insertedId > 0L)
    assertEquals(-1L, duplicateId)

    val loaded = database.transactionDao().findById(insertedId)
    assertNotNull(loaded)
    assertEquals(BigDecimal("1000.00"), loaded?.amount)
    assertEquals(BigDecimal("0.50"), loaded?.fee)
    assertEquals(BigDecimal("0.08"), loaded?.vatOnFee)
    assertEquals(BigDecimal("0.03"), loaded?.otherCharges)
    assertEquals(BigDecimal("1000.61"), loaded?.totalDebited)
    assertEquals(BigDecimal("1192.28"), loaded?.balanceAfter)
  }
}
