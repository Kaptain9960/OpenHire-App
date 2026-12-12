package com.example.data.repository

import android.util.Log
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.CommunityJob
import com.example.data.model.JobStatus
import com.example.data.model.JobVacancy
import com.example.data.model.SyncedJob
import com.example.data.remote.GlobalJobsApiFactory
import com.example.data.remote.JobNormalizer
import com.example.data.remote.RemoteOkJobDto
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.squareup.moshi.Types
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class LiveFetchBatch(
    val jobs: List<JobVacancy>,
    val activePlatformsCount: Int
)

class JobsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val remoteOkListAdapter by lazy {
        val type = Types.newParameterizedType(List::class.java, RemoteOkJobDto::class.java)
        GlobalJobsApiFactory.moshi.adapter<List<RemoteOkJobDto>>(type)
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing jobs.")

    fun observeCommunityJobs(currentUserId: String): Flow<List<JobVacancy>> = flow {
        require(currentUserId.isNotBlank()) { "Authenticated user ID is required." }
        val uid = requireUserId()
        check(uid == currentUserId) { "Signed-in user changed." }
        val path = "community_jobs"
        emitAll(
            db.collection(path)
                .whereEqualTo("status", JobStatus.OPEN.name)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CommunityJob::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                        .map { job ->
                            JobVacancy(
                                id = "community_${job.id}",
                                title = job.title,
                                company = job.company,
                                country = job.country,
                                location = job.location,
                                category = job.category,
                                jobType = job.jobType,
                                salaryText = job.salaryText.ifBlank { "Competitive • $0 Apply Fee" },
                                description = job.description,
                                applyUrl = job.applyUrl,
                                source = "OpenHire Community",
                                postedDateLabel = "Verified Free Listing",
                                communityPosted = true,
                                autoPublished = false,
                                newlyDiscovered = false,
                                posterId = job.posterId,
                                feeAmount = job.feeAmount
                            )
                        }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeSyncedJobs(currentUserId: String): Flow<List<JobVacancy>> = flow {
        require(currentUserId.isNotBlank()) { "Authenticated user ID is required." }
        val uid = requireUserId()
        check(uid == currentUserId) { "Signed-in user changed." }
        val path = "synced_jobs"
        emitAll(
            db.collection(path)
                .whereEqualTo("status", JobStatus.OPEN.name)
                .snapshots()
                .map { snapshot ->
                    val nowMillis = System.currentTimeMillis()
                    snapshot.toObjects(
                        SyncedJob::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                        .map { job ->
                            val createdMillis = job.createdAt?.toDate()?.time ?: 0L
                            val isRecent = createdMillis > 0L && (nowMillis - createdMillis) <= 30 * 60 * 1000L
                            JobVacancy(
                                id = job.jobId.ifBlank { job.id },
                                title = job.title,
                                company = job.company,
                                country = job.country,
                                location = job.location,
                                category = job.category,
                                jobType = job.jobType,
                                salaryText = job.salaryText.ifBlank { "Free Direct Apply" },
                                description = job.description,
                                applyUrl = job.applyUrl,
                                source = job.source,
                                postedDateLabel = job.postedDateLabel.ifBlank { "Auto-Published" },
                                communityPosted = false,
                                autoPublished = true,
                                newlyDiscovered = isRecent,
                                posterId = job.publisherId,
                                feeAmount = job.feeAmount
                            )
                        }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun fetchLiveGlobalJobs(): Result<LiveFetchBatch> = coroutineScope {
        try {
            val remotiveDeferred = async {
                runCatching {
                    GlobalJobsApiFactory.remotive.getRemoteJobs(limit = 55).jobs.map { dto ->
                        val rawLoc = dto.candidateRequiredLocation.ifBlank { "Worldwide" }
                        JobVacancy(
                            id = JobNormalizer.sanitizeJobId("remotive_${dto.id}"),
                            title = dto.title.trim(),
                            company = dto.companyName.trim().ifBlank { "Global Employer" },
                            country = JobNormalizer.normalizeCountry(rawLoc),
                            location = rawLoc,
                            category = JobNormalizer.normalizeCategory(dto.category, dto.title),
                            jobType = dto.jobType.replace("_", "-").replaceFirstChar { it.uppercase() }.ifBlank { "Remote" },
                            salaryText = dto.salary.ifBlank { "Free Direct Apply" },
                            description = JobNormalizer.stripHtml(dto.description),
                            applyUrl = dto.url,
                            source = "Remotive",
                            postedDateLabel = dto.publicationDate.take(10).ifBlank { "Recent" }
                        )
                    }
                }.onFailure { Log.w(TAG, "Remotive feed unavailable: ${it.message}") }
                    .getOrDefault(emptyList())
            }

            val arbeitnowDeferred = async {
                runCatching {
                    GlobalJobsApiFactory.arbeitnow.getJobs(page = 1).data.take(40).map { dto ->
                        val rawLoc = dto.location.ifBlank { if (dto.remote) "Worldwide" else "Europe" }
                        JobVacancy(
                            id = JobNormalizer.sanitizeJobId("arbeitnow_${dto.slug}"),
                            title = dto.title.trim(),
                            company = dto.companyName.trim().ifBlank { "International Employer" },
                            country = JobNormalizer.normalizeCountry(rawLoc),
                            location = if (dto.remote && !rawLoc.contains("Remote", ignoreCase = true)) "$rawLoc • Remote" else rawLoc,
                            category = JobNormalizer.normalizeCategory(dto.tags.joinToString(" "), dto.title, dto.tags),
                            jobType = dto.jobTypes.firstOrNull()?.takeIf { it.isNotBlank() } ?: if (dto.remote) "Remote" else "Full-time",
                            salaryText = "Free Direct Apply",
                            description = JobNormalizer.stripHtml(dto.description),
                            applyUrl = dto.url,
                            source = "Arbeitnow",
                            postedDateLabel = "Recent"
                        )
                    }
                }.onFailure { Log.w(TAG, "Arbeitnow feed unavailable: ${it.message}") }
                    .getOrDefault(emptyList())
            }

            val museGeneralDeferred = async {
                runCatching {
                    GlobalJobsApiFactory.muse.getJobs(page = 1).results.take(25).map { dto ->
                        mapMuseDto(dto)
                    }
                }.onFailure { Log.w(TAG, "The Muse general feed unavailable: ${it.message}") }
                    .getOrDefault(emptyList())
            }

            val museEducationDeferred = async {
                runCatching {
                    GlobalJobsApiFactory.muse.getJobs(page = 1, category = "Education").results.take(15).map { dto ->
                        mapMuseDto(dto, fallbackCategory = "Education")
                    }
                }.onFailure { Log.w(TAG, "The Muse Education feed unavailable: ${it.message}") }
                    .getOrDefault(emptyList())
            }

            val museHealthcareDeferred = async {
                runCatching {
                    GlobalJobsApiFactory.muse.getJobs(page = 1, category = "Healthcare").results.take(12).map { dto ->
                        mapMuseDto(dto, fallbackCategory = "Healthcare")
                    }
                }.onFailure { Log.w(TAG, "The Muse Healthcare feed unavailable: ${it.message}") }
                    .getOrDefault(emptyList())
            }

            val jobicyDeferred = async {
                runCatching {
                    GlobalJobsApiFactory.jobicy.getJobs(count = 40).jobs.map { dto ->
                        val rawLoc = dto.jobGeo.ifBlank { "Worldwide" }
                        val salary = listOfNotNull(dto.salaryMin, dto.salaryMax)
                            .filter { it.isNotBlank() }
                            .joinToString(" - ")
                            .let { range ->
                                if (range.isNotBlank()) "${dto.salaryCurrency.orEmpty()} $range".trim() else "Free Direct Apply"
                            }
                        JobVacancy(
                            id = JobNormalizer.sanitizeJobId("jobicy_${dto.id}"),
                            title = dto.jobTitle.trim(),
                            company = dto.companyName.trim().ifBlank { "Remote Team" },
                            country = JobNormalizer.normalizeCountry(rawLoc),
                            location = rawLoc,
                            category = JobNormalizer.normalizeCategory(dto.jobIndustry.joinToString(" "), dto.jobTitle),
                            jobType = dto.jobType.firstOrNull()?.ifBlank { "Remote" } ?: "Remote",
                            salaryText = salary,
                            description = JobNormalizer.stripHtml(dto.jobDescription.ifBlank { dto.jobExcerpt }),
                            applyUrl = dto.url,
                            source = "Jobicy",
                            postedDateLabel = dto.pubDate.take(16).ifBlank { "Recent" }
                        )
                    }
                }.onFailure { Log.w(TAG, "Jobicy feed unavailable: ${it.message}") }
                    .getOrDefault(emptyList())
            }

            val himalayasDeferred = async {
                runCatching {
                    GlobalJobsApiFactory.himalayas.getJobs(limit = 40).jobs.map { dto ->
                        val rawLoc = dto.locationRestrictions.joinToString(", ").ifBlank { "Worldwide" }
                        val salaryText = if (dto.minSalary != null && dto.maxSalary != null) {
                            val curr = dto.currency.orEmpty().ifBlank { "USD" }
                            "$curr ${dto.minSalary.toLong()} - ${dto.maxSalary.toLong()}"
                        } else {
                            "Free Direct Apply"
                        }
                        val dateLabel = dto.pubDate?.let { epoch ->
                            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }
                            fmt.format(Date(epoch * 1000L))
                        } ?: "Recent"
                        val idSeed = dto.guid.substringAfterLast("/").ifBlank { "${dto.companyName}_${dto.title}" }
                        JobVacancy(
                            id = JobNormalizer.sanitizeJobId("himalayas_$idSeed"),
                            title = dto.title.trim(),
                            company = dto.companyName.trim().ifBlank { "Global Team" },
                            country = JobNormalizer.normalizeCountry(rawLoc),
                            location = rawLoc.take(110),
                            category = JobNormalizer.normalizeCategory(
                                (dto.parentCategories + dto.categories).joinToString(" "),
                                dto.title
                            ),
                            jobType = dto.employmentType.ifBlank { "Remote" },
                            salaryText = salaryText,
                            description = JobNormalizer.stripHtml(dto.description.ifBlank { dto.excerpt }),
                            applyUrl = dto.applicationLink.ifBlank { dto.guid },
                            source = "Himalayas",
                            postedDateLabel = dateLabel
                        )
                    }
                }.onFailure { Log.w(TAG, "Himalayas feed unavailable: ${it.message}") }
                    .getOrDefault(emptyList())
            }

            val remoteOkDeferred = async {
                runCatching {
                    val rawJson = GlobalJobsApiFactory.remoteOk.getRawFeed().use { it.string() }
                    val parsed = remoteOkListAdapter.fromJson(rawJson).orEmpty()
                    parsed.filter { it.position.isNotBlank() && it.company.isNotBlank() }
                        .take(35)
                        .map { dto ->
                            val rawLoc = dto.location.ifBlank { "Worldwide" }
                            val salaryText = if (dto.salaryMin != null && dto.salaryMax != null && dto.salaryMax > 0) {
                                "$${dto.salaryMin} - $${dto.salaryMax}"
                            } else {
                                "Free Direct Apply"
                            }
                            val idSeed = dto.id.ifBlank { dto.slug.ifBlank { "${dto.company}_${dto.position}" } }
                            JobVacancy(
                                id = JobNormalizer.sanitizeJobId("remoteok_$idSeed"),
                                title = dto.position.trim(),
                                company = dto.company.trim(),
                                country = JobNormalizer.normalizeCountry(rawLoc),
                                location = rawLoc,
                                category = JobNormalizer.normalizeCategory(dto.tags.joinToString(" "), dto.position, dto.tags),
                                jobType = "Remote",
                                salaryText = salaryText,
                                description = JobNormalizer.stripHtml(dto.description),
                                applyUrl = dto.applyUrl.ifBlank { dto.url },
                                source = "RemoteOK",
                                postedDateLabel = dto.date.take(10).ifBlank { "Recent" }
                            )
                        }
                }.onFailure { Log.w(TAG, "RemoteOK feed unavailable: ${it.message}") }
                    .getOrDefault(emptyList())
            }

            val himalayasList = himalayasDeferred.await()
            val remotiveList = remotiveDeferred.await()
            val remoteOkList = remoteOkDeferred.await()
            val museList = (museGeneralDeferred.await() + museEducationDeferred.await() + museHealthcareDeferred.await())
            val jobicyList = jobicyDeferred.await()
            val arbeitnowList = arbeitnowDeferred.await()

            val activeSources = listOf(
                himalayasList.isNotEmpty(),
                remotiveList.isNotEmpty(),
                remoteOkList.isNotEmpty(),
                museList.isNotEmpty(),
                jobicyList.isNotEmpty(),
                arbeitnowList.isNotEmpty()
            ).count { it }

            val combined = (himalayasList + remotiveList + remoteOkList + museList + jobicyList + arbeitnowList)
                .filter { it.title.isNotBlank() }
                .distinctBy { "${it.title.lowercase()}_${it.company.lowercase()}" }

            Result.success(
                LiveFetchBatch(
                    jobs = combined,
                    activePlatformsCount = activeSources
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed fetching live global jobs", e)
            Result.failure(e)
        }
    }

    private fun mapMuseDto(dto: com.example.data.remote.MuseJobDto, fallbackCategory: String = ""): JobVacancy {
        val rawLoc = dto.locations.firstOrNull()?.name?.ifBlank { "United States" } ?: "United States"
        val rawCat = dto.categories.firstOrNull()?.name?.ifBlank { fallbackCategory } ?: fallbackCategory
        return JobVacancy(
            id = JobNormalizer.sanitizeJobId("muse_${dto.id}"),
            title = dto.name.trim(),
            company = dto.company?.name?.trim()?.ifBlank { "Employer" } ?: "Employer",
            country = JobNormalizer.normalizeCountry(rawLoc),
            location = rawLoc,
            category = if (fallbackCategory.isNotBlank() && rawCat.equals(fallbackCategory, true)) {
                fallbackCategory
            } else {
                JobNormalizer.normalizeCategory(rawCat, dto.name)
            },
            jobType = dto.levels.firstOrNull()?.name?.ifBlank { "Full-time" } ?: "Full-time",
            salaryText = "Free Direct Apply",
            description = JobNormalizer.stripHtml(dto.contents),
            applyUrl = dto.refs?.landingPage.orEmpty(),
            source = "The Muse",
            postedDateLabel = dto.publicationDate.take(10).ifBlank { "Recent" }
        )
    }

    suspend fun syncAndAutoPublishNewJobs(
        fetchedJobs: List<JobVacancy>,
        existingSyncedIds: Set<String>,
        maxPublishPerCycle: Int = 18
    ): Result<Int> {
        return try {
            val uid = auth.currentUser?.uid ?: return Result.success(0)
            val candidates = fetchedJobs
                .filter { job ->
                    val safeId = JobNormalizer.sanitizeJobId(job.id)
                    safeId !in existingSyncedIds &&
                        !job.communityPosted &&
                        job.title.isNotBlank() &&
                        job.company.isNotBlank()
                }
                .take(maxPublishPerCycle)

            var publishedCount = 0
            for (job in candidates) {
                val safeId = JobNormalizer.sanitizeJobId(job.id)
                val cleanTitle = job.title.trim().take(150).ifBlank { continue }
                val cleanCompany = job.company.trim().take(120).ifBlank { "Global Employer" }
                val cleanCountry = job.country.trim().take(80).ifBlank { "Worldwide" }
                val cleanLocation = job.location.trim().take(120).ifBlank { cleanCountry }
                val cleanCategory = job.category.trim().take(60).ifBlank { "Tech" }
                val cleanJobType = job.jobType.trim().take(40).ifBlank { "Remote" }
                val cleanDescription = job.description.trim().take(4000)
                    .ifBlank { "Open $cleanCategory vacancy at $cleanCompany ($cleanLocation) retrieved automatically from ${job.source}." }
                val cleanSource = job.source.trim().take(60).ifBlank { "Global Feed" }

                val payload = mutableMapOf<String, Any>(
                    "publisherId" to uid,
                    "jobId" to safeId,
                    "title" to cleanTitle,
                    "company" to cleanCompany,
                    "country" to cleanCountry,
                    "location" to cleanLocation,
                    "category" to cleanCategory,
                    "jobType" to cleanJobType,
                    "description" to cleanDescription,
                    "source" to cleanSource,
                    "feeAmount" to 0L,
                    "status" to JobStatus.OPEN.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                job.salaryText.trim().take(100).takeIf { it.isNotEmpty() }?.let { payload["salaryText"] = it }
                job.applyUrl.trim().take(500).takeIf { it.isNotEmpty() }?.let { payload["applyUrl"] = it }
                job.postedDateLabel.trim().take(40).takeIf { it.isNotEmpty() }?.let { payload["postedDateLabel"] = it }

                try {
                    db.collection("synced_jobs").document(safeId).set(payload).await()
                    publishedCount++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // If another user published the exact same jobId milliseconds earlier,
                    // update is denied by rules -> skip silently without failing the cycle.
                    val firestoreEx = e as? FirebaseFirestoreException
                    if (firestoreEx?.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        Log.w(TAG, "Skipped auto-publish for $safeId: ${e.message}")
                    }
                }
            }
            Result.success(publishedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Auto-publish cycle encountered an error", e)
            Result.failure(e)
        }
    }

    suspend fun postCommunityJob(
        posterName: String,
        title: String,
        company: String,
        country: String,
        location: String,
        category: String,
        jobType: String,
        salaryText: String,
        description: String,
        applyUrl: String
    ): Result<Unit> {
        var docPath = "community_jobs"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(150)
            val cleanCompany = company.trim().take(120)
            val cleanCountry = country.trim().take(80)
            val cleanLocation = location.trim().take(120)
            val cleanCategory = category.trim().take(60)
            val cleanJobType = jobType.trim().take(40)
            val cleanDesc = description.trim().take(4000)

            require(cleanTitle.length >= 2) { "Job title must be at least 2 characters." }
            require(cleanCompany.isNotBlank()) { "Company or organization name is required." }
            require(cleanCountry.isNotBlank()) { "Country is required." }
            require(cleanLocation.isNotBlank()) { "City or Remote location is required." }
            require(cleanDesc.length >= 10) { "Description must be at least 10 characters." }

            val docRef = db.collection("community_jobs").document()
            docPath = docRef.path

            val payload = mutableMapOf<String, Any>(
                "posterId" to uid,
                "posterName" to posterName.trim().ifBlank { "OpenHire Member" }.take(80),
                "title" to cleanTitle,
                "company" to cleanCompany,
                "country" to cleanCountry,
                "location" to cleanLocation,
                "category" to cleanCategory,
                "jobType" to cleanJobType,
                "description" to cleanDesc,
                "feeAmount" to 0L,
                "status" to JobStatus.OPEN.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            salaryText.trim().take(100).takeIf { it.isNotEmpty() }?.let { payload["salaryText"] = it }
            applyUrl.trim().take(500).takeIf { it.isNotEmpty() }?.let { payload["applyUrl"] = it }

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun closeCommunityJob(jobId: String): Result<Unit> {
        val cleanId = jobId.removePrefix("community_")
        val docPath = "community_jobs/$cleanId"
        return try {
            requireUserId()
            require(cleanId.isNotBlank()) { "Job ID cannot be blank." }
            db.collection("community_jobs").document(cleanId).update(
                mapOf(
                    "status" to JobStatus.CLOSED.name,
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

    private companion object {
        const val TAG = "JobsRepository"
    }
}
