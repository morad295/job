package com.example

import android.app.Application
import android.util.Log
import com.example.notifications.FcmTopicManager
import com.example.notifications.JobNotificationHelper
import com.google.firebase.FirebaseApp

class IraqJobsApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        } catch (e: Exception) {
            Log.w(TAG, "FirebaseApp initialization skipped: ${e.message}")
        }

        // Ensure the high-importance FCM notification channel exists even when woken silently in background
        JobNotificationHelper(this)
        FcmTopicManager.subscribeToNewJobs(this)
    }

    companion object {
        private const val TAG = "IraqJobsApplication"
    }
}
