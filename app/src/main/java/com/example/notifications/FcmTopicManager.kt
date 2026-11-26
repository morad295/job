package com.example.notifications

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging

object FcmTopicManager {
    private const val TAG = "FcmTopicManager"
    private const val PREFS_NAME = "iraq_jobs_fcm_prefs"
    private const val KEY_FCM_TOKEN = "fcm_registration_token"

    const val TOPIC_NEW_JOBS = "new_jobs"
    const val TOPIC_NOTIFICATIONS = "notifications"
    const val TOPIC_ALL_JOBS = "all_jobs"
    const val TOPIC_ALL = "all"

    private val TOPICS = listOf(
        TOPIC_NEW_JOBS,
        TOPIC_NOTIFICATIONS,
        TOPIC_ALL_JOBS,
        TOPIC_ALL
    )

    fun saveToken(context: Context, token: String) {
        val cleanToken = token.trim()
        if (cleanToken.isEmpty()) return
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FCM_TOKEN, cleanToken)
            .apply()
    }

    fun getCachedToken(context: Context): String? {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_FCM_TOKEN, null)
            ?.takeIf { it.isNotBlank() }
    }

    fun subscribeToNewJobs(context: Context) {
        val appContext = context.applicationContext
        try {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                return
            }
            val messaging = FirebaseMessaging.getInstance()
            messaging.isAutoInitEnabled = true
            messaging.token.addOnCompleteListener { tokenTask ->
                if (tokenTask.isSuccessful) {
                    val token = tokenTask.result.orEmpty()
                    if (token.isNotBlank()) {
                        saveToken(appContext, token)
                        Log.d(TAG, "FCM registration token ready")
                    }
                } else {
                    Log.w(TAG, "Failed to retrieve FCM registration token", tokenTask.exception)
                }
            }
            TOPICS.forEach { topic ->
                messaging.subscribeToTopic(topic)
                    .addOnCompleteListener { task ->
                        if (task.isSuccessful) {
                            Log.d(TAG, "Subscribed to FCM topic: $topic")
                        } else {
                            Log.w(TAG, "Failed to subscribe to FCM topic: $topic", task.exception)
                        }
                    }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to initialize FCM subscription: ${e.message}")
        }
    }
}
