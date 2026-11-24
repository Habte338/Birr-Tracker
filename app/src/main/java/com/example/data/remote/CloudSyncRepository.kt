package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.core.firebase.OperationType
import com.example.core.firebase.handleFirestoreError
import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.Transaction
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class CloudSyncResult(
  val accountsSynced: Int,
  val transactionsSynced: Int,
)

@Singleton
class CloudSyncRepository @Inject constructor(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth,
) {
  constructor(context: Context) : this(
    db = FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    ),
    auth = FirebaseAuth.getInstance(),
  )

  fun observeCloudAccounts(userId: String): Flow<List<CloudAccount>> =
    db.collection("users")
      .document(userId)
      .collection("accounts")
      .snapshots()
      .map { snapshot ->
        snapshot.toObjects(
          CloudAccount::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        )
      }

  fun observeCloudTransactions(userId: String): Flow<List<CloudTransaction>> =
    db.collection("users")
      .document(userId)
      .collection("transactions")
      .orderBy("occurredAtMillis", Query.Direction.DESCENDING)
      .snapshots()
      .map { snapshot ->
        snapshot.toObjects(
          CloudTransaction::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        )
      }

  suspend fun syncLedgerSnapshot(
    userId: String,
    accounts: List<Account>,
    transactions: List<Transaction>,
    categories: List<Category>,
  ): Result<CloudSyncResult> {
    return try {
      requireSignedInOwner(userId)
      val accountById = accounts.associateBy { it.id }
      val categoryById = categories.associateBy { it.id }

      var accountsSynced = 0
      for (account in accounts) {
        val model = CloudAccount.fromDomain(userId, account)
        val path = "users/$userId/accounts/${model.id}"
        val docRef = db.document(path)
        try {
          val existing = docRef.get().await()
          if (existing.exists()) {
            docRef.update(model.toUpdateMap()).await()
          } else {
            docRef.set(model.toCreateMap()).await()
          }
          accountsSynced++
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          handleFirestoreError(e, OperationType.WRITE, path)
          return Result.failure(e)
        }
      }

      var txSynced = 0
      for (tx in transactions) {
        val accountKey = accountById[tx.accountId]?.accountKey ?: continue
        val categoryName = tx.categoryId?.let { categoryById[it]?.name }
        val model = CloudTransaction.fromDomain(userId, accountKey, categoryName, tx)
        val path = "users/$userId/transactions/${model.id}"
        val docRef = db.document(path)
        try {
          val existing = docRef.get().await()
          if (existing.exists()) {
            docRef.update(model.toUpdateMap()).await()
          } else {
            docRef.set(model.toCreateMap()).await()
          }
          txSynced++
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          handleFirestoreError(e, OperationType.WRITE, path)
          return Result.failure(e)
        }
      }

      Result.success(CloudSyncResult(accountsSynced = accountsSynced, transactionsSynced = txSynced))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "users/$userId")
      Result.failure(e)
    }
  }

  private fun requireSignedInOwner(userId: String) {
    val uid = auth.currentUser?.uid
      ?: error("Please sign in with Google before syncing cloud summaries.")
    check(uid == userId) { "Authenticated user changed; refusing cross-user write." }
  }
}
