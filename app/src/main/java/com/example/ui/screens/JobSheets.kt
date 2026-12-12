package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.GlobalJobCatalog
import com.example.data.model.JobVacancy
import com.example.data.model.ResumeDocument
import com.example.ui.components.MetaChip
import com.example.ui.components.categoryIcon
import com.example.ui.theme.FreeGoldAccent
import com.example.ui.theme.FreeGoldBg
import com.example.ui.viewmodel.AiTextState
import com.example.ui.viewmodel.JobInsightState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun JobDetailBottomSheet(
    job: JobVacancy,
    currentUserId: String,
    isSaved: Boolean,
    isApplied: Boolean,
    insightState: JobInsightState,
    onAnalyzeFit: () -> Unit,
    onDismiss: () -> Unit,
    onToggleSave: () -> Unit,
    onOpenApply: () -> Unit,
    onCloseCommunityJob: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Surface(
                        color = FreeGoldBg,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = "FREE APPLICATION • $0.00 FEE",
                            style = MaterialTheme.typography.labelSmall,
                            color = FreeGoldAccent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = job.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${job.company} • ${job.source}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(onClick = onToggleSave) {
                    Icon(
                        imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = if (isSaved) "Remove saved job" else "Save job",
                        tint = if (isSaved) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetaChip(
                    icon = Icons.Outlined.LocationOn,
                    text = "${job.country} (${job.location})",
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                MetaChip(
                    icon = categoryIcon(job.category),
                    text = job.category,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                MetaChip(
                    icon = Icons.Outlined.WorkOutline,
                    text = job.jobType,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(12.dp)
                ) {
                    Column {
                        Text(
                            text = "Compensation / Stipend",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = job.salaryText,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Text(
                        text = job.postedDateLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            HorizontalDivider()

            // Gemini Job Fit & Interview Prep Card
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Gemini Role Match & Prep",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        TextButton(
                            onClick = onAnalyzeFit,
                            enabled = insightState !is JobInsightState.Loading,
                            modifier = Modifier.testTag("analyze_job_fit_button")
                        ) {
                            Text(if (insightState is JobInsightState.Success && insightState.jobId == job.id) "Refresh" else "Analyze Fit")
                        }
                    }

                    when {
                        insightState is JobInsightState.Loading -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Analyzing your profile against this role...",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        insightState is JobInsightState.Error -> {
                            Text(
                                text = insightState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        insightState is JobInsightState.Success && insightState.jobId == job.id -> {
                            val insight = insightState.insight
                            Text(
                                text = insight.fitSummary,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (insight.matchingStrengths.isNotEmpty()) {
                                Text(
                                    text = "Matching Strengths: ${insight.matchingStrengths.joinToString(" • ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (insight.actionTips.isNotEmpty()) {
                                insight.actionTips.forEach { tip ->
                                    Text(
                                        text = "• $tip",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (insight.sampleQuestion.isNotBlank()) {
                                Text(
                                    text = "Sample Interview Q: \"${insight.sampleQuestion}\"",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = insight.sampleAnswerTip,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        else -> {
                            Text(
                                text = "Get tailored strengths, application tips, and a sample interview question based on your profile.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Text(
                text = "Vacancy Overview",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = job.description.ifBlank { "Full details available on the employer portal." },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onOpenApply,
                    enabled = !isApplied,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("apply_free_button")
                ) {
                    if (isApplied) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.already_applied))
                    } else {
                        Text(stringResource(R.string.apply_free_cta))
                    }
                }

                if (job.applyUrl.startsWith("http")) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(job.applyUrl))
                                context.startActivity(intent)
                            }
                        },
                        modifier = Modifier.height(50.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = "Open employer portal",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Portal")
                    }
                }
            }

            if (job.communityPosted && job.posterId == currentUserId) {
                OutlinedButton(
                    onClick = onCloseCommunityJob,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Close This Vacancy Posting")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun ApplyJobDialog(
    job: JobVacancy,
    resumes: List<ResumeDocument>,
    experienceCount: Int,
    photoCount: Int,
    isSubmitting: Boolean,
    coverNoteAiState: AiTextState,
    onDraftCoverNote: (ResumeDocument?, (String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: (ResumeDocument?, String) -> Unit
) {
    val defaultResume = remember(resumes) {
        resumes.firstOrNull { it.primaryResume } ?: resumes.firstOrNull()
    }
    var selectedResumeId by remember(defaultResume) { mutableStateOf(defaultResume?.id.orEmpty()) }
    var coverNote by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Apply for Free ($0)",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "${job.title} • ${job.company}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Profile packet: $experienceCount experiences • $photoCount pictures • Application fee $0.00",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Text(
                    text = "Attach Resume / CV",
                    style = MaterialTheme.typography.titleSmall
                )

                if (resumes.isEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No resume uploaded yet. You can still apply with your profile, or upload a PDF/DOCX resume on the Profile tab.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else {
                    resumes.forEach { resume ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            RadioButton(
                                selected = selectedResumeId == resume.id,
                                onClick = { selectedResumeId = resume.id }
                            )
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = resume.fileName,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                if (resume.primaryResume) {
                                    Text(
                                        text = "Primary Resume",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Cover Note", style = MaterialTheme.typography.titleSmall)
                    val isDrafting = coverNoteAiState is AiTextState.Loading || coverNoteAiState is AiTextState.Streaming
                    TextButton(
                        onClick = {
                            val picked = resumes.firstOrNull { it.id == selectedResumeId }
                            onDraftCoverNote(picked) { drafted -> coverNote = drafted }
                        },
                        enabled = !isDrafting && !isSubmitting,
                        modifier = Modifier.testTag("draft_cover_note_button")
                    ) {
                        if (isDrafting) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Drafting...")
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Draft with Gemini")
                        }
                    }
                }

                if (coverNoteAiState is AiTextState.Error) {
                    Text(
                        text = coverNoteAiState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                OutlinedTextField(
                    value = coverNote,
                    onValueChange = { if (it.length <= 1500) coverNote = it },
                    label = { Text("Cover note (optional)") },
                    placeholder = { Text("Highlight your relevant experience in ${job.category}...") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cover_note_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pickedResume = resumes.firstOrNull { it.id == selectedResumeId }
                    onSubmit(pickedResume, coverNote)
                },
                enabled = !isSubmitting,
                modifier = Modifier.testTag("confirm_apply_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("Submit Free ($0)")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostJobBottomSheet(
    posterName: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        title: String,
        company: String,
        country: String,
        location: String,
        category: String,
        jobType: String,
        salaryText: String,
        description: String,
        applyUrl: String
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf("") }
    var company by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("Nigeria") }
    var location by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Tech") }
    var jobType by remember { mutableStateOf("Full-time") }
    var salaryText by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var applyUrl by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    var countryMenuExpanded by remember { mutableStateOf(false) }
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var typeMenuExpanded by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Post a Free Global Vacancy",
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = "Posting as $posterName • $0 Fee for employers & applicants worldwide",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Job Title *") },
                placeholder = { Text("e.g., Agronomist, Kotlin Developer, Math Teacher") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = company,
                onValueChange = { company = it },
                label = { Text("Company / School / Farm / Organization *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            ExposedDropdownMenuBox(
                expanded = countryMenuExpanded,
                onExpandedChange = { countryMenuExpanded = it }
            ) {
                OutlinedTextField(
                    value = country,
                    onValueChange = { country = it },
                    label = { Text("Country *") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = countryMenuExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryEditable)
                )
                ExposedDropdownMenu(
                    expanded = countryMenuExpanded,
                    onDismissRequest = { countryMenuExpanded = false }
                ) {
                    GlobalJobCatalog.allCountries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option) },
                            onClick = {
                                country = option
                                countryMenuExpanded = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text("City / State / Remote *") },
                placeholder = { Text("e.g., Lagos, Austin TX, Remote") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                ExposedDropdownMenuBox(
                    expanded = categoryMenuExpanded,
                    onExpandedChange = { categoryMenuExpanded = it },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryMenuExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = categoryMenuExpanded,
                        onDismissRequest = { categoryMenuExpanded = false }
                    ) {
                        GlobalJobCatalog.categories.filter { it != "All" }.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = {
                                    category = option
                                    categoryMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = typeMenuExpanded,
                    onExpandedChange = { typeMenuExpanded = it },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = jobType,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Job Type") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeMenuExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = typeMenuExpanded,
                        onDismissRequest = { typeMenuExpanded = false }
                    ) {
                        GlobalJobCatalog.jobTypes.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = {
                                    jobType = option
                                    typeMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = salaryText,
                onValueChange = { salaryText = it },
                label = { Text("Salary / Stipend (optional)") },
                placeholder = { Text("e.g., ₦400,000/mo or $75,000/yr") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Role Description & Requirements *") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = applyUrl,
                onValueChange = { applyUrl = it },
                label = { Text("External Link (optional)") },
                placeholder = { Text("https://...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    when {
                        title.trim().length < 2 -> validationError = "Please enter a job title (at least 2 characters)."
                        company.trim().isEmpty() -> validationError = "Please enter the company or organization name."
                        country.trim().isEmpty() -> validationError = "Please choose a country."
                        location.trim().isEmpty() -> validationError = "Please enter a city or Remote."
                        description.trim().length < 10 -> validationError = "Please write at least 10 characters describing the role."
                        else -> {
                            validationError = null
                            onSubmit(title, company, country, location, category, jobType, salaryText, description, applyUrl)
                        }
                    }
                },
                enabled = !isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_post_job_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("Publish Vacancy for Free ($0)")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
