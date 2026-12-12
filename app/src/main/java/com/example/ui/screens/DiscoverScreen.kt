package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AutoSyncStatus
import com.example.data.model.GlobalJobCatalog
import com.example.data.model.JobVacancy
import com.example.data.model.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErrorRetryPanel
import com.example.ui.components.JobVacancyCard
import com.example.ui.components.categoryIcon
import com.example.ui.viewmodel.JobsFilterState
import kotlinx.coroutines.launch

@Composable
fun DiscoverScreen(
    userName: String,
    emailVerified: Boolean,
    jobsState: UiState<List<JobVacancy>>,
    filterState: JobsFilterState,
    autoSyncStatus: AutoSyncStatus,
    savedJobIds: Set<String>,
    appliedJobIds: Set<String>,
    isRefreshingLive: Boolean,
    liveFetchError: String?,
    onSearchChange: (String) -> Unit,
    onSelectCountry: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onClearFilters: () -> Unit,
    onToggleAutoSync: (Boolean) -> Unit,
    onDismissNewBanner: () -> Unit,
    onRefresh: () -> Unit,
    onSelectJob: (JobVacancy) -> Unit,
    onQuickApply: (JobVacancy) -> Unit,
    onToggleSave: (JobVacancy, Boolean) -> Unit,
    onOpenPostJob: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCountryDialog by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val columnCount = if (maxWidth >= 700.dp) 2 else 1

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columnCount),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Atmospheric Global Hero Header
            item(span = { GridItemSpan(columnCount) }) {
                Card(
                    shape = MaterialTheme.shapes.large,
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_global_banner),
                            contentDescription = "Connected global cities map",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            Color(0xE80A3329),
                                            Color(0xC80F5243),
                                            Color(0xA8113E34)
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Surface(
                                    color = Color.White.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.VerifiedUser,
                                            contentDescription = null,
                                            tint = Color(0xFFA7F3D0),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = if (emailVerified) "Google Verified • $0 Free" else "Free Global Access",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = onRefresh,
                                    modifier = Modifier.testTag("refresh_jobs_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = "Sync global vacancies now",
                                        tint = Color.White
                                    )
                                }
                            }

                            Text(
                                text = "Hello, ${userName.substringBefore(" ").ifBlank { "Explorer" }}",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )

                            Text(
                                text = "OpenHire automatically retrieves and publishes fresh vacancies across Nigeria, the United States, and worldwide—apply completely free.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.88f)
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val countText = when (jobsState) {
                                    is UiState.Success -> "${jobsState.data.size} live vacancies"
                                    is UiState.Loading -> "Retrieving global feeds..."
                                    is UiState.Error -> "Check connection"
                                }
                                Text(
                                    text = countText,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color(0xFFFDE68A)
                                )

                                Button(
                                    onClick = onOpenPostJob,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondary,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(50),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    modifier = Modifier.testTag("post_job_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.post_job_cta))
                                }
                            }
                        }
                    }
                }
            }

            // Automated Retrieval & Auto-Publishing Engine Card
            item(span = { GridItemSpan(columnCount) }) {
                AutoSyncStatusCard(
                    status = autoSyncStatus,
                    onToggleAutoSync = onToggleAutoSync
                )
            }

            // Interactive banner when new vacancies were automatically published
            if (autoSyncStatus.newlyPublishedCount > 0) {
                item(span = { GridItemSpan(columnCount) }) {
                    AnimatedVisibility(visible = true) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onDismissNewBanner()
                                    scope.launch { gridState.animateScrollToItem(0) }
                                }
                                .testTag("new_auto_published_banner")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Autorenew,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${autoSyncStatus.newlyPublishedCount} new vacancies automatically retrieved & published!",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                TextButton(onClick = onDismissNewBanner) {
                                    Text("Got it")
                                }
                            }
                        }
                    }
                }
            }

            // Search Input
            item(span = { GridItemSpan(columnCount) }) {
                OutlinedTextField(
                    value = filterState.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text(stringResource(R.string.search_hint)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "Search jobs"
                        )
                    },
                    trailingIcon = {
                        if (filterState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear search"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("job_search_input")
                )
            }

            // Country Filter Chips + More Countries button
            item(span = { GridItemSpan(columnCount) }) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Country / Region",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        TextButton(
                            onClick = { showCountryDialog = true },
                            modifier = Modifier.testTag("all_countries_picker_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Browse All Countries")
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val countriesToShow = if (filterState.selectedCountry !in GlobalJobCatalog.featuredCountries) {
                            listOf(filterState.selectedCountry) + GlobalJobCatalog.featuredCountries
                        } else {
                            GlobalJobCatalog.featuredCountries
                        }
                        items(countriesToShow) { country ->
                            val selected = filterState.selectedCountry.equals(country, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectCountry(country) },
                                label = { Text(country) },
                                leadingIcon = if (country == "All Countries" || country == "Worldwide") {
                                    {
                                        Icon(
                                            imageVector = Icons.Outlined.Public,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("country_chip_${country.lowercase().replace(" ", "_")}")
                            )
                        }
                    }
                }
            }

            // Category Filter Chips
            item(span = { GridItemSpan(columnCount) }) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Job Category",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        val hasActiveFilter = filterState.selectedCountry != "All Countries" ||
                            filterState.selectedCategory != "All" ||
                            filterState.searchQuery.isNotBlank()
                        if (hasActiveFilter) {
                            TextButton(
                                onClick = onClearFilters,
                                modifier = Modifier.testTag("clear_filters_button")
                            ) {
                                Text("Reset Filters")
                            }
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(GlobalJobCatalog.categories) { category ->
                            val selected = filterState.selectedCategory.equals(category, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectCategory(category) },
                                label = { Text(category) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = categoryIcon(category),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondary,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier.testTag("category_chip_${category.lowercase()}")
                            )
                        }
                    }
                }
            }

            if (isRefreshingLive) {
                item(span = { GridItemSpan(columnCount) }) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            if (!liveFetchError.isNullOrBlank()) {
                item(span = { GridItemSpan(columnCount) }) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "$liveFetchError Showing auto-published and community vacancies.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            when (jobsState) {
                is UiState.Loading -> {
                    item(span = { GridItemSpan(columnCount) }) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = "Automatically retrieving global vacancies...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                is UiState.Error -> {
                    item(span = { GridItemSpan(columnCount) }) {
                        ErrorRetryPanel(
                            message = jobsState.message,
                            onRetry = onRefresh
                        )
                    }
                }

                is UiState.Success -> {
                    val jobs = jobsState.data
                    if (jobs.isEmpty()) {
                        item(span = { GridItemSpan(columnCount) }) {
                            EmptyStatePanel(
                                icon = Icons.Outlined.TravelExplore,
                                title = "No matching vacancies yet",
                                subtitle = "Try another country or category, sync feeds again, or publish a free opening in ${filterState.selectedCountry} for ${filterState.selectedCategory}.",
                                actionLabel = "Clear Filters",
                                onAction = onClearFilters,
                                secondaryLabel = "Post Free Job",
                                onSecondaryAction = onOpenPostJob
                            )
                        }
                    } else {
                        items(jobs, key = { it.id }) { job ->
                            JobVacancyCard(
                                job = job,
                                isSaved = job.id in savedJobIds,
                                isApplied = job.id in appliedJobIds,
                                onClick = { onSelectJob(job) },
                                onToggleSave = { onToggleSave(job, job.id in savedJobIds) },
                                onQuickApply = { onQuickApply(job) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCountryDialog) {
        CountryPickerDialog(
            selectedCountry = filterState.selectedCountry,
            onSelect = { country ->
                onSelectCountry(country)
                showCountryDialog = false
            },
            onDismiss = { showCountryDialog = false }
        )
    }
}

@Composable
private fun AutoSyncStatusCard(
    status: AutoSyncStatus,
    onToggleAutoSync: (Boolean) -> Unit
) {
    val transition = rememberInfiniteTransition(label = "liveDot")
    val dotColor by transition.animateColor(
        initialValue = if (status.autoSyncEnabled) Color(0xFF10B981) else MaterialTheme.colorScheme.outline,
        targetValue = if (status.autoSyncEnabled) Color(0xFF047857) else MaterialTheme.colorScheme.outline,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "liveDotColor"
    )

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("auto_sync_status_card")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = if (status.autoSyncEnabled) "Automated Job Feed Active" else "Auto-Sync Paused",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (status.syncing) {
                            "Retrieving & publishing new jobs from ${status.activePlatformsCount} platforms..."
                        } else {
                            "${status.lastSyncedAtLabel} • ${status.activePlatformsCount} live boards • ${status.totalSyncedCount} published"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Switch(
                checked = status.autoSyncEnabled,
                onCheckedChange = onToggleAutoSync,
                modifier = Modifier.testTag("auto_sync_switch")
            )
        }
    }
}

@Composable
private fun CountryPickerDialog(
    selectedCountry: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    val allOptions = remember { listOf("All Countries") + GlobalJobCatalog.allCountries }
    val filtered = remember(search) {
        if (search.isBlank()) allOptions
        else allOptions.filter { it.contains(search.trim(), ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Choose Country / Region",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search Nigeria, United States, Kenya...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                ) {
                    LazyColumn {
                        items(filtered) { country ->
                            val isSelected = country.equals(selectedCountry, ignoreCase = true)
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = country,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                leadingContent = {
                                    Icon(
                                        imageVector = Icons.Outlined.Public,
                                        contentDescription = null,
                                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(country) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
