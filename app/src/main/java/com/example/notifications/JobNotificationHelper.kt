package com.example.notifications

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.JobListing
import com.example.data.model.JobNotification
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import java.util.Date

class JobNotificationHelper(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        ensureChannel()
    }

    fun hasSystemPermission(): Boolean {
        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        if (!runtimeGranted) return false
        if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) return false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ensureChannel()
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val channel = manager?.getNotificationChannel(CHANNEL_ID)
            if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) {
                return false
            }
        }
        return true
    }

    fun canAutoPromptPermissionOnLaunch(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        if (hasSystemPermission()) return false
        return !prefs.getBoolean(KEY_AUTO_PROMPTED_ON_LAUNCH, false)
    }

    fun markAutoPromptedOnLaunch() {
        prefs.edit().putBoolean(KEY_AUTO_PROMPTED_ON_LAUNCH, true).apply()
    }

    fun markNotificationPermissionRequested() {
        prefs.edit().putBoolean(KEY_PERMISSION_REQUESTED, true).apply()
    }

    fun shouldOpenSystemSettingsForPermission(activity: Activity?): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return !hasSystemPermission()
        }
        val runtimeGranted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (runtimeGranted) {
            return !hasSystemPermission()
        }
        val requestedBefore = prefs.getBoolean(KEY_PERMISSION_REQUESTED, false)
        if (!requestedBefore || activity == null) return false
        return !ActivityCompat.shouldShowRequestPermissionRationale(
            activity,
            Manifest.permission.POST_NOTIFICATIONS
        )
    }

    fun isBatteryOptimizationIgnored(): Boolean {
        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return false
        return powerManager.isIgnoringBatteryOptimizations(appContext.packageName)
    }

    fun openAppNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }
        if (context !is Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            openAppDetailsSettings(context)
        }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        if (context !is Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            openAppDetailsSettings(context)
        }
    }

    private fun openAppDetailsSettings(context: Context) {
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        try {
            context.startActivity(fallback)
        } catch (_: ActivityNotFoundException) {
            // Ignore cleanly if settings screen is unavailable
        }
    }

    fun sendTestNotification(): Boolean {
        if (!hasSystemPermission()) return false
        ensureChannel()
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_NOTIFICATIONS, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            TEST_NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = appContext.getString(R.string.notif_test_notif_title)
        val body = appContext.getString(R.string.notif_test_notif_body)
        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_job)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setSound(soundUri)
            .setVibrate(longArrayOf(0, 350, 200, 350))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        return try {
            NotificationManagerCompat.from(appContext).notify(TEST_NOTIFICATION_ID, builder.build())
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun computeUnreadCount(notifications: List<JobNotification>): Int = synchronized(LOCK) {
        val lastRead = prefs.getLong(KEY_LAST_READ_MILLIS, 0L)
        if (lastRead == 0L) return notifications.size.coerceAtMost(99)
        return notifications.count { notif ->
            val createdMs = notif.createdAt?.toDate()?.time ?: 0L
            createdMs > lastRead
        }
    }

    fun markAllAsRead(notifications: List<JobNotification>) = synchronized(LOCK) {
        val latestMs = notifications.maxOfOrNull { it.createdAt?.toDate()?.time ?: 0L } ?: 0L
        val nowMs = maxOf(System.currentTimeMillis(), latestMs)
        val seenIds = prefs.getStringSet(KEY_NOTIFIED_IDS, emptySet()).orEmpty().toMutableSet()
        val seenJobIds = prefs.getStringSet(KEY_NOTIFIED_JOB_IDS, emptySet()).orEmpty().toMutableSet()
        notifications.forEach {
            if (it.id.isNotBlank()) seenIds.add(it.id)
            if (it.jobId.isNotBlank()) seenJobIds.add(it.jobId)
        }
        prefs.edit()
            .putLong(KEY_LAST_READ_MILLIS, nowMs)
            .putStringSet(KEY_NOTIFIED_IDS, seenIds.toList().takeLast(MAX_SEEN_IDS).toSet())
            .putStringSet(KEY_NOTIFIED_JOB_IDS, seenJobIds.toList().takeLast(MAX_SEEN_IDS).toSet())
            .apply()
    }

    fun processIncomingNotifications(
        notifications: List<JobNotification>,
        isBackgroundWorker: Boolean = false
    ) {
        if (notifications.isEmpty()) return

        val toNotify: List<JobNotification> = synchronized(LOCK) {
            val initialized = prefs.getBoolean(KEY_BASELINE_INITIALIZED, false)
            val seenIds = prefs.getStringSet(KEY_NOTIFIED_IDS, emptySet()).orEmpty().toMutableSet()
            val seenJobIds = prefs.getStringSet(KEY_NOTIFIED_JOB_IDS, emptySet()).orEmpty().toMutableSet()

            if (!initialized) {
                val windowMs = if (isBackgroundWorker) 86_400_000L else 300_000L
                val recentCutoff = System.currentTimeMillis() - windowMs
                val newlyAdded = notifications.filter { notif ->
                    val createdMs = notif.createdAt?.toDate()?.time ?: 0L
                    createdMs >= recentCutoff && notif.id.isNotBlank() && !seenIds.contains(notif.id)
                }
                notifications.forEach {
                    if (it.id.isNotBlank()) seenIds.add(it.id)
                    if (it.jobId.isNotBlank()) seenJobIds.add(it.jobId)
                }
                prefs.edit()
                    .putBoolean(KEY_BASELINE_INITIALIZED, true)
                    .putStringSet(KEY_NOTIFIED_IDS, seenIds.toList().takeLast(MAX_SEEN_IDS).toSet())
                    .putStringSet(KEY_NOTIFIED_JOB_IDS, seenJobIds.toList().takeLast(MAX_SEEN_IDS).toSet())
                    .apply()
                newlyAdded.take(3)
            } else {
                val unseen = notifications.filter { it.id.isNotBlank() && !seenIds.contains(it.id) }
                if (unseen.isEmpty()) {
                    emptyList()
                } else {
                    unseen.forEach {
                        seenIds.add(it.id)
                        if (it.jobId.isNotBlank()) seenJobIds.add(it.jobId)
                    }
                    prefs.edit()
                        .putStringSet(KEY_NOTIFIED_IDS, seenIds.toList().takeLast(MAX_SEEN_IDS).toSet())
                        .putStringSet(KEY_NOTIFIED_JOB_IDS, seenJobIds.toList().takeLast(MAX_SEEN_IDS).toSet())
                        .apply()
                    unseen.take(5)
                }
            }
        }

        toNotify.forEach { postSystemNotification(it) }
    }

    fun isJobSourceInitialized(sourceKey: String): Boolean = synchronized(LOCK) {
        prefs.getStringSet(KEY_JOB_INITIALIZED_SOURCES, emptySet()).orEmpty().contains(sourceKey)
    }

    fun isNotificationSourceInitialized(sourceKey: String): Boolean = synchronized(LOCK) {
        prefs.getStringSet(KEY_NOTIF_INITIALIZED_SOURCES, emptySet()).orEmpty().contains(sourceKey)
    }

    fun syncSeenJobsBaseline(jobs: List<JobListing>, markInitialized: Boolean = false) {
        syncBaselineForJobSource(DEFAULT_SOURCE_KEY, jobs, markInitialized)
    }

    fun syncBaselineForJobSource(
        sourceKey: String,
        jobs: List<JobListing>,
        markInitialized: Boolean = false
    ) {
        if (jobs.isEmpty() && !markInitialized) return
        synchronized(LOCK) {
            val initializedSources = prefs.getStringSet(KEY_JOB_INITIALIZED_SOURCES, emptySet()).orEmpty().toMutableSet()
            val seenJobIds = prefs.getStringSet(KEY_NOTIFIED_JOB_IDS, emptySet()).orEmpty().toMutableSet()
            jobs.forEach { if (it.id.isNotBlank()) seenJobIds.add(it.id) }
            if (markInitialized) {
                initializedSources.add(sourceKey)
            }
            prefs.edit()
                .putBoolean(KEY_JOB_BASELINE_INITIALIZED, initializedSources.isNotEmpty())
                .putStringSet(KEY_JOB_INITIALIZED_SOURCES, initializedSources)
                .putStringSet(KEY_NOTIFIED_JOB_IDS, seenJobIds.toList().takeLast(MAX_SEEN_IDS).toSet())
                .apply()
        }
    }

    fun syncSeenNotificationsBaseline(
        notifications: List<JobNotification>,
        markInitialized: Boolean = false
    ) {
        syncBaselineForNotificationSource(DEFAULT_SOURCE_KEY, notifications, markInitialized)
    }

    fun syncBaselineForNotificationSource(
        sourceKey: String,
        notifications: List<JobNotification>,
        markInitialized: Boolean = false
    ) {
        if (notifications.isEmpty() && !markInitialized) return
        synchronized(LOCK) {
            val initializedSources = prefs.getStringSet(KEY_NOTIF_INITIALIZED_SOURCES, emptySet()).orEmpty().toMutableSet()
            val seenIds = prefs.getStringSet(KEY_NOTIFIED_IDS, emptySet()).orEmpty().toMutableSet()
            val seenJobIds = prefs.getStringSet(KEY_NOTIFIED_JOB_IDS, emptySet()).orEmpty().toMutableSet()
            notifications.forEach {
                if (it.id.isNotBlank()) seenIds.add(it.id)
                if (it.jobId.isNotBlank()) seenJobIds.add(it.jobId)
            }
            if (markInitialized) {
                initializedSources.add(sourceKey)
            }
            prefs.edit()
                .putBoolean(KEY_BASELINE_INITIALIZED, initializedSources.isNotEmpty())
                .putStringSet(KEY_NOTIF_INITIALIZED_SOURCES, initializedSources)
                .putStringSet(KEY_NOTIFIED_IDS, seenIds.toList().takeLast(MAX_SEEN_IDS).toSet())
                .putStringSet(KEY_NOTIFIED_JOB_IDS, seenJobIds.toList().takeLast(MAX_SEEN_IDS).toSet())
                .apply()
        }
    }

    fun handleIncomingNotificationsSnapshot(
        sourceKey: String,
        notifications: List<JobNotification>,
        isFromCache: Boolean
    ) {
        val toNotify: List<JobNotification> = synchronized(LOCK) {
            val initializedSources = prefs.getStringSet(KEY_NOTIF_INITIALIZED_SOURCES, emptySet()).orEmpty().toMutableSet()
            val seenIds = prefs.getStringSet(KEY_NOTIFIED_IDS, emptySet()).orEmpty().toMutableSet()
            val seenJobIds = prefs.getStringSet(KEY_NOTIFIED_JOB_IDS, emptySet()).orEmpty().toMutableSet()

            if (!initializedSources.contains(sourceKey)) {
                notifications.forEach {
                    if (it.id.isNotBlank()) seenIds.add(it.id)
                    if (it.jobId.isNotBlank()) seenJobIds.add(it.jobId)
                }
                if (!isFromCache) {
                    initializedSources.add(sourceKey)
                }
                prefs.edit()
                    .putBoolean(KEY_BASELINE_INITIALIZED, initializedSources.isNotEmpty())
                    .putStringSet(KEY_NOTIF_INITIALIZED_SOURCES, initializedSources)
                    .putStringSet(KEY_NOTIFIED_IDS, seenIds.toList().takeLast(MAX_SEEN_IDS).toSet())
                    .putStringSet(KEY_NOTIFIED_JOB_IDS, seenJobIds.toList().takeLast(MAX_SEEN_IDS).toSet())
                    .apply()
                emptyList()
            } else {
                val unseen = notifications.filter { it.id.isNotBlank() && !seenIds.contains(it.id) }
                if (unseen.isEmpty()) {
                    emptyList()
                } else {
                    unseen.forEach {
                        seenIds.add(it.id)
                        if (it.jobId.isNotBlank()) seenJobIds.add(it.jobId)
                    }
                    prefs.edit()
                        .putStringSet(KEY_NOTIFIED_IDS, seenIds.toList().takeLast(MAX_SEEN_IDS).toSet())
                        .putStringSet(KEY_NOTIFIED_JOB_IDS, seenJobIds.toList().takeLast(MAX_SEEN_IDS).toSet())
                        .apply()
                    unseen.take(5)
                }
            }
        }
        toNotify.forEach { postSystemNotification(it) }
    }

    fun handleIncomingJobsSnapshot(
        sourceKey: String,
        jobs: List<JobListing>,
        isFromCache: Boolean
    ) {
        val toNotify: List<JobListing> = synchronized(LOCK) {
            val initializedSources = prefs.getStringSet(KEY_JOB_INITIALIZED_SOURCES, emptySet()).orEmpty().toMutableSet()
            val seenJobIds = prefs.getStringSet(KEY_NOTIFIED_JOB_IDS, emptySet()).orEmpty().toMutableSet()

            if (!initializedSources.contains(sourceKey)) {
                jobs.forEach { if (it.id.isNotBlank()) seenJobIds.add(it.id) }
                if (!isFromCache) {
                    initializedSources.add(sourceKey)
                }
                prefs.edit()
                    .putBoolean(KEY_JOB_BASELINE_INITIALIZED, initializedSources.isNotEmpty())
                    .putStringSet(KEY_JOB_INITIALIZED_SOURCES, initializedSources)
                    .putStringSet(KEY_NOTIFIED_JOB_IDS, seenJobIds.toList().takeLast(MAX_SEEN_IDS).toSet())
                    .apply()
                emptyList()
            } else {
                val unseen = jobs.filter { it.id.isNotBlank() && !seenJobIds.contains(it.id) }
                if (unseen.isEmpty()) {
                    emptyList()
                } else {
                    unseen.forEach { seenJobIds.add(it.id) }
                    prefs.edit()
                        .putStringSet(KEY_NOTIFIED_JOB_IDS, seenJobIds.toList().takeLast(MAX_SEEN_IDS).toSet())
                        .apply()
                    unseen.take(5)
                }
            }
        }
        toNotify.forEach { postJobSystemNotification(it) }
    }

    fun notifyNewJobsImmediately(jobs: List<JobListing>) {
        if (jobs.isEmpty()) return
        val toNotify: List<JobListing> = synchronized(LOCK) {
            val seenJobIds = prefs.getStringSet(KEY_NOTIFIED_JOB_IDS, emptySet()).orEmpty().toMutableSet()
            val unseen = jobs.filter { it.id.isNotBlank() && !seenJobIds.contains(it.id) }
            if (unseen.isEmpty()) {
                emptyList()
            } else {
                unseen.forEach { seenJobIds.add(it.id) }
                prefs.edit()
                    .putBoolean(KEY_JOB_BASELINE_INITIALIZED, true)
                    .putStringSet(KEY_NOTIFIED_JOB_IDS, seenJobIds.toList().takeLast(MAX_SEEN_IDS).toSet())
                    .apply()
                unseen.take(5)
            }
        }
        toNotify.forEach { postJobSystemNotification(it) }
    }

    fun notifyNewNotificationsImmediately(notifications: List<JobNotification>) {
        if (notifications.isEmpty()) return
        val toNotify: List<JobNotification> = synchronized(LOCK) {
            val seenIds = prefs.getStringSet(KEY_NOTIFIED_IDS, emptySet()).orEmpty().toMutableSet()
            val seenJobIds = prefs.getStringSet(KEY_NOTIFIED_JOB_IDS, emptySet()).orEmpty().toMutableSet()
            val unseen = notifications.filter { it.id.isNotBlank() && !seenIds.contains(it.id) }
            if (unseen.isEmpty()) {
                emptyList()
            } else {
                unseen.forEach {
                    seenIds.add(it.id)
                    if (it.jobId.isNotBlank()) seenJobIds.add(it.jobId)
                }
                prefs.edit()
                    .putBoolean(KEY_BASELINE_INITIALIZED, true)
                    .putStringSet(KEY_NOTIFIED_IDS, seenIds.toList().takeLast(MAX_SEEN_IDS).toSet())
                    .putStringSet(KEY_NOTIFIED_JOB_IDS, seenJobIds.toList().takeLast(MAX_SEEN_IDS).toSet())
                    .apply()
                unseen.take(5)
            }
        }
        toNotify.forEach { postSystemNotification(it) }
    }

    fun jobFromDocument(doc: DocumentSnapshot): JobListing {
        val data = doc.data.orEmpty()
        val title = firstNonBlankString(
            data,
            "title", "jobTitle", "job_title",
            "العنوان", "المسمى الوظيفي", "المسمى_الوظيفي", "المسمى", "الوظيفة", "عنوان الوظيفة", "الاسم", "name"
        )
        val restaurant = firstNonBlankString(
            data,
            "restaurant", "restaurantName", "restaurant_name", "place", "company",
            "المطعم", "اسم المطعم", "اسم_المطعم", "الكافيه", "المنشأة", "اسم المنشأة", "المكان", "الشركة"
        )
        val city = firstNonBlankString(
            data,
            "city", "governorate", "location", "address",
            "المدينة", "المحافظة", "الموقع", "المنطقة"
        )
        val salary = firstNonBlankString(
            data,
            "salary", "wage", "pay",
            "الراتب", "الراتب الشهري", "الراتب_الشهري", "الأجر"
        )
        val shift = firstNonBlankString(
            data,
            "shift", "workShift",
            "الشفت", "نظام العمل", "الدوام"
        )
        val notes = firstNonBlankString(
            data,
            "notes", "description", "details", "body",
            "ملاحظات", "التفاصيل", "الوصف"
        )
        val status = firstNonBlankString(data, "status", "الحالة").ifBlank { "published" }
        val createdAt = extractTimestamp(
            data,
            "createdAt", "created_at", "timestamp", "date", "تاريخ النشر", "تاريخ الإنشاء", "الوقت"
        )
        return JobListing(
            id = doc.id,
            restaurant = restaurant,
            title = title,
            city = city,
            shift = shift,
            salary = salary,
            notes = notes,
            status = status,
            createdAt = createdAt
        )
    }

    fun notificationFromDocument(doc: DocumentSnapshot): JobNotification {
        val data = doc.data.orEmpty()
        val title = firstNonBlankString(
            data,
            "title", "subject", "heading",
            "العنوان", "عنوان الإشعار", "عنوان_الإشعار", "العنوان الرئيسي", "الاسم", "name"
        )
        val body = firstNonBlankString(
            data,
            "body", "message", "content", "text", "description", "details",
            "النص", "المحتوى", "الرسالة", "نص الإشعار", "نص_الإشعار", "التفاصيل", "الوصف", "الإشعار"
        ).ifBlank {
            firstFallbackString(
                data,
                excludedKeys = setOf("id", "jobId", "job_id", "audience", "status", "createdBy", "createdAt", "timestamp", "date")
            )
        }
        val jobId = firstNonBlankString(data, "jobId", "job_id", "معرف الوظيفة")
        val audience = firstNonBlankString(data, "audience", "الجمهور").ifBlank { "all" }
        val createdAt = extractTimestamp(
            data,
            "createdAt", "created_at", "timestamp", "date", "تاريخ الإنشاء", "الوقت"
        )
        return JobNotification(
            id = doc.id,
            title = title,
            body = body,
            jobId = jobId,
            audience = audience,
            createdAt = createdAt
        )
    }

    private fun firstNonBlankString(data: Map<String, Any>, vararg keys: String): String {
        for (key in keys) {
            val value = data[key] ?: continue
            when (value) {
                is String -> if (value.isNotBlank()) return value.trim()
                is Number -> return value.toString()
            }
        }
        return ""
    }

    private fun firstFallbackString(data: Map<String, Any>, excludedKeys: Set<String>): String {
        for ((key, value) in data) {
            if (key in excludedKeys) continue
            if (value is String && value.isNotBlank()) return value.trim()
        }
        return ""
    }

    private fun extractTimestamp(data: Map<String, Any>, vararg keys: String): Timestamp? {
        for (key in keys) {
            val value = data[key] ?: continue
            when (value) {
                is Timestamp -> return value
                is Date -> return Timestamp(value)
                is Long -> return Timestamp(Date(value))
            }
        }
        return null
    }

    fun processIncomingPublishedJobs(
        jobs: List<JobListing>,
        isBackgroundWorker: Boolean = false
    ) {
        if (jobs.isEmpty()) return

        val toNotify: List<JobListing> = synchronized(LOCK) {
            val initialized = prefs.getBoolean(KEY_JOB_BASELINE_INITIALIZED, false)
            val seenJobIds = prefs.getStringSet(KEY_NOTIFIED_JOB_IDS, emptySet()).orEmpty().toMutableSet()

            if (!initialized) {
                val windowMs = if (isBackgroundWorker) 86_400_000L else 300_000L
                val recentCutoff = System.currentTimeMillis() - windowMs
                val newlyAdded = jobs.filter { job ->
                    val createdMs = job.createdAt?.toDate()?.time ?: 0L
                    createdMs >= recentCutoff && job.id.isNotBlank() && !seenJobIds.contains(job.id)
                }
                jobs.forEach { if (it.id.isNotBlank()) seenJobIds.add(it.id) }
                prefs.edit()
                    .putBoolean(KEY_JOB_BASELINE_INITIALIZED, true)
                    .putStringSet(KEY_NOTIFIED_JOB_IDS, seenJobIds.toList().takeLast(MAX_SEEN_IDS).toSet())
                    .apply()
                newlyAdded.take(3)
            } else {
                val unseen = jobs.filter { it.id.isNotBlank() && !seenJobIds.contains(it.id) }
                if (unseen.isEmpty()) {
                    emptyList()
                } else {
                    unseen.forEach { seenJobIds.add(it.id) }
                    prefs.edit()
                        .putStringSet(KEY_NOTIFIED_JOB_IDS, seenJobIds.toList().takeLast(MAX_SEEN_IDS).toSet())
                        .apply()
                    unseen.take(5)
                }
            }
        }

        toNotify.forEach { postJobSystemNotification(it) }
    }

    private fun postJobSystemNotification(job: JobListing) {
        val title = if (job.title.isNotBlank()) {
            "فرصة عمل جديدة: ${job.title}"
        } else {
            appContext.getString(R.string.notif_fcm_default_title)
        }
        val detailsParts = buildList {
            if (job.restaurant.isNotBlank()) add(job.restaurant)
            if (job.city.isNotBlank()) add(job.city)
            if (job.salary.isNotBlank()) add("الراتب: ${job.salary}")
        }
        val body = when {
            detailsParts.isNotEmpty() -> detailsParts.joinToString(" • ")
            job.notes.isNotBlank() -> job.notes
            else -> appContext.getString(R.string.notif_fcm_default_body)
        }
        postRawSystemNotification(
            notificationId = "job_${job.id}".hashCode(),
            title = title,
            body = body,
            jobId = job.id
        )
    }

    fun handleFcmPushNotification(
        title: String?,
        body: String?,
        notificationId: String? = null,
        jobId: String? = null
    ) {
        val resolvedTitle = title?.takeIf { it.isNotBlank() }
            ?: appContext.getString(R.string.notif_fcm_default_title)
        val resolvedBody = body?.takeIf { it.isNotBlank() }
            ?: appContext.getString(R.string.notif_fcm_default_body)

        val cleanNotifId = notificationId?.trim().orEmpty()
        val cleanJobId = jobId?.trim().orEmpty()

        val shouldNotify = synchronized(LOCK) {
            val seenIds = prefs.getStringSet(KEY_NOTIFIED_IDS, emptySet()).orEmpty().toMutableSet()
            val seenJobIds = prefs.getStringSet(KEY_NOTIFIED_JOB_IDS, emptySet()).orEmpty().toMutableSet()

            val alreadyNotified = (cleanNotifId.isNotEmpty() && seenIds.contains(cleanNotifId)) ||
                (cleanJobId.isNotEmpty() && seenJobIds.contains(cleanJobId))

            if (alreadyNotified) {
                false
            } else {
                if (cleanNotifId.isNotEmpty()) seenIds.add(cleanNotifId)
                if (cleanJobId.isNotEmpty()) seenJobIds.add(cleanJobId)
                if (cleanNotifId.isNotEmpty() || cleanJobId.isNotEmpty()) {
                    prefs.edit()
                        .putStringSet(KEY_NOTIFIED_IDS, seenIds.toList().takeLast(200).toSet())
                        .putStringSet(KEY_NOTIFIED_JOB_IDS, seenJobIds.toList().takeLast(200).toSet())
                        .apply()
                }
                true
            }
        }

        if (shouldNotify) {
            val stableId = when {
                cleanJobId.isNotEmpty() -> "job_$cleanJobId".hashCode()
                cleanNotifId.isNotEmpty() -> cleanNotifId.hashCode()
                else -> "fcm_${resolvedTitle}_${resolvedBody}".hashCode()
            }
            postRawSystemNotification(
                notificationId = stableId,
                title = resolvedTitle,
                body = resolvedBody,
                jobId = cleanJobId
            )
        }
    }

    private fun postSystemNotification(item: JobNotification) {
        val resolvedTitle = item.title.ifBlank { appContext.getString(R.string.notif_fcm_default_title) }
        val resolvedBody = item.body.ifBlank { appContext.getString(R.string.notif_fcm_default_body) }
        postRawSystemNotification(
            notificationId = item.id.hashCode(),
            title = resolvedTitle,
            body = resolvedBody,
            jobId = item.jobId
        )
    }

    private fun postRawSystemNotification(
        notificationId: Int,
        title: String,
        body: String,
        jobId: String = ""
    ) {
        if (!hasSystemPermission()) return

        ensureChannel()
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_NOTIFICATIONS, true)
            if (jobId.isNotBlank()) {
                putExtra(EXTRA_JOB_ID, jobId)
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_job)
            .setColor(ContextCompat.getColor(appContext, R.color.notif_accent_amber))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setSound(soundUri)
            .setVibrate(longArrayOf(0, 350, 200, 350))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        try {
            NotificationManagerCompat.from(appContext).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // Permission revoked mid-flight; ignore safely
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .build()
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    appContext.getString(R.string.notif_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = appContext.getString(R.string.notif_channel_desc)
                    enableLights(true)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 350, 200, 350)
                    setSound(soundUri, audioAttributes)
                    setShowBadge(true)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        private val LOCK = Any()
        const val CHANNEL_ID = "new_jobs_channel"
        const val EXTRA_OPEN_NOTIFICATIONS = "open_notifications"
        const val EXTRA_JOB_ID = "extra_job_id"
        private const val TEST_NOTIFICATION_ID = 9001
        private const val MAX_SEEN_IDS = 1000
        private const val DEFAULT_SOURCE_KEY = "default"
        private const val PREFS_NAME = "iraq_jobs_notif_prefs"
        private const val KEY_NOTIFIED_IDS = "notified_ids"
        private const val KEY_NOTIFIED_JOB_IDS = "notified_job_ids"
        private const val KEY_LAST_READ_MILLIS = "last_read_millis"
        private const val KEY_BASELINE_INITIALIZED = "baseline_initialized"
        private const val KEY_JOB_BASELINE_INITIALIZED = "job_baseline_initialized"
        private const val KEY_NOTIF_INITIALIZED_SOURCES = "notif_initialized_sources"
        private const val KEY_JOB_INITIALIZED_SOURCES = "job_initialized_sources"
        private const val KEY_PERMISSION_REQUESTED = "notif_permission_requested"
        private const val KEY_AUTO_PROMPTED_ON_LAUNCH = "notif_auto_prompted_on_launch"
    }
}
