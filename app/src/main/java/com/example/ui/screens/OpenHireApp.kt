package com.example.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.WorkHistory
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.WorkHistory
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.auth.signOutFromOpenHire
import com.example.data.model.JobVacancy
import com.example.data.model.UiState
import com.example.data.repository.CandidateRepository
import com.example.data.repository.JobsRepository
import com.example.ui.viewmodel.AiCareerViewModel
import com.example.ui.viewmodel.JobsViewModel
import com.example.ui.viewmodel.ProfileViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_EXPLORE = "explore"
const val ROUTE_SAVED = "saved"
const val ROUTE_APPLICATIONS = "applications"
const val ROUTE_CAREER_AI = "career_ai"
const val ROUTE_PROFILE = "profile"

private data class NavDestinationItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val navItems = listOf(
    NavDestinationItem(
        route = ROUTE_EXPLORE,
        labelRes = R.string.nav_discover,
        selectedIcon = Icons.Filled.Explore,
        unselectedIcon = Icons.Outlined.Explore,
        testTag = "nav_explore"
    ),
    NavDestinationItem(
        route = ROUTE_SAVED,
        labelRes = R.string.nav_saved,
        selectedIcon = Icons.Filled.Bookmark,
        unselectedIcon = Icons.Outlined.BookmarkBorder,
        testTag = "nav_saved"
    ),
    NavDestinationItem(
        route = ROUTE_APPLICATIONS,
        labelRes = R.string.nav_applications,
        selectedIcon = Icons.Filled.WorkHistory,
        unselectedIcon = Icons.Outlined.WorkHistory,
        testTag = "nav_applications"
    ),
    NavDestinationItem(
        route = ROUTE_CAREER_AI,
        labelRes = R.string.nav_career_ai,
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_career_ai"
    ),
    NavDestinationItem(
        route = ROUTE_PROFILE,
        labelRes = R.string.nav_profile,
        selectedIcon = Icons.Filled.Person,
        unselectedIcon = Icons.Outlined.PersonOutline,
        testTag = "nav_profile"
    )
)

