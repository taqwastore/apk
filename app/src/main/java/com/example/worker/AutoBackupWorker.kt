package com.example.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.model.BackupSource
import com.example.data.remote.BakiKhataRepository
import com.example.util.BackupNotificationHelper
import com.example.util.SecurityPreferences
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.util.concurrent.TimeUnit

class AutoBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (Firebase.auth.currentUser == null) {
            return Result.success()
        }
        val prefs = SecurityPreferences(applicationContext)
        val isManualOrTx = inputData.getBoolean(KEY_IMMEDIATE, false)
        if (!isManualOrTx && !prefs.isTelegramAutoBackupEnabled()) {
            return Result.success()
        }

        val repository = BakiKhataRepository(applicationContext)
        val result = repository.performEncryptedBackup(
            source = if (isManualOrTx) BackupSource.CLOUD else BackupSource.TELEGRAM,
            forceEvenIfUnchanged = false
        )

        return result.fold(
            onSuccess = { outcome ->
                if (!outcome.deduplicated) {
                    BackupNotificationHelper.showBackupNotification(
                        context = applicationContext,
                        success = outcome.success,
                        message = outcome.summaryMessage
                    )
                }
                if (outcome.success) Result.success() else Result.retry()
            },
            onFailure = { error ->
                BackupNotificationHelper.showBackupNotification(
                    context = applicationContext,
                    success = false,
                    message = "স্বয়ংক্রিয় ব্যাকআপ ব্যর্থ: ${error.localizedMessage ?: "পুনরায় চেষ্টা করা হবে"}"
                )
                Result.retry()
            }
        )
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "taqwa_periodic_15min_backup"
        private const val IMMEDIATE_WORK_NAME = "taqwa_transaction_immediate_backup"
        private const val KEY_IMMEDIATE = "immediate_backup"

        fun schedulePeriodicBackup(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancelPeriodicBackup(context: Context) {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(PERIODIC_WORK_NAME)
        }

        fun triggerImmediateBackup(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val data = androidx.work.workDataOf(KEY_IMMEDIATE to true)
            val request = OneTimeWorkRequestBuilder<AutoBackupWorker>()
                .setConstraints(constraints)
                .setInputData(data)
                .setInitialDelay(3, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
