package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.WorkHistory
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.ApplicationStatus
import com.example.data.model.JobApplication
import com.example.data.model.JobVacancy
import com.example.data.model.SavedJob
import com.example.data.model.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErrorRetryPanel
import com.example.ui.components.JobVacancyCard
import com.example.ui.theme.FreeGoldAccent
import com.example.ui.theme.FreeGoldBg

@Composable
fun SavedJobsScreen(
    savedJobsState: UiState<List<SavedJob>>,
    appliedJobIds: Set<String>,
    onOpenExplore: () -> Unit,
    onSelectJob: (JobVacancy) -> Unit,
    onQuickApply: (JobVacancy) -> Unit,
    onRemoveSaved: (JobVacancy) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Saved Vacancies",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = "Shortlisted roles across the globe—ready for $0 free applications.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        when (savedJobsState) {
            is UiState.Loading -> {
                item {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp)
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }

            is UiState.Error -> {
                item {
                    ErrorRetryPanel(
                        message = savedJobsState.message,
                        onRetry = onOpenExplore
                    )
                }
            }

            is UiState.Success -> {
                val items = savedJobsState.data
                if (items.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.BookmarkBorder,
                            title = "No saved vacancies yet",
                            subtitle = "Tap the bookmark icon on any vacancy in Explore to keep track of roles in Nigeria, the US, or worldwide.",
                            actionLabel = "Explore Global Jobs",
                            onAction = onOpenExplore
                        )
                    }
                } else {
                    items(items, key = { it.id }) { saved ->
                        val vacancy = JobVacancy(
                            id = saved.jobId,
                            title = saved.title,
                            company = saved.company,
                            country = saved.country,
                            location = saved.location,
                            category = saved.category,
                            jobType = saved.jobType,
                            salaryText = saved.salaryText.ifBlank { "Free Direct Apply" },
                            description = saved.description,
                            applyUrl = saved.applyUrl,
                            source = saved.source,
                            postedDateLabel = "Saved"
                        )
                        JobVacancyCard(
                            job = vacancy,
                            isSaved = true,
                            isApplied = vacancy.id in appliedJobIds,
                            onClick = { onSelectJob(vacancy) },
                            onToggleSave = { onRemoveSaved(vacancy) },
                            onQuickApply = { onQuickApply(vacancy) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ApplicationsScreen(
    applicationsState: UiState<List<JobApplication>>,
    onOpenExplore: () -> Unit,
    onWithdraw: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "My Applications",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = "Every application submitted here has a $0.00 fee—free for all.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        when (applicationsState) {
            is UiState.Loading -> {
                item {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp)
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }

            is UiState.Error -> {
                item {
                    ErrorRetryPanel(
                        message = applicationsState.message,
                        onRetry = onOpenExplore
                    )
                }
            }

            is UiState.Success -> {
                val apps = applicationsState.data
                if (apps.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.WorkHistory,
                            title = "No applications submitted yet",
                            subtitle = "Upload your resume and experience, then tap Apply for Free ($0) on any global vacancy.",
                            actionLabel = "Browse Vacancies",
                            onAction = onOpenExplore
                        )
                    }
                } else {
                    items(apps, key = { it.id }) { app ->
                        val status = ApplicationStatus.fromRaw(app.status)
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("application_card_${app.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Surface(
                                        color = FreeGoldBg,
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = "FEE: $${app.feeAmount} FREE",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = FreeGoldAccent,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }

                                    val statusBg = when (status) {
                                        ApplicationStatus.WITHDRAWN -> MaterialTheme.colorScheme.errorContainer
                                        ApplicationStatus.SHORTLISTED -> MaterialTheme.colorScheme.primaryContainer
                                        else -> MaterialTheme.colorScheme.secondaryContainer
                                    }
                                    val statusFg = when (status) {
                                        ApplicationStatus.WITHDRAWN -> MaterialTheme.colorScheme.onErrorContainer
                                        ApplicationStatus.SHORTLISTED -> MaterialTheme.colorScheme.onPrimaryContainer
                                        else -> MaterialTheme.colorScheme.onSecondaryContainer
                                    }
                                    Surface(color = statusBg, shape = RoundedCornerShape(50)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.CheckCircle,
                                                contentDescription = null,
                                                tint = statusFg,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = status.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = statusFg
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = app.jobTitle,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${app.company} • ${app.country} • ${app.category}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (app.resumeFileName.isNotBlank()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Outlined.Description,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Resume: ${app.resumeFileName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                if (app.coverNote.isNotBlank()) {
                                    Text(
                                        text = "\"${app.coverNote}\"",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (app.externalApplyUrl.startsWith("http")) {
                                        OutlinedButton(
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(Intent.ACTION_VIEW, Uri.parse(app.externalApplyUrl))
                                                    )
                                                }
                                            },
                                            modifier = Modifier.height(40.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                                contentDescription = "Open employer portal",
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Employer Portal")
                                        }
                                    }

                                    if (status != ApplicationStatus.WITHDRAWN) {
                                        TextButton(
                                            onClick = { onWithdraw(app.id) },
                                            modifier = Modifier.testTag("withdraw_app_${app.id}")
                                        ) {
                                            Text(
                                                text = "Withdraw",
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
