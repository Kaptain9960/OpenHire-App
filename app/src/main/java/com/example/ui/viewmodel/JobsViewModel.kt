package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AutoSyncStatus
import com.example.data.model.JobApplication
import com.example.data.model.JobVacancy
import com.example.data.model.ResumeDocument
import com.example.data.model.SavedJob
import com.example.data.model.UiState
import com.example.data.repository.CandidateRepository
import com.example.data.repository.JobsRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class JobsFilterState(
    val searchQuery: String = "",
    val selectedCountry: String = "All Countries",
    val selectedCategory: String = "All"
)

class JobsViewModel(
    private val jobsRepository: JobsRepository,
    private val candidateRepository: CandidateRepository,
    private val currentUserId: String
) : ViewModel() {

    private val syncMutex = Mutex()
    private var pollingJob: Job? = null
    private var lastSyncTimestampMs: Long = 0L

    private val _filterState = MutableStateFlow(JobsFilterState())
    val filterState: StateFlow<JobsFilterState> = _filterState.asStateFlow()

    private val _liveApiJobs = MutableStateFlow<List<JobVacancy>>(emptyList())
    private val _isRefreshingLive = MutableStateFlow(true)
    val isRefreshingLive: StateFlow<Boolean> = _isRefreshingLive.asStateFlow()

    private val _liveFetchError = MutableStateFlow<String?>(null)
    val liveFetchError: StateFlow<String?> = _liveFetchError.asStateFlow()

    private val _autoSyncStatus = MutableStateFlow(AutoSyncStatus(syncing = true))
    val autoSyncStatus: StateFlow<AutoSyncStatus> = _autoSyncStatus.asStateFlow()

    private val _newlyPublishedIdsThisSession = MutableStateFlow<Set<String>>(emptySet())

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    private val communityJobsFlow: StateFlow<UiState<List<JobVacancy>>> =
        jobsRepository.observeCommunityJobs(currentUserId)
            .map<List<JobVacancy>, UiState<List<JobVacancy>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load community vacancies"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    private val syncedJobsFlow: StateFlow<UiState<List<JobVacancy>>> =
        jobsRepository.observeSyncedJobs(currentUserId)
            .map<List<JobVacancy>, UiState<List<JobVacancy>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load auto-published jobs"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val savedJobsState: StateFlow<UiState<List<SavedJob>>> =
        candidateRepository.observeSavedJobs(currentUserId)
            .map<List<SavedJob>, UiState<List<SavedJob>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load saved jobs"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val applicationsState: StateFlow<UiState<List<JobApplication>>> =
        candidateRepository.observeApplications(currentUserId)
            .map<List<JobApplication>, UiState<List<JobApplication>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load applications"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val filteredJobsState: StateFlow<UiState<List<JobVacancy>>> =
        combine(
            communityJobsFlow,
            syncedJobsFlow,
            _liveApiJobs,
            _filterState,
            _isRefreshingLive,
            _newlyPublishedIdsThisSession
        ) { args ->
            @Suppress("UNCHECKED_CAST")
            val communityState = args[0] as UiState<List<JobVacancy>>
            @Suppress("UNCHECKED_CAST")
            val syncedState = args[1] as UiState<List<JobVacancy>>
            @Suppress("UNCHECKED_CAST")
            val liveJobs = args[2] as List<JobVacancy>
            val filters = args[3] as JobsFilterState
            val refreshing = args[4] as Boolean
            @Suppress("UNCHECKED_CAST")
            val newlyIds = args[5] as Set<String>

            val communityList = (communityState as? UiState.Success)?.data ?: emptyList()
            val syncedList = (syncedState as? UiState.Success)?.data.orEmpty().map { job ->
                if (job.id in newlyIds) job.copy(newlyDiscovered = true) else job
            }

            // Priority order:
            // 1. Community-posted jobs
            // 2. Auto-published synced jobs (most recently discovered first)
            // 3. Remaining live external feed jobs not yet persisted
            val merged = (communityList + syncedList + liveJobs)
                .distinctBy { it.id }

            if (merged.isEmpty() && refreshing &&
                (communityState is UiState.Loading || syncedState is UiState.Loading)
            ) {
                return@combine UiState.Loading
            }
            if (merged.isEmpty() && communityState is UiState.Error && syncedState is UiState.Error && !refreshing) {
                return@combine UiState.Error(communityState.message)
            }

            val query = filters.searchQuery.trim().lowercase()
            val countryFilter = filters.selectedCountry
            val categoryFilter = filters.selectedCategory

            val filtered = merged.filter { job ->
                val matchesQuery = query.isEmpty() ||
                    job.title.lowercase().contains(query) ||
                    job.company.lowercase().contains(query) ||
                    job.location.lowercase().contains(query) ||
                    job.country.lowercase().contains(query) ||
                    job.category.lowercase().contains(query) ||
                    job.source.lowercase().contains(query) ||
                    job.description.lowercase().contains(query)

                val matchesCountry = countryFilter == "All Countries" ||
                    job.country.equals(countryFilter, ignoreCase = true) ||
                    job.location.contains(countryFilter, ignoreCase = true) ||
                    (countryFilter == "Worldwide" && (
                        job.country.equals("Worldwide", true) ||
                            job.location.contains("Anywhere", true) ||
                            job.location.contains("Worldwide", true)
                        ))

                val matchesCategory = categoryFilter == "All" ||
                    job.category.equals(categoryFilter, ignoreCase = true)

                matchesQuery && matchesCountry && matchesCategory
            }
            UiState.Success(filtered)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    init {
        startAutomatedPollingLoop()
    }

    private fun startAutomatedPollingLoop() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive) {
                if (_autoSyncStatus.value.autoSyncEnabled) {
                    runAutomatedSyncCycle(isManual = false)
                }
                delay(AUTO_SYNC_INTERVAL_MS)
            }
        }
    }

    fun onForegroundResume() {
        val elapsed = System.currentTimeMillis() - lastSyncTimestampMs
        if (_autoSyncStatus.value.autoSyncEnabled && elapsed >= MIN_FOREGROUND_RESYNC_MS) {
            viewModelScope.launch {
                runAutomatedSyncCycle(isManual = false)
            }
        }
    }

    fun setAutoSyncEnabled(enabled: Boolean) {
        _autoSyncStatus.value = _autoSyncStatus.value.copy(autoSyncEnabled = enabled)
        if (enabled) {
            refreshLiveJobs()
        }
    }

    fun dismissNewJobsBanner() {
        _autoSyncStatus.value = _autoSyncStatus.value.copy(newlyPublishedCount = 0)
    }

    fun refreshLiveJobs() {
        viewModelScope.launch {
            runAutomatedSyncCycle(isManual = true)
        }
    }

    private suspend fun runAutomatedSyncCycle(isManual: Boolean) {
        if (syncMutex.isLocked && !isManual) return
        syncMutex.withLock {
            _isRefreshingLive.value = true
            _autoSyncStatus.value = _autoSyncStatus.value.copy(syncing = true)
            _liveFetchError.value = null

            jobsRepository.fetchLiveGlobalJobs()
                .onSuccess { batch ->
                    val existingSyncedIds = (syncedJobsFlow.value as? UiState.Success)
                        ?.data?.map { it.id }?.toSet().orEmpty()

                    val undiscovered = batch.jobs.filter { it.id !in existingSyncedIds }
                    _liveApiJobs.value = batch.jobs

                    val publishedResult = jobsRepository.syncAndAutoPublishNewJobs(
                        fetchedJobs = batch.jobs,
                        existingSyncedIds = existingSyncedIds
                    )
                    val publishedCount = publishedResult.getOrDefault(0)
                    if (publishedCount > 0) {
                        val newlyAddedIds = undiscovered.take(publishedCount).map { it.id }.toSet()
                        _newlyPublishedIdsThisSession.value = _newlyPublishedIdsThisSession.value + newlyAddedIds
                    }

                    lastSyncTimestampMs = System.currentTimeMillis()
                    val timeLabel = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(lastSyncTimestampMs))
                    val syncedTotal = (syncedJobsFlow.value as? UiState.Success)?.data?.size ?: existingSyncedIds.size

                    _autoSyncStatus.value = _autoSyncStatus.value.copy(
                        syncing = false,
                        lastSyncedAtLabel = "Synced $timeLabel",
                        newlyPublishedCount = if (publishedCount > 0) publishedCount else _autoSyncStatus.value.newlyPublishedCount,
                        totalSyncedCount = maxOf(syncedTotal, existingSyncedIds.size + publishedCount),
                        activePlatformsCount = batch.activePlatformsCount
                    )

                    if (batch.jobs.isEmpty()) {
                        _liveFetchError.value = "Global external feeds returned no matches right now."
                    } else if (publishedCount > 0) {
                        _events.tryEmit("Auto-published $publishedCount new global vacancies!")
                    }
                }
                .onFailure { error ->
                    _autoSyncStatus.value = _autoSyncStatus.value.copy(syncing = false)
                    _liveFetchError.value = error.localizedMessage ?: "Unable to reach external job feeds."
                }
            _isRefreshingLive.value = false
        }
    }

    fun updateSearchQuery(query: String) {
        _filterState.value = _filterState.value.copy(searchQuery = query)
    }

    fun selectCountry(country: String) {
        _filterState.value = _filterState.value.copy(selectedCountry = country)
    }

    fun selectCategory(category: String) {
        _filterState.value = _filterState.value.copy(selectedCategory = category)
    }

    fun clearFilters() {
        _filterState.value = JobsFilterState()
    }

    fun toggleSaveJob(job: JobVacancy, currentlySaved: Boolean) {
        viewModelScope.launch {
            candidateRepository.toggleSaveJob(job, currentlySaved)
                .onSuccess {
                    _events.tryEmit(if (currentlySaved) "Removed from Saved" else "Job saved to your list")
                }
                .onFailure { error ->
                    _events.tryEmit(error.localizedMessage ?: "Could not update saved jobs")
                }
        }
    }

    fun submitFreeApplication(
        job: JobVacancy,
        resume: ResumeDocument?,
        coverNote: String,
        onComplete: () -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            candidateRepository.submitFreeApplication(job, resume, coverNote)
                .onSuccess {
                    _events.tryEmit("Applied for free ($0 fee) to ${job.title}!")
                    onComplete()
                }
                .onFailure { error ->
                    _events.tryEmit(error.localizedMessage ?: "Application failed")
                }
            _isSubmitting.value = false
        }
    }

    fun withdrawApplication(applicationId: String) {
        viewModelScope.launch {
            candidateRepository.withdrawApplication(applicationId)
                .onSuccess { _events.tryEmit("Application withdrawn") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Unable to withdraw application") }
        }
    }

    fun postCommunityJob(
        posterName: String,
        title: String,
        company: String,
        country: String,
        location: String,
        category: String,
        jobType: String,
        salaryText: String,
        description: String,
        applyUrl: String,
        onComplete: () -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            jobsRepository.postCommunityJob(
                posterName = posterName,
                title = title,
                company = company,
                country = country,
                location = location,
                category = category,
                jobType = jobType,
                salaryText = salaryText,
                description = description,
                applyUrl = applyUrl
            ).onSuccess {
                _events.tryEmit("Free vacancy published globally!")
                onComplete()
            }.onFailure { error ->
                _events.tryEmit(error.localizedMessage ?: "Could not publish vacancy")
            }
            _isSubmitting.value = false
        }
    }

    fun closeCommunityJob(jobId: String) {
        viewModelScope.launch {
            jobsRepository.closeCommunityJob(jobId)
                .onSuccess { _events.tryEmit("Vacancy closed") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Could not close vacancy") }
        }
    }

    private companion object {
        const val AUTO_SYNC_INTERVAL_MS = 90_000L
        const val MIN_FOREGROUND_RESYNC_MS = 30_000L
    }
}
