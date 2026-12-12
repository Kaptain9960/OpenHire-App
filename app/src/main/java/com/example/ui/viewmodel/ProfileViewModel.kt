package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.PhotoType
import com.example.data.model.ProfilePhoto
import com.example.data.model.ResumeDocument
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WorkExperience
import com.example.data.repository.CandidateRepository
import com.example.util.MediaFileHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProfileViewModel(
    private val candidateRepository: CandidateRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    val profileState: StateFlow<UiState<UserProfile?>> =
        candidateRepository.observeProfile(currentUserId)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load profile"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val experiencesState: StateFlow<UiState<List<WorkExperience>>> =
        candidateRepository.observeExperiences(currentUserId)
            .map<List<WorkExperience>, UiState<List<WorkExperience>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load experiences"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val resumesState: StateFlow<UiState<List<ResumeDocument>>> =
        candidateRepository.observeResumes(currentUserId)
            .map<List<ResumeDocument>, UiState<List<ResumeDocument>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load resumes"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val photosState: StateFlow<UiState<List<ProfilePhoto>>> =
        candidateRepository.observePhotos(currentUserId)
            .map<List<ProfilePhoto>, UiState<List<ProfilePhoto>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load pictures"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    fun ensureProfileInitialized(
        fullName: String,
        email: String,
        emailVerified: Boolean,
        avatarUrl: String?
    ) {
        viewModelScope.launch {
            candidateRepository.ensureProfileInitialized(
                fullName = fullName,
                email = email,
                emailVerified = emailVerified,
                avatarUrl = avatarUrl
            )
        }
    }

    fun updateProfile(
        fullName: String,
        headline: String,
        country: String,
        city: String,
        phone: String,
        bio: String,
        skillsText: String,
        onComplete: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val skills = skillsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(20)
            candidateRepository.updateProfile(
                fullName = fullName,
                headline = headline,
                country = country,
                city = city,
                phone = phone,
                bio = bio,
                skills = skills
            ).onSuccess {
                _events.tryEmit("Profile saved")
                onComplete()
            }.onFailure {
                _events.tryEmit(it.localizedMessage ?: "Unable to update profile")
            }
            _isBusy.value = false
        }
    }

    fun uploadAvatarPhoto(context: Context, uri: Uri) {
        viewModelScope.launch {
            _isBusy.value = true
            MediaFileHelper.compressImageToBase64(context, uri, maxDimensionPx = 360, maxBase64Length = 130_000)
                .onSuccess { base64 ->
                    candidateRepository.updateAvatarBase64(base64)
                        .onSuccess { _events.tryEmit("Profile photo updated") }
                        .onFailure { _events.tryEmit(it.localizedMessage ?: "Failed to save avatar") }
                }
                .onFailure {
                    _events.tryEmit(it.localizedMessage ?: "Unable to process image")
                }
            _isBusy.value = false
        }
    }

    fun uploadGalleryPhoto(context: Context, uri: Uri, title: String, photoType: PhotoType, onComplete: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            MediaFileHelper.compressImageToBase64(context, uri, maxDimensionPx = 640, maxBase64Length = 175_000)
                .onSuccess { base64 ->
                    candidateRepository.addPhoto(title = title, photoType = photoType, imageBase64 = base64)
                        .onSuccess {
                            _events.tryEmit("Picture uploaded to profile")
                            onComplete()
                        }
                        .onFailure { _events.tryEmit(it.localizedMessage ?: "Failed to upload picture") }
                }
                .onFailure {
                    _events.tryEmit(it.localizedMessage ?: "Unable to process selected picture")
                }
            _isBusy.value = false
        }
    }

    fun deletePhoto(photoId: String) {
        viewModelScope.launch {
            candidateRepository.deletePhoto(photoId)
                .onSuccess { _events.tryEmit("Picture deleted") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Could not delete picture") }
        }
    }

    fun uploadResume(context: Context, uri: Uri, makePrimary: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            MediaFileHelper.readResumeFromUri(context, uri)
                .onSuccess { picked ->
                    candidateRepository.addResume(
                        fileName = picked.fileName,
                        mimeType = picked.mimeType,
                        sizeBytes = picked.sizeBytes,
                        summaryText = picked.summaryText,
                        contentBase64 = picked.contentBase64,
                        localUri = uri.toString(),
                        primaryResume = makePrimary
                    ).onSuccess {
                        _events.tryEmit("Resume \"${picked.fileName}\" uploaded!")
                    }.onFailure {
                        _events.tryEmit(it.localizedMessage ?: "Failed to save resume")
                    }
                }
                .onFailure {
                    _events.tryEmit(it.localizedMessage ?: "Unable to read resume file")
                }
            _isBusy.value = false
        }
    }

    fun setPrimaryResume(resumeId: String) {
        viewModelScope.launch {
            candidateRepository.setPrimaryResume(resumeId)
                .onSuccess { _events.tryEmit("Primary resume updated") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Could not update primary resume") }
        }
    }

    fun deleteResume(resumeId: String) {
        viewModelScope.launch {
            candidateRepository.deleteResume(resumeId)
                .onSuccess { _events.tryEmit("Resume removed") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Could not delete resume") }
        }
    }

    fun addExperience(
        jobTitle: String,
        company: String,
        country: String,
        category: String,
        startDate: String,
        endDate: String,
        currentlyWorking: Boolean,
        description: String,
        onComplete: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            candidateRepository.addExperience(
                jobTitle = jobTitle,
                company = company,
                country = country,
                category = category,
                startDate = startDate,
                endDate = endDate,
                currentlyWorking = currentlyWorking,
                description = description
            ).onSuccess {
                _events.tryEmit("Experience added to profile")
                onComplete()
            }.onFailure {
                _events.tryEmit(it.localizedMessage ?: "Could not add experience")
            }
            _isBusy.value = false
        }
    }

    fun deleteExperience(experienceId: String) {
        viewModelScope.launch {
            candidateRepository.deleteExperience(experienceId)
                .onSuccess { _events.tryEmit("Experience removed") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Could not remove experience") }
        }
    }
}
