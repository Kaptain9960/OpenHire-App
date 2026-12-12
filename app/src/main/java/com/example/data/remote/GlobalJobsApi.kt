package com.example.data.remote

import androidx.core.text.HtmlCompat
import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

// --- Remotive API ---
data class RemotiveResponse(
    val jobs: List<RemotiveJobDto> = emptyList()
)

data class RemotiveJobDto(
    val id: Long = 0L,
    val url: String = "",
    val title: String = "",
    @Json(name = "company_name") val companyName: String = "",
    val category: String = "",
    @Json(name = "job_type") val jobType: String = "",
    @Json(name = "publication_date") val publicationDate: String = "",
    @Json(name = "candidate_required_location") val candidateRequiredLocation: String = "",
    val salary: String = "",
    val description: String = ""
)

interface RemotiveApiService {
    @GET("api/remote-jobs")
    suspend fun getRemoteJobs(@Query("limit") limit: Int = 60): RemotiveResponse
}

// --- Arbeitnow API ---
data class ArbeitnowResponse(
    val data: List<ArbeitnowJobDto> = emptyList()
)

data class ArbeitnowJobDto(
    val slug: String = "",
    @Json(name = "company_name") val companyName: String = "",
    val title: String = "",
    val description: String = "",
    val remote: Boolean = false,
    val url: String = "",
    val tags: List<String> = emptyList(),
    @Json(name = "job_types") val jobTypes: List<String> = emptyList(),
    val location: String = ""
)

interface ArbeitnowApiService {
    @GET("api/job-board-api")
    suspend fun getJobs(@Query("page") page: Int = 1): ArbeitnowResponse
}

// --- The Muse API ---
data class MuseResponse(
    val results: List<MuseJobDto> = emptyList()
)

data class MuseJobDto(
    val id: Long = 0L,
    val name: String = "",
    val contents: String = "",
    @Json(name = "publication_date") val publicationDate: String = "",
    val locations: List<MuseNamedItem> = emptyList(),
    val categories: List<MuseNamedItem> = emptyList(),
    val levels: List<MuseNamedItem> = emptyList(),
    val company: MuseCompany? = null,
    val refs: MuseRefs? = null
)

data class MuseNamedItem(val name: String = "")
data class MuseCompany(val name: String = "")
data class MuseRefs(@Json(name = "landing_page") val landingPage: String = "")

interface MuseApiService {
    @GET("api/public/jobs")
    suspend fun getJobs(
        @Query("page") page: Int = 1,
        @Query("category") category: String? = null
    ): MuseResponse
}

// --- Jobicy API ---
data class JobicyResponse(
    val jobs: List<JobicyJobDto> = emptyList()
)

data class JobicyJobDto(
    val id: Long = 0L,
    val url: String = "",
    val jobTitle: String = "",
    val companyName: String = "",
    val jobIndustry: List<String> = emptyList(),
    val jobType: List<String> = emptyList(),
    val jobGeo: String = "",
    val jobLevel: String = "",
    val jobExcerpt: String = "",
    val jobDescription: String = "",
    val pubDate: String = "",
    val salaryMin: String? = null,
    val salaryMax: String? = null,
    val salaryCurrency: String? = null
)

interface JobicyApiService {
    @GET("api/v2/remote-jobs")
    suspend fun getJobs(
        @Query("count") count: Int = 40,
        @Query("geo") geo: String? = null,
        @Query("tag") tag: String? = null
    ): JobicyResponse
}

// --- Himalayas API ---
data class HimalayasResponse(
    val jobs: List<HimalayasJobDto> = emptyList()
)

data class HimalayasJobDto(
    val guid: String = "",
    val title: String = "",
    val excerpt: String = "",
    val description: String = "",
    val companyName: String = "",
    val employmentType: String = "",
    val minSalary: Double? = null,
    val maxSalary: Double? = null,
    val currency: String? = null,
    val locationRestrictions: List<String> = emptyList(),
    val categories: List<String> = emptyList(),
    val parentCategories: List<String> = emptyList(),
    val pubDate: Long? = null,
    val applicationLink: String = ""
)

interface HimalayasApiService {
    @GET("jobs/api")
    suspend fun getJobs(
        @Query("limit") limit: Int = 40,
        @Query("offset") offset: Int = 0
    ): HimalayasResponse
}

// --- RemoteOK API ---
data class RemoteOkJobDto(
    val id: String = "",
    val slug: String = "",
    val company: String = "",
    val position: String = "",
    val tags: List<String> = emptyList(),
    val description: String = "",
    val location: String = "",
    @Json(name = "salary_min") val salaryMin: Int? = null,
    @Json(name = "salary_max") val salaryMax: Int? = null,
    val date: String = "",
    val url: String = "",
    @Json(name = "apply_url") val applyUrl: String = ""
)

interface RemoteOkApiService {
    @GET("api")
    suspend fun getRawFeed(): ResponseBody
}