@Composable
fun OpenHireApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedShell(user = user)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedShell(user: FirebaseUser) {
    val currentUserId = user.uid
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val jobsViewModel: JobsViewModel = viewModel(
        key = "jobs_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                JobsViewModel(
                    jobsRepository = JobsRepository(db),
                    candidateRepository = CandidateRepository(db),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val profileViewModel: ProfileViewModel = viewModel(
        key = "profile_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ProfileViewModel(
                    candidateRepository = CandidateRepository(db),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val aiCareerViewModel: AiCareerViewModel = viewModel(
        key = "ai_$currentUserId",
        factory = viewModelFactory {
            initializer { AiCareerViewModel() }
        }
    )

    LaunchedEffect(currentUserId) {
        profileViewModel.ensureProfileInitialized(
            fullName = user.displayName ?: "OpenHire Member",
            email = user.email.orEmpty(),
            emailVerified = user.isEmailVerified,
            avatarUrl = user.photoUrl?.toString()
        )
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(jobsViewModel, profileViewModel) {
        jobsViewModel.events.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }
    LaunchedEffect(profileViewModel) {
        profileViewModel.events.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, jobsViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                jobsViewModel.onForegroundResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val filteredJobsState by jobsViewModel.filteredJobsState.collectAsStateWithLifecycle()
    val filterState by jobsViewModel.filterState.collectAsStateWithLifecycle()
    val autoSyncStatus by jobsViewModel.autoSyncStatus.collectAsStateWithLifecycle()
    val isRefreshingLive by jobsViewModel.isRefreshingLive.collectAsStateWithLifecycle()
    val liveFetchError by jobsViewModel.liveFetchError.collectAsStateWithLifecycle()
    val savedJobsState by jobsViewModel.savedJobsState.collectAsStateWithLifecycle()
    val applicationsState by jobsViewModel.applicationsState.collectAsStateWithLifecycle()
    val isSubmittingJobAction by jobsViewModel.isSubmitting.collectAsStateWithLifecycle()

    val profileState by profileViewModel.profileState.collectAsStateWithLifecycle()
    val experiencesState by profileViewModel.experiencesState.collectAsStateWithLifecycle()
    val resumesState by profileViewModel.resumesState.collectAsStateWithLifecycle()
    val photosState by profileViewModel.photosState.collectAsStateWithLifecycle()
    val isProfileBusy by profileViewModel.isBusy.collectAsStateWithLifecycle()

    val coverNoteAiState by aiCareerViewModel.coverNoteState.collectAsStateWithLifecycle()
    val jobInsightState by aiCareerViewModel.jobInsightState.collectAsStateWithLifecycle()
    val chatMessages by aiCareerViewModel.chatMessages.collectAsStateWithLifecycle()
    val chatSendState by aiCareerViewModel.chatSendState.collectAsStateWithLifecycle()

    val savedJobIds = remember(savedJobsState) {
        (savedJobsState as? UiState.Success)?.data?.map { it.jobId }?.toSet() ?: emptySet()
    }
    val appliedJobIds = remember(applicationsState) {
        (applicationsState as? UiState.Success)?.data?.map { it.jobId }?.toSet() ?: emptySet()
    }
    val resumesList = (resumesState as? UiState.Success)?.data ?: emptyList()
    val experiencesList = (experiencesState as? UiState.Success)?.data ?: emptyList()
    val experienceCount = experiencesList.size
    val photoCount = (photosState as? UiState.Success)?.data?.size ?: 0
    val profile = (profileState as? UiState.Success)?.data

    var selectedJobForDetail by remember { mutableStateOf<JobVacancy?>(null) }
    var jobToApply by remember { mutableStateOf<JobVacancy?>(null) }
    var showPostJobSheet by remember { mutableStateOf(false) }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val navigateToRoute: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    navItems.forEach { item ->
                        val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateToRoute(item.route) },
                            icon = {
                                NavItemIcon(
                                    item = item,
                                    selected = selected,
                                    savedCount = savedJobIds.size,
                                    appliedCount = appliedJobIds.size
                                )
                            },
                            label = { Text(stringResource(item.labelRes)) },
                            modifier = Modifier.testTag(item.testTag)
                        )
                    }
                }
            }

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    CenterAlignedTopAppBar(
                        title = {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge
                            )
                        },
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            navItems.forEach { item ->
                                val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToRoute(item.route) },
                                    icon = {
                                        NavItemIcon(
                                            item = item,
                                            selected = selected,
                                            savedCount = savedJobIds.size,
                                            appliedCount = appliedJobIds.size
                                        )
                                    },
                                    label = { Text(stringResource(item.labelRes)) },
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }
                },
                containerColor = MaterialTheme.colorScheme.background,
                modifier = Modifier.weight(1f)
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_EXPLORE
                    ) {
                        composable(ROUTE_EXPLORE) {
                            DiscoverScreen(
                                userName = profile?.fullName?.ifBlank { user.displayName ?: "Explorer" }
                                    ?: (user.displayName ?: "Explorer"),
                                emailVerified = user.isEmailVerified,
                                jobsState = filteredJobsState,
                                filterState = filterState,
                                autoSyncStatus = autoSyncStatus,
                                savedJobIds = savedJobIds,
                                appliedJobIds = appliedJobIds,
                                isRefreshingLive = isRefreshingLive,
                                liveFetchError = liveFetchError,
                                onSearchChange = jobsViewModel::updateSearchQuery,
                                onSelectCountry = jobsViewModel::selectCountry,
                                onSelectCategory = jobsViewModel::selectCategory,
                                onClearFilters = jobsViewModel::clearFilters,
                                onToggleAutoSync = jobsViewModel::setAutoSyncEnabled,
                                onDismissNewBanner = jobsViewModel::dismissNewJobsBanner,
                                onRefresh = jobsViewModel::refreshLiveJobs,
                                onSelectJob = { selectedJobForDetail = it },
                                onQuickApply = { job ->
                                    aiCareerViewModel.resetCoverNoteState()
                                    jobToApply = job
                                },
                                onToggleSave = jobsViewModel::toggleSaveJob,
                                onOpenPostJob = { showPostJobSheet = true }
                            )
                        }
                        composable(ROUTE_SAVED) {
                            SavedJobsScreen(
                                savedJobsState = savedJobsState,
                                appliedJobIds = appliedJobIds,
                                onOpenExplore = { navigateToRoute(ROUTE_EXPLORE) },
                                onSelectJob = { selectedJobForDetail = it },
                                onQuickApply = { job ->
                                    aiCareerViewModel.resetCoverNoteState()
                                    jobToApply = job
                                },
                                onRemoveSaved = { jobsViewModel.toggleSaveJob(it, currentlySaved = true) }
                            )
                        }
                        composable(ROUTE_APPLICATIONS) {
                            ApplicationsScreen(
                                applicationsState = applicationsState,
                                onOpenExplore = { navigateToRoute(ROUTE_EXPLORE) },
                                onWithdraw = jobsViewModel::withdrawApplication
                            )
                        }
                        composable(ROUTE_CAREER_AI) {
                            CareerAiScreen(
                                messages = chatMessages,
                                sendState = chatSendState,
                                profile = profile,
                                experiences = experiencesList,
                                resumes = resumesList,
                                onSendMessage = { text, uri ->
                                    aiCareerViewModel.sendCareerChatMessage(
                                        userText = text,
                                        context = context,
                                        attachedImageUri = uri,
                                        profile = profile,
                                        experiences = experiencesList,
                                        resumes = resumesList
                                    )
                                }
                            )
                        }
                        composable(ROUTE_PROFILE) {
                            ProfileScreen(
                                profileState = profileState,
                                experiencesState = experiencesState,
                                resumesState = resumesState,
                                photosState = photosState,
                                isBusy = isProfileBusy,
                                fallbackName = user.displayName ?: "OpenHire Member",
                                fallbackEmail = user.email.orEmpty(),
                                fallbackVerified = user.isEmailVerified,
                                fallbackAvatarUrl = user.photoUrl?.toString().orEmpty(),
                                onUploadAvatar = { uri -> profileViewModel.uploadAvatarPhoto(context, uri) },
                                onUploadGalleryPhoto = { uri, title, type, done ->
                                    profileViewModel.uploadGalleryPhoto(context, uri, title, type, done)
                                },
                                onDeletePhoto = profileViewModel::deletePhoto,
                                onUploadResume = { uri, primary ->
                                    profileViewModel.uploadResume(context, uri, primary)
                                },
                                onSetPrimaryResume = profileViewModel::setPrimaryResume,
                                onDeleteResume = profileViewModel::deleteResume,
                                onSaveProfile = profileViewModel::updateProfile,
                                onAddExperience = profileViewModel::addExperience,
                                onDeleteExperience = profileViewModel::deleteExperience,
                                onSignOut = {
                                    signOutFromOpenHire(
                                        credentialManager = credentialManager,
                                        scope = scope
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    val activeDetailJob = selectedJobForDetail
    if (activeDetailJob != null) {
        JobDetailBottomSheet(
            job = activeDetailJob,
            currentUserId = currentUserId,
            isSaved = activeDetailJob.id in savedJobIds,
            isApplied = activeDetailJob.id in appliedJobIds,
            insightState = jobInsightState,
            onAnalyzeFit = {
                aiCareerViewModel.analyzeJobFit(
                    job = activeDetailJob,
                    profile = profile,
                    experiences = experiencesList,
                    resumes = resumesList
                )
            },
            onDismiss = {
                selectedJobForDetail = null
                aiCareerViewModel.resetJobInsight()
            },
            onToggleSave = {
                jobsViewModel.toggleSaveJob(activeDetailJob, activeDetailJob.id in savedJobIds)
            },
            onOpenApply = {
                aiCareerViewModel.resetCoverNoteState()
                jobToApply = activeDetailJob
            },
            onCloseCommunityJob = {
                jobsViewModel.closeCommunityJob(activeDetailJob.id)
                selectedJobForDetail = null
            }
        )
    }

    val activeApplyJob = jobToApply
    if (activeApplyJob != null) {
        ApplyJobDialog(
            job = activeApplyJob,
            resumes = resumesList,
            experienceCount = experienceCount,
            photoCount = photoCount,
            isSubmitting = isSubmittingJobAction,
            coverNoteAiState = coverNoteAiState,
            onDraftCoverNote = { resume, onChunk ->
                aiCareerViewModel.draftCoverNote(
                    job = activeApplyJob,
                    profile = profile,
                    experiences = experiencesList,
                    resume = resume,
                    onChunkApplied = onChunk
                )
            },
            onDismiss = {
                jobToApply = null
                aiCareerViewModel.resetCoverNoteState()
            },
            onSubmit = { resume, coverNote ->
                jobsViewModel.submitFreeApplication(
                    job = activeApplyJob,
                    resume = resume,
                    coverNote = coverNote,
                    onComplete = {
                        jobToApply = null
                        selectedJobForDetail = null
                        aiCareerViewModel.resetCoverNoteState()
                    }
                )
            }
        )
    }

    if (showPostJobSheet) {
        PostJobBottomSheet(
            posterName = profile?.fullName?.ifBlank { user.displayName ?: "OpenHire Member" }
                ?: (user.displayName ?: "OpenHire Member"),
            isSubmitting = isSubmittingJobAction,
            onDismiss = { showPostJobSheet = false },
            onSubmit = { title, company, country, location, category, jobType, salary, desc, url ->
                jobsViewModel.postCommunityJob(
                    posterName = profile?.fullName?.ifBlank { user.displayName ?: "OpenHire Member" }
                        ?: (user.displayName ?: "OpenHire Member"),
                    title = title,
                    company = company,
                    country = country,
                    location = location,
                    category = category,
                    jobType = jobType,
                    salaryText = salary,
                    description = desc,
                    applyUrl = url,
                    onComplete = { showPostJobSheet = false }
                )
            }
        )
    }
}

@Composable
private fun NavItemIcon(
    item: NavDestinationItem,
    selected: Boolean,
    savedCount: Int,
    appliedCount: Int
) {
    val count = when (item.route) {
        ROUTE_SAVED -> savedCount
        ROUTE_APPLICATIONS -> appliedCount
        else -> 0
    }
    val icon = if (selected) item.selectedIcon else item.unselectedIcon
    val desc = stringResource(item.labelRes)

    if (count > 0) {
        BadgedBox(badge = { Badge { Text(count.toString()) } }) {
            Icon(imageVector = icon, contentDescription = desc)
        }
    } else {
        Icon(imageVector = icon, contentDescription = desc)
    }
}
