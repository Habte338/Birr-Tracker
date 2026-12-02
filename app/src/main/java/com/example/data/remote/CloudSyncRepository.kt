package com.example.data.remote

import com.example.core.firebase.OperationType
import com.example.core.firebase.handleFirestoreError
import com.example.data.local.db.DatabaseSeeder
import com.example.data.local.db.dao.AccountDao
import com.example.data.local.db.dao.BudgetDao
import com.example.data.local.db.dao.CategoryDao
import com.example.data.local.db.dao.CategoryRuleDao
import com.example.data.local.db.dao.LoanDao
import com.example.data.local.db.dao.TransactionDao
import com.example.data.local.db.entity.AccountEntity
import com.example.data.local.db.entity.BudgetEntity
import com.example.data.local.db.entity.CategoryEntity
import com.example.data.local.db.entity.CategoryRuleEntity
import com.example.data.local.db.entity.LoanEntity
import com.example.data.local.db.entity.TransactionEntity
import com.example.data.local.preferences.UserPreferencesRepository
import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.SenderType
import com.example.domain.model.SyncIds
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

data class CloudSyncResult(
  val categoriesSynced: Int = 0,
  val rulesSynced: Int = 0,
  val accountsSynced: Int = 0,
  val transactionsSynced: Int = 0,
  val budgetsSynced: Int = 0,
  val loansSynced: Int = 0,
  val preferencesSynced: Boolean = false,
  val restoredCount: Int = 0,
  val uploadedCount: Int = 0,
  val syncedAtMillis: Long = System.currentTimeMillis(),
)

object CloudSyncGuard {
  suspend fun isSyncEnabled(preferencesRepository: UserPreferencesRepository): Boolean =
    preferencesRepository.cloudSyncEnabled.first()
}

