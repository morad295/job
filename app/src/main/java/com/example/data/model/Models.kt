package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val phone: String = "",
    val city: String = "",
    val favoriteJobIds: List<String> = emptyList(),
    val cvSpecialty: String = "",
    val cvExperienceYears: String = "",
    val cvSkills: String = "",
    val cvAvailability: String = "",
    val cvFileName: String = "",
    val cvFileUri: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class JobListing(
    @DocumentId val id: String = "",
    val restaurant: String = "",
    val title: String = "",
    val restaurantType: String = "",
    val specialty: String = "",
    val city: String = "",
    val shift: String = "",
    val age: String = "",
    val salary: String = "",
    val experience: String = "",
    val notes: String = "",
    val phone: String = "",
    val status: String = "published",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class JobContact(
    @DocumentId val id: String = "contact",
    val phone: String = "",
    val createdBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PendingJob(
    @DocumentId val id: String = "",
    val submittedBy: String = "",
    val submitterName: String = "",
    val restaurant: String = "",
    val title: String = "",
    val restaurantType: String = "",
    val specialty: String = "",
    val city: String = "",
    val shift: String = "",
    val age: String = "",
    val salary: String = "",
    val experience: String = "",
    val notes: String = "",
    val phone: String = "",
    val status: String = "pending",
    val rejectionReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class JobApplication(
    @DocumentId val id: String = "",
    val jobId: String = "",
    val jobTitle: String = "",
    val restaurant: String = "",
    val applicantId: String = "",
    val applicantName: String = "",
    val applicantPhone: String = "",
    val bio: String = "",
    val cvFileName: String = "",
    val cvSnapshot: String = "",
    val status: String = "submitted",
    @ServerTimestamp val hiredAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RestaurantRating(
    @DocumentId val id: String = "",
    val applicationId: String = "",
    val jobId: String = "",
    val restaurant: String = "",
    val reviewerId: String = "",
    val reviewerName: String = "",
    val stars: Int = 5,
    val comment: String = "",
    val status: String = "published",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class RestaurantRatingSummary(
    val restaurantKey: String,
    val restaurantName: String,
    val averageStars: Double,
    val reviewCount: Int,
    val reviews: List<RestaurantRating>
)

fun normalizeRestaurantKey(name: String): String = name.trim().lowercase()

@Keep
@IgnoreExtraProperties
data class JobNotification(
    @DocumentId val id: String = "",
    val title: String = "",
    val body: String = "",
    val jobId: String = "",
    val audience: String = "all",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppConfig(
    @DocumentId val id: String = "settings",
    val appTitle: String = "وظائف المطاعم في العراق",
    val whatsapp: String = "009647846396031",
    val email: String = "jobsiraq65@gmail.com",
    val bannerText: String = "",
    val bannerEnabled: Boolean = false,
    val quickApplyEnabled: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object IraqiConstants {
    const val ADMIN_UID = "AU0NLKlrtWUeExkJsDC8syuinrA2"

    fun isAuthorizedAdmin(uid: String?): Boolean = uid == ADMIN_UID

    val GOVERNORATES = listOf(
        "بغداد",
        "البصرة",
        "أربيل",
        "نينوى",
        "النجف",
        "كربلاء",
        "بابل",
        "الأنبار",
        "كركوك",
        "السليمانية",
        "دهوك",
        "ذي قار",
        "واسط",
        "ميسان",
        "القادسية",
        "صلاح الدين",
        "ديالى",
        "المثنى"
    )

    val SHIFTS = listOf(
        "دوام كامل",
        "شفت صباحي",
        "شفت مسائي",
        "شفت ليلي",
        "دوام جزئي"
    )

    val RESTAURANT_TYPES = listOf(
        "مطعم شرقي وغربي",
        "وجبات سريعة وبرغر",
        "مشويات وكباب",
        "كافيه ومشروبات",
        "حلويات ومخبوزات",
        "فندق وضيافة",
        "مطبخ مركزي وتجهيز"
    )

    val SPECIALTIES = listOf(
        "شيف وطباخ",
        "مشويات وشاورما",
        "بيتزا ومعجنات",
        "باريستا وعصائر",
        "صالة وويتر",
        "كاشير وإدارة",
        "توصيل وخدمات"
    )

    val COMMON_JOB_TITLES = listOf(
        "شيف رئيسي",
        "شيف مشويات",
        "شيف غربي",
        "شيف شرقي",
        "صانع بيتزا",
        "باريستا",
        "كابتن صالة",
        "ويتر / نادل",
        "كاشير",
        "عامل مطبخ",
        "سائق توصيل",
        "مدير مطعم"
    )

    fun JobListing.effectiveRestaurantType(): String {
        if (restaurantType.isNotBlank()) return restaurantType
        val haystack = "$restaurant $title $notes"
        return when {
            containsAny(haystack, "كافيه", "كوفي", "قهوة", "باريستا", "لاونج") -> "كافيه ومشروبات"
            containsAny(haystack, "مشويات", "كباب", "تكة", "مسكوف", "سمك") -> "مشويات وكباب"
            containsAny(haystack, "برغر", "فاست", "سريعة", "شاورما", "صاج", "بيتزا", "كنتاكي") -> "وجبات سريعة وبرغر"
            containsAny(haystack, "حلويات", "مخبز", "مخبوزات", "فرن", "كيك", "كنافة") -> "حلويات ومخبوزات"
            containsAny(haystack, "فندق", "منتجع", "ضيافة", "سياحي") -> "فندق وضيافة"
            containsAny(haystack, "مركزي", "تجهيز", "تموين", "سحابي") -> "مطبخ مركزي وتجهيز"
            containsAny(haystack, "مطعم", "مأكولات", "شرقي", "غربي", "دولمة", "قوزي") -> "مطعم شرقي وغربي"
            else -> ""
        }
    }

    fun JobListing.effectiveSpecialty(): String {
        if (specialty.isNotBlank()) return specialty
        val haystack = "$title $notes"
        return when {
            containsAny(haystack, "مشويات", "كباب", "شاورما", "كص", "صاج", "منقل") -> "مشويات وشاورما"
            containsAny(haystack, "بيتزا", "معجنات", "فطائر", "مناقيش", "عجين", "خباز") -> "بيتزا ومعجنات"
            containsAny(haystack, "باريستا", "قهوة", "عصائر", "مشروبات", "اركيلة") -> "باريستا وعصائر"
            containsAny(haystack, "شيف", "طباخ", "طاهي", "شرقي", "غربي", "مقبلات") -> "شيف وطباخ"
            containsAny(haystack, "ويتر", "نادل", "صالة", "كابتن", "مضيف", "استقبال") -> "صالة وويتر"
            containsAny(haystack, "كاشير", "محاسب", "مدير", "مشرف", "إدارة", "ادارة") -> "كاشير وإدارة"
            containsAny(haystack, "توصيل", "دليفري", "سائق", "عامل", "تنظيف", "غسيل") -> "توصيل وخدمات"
            else -> ""
        }
    }

    val EXPERIENCE_LEVELS = listOf(
        "بدون خبرة",
        "أقل من سنة",
        "١ - ٣ سنوات",
        "٣ - ٥ سنوات",
        "أكثر من ٥ سنوات"
    )

    val QUICK_CV_SKILLS = listOf(
        "مشويات ومنقل",
        "باريستا وقهوة مختصة",
        "خدمة صالة وزبائن",
        "كاشير ونقاط بيع",
        "تحضير بيتزا ومعجنات",
        "إدارة المطبخ والنظافة",
        "التزام بالمواعيد والعمل الجماعي"
    )

    private fun containsAny(text: String, vararg keywords: String): Boolean {
        return keywords.any { text.contains(it, ignoreCase = true) }
    }
}

fun UserProfile.hasSavedCv(): Boolean {
    return cvSpecialty.isNotBlank() ||
        cvExperienceYears.isNotBlank() ||
        cvSkills.isNotBlank() ||
        cvAvailability.isNotBlank() ||
        cvFileName.isNotBlank()
}

fun UserProfile.buildCvSummaryText(): String {
    val headerParts = buildList {
        if (cvSpecialty.isNotBlank()) add("التخصص: ${cvSpecialty.trim()}")
        if (cvExperienceYears.isNotBlank()) add("الخبرة: ${cvExperienceYears.trim()}")
        if (cvAvailability.isNotBlank()) add("التفرغ: ${cvAvailability.trim()}")
    }
    val header = headerParts.joinToString(" • ")
    val skills = cvSkills.trim()
    val combined = when {
        header.isNotBlank() && skills.isNotBlank() -> "$header\nالمهارات: $skills"
        header.isNotBlank() -> header
        skills.isNotBlank() -> skills
        cvFileName.isNotBlank() -> "ملف مرفق: ${cvFileName.trim()}"
        else -> ""
    }
    return combined.take(600)
}

fun UserProfile.buildAutoApplicationBio(): String {
    val raw = when {
        cvSkills.isNotBlank() && cvSpecialty.isNotBlank() && cvExperienceYears.isNotBlank() ->
            "${cvSpecialty.trim()} (${cvExperienceYears.trim()}) — ${cvSkills.trim()}"
        cvSkills.isNotBlank() -> cvSkills.trim()
        else -> buildCvSummaryText()
    }
    val safe = if (raw.length >= 2) raw else "سيرة ذاتية مرفقة: ${cvFileName.trim().ifBlank { fullName.trim() }}"
    return safe.take(400)
}
