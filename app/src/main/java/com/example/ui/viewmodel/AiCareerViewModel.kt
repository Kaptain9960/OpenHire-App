package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.JobVacancy
import com.example.data.model.ResumeDocument
import com.example.data.model.UserProfile
import com.example.data.model.WorkExperience
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "AiCareerVM"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

sealed interface AiTextState {
    data object Idle : AiTextState
    data object Loading : AiTextState
    data class Streaming(val text: String) : AiTextState
    data class Success(val text: String) : AiTextState
    data class Error(val message: String) : AiTextState
}

data class JobMatchInsight(
    val fitSummary: String,
    val matchingStrengths: List<String>,
    val actionTips: List<String>,
    val sampleQuestion: String,
    val sampleAnswerTip: String
)

sealed interface JobInsightState {
    data object Idle : JobInsightState
    data object Loading : JobInsightState
    data class Success(val jobId: String, val insight: JobMatchInsight) : JobInsightState
    data class Error(val message: String) : JobInsightState
}

data class CareerChatMessage(
    val id: String,
    val isFromUser: Boolean,
    val text: String,
    val hasAttachment: Boolean = false
)

sealed interface ChatSendState {
    data object Idle : ChatSendState
    data object Loading : ChatSendState
    data class Streaming(val partialText: String) : ChatSendState
    data class Error(val message: String) : ChatSendState
}

class AiCareerViewModel : ViewModel() {

    private val careerSystemInstruction = content {
        text(
            "You are the OpenHire Global Career Coach. You help candidates across Nigeria, the United States, " +
                "and all countries prepare applications, CVs, cover notes, and interviews across Tech, Agriculture, " +
                "Education, Healthcare, Finance, Engineering, and Operations. Keep advice practical, encouraging, " +
                "concise, and grounded in free opportunities ($0 application fees)."
        )
    }

