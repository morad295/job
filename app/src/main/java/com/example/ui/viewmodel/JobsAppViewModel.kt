package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.example.R
import com.example.data.firebase.JobsRepository
import com.example.data.firebase.unwrapFirestoreMessage
import com.example.data.model.AppConfig
import com.example.data.model.JobApplication
import com.example.data.model.JobListing
import com.example.data.model.JobNotification
import com.example.data.model.PendingJob
import com.example.data.model.RestaurantRating
import com.example.data.model.RestaurantRatingSummary
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.normalizeRestaurantKey
import com.example.notifications.JobNotificationHelper
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

class PublicFeedViewModel(
    private val repository: JobsRepository,
    private val notificationHelper: JobNotificationHelper
) : ViewModel() {

    private val readTrigger = MutableStateFlow(0)

    val publishedJobs: StateFlow<UiState<List<JobListing>>> = repository.observePublishedJobs()
        .onEach { list ->
            notificationHelper.handleIncomingJobsSnapshot(
                sourceKey = COLLECTION_JOBS_EN,
                jobs = list,
                isFromCache = false
            )
        }
        .toUiStateFlow("تعذر تحميل الوظائف")
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val notifications: StateFlow<UiState<List<JobNotification>>> = repository.observeNotifications()
        .onEach { list ->
            notificationHelper.handleIncomingNotificationsSnapshot(
                sourceKey = COLLECTION_NOTIFS_EN,
                notifications = list,
                isFromCache = false
            )
        }
        .toUiStateFlow("تعذر تحميل الإشعارات")
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val unreadNotificationsCount: StateFlow<Int> = combine(notifications, readTrigger) { state, _ ->
        val list = (state as? UiState.Success)?.data.orEmpty()
        notificationHelper.computeUnreadCount(list)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = 0
    )

    val ratings: StateFlow<UiState<List<RestaurantRating>>> = repository.observePublishedRatings()
        .toUiStateFlow("تعذر تحميل تقييمات المطاعم")
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val restaurantSummaries: StateFlow<Map<String, RestaurantRatingSummary>> = ratings
        .map { state ->
            val list = (state as? UiState.Success)?.data.orEmpty()
            list.groupBy { normalizeRestaurantKey(it.restaurant) }
                .filterKeys { it.isNotBlank() }
                .mapValues { (key, reviews) ->
                    val avg = reviews.map { it.stars }.average()
                    RestaurantRatingSummary(
                        restaurantKey = key,
                        restaurantName = reviews.first().restaurant,
                        averageStars = avg,
                        reviewCount = reviews.size,
                        reviews = reviews
                    )
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyMap()
        )

    val ratingsByApplicationId: StateFlow<Map<String, RestaurantRating>> = ratings
        .map { state ->
            val list = (state as? UiState.Success)?.data.orEmpty()
            list.associateBy { it.applicationId }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyMap()
        )

    val appConfig: StateFlow<AppConfig> = repository.observeAppConfig()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = AppConfig()
        )

    init {
        startRealtimeAndOneSecondMonitor()
    }

    private fun startRealtimeAndOneSecondMonitor() {
        viewModelScope.launch {
            repository.observeArabicNotifications(notificationHelper)
                .catch { /* Handled per-source without terminating ViewModel */ }
                .collect { (items, isFromCache) ->
                    notificationHelper.handleIncomingNotificationsSnapshot(
                        sourceKey = JobsRepository.COLLECTION_NOTIFS_AR,
                        notifications = items,
                        isFromCache = isFromCache
                    )
                }
        }

        viewModelScope.launch {
            repository.observeArabicJobs(notificationHelper)
                .catch { /* Handled per-source without terminating ViewModel */ }
                .collect { (items, isFromCache) ->
                    notificationHelper.handleIncomingJobsSnapshot(
                        sourceKey = JobsRepository.COLLECTION_JOBS_AR,
                        jobs = items,
                        isFromCache = isFromCache
                    )
                }
        }

        viewModelScope.launch {
            while (isActive) {
                pollAllSourcesOnce()
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private suspend fun pollAllSourcesOnce() {
        try {
            val arNotifs = repository.fetchLatestArabicNotificationsOnce(notificationHelper, Source.SERVER)
            notificationHelper.handleIncomingNotificationsSnapshot(
                sourceKey = JobsRepository.COLLECTION_NOTIFS_AR,
                notifications = arNotifs,
                isFromCache = false
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }

        try {
            val enNotifs = repository.fetchLatestNotificationsOnce(Source.SERVER)
            notificationHelper.handleIncomingNotificationsSnapshot(
                sourceKey = COLLECTION_NOTIFS_EN,
                notifications = enNotifs,
                isFromCache = false
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }

        try {
            val arJobs = repository.fetchLatestArabicJobsOnce(notificationHelper, Source.SERVER)
            notificationHelper.handleIncomingJobsSnapshot(
                sourceKey = JobsRepository.COLLECTION_JOBS_AR,
                jobs = arJobs,
                isFromCache = false
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }

        try {
            val enJobs = repository.fetchLatestPublishedJobsOnce(Source.SERVER)
            notificationHelper.handleIncomingJobsSnapshot(
                sourceKey = COLLECTION_JOBS_EN,
                jobs = enJobs,
                isFromCache = false
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    fun markAllNotificationsRead() {
        val list = (notifications.value as? UiState.Success)?.data.orEmpty()
        notificationHelper.markAllAsRead(list)
        readTrigger.value += 1
    }

    private fun <T> Flow<T>.toUiStateFlow(fallbackError: String): Flow<UiState<T>> {
        return map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error(unwrapFirestoreMessage(firestoreError ?: error, fallbackError)))
            }
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5000L
        const val POLL_INTERVAL_MS = 1_000L
        private const val COLLECTION_JOBS_EN = "jobs"
        private const val COLLECTION_NOTIFS_EN = "notifications"

        fun factory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                val app = checkNotNull(extras[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                return PublicFeedViewModel(JobsRepository(db), JobNotificationHelper(app)) as T
            }
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class JobsAppViewModel(
    private val repository: JobsRepository,
    val currentUserId: String
) : ViewModel() {

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    val isAdmin: StateFlow<Boolean> = repository.observeIsAdmin(currentUserId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = repository.isAuthorizedAdmin()
        )

    val userProfile: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .toUiStateFlow("تعذر تحميل الملف الشخصي")
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val myPendingJobs: StateFlow<UiState<List<PendingJob>>> = repository.observeMyPendingJobs(currentUserId)
        .toUiStateFlow("تعذر تحميل إعلاناتك المرسلة")
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val myApplications: StateFlow<UiState<List<JobApplication>>> = repository.observeMyApplications(currentUserId)
        .toUiStateFlow("تعذر تحميل طلبات التقديم")
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val adminPendingJobs: StateFlow<UiState<List<PendingJob>>> = isAdmin
        .flatMapLatest { admin ->
            if (admin) {
                repository.observeAllPendingJobsForAdmin()
                    .toUiStateFlow("تعذر تحميل طلبات النشر")
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val adminApplications: StateFlow<UiState<List<JobApplication>>> = isAdmin
        .flatMapLatest { admin ->
            if (admin) {
                repository.observeAllApplicationsForAdmin()
                    .toUiStateFlow("تعذر تحميل طلبات المتقدمين")
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    suspend fun getJobContactPhone(jobId: String, legacyFallbackPhone: String): Result<String> {
        return repository.getJobContactPhone(jobId, legacyFallbackPhone)
    }

    fun saveUserProfile(
        fullName: String,
        phone: String,
        city: String,
        isNewProfile: Boolean,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.saveUserProfile(fullName, phone, city, isNewProfile)
            _isSubmitting.value = false
            onResult(result)
        }
    }

    fun saveUserCv(
        cvSpecialty: String,
        cvExperienceYears: String,
        cvSkills: String,
        cvAvailability: String,
        cvFileName: String,
        cvFileUri: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.saveUserCv(
                cvSpecialty = cvSpecialty,
                cvExperienceYears = cvExperienceYears,
                cvSkills = cvSkills,
                cvAvailability = cvAvailability,
                cvFileName = cvFileName,
                cvFileUri = cvFileUri
            )
            _isSubmitting.value = false
            onResult(result)
        }
    }

    fun toggleFavorite(jobId: String, currentFavorites: List<String>, onError: (String) -> Unit) {
        viewModelScope.launch {
            val result = repository.toggleFavorite(jobId, currentFavorites)
            result.onFailure { err ->
                onError(unwrapFirestoreMessage(err, "تعذر تحديث المفضلة"))
            }
        }
    }

    fun submitJobForApproval(
        submitterName: String,
        restaurant: String,
        title: String,
        restaurantType: String,
        specialty: String,
        city: String,
        shift: String,
        age: String,
        salary: String,
        experience: String,
        notes: String,
        phone: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.submitPendingJob(
                submitterName = submitterName,
                restaurant = restaurant,
                title = title,
                restaurantType = restaurantType,
                specialty = specialty,
                city = city,
                shift = shift,
                age = age,
                salary = salary,
                experience = experience,
                notes = notes,
                phone = phone
            )
            _isSubmitting.value = false
            onResult(result)
        }
    }

    fun deleteMyPendingJob(pendingId: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.deleteMyPendingJob(pendingId)
            _isSubmitting.value = false
            onResult(result)
        }
    }

    fun submitApplication(
        job: JobListing,
        applicantName: String,
        applicantPhone: String,
        bio: String,
        cvFileName: String,
        cvSnapshot: String = "",
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.submitApplication(
                job = job,
                applicantName = applicantName,
                applicantPhone = applicantPhone,
                bio = bio,
                cvFileName = cvFileName,
                cvSnapshot = cvSnapshot
            )
            _isSubmitting.value = false
            onResult(result)
        }
    }

    fun confirmApplicationHired(applicationId: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.confirmApplicationHired(applicationId)
            _isSubmitting.value = false
            onResult(result)
        }
    }

    fun submitRestaurantRating(
        application: JobApplication,
        reviewerName: String,
        stars: Int,
        comment: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.submitRestaurantRating(
                application = application,
                reviewerName = reviewerName,
                stars = stars,
                comment = comment
            )
            _isSubmitting.value = false
            onResult(result)
        }
    }

    fun deleteRestaurantRating(ratingId: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.deleteRestaurantRating(ratingId)
            _isSubmitting.value = false
            onResult(result)
        }
    }

    fun approveAndPublishPendingJob(pendingJob: PendingJob, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.approveAndPublishPendingJob(pendingJob)
            _isSubmitting.value = false
            onResult(result)
        }
    }

    fun rejectPendingJob(pendingId: String, reason: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.rejectPendingJob(pendingId, reason)
            _isSubmitting.value = false
            onResult(result)
        }
    }

    fun publishJobDirectAsAdmin(
        restaurant: String,
        title: String,
        restaurantType: String,
        specialty: String,
        city: String,
        shift: String,
        age: String,
        salary: String,
        experience: String,
        notes: String,
        phone: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.publishJobDirectAsAdmin(
                restaurant = restaurant,
                title = title,
                restaurantType = restaurantType,
                specialty = specialty,
                city = city,
                shift = shift,
                age = age,
                salary = salary,
                experience = experience,
                notes = notes,
                phone = phone
            )
            _isSubmitting.value = false
            onResult(result)
        }
    }

    fun updatePublishedJob(
        jobId: String,
        restaurant: String,
        title: String,
        restaurantType: String,
        specialty: String,
        city: String,
        shift: String,
        age: String,
        salary: String,
        experience: String,
        notes: String,
        phone: String,
        notifyUsers: Boolean,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.updatePublishedJob(
                jobId = jobId,
                restaurant = restaurant,
                title = title,
                restaurantType = restaurantType,
                specialty = specialty,
                city = city,
                shift = shift,
                age = age,
                salary = salary,
                experience = experience,
                notes = notes,
                phone = phone,
                notifyUsers = notifyUsers
            )
            _isSubmitting.value = false
            onResult(result)
        }
    }

    fun deletePublishedJob(jobId: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.deletePublishedJob(jobId)
            _isSubmitting.value = false
            onResult(result)
        }
    }

    fun sendBroadcastNotification(title: String, body: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.sendBroadcastNotification(title, body)
            _isSubmitting.value = false
            onResult(result)
        }
    }

    fun deleteNotification(notifId: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.deleteNotification(notifId)
            _isSubmitting.value = false
            onResult(result)
        }
    }

    fun saveAppConfig(
        appTitle: String,
        whatsapp: String,
        email: String,
        bannerText: String,
        bannerEnabled: Boolean,
        quickApplyEnabled: Boolean,
        previousConfig: AppConfig? = null,
        onResult: (Result<Boolean>) -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.saveAppConfig(
                appTitle = appTitle,
                whatsapp = whatsapp,
                email = email,
                bannerText = bannerText,
                bannerEnabled = bannerEnabled,
                quickApplyEnabled = quickApplyEnabled,
                previousConfig = previousConfig
            )
            _isSubmitting.value = false
            onResult(result)
        }
    }

    private fun <T> Flow<T>.toUiStateFlow(fallbackError: String): Flow<UiState<T>> {
        return map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error(unwrapFirestoreMessage(firestoreError ?: error, fallbackError)))
            }
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5000L

        fun factory(currentUserId: String): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                val app = checkNotNull(extras[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                return JobsAppViewModel(JobsRepository(db), currentUserId) as T
            }
        }
    }
}
