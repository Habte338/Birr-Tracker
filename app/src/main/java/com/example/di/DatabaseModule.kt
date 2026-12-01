package com.example.di

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper
import com.example.core.security.AndroidKeyStoreCipher
import com.example.core.security.DatabasePassphraseProvider
import com.example.core.security.KeystoreDatabasePassphraseProvider
import com.example.core.security.KeystoreKeyManager
import com.example.core.security.MasterKeyCipher
import com.example.data.local.db.BirrTrackerDatabase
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
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

  @Provides
  @Singleton
  fun provideMasterKeyCipher(): MasterKeyCipher = AndroidKeyStoreCipher()

  @Provides
  @Singleton
  fun provideKeystoreKeyManager(
    @ApplicationContext context: Context,
    masterKeyCipher: MasterKeyCipher,
  ): KeystoreKeyManager {
    val keyFile = File(context.noBackupFilesDir, KeystoreKeyManager.KEY_FILE_NAME)
    return KeystoreKeyManager(keyFile = keyFile, masterCipher = masterKeyCipher)
  }

  @Provides
  @Singleton
  fun provideDatabasePassphraseProvider(
    keystoreKeyManager: KeystoreKeyManager,
  ): DatabasePassphraseProvider = KeystoreDatabasePassphraseProvider(keystoreKeyManager)

  @Provides
  @Singleton
  fun provideSupportOpenHelperFactory(
    passphraseProvider: DatabasePassphraseProvider,
  ): SupportSQLiteOpenHelper.Factory? {
    return try {
      System.loadLibrary("sqlcipher")
      val passphrase = passphraseProvider.obtainPassphrase()
      SupportOpenHelperFactory(passphrase)
    } catch (e: Throwable) {
      android.util.Log.w("DatabaseModule", "SQLCipher native library unavailable, falling back to standard SQLite", e)
      null
    }
  }

  @Provides
  @Singleton
  fun provideBirrTrackerDatabase(
    @ApplicationContext context: Context,
    openHelperFactory: SupportSQLiteOpenHelper.Factory?,
  ): BirrTrackerDatabase {
    val builder =
      Room.databaseBuilder(
        context.applicationContext,
        BirrTrackerDatabase::class.java,
        BirrTrackerDatabase.DATABASE_NAME,
      )
    if (openHelperFactory != null) {
      builder.openHelperFactory(openHelperFactory)
    }
    return builder
      .addMigrations(
        BirrTrackerDatabase.MIGRATION_1_2,
        BirrTrackerDatabase.MIGRATION_2_3,
        BirrTrackerDatabase.MIGRATION_3_4,
      )
      .build()
  }

  @Provides fun provideAccountDao(db: BirrTrackerDatabase): AccountDao = db.accountDao()

  @Provides fun provideCategoryDao(db: BirrTrackerDatabase): CategoryDao = db.categoryDao()

  @Provides
  fun provideCategoryRuleDao(db: BirrTrackerDatabase): CategoryRuleDao = db.categoryRuleDao()

  @Provides fun provideRawSmsDao(db: BirrTrackerDatabase): RawSmsDao = db.rawSmsDao()

  @Provides fun provideTransactionDao(db: BirrTrackerDatabase): TransactionDao = db.transactionDao()

  @Provides fun provideBudgetDao(db: BirrTrackerDatabase): BudgetDao = db.budgetDao()

  @Provides fun provideLoanDao(db: BirrTrackerDatabase): LoanDao = db.loanDao()

  @Provides
  fun provideRecurringRuleDao(db: BirrTrackerDatabase): RecurringRuleDao = db.recurringRuleDao()

  @Provides fun provideEqubDao(db: BirrTrackerDatabase): EqubDao = db.equbDao()

  @Provides fun provideSavingsGoalDao(db: BirrTrackerDatabase): SavingsGoalDao = db.savingsGoalDao()

  @Provides
  fun provideTransactionSplitDao(db: BirrTrackerDatabase): TransactionSplitDao =
    db.transactionSplitDao()
}
