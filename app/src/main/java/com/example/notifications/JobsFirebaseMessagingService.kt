package com.example.notifications

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class JobsFirebaseMessagingService : FirebaseMessagingService() {

    override fun onCreate() {
        super.onCreate()
        // Guarantee the high-importance local notification channel is created as soon as FCM wakes the app
        JobNotificationHelper(applicationContext)
    }

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "FCM registration token refreshed")
        FcmTopicManager.saveToken(applicationContext, token)
        JobNotificationHelper(applicationContext)
        FcmTopicManager.subscribeToNewJobs(applicationContext)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val notification = message.notification

        val jobTitle = firstNonBlank(data, "jobTitle", "job_title", "position", "المسمى_الوظيفي")
        val restaurant = firstNonBlank(data, "restaurant", "restaurantName", "المطعم")
        val city = firstNonBlank(data, "city", "المحافظة", "المدينة")
        val salary = firstNonBlank(data, "salary", "الراتب")

        val title = notification?.title?.takeIf { it.isNotBlank() }
            ?: firstNonBlank(data, "title", "العنوان", "عنوان الإشعار", "عنوان_الإشعار", "heading", "subject")
            ?: jobTitle?.let { "فرصة عمل جديدة: $it" }

        val constructedBody = listOfNotNull(
            restaurant,
            city,
            salary?.let { "الراتب: $it" }
        ).takeIf { it.isNotEmpty() }?.joinToString(" • ")

        val body = notification?.body?.takeIf { it.isNotBlank() }
            ?: firstNonBlank(data, "body", "message", "النص", "المحتوى", "الرسالة", "content", "text", "details")
            ?: constructedBody

        val jobId = firstNonBlank(data, "jobId", "job_id", "معرف_الوظيفة")
        val notificationId = firstNonBlank(data, "notificationId", "notification_id", "id")
            ?: message.messageId?.takeIf { it.isNotBlank() }

        JobNotificationHelper(applicationContext).handleFcmPushNotification(
            title = title,
            body = body,
            notificationId = notificationId,
            jobId = jobId
        )
    }

    private fun firstNonBlank(data: Map<String, String>, vararg keys: String): String? {
        for (key in keys) {
            val value = data[key]?.trim()
            if (!value.isNullOrEmpty()) return value
        }
        return null
    }

    companion object {
        private const val TAG = "JobsFcmService"
    }
}
