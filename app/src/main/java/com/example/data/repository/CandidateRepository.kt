package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.ApplicationStatus
import com.example.data.model.JobApplication
import com.example.data.model.JobVacancy
import com.example.data.model.PhotoType
import com.example.data.model.ProfilePhoto
import com.example.data.model.ResumeDocument
import com.example.data.model.SavedJob
import com.example.data.model.UserProfile
import com.example.data.model.WorkExperience
import com.example.data.remote.JobNormalizer
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CandidateRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun handleStreamError(error: Throwable, operation: OperationType, path: String, expectedUid: String): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operation, path)
        }
        throw error
    }

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "Authenticated user ID is required." }
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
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
                .catch { error -> handleStreamError(error, OperationType.GET, path, uid) }
        )
    }

    suspend fun ensureProfileInitialized(
        fullName: String,
        email: String,
        emailVerified: Boolean,
        avatarUrl: String?
    ): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "fullName" to fullName.trim().ifBlank { "OpenHire Member" }.take(80),
                    "email" to email.trim().take(120),
                    "emailVerified" to emailVerified,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                avatarUrl?.trim()?.take(500)?.takeIf { it.isNotEmpty() }?.let {
                    payload["avatarUrl"] = it
                }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        fullName: String,
        headline: String,
        country: String,
        city: String,
        phone: String,
        bio: String,
        skills: List<String>,
        avatarBase64: String? = null
    ): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            val cleanName = fullName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Full name cannot be empty." }

            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val updates = mutableMapOf<String, Any>(
                "fullName" to cleanName,
                "headline" to headline.trim().take(120),
                "country" to country.trim().take(60),
                "city" to city.trim().take(60),
                "phone" to phone.trim().take(30),
                "bio" to bio.trim().take(1000),
                "skills" to skills.map { it.trim() }.filter { it.isNotEmpty() }.take(20),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (avatarBase64 != null && avatarBase64.length <= 150_000) {
                updates["avatarBase64"] = avatarBase64
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateAvatarBase64(avatarBase64: String): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            require(avatarBase64.isNotBlank() && avatarBase64.length <= 150_000) {
                "Compressed image exceeds size limit."
            }
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "avatarBase64" to avatarBase64,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- Work Experiences ---

    fun observeExperiences(userId: String): Flow<List<WorkExperience>> = flow {
        require(userId.isNotBlank())
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/experiences"
        emitAll(
            db.collection("users").document(uid).collection("experiences")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WorkExperience::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error -> handleStreamError(error, OperationType.LIST, path, uid) }
        )
    }

    suspend fun addExperience(
        jobTitle: String,
        company: String,
        country: String,
        category: String,
        startDate: String,
        endDate: String,
        currentlyWorking: Boolean,
        description: String
    ): Result<Unit> {
        var docPath = "users/experiences"
        return try {
            val uid = requireUserId()
            val cleanTitle = jobTitle.trim().take(100)
            val cleanCompany = company.trim().take(100)
            val cleanCountry = country.trim().take(60)
            val cleanCategory = category.trim().take(50)
            val cleanStart = startDate.trim().take(30)
            require(cleanTitle.isNotEmpty()) { "Job title is required." }
            require(cleanCompany.isNotEmpty()) { "Company name is required." }
            require(cleanCountry.isNotEmpty()) { "Country is required." }
            require(cleanStart.isNotEmpty()) { "Start date is required." }

            val docRef = db.collection("users").document(uid).collection("experiences").document()
            docPath = docRef.path
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "jobTitle" to cleanTitle,
                "company" to cleanCompany,
                "country" to cleanCountry,
                "category" to cleanCategory.ifBlank { "Tech" },
                "startDate" to cleanStart,
                "currentlyWorking" to currentlyWorking,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!currentlyWorking && endDate.isNotBlank()) {
                payload["endDate"] = endDate.trim().take(30)
            }
            description.trim().take(1000).takeIf { it.isNotEmpty() }?.let {
                payload["description"] = it
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteExperience(experienceId: String): Result<Unit> {
        var docPath = "users/experiences/$experienceId"
        return try {
            val uid = requireUserId()
            require(experienceId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("experiences").document(experienceId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Resumes ---

    fun observeResumes(userId: String): Flow<List<ResumeDocument>> = flow {
        require(userId.isNotBlank())
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/resumes"
        emitAll(
            db.collection("users").document(uid).collection("resumes")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ResumeDocument::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error -> handleStreamError(error, OperationType.LIST, path, uid) }
        )
    }

    suspend fun addResume(
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        summaryText: String,
        contentBase64: String?,
        localUri: String,
        primaryResume: Boolean
    ): Result<Unit> {
        var docPath = "users/resumes"
        return try {
            val uid = requireUserId()
            val cleanName = fileName.trim().take(150)
            require(cleanName.isNotEmpty()) { "Resume file name is required." }
            require(sizeBytes in 0L..10_485_760L) { "Resume file must be 10 MB or smaller." }

            val collectionRef = db.collection("users").document(uid).collection("resumes")
            if (primaryResume) {
                val existing = collectionRef.get().await()
                existing.documents.forEach { doc ->
                    if (doc.getBoolean("primaryResume") == true) {
                        doc.reference.update(
                            mapOf("primaryResume" to false, "updatedAt" to FieldValue.serverTimestamp())
                        ).await()
                    }
                }
            }

            val docRef = collectionRef.document()
            docPath = docRef.path
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "fileName" to cleanName,
                "mimeType" to mimeType.trim().ifBlank { "application/pdf" }.take(100),
                "sizeBytes" to sizeBytes,
                "primaryResume" to primaryResume,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            summaryText.trim().take(2000).takeIf { it.isNotEmpty() }?.let {
                payload["summaryText"] = it
            }
            contentBase64?.takeIf { it.isNotEmpty() && it.length <= 500_000 }?.let {
                payload["contentBase64"] = it
            }
            localUri.trim().take(500).takeIf { it.isNotEmpty() }?.let {
                payload["localUri"] = it
            }

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setPrimaryResume(resumeId: String): Result<Unit> {
        var docPath = "users/resumes/$resumeId"
        return try {
            val uid = requireUserId()
            val collectionRef = db.collection("users").document(uid).collection("resumes")
            val existing = collectionRef.get().await()
            existing.documents.forEach { doc ->
                val targetPrimary = doc.id == resumeId
                if (doc.getBoolean("primaryResume") != targetPrimary) {
                    doc.reference.update(
                        mapOf("primaryResume" to targetPrimary, "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteResume(resumeId: String): Result<Unit> {
        var docPath = "users/resumes/$resumeId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("resumes").document(resumeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Uploaded Pictures ---

    fun observePhotos(userId: String): Flow<List<ProfilePhoto>> = flow {
        require(userId.isNotBlank())
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/photos"
        emitAll(
            db.collection("users").document(uid).collection("photos")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ProfilePhoto::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error -> handleStreamError(error, OperationType.LIST, path, uid) }
        )
    }

    suspend fun addPhoto(
        title: String,
        photoType: PhotoType,
        imageBase64: String
    ): Result<Unit> {
        var docPath = "users/photos"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(100)
            require(cleanTitle.isNotEmpty()) { "Photo caption is required." }
            require(imageBase64.isNotBlank() && imageBase64.length <= 200_000) {
                "Compressed picture exceeds allowed size."
            }
            val docRef = db.collection("users").document(uid).collection("photos").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "photoType" to photoType.name,
                    "imageBase64" to imageBase64,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePhoto(photoId: String): Result<Unit> {
        var docPath = "users/photos/$photoId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("photos").document(photoId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Free Job Applications ($0 Fee) ---

    fun observeApplications(userId: String): Flow<List<JobApplication>> = flow {
        require(userId.isNotBlank())
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/applications"
        emitAll(
            db.collection("users").document(uid).collection("applications")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        JobApplication::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error -> handleStreamError(error, OperationType.LIST, path, uid) }
        )
    }

    suspend fun submitFreeApplication(
        job: JobVacancy,
        resume: ResumeDocument?,
        coverNote: String
    ): Result<Unit> {
        var docPath = "users/applications"
        return try {
            val uid = requireUserId()
            val safeAppId = JobNormalizer.sanitizeJobId(job.id)
            val docRef = db.collection("users").document(uid).collection("applications").document(safeAppId)
            docPath = docRef.path

            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "jobId" to safeAppId,
                "jobTitle" to job.title.trim().take(150).ifBlank { "Open Position" },
                "company" to job.company.trim().take(120).ifBlank { "Employer" },
                "country" to job.country.trim().take(80).ifBlank { "Worldwide" },
                "category" to job.category.trim().take(60).ifBlank { "Tech" },
                "feeAmount" to 0L,
                "status" to ApplicationStatus.SUBMITTED.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            resume?.let {
                if (it.id.isNotBlank()) payload["resumeId"] = it.id.take(128)
                if (it.fileName.isNotBlank()) payload["resumeFileName"] = it.fileName.take(150)
            }
            coverNote.trim().take(1500).takeIf { it.isNotEmpty() }?.let {
                payload["coverNote"] = it
            }
            job.applyUrl.trim().take(500).takeIf { it.isNotEmpty() }?.let {
                payload["externalApplyUrl"] = it
            }

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun withdrawApplication(applicationId: String): Result<Unit> {
        var docPath = "users/applications/$applicationId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("applications").document(applicationId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "status" to ApplicationStatus.WITHDRAWN.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- Saved Jobs ---

    fun observeSavedJobs(userId: String): Flow<List<SavedJob>> = flow {
        require(userId.isNotBlank())
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/saved_jobs"
        emitAll(
            db.collection("users").document(uid).collection("saved_jobs")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedJob::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error -> handleStreamError(error, OperationType.LIST, path, uid) }
        )
    }

    suspend fun toggleSaveJob(job: JobVacancy, currentlySaved: Boolean): Result<Unit> {
        var docPath = "users/saved_jobs"
        return try {
            val uid = requireUserId()
            val safeJobId = JobNormalizer.sanitizeJobId(job.id)
            val docRef = db.collection("users").document(uid).collection("saved_jobs").document(safeJobId)
            docPath = docRef.path

            if (currentlySaved) {
                docRef.delete().await()
            } else {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "jobId" to safeJobId,
                    "title" to job.title.trim().take(150).ifBlank { "Vacancy" },
                    "company" to job.company.trim().take(120).ifBlank { "Employer" },
                    "country" to job.country.trim().take(80).ifBlank { "Worldwide" },
                    "location" to job.location.trim().take(120).ifBlank { "Remote" },
                    "category" to job.category.trim().take(60).ifBlank { "Tech" },
                    "jobType" to job.jobType.trim().take(40).ifBlank { "Full-time" },
                    "source" to job.source.trim().take(60).ifBlank { "OpenHire" },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                job.salaryText.trim().take(100).takeIf { it.isNotEmpty() }?.let {
                    payload["salaryText"] = it
                }
                job.description.trim().take(3000).takeIf { it.isNotEmpty() }?.let {
                    payload["description"] = it
                }
                job.applyUrl.trim().take(500).takeIf { it.isNotEmpty() }?.let {
                    payload["applyUrl"] = it
                }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (currentlySaved) OperationType.DELETE else OperationType.CREATE,
                docPath
            )
            Result.failure(e)
        }
    }
}
