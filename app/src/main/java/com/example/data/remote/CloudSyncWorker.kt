package com.example.data.remote

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.core.firebase.unwrapFirestoreError
import com.example.core.logging.SecureLogger
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@HiltWorker
class CloudSyncWorker @AssistedInject constructor(
  @Assisted appContext: Context,
  @Assisted workerParams: WorkerParameters,
  private val cloudSyncRepository: CloudSyncRepository,
  private val auth: FirebaseAuth,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val uid = auth.currentUser?.uid ?: return Result.success()
    val syncResult = cloudSyncRepository.syncAndRestoreLedger(uid)
    return syncResult.fold(
      onSuccess = { Result.success() },
      onFailure = { err ->
        val root = unwrapFirestoreError(err)
        if (isTransientCloudSyncError(root)) {
          SecureLogger.w(TAG, "Cloud sync deferred due to network/transient error", root)
          Result.retry()
        } else {
          SecureLogger.e(TAG, "Cloud sync failed permanently", root)
          Result.failure()
        }
      },
    )
  }

  private companion object {
    const val TAG = "CloudSyncWorker"
  }
}

@Singleton
class CloudSyncScheduler @Inject constructor(
  @param:ApplicationContext private val context: Context,
) {
  fun enqueueConnectedSync() {
    runCatching {
        val constraints =
          Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request =
          OneTimeWorkRequestBuilder<CloudSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context)
          .enqueueUniqueWork(WORK_AUTO_SYNC, ExistingWorkPolicy.REPLACE, request)
      }
      .onFailure { err ->
        SecureLogger.w("CloudSyncScheduler", "Unable to schedule connected cloud sync", err)
      }
  }

  fun cancelPendingSync() {
    runCatching {
      WorkManager.getInstance(context).cancelUniqueWork(WORK_AUTO_SYNC)
    }
  }

  companion object {
    private const val WORK_AUTO_SYNC = "birr_cloud_auto_sync"
  }
}

fun isTransientCloudSyncError(error: Throwable): Boolean {
  val root = unwrapFirestoreError(error)
  if (root is IOException) return true
  if (root is FirebaseFirestoreException) {
    return root.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
      root.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ||
      root.code == FirebaseFirestoreException.Code.ABORTED ||
      root.code == FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED
  }
  val msg = root.message.orEmpty()
  return msg.contains("offline", ignoreCase = true) ||
    msg.contains("network", ignoreCase = true) ||
    msg.contains("UNAVAILABLE", ignoreCase = true) ||
    msg.contains("Unable to resolve host", ignoreCase = true)
}
