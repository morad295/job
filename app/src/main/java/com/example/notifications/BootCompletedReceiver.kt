package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == ACTION_QUICKBOOT_POWERON
        ) {
            val appContext = context.applicationContext
            JobNotificationHelper(appContext)
            FcmTopicManager.subscribeToNewJobs(appContext)
            NewJobsSyncWorker.scheduleBackgroundSync(appContext)
            if (JobNotificationHelper(appContext).hasSystemPermission()) {
                NewJobsSyncWorker.runImmediateSyncNow(appContext)
            }
        }
    }

    companion object {
        private const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
    }
}
