package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.example.data.model.AppConfig
import com.example.data.model.JobListing
import com.example.data.model.JobNotification
import com.example.data.model.PendingJob
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.auth.AuthModalSheet
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.JobDetailSheet
import com.example.ui.screens.JobsExploreScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.IraqRestaurantJobsTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ComposeUiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `profile screen hides notification status card while displaying dark mode and cv card`() {
        var darkToggledTo: Boolean? = null
        val profile = UserProfile(
            userId = "u_1",
            fullName = "أحمد كريم",
            phone = "07801234567",
            city = "بغداد"
        )

        composeTestRule.setContent {
            IraqRestaurantJobsTheme(darkTheme = false) {
                ProfileScreen(
                    userEmail = "ahmed@example.com",
                    userProfile = profile,
                    isGuest = false,
                    myApplicationsState = UiState.Success(emptyList()),
                    ratingsByAppId = emptyMap(),
                    appConfig = AppConfig(),
                    isSubmitting = false,
                    onConfirmApplicationHired = {},
                    onSubmitRating = { _, _, _, _, _ -> },
                    onRequireAuth = {},
                    onSaveProfile = { _, _, _, _ -> },
                    onSaveCv = { _, _, _, _, _, _, _, _ -> },
                    onShowMessage = {},
                    onSignOut = {},
                    isDarkMode = false,
                    onToggleDarkMode = { darkToggledTo = it }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("notification_status_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("appearance_settings_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cv_management_card").assertIsDisplayed()

        composeTestRule.onNodeWithTag("appearance_settings_card").performClick()
        assertEquals(true, darkToggledTo)
    }

    @Test
    fun `notifications screen hides notification status card while displaying notification feed`() {
        var markedRead = false
        val notifications = listOf(
            JobNotification(
                id = "n_1",
                title = "فرصة عمل جديدة: طباخ",
                body = "مطلوب طباخ في مطعم الرافدين - بغداد",
                jobId = "j_1"
            )
        )

        composeTestRule.setContent {
            IraqRestaurantJobsTheme(darkTheme = false) {
                NotificationsScreen(
                    notificationsState = UiState.Success(notifications),
                    onMarkNotificationsRead = { markedRead = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("notification_status_card").assertDoesNotExist()
        composeTestRule.onNodeWithText("فرصة عمل جديدة: طباخ").assertIsDisplayed()
        assertTrue(markedRead)
    }

    @Test
    fun `jobs explore screen hides publish button for non-admin users`() {
        composeTestRule.setContent {
            IraqRestaurantJobsTheme(darkTheme = false) {
                JobsExploreScreen(
                    jobsState = UiState.Success(emptyList()),
                    userProfile = UserProfile(userId = "normal_uid", fullName = "مستخدم عادي"),
                    isGuest = false,
                    isAdmin = false,
                    appConfig = AppConfig(),
                    restaurantSummaries = emptyMap(),
                    onJobClick = {},
                    onToggleFavorite = {},
                    onNavigateToPublish = {},
                    onOpenAuthSheet = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("hero_publish_job_button").assertDoesNotExist()
    }

    @Test
    fun `jobs explore screen displays publish button for authorized admin`() {
        composeTestRule.setContent {
            IraqRestaurantJobsTheme(darkTheme = false) {
                JobsExploreScreen(
                    jobsState = UiState.Success(emptyList()),
                    userProfile = UserProfile(
                        userId = "AU0NLKlrtWUeExkJsDC8syuinrA2",
                        fullName = "الإدارة"
                    ),
                    isGuest = false,
                    isAdmin = true,
                    appConfig = AppConfig(),
                    restaurantSummaries = emptyMap(),
                    onJobClick = {},
                    onToggleFavorite = {},
                    onNavigateToPublish = {},
                    onOpenAuthSheet = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("hero_publish_job_button").assertIsDisplayed()
    }

    @Test
    fun `top bar shows user icon and hides admin button when not admin`() {
        var userIconClicked = false
        composeTestRule.setContent {
            IraqRestaurantJobsTheme(darkTheme = false) {
                AppTopBar(
                    title = "وظائف المطاعم",
                    isSignedIn = false,
                    isAdmin = false,
                    onUserIconClick = { userIconClicked = true },
                    onAdminClick = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("top_bar_user_icon").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_bar_admin_button").assertDoesNotExist()

        composeTestRule.onNodeWithTag("top_bar_user_icon").performClick()
        assertTrue(userIconClicked)
    }

    @Test
    fun `top bar immediately displays admin button when admin uid is authorized`() {
        var adminClicked = false
        composeTestRule.setContent {
            IraqRestaurantJobsTheme(darkTheme = false) {
                AppTopBar(
                    title = "وظائف المطاعم",
                    isSignedIn = true,
                    isAdmin = true,
                    onUserIconClick = {},
                    onAdminClick = { adminClicked = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("top_bar_user_icon").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_bar_admin_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("top_bar_admin_button").performClick()
        assertTrue(adminClicked)
    }

    @Test
    fun `auth modal sheet displays google sign-in only`() {
        composeTestRule.setContent {
            IraqRestaurantJobsTheme(darkTheme = false) {
                AuthModalSheet(
                    isSignedIn = false,
                    defaultDisplayName = "",
                    profileState = null,
                    isSubmitting = false,
                    onDismiss = {},
                    onGoogleSignInSuccess = {},
                    onSaveProfile = { _, _, _, _ -> }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("modal_google_sign_in_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("modal_auth_dismiss_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("modal_phone_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("modal_send_code_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("modal_email_input").assertDoesNotExist()
    }

    @Test
    fun `admin can delete both waiting and approved pending requests with confirmation without deleting jobs`() {
        val deletedPendingIds = mutableListOf<String>()
        val deletedPublishedJobIds = mutableListOf<String>()
        val pendingItems = listOf(
            PendingJob(
                id = "pend_wait_1",
                restaurant = "مطعم دجلة",
                title = "شيف",
                city = "بغداد",
                shift = "صباحي",
                salary = "800,000 د.ع",
                phone = "07701234567",
                status = "pending"
            ),
            PendingJob(
                id = "pend_approved_1",
                restaurant = "كافيه النخيل",
                title = "باريستا",
                city = "بغداد",
                shift = "مسائي",
                salary = "700,000 د.ع",
                phone = "07709876543",
                status = "approved"
            )
        )

        composeTestRule.setContent {
            IraqRestaurantJobsTheme(darkTheme = false) {
                AdminScreen(
                    pendingJobsState = UiState.Success(pendingItems),
                    publishedJobsState = UiState.Success(emptyList()),
                    applicationsState = UiState.Success(emptyList()),
                    notificationsState = UiState.Success(emptyList()),
                    ratingsState = UiState.Success(emptyList()),
                    appConfig = AppConfig(),
                    isSubmitting = false,
                    onApprovePending = {},
                    onRejectPending = { _, _ -> },
                    onDeletePending = { deletedPendingIds.add(it) },
                    onPublishDirect = { _, _, _, _, _, _, _, _, _, _, _ -> },
                    onDeletePublishedJob = { deletedPublishedJobIds.add(it) },
                    onMarkApplicationHired = {},
                    onDeleteRating = {},
                    onSendNotification = { _, _ -> },
                    onDeleteNotification = {},
                    onSaveConfig = { _, _, _, _, _, _ -> }
                )
            }
        }

        composeTestRule.waitForIdle()
        // Delete approved request -> shows reassurance dialog and deletes only pending record
        composeTestRule.onNodeWithTag("delete_pending_pend_approved_1").performScrollTo().performClick()
        composeTestRule.onNodeWithText("هل تريد حذف هذا السجل من طلبات النشر؟ سيتم حذف السجل فقط ولن يتم حذف الوظيفة المنشورة.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("confirm_delete_pending_button").performClick()

        // Delete waiting request
        composeTestRule.onNodeWithTag("delete_pending_pend_wait_1").performScrollTo().performClick()
        composeTestRule.onNodeWithText("هل تريد حذف طلب النشر هذا نهائياً؟").assertIsDisplayed()
        composeTestRule.onNodeWithTag("confirm_delete_pending_button").performClick()

        assertEquals(listOf("pend_approved_1", "pend_wait_1"), deletedPendingIds)
        assertTrue(deletedPublishedJobIds.isEmpty())
    }

    @Test
    fun `admin can edit published job with loaded phone and optional notification switch`() {
        var updatedJobId: String? = null
        var updatedSalary: String? = null
        var updatedPhone: String? = null
        var updatedNotifyUsers: Boolean? = null

        val published = listOf(
            JobListing(
                id = "job_edit_1",
                restaurant = "مطعم الرافدين",
                title = "طباخ",
                city = "بغداد",
                shift = "صباحي",
                salary = "850,000 د.ع"
            )
        )

        composeTestRule.setContent {
            IraqRestaurantJobsTheme(darkTheme = false) {
                AdminScreen(
                    pendingJobsState = UiState.Success(emptyList()),
                    publishedJobsState = UiState.Success(published),
                    applicationsState = UiState.Success(emptyList()),
                    notificationsState = UiState.Success(emptyList()),
                    ratingsState = UiState.Success(emptyList()),
                    appConfig = AppConfig(),
                    isSubmitting = false,
                    onApprovePending = {},
                    onRejectPending = { _, _ -> },
                    onPublishDirect = { _, _, _, _, _, _, _, _, _, _, _ -> },
                    onFetchPublishedJobPhone = { "07701112233" },
                    onUpdatePublishedJob = { id, _, _, _, _, _, _, _, salary, _, _, phone, notifyUsers ->
                        updatedJobId = id
                        updatedSalary = salary
                        updatedPhone = phone
                        updatedNotifyUsers = notifyUsers
                    },
                    onDeletePublishedJob = {},
                    onMarkApplicationHired = {},
                    onDeleteRating = {},
                    onSendNotification = { _, _ -> },
                    onDeleteNotification = {},
                    onSaveConfig = { _, _, _, _, _, _ -> }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("الوظائف المنشورة").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("edit_published_job_job_edit_1").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("850,000 د.ع").performTextReplacement("950,000 د.ع")
        composeTestRule.onNodeWithTag("edit_job_notify_users_switch").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("admin_job_editor_confirm_button").performClick()

        assertEquals("job_edit_1", updatedJobId)
        assertEquals("950,000 د.ع", updatedSalary)
        assertEquals("07701112233", updatedPhone)
        assertEquals(true, updatedNotifyUsers)
    }

    @Test
    fun `job detail sheet renders share icon button and share action button`() {
        val job = JobListing(
            id = "job_share_1",
            restaurant = "مطعم السفير",
            title = "مدير صالة",
            city = "أربيل",
            shift = "مسائي",
            salary = "1,200,000 د.ع"
        )

        composeTestRule.setContent {
            IraqRestaurantJobsTheme(darkTheme = false) {
                JobDetailSheet(
                    job = job,
                    isFavorite = false,
                    isAuthenticated = true,
                    contactPhone = "07501234567",
                    isContactLoading = false,
                    quickApplyEnabled = true,
                    userProfile = null,
                    isSubmitting = false,
                    onDismiss = {},
                    onRequireAuth = {},
                    onToggleFavorite = {},
                    onSubmitApplication = { _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_share_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_share_action_button").performScrollTo().assertIsDisplayed()
    }
}
