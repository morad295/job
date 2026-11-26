package com.example

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.firebase.unwrapFirestoreMessage
import com.example.data.model.IraqiConstants
import com.example.data.model.JobListing
import com.example.data.model.UiState
import com.example.data.model.normalizeRestaurantKey
import com.example.data.preferences.ThemePreferences
import com.example.notifications.FcmTopicManager
import com.example.notifications.JobNotificationHelper
import com.example.notifications.NewJobsSyncWorker
import com.example.ui.auth.AuthModalSheet
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.auth.signOutWithCleanup
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.JobDetailSheet
import com.example.ui.screens.JobsExploreScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.PublishJobScreen
import com.example.ui.theme.IraqRestaurantJobsTheme
import com.example.ui.viewmodel.JobsAppViewModel
import com.example.ui.viewmodel.PublicFeedViewModel
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch

const val ROUTE_JOBS = "jobs_explore"
const val ROUTE_PUBLISH = "publish_job"
const val ROUTE_FAVORITES = "favorites"
const val ROUTE_NOTIFICATIONS = "notifications"
const val ROUTE_PROFILE = "profile"
const val ROUTE_ADMIN = "admin_panel"

private data class NavDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    private var openNotificationsRequest by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        JobNotificationHelper(this)
        FcmTopicManager.subscribeToNewJobs(this)
        NewJobsSyncWorker.scheduleBackgroundSync(this)
        handleNotificationIntent(intent)
        setContent {
            val themePrefs = remember(applicationContext) { ThemePreferences(applicationContext) }
            val themeScope = rememberCoroutineScope()
            val isDarkMode by themePrefs.isDarkModeFlow.collectAsStateWithLifecycle(initialValue = false)

            LaunchedEffect(isDarkMode) {
                val barStyle = if (isDarkMode) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                IraqRestaurantJobsTheme(darkTheme = isDarkMode) {
                    AppContent(
                        openNotificationsOnStart = openNotificationsRequest,
                        onOpenNotificationsHandled = { openNotificationsRequest = false },
                        isDarkMode = isDarkMode,
                        onToggleDarkMode = { enabled ->
                            themeScope.launch { themePrefs.setDarkMode(enabled) }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        val extras = intent?.extras ?: return
        if (intent.getBooleanExtra(JobNotificationHelper.EXTRA_OPEN_NOTIFICATIONS, false) ||
            extras.containsKey(JobNotificationHelper.EXTRA_JOB_ID) ||
            extras.containsKey("google.message_id") ||
            extras.containsKey("gcm.message_id") ||
            extras.containsKey("notificationId") ||
            extras.containsKey("jobId")
        ) {
            openNotificationsRequest = true
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(
    title: String,
    isSignedIn: Boolean,
    isAdmin: Boolean,
    onUserIconClick: () -> Unit,
    onAdminClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    TopAppBar(
        modifier = modifier,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        actions = {
            if (isAdmin) {
                FilledTonalButton(
                    onClick = onAdminClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("top_bar_admin_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AdminPanelSettings,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.top_bar_admin_panel),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
            }
            IconButton(
                onClick = onUserIconClick,
                modifier = Modifier.testTag("top_bar_user_icon")
            ) {
                Icon(
                    imageVector = if (isSignedIn) Icons.Rounded.AccountCircle else Icons.Outlined.AccountCircle,
                    contentDescription = stringResource(
                        if (isSignedIn) R.string.top_bar_user_signed_in_cd else R.string.top_bar_user_cd
                    ),
                    tint = if (isAdmin) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(26.dp)
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface
        )
    )
}

@Composable
fun AppContent(
    openNotificationsOnStart: Boolean,
    onOpenNotificationsHandled: () -> Unit,
    isDarkMode: Boolean,
    onToggleDarkMode: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val publicViewModel: PublicFeedViewModel = viewModel(factory = PublicFeedViewModel.factory())

    val firebaseAuth = remember { FirebaseAuth.getInstance() }
    var currentUser by remember { mutableStateOf(firebaseAuth.currentUser) }
    DisposableEffect(firebaseAuth) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        firebaseAuth.addAuthStateListener(listener)
        onDispose { firebaseAuth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { currentUser = firebaseAuth.currentUser },
            onUnauthenticated = { /* Guest browsing remains active */ },
            scope = scope
        )
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val notifHelper = remember(context) { JobNotificationHelper(context) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, notifHelper) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                FcmTopicManager.subscribeToNewJobs(context)
                if (notifHelper.hasSystemPermission()) {
                    NewJobsSyncWorker.scheduleBackgroundSync(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val enabled = granted && notifHelper.hasSystemPermission()
        if (enabled) {
            FcmTopicManager.subscribeToNewJobs(context)
            NewJobsSyncWorker.scheduleBackgroundSync(context)
            NewJobsSyncWorker.runImmediateSyncNow(context)
            scope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.notif_enabled_snackbar))
            }
        }
    }

    LaunchedEffect(Unit) {
        FcmTopicManager.subscribeToNewJobs(context)
        NewJobsSyncWorker.scheduleBackgroundSync(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            notifHelper.canAutoPromptPermissionOnLaunch()
        ) {
            notifHelper.markAutoPromptedOnLaunch()
            notifHelper.markNotificationPermissionRequested()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val user = currentUser
    val sessionViewModel: JobsAppViewModel? = if (user != null) {
        viewModel(
            key = "session_${user.uid}",
            factory = JobsAppViewModel.factory(user.uid)
        )
    } else {
        null
    }

    val publishedJobsState by publicViewModel.publishedJobs.collectAsStateWithLifecycle()
    val notificationsState by publicViewModel.notifications.collectAsStateWithLifecycle()
    val unreadNotifCount by publicViewModel.unreadNotificationsCount.collectAsStateWithLifecycle()
    val ratingsState by publicViewModel.ratings.collectAsStateWithLifecycle()
    val restaurantSummaries by publicViewModel.restaurantSummaries.collectAsStateWithLifecycle()
    val ratingsByApplicationId by publicViewModel.ratingsByApplicationId.collectAsStateWithLifecycle()
    val appConfig by publicViewModel.appConfig.collectAsStateWithLifecycle()

    val profileState = sessionViewModel?.userProfile?.collectAsStateWithLifecycle()?.value
    val userProfile = (profileState as? UiState.Success)?.data
    val vmIsAdmin = sessionViewModel?.isAdmin?.collectAsStateWithLifecycle()?.value ?: false
    val isAdmin = user != null &&
        firebaseAuth.currentUser?.uid == IraqiConstants.ADMIN_UID &&
        user.uid == IraqiConstants.ADMIN_UID &&
        vmIsAdmin
    val myPendingJobsState = sessionViewModel?.myPendingJobs?.collectAsStateWithLifecycle()?.value
        ?: UiState.Success(emptyList())
    val myApplicationsState = sessionViewModel?.myApplications?.collectAsStateWithLifecycle()?.value
        ?: UiState.Success(emptyList())
    val adminPendingState = sessionViewModel?.adminPendingJobs?.collectAsStateWithLifecycle()?.value
        ?: UiState.Success(emptyList())
    val adminAppsState = sessionViewModel?.adminApplications?.collectAsStateWithLifecycle()?.value
        ?: UiState.Success(emptyList())
    val isSubmitting = sessionViewModel?.isSubmitting?.collectAsStateWithLifecycle()?.value ?: false

    val isSignedInAndOnboarded = user != null && userProfile != null
    val isGuest = !isSignedInAndOnboarded

    var showAuthSheet by remember { mutableStateOf(false) }
    var forceAuthSignInView by remember { mutableStateOf(false) }
    var selectedJob by remember { mutableStateOf<JobListing?>(null) }
    var selectedJobContactPhone by remember { mutableStateOf<String?>(null) }
    var isContactLoading by remember { mutableStateOf(false) }

    val openAuthModal: (Boolean) -> Unit = { forceSignIn ->
        forceAuthSignInView = forceSignIn
        showAuthSheet = true
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_JOBS

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(openNotificationsOnStart) {
        if (openNotificationsOnStart) {
            navigateTo(ROUTE_NOTIFICATIONS)
            onOpenNotificationsHandled()
        }
    }

    // Automatically dismiss the in-app auth modal once authorized admin signs in or user finishes onboarding.
    LaunchedEffect(showAuthSheet, user?.uid, userProfile, forceAuthSignInView) {
        if (showAuthSheet && !forceAuthSignInView && user != null &&
            (user.uid == IraqiConstants.ADMIN_UID || userProfile != null)
        ) {
            showAuthSheet = false
        }
    }

    // Load protected employer contact phone only when signed in and viewing a job detail sheet.
    LaunchedEffect(selectedJob?.id, user?.uid, sessionViewModel) {
        val job = selectedJob
        if (job == null || sessionViewModel == null || user == null) {
            selectedJobContactPhone = null
            isContactLoading = false
        } else {
            isContactLoading = true
            val res = sessionViewModel.getJobContactPhone(job.id, job.phone)
            selectedJobContactPhone = res.getOrNull() ?: job.phone
            isContactLoading = false
        }
    }

    val pendingAdminCount = (adminPendingState as? UiState.Success)?.data
        ?.count { it.status == "pending" } ?: 0

    LaunchedEffect(isAdmin, currentRoute) {
        if (!isAdmin && currentRoute == ROUTE_ADMIN) {
            navigateTo(ROUTE_JOBS)
        }
    }

    val destinations = remember(isAdmin) {
        buildList {
            add(NavDestination(ROUTE_JOBS, R.string.nav_jobs, Icons.Rounded.Work, Icons.Outlined.WorkOutline, "nav_jobs"))
            add(NavDestination(ROUTE_PUBLISH, R.string.nav_publish, Icons.Rounded.AddCircle, Icons.Outlined.AddCircleOutline, "nav_publish"))
            add(NavDestination(ROUTE_FAVORITES, R.string.nav_favorites, Icons.Rounded.Favorite, Icons.Outlined.FavoriteBorder, "nav_favorites"))
            add(NavDestination(ROUTE_NOTIFICATIONS, R.string.nav_notifications, Icons.Rounded.Notifications, Icons.Outlined.Notifications, "nav_notifications"))
            add(NavDestination(ROUTE_PROFILE, R.string.nav_profile, Icons.Rounded.Person, Icons.Outlined.Person, "nav_profile"))
            if (isAdmin) {
                add(NavDestination(ROUTE_ADMIN, R.string.nav_admin, Icons.Rounded.AdminPanelSettings, Icons.Outlined.AdminPanelSettings, "nav_admin"))
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                AppTopBar(
                    title = appConfig.appTitle.ifBlank { stringResource(R.string.app_name) },
                    isSignedIn = user != null,
                    isAdmin = isAdmin,
                    onUserIconClick = { openAuthModal(user != null) },
                    onAdminClick = { navigateTo(ROUTE_ADMIN) }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val badgeCount = when (dest.route) {
                                ROUTE_NOTIFICATIONS -> unreadNotifCount
                                ROUTE_ADMIN -> pendingAdminCount
                                else -> 0
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                modifier = Modifier.testTag(dest.testTag),
                                icon = {
                                    val iconVector = if (selected) dest.selectedIcon else dest.unselectedIcon
                                    if (badgeCount > 0) {
                                        BadgedBox(badge = { Badge { Text(badgeCount.coerceAtMost(99).toString()) } }) {
                                            Icon(iconVector, contentDescription = stringResource(dest.labelRes))
                                        }
                                    } else {
                                        Icon(iconVector, contentDescription = stringResource(dest.labelRes))
                                    }
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val badgeCount = when (dest.route) {
                                ROUTE_NOTIFICATIONS -> unreadNotifCount
                                ROUTE_ADMIN -> pendingAdminCount
                                else -> 0
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                modifier = Modifier.testTag(dest.testTag),
                                icon = {
                                    val iconVector = if (selected) dest.selectedIcon else dest.unselectedIcon
                                    if (badgeCount > 0) {
                                        BadgedBox(badge = { Badge { Text(badgeCount.coerceAtMost(99).toString()) } }) {
                                            Icon(iconVector, contentDescription = stringResource(dest.labelRes))
                                        }
                                    } else {
                                        Icon(iconVector, contentDescription = stringResource(dest.labelRes))
                                    }
                                },
                                label = { Text(stringResource(dest.labelRes)) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_JOBS,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ROUTE_JOBS) {
                        JobsExploreScreen(
                            jobsState = publishedJobsState,
                            userProfile = userProfile,
                            isGuest = isGuest,
                            isAdmin = isAdmin,
                            appConfig = appConfig,
                            restaurantSummaries = restaurantSummaries,
                            onJobClick = { selectedJob = it },
                            onToggleFavorite = { jobId ->
                                val activeProfile = userProfile
                                val activeVm = sessionViewModel
                                if (activeProfile == null || activeVm == null) {
                                    openAuthModal(false)
                                } else {
                                    activeVm.toggleFavorite(jobId, activeProfile.favoriteJobIds) { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                }
                            },
                            onNavigateToPublish = { navigateTo(ROUTE_PUBLISH) },
                            onOpenAuthSheet = { openAuthModal(false) }
                        )
                    }

                    composable(ROUTE_PUBLISH) {
                        PublishJobScreen(
                            userProfile = userProfile,
                            isGuest = isGuest,
                            myPendingJobsState = myPendingJobsState,
                            isSubmitting = isSubmitting,
                            onRequireAuth = { openAuthModal(false) },
                            onSubmitJob = { rest, title, restType, spec, city, shift, age, salary, exp, notes, phone, onSuccess, onError ->
                                val activeVm = sessionViewModel
                                val activeProfile = userProfile
                                if (activeVm == null || activeProfile == null) {
                                    openAuthModal(false)
                                } else {
                                    val submitterName = activeProfile.fullName.ifBlank {
                                        user?.displayName ?: "عميل"
                                    }
                                    activeVm.submitJobForApproval(
                                        submitterName = submitterName,
                                        restaurant = rest,
                                        title = title,
                                        restaurantType = restType,
                                        specialty = spec,
                                        city = city,
                                        shift = shift,
                                        age = age,
                                        salary = salary,
                                        experience = exp,
                                        notes = notes,
                                        phone = phone
                                    ) { res ->
                                        res.onSuccess {
                                            onSuccess()
                                            scope.launch {
                                                snackbarHostState.showSnackbar(context.getString(R.string.publish_success_msg))
                                            }
                                        }.onFailure { err ->
                                            onError(unwrapFirestoreMessage(err, "تعذر إرسال الوظيفة"))
                                        }
                                    }
                                }
                            },
                            onDeletePendingJob = { pendingId ->
                                val activeVm = sessionViewModel
                                if (activeVm != null) {
                                    activeVm.deleteMyPendingJob(pendingId) { res ->
                                        res.onSuccess {
                                            scope.launch { snackbarHostState.showSnackbar("تم حذف الإعلان.") }
                                        }.onFailure { err ->
                                            scope.launch { snackbarHostState.showSnackbar(unwrapFirestoreMessage(err, "تعذر الحذف")) }
                                        }
                                    }
                                }
                            }
                        )
                    }

                    composable(ROUTE_FAVORITES) {
                        FavoritesScreen(
                            jobsState = publishedJobsState,
                            favoriteIds = userProfile?.favoriteJobIds.orEmpty(),
                            isGuest = isGuest,
                            restaurantSummaries = restaurantSummaries,
                            onRequireAuth = { openAuthModal(false) },
                            onJobClick = { selectedJob = it },
                            onToggleFavorite = { jobId ->
                                val activeProfile = userProfile
                                val activeVm = sessionViewModel
                                if (activeProfile == null || activeVm == null) {
                                    openAuthModal(false)
                                } else {
                                    activeVm.toggleFavorite(jobId, activeProfile.favoriteJobIds) { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                }
                            }
                        )
                    }

                    composable(ROUTE_NOTIFICATIONS) {
                        NotificationsScreen(
                            notificationsState = notificationsState,
                            onMarkNotificationsRead = {
                                publicViewModel.markAllNotificationsRead()
                            }
                        )
                    }

                    composable(ROUTE_PROFILE) {
                        ProfileScreen(
                            userEmail = user?.email.orEmpty(),
                            userProfile = userProfile,
                            isGuest = isGuest,
                            myApplicationsState = myApplicationsState,
                            ratingsByAppId = ratingsByApplicationId,
                            appConfig = appConfig,
                            isSubmitting = isSubmitting,
                            onConfirmApplicationHired = { applicationId ->
                                sessionViewModel?.confirmApplicationHired(applicationId) { res ->
                                    res.onSuccess {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(context.getString(R.string.confirm_hired_success))
                                        }
                                    }.onFailure { err ->
                                        scope.launch {
                                            snackbarHostState.showSnackbar(unwrapFirestoreMessage(err, "تعذر تأكيد التوظيف"))
                                        }
                                    }
                                }
                            },
                            onSubmitRating = { app, stars, comment, onSuccess, onError ->
                                val activeVm = sessionViewModel
                                val reviewerName = userProfile?.fullName.orEmpty().ifBlank { app.applicantName }
                                if (activeVm == null) {
                                    openAuthModal(false)
                                } else {
                                    activeVm.submitRestaurantRating(app, reviewerName, stars, comment) { res ->
                                        res.onSuccess {
                                            onSuccess()
                                            scope.launch {
                                                snackbarHostState.showSnackbar(context.getString(R.string.rate_success_msg))
                                            }
                                        }.onFailure { err ->
                                            onError(unwrapFirestoreMessage(err, "تعذر إرسال التقييم"))
                                        }
                                    }
                                }
                            },
                            onRequireAuth = { openAuthModal(false) },
                            onSaveProfile = { fullName, phone, city, onError ->
                                sessionViewModel?.saveUserProfile(fullName, phone, city, isNewProfile = false) { res ->
                                    res.onSuccess {
                                        scope.launch { snackbarHostState.showSnackbar("تم حفظ بياناتك الشخصية بنجاح.") }
                                    }.onFailure { err ->
                                        onError(unwrapFirestoreMessage(err, "تعذر حفظ البيانات"))
                                    }
                                }
                            },
                            onSaveCv = { spec, exp, skills, avail, fName, fUri, onSuccess, onError ->
                                val activeVm = sessionViewModel
                                if (activeVm == null) {
                                    openAuthModal(false)
                                } else {
                                    activeVm.saveUserCv(spec, exp, skills, avail, fName, fUri) { res ->
                                        res.onSuccess {
                                            onSuccess()
                                        }.onFailure { err ->
                                            onError(unwrapFirestoreMessage(err, "تعذر حفظ السيرة الذاتية"))
                                        }
                                    }
                                }
                            },
                            onShowMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            },
                            onSignOut = {
                                signOutWithCleanup(credentialManager, scope) {
                                    selectedJobContactPhone = null
                                }
                            },
                            isDarkMode = isDarkMode,
                            onToggleDarkMode = onToggleDarkMode
                        )
                    }

                    if (isAdmin && sessionViewModel != null) {
                        composable(ROUTE_ADMIN) {
                            AdminScreen(
                                pendingJobsState = adminPendingState,
                                publishedJobsState = publishedJobsState,
                                applicationsState = adminAppsState,
                                notificationsState = notificationsState,
                                ratingsState = ratingsState,
                                appConfig = appConfig,
                                isSubmitting = isSubmitting,
                                onApprovePending = { pending ->
                                    sessionViewModel.approveAndPublishPendingJob(pending) { res ->
                                        res.onSuccess {
                                            scope.launch { snackbarHostState.showSnackbar("تمت الموافقة ونشر الوظيفة للجميع!") }
                                        }.onFailure { err ->
                                            scope.launch { snackbarHostState.showSnackbar(unwrapFirestoreMessage(err, "تعذر النشر")) }
                                        }
                                    }
                                },
                                onRejectPending = { pendingId, reason ->
                                    sessionViewModel.rejectPendingJob(pendingId, reason) { res ->
                                        res.onSuccess {
                                            scope.launch { snackbarHostState.showSnackbar("تم رفض الإعلان.") }
                                        }.onFailure { err ->
                                            scope.launch { snackbarHostState.showSnackbar(unwrapFirestoreMessage(err, "تعذر الرفض")) }
                                        }
                                    }
                                },
                                onDeletePending = { pendingId ->
                                    sessionViewModel.deleteMyPendingJob(pendingId) { res ->
                                        res.onSuccess {
                                            scope.launch { snackbarHostState.showSnackbar("تم حذف سجل طلب النشر.") }
                                        }.onFailure { err ->
                                            scope.launch { snackbarHostState.showSnackbar(unwrapFirestoreMessage(err, "تعذر الحذف")) }
                                        }
                                    }
                                },
                                onPublishDirect = { rest, t, rt, sp, c, sh, ag, sal, exp, nt, ph ->
                                    sessionViewModel.publishJobDirectAsAdmin(rest, t, rt, sp, c, sh, ag, sal, exp, nt, ph) { res ->
                                        res.onSuccess {
                                            scope.launch { snackbarHostState.showSnackbar("تم نشر الوظيفة مباشرة!") }
                                        }.onFailure { err ->
                                            scope.launch { snackbarHostState.showSnackbar(unwrapFirestoreMessage(err, "تعذر النشر")) }
                                        }
                                    }
                                },
                                onFetchPublishedJobPhone = { job ->
                                    sessionViewModel.getJobContactPhone(job.id, job.phone).getOrNull() ?: job.phone
                                },
                                onUpdatePublishedJob = { jobId, rest, t, rt, sp, c, sh, ag, sal, exp, nt, ph, notifyUsers ->
                                    sessionViewModel.updatePublishedJob(
                                        jobId = jobId,
                                        restaurant = rest,
                                        title = t,
                                        restaurantType = rt,
                                        specialty = sp,
                                        city = c,
                                        shift = sh,
                                        age = ag,
                                        salary = sal,
                                        experience = exp,
                                        notes = nt,
                                        phone = ph,
                                        notifyUsers = notifyUsers
                                    ) { res ->
                                        res.onSuccess {
                                            val msg = if (notifyUsers) {
                                                "تم تحديث الوظيفة وإرسال إشعار للعملاء."
                                            } else {
                                                "تم تحديث بيانات الوظيفة بنجاح."
                                            }
                                            scope.launch { snackbarHostState.showSnackbar(msg) }
                                        }.onFailure { err ->
                                            scope.launch { snackbarHostState.showSnackbar(unwrapFirestoreMessage(err, "تعذر التحديث")) }
                                        }
                                    }
                                },
                                onDeletePublishedJob = { jobId ->
                                    sessionViewModel.deletePublishedJob(jobId) { res ->
                                        res.onSuccess {
                                            scope.launch { snackbarHostState.showSnackbar("تم حذف الوظيفة.") }
                                        }.onFailure { err ->
                                            scope.launch { snackbarHostState.showSnackbar(unwrapFirestoreMessage(err, "تعذر الحذف")) }
                                        }
                                    }
                                },
                                onMarkApplicationHired = { applicationId ->
                                    sessionViewModel.confirmApplicationHired(applicationId) { res ->
                                        res.onSuccess {
                                            scope.launch { snackbarHostState.showSnackbar("تم تأكيد توظيف المتقدم بنجاح.") }
                                        }.onFailure { err ->
                                            scope.launch { snackbarHostState.showSnackbar(unwrapFirestoreMessage(err, "تعذر التحديث")) }
                                        }
                                    }
                                },
                                onDeleteRating = { ratingId ->
                                    sessionViewModel.deleteRestaurantRating(ratingId) { res ->
                                        res.onSuccess {
                                            scope.launch { snackbarHostState.showSnackbar("تم حذف التقييم.") }
                                        }.onFailure { err ->
                                            scope.launch { snackbarHostState.showSnackbar(unwrapFirestoreMessage(err, "تعذر الحذف")) }
                                        }
                                    }
                                },
                                onSendNotification = { title, body ->
                                    sessionViewModel.sendBroadcastNotification(title, body) { res ->
                                        res.onSuccess {
                                            scope.launch { snackbarHostState.showSnackbar("تم إرسال الإشعار للجميع.") }
                                        }.onFailure { err ->
                                            scope.launch { snackbarHostState.showSnackbar(unwrapFirestoreMessage(err, "تعذر الإرسال")) }
                                        }
                                    }
                                },
                                onDeleteNotification = { notifId ->
                                    sessionViewModel.deleteNotification(notifId) { res ->
                                        res.onFailure { err ->
                                            scope.launch { snackbarHostState.showSnackbar(unwrapFirestoreMessage(err, "تعذر الحذف")) }
                                        }
                                    }
                                },
                                onSaveConfig = { title, wa, em, bText, bEn, qEn ->
                                    sessionViewModel.saveAppConfig(title, wa, em, bText, bEn, qEn, previousConfig = appConfig) { res ->
                                        res.onSuccess { sentBannerNotif ->
                                            val msg = if (sentBannerNotif) {
                                                "تم حفظ الإعدادات وإرسال إشعار الشريط الإعلاني للعملاء."
                                            } else {
                                                "تم حفظ الإعدادات."
                                            }
                                            scope.launch { snackbarHostState.showSnackbar(msg) }
                                        }.onFailure { err ->
                                            scope.launch { snackbarHostState.showSnackbar(unwrapFirestoreMessage(err, "تعذر الحفظ")) }
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    selectedJob?.let { job ->
        JobDetailSheet(
            job = job,
            isFavorite = userProfile?.favoriteJobIds?.contains(job.id) == true,
            isAuthenticated = isSignedInAndOnboarded,
            contactPhone = selectedJobContactPhone,
            isContactLoading = isContactLoading,
            quickApplyEnabled = appConfig.quickApplyEnabled,
            userProfile = userProfile,
            isSubmitting = isSubmitting,
            ratingSummary = restaurantSummaries[normalizeRestaurantKey(job.restaurant)],
            onDismiss = { selectedJob = null },
            onRequireAuth = { openAuthModal(false) },
            onToggleFavorite = {
                val activeProfile = userProfile
                val activeVm = sessionViewModel
                if (activeProfile == null || activeVm == null) {
                    openAuthModal(false)
                } else {
                    activeVm.toggleFavorite(job.id, activeProfile.favoriteJobIds) { msg ->
                        scope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                }
            },
            onSubmitApplication = { name, phone, bio, cvName, cvSnapshot, saveAsDefaultCv, cvUri, onSuccess, onError ->
                val activeVm = sessionViewModel
                if (activeVm == null || userProfile == null) {
                    openAuthModal(false)
                } else {
                    activeVm.submitApplication(job, name, phone, bio, cvName, cvSnapshot) { res ->
                        res.onSuccess {
                            if (saveAsDefaultCv && (bio.trim().length >= 2 || cvName.isNotBlank())) {
                                activeVm.saveUserCv(
                                    cvSpecialty = userProfile.cvSpecialty,
                                    cvExperienceYears = userProfile.cvExperienceYears,
                                    cvSkills = bio.trim().take(400),
                                    cvAvailability = userProfile.cvAvailability,
                                    cvFileName = cvName.trim().take(120),
                                    cvFileUri = cvUri.trim().take(300)
                                ) { }
                            }
                            onSuccess()
                            scope.launch {
                                snackbarHostState.showSnackbar(context.getString(R.string.apply_success))
                            }
                        }.onFailure { err ->
                            onError(unwrapFirestoreMessage(err, "تعذر إرسال الطلب"))
                        }
                    }
                }
            }
        )
    }

    if (showAuthSheet) {
        val handleAuthSuccess: () -> Unit = {
            currentUser = firebaseAuth.currentUser
            forceAuthSignInView = false
            if (firebaseAuth.currentUser?.uid == IraqiConstants.ADMIN_UID) {
                showAuthSheet = false
            }
        }
        AuthModalSheet(
            isSignedIn = user != null,
            defaultDisplayName = user?.displayName.orEmpty(),
            profileState = profileState,
            isSubmitting = isSubmitting,
            onDismiss = {
                forceAuthSignInView = false
                showAuthSheet = false
            },
            onGoogleSignInSuccess = handleAuthSuccess,
            onSaveProfile = { fullName, phone, city, onError ->
                sessionViewModel?.saveUserProfile(fullName, phone, city, isNewProfile = true) { res ->
                    res.onSuccess {
                        forceAuthSignInView = false
                        showAuthSheet = false
                        scope.launch { snackbarHostState.showSnackbar("تم إنشاء حسابك بنجاح!") }
                    }.onFailure { err ->
                        onError(unwrapFirestoreMessage(err, "تعذر حفظ الاسم الشخصي"))
                    }
                }
            },
            currentUserEmail = user?.email.orEmpty(),
            isAdmin = isAdmin,
            forceShowSignIn = forceAuthSignInView,
            onSignOut = {
                signOutWithCleanup(credentialManager, scope) {
                    currentUser = null
                    forceAuthSignInView = false
                    selectedJobContactPhone = null
                }
            },
            onOpenAdminPanel = {
                navigateTo(ROUTE_ADMIN)
            }
        )
    }
}