    private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = careerSystemInstruction
        )

    private val primaryChatModel by lazy {
        createChatModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackChatModel by lazy {
        createChatModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val jobInsightSchema = Schema.obj(
        properties = mapOf(
            "fitSummary" to Schema.string(description = "2-sentence fit assessment for this candidate and vacancy."),
            "matchingStrengths" to Schema.array(
                items = Schema.string(),
                description = "2 to 4 relevant strengths or transferable skills."
            ),
            "actionTips" to Schema.array(
                items = Schema.string(),
                description = "2 to 3 concrete steps to strengthen this free application."
            ),
            "sampleQuestion" to Schema.string(description = "One realistic interview question for this role."),
            "sampleAnswerTip" to Schema.string(description = "Concise guidance on how to answer it strongly.")
        )
    )

    private fun insightConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = jobInsightSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryInsightModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = insightConfig(ThinkingLevel.LOW),
            systemInstruction = careerSystemInstruction
        )
    }

    private val fallbackInsightModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = insightConfig(ThinkingLevel.MINIMAL),
            systemInstruction = careerSystemInstruction
        )
    }

    private val _coverNoteState = MutableStateFlow<AiTextState>(AiTextState.Idle)
    val coverNoteState: StateFlow<AiTextState> = _coverNoteState.asStateFlow()

    private val _jobInsightState = MutableStateFlow<JobInsightState>(JobInsightState.Idle)
    val jobInsightState: StateFlow<JobInsightState> = _jobInsightState.asStateFlow()

    private val _chatMessages = MutableStateFlow(
        listOf(
            CareerChatMessage(
                id = "welcome",
                isFromUser = false,
                text = "Welcome to OpenHire Career AI! Ask me to review your profile, prepare interview answers for Tech, Agriculture, or Education roles, or analyze a CV/certificate photo."
            )
        )
    )
    val chatMessages: StateFlow<List<CareerChatMessage>> = _chatMessages.asStateFlow()

    private val _chatSendState = MutableStateFlow<ChatSendState>(ChatSendState.Idle)
    val chatSendState: StateFlow<ChatSendState> = _chatSendState.asStateFlow()

    private val conversationHistory = mutableListOf<Content>()

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryChatModel,
        fallback: GenerativeModel = fallbackChatModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Gemini model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary Gemini model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun resetCoverNoteState() {
        _coverNoteState.value = AiTextState.Idle
    }

    fun resetJobInsight() {
        _jobInsightState.value = JobInsightState.Idle
    }

    fun draftCoverNote(
        job: JobVacancy,
        profile: UserProfile?,
        experiences: List<WorkExperience>,
        resume: ResumeDocument?,
        onChunkApplied: (String) -> Unit
    ) {
        viewModelScope.launch {
            _coverNoteState.value = AiTextState.Loading
            val candidateSummary = buildCandidateSummary(profile, experiences, resume)
            val prompt = """
                Write a concise, genuine 110-150 word cover note for this free job application.
                Do not use markdown formatting or placeholders like [Your Name] if the candidate's name is provided.
                
                Target Job:
                - Title: ${job.title}
                - Company: ${job.company}
                - Country/Location: ${job.country} (${job.location})
                - Category: ${job.category} (${job.jobType})
                - Description snippet: ${job.description.take(900)}
                
                Candidate Profile:
                $candidateSummary
            """.trimIndent()

            try {
                val fullText = runWithFallback { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            val current = buffer.toString()
                            _coverNoteState.value = AiTextState.Streaming(current)
                            onChunkApplied(current)
                        }
                    }
                    buffer.toString()
                }
                if (fullText.isNotBlank()) {
                    _coverNoteState.value = AiTextState.Success(fullText)
                    onChunkApplied(fullText)
                } else {
                    _coverNoteState.value = AiTextState.Error("Gemini returned an empty draft.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Cover note drafting timed out", e)
                _coverNoteState.value = AiTextState.Error("Drafting timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cover note drafting failed", e)
                _coverNoteState.value = AiTextState.Error(e.localizedMessage ?: "Failed to draft cover note.")
            }
        }
    }

    fun analyzeJobFit(
        job: JobVacancy,
        profile: UserProfile?,
        experiences: List<WorkExperience>,
        resumes: List<ResumeDocument>
    ) {
        viewModelScope.launch {
            _jobInsightState.value = JobInsightState.Loading
            val candidateSummary = buildCandidateSummary(
                profile = profile,
                experiences = experiences,
                resume = resumes.firstOrNull { it.primaryResume } ?: resumes.firstOrNull()
            )
            val prompt = """
                Analyze how well this candidate fits the vacancy below and prepare them to apply for free.
                
                Vacancy:
                - Title: ${job.title}
                - Company: ${job.company}
                - Country: ${job.country} (${job.location})
                - Category: ${job.category}
                - Description: ${job.description.take(1200)}
                
                Candidate:
                $candidateSummary
            """.trimIndent()

            try {
                val jsonString = runWithFallback(
                    primary = primaryInsightModel,
                    fallback = fallbackInsightModel
                ) { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        buffer.append(chunk.text.orEmpty())
                    }
                    buffer.toString()
                }
                if (jsonString.isBlank()) {
                    _jobInsightState.value = JobInsightState.Error("Gemini returned an empty analysis.")
                    return@launch
                }

                val json = JSONObject(jsonString)
                val strengthsArr = json.optJSONArray("matchingStrengths")
                val tipsArr = json.optJSONArray("actionTips")
                val insight = JobMatchInsight(
                    fitSummary = json.optString("fitSummary"),
                    matchingStrengths = (0 until (strengthsArr?.length() ?: 0)).mapNotNull {
                        strengthsArr?.optString(it)?.takeIf { s -> s.isNotBlank() }
                    },
                    actionTips = (0 until (tipsArr?.length() ?: 0)).mapNotNull {
                        tipsArr?.optString(it)?.takeIf { s -> s.isNotBlank() }
                    },
                    sampleQuestion = json.optString("sampleQuestion"),
                    sampleAnswerTip = json.optString("sampleAnswerTip")
                )
                _jobInsightState.value = JobInsightState.Success(job.id, insight)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Job fit analysis timed out", e)
                _jobInsightState.value = JobInsightState.Error("Analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Job fit analysis failed", e)
                _jobInsightState.value = JobInsightState.Error(e.localizedMessage ?: "Unable to analyze job fit.")
            }
        }
    }

    fun sendCareerChatMessage(
        userText: String,
        context: Context? = null,
        attachedImageUri: Uri? = null,
        profile: UserProfile? = null,
        experiences: List<WorkExperience> = emptyList(),
        resumes: List<ResumeDocument> = emptyList()
    ) {
        val cleanText = userText.trim()
        if (cleanText.isEmpty() && attachedImageUri == null) return

        val promptText = if (cleanText.isNotEmpty()) cleanText else "Please review this attached resume/credential photo and suggest improvements."
        val userMsgId = "u_${System.currentTimeMillis()}"
        _chatMessages.value = _chatMessages.value + CareerChatMessage(
            id = userMsgId,
            isFromUser = true,
            text = promptText,
            hasAttachment = attachedImageUri != null
        )

        viewModelScope.launch {
            _chatSendState.value = ChatSendState.Loading
            try {
                val bitmap: Bitmap? = if (context != null && attachedImageUri != null) {
                    decodeScaledBitmap(context, attachedImageUri, maxDim = 1024)
                } else null

                val profileContext = if (conversationHistory.isEmpty()) {
                    val summary = buildCandidateSummary(
                        profile = profile,
                        experiences = experiences,
                        resume = resumes.firstOrNull { it.primaryResume } ?: resumes.firstOrNull()
                    )
                    "Candidate Background:\n$summary\n\nUser Question: $promptText"
                } else {
                    promptText
                }

                val outgoingContent = content("user") {
                    if (bitmap != null) {
                        image(bitmap)
                    }
                    text(profileContext)
                }

                val replyText = runWithFallback { model ->
                    val chat = model.startChat(history = conversationHistory.toList())
                    val buffer = StringBuilder()
                    chat.sendMessageStream(outgoingContent).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            _chatSendState.value = ChatSendState.Streaming(buffer.toString())
                        }
                    }
                    buffer.toString()
                }

                bitmap?.recycle()

                if (replyText.isNotBlank()) {
                    conversationHistory.add(content("user") { text(profileContext) })
                    conversationHistory.add(content("model") { text(replyText) })
                    _chatMessages.value = _chatMessages.value + CareerChatMessage(
                        id = "m_${System.currentTimeMillis()}",
                        isFromUser = false,
                        text = replyText
                    )
                    _chatSendState.value = ChatSendState.Idle
                } else {
                    _chatSendState.value = ChatSendState.Error("Gemini returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Career chat timed out", e)
                _chatSendState.value = ChatSendState.Error("Response timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Career chat failed", e)
                _chatSendState.value = ChatSendState.Error(e.localizedMessage ?: "Failed to get response from Gemini.")
            }
        }
    }

    private fun buildCandidateSummary(
        profile: UserProfile?,
        experiences: List<WorkExperience>,
        resume: ResumeDocument?
    ): String {
        val name = profile?.fullName?.ifBlank { "Candidate" } ?: "Candidate"
        val headline = profile?.headline?.ifBlank { "Global Applicant" } ?: "Global Applicant"
        val location = listOfNotNull(
            profile?.city?.takeIf { it.isNotBlank() },
            profile?.country?.takeIf { it.isNotBlank() }
        ).joinToString(", ").ifBlank { "Global" }
        val skills = profile?.skills?.joinToString(", ").orEmpty().ifBlank { "Not listed yet" }
        val expText = if (experiences.isEmpty()) {
            "No formal work experience entries added yet."
        } else {
            experiences.take(5).joinToString("\n") { exp ->
                "- ${exp.jobTitle} at ${exp.company} (${exp.country}, ${exp.category}, ${exp.startDate}–${if (exp.currentlyWorking) "Present" else exp.endDate}): ${exp.description.take(180)}"
            }
        }
        val resumeText = resume?.let {
            "Resume: ${it.fileName}. ${it.summaryText.take(400)}"
        } ?: "No resume attached yet."

        return """
            Name: $name
            Headline: $headline
            Location: $location
            Skills: $skills
            Bio: ${profile?.bio?.take(300).orEmpty()}
            $resumeText
            Experience:
            $expText
        """.trimIndent()
    }

    private suspend fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                val largest = max(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                var sampleSize = 1
                while (largest / sampleSize > maxDim * 2) sampleSize *= 2

                val decoded = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sampleSize })
                } ?: return@withContext null

                val scale = minOf(1f, maxDim.toFloat() / max(decoded.width, decoded.height).coerceAtLeast(1))
                if (scale < 1f) {
                    val scaled = Bitmap.createScaledBitmap(
                        decoded,
                        (decoded.width * scale).roundToInt().coerceAtLeast(1),
                        (decoded.height * scale).roundToInt().coerceAtLeast(1),
                        true
                    )
                    decoded.recycle()
                    scaled
                } else {
                    decoded
                }
            } catch (_: Exception) {
                null
            }
        }
}