object GlobalJobsApiFactory {
    val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", "OpenHireAndroid/1.0")
                    .header("Accept", "application/json")
                    .build()
                chain.proceed(request)
            }
            .addInterceptor(logging)
            .build()
    }

    private fun buildRetrofit(baseUrl: String): Retrofit =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

    val remotive: RemotiveApiService by lazy {
        buildRetrofit("https://remotive.com/").create(RemotiveApiService::class.java)
    }

    val arbeitnow: ArbeitnowApiService by lazy {
        buildRetrofit("https://www.arbeitnow.com/").create(ArbeitnowApiService::class.java)
    }

    val muse: MuseApiService by lazy {
        buildRetrofit("https://www.themuse.com/").create(MuseApiService::class.java)
    }

    val jobicy: JobicyApiService by lazy {
        buildRetrofit("https://jobicy.com/").create(JobicyApiService::class.java)
    }

    val himalayas: HimalayasApiService by lazy {
        buildRetrofit("https://himalayas.app/").create(HimalayasApiService::class.java)
    }

    val remoteOk: RemoteOkApiService by lazy {
        buildRetrofit("https://remoteok.com/").create(RemoteOkApiService::class.java)
    }
}

object JobNormalizer {
    fun stripHtml(raw: String): String {
        if (raw.isBlank()) return ""
        return HtmlCompat.fromHtml(raw, HtmlCompat.FROM_HTML_MODE_COMPACT)
            .toString()
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    fun normalizeCategory(rawCategory: String, title: String, tags: List<String> = emptyList()): String {
        val combined = "$rawCategory $title ${tags.joinToString(" ")}".lowercase()
        return when {
            combined.containsAny("agri", "farm", "crop", "livestock", "soil", "food science", "horticult", "forestry", "agronom", "aquaculture", "ranch") -> "Agriculture"
            combined.containsAny("educat", "teach", "school", "university", "tutor", "professor", "curriculum", "academic", "lecturer", "instructor", "edtech") -> "Education"
            combined.containsAny("health", "medic", "nurs", "clinic", "pharma", "doctor", "public health", "biotech", "therap", "dental") -> "Healthcare"
            combined.containsAny("financ", "account", "bank", "audit", "tax", "invest", "econom", "fintech", "payroll") -> "Finance"
            combined.containsAny("design", "ui", "ux", "graphic", "creative", "product design", "figma", "illustrator") -> "Design"
            combined.containsAny("market", "sales", "growth", "seo", "content", "social media", "copywrit", "brand", "pr ") -> "Marketing"
            combined.containsAny("civil", "mechan", "electric", "structural", "manufactur", "hardware", "solar", "energy", "robotics") -> "Engineering"
            combined.containsAny("softw", "dev", "tech", "data", "cloud", "cyber", "qa", "devops", "android", "ios", "web", "ai", "ml", "it ", "program", "engineer", "react", "kotlin", "python") -> "Tech"
            combined.containsAny("operat", "support", "hr", "human resource", "admin", "logistic", "supply", "project manag", "coordinator") -> "Operations"
            else -> "Tech"
        }
    }

    fun normalizeCountry(rawLocation: String): String {
        val loc = rawLocation.lowercase()
        return when {
            loc.containsAny("nigeria", "lagos", "abuja", "kano", "ibadan", "port harcourt", "enugu") -> "Nigeria"
            loc.containsAny("usa", "u.s.", "united states", "new york", "san francisco", "austin", "seattle", "chicago", "boston", "los angeles", "texas", "california", "florida", "washington, dc", "remote, us", ", us", "atlanta", "denver", "miami", "north america") -> "United States"
            loc.containsAny("uk", "united kingdom", "london", "manchester", "edinburgh", "birmingham", "england", "scotland") -> "United Kingdom"
            loc.containsAny("canada", "toronto", "vancouver", "montreal", "ottawa", "calgary") -> "Canada"
            loc.containsAny("germany", "berlin", "munich", "hamburg", "frankfurt", "cologne", "stuttgart", "deutschland") -> "Germany"
            loc.containsAny("kenya", "nairobi", "mombasa") -> "Kenya"
            loc.containsAny("south africa", "cape town", "johannesburg", "pretoria") -> "South Africa"
            loc.containsAny("ghana", "accra", "kumasi") -> "Ghana"
            loc.containsAny("egypt", "cairo", "alexandria") -> "Egypt"
            loc.containsAny("rwanda", "kigali") -> "Rwanda"
            loc.containsAny("ethiopia", "addis ababa") -> "Ethiopia"
            loc.containsAny("india", "bangalore", "bengaluru", "mumbai", "delhi", "hyderabad", "pune") -> "India"
            loc.containsAny("australia", "sydney", "melbourne", "brisbane") -> "Australia"
            loc.containsAny("france", "paris", "lyon") -> "France"
            loc.containsAny("netherlands", "amsterdam", "rotterdam") -> "Netherlands"
            loc.containsAny("ireland", "dublin") -> "Ireland"
            loc.containsAny("singapore") -> "Singapore"
            loc.containsAny("uae", "dubai", "abu dhabi", "united arab emirates") -> "United Arab Emirates"
            loc.containsAny("worldwide", "anywhere", "global", "remote", "emea", "africa", "europe", "latam", "apac") -> "Worldwide"
            rawLocation.isBlank() -> "Worldwide"
            else -> rawLocation.substringBefore(",").trim().ifBlank { "Worldwide" }
        }
    }

    fun sanitizeJobId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { "job_item" }

    private fun String.containsAny(vararg needles: String): Boolean =
        needles.any { this.contains(it) }
}
