package com.example.notifications

import android.content.Context
import android.util.Log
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
import com.example.R
import com.example.data.firebase.JobsRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

class NewJobsSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            if (FirebaseApp.getApps(applicationContext).isEmpty()) {
                FirebaseApp.initializeApp(applicationContext)
            }
            val helper = JobNotificationHelper(applicationContext)
            if (!helper.hasSystemPermission()) {
                return Result.success()
            }

            val databaseId = applicationContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(databaseId)
            val repository = JobsRepository(db)

            // 1. Fetch Arabic & English notifications first so jobId deduplication stays accurate
            try {
                val arNotifs = db.collection(COLLECTION_NOTIFS_AR)
                    .get(Source.SERVER)
                    .await()
                    .documents
                    .map { helper.notificationFromDocument(it) }
                helper.processIncomingNotifications(arNotifs, isBackgroundWorker = true)
            } catch (e: Exception) {
                Log.w(TAG, "Arabic notifications worker sync skipped: ${e.message}")
            }

            val enNotifications = repository.fetchLatestNotificationsOnce()
            helper.processIncomingNotifications(enNotifications, isBackgroundWorker = true)

            // 2. Fetch Arabic & English published jobs
            try {
                val arJobs = db.collection(COLLECTION_JOBS_AR)
                    .get(Source.SERVER)
                    .await()
                    .documents
                    .map { helper.jobFromDocument(it) }
                helper.processIncomingPublishedJobs(arJobs, isBackgroundWorker = true)
            } catch (e: Exception) {
                Log.w(TAG, "Arabic jobs worker sync skipped: ${e.message}")
            }

            val enJobs = repository.fetchLatestPublishedJobsOnce()
            helper.processIncomingPublishedJobs(enJobs, isBackgroundWorker = true)

            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Background job/announcement notification sync failed: ${e.message}", e)
            if (runAttemptCount < 3) Result.retry() else Result.success()
        }
    }

    companion object {
        private const val TAG = "NewJobsSyncWorker"
        private const val COLLECTION_JOBS_AR = "الوظائف"
        private const val COLLECTION_NOTIFS_AR = "إشعارات"
        const val UNIQUE_WORK_NAME = "iraq_jobs_background_notification_sync_v2"
        const val IMMEDIATE_WORK_NAME = "iraq_jobs_immediate_notification_sync"

        fun scheduleBackgroundSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val workRequest = PeriodicWorkRequestBuilder<NewJobsSyncWorker>(
                15,
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                workRequest
            )
        }

        fun runImmediateSyncNow(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val immediateRequest = OneTimeWorkRequestBuilder<NewJobsSyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                immediateRequest
            )
        }
    }
}
