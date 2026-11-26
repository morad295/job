package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.AppConfig
import com.example.data.model.IraqiConstants
import com.example.data.model.JobApplication
import com.example.data.model.JobContact
import com.example.data.model.JobListing
import com.example.data.model.JobNotification
import com.example.data.model.PendingJob
import com.example.data.model.RestaurantRating
import com.example.data.model.UserProfile
import com.example.notifications.JobNotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.cancellation.CancellationException

class JobsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("يجب تسجيل الدخول عبر Google أولاً.")
    }

    fun isAuthorizedAdmin(): Boolean {
        return IraqiConstants.isAuthorizedAdmin(auth.currentUser?.uid)
    }

    private fun requireAdminUid(): String {
        val uid = requireUserId()
        if (!IraqiConstants.isAuthorizedAdmin(uid)) {
            throw SecurityException("هذه الصلاحية متاحة لحساب الإدارة المصرح له فقط.")
        }
        return uid
    }

    // --- Public Streams (Accessible to Guests & Signed-In Users; No PII exposed) ---

    fun observePublishedJobs(): Flow<List<JobListing>> =
        db.collection("jobs")
            .whereEqualTo("status", "published")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    JobListing::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                handleFirestoreError(fsErr ?: error, OperationType.LIST, "jobs")
                throw error
            }

    fun observeNotifications(): Flow<List<JobNotification>> =
        db.collection("notifications")
            .whereEqualTo("audience", "all")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    JobNotification::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                handleFirestoreError(fsErr ?: error, OperationType.LIST, "notifications")
                throw error
            }

    suspend fun fetchLatestNotificationsOnce(source: Source = Source.DEFAULT): List<JobNotification> {
        val path = "notifications"
        return try {
            val snapshot = db.collection(path)
                .whereEqualTo("audience", "all")
                .get(source)
                .await()
            snapshot.toObjects(
                JobNotification::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            throw e
        }
    }

    suspend fun fetchLatestPublishedJobsOnce(source: Source = Source.DEFAULT): List<JobListing> {
        val path = "jobs"
        return try {
            val snapshot = db.collection(path)
                .whereEqualTo("status", "published")
                .get(source)
                .await()
            snapshot.toObjects(
                JobListing::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            throw e
        }
    }

    suspend fun fetchLatestArabicNotificationsOnce(
        helper: JobNotificationHelper,
        source: Source = Source.SERVER
    ): List<JobNotification> {
        val path = COLLECTION_NOTIFS_AR
        return try {
            val snapshot = db.collection(path)
                .get(source)
                .await()
            snapshot.documents
                .map { helper.notificationFromDocument(it) }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            throw e
        }
    }

    suspend fun fetchLatestArabicJobsOnce(
        helper: JobNotificationHelper,
        source: Source = Source.SERVER
    ): List<JobListing> {
        val path = COLLECTION_JOBS_AR
        return try {
            val snapshot = db.collection(path)
                .get(source)
                .await()
            snapshot.documents
                .map { helper.jobFromDocument(it) }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            throw e
        }
    }

    fun observeArabicNotifications(
        helper: JobNotificationHelper
    ): Flow<Pair<List<JobNotification>, Boolean>> =
        db.collection(COLLECTION_NOTIFS_AR)
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                val list = snapshot.documents
                    .map { helper.notificationFromDocument(it) }
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                list to snapshot.metadata.isFromCache
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                handleFirestoreError(fsErr ?: error, OperationType.LIST, COLLECTION_NOTIFS_AR)
                throw error
            }

    fun observeArabicJobs(
        helper: JobNotificationHelper
    ): Flow<Pair<List<JobListing>, Boolean>> =
        db.collection(COLLECTION_JOBS_AR)
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                val list = snapshot.documents
                    .map { helper.jobFromDocument(it) }
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                list to snapshot.metadata.isFromCache
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                handleFirestoreError(fsErr ?: error, OperationType.LIST, COLLECTION_JOBS_AR)
                throw error
            }

    companion object {
        const val COLLECTION_JOBS_AR = "الوظائف"
        const val COLLECTION_NOTIFS_AR = "إشعارات"
    }

    fun observeAppConfig(): Flow<AppConfig> =
        db.collection("appConfig").document("settings")
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(
                        AppConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: AppConfig()
                } else {
                    AppConfig()
                }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                handleFirestoreError(fsErr ?: error, OperationType.GET, "appConfig/settings")
                emit(AppConfig())
            }

    // --- Authenticated Contact Phone Lookup ---

    suspend fun getJobContactPhone(jobId: String, legacyFallbackPhone: String = ""): Result<String> {
        var path = "jobs/$jobId/private/contact"
        return try {
            requireUserId()
            require(jobId.isNotBlank()) { "معرف الوظيفة غير صالح." }
            val docRef = db.collection("jobs").document(jobId)
                .collection("private").document("contact")
            path = docRef.path
            val snapshot = docRef.get().await()
            val phone = if (snapshot.exists()) {
                snapshot.toObject(JobContact::class.java)?.phone.orEmpty()
            } else {
                legacyFallbackPhone
            }
            Result.success(phone)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    // --- Authenticated User Streams & Actions ---

    fun observeIsAdmin(userId: String): Flow<Boolean> = flow {
        val uid = auth.currentUser?.uid
        emit(uid != null && uid == userId && IraqiConstants.isAuthorizedAdmin(uid))
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveUserProfile(
        fullName: String,
        phone: String,
        city: String,
        isNewProfile: Boolean
    ): Result<Unit> {
        val trimmedName = fullName.trim()
        val trimmedPhone = phone.trim()
        val trimmedCity = city.trim()
        if (trimmedName.length !in 2..80) {
            return Result.failure(IllegalArgumentException("الاسم الشخصي يجب أن يكون بين ٢ و ٨٠ حرفاً."))
        }
        if (trimmedPhone.length > 20) {
            return Result.failure(IllegalArgumentException("رقم الهاتف طويل جداً."))
        }
        if (trimmedCity.length > 40) {
            return Result.failure(IllegalArgumentException("اسم المحافظة غير صالح."))
        }
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            if (isNewProfile) {
                val payload = mapOf(
                    "userId" to uid,
                    "fullName" to trimmedName,
                    "phone" to trimmedPhone,
                    "city" to trimmedCity,
                    "favoriteJobIds" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "fullName" to trimmedName,
                        "phone" to trimmedPhone,
                        "city" to trimmedCity,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveUserCv(
        cvSpecialty: String,
        cvExperienceYears: String,
        cvSkills: String,
        cvAvailability: String,
        cvFileName: String,
        cvFileUri: String
    ): Result<Unit> {
        val cleanSpecialty = cvSpecialty.trim()
        val cleanExperience = cvExperienceYears.trim()
        val cleanSkills = cvSkills.trim()
        val cleanAvailability = cvAvailability.trim()
        val cleanFileName = cvFileName.trim()
        val cleanFileUri = cvFileUri.trim()

        if (cleanSpecialty.length > 60) {
            return Result.failure(IllegalArgumentException("التخصص يجب ألا يتجاوز ٦٠ حرفاً."))
        }
        if (cleanExperience.length > 40) {
            return Result.failure(IllegalArgumentException("سنوات الخبرة يجب ألا تتجاوز ٤٠ حرفاً."))
        }
        if (cleanSkills.length > 400) {
            return Result.failure(IllegalArgumentException("وصف المهارات والخبرات يجب ألا يتجاوز ٤٠٠ حرف."))
        }
        if (cleanAvailability.length > 40) {
            return Result.failure(IllegalArgumentException("التفرغ يجب ألا يتجاوز ٤٠ حرفاً."))
        }
        if (cleanFileName.length > 120) {
            return Result.failure(IllegalArgumentException("اسم الملف طويل جداً."))
        }

        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            docRef.update(
                mapOf(
                    "cvSpecialty" to cleanSpecialty,
                    "cvExperienceYears" to cleanExperience,
                    "cvSkills" to cleanSkills,
                    "cvAvailability" to cleanAvailability,
                    "cvFileName" to cleanFileName,
                    "cvFileUri" to cleanFileUri.take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleFavorite(jobId: String, currentFavorites: List<String>): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            require(jobId.isNotBlank()) { "معرف الوظيفة غير صالح." }
            val updated = if (currentFavorites.contains(jobId)) {
                currentFavorites.filterNot { it == jobId }
            } else {
                (listOf(jobId) + currentFavorites).distinct().take(50)
            }
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            docRef.update(
                mapOf(
                    "favoriteJobIds" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeMyPendingJobs(userId: String): Flow<List<PendingJob>> = flow {
        val uid = requireUserId()
        val path = "pendingJobs"
        emitAll(
            db.collection(path)
                .whereEqualTo("submittedBy", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PendingJob::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAllPendingJobsForAdmin(): Flow<List<PendingJob>> = flow {
        val uid = requireUserId()
        val path = "pendingJobs"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PendingJob::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun submitPendingJob(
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
        phone: String
    ): Result<Unit> {
        val validationError = validateJobFields(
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
        if (validationError != null) {
            return Result.failure(IllegalArgumentException(validationError))
        }
        val cleanSubmitter = submitterName.trim().ifBlank {
            auth.currentUser?.displayName?.trim().orEmpty().ifBlank { "مستخدم" }
        }.take(80)

        var path = "pendingJobs"
        return try {
            val uid = requireAdminUid()
            val docRef = db.collection("pendingJobs").document()
            path = docRef.path
            val payload = mapOf(
                "submittedBy" to uid,
                "submitterName" to cleanSubmitter,
                "restaurant" to restaurant.trim(),
                "title" to title.trim(),
                "restaurantType" to restaurantType.trim(),
                "specialty" to specialty.trim(),
                "city" to city.trim(),
                "shift" to shift.trim(),
                "age" to age.trim(),
                "salary" to salary.trim(),
                "experience" to experience.trim(),
                "notes" to notes.trim(),
                "phone" to phone.trim(),
                "status" to "pending",
                "rejectionReason" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMyPendingJob(pendingId: String): Result<Unit> {
        var path = "pendingJobs/$pendingId"
        return try {
            requireAdminUid()
            require(pendingId.isNotBlank()) { "معرف الطلب غير صالح." }
            val docRef = db.collection("pendingJobs").document(pendingId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun approveAndPublishPendingJob(pendingJob: PendingJob): Result<Unit> {
        val validationError = validateJobFields(
            restaurant = pendingJob.restaurant,
            title = pendingJob.title,
            restaurantType = pendingJob.restaurantType,
            specialty = pendingJob.specialty,
            city = pendingJob.city,
            shift = pendingJob.shift,
            age = pendingJob.age,
            salary = pendingJob.salary,
            experience = pendingJob.experience,
            notes = pendingJob.notes,
            phone = pendingJob.phone
        )
        if (validationError != null) {
            return Result.failure(IllegalArgumentException(validationError))
        }
        var path = "pendingJobs/${pendingJob.id}"
        return try {
            val adminUid = requireAdminUid()
            require(pendingJob.id.isNotBlank()) { "معرف الوظيفة المعلقة غير صالح." }
            val pendingRef = db.collection("pendingJobs").document(pendingJob.id)
            val newJobRef = db.collection("jobs").document()
            val contactRef = newJobRef.collection("private").document("contact")
            val notifRef = db.collection("notifications").document()
            path = pendingRef.path

            val cleanRestaurant = pendingJob.restaurant.trim()
            val cleanTitle = pendingJob.title.trim()
            val cleanType = pendingJob.restaurantType.trim()
            val cleanSpecialty = pendingJob.specialty.trim()
            val cleanCity = pendingJob.city.trim()
            val cleanSalary = pendingJob.salary.trim()

            val jobPayload = mapOf(
                "restaurant" to cleanRestaurant,
                "title" to cleanTitle,
                "restaurantType" to cleanType,
                "specialty" to cleanSpecialty,
                "city" to cleanCity,
                "shift" to pendingJob.shift.trim(),
                "age" to pendingJob.age.trim(),
                "salary" to cleanSalary,
                "experience" to pendingJob.experience.trim(),
                "notes" to pendingJob.notes.trim(),
                "status" to "published",
                "createdBy" to adminUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val contactPayload = mapOf(
                "phone" to pendingJob.phone.trim(),
                "createdBy" to adminUid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val pendingUpdate = mapOf(
                "restaurant" to cleanRestaurant,
                "title" to cleanTitle,
                "restaurantType" to cleanType,
                "specialty" to cleanSpecialty,
                "city" to cleanCity,
                "shift" to pendingJob.shift.trim(),
                "age" to pendingJob.age.trim(),
                "salary" to cleanSalary,
                "experience" to pendingJob.experience.trim(),
                "notes" to pendingJob.notes.trim(),
                "phone" to pendingJob.phone.trim(),
                "status" to "approved",
                "rejectionReason" to "",
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val autoNotification = buildNewJobNotificationPayload(
                jobId = newJobRef.id,
                title = cleanTitle,
                restaurant = cleanRestaurant,
                city = cleanCity,
                salary = cleanSalary,
                adminUid = adminUid
            )

            db.runBatch { batch ->
                batch.set(newJobRef, jobPayload)
                batch.set(contactRef, contactPayload)
                batch.update(pendingRef, pendingUpdate)
                batch.set(notifRef, autoNotification)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun rejectPendingJob(pendingId: String, reason: String): Result<Unit> {
        val cleanReason = reason.trim().ifBlank { "لم يستوفِ الإعلان شروط النشر" }.take(200)
        var path = "pendingJobs/$pendingId"
        return try {
            requireAdminUid()
            require(pendingId.isNotBlank())
            val pendingRef = db.collection("pendingJobs").document(pendingId)
            path = pendingRef.path
            pendingRef.update(
                mapOf(
                    "status" to "rejected",
                    "rejectionReason" to cleanReason,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun publishJobDirectAsAdmin(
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
        phone: String
    ): Result<Unit> {
        val validationError = validateJobFields(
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
        if (validationError != null) {
            return Result.failure(IllegalArgumentException(validationError))
        }
        var path = "jobs"
        return try {
            val adminUid = requireAdminUid()
            val newJobRef = db.collection("jobs").document()
            val contactRef = newJobRef.collection("private").document("contact")
            val notifRef = db.collection("notifications").document()
            path = newJobRef.path

            val cleanRestaurant = restaurant.trim()
            val cleanTitle = title.trim()
            val cleanCity = city.trim()
            val cleanSalary = salary.trim()

            val payload = mapOf(
                "restaurant" to cleanRestaurant,
                "title" to cleanTitle,
                "restaurantType" to restaurantType.trim(),
                "specialty" to specialty.trim(),
                "city" to cleanCity,
                "shift" to shift.trim(),
                "age" to age.trim(),
                "salary" to cleanSalary,
                "experience" to experience.trim(),
                "notes" to notes.trim(),
                "status" to "published",
                "createdBy" to adminUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val contactPayload = mapOf(
                "phone" to phone.trim(),
                "createdBy" to adminUid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val autoNotification = buildNewJobNotificationPayload(
                jobId = newJobRef.id,
                title = cleanTitle,
                restaurant = cleanRestaurant,
                city = cleanCity,
                salary = cleanSalary,
                adminUid = adminUid
            )

            db.runBatch { batch ->
                batch.set(newJobRef, payload)
                batch.set(contactRef, contactPayload)
                batch.set(notifRef, autoNotification)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePublishedJob(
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
        notifyUsers: Boolean
    ): Result<Unit> {
        val validationError = validateJobFields(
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
        if (validationError != null) {
            return Result.failure(IllegalArgumentException(validationError))
        }
        var path = "jobs/$jobId"
        return try {
            val adminUid = requireAdminUid()
            require(jobId.isNotBlank()) { "معرف الوظيفة غير صالح." }
            val jobRef = db.collection("jobs").document(jobId)
            val contactRef = jobRef.collection("private").document("contact")
            path = jobRef.path

            val contactExists = contactRef.get().await().exists()

            val cleanRestaurant = restaurant.trim()
            val cleanTitle = title.trim()
            val cleanCity = city.trim()
            val cleanSalary = salary.trim()

            val jobUpdates = mapOf(
                "restaurant" to cleanRestaurant,
                "title" to cleanTitle,
                "restaurantType" to restaurantType.trim(),
                "specialty" to specialty.trim(),
                "city" to cleanCity,
                "shift" to shift.trim(),
                "age" to age.trim(),
                "salary" to cleanSalary,
                "experience" to experience.trim(),
                "notes" to notes.trim(),
                "status" to "published",
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val contactUpdate = mapOf(
                "phone" to phone.trim(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val contactCreate = mapOf(
                "phone" to phone.trim(),
                "createdBy" to adminUid,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            db.runBatch { batch ->
                batch.update(jobRef, jobUpdates)
                if (contactExists) {
                    batch.update(contactRef, contactUpdate)
                } else {
                    batch.set(contactRef, contactCreate)
                }
                if (notifyUsers) {
                    val notifRef = db.collection("notifications").document()
                    batch.set(
                        notifRef,
                        buildUpdatedJobNotificationPayload(
                            jobId = jobId,
                            title = cleanTitle,
                            restaurant = cleanRestaurant,
                            city = cleanCity,
                            salary = cleanSalary,
                            adminUid = adminUid
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePublishedJob(jobId: String): Result<Unit> {
        var path = "jobs/$jobId"
        return try {
            requireAdminUid()
            require(jobId.isNotBlank())
            val jobRef = db.collection("jobs").document(jobId)
            val contactRef = jobRef.collection("private").document("contact")
            path = jobRef.path
            db.runBatch { batch ->
                batch.delete(contactRef)
                batch.delete(jobRef)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeMyApplications(userId: String): Flow<List<JobApplication>> = flow {
        val uid = requireUserId()
        val path = "applications"
        emitAll(
            db.collection(path)
                .whereEqualTo("applicantId", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        JobApplication::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAllApplicationsForAdmin(): Flow<List<JobApplication>> = flow {
        val uid = requireUserId()
        val path = "applications"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        JobApplication::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun submitApplication(
        job: JobListing,
        applicantName: String,
        applicantPhone: String,
        bio: String,
        cvFileName: String,
        cvSnapshot: String = ""
    ): Result<Unit> {
        val name = applicantName.trim()
        val phone = applicantPhone.trim()
        val cleanBio = bio.trim()
        val cleanCv = cvFileName.trim().ifBlank { "بدون ملف" }.take(120)
        val cleanSnapshot = cvSnapshot.trim().take(600)

        if (job.id.isBlank()) {
            return Result.failure(IllegalArgumentException("بيانات الوظيفة غير صالحة."))
        }
        if (name.length !in 2..80) {
            return Result.failure(IllegalArgumentException("الاسم يجب أن يكون بين ٢ و ٨٠ حرفاً."))
        }
        if (phone.length !in 7..20) {
            return Result.failure(IllegalArgumentException("يرجى إدخال رقم هاتف صحيح للتواصل."))
        }
        if (cleanBio.length !in 2..400) {
            return Result.failure(IllegalArgumentException("يرجى كتابة نبذة مختصرة عن خبرتك (٢ إلى ٤٠٠ حرف)."))
        }

        var path = "applications"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("applications").document()
            path = docRef.path
            val payload = mapOf(
                "jobId" to job.id,
                "jobTitle" to job.title.take(80),
                "restaurant" to job.restaurant.take(80),
                "applicantId" to uid,
                "applicantName" to name,
                "applicantPhone" to phone,
                "bio" to cleanBio,
                "cvFileName" to cleanCv,
                "cvSnapshot" to cleanSnapshot,
                "status" to "submitted",
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observePublishedRatings(): Flow<List<RestaurantRating>> =
        db.collection("ratings")
            .whereEqualTo("status", "published")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    RestaurantRating::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                handleFirestoreError(fsErr ?: error, OperationType.LIST, "ratings")
                throw error
            }

    suspend fun confirmApplicationHired(applicationId: String): Result<Unit> {
        var path = "applications/$applicationId"
        return try {
            requireUserId()
            require(applicationId.isNotBlank()) { "معرف طلب التقديم غير صالح." }
            val docRef = db.collection("applications").document(applicationId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "status" to "hired",
                    "hiredAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitRestaurantRating(
        application: JobApplication,
        reviewerName: String,
        stars: Int,
        comment: String
    ): Result<Unit> {
        val cleanReviewer = reviewerName.trim().ifBlank { application.applicantName.trim() }.take(80)
        val cleanComment = comment.trim()
        if (application.id.isBlank() || application.jobId.isBlank()) {
            return Result.failure(IllegalArgumentException("بيانات طلب التقديم غير صالحة."))
        }
        if (application.status != "hired") {
            return Result.failure(IllegalArgumentException("يمكن تقييم المطعم فقط بعد إتمام عملية التوظيف."))
        }
        if (stars !in 1..5) {
            return Result.failure(IllegalArgumentException("يرجى اختيار تقييم من ١ إلى ٥ نجوم."))
        }
        if (cleanReviewer.length !in 2..80) {
            return Result.failure(IllegalArgumentException("الاسم غير صالح."))
        }
        if (cleanComment.length > 300) {
            return Result.failure(IllegalArgumentException("التعليق يجب ألا يتجاوز ٣٠٠ حرف."))
        }

        var path = "ratings/${application.id}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("ratings").document(application.id)
            path = docRef.path
            val payload = mapOf(
                "applicationId" to application.id,
                "jobId" to application.jobId,
                "restaurant" to application.restaurant,
                "reviewerId" to uid,
                "reviewerName" to cleanReviewer,
                "stars" to stars,
                "comment" to cleanComment,
                "status" to "published",
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteRestaurantRating(ratingId: String): Result<Unit> {
        var path = "ratings/$ratingId"
        return try {
            requireAdminUid()
            require(ratingId.isNotBlank()) { "معرف التقييم غير صالح." }
            db.collection("ratings").document(ratingId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun sendBroadcastNotification(title: String, body: String): Result<Unit> {
        val cleanTitle = title.trim()
        val cleanBody = body.trim()
        if (cleanTitle.length !in 2..120) {
            return Result.failure(IllegalArgumentException("عنوان الإشعار يجب أن يكون بين ٢ و ١٢٠ حرفاً."))
        }
        if (cleanBody.length !in 2..400) {
            return Result.failure(IllegalArgumentException("نص الإشعار يجب أن يكون بين ٢ و ٤٠٠ حرف."))
        }
        var path = "notifications"
        return try {
            val uid = requireAdminUid()
            val docRef = db.collection("notifications").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "title" to cleanTitle,
                    "body" to cleanBody,
                    "audience" to "all",
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteNotification(notifId: String): Result<Unit> {
        var path = "notifications/$notifId"
        return try {
            requireAdminUid()
            require(notifId.isNotBlank())
            db.collection("notifications").document(notifId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveAppConfig(
        appTitle: String,
        whatsapp: String,
        email: String,
        bannerText: String,
        bannerEnabled: Boolean,
        quickApplyEnabled: Boolean,
        previousConfig: AppConfig? = null
    ): Result<Boolean> {
        val cleanTitle = appTitle.trim()
        val cleanWhatsapp = whatsapp.trim()
        val cleanEmail = email.trim()
        val cleanBanner = bannerText.trim()
        if (cleanTitle.length !in 2..60) {
            return Result.failure(IllegalArgumentException("اسم المنصة يجب أن يكون بين ٢ و ٦٠ حرفاً."))
        }
        if (cleanWhatsapp.length !in 7..20) {
            return Result.failure(IllegalArgumentException("رقم واتساب الدعم يجب أن يكون بين ٧ و ٢٠ رقماً."))
        }
        if (cleanEmail.length !in 5..100) {
            return Result.failure(IllegalArgumentException("البريد الإلكتروني غير صالح."))
        }
        if (cleanBanner.length > 200) {
            return Result.failure(IllegalArgumentException("نص الشريط الإعلاني يجب ألا يتجاوز ٢٠٠ حرف."))
        }
        if (bannerEnabled && cleanBanner.length < 2) {
            return Result.failure(IllegalArgumentException("يرجى كتابة نص الشريط الإعلاني (حرفان على الأقل) عند تفعيله."))
        }

        val path = "appConfig/settings"
        return try {
            val adminUid = requireAdminUid()
            val configRef = db.collection("appConfig").document("settings")
            val currentConfig = previousConfig ?: run {
                val snap = configRef.get().await()
                if (snap.exists()) snap.toObject(AppConfig::class.java) ?: AppConfig() else AppConfig()
            }
            val bannerActivated = !currentConfig.bannerEnabled && bannerEnabled
            val bannerTextChangedWhileEnabled = bannerEnabled && cleanBanner != currentConfig.bannerText.trim()
            val shouldSendBannerNotification = cleanBanner.length >= 2 && (bannerActivated || bannerTextChangedWhileEnabled)

            val payload = mapOf(
                "appTitle" to cleanTitle,
                "whatsapp" to cleanWhatsapp,
                "email" to cleanEmail,
                "bannerText" to cleanBanner,
                "bannerEnabled" to bannerEnabled,
                "quickApplyEnabled" to quickApplyEnabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (shouldSendBannerNotification) {
                val notifRef = db.collection("notifications").document()
                val notifPayload = mapOf(
                    "title" to "تنبيه إداري: $cleanTitle".take(120),
                    "body" to cleanBanner.take(400),
                    "audience" to "all",
                    "createdBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                db.runBatch { batch ->
                    batch.set(configRef, payload)
                    batch.set(notifRef, notifPayload)
                }.await()
            } else {
                configRef.set(payload).await()
            }
            Result.success(shouldSendBannerNotification)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun buildNewJobNotificationPayload(
        jobId: String,
        title: String,
        restaurant: String,
        city: String,
        salary: String,
        adminUid: String
    ): Map<String, Any> {
        val notifTitle = "تم نشر وظيفة جديدة: $title".take(120)
        val notifBody = "فرصة عمل جديدة في $restaurant ($city) • الراتب: $salary".take(400)
        return mapOf(
            "title" to notifTitle,
            "body" to notifBody,
            "jobId" to jobId,
            "audience" to "all",
            "createdBy" to adminUid,
            "createdAt" to FieldValue.serverTimestamp()
        )
    }

    private fun buildUpdatedJobNotificationPayload(
        jobId: String,
        title: String,
        restaurant: String,
        city: String,
        salary: String,
        adminUid: String
    ): Map<String, Any> {
        val notifTitle = "تحديث وظيفة: $title".take(120)
        val notifBody = "تم تحديث تفاصيل الوظيفة في $restaurant ($city) • الراتب: $salary".take(400)
        return mapOf(
            "title" to notifTitle,
            "body" to notifBody,
            "jobId" to jobId,
            "audience" to "all",
            "createdBy" to adminUid,
            "createdAt" to FieldValue.serverTimestamp()
        )
    }

    private fun validateJobFields(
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
        phone: String
    ): String? {
        if (restaurant.trim().length !in 2..80) return "اسم المطعم يجب أن يكون بين ٢ و ٨٠ حرفاً."
        if (title.trim().length !in 2..80) return "المسمى الوظيفي يجب أن يكون بين ٢ و ٨٠ حرفاً."
        if (restaurantType.trim().length > 60) return "نوع المطعم يجب ألا يتجاوز ٦٠ حرفاً."
        if (specialty.trim().length > 60) return "التخصص يجب ألا يتجاوز ٦٠ حرفاً."
        if (city.trim().length !in 2..40) return "يرجى اختيار المحافظة."
        if (shift.trim().length !in 2..40) return "يرجى اختيار نظام الشفت."
        if (age.trim().length > 40) return "العمر المطلوب يجب ألا يتجاوز ٤٠ حرفاً."
        if (salary.trim().length !in 1..50) return "يرجى تحديد الراتب الشهري (بحد أقصى ٥٠ حرفاً)."
        if (experience.trim().length > 60) return "الخبرة المطلوبة يجب ألا تتجاوز ٦٠ حرفاً."
        if (notes.trim().length > 300) return "الملاحظات يجب ألا تتجاوز ٣٠٠ حرف."
        if (phone.trim().length !in 7..20) return "يرجى إدخال رقم هاتف صحيح (٧ إلى ٢٠ رقماً)."
        return null
    }
}
