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

enum class PhotoType(val label: String) {
    PROFILE("Profile Photo"),
    CREDENTIAL("Certificate / ID"),
    PORTFOLIO("Work / Portfolio");

    companion object {
        fun fromRaw(raw: String?): PhotoType =
            entries.firstOrNull { it.name == raw } ?: PORTFOLIO
    }
}

enum class ApplicationStatus(val label: String) {
    SUBMITTED("Submitted"),
    UNDER_REVIEW("Under Review"),
    SHORTLISTED("Shortlisted"),
    WITHDRAWN("Withdrawn");

    companion object {
        fun fromRaw(raw: String?): ApplicationStatus =
            entries.firstOrNull { it.name == raw } ?: SUBMITTED
    }
}

enum class JobStatus(val label: String) {
    OPEN("Open"),
    CLOSED("Closed");

    companion object {
        fun fromRaw(raw: String?): JobStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String = "",
    val emailVerified: Boolean = false,
    val headline: String = "",
    val country: String = "",
    val city: String = "",
    val phone: String = "",
    val bio: String = "",
    val skills: List<String> = emptyList(),
    val avatarUrl: String = "",
    val avatarBase64: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WorkExperience(
    @DocumentId val id: String = "",
    val userId: String = "",
    val jobTitle: String = "",
    val company: String = "",
    val country: String = "",
    val category: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val currentlyWorking: Boolean = false,
    val description: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ResumeDocument(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fileName: String = "",
    val mimeType: String = "",
    val sizeBytes: Long = 0L,
    val summaryText: String = "",
    val contentBase64: String = "",
    val localUri: String = "",
    val primaryResume: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProfilePhoto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val photoType: String = PhotoType.PORTFOLIO.name,
    val imageBase64: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class JobApplication(
    @DocumentId val id: String = "",
    val userId: String = "",
    val jobId: String = "",
    val jobTitle: String = "",
    val company: String = "",
    val country: String = "",
    val category: String = "",
    val resumeId: String = "",
    val resumeFileName: String = "",
    val coverNote: String = "",
    val externalApplyUrl: String = "",
    val feeAmount: Long = 0L,
    val status: String = ApplicationStatus.SUBMITTED.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedJob(
    @DocumentId val id: String = "",
    val userId: String = "",
    val jobId: String = "",
    val title: String = "",
    val company: String = "",
    val country: String = "",
    val location: String = "",
    val category: String = "",
    val jobType: String = "",
    val salaryText: String = "",
    val description: String = "",
    val applyUrl: String = "",
    val source: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CommunityJob(
    @DocumentId val id: String = "",
    val posterId: String = "",
    val posterName: String = "",
    val title: String = "",
    val company: String = "",
    val country: String = "",
    val location: String = "",
    val category: String = "",
    val jobType: String = "",
    val salaryText: String = "",
    val description: String = "",
    val applyUrl: String = "",
    val feeAmount: Long = 0L,
    val status: String = JobStatus.OPEN.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SyncedJob(
    @DocumentId val id: String = "",
    val publisherId: String = "",
    val jobId: String = "",
    val title: String = "",
    val company: String = "",
    val country: String = "",
    val location: String = "",
    val category: String = "",
    val jobType: String = "",
    val salaryText: String = "",
    val description: String = "",
    val applyUrl: String = "",
    val source: String = "",
    val postedDateLabel: String = "",
    val feeAmount: Long = 0L,
    val status: String = JobStatus.OPEN.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class AutoSyncStatus(
    val syncing: Boolean = false,
    val lastSyncedAtLabel: String = "Syncing...",
    val newlyPublishedCount: Int = 0,
    val totalSyncedCount: Int = 0,
    val activePlatformsCount: Int = 6,
    val autoSyncEnabled: Boolean = true
)

data class JobVacancy(
    val id: String,
    val title: String,
    val company: String,
    val country: String,
    val location: String,
    val category: String,
    val jobType: String,
    val salaryText: String,
    val description: String,
    val applyUrl: String,
    val source: String,
    val postedDateLabel: String,
    val communityPosted: Boolean = false,
    val autoPublished: Boolean = false,
    val newlyDiscovered: Boolean = false,
    val posterId: String = "",
    val feeAmount: Long = 0L
)

object GlobalJobCatalog {
    val featuredCountries = listOf(
        "All Countries",
        "Nigeria",
        "United States",
        "United Kingdom",
        "Canada",
        "Germany",
        "Kenya",
        "South Africa",
        "Ghana",
        "India",
        "Australia",
        "Worldwide"
    )

    val allCountries = listOf(
        "Nigeria", "United States", "United Kingdom", "Canada", "Germany",
        "Kenya", "South Africa", "Ghana", "Egypt", "Rwanda", "Ethiopia",
        "India", "Australia", "France", "Netherlands", "Ireland", "Singapore",
        "United Arab Emirates", "Brazil", "Mexico", "Japan", "Poland",
        "Spain", "Sweden", "Switzerland", "Worldwide"
    )

    val categories = listOf(
        "All",
        "Tech",
        "Agriculture",
        "Education",
        "Healthcare",
        "Finance",
        "Engineering",
        "Operations",
        "Design",
        "Marketing"
    )

    val jobTypes = listOf(
        "Full-time",
        "Remote",
        "Contract",
        "Part-time",
        "Internship"
    )
}