@Singleton
class CloudSyncRepository @Inject constructor(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth,
  private val accountDao: AccountDao,
  private val categoryDao: CategoryDao,
  private val categoryRuleDao: CategoryRuleDao,
  private val transactionDao: TransactionDao,
  private val budgetDao: BudgetDao,
  private val loanDao: LoanDao,
  private val databaseSeeder: DatabaseSeeder,
  private val preferencesRepository: UserPreferencesRepository,
) {
  private val syncMutex = Mutex()

  fun observeLocalPendingSyncCount(): Flow<Int> =
    combine(
      categoryDao.observePendingSyncCount(),
      categoryRuleDao.observePendingSyncCount(),
      accountDao.observePendingSyncCount(),
      transactionDao.observePendingSyncCount(),
      combine(
        budgetDao.observePendingSyncCount(),
        loanDao.observePendingSyncCount(),
      ) { budgets, loans -> budgets + loans },
    ) { categories, rules, accounts, transactions, budgetAndLoans ->
      categories + rules + accounts + transactions + budgetAndLoans
    }

  fun observeCloudCategories(userId: String): Flow<List<CloudCategory>> =
    db.collection("users").document(userId).collection("categories")
      .snapshots()
      .map { snap ->
        snap.toObjects(CloudCategory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
      }

  fun observeCloudRules(userId: String): Flow<List<CloudCategoryRule>> =
    db.collection("users").document(userId).collection("rules")
      .snapshots()
      .map { snap ->
        snap.toObjects(CloudCategoryRule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
      }

  fun observeCloudAccounts(userId: String): Flow<List<CloudAccount>> =
    db.collection("users").document(userId).collection("accounts")
      .snapshots()
      .map { snap ->
        snap.toObjects(CloudAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
      }

  fun observeCloudTransactions(userId: String): Flow<List<CloudTransaction>> =
    db.collection("users").document(userId).collection("transactions")
      .orderBy("occurredAtMillis", Query.Direction.DESCENDING)
      .snapshots()
      .map { snap ->
        snap.toObjects(CloudTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
      }

  fun observeCloudBudgets(userId: String): Flow<List<CloudBudget>> =
    db.collection("users").document(userId).collection("budgets")
      .snapshots()
      .map { snap ->
        snap.toObjects(CloudBudget::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
      }

  fun observeCloudLoans(userId: String): Flow<List<CloudLoan>> =
    db.collection("users").document(userId).collection("loans")
      .snapshots()
      .map { snap ->
        snap.toObjects(CloudLoan::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
      }

  fun observeCloudPreferences(userId: String): Flow<CloudProfilePreferences?> =
    db.collection("users").document(userId).collection("profile").document("preferences")
      .snapshots()
      .map { snap ->
        if (snap.exists()) {
          snap.toObject(CloudProfilePreferences::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } else {
          null
        }
      }

  /**
   * Full dependency-ordered two-way sync and fresh-install restore:
   * Categories -> Accounts -> Rules -> Budgets -> Loans -> Transactions -> Preferences.
   */
  suspend fun syncAndRestoreLedger(userId: String): Result<CloudSyncResult> =
    syncMutex.withLock {
      if (!CloudSyncGuard.isSyncEnabled(preferencesRepository)) {
        return@withLock Result.success(
          CloudSyncResult(syncedAtMillis = preferencesRepository.lastCloudSyncAtMillis.first())
        )
      }
      runSyncGuarded("users/$userId") {
        requireSignedInOwner(userId)
        databaseSeeder.seedIfEmpty()

        val now = System.currentTimeMillis()
        var restoredCount = 0
        var uploadedCount = 0

        // 1. Categories
        val catResult = syncCategoriesInternal(userId, now)
        restoredCount += catResult.restored
        uploadedCount += catResult.uploaded

        // Build fresh Category ID <-> SyncId lookup maps after merge
        val allLocalCategories = categoryDao.getAllCategoriesIncludingDeleted()
        val categoryIdBySyncId = mutableMapOf<String, Long>()
        val categorySyncIdByLocalId = mutableMapOf<Long, String>()
        val categoryByLocalId = mutableMapOf<Long, Category>()
        val categoryIdByNameLower = mutableMapOf<String, Long>()
        for (entity in allLocalCategories) {
          val sid = entity.syncId.ifBlank { SyncIds.categorySyncId(entity.name) }
          categoryIdBySyncId[sid] = entity.id
          categorySyncIdByLocalId[entity.id] = sid
          categoryByLocalId[entity.id] = entity.toDomain()
          categoryIdByNameLower[entity.name.trim().lowercase()] = entity.id
        }

        // 2. Accounts
        val accResult = syncAccountsInternal(userId, now)
        restoredCount += accResult.restored
        uploadedCount += accResult.uploaded

        val allLocalAccounts = accountDao.getAllAccountsIncludingDeleted()
        val accountIdByKey = mutableMapOf<String, Long>()
        val accountKeyByLocalId = mutableMapOf<Long, String>()
        for (entity in allLocalAccounts) {
          accountIdByKey[entity.accountKey] = entity.id
          accountKeyByLocalId[entity.id] = entity.accountKey
        }

        // 3. Category Rules
        val ruleResult =
          syncRulesInternal(userId, now, categoryIdBySyncId, categorySyncIdByLocalId)
        restoredCount += ruleResult.restored
        uploadedCount += ruleResult.uploaded

        // 4. Budgets
        val budgetResult =
          syncBudgetsInternal(userId, now, categoryIdBySyncId, categorySyncIdByLocalId)
        restoredCount += budgetResult.restored
        uploadedCount += budgetResult.uploaded

        // 5. Loans
        val loanResult = syncLoansInternal(userId, now)
        restoredCount += loanResult.restored
        uploadedCount += loanResult.uploaded

        // 6. Transactions
        val txResult =
          syncTransactionsInternal(
            userId = userId,
            syncedAtMillis = now,
            accountIdByKey = accountIdByKey,
            accountKeyByLocalId = accountKeyByLocalId,
            categoryIdBySyncId = categoryIdBySyncId,
            categoryIdByNameLower = categoryIdByNameLower,
            categorySyncIdByLocalId = categorySyncIdByLocalId,
            categoryByLocalId = categoryByLocalId,
          )
        restoredCount += txResult.restored
        uploadedCount += txResult.uploaded

        // 7. Non-secret Profile Preferences
        val prefsOutcome = syncPreferencesInternal(userId, now)
        if (prefsOutcome.restored > 0) restoredCount++
        if (prefsOutcome.uploaded > 0) uploadedCount++

        preferencesRepository.setLastCloudSyncAtMillis(now)

        CloudSyncResult(
          categoriesSynced = catResult.totalActiveCount,
          rulesSynced = ruleResult.totalActiveCount,
          accountsSynced = accResult.totalActiveCount,
          transactionsSynced = txResult.totalActiveCount,
          budgetsSynced = budgetResult.totalActiveCount,
          loansSynced = loanResult.totalActiveCount,
          preferencesSynced = prefsOutcome.restored > 0 || prefsOutcome.uploaded > 0,
          restoredCount = restoredCount,
          uploadedCount = uploadedCount,
          syncedAtMillis = now,
        )
      }
    }

  /**
   * Incremental push for dirty local changes (`syncPending == 1` or updated DataStore preferences).
   */
  suspend fun pushDirtyChangesOnly(userId: String): Result<CloudSyncResult> =
    syncMutex.withLock {
      if (!CloudSyncGuard.isSyncEnabled(preferencesRepository)) {
        return@withLock Result.success(
          CloudSyncResult(syncedAtMillis = preferencesRepository.lastCloudSyncAtMillis.first())
        )
      }
      runSyncGuarded("users/$userId") {
        requireSignedInOwner(userId)
        val now = System.currentTimeMillis()
        val lastSyncAt = preferencesRepository.lastCloudSyncAtMillis.first()
        val prefsUpdatedAt = preferencesRepository.prefsUpdatedAtMillis.first()

        val dirtyCategories = categoryDao.getAllCategoriesIncludingDeleted().filter { it.syncPending }
        val dirtyAccounts = accountDao.getAllAccountsIncludingDeleted().filter { it.syncPending }
        val dirtyRules = categoryRuleDao.getAllRulesIncludingDeleted().filter { it.syncPending }
        val dirtyBudgets = budgetDao.getAllIncludingDeleted().filter { it.syncPending }
        val dirtyLoans = loanDao.getAllLoansIncludingDeleted().filter { it.syncPending }
        val dirtyTxs = transactionDao.getAllIncludingDeleted().filter { it.syncPending }
        val prefsDirty = prefsUpdatedAt > lastSyncAt

        if (
          dirtyCategories.isEmpty() &&
            dirtyAccounts.isEmpty() &&
            dirtyRules.isEmpty() &&
            dirtyBudgets.isEmpty() &&
            dirtyLoans.isEmpty() &&
            dirtyTxs.isEmpty() &&
            !prefsDirty
        ) {
          return@runSyncGuarded CloudSyncResult(syncedAtMillis = lastSyncAt)
        }

        var uploaded = 0

        for (cat in dirtyCategories) {
          val model = CloudCategory.fromDomain(userId, cat.toDomain())
          upsertDoc(
            docRef = db.collection("users").document(userId).collection("categories").document(model.id),
            createMap = model.toCreateMap(),
            updateMap = model.toUpdateMap(),
          )
          categoryDao.markSynced(cat.id, now)
          uploaded++
        }

        for (acc in dirtyAccounts) {
          val model = CloudAccount.fromDomain(userId, acc.toDomain())
          upsertDoc(
            docRef = db.collection("users").document(userId).collection("accounts").document(model.id),
            createMap = model.toCreateMap(),
            updateMap = model.toUpdateMap(),
          )
          accountDao.markSynced(acc.id, now)
          uploaded++
        }

        val allCategories = categoryDao.getAllCategoriesIncludingDeleted()
        val categorySyncIdByLocalId =
          allCategories.associate { it.id to it.syncId.ifBlank { SyncIds.categorySyncId(it.name) } }
        val categoryByLocalId = allCategories.associate { it.id to it.toDomain() }
        val accountKeyByLocalId =
          accountDao.getAllAccountsIncludingDeleted().associate { it.id to it.accountKey }

        for (rule in dirtyRules) {
          val catSyncId = categorySyncIdByLocalId[rule.categoryId] ?: continue
          val model = CloudCategoryRule.fromDomain(userId, rule.toDomain(), catSyncId)
          upsertDoc(
            docRef = db.collection("users").document(userId).collection("rules").document(model.id),
            createMap = model.toCreateMap(),
            updateMap = model.toUpdateMap(),
          )
          categoryRuleDao.markSynced(rule.id, now)
          uploaded++
        }

        for (budget in dirtyBudgets) {
          val catSyncId = categorySyncIdByLocalId[budget.categoryId] ?: continue
          val normalizedSyncId =
            budget.syncId.takeIf { it.contains("_cat_") && !it.matches(Regex("""^\d{4}-\d{2}_cat_\d+$""")) }
              ?: SyncIds.budgetSyncId(budget.yearMonth, catSyncId)
          if (normalizedSyncId != budget.syncId) {
            budgetDao.upsert(budget.copy(syncId = normalizedSyncId))
          }
          val model =
            CloudBudget.fromDomain(
              userId = userId,
              budget = budget.toDomain().copy(syncId = normalizedSyncId),
              categorySyncId = catSyncId,
            )
          upsertDoc(
            docRef = db.collection("users").document(userId).collection("budgets").document(model.id),
            createMap = model.toCreateMap(),
            updateMap = model.toUpdateMap(),
          )
          budgetDao.markSynced(budget.id, now)
          uploaded++
        }

        for (loan in dirtyLoans) {
          val model = CloudLoan.fromDomain(userId, loan.toDomain())
          upsertDoc(
            docRef = db.collection("users").document(userId).collection("loans").document(model.id),
            createMap = model.toCreateMap(),
            updateMap = model.toUpdateMap(),
          )
          loanDao.markSynced(loan.id, now)
          uploaded++
        }

        for (tx in dirtyTxs) {
          val accountKey = accountKeyByLocalId[tx.accountId] ?: continue
          val catSyncId = tx.categoryId?.let { categorySyncIdByLocalId[it] }
          val catName = tx.categoryId?.let { categoryByLocalId[it]?.name }
          val model = CloudTransaction.fromDomain(userId, accountKey, catSyncId, catName, tx.toDomain())
          upsertDoc(
            docRef = db.collection("users").document(userId).collection("transactions").document(model.id),
            createMap = model.toCreateMap(),
            updateMap = model.toUpdateMap(),
          )
          transactionDao.markSynced(tx.id, now)
          uploaded++
        }

        var prefsUploaded = false
        if (prefsDirty) {
          val prefsOutcome = syncPreferencesInternal(userId, now)
          prefsUploaded = prefsOutcome.uploaded > 0
          if (prefsUploaded) uploaded++
        }

        preferencesRepository.setLastCloudSyncAtMillis(now)

        CloudSyncResult(
          categoriesSynced = dirtyCategories.size,
          rulesSynced = dirtyRules.size,
          accountsSynced = dirtyAccounts.size,
          transactionsSynced = dirtyTxs.size,
          budgetsSynced = dirtyBudgets.size,
          loansSynced = dirtyLoans.size,
          preferencesSynced = prefsUploaded,
          uploadedCount = uploaded,
          syncedAtMillis = now,
        )
      }
    }

  /**
   * Applies incoming real-time snapshot updates to the local Room database using LWW.
   */
  suspend fun applyRemoteSnapshotsToLocal(
    userId: String,
    remoteCategories: List<CloudCategory>? = null,
    remoteAccounts: List<CloudAccount>? = null,
    remoteRules: List<CloudCategoryRule>? = null,
    remoteBudgets: List<CloudBudget>? = null,
    remoteLoans: List<CloudLoan>? = null,
    remoteTransactions: List<CloudTransaction>? = null,
    remotePreferences: CloudProfilePreferences? = null,
  ): Result<Int> =
    syncMutex.withLock {
      runSyncGuarded("users/$userId") {
        requireSignedInOwner(userId)
        var applied = 0

        if (remoteCategories != null) {
          applied += applyRemoteCategoriesOnly(remoteCategories)
        }
        if (remoteAccounts != null) {
          applied += applyRemoteAccountsOnly(remoteAccounts)
        }

        val allCats = categoryDao.getAllCategoriesIncludingDeleted()
        val categoryIdBySyncId =
          allCats.associate { it.syncId.ifBlank { SyncIds.categorySyncId(it.name) } to it.id }
        val categoryIdByNameLower = allCats.associate { it.name.trim().lowercase() to it.id }
        val accountIdByKey =
          accountDao.getAllAccountsIncludingDeleted().associate { it.accountKey to it.id }

        if (remoteRules != null) {
          applied += applyRemoteRulesOnly(remoteRules, categoryIdBySyncId)
        }
        if (remoteBudgets != null) {
          applied += applyRemoteBudgetsOnly(remoteBudgets, categoryIdBySyncId)
        }
        if (remoteLoans != null) {
          applied += applyRemoteLoansOnly(remoteLoans)
        }
        if (remoteTransactions != null) {
          applied +=
            applyRemoteTransactionsOnly(
              remoteTransactions,
              accountIdByKey.toMutableMap(),
              categoryIdBySyncId,
              categoryIdByNameLower,
            )
        }
        if (remotePreferences != null) {
          val localPrefsTs = preferencesRepository.prefsUpdatedAtMillis.first()
          if (remotePreferences.clientUpdatedAtMillis > localPrefsTs) {
            applyCloudPreferences(remotePreferences)
            applied++
          }
        }
        applied
      }
    }

  private suspend fun syncCategoriesInternal(userId: String, syncedAtMillis: Long): MergeCounter {
    val colRef = db.collection("users").document(userId).collection("categories")
    val snap = colRef.get().await()
    val remoteDocs = snap.documents
    val remoteBySyncId = mutableMapOf<String, Pair<DocumentSnapshot, CloudCategory>>()
    val remoteByNameLower = mutableMapOf<String, Pair<DocumentSnapshot, CloudCategory>>()
    for (doc in remoteDocs) {
      val item = doc.toObject(CloudCategory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: continue
      val sid = item.syncId.ifBlank { doc.id }
      remoteBySyncId[sid] = doc to item
      remoteByNameLower[item.name.trim().lowercase()] = doc to item
    }

    val localList = categoryDao.getAllCategoriesIncludingDeleted()
    val matchedRemoteIds = mutableSetOf<String>()
    var restored = 0
    var uploaded = 0

    for (local in localList) {
      val localSyncId = local.syncId.ifBlank { SyncIds.categorySyncId(local.name) }
      val remotePair =
        remoteBySyncId[localSyncId] ?: remoteByNameLower[local.name.trim().lowercase()]
      val decision =
        CloudSyncMerger.decideLww(
          localUpdatedAtMillis = local.clientUpdatedAtMillis,
          localSyncPending = local.syncPending,
          remoteUpdatedAtMillis = remotePair?.second?.clientUpdatedAtMillis,
        )
      if (remotePair != null) matchedRemoteIds += remotePair.first.id

      when (decision) {
        LwwDecision.APPLY_REMOTE -> {
          val (doc, remote) = remotePair!!
          val domain = CloudSyncMerger.toDomainCategory(remote, localId = local.id)
          categoryDao.update(CategoryEntity.fromDomain(domain))
          restored++
        }
        LwwDecision.PUSH_LOCAL -> {
          val effectiveSyncId = remotePair?.second?.syncId?.ifBlank { remotePair.first.id } ?: localSyncId
          if (effectiveSyncId != local.syncId) {
            categoryDao.update(local.copy(syncId = effectiveSyncId))
          }
          val model =
            CloudCategory.fromDomain(userId, local.toDomain().copy(syncId = effectiveSyncId))
          if (remotePair != null) {
            remotePair.first.reference.update(model.toUpdateMap()).await()
          } else {
            colRef.document(model.id).set(model.toCreateMap()).await()
          }
          categoryDao.markSynced(local.id, syncedAtMillis)
          uploaded++
        }
        LwwDecision.ALREADY_IN_SYNC -> {
          if (local.syncPending) categoryDao.markSynced(local.id, syncedAtMillis)
        }
      }
    }

    for (doc in remoteDocs) {
      if (doc.id in matchedRemoteIds) continue
      val remote = doc.toObject(CloudCategory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: continue
      val domain = CloudSyncMerger.toDomainCategory(remote)
      val existingByName = categoryDao.findByName(domain.name)
      if (existingByName != null) {
        if (domain.clientUpdatedAtMillis > existingByName.clientUpdatedAtMillis) {
          categoryDao.update(CategoryEntity.fromDomain(domain.copy(id = existingByName.id)))
          restored++
        }
      } else {
        val insertedId = categoryDao.insert(CategoryEntity.fromDomain(domain))
        if (insertedId == -1L) {
          categoryDao.findByName(domain.name)?.let {
            categoryDao.update(CategoryEntity.fromDomain(domain.copy(id = it.id)))
          }
        }
        restored++
      }
    }

    val activeCount = categoryDao.count()
    return MergeCounter(restored = restored, uploaded = uploaded, totalActiveCount = activeCount)
  }

  private suspend fun syncAccountsInternal(userId: String, syncedAtMillis: Long): MergeCounter {
    val colRef = db.collection("users").document(userId).collection("accounts")
    val snap = colRef.get().await()
    val remoteDocs = snap.documents
    val remoteByKey = mutableMapOf<String, Pair<DocumentSnapshot, CloudAccount>>()
    val remoteBySyncId = mutableMapOf<String, Pair<DocumentSnapshot, CloudAccount>>()
    for (doc in remoteDocs) {
      val item = doc.toObject(CloudAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: continue
      val sid = item.syncId.ifBlank { doc.id }
      remoteByKey[item.accountKey] = doc to item
      remoteBySyncId[sid] = doc to item
    }

    val localList = accountDao.getAllAccountsIncludingDeleted()
    val matchedRemoteIds = mutableSetOf<String>()
    var restored = 0
    var uploaded = 0

    for (local in localList) {
      val localSyncId = local.syncId.ifBlank { SyncIds.accountSyncId(local.accountKey) }
      val remotePair = remoteByKey[local.accountKey] ?: remoteBySyncId[localSyncId]
      val decision =
        CloudSyncMerger.decideLww(
          localUpdatedAtMillis = local.clientUpdatedAtMillis,
          localSyncPending = local.syncPending,
          remoteUpdatedAtMillis = remotePair?.second?.clientUpdatedAtMillis,
        )
      if (remotePair != null) matchedRemoteIds += remotePair.first.id

      when (decision) {
        LwwDecision.APPLY_REMOTE -> {
          val remote = remotePair!!.second
          val domain = CloudSyncMerger.toDomainAccount(remote, localId = local.id)
          accountDao.update(AccountEntity.fromDomain(domain).copy(senderKey = local.senderKey))
          restored++
        }
        LwwDecision.PUSH_LOCAL -> {
          val existingSyncId = remotePair?.second?.syncId?.takeIf { it.isNotBlank() } ?: localSyncId
          val model =
            CloudAccount.fromDomain(userId, local.toDomain().copy(syncId = existingSyncId))
          if (remotePair != null) {
            remotePair.first.reference.update(model.toUpdateMap()).await()
          } else {
            colRef.document(model.id).set(model.toCreateMap()).await()
          }
          accountDao.markSynced(local.id, syncedAtMillis)
          uploaded++
        }
        LwwDecision.ALREADY_IN_SYNC -> {
          if (local.syncPending) accountDao.markSynced(local.id, syncedAtMillis)
        }
      }
    }

    for (doc in remoteDocs) {
      if (doc.id in matchedRemoteIds) continue
      val remote = doc.toObject(CloudAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: continue
      val domain = CloudSyncMerger.toDomainAccount(remote)
      val existing = accountDao.findByAccountKey(domain.accountKey)
      if (existing != null) {
        if (domain.clientUpdatedAtMillis > existing.clientUpdatedAtMillis) {
          accountDao.update(
            AccountEntity.fromDomain(domain.copy(id = existing.id)).copy(senderKey = existing.senderKey)
          )
          restored++
        }
      } else {
        accountDao.insert(AccountEntity.fromDomain(domain))
        restored++
      }
    }

    return MergeCounter(restored = restored, uploaded = uploaded, totalActiveCount = accountDao.count())
  }

  private suspend fun syncRulesInternal(
    userId: String,
    syncedAtMillis: Long,
    categoryIdBySyncId: Map<String, Long>,
    categorySyncIdByLocalId: Map<Long, String>,
  ): MergeCounter {
    val colRef = db.collection("users").document(userId).collection("rules")
    val snap = colRef.get().await()
    val remoteDocs = snap.documents
    val remoteBySyncId = mutableMapOf<String, Pair<DocumentSnapshot, CloudCategoryRule>>()
    val remoteBySignature = mutableMapOf<String, Pair<DocumentSnapshot, CloudCategoryRule>>()
    for (doc in remoteDocs) {
      val item = doc.toObject(CloudCategoryRule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: continue
      val sid = item.syncId.ifBlank { doc.id }
      remoteBySyncId[sid] = doc to item
      remoteBySignature["${item.matchType}:${item.pattern.trim().lowercase()}"] = doc to item
    }

    val localList = categoryRuleDao.getAllRulesIncludingDeleted()
    val matchedRemoteIds = mutableSetOf<String>()
    var restored = 0
    var uploaded = 0

    for (local in localList) {
      val localSyncId = local.syncId.ifBlank { SyncIds.ruleSyncId(local.matchType, local.pattern) }
      val sig = "${local.matchType.name}:${local.pattern.trim().lowercase()}"
      val remotePair = remoteBySyncId[localSyncId] ?: remoteBySignature[sig]
      val decision =
        CloudSyncMerger.decideLww(
          localUpdatedAtMillis = local.clientUpdatedAtMillis,
          localSyncPending = local.syncPending,
          remoteUpdatedAtMillis = remotePair?.second?.clientUpdatedAtMillis,
        )
      if (remotePair != null) matchedRemoteIds += remotePair.first.id

      when (decision) {
        LwwDecision.APPLY_REMOTE -> {
          val remote = remotePair!!.second
          val targetCatId = categoryIdBySyncId[remote.categorySyncId] ?: continue
          val domain =
            CloudSyncMerger.toDomainRule(remote, resolvedCategoryId = targetCatId, localId = local.id)
          categoryRuleDao.update(CategoryRuleEntity.fromDomain(domain))
          restored++
        }
        LwwDecision.PUSH_LOCAL -> {
          val catSyncId = categorySyncIdByLocalId[local.categoryId] ?: continue
          val model = CloudCategoryRule.fromDomain(userId, local.toDomain(), catSyncId)
          if (remotePair != null) {
            remotePair.first.reference.update(model.toUpdateMap()).await()
          } else {
            colRef.document(model.id).set(model.toCreateMap()).await()
          }
          categoryRuleDao.markSynced(local.id, syncedAtMillis)
          uploaded++
        }
        LwwDecision.ALREADY_IN_SYNC -> {
          if (local.syncPending) categoryRuleDao.markSynced(local.id, syncedAtMillis)
        }
      }
    }

    for (doc in remoteDocs) {
      if (doc.id in matchedRemoteIds) continue
      val remote = doc.toObject(CloudCategoryRule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: continue
      val targetCatId = categoryIdBySyncId[remote.categorySyncId] ?: continue
      val domain = CloudSyncMerger.toDomainRule(remote, resolvedCategoryId = targetCatId)
      val existing = categoryRuleDao.findMatchingRule(domain.pattern, domain.matchType)
      if (existing != null) {
        if (domain.clientUpdatedAtMillis > existing.clientUpdatedAtMillis) {
          categoryRuleDao.update(CategoryRuleEntity.fromDomain(domain.copy(id = existing.id)))
          restored++
        }
      } else {
        categoryRuleDao.insert(CategoryRuleEntity.fromDomain(domain))
        restored++
      }
    }

    return MergeCounter(restored = restored, uploaded = uploaded, totalActiveCount = categoryRuleDao.count())
  }

  private suspend fun syncBudgetsInternal(
    userId: String,
    syncedAtMillis: Long,
    categoryIdBySyncId: Map<String, Long>,
    categorySyncIdByLocalId: Map<Long, String>,
  ): MergeCounter {
    val colRef = db.collection("users").document(userId).collection("budgets")
    val snap = colRef.get().await()
    val remoteDocs = snap.documents
    val remoteBySyncId = mutableMapOf<String, Pair<DocumentSnapshot, CloudBudget>>()
    val remoteByCatMonth = mutableMapOf<Pair<Long, String>, Pair<DocumentSnapshot, CloudBudget>>()
    for (doc in remoteDocs) {
      val item = doc.toObject(CloudBudget::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: continue
      val sid = item.syncId.ifBlank { doc.id }
      remoteBySyncId[sid] = doc to item
      categoryIdBySyncId[item.categorySyncId]?.let { catId ->
        remoteByCatMonth[catId to item.yearMonth] = doc to item
      }
    }

    val localList = budgetDao.getAllIncludingDeleted()
    val matchedRemoteIds = mutableSetOf<String>()
    var restored = 0
    var uploaded = 0

    for (local in localList) {
      val catSyncId = categorySyncIdByLocalId[local.categoryId] ?: continue
      val canonicalSyncId = SyncIds.budgetSyncId(local.yearMonth, catSyncId)
      val remotePair =
        remoteBySyncId[local.syncId]
          ?: remoteBySyncId[canonicalSyncId]
          ?: remoteByCatMonth[local.categoryId to local.yearMonth]
      val decision =
        CloudSyncMerger.decideLww(
          localUpdatedAtMillis = local.clientUpdatedAtMillis,
          localSyncPending = local.syncPending,
          remoteUpdatedAtMillis = remotePair?.second?.clientUpdatedAtMillis,
        )
      if (remotePair != null) matchedRemoteIds += remotePair.first.id

      when (decision) {
        LwwDecision.APPLY_REMOTE -> {
          val remote = remotePair!!.second
          val domain =
            CloudSyncMerger.toDomainBudget(remote, resolvedCategoryId = local.categoryId, localId = local.id)
              ?: continue
          budgetDao.upsert(BudgetEntity.fromDomain(domain))
          restored++
        }
        LwwDecision.PUSH_LOCAL -> {
          val effectiveSyncId = remotePair?.second?.syncId?.ifBlank { remotePair.first.id } ?: canonicalSyncId
          if (effectiveSyncId != local.syncId) {
            budgetDao.upsert(local.copy(syncId = effectiveSyncId))
          }
          val model =
            CloudBudget.fromDomain(
              userId = userId,
              budget = local.toDomain().copy(syncId = effectiveSyncId),
              categorySyncId = catSyncId,
            )
          if (remotePair != null) {
            remotePair.first.reference.update(model.toUpdateMap()).await()
          } else {
            colRef.document(model.id).set(model.toCreateMap()).await()
          }
          budgetDao.markSynced(local.id, syncedAtMillis)
          uploaded++
        }
        LwwDecision.ALREADY_IN_SYNC -> {
          if (local.syncPending) budgetDao.markSynced(local.id, syncedAtMillis)
        }
      }
    }

    for (doc in remoteDocs) {
      if (doc.id in matchedRemoteIds) continue
      val remote = doc.toObject(CloudBudget::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: continue
      val targetCatId = categoryIdBySyncId[remote.categorySyncId] ?: continue
      val domain = CloudSyncMerger.toDomainBudget(remote, resolvedCategoryId = targetCatId) ?: continue
      val existing = budgetDao.findByCategoryAndMonth(targetCatId, domain.yearMonth)
      if (existing != null) {
        if (domain.clientUpdatedAtMillis > existing.clientUpdatedAtMillis) {
          budgetDao.upsert(BudgetEntity.fromDomain(domain.copy(id = existing.id)))
          restored++
        }
      } else {
        budgetDao.upsert(BudgetEntity.fromDomain(domain))
        restored++
      }
    }

    return MergeCounter(restored = restored, uploaded = uploaded, totalActiveCount = budgetDao.count())
  }

  private suspend fun syncLoansInternal(userId: String, syncedAtMillis: Long): MergeCounter {
    val colRef = db.collection("users").document(userId).collection("loans")
    val snap = colRef.get().await()
    val remoteDocs = snap.documents
    val remoteBySyncId = mutableMapOf<String, Pair<DocumentSnapshot, CloudLoan>>()
    for (doc in remoteDocs) {
      val item = doc.toObject(CloudLoan::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: continue
      val sid = item.syncId.ifBlank { doc.id }
      remoteBySyncId[sid] = doc to item
    }

    val localList = loanDao.getAllLoansIncludingDeleted()
    val matchedRemoteIds = mutableSetOf<String>()
    var restored = 0
    var uploaded = 0

    for (local in localList) {
      val localSyncId = local.syncId.ifBlank { "loan_${local.id}" }
      val remotePair = remoteBySyncId[localSyncId]
      val decision =
        CloudSyncMerger.decideLww(
          localUpdatedAtMillis = local.clientUpdatedAtMillis,
          localSyncPending = local.syncPending,
          remoteUpdatedAtMillis = remotePair?.second?.clientUpdatedAtMillis,
        )
      if (remotePair != null) matchedRemoteIds += remotePair.first.id

      when (decision) {
        LwwDecision.APPLY_REMOTE -> {
          val remote = remotePair!!.second
          val domain = CloudSyncMerger.toDomainLoan(remote, localId = local.id) ?: continue
          loanDao.insert(LoanEntity.fromDomain(domain))
          restored++
        }
        LwwDecision.PUSH_LOCAL -> {
          val model = CloudLoan.fromDomain(userId, local.toDomain().copy(syncId = localSyncId))
          if (remotePair != null) {
            remotePair.first.reference.update(model.toUpdateMap()).await()
          } else {
            colRef.document(model.id).set(model.toCreateMap()).await()
          }
          loanDao.markSynced(local.id, syncedAtMillis)
          uploaded++
        }
        LwwDecision.ALREADY_IN_SYNC -> {
          if (local.syncPending) loanDao.markSynced(local.id, syncedAtMillis)
        }
      }
    }

    for (doc in remoteDocs) {
      if (doc.id in matchedRemoteIds) continue
      val remote = doc.toObject(CloudLoan::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: continue
      val domain = CloudSyncMerger.toDomainLoan(remote) ?: continue
      val existing = loanDao.findBySyncId(domain.syncId)
      if (existing != null) {
        if (domain.clientUpdatedAtMillis > existing.clientUpdatedAtMillis) {
          loanDao.insert(LoanEntity.fromDomain(domain.copy(id = existing.id)))
          restored++
        }
      } else {
        loanDao.insert(LoanEntity.fromDomain(domain))
        restored++
      }
    }

    val activeLoansCount = loanDao.getAllLoansIncludingDeleted().count { it.deletedAtMillis == null }
    return MergeCounter(restored = restored, uploaded = uploaded, totalActiveCount = activeLoansCount)
  }

  private suspend fun syncTransactionsInternal(
    userId: String,
    syncedAtMillis: Long,
    accountIdByKey: MutableMap<String, Long>,
    accountKeyByLocalId: MutableMap<Long, String>,
    categoryIdBySyncId: Map<String, Long>,
    categoryIdByNameLower: Map<String, Long>,
    categorySyncIdByLocalId: Map<Long, String>,
    categoryByLocalId: Map<Long, Category>,
  ): MergeCounter {
    val colRef = db.collection("users").document(userId).collection("transactions")
    val snap = colRef.get().await()
    val remoteDocs = snap.documents
    val remoteBySyncId = mutableMapOf<String, Pair<DocumentSnapshot, CloudTransaction>>()
    val remoteByDedupeHash = mutableMapOf<String, Pair<DocumentSnapshot, CloudTransaction>>()
    val remoteByReference = mutableMapOf<String, Pair<DocumentSnapshot, CloudTransaction>>()
    for (doc in remoteDocs) {
      val item = doc.toObject(CloudTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: continue
      val sid = item.syncId.ifBlank { doc.id }
      remoteBySyncId[sid] = doc to item
      if (item.dedupeHash.isNotBlank()) remoteByDedupeHash[item.dedupeHash] = doc to item
      item.referenceId?.takeIf { it.isNotBlank() }?.let { ref -> remoteByReference[ref] = doc to item }
    }

    val localList = transactionDao.getAllIncludingDeleted()
    val matchedRemoteIds = mutableSetOf<String>()
    var restored = 0
    var uploaded = 0

    for (local in localList) {
      val localSyncId = local.syncId.ifBlank { SyncIds.transactionSyncId(local.dedupeHash) }
      val remotePair =
        remoteBySyncId[localSyncId]
          ?: remoteByDedupeHash[local.dedupeHash]
          ?: local.referenceId?.takeIf { it.isNotBlank() }?.let { remoteByReference[it] }
      val decision =
        CloudSyncMerger.decideLww(
          localUpdatedAtMillis = local.clientUpdatedAtMillis,
          localSyncPending = local.syncPending,
          remoteUpdatedAtMillis = remotePair?.second?.clientUpdatedAtMillis,
        )
      if (remotePair != null) matchedRemoteIds += remotePair.first.id

      when (decision) {
        LwwDecision.APPLY_REMOTE -> {
          val remote = remotePair!!.second
          val resolvedCatId =
            remote.categorySyncId?.let { categoryIdBySyncId[it] }
              ?: remote.categoryName?.let { categoryIdByNameLower[it.trim().lowercase()] }
          val domain =
            CloudSyncMerger.toDomainTransaction(
              remote = remote,
              resolvedAccountId = local.accountId,
              resolvedCategoryId = resolvedCatId,
              existingLocal = local.toDomain(),
            ) ?: continue
          transactionDao.update(TransactionEntity.fromDomain(domain))
          restored++
        }
        LwwDecision.PUSH_LOCAL -> {
          val accountKey = accountKeyByLocalId[local.accountId] ?: continue
          val catSyncId = local.categoryId?.let { categorySyncIdByLocalId[it] }
          val catName = local.categoryId?.let { categoryByLocalId[it]?.name }
          val existingSyncId = remotePair?.second?.syncId?.takeIf { it.isNotBlank() } ?: localSyncId
          val model =
            CloudTransaction.fromDomain(
              userId = userId,
              accountKey = accountKey,
              categorySyncId = catSyncId,
              categoryName = catName,
              tx = local.toDomain().copy(syncId = existingSyncId),
            )
          if (remotePair != null) {
            remotePair.first.reference.update(model.toUpdateMap()).await()
          } else {
            colRef.document(model.id).set(model.toCreateMap()).await()
          }
          transactionDao.markSynced(local.id, syncedAtMillis)
          uploaded++
        }
        LwwDecision.ALREADY_IN_SYNC -> {
          if (local.syncPending) transactionDao.markSynced(local.id, syncedAtMillis)
        }
      }
    }

    for (doc in remoteDocs) {
      if (doc.id in matchedRemoteIds) continue
      val remote = doc.toObject(CloudTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: continue
      val resolvedAccountId =
        ensureAccountIdForRemoteTx(remote.accountKey, accountIdByKey, accountKeyByLocalId)
      val resolvedCatId =
        remote.categorySyncId?.let { categoryIdBySyncId[it] }
          ?: remote.categoryName?.let { categoryIdByNameLower[it.trim().lowercase()] }
      val domain =
        CloudSyncMerger.toDomainTransaction(
          remote = remote,
          resolvedAccountId = resolvedAccountId,
          resolvedCategoryId = resolvedCatId,
          existingLocal = null,
        ) ?: continue
      val existing =
        transactionDao.findByDedupeHash(domain.dedupeHash)
          ?: domain.referenceId?.let { transactionDao.findByReferenceId(it) }
      if (existing != null) {
        if (domain.clientUpdatedAtMillis > existing.clientUpdatedAtMillis) {
          transactionDao.update(
            TransactionEntity.fromDomain(domain.copy(id = existing.id, rawSmsId = existing.rawSmsId))
          )
          restored++
        }
      } else {
        transactionDao.insert(TransactionEntity.fromDomain(domain))
        restored++
      }
    }

    return MergeCounter(restored = restored, uploaded = uploaded, totalActiveCount = transactionDao.count())
  }

  private suspend fun syncPreferencesInternal(userId: String, syncedAtMillis: Long): MergeCounter {
    val docRef = db.collection("users").document(userId).collection("profile").document("preferences")
    val snap = docRef.get().await()
    val remote =
      if (snap.exists()) {
        snap.toObject(CloudProfilePreferences::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
      } else {
        null
      }

    val localUpdatedAt = preferencesRepository.prefsUpdatedAtMillis.first()
    val senderConfig = preferencesRepository.senderConfiguration.first()
    val identity = preferencesRepository.userIdentityConfig.first()
    val security = preferencesRepository.securitySettings.first()
    val notifications = preferencesRepository.notificationSettings.first()

    val hasMeaningfulLocalPrefs =
      localUpdatedAt > 0L ||
        identity.ownPhoneNumbers.isNotEmpty() ||
        identity.ownNameAliases.isNotEmpty()

    return when {
      remote != null && remote.clientUpdatedAtMillis > localUpdatedAt -> {
        applyCloudPreferences(remote)
        MergeCounter(restored = 1, uploaded = 0, totalActiveCount = 1)
      }
      remote == null || (hasMeaningfulLocalPrefs && localUpdatedAt > remote.clientUpdatedAtMillis) -> {
        val pushTs = localUpdatedAt.coerceAtLeast(if (hasMeaningfulLocalPrefs) syncedAtMillis else 1L)
        val model =
          CloudProfilePreferences(
            userId = userId,
            telebirrSenders = senderConfig.telebirrSenders.toList(),
            boaSenders = senderConfig.boaSenders.toList(),
            cbeSenders = senderConfig.cbeSenders.toList(),
            ownPhoneNumbers = identity.ownPhoneNumbers.toList(),
            ownNameAliases = identity.ownNameAliases.toList(),
            themeMode = security.themeMode.storageKey,
            appLanguage = security.appLanguage.storageKey,
            balanceMasked = security.balanceMasked,
            maskedBalanceKeys = security.maskedBalanceKeys.toList(),
            revealedBalanceKeys = security.revealedBalanceKeys.toList(),
            autoScanOnOpenEnabled = notifications.autoScanOnOpenEnabled,
            transactionAlertsEnabled = notifications.transactionAlertsEnabled,
            dailySummaryEnabled = notifications.dailySummaryEnabled,
            weeklySummaryEnabled = notifications.weeklySummaryEnabled,
            monthlySummaryEnabled = notifications.monthlySummaryEnabled,
            weeklyLoanRemindersEnabled = notifications.weeklyLoanRemindersEnabled,
            clientUpdatedAtMillis = pushTs,
          )
        if (snap.exists()) {
          docRef.update(model.toUpdateMap()).await()
        } else {
          docRef.set(model.toCreateMap()).await()
        }
        MergeCounter(restored = 0, uploaded = 1, totalActiveCount = 1)
      }
      else -> MergeCounter(restored = 0, uploaded = 0, totalActiveCount = 1)
    }
  }

  private suspend fun applyCloudPreferences(remote: CloudProfilePreferences) {
    preferencesRepository.applyCloudPreferencesSnapshot(
      telebirrSenders = remote.telebirrSenders.toSet(),
      boaSenders = remote.boaSenders.toSet(),
      cbeSenders = remote.cbeSenders.toSet(),
      ownPhoneNumbers = remote.ownPhoneNumbers.toSet(),
      ownNameAliases = remote.ownNameAliases.toSet(),
      themeModeKey = remote.themeMode,
      appLanguageKey = remote.appLanguage,
      balanceMasked = remote.balanceMasked,
      maskedBalanceKeys = remote.maskedBalanceKeys.toSet(),
      revealedBalanceKeys = remote.revealedBalanceKeys.toSet(),
      autoScanOnOpenEnabled = remote.autoScanOnOpenEnabled,
      transactionAlertsEnabled = remote.transactionAlertsEnabled,
      dailySummaryEnabled = remote.dailySummaryEnabled,
      weeklySummaryEnabled = remote.weeklySummaryEnabled,
      monthlySummaryEnabled = remote.monthlySummaryEnabled,
      weeklyLoanRemindersEnabled = remote.weeklyLoanRemindersEnabled,
      clientUpdatedAtMillis = remote.clientUpdatedAtMillis.coerceAtLeast(1L),
    )
  }

  private suspend fun applyRemoteCategoriesOnly(remoteCategories: List<CloudCategory>): Int {
    var applied = 0
    for (remote in remoteCategories) {
      val domain = CloudSyncMerger.toDomainCategory(remote)
      val existing =
        categoryDao.findBySyncId(domain.syncId) ?: categoryDao.findByName(domain.name)
      if (existing != null) {
        if (domain.clientUpdatedAtMillis > existing.clientUpdatedAtMillis) {
          categoryDao.update(CategoryEntity.fromDomain(domain.copy(id = existing.id)))
          applied++
        }
      } else {
        categoryDao.insert(CategoryEntity.fromDomain(domain))
        applied++
      }
    }
    return applied
  }

  private suspend fun applyRemoteAccountsOnly(remoteAccounts: List<CloudAccount>): Int {
    var applied = 0
    for (remote in remoteAccounts) {
      val domain = CloudSyncMerger.toDomainAccount(remote)
      val existing =
        accountDao.findByAccountKey(domain.accountKey) ?: accountDao.findBySyncId(domain.syncId)
      if (existing != null) {
        if (domain.clientUpdatedAtMillis > existing.clientUpdatedAtMillis) {
          accountDao.update(
            AccountEntity.fromDomain(domain.copy(id = existing.id)).copy(senderKey = existing.senderKey)
          )
          applied++
        }
      } else {
        accountDao.insert(AccountEntity.fromDomain(domain))
        applied++
      }
    }
    return applied
  }

  private suspend fun applyRemoteRulesOnly(
    remoteRules: List<CloudCategoryRule>,
    categoryIdBySyncId: Map<String, Long>,
  ): Int {
    var applied = 0
    for (remote in remoteRules) {
      val catId = categoryIdBySyncId[remote.categorySyncId] ?: continue
      val domain = CloudSyncMerger.toDomainRule(remote, resolvedCategoryId = catId)
      val existing =
        categoryRuleDao.findBySyncId(domain.syncId)
          ?: categoryRuleDao.findMatchingRule(domain.pattern, domain.matchType)
      if (existing != null) {
        if (domain.clientUpdatedAtMillis > existing.clientUpdatedAtMillis) {
          categoryRuleDao.update(CategoryRuleEntity.fromDomain(domain.copy(id = existing.id)))
          applied++
        }
      } else {
        categoryRuleDao.insert(CategoryRuleEntity.fromDomain(domain))
        applied++
      }
    }
    return applied
  }

  private suspend fun applyRemoteBudgetsOnly(
    remoteBudgets: List<CloudBudget>,
    categoryIdBySyncId: Map<String, Long>,
  ): Int {
    var applied = 0
    for (remote in remoteBudgets) {
      val catId = categoryIdBySyncId[remote.categorySyncId] ?: continue
      val domain = CloudSyncMerger.toDomainBudget(remote, resolvedCategoryId = catId) ?: continue
      val existing =
        budgetDao.findBySyncId(domain.syncId)
          ?: budgetDao.findByCategoryAndMonth(catId, domain.yearMonth)
      if (existing != null) {
        if (domain.clientUpdatedAtMillis > existing.clientUpdatedAtMillis) {
          budgetDao.upsert(BudgetEntity.fromDomain(domain.copy(id = existing.id)))
          applied++
        }
      } else {
        budgetDao.upsert(BudgetEntity.fromDomain(domain))
        applied++
      }
    }
    return applied
  }

  private suspend fun applyRemoteLoansOnly(remoteLoans: List<CloudLoan>): Int {
    var applied = 0
    for (remote in remoteLoans) {
      val domain = CloudSyncMerger.toDomainLoan(remote) ?: continue
      val existing = loanDao.findBySyncId(domain.syncId)
      if (existing != null) {
        if (domain.clientUpdatedAtMillis > existing.clientUpdatedAtMillis) {
          loanDao.insert(LoanEntity.fromDomain(domain.copy(id = existing.id)))
          applied++
        }
      } else {
        loanDao.insert(LoanEntity.fromDomain(domain))
        applied++
      }
    }
    return applied
  }

  private suspend fun applyRemoteTransactionsOnly(
    remoteTransactions: List<CloudTransaction>,
    accountIdByKey: MutableMap<String, Long>,
    categoryIdBySyncId: Map<String, Long>,
    categoryIdByNameLower: Map<String, Long>,
  ): Int {
    var applied = 0
    for (remote in remoteTransactions) {
      val accountId =
        accountIdByKey[remote.accountKey]
          ?: ensureAccountIdForRemoteTx(remote.accountKey, accountIdByKey, mutableMapOf())
      val catId =
        remote.categorySyncId?.let { categoryIdBySyncId[it] }
          ?: remote.categoryName?.let { categoryIdByNameLower[it.trim().lowercase()] }
      val existing =
        transactionDao.findByDedupeHash(remote.dedupeHash)
          ?: remote.referenceId?.takeIf { it.isNotBlank() }?.let { transactionDao.findByReferenceId(it) }
          ?: transactionDao.findBySyncId(remote.syncId)
      val domain =
        CloudSyncMerger.toDomainTransaction(
          remote = remote,
          resolvedAccountId = existing?.accountId ?: accountId,
          resolvedCategoryId = catId,
          existingLocal = existing?.toDomain(),
        ) ?: continue
      if (existing != null) {
        if (domain.clientUpdatedAtMillis > existing.clientUpdatedAtMillis) {
          transactionDao.update(
            TransactionEntity.fromDomain(domain.copy(id = existing.id, rawSmsId = existing.rawSmsId))
          )
          applied++
        }
      } else {
        transactionDao.insert(TransactionEntity.fromDomain(domain))
        applied++
      }
    }
    return applied
  }

  private suspend fun ensureAccountIdForRemoteTx(
    accountKey: String,
    accountIdByKey: MutableMap<String, Long>,
    accountKeyByLocalId: MutableMap<Long, String>,
  ): Long {
    accountIdByKey[accountKey]?.let { return it }
    accountDao.findByAccountKey(accountKey)?.let { found ->
      accountIdByKey[accountKey] = found.id
      accountKeyByLocalId[found.id] = found.accountKey
      return found.id
    }
    val prefix = accountKey.substringBefore(':', "CUSTOM").uppercase()
    val senderType = runCatching { SenderType.valueOf(prefix) }.getOrDefault(SenderType.CUSTOM)
    val masked = accountKey.substringAfter(':', "").takeIf { it.isNotBlank() && it != "DEFAULT" }
    val placeholder =
      AccountEntity(
        senderType = senderType,
        senderKey = prefix,
        maskedNumber = masked,
        accountKey = accountKey,
        displayName = if (prefix == "CASH") "Cash Wallet" else prefix,
        syncId = SyncIds.accountSyncId(accountKey),
        clientUpdatedAtMillis = 1L,
        syncPending = false,
      )
    val insertedId = accountDao.insert(placeholder)
    accountIdByKey[accountKey] = insertedId
    accountKeyByLocalId[insertedId] = accountKey
    return insertedId
  }

  private suspend fun upsertDoc(
    docRef: DocumentReference,
    createMap: Map<String, Any>,
    updateMap: Map<String, Any?>,
  ) {
    val existing = docRef.get().await()
    if (existing.exists()) {
      docRef.update(updateMap).await()
    } else {
      docRef.set(createMap).await()
    }
  }

  private suspend inline fun <T> runSyncGuarded(path: String, crossinline block: suspend () -> T): Result<T> {
    return try {
      Result.success(block())
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  private fun requireSignedInOwner(userId: String) {
    val uid = auth.currentUser?.uid
      ?: error("Please sign in with Google before syncing cloud backup.")
    check(uid == userId) { "Authenticated user changed; refusing cross-user sync." }
  }

  private data class MergeCounter(
    val restored: Int,
    val uploaded: Int,
    val totalActiveCount: Int,
  )
}
