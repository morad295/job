package com.example

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.data.model.IraqiConstants
import com.example.data.model.IraqiConstants.effectiveRestaurantType
import com.example.data.model.IraqiConstants.effectiveSpecialty
import com.example.data.model.JobListing
import com.example.data.model.JobNotification
import com.example.data.model.UserProfile
import com.example.data.model.buildAutoApplicationBio
import com.example.data.model.buildCvSummaryText
import com.example.data.model.hasSavedCv
import com.example.data.preferences.ThemePreferences
import com.example.notifications.BootCompletedReceiver
import com.example.notifications.FcmTopicManager
import com.example.notifications.JobNotificationHelper
import com.example.notifications.JobsFirebaseMessagingService
import com.example.notifications.NewJobsSyncWorker
import com.example.ui.viewmodel.PublicFeedViewModel
import com.google.firebase.Timestamp
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppVerificationRobolectricTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("iraq_jobs_notif_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        try {
            WorkManager.initialize(
                context,
                Configuration.Builder()
                    .setMinimumLoggingLevel(android.util.Log.DEBUG)
                    .build()
            )
        } catch (_: IllegalStateException) {
            // Already initialized in this Robolectric process
        }
    }

    @Test
    fun `boot receiver schedules background sync on reboot and package update`() {
        val receiver = BootCompletedReceiver()
        receiver.onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))

        val workInfos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(NewJobsSyncWorker.UNIQUE_WORK_NAME)
            .get()
        assertTrue(workInfos.isNotEmpty())
        assertTrue(
            workInfos.any {
                it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING
            }
        )

        receiver.onReceive(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
        val afterUpdate = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(NewJobsSyncWorker.UNIQUE_WORK_NAME)
            .get()
        assertTrue(afterUpdate.isNotEmpty())
    }

    @Test
    fun `notification helper delivers both announcements and direct jobs in background without duplicates`() {
        val app = context as Application
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNotifManager = shadowOf(notifManager)
        shadowNotifManager.setNotificationsEnabled(true)

        val helper = JobNotificationHelper(context)
        assertTrue(helper.hasSystemPermission())

        val now = Timestamp(Date(System.currentTimeMillis() - 5_000L))
        val notifications = listOf(
            JobNotification(
                id = "notif_job_1",
                title = "تم نشر وظيفة جديدة: شيف",
                body = "فرصة عمل في مطعم دجلة",
                jobId = "job_1",
                createdAt = now
            ),
            JobNotification(
                id = "notif_announce_1",
                title = "تحديث هام للمطاعم",
                body = "تتوفر الآن فرص عمل جديدة في بغداد والبصرة",
                jobId = "",
                createdAt = now
            )
        )

        helper.processIncomingNotifications(notifications, isBackgroundWorker = true)
        assertEquals(2, shadowNotifManager.allNotifications.size)

        // Direct jobs check: job_1 is already covered by notif_job_1, while job_2 is brand new
        val jobs = listOf(
            JobListing(
                id = "job_1",
                restaurant = "مطعم دجلة",
                title = "شيف",
                city = "بغداد",
                salary = "900,000 د.ع",
                createdAt = now
            ),
            JobListing(
                id = "job_2",
                restaurant = "كافيه المنصور",
                title = "باريستا",
                city = "بغداد",
                salary = "700,000 د.ع",
                createdAt = now
            )
        )
        helper.processIncomingPublishedJobs(jobs, isBackgroundWorker = true)
        assertEquals(3, shadowNotifManager.allNotifications.size)
    }

    @Test
    fun `auto prompt flag fires once until marked`() {
        val helper = JobNotificationHelper(context)
        assertTrue(helper.canAutoPromptPermissionOnLaunch())
        helper.markAutoPromptedOnLaunch()
        assertFalse(helper.canAutoPromptPermissionOnLaunch())
    }

    @Test
    fun `user cv helpers build auto-attach bio and summary cleanly`() {
        val emptyProfile = UserProfile(userId = "u1", fullName = "علي حسين")
        assertFalse(emptyProfile.hasSavedCv())

        val cvProfile = emptyProfile.copy(
            cvSpecialty = "باريستا وعصائر",
            cvExperienceYears = "٣ - ٥ سنوات",
            cvAvailability = "دوام كامل",
            cvSkills = "خبرة في القهوة المختصة والمشروبات الباردة",
            cvFileName = "ali_cv.pdf"
        )
        assertTrue(cvProfile.hasSavedCv())
        assertTrue(cvProfile.buildCvSummaryText().contains("باريستا وعصائر"))
        assertTrue(cvProfile.buildAutoApplicationBio().contains("القهوة المختصة"))
    }

    @Test
    fun `job category inference matches existing listings`() {
        val job = JobListing(
            restaurant = "كافيه بغداد",
            title = "باريستا محترف",
            notes = "خبرة بتحضير القهوة"
        )
        assertEquals("كافيه ومشروبات", job.effectiveRestaurantType())
        assertEquals("باريستا وعصائر", job.effectiveSpecialty())
    }

    @Test
    fun `theme preferences persist dark mode state`() = runBlocking {
        val prefs = ThemePreferences(context)
        assertFalse(prefs.isDarkModeFlow.first())
        prefs.setDarkMode(true)
        assertTrue(prefs.isDarkModeFlow.first())
    }

    @Test
    fun `fcm service and default metadata are properly configured in manifest`() {
        val pm = context.packageManager
        val intent = Intent("com.google.firebase.MESSAGING_EVENT").setPackage(context.packageName)
        val services = pm.queryIntentServices(intent, PackageManager.GET_META_DATA)
        assertTrue(services.any { it.serviceInfo.name == JobsFirebaseMessagingService::class.java.name })

        val appInfo = pm.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)
        val meta = appInfo.metaData
        assertEquals(
            JobNotificationHelper.CHANNEL_ID,
            meta.getString("com.google.firebase.messaging.default_notification_channel_id")
        )
        assertEquals(
            R.drawable.ic_notif_job,
            meta.getInt("com.google.firebase.messaging.default_notification_icon")
        )
        assertEquals(
            R.color.notif_accent_amber,
            meta.getInt("com.google.firebase.messaging.default_notification_color")
        )
        assertTrue(meta.getBoolean("firebase_messaging_auto_init_enabled"))
        assertEquals("new_jobs", FcmTopicManager.TOPIC_NEW_JOBS)
        assertEquals("notifications", FcmTopicManager.TOPIC_NOTIFICATIONS)
        assertEquals("all_jobs", FcmTopicManager.TOPIC_ALL_JOBS)
        assertEquals("all", FcmTopicManager.TOPIC_ALL)
        FcmTopicManager.subscribeToNewJobs(context)
    }

    @Test
    fun `fcm push handler posts status bar notification and deduplicates jobId`() {
        val app = context as Application
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNotifManager = shadowOf(notifManager)
        shadowNotifManager.setNotificationsEnabled(true)

        val helper = JobNotificationHelper(context)
        helper.handleFcmPushNotification(
            title = "وظيفة جديدة: شيف مشويات",
            body = "مطعم بغداد - الراتب 950,000 د.ع",
            notificationId = "fcm_n_99",
            jobId = "job_fcm_99"
        )
        assertEquals(1, shadowNotifManager.allNotifications.size)

        // Duplicate FCM push or subsequent background sync for the same jobId should not duplicate
        helper.handleFcmPushNotification(
            title = "وظيفة جديدة: شيف مشويات",
            body = "مطعم بغداد - الراتب 950,000 د.ع",
            notificationId = "fcm_n_99",
            jobId = "job_fcm_99"
        )
        helper.processIncomingPublishedJobs(
            jobs = listOf(
                JobListing(
                    id = "job_fcm_99",
                    restaurant = "مطعم بغداد",
                    title = "شيف مشويات",
                    city = "بغداد",
                    salary = "950,000 د.ع",
                    createdAt = Timestamp(Date(System.currentTimeMillis() - 2_000L))
                )
            ),
            isBackgroundWorker = true
        )
        assertEquals(1, shadowNotifManager.allNotifications.size)
    }

    @Test
    fun `foreground incoming jobs and notifications post immediate high importance alerts`() {
        val app = context as Application
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNotifManager = shadowOf(notifManager)
        shadowNotifManager.setNotificationsEnabled(true)

        val helper = JobNotificationHelper(context)
        val now = Timestamp(Date(System.currentTimeMillis() - 1_000L))

        helper.processIncomingNotifications(
            notifications = listOf(
                JobNotification(
                    id = "fg_notif_1",
                    title = "إعلان جديد",
                    body = "مطلوب طباخ في أربيل",
                    createdAt = now
                )
            ),
            isBackgroundWorker = false
        )
        helper.processIncomingPublishedJobs(
            jobs = listOf(
                JobListing(
                    id = "fg_job_1",
                    restaurant = "مطعم أربيل",
                    title = "كابتن صالة",
                    city = "أربيل",
                    salary = "850,000 د.ع",
                    createdAt = now
                )
            ),
            isBackgroundWorker = false
        )

        assertEquals(2, shadowNotifManager.allNotifications.size)
        val channel = notifManager.getNotificationChannel(JobNotificationHelper.CHANNEL_ID)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel?.importance)
    }

    @Test
    fun `only exact authorized firebase uid is recognized as admin`() {
        assertEquals("AU0NLKlrtWUeExkJsDC8syuinrA2", IraqiConstants.ADMIN_UID)
        assertTrue(IraqiConstants.isAuthorizedAdmin("AU0NLKlrtWUeExkJsDC8syuinrA2"))
        assertFalse(IraqiConstants.isAuthorizedAdmin("AUONLKlrtWUeExkJsDC8syuinrA2"))
        assertFalse(IraqiConstants.isAuthorizedAdmin("random_user_uid"))
        assertFalse(IraqiConstants.isAuthorizedAdmin(""))
        assertFalse(IraqiConstants.isAuthorizedAdmin(null))
    }

    @Test
    fun `dual Arabic and English snapshot handlers isolate baselines and alert immediately on new docs without duplicates`() {
        val app = context as Application
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNotifManager = shadowOf(notifManager)
        shadowNotifManager.setNotificationsEnabled(true)

        val helper = JobNotificationHelper(context)

        // Initial baselines from Arabic and English sources should NOT fire old alerts
        helper.handleIncomingNotificationsSnapshot(
            sourceKey = "إشعارات",
            notifications = listOf(JobNotification(id = "old_ar_n1", title = "قديم", body = "خبر قديم")),
            isFromCache = false
        )
        helper.handleIncomingNotificationsSnapshot(
            sourceKey = "notifications",
            notifications = listOf(JobNotification(id = "old_en_n1", title = "Old", body = "Old body")),
            isFromCache = false
        )
        helper.handleIncomingJobsSnapshot(
            sourceKey = "الوظائف",
            jobs = listOf(JobListing(id = "old_ar_j1", title = "شيف قديم", restaurant = "مطعم قديم")),
            isFromCache = false
        )
        helper.handleIncomingJobsSnapshot(
            sourceKey = "jobs",
            jobs = listOf(JobListing(id = "old_en_j1", title = "Old Chef", restaurant = "Old Rest")),
            isFromCache = false
        )
        assertEquals(0, shadowNotifManager.allNotifications.size)

        // New notification in Arabic "إشعارات" & new job in English "jobs" alert immediately
        helper.handleIncomingNotificationsSnapshot(
            sourceKey = "إشعارات",
            notifications = listOf(
                JobNotification(id = "old_ar_n1", title = "قديم", body = "خبر قديم"),
                JobNotification(id = "new_ar_n2", title = "إعلان عاجل", body = "مطلوب باريستا فوراً", jobId = "shared_job_1")
            ),
            isFromCache = false
        )
        helper.handleIncomingJobsSnapshot(
            sourceKey = "jobs",
            jobs = listOf(
                JobListing(id = "old_en_j1", title = "Old Chef", restaurant = "Old Rest"),
                JobListing(id = "shared_job_1", title = "باريستا", restaurant = "كافيه دجلة"),
                JobListing(id = "new_ar_j2", title = "شيف مشويات", restaurant = "مطعم بغداد")
            ),
            isFromCache = false
        )
        // shared_job_1 is deduplicated via jobId from new_ar_n2, so 2 alerts total
        assertEquals(2, shadowNotifManager.allNotifications.size)
    }

    @Test
    fun `no persistent foreground service is declared and 1-second active polling interval is configured`() {
        assertEquals(1_000L, PublicFeedViewModel.POLL_INTERVAL_MS)

        val pm = context.packageManager
        val packageInfo = pm.getPackageInfo(context.packageName, PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS)
        val services = packageInfo.services.orEmpty()
        val receivers = packageInfo.receivers.orEmpty()
        assertFalse(services.any { it.name.endsWith("JobNotificationService") })
        assertFalse(services.any { it.name.endsWith("JobRealtimeMonitorService") })
        assertFalse(receivers.any { it.name.endsWith("JobMonitorAlarmReceiver") })
        assertTrue(services.any { it.name == JobsFirebaseMessagingService::class.java.name })
    }

    @Test
    fun `JobsFirebaseMessagingService handles token refresh and generates local status bar notification from RemoteMessage`() {
        val app = context as Application
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNotifManager = shadowOf(notifManager)
        shadowNotifManager.setNotificationsEnabled(true)

        val fcmService = Robolectric.buildService(JobsFirebaseMessagingService::class.java)
            .create()
            .get()

        fcmService.onNewToken("fcm_token_device_123")
        assertEquals("fcm_token_device_123", FcmTopicManager.getCachedToken(context))

        val remoteMessage = RemoteMessage.Builder("306136102328@fcm.googleapis.com")
            .setMessageId("msg_remote_1")
            .addData("jobTitle", "شيف غربي")
            .addData("restaurant", "مطعم دجلة")
            .addData("city", "بغداد")
            .addData("salary", "1,100,000 د.ع")
            .addData("jobId", "job_remote_77")
            .build()

        fcmService.onMessageReceived(remoteMessage)

        val notifications = shadowNotifManager.allNotifications
        assertEquals(1, notifications.size)
        val notif = notifications.first()
        assertEquals(JobNotificationHelper.CHANNEL_ID, notif.channelId)
        assertEquals("فرصة عمل جديدة: شيف غربي", notif.extras.getString(android.app.Notification.EXTRA_TITLE))
        assertEquals("مطعم دجلة • بغداد • الراتب: 1,100,000 د.ع", notif.extras.getString(android.app.Notification.EXTRA_TEXT))
    }

    @Test
    fun `fcm push notification delivers audible alert while app is closed without persistent service`() {
        val app = context as Application
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNotifManager = shadowOf(notifManager)
        shadowNotifManager.setNotificationsEnabled(true)

        val helper = JobNotificationHelper(context)
        helper.handleFcmPushNotification(
            title = "فرصة عمل عاجلة",
            body = "مطلوب كابتن صالة في الكرادة - بغداد",
            notificationId = "fcm_closed_1",
            jobId = "job_closed_1"
        )

        val notifications = shadowNotifManager.allNotifications
        assertEquals(1, notifications.size)
        val notif = notifications.first()
        assertEquals("فرصة عمل عاجلة", notif.extras.getString(android.app.Notification.EXTRA_TITLE))
        assertEquals("مطلوب كابتن صالة في الكرادة - بغداد", notif.extras.getString(android.app.Notification.EXTRA_TEXT))
    }
}
