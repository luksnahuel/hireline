package hireline.testsupport.core.postings.postings

import io.javalin.Javalin
import io.javalin.http.Context
import io.javalin.http.HttpStatus
import java.time.Duration
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

class FakeGetOnBoardServer {
    private val responses = ConcurrentLinkedQueue<(Context) -> Unit>()
    private val requests = CopyOnWriteArrayList<RecordedRequest>()
    private val activeLatches = CopyOnWriteArrayList<CountDownLatch>()
    private val server = Javalin.create { config ->
        config.routes.get("/api/v0/categories/{category}/jobs") { ctx -> handleJobs(ctx) }
    }

    val baseUrl: String
        get() = "http://localhost:${server.port()}"

    val recordedRequests: List<RecordedRequest>
        get() = requests.toList()

    fun start() {
        server.start(0)
    }

    fun stop() {
        releaseAllPending()
        server.stop()
    }

    fun willReturnPage(
        jobs: List<JobFixture>,
        page: Int = 1,
        perPage: Int = 100,
        totalPages: Int = page,
    ) {
        val payload = buildJsonObject {
            putJsonArray("data") {
                for (job in jobs) {
                    add(job.toJson())
                }
            }
            putJsonObject("meta") {
                put("page", page)
                put("per_page", perPage)
                put("total_pages", totalPages)
            }
        }
            .toString()
        willReturnRaw(payload)
    }

    fun willReturnRaw(body: String) {
        responses += { ctx ->
            ctx.status(HttpStatus.OK).contentType("application/json").result(body)
        }
    }

    fun willFailWith(status: Int, body: String = "") {
        responses += { ctx -> ctx.status(status).contentType("application/json").result(body) }
    }

    fun willTimeOut(delay: Duration = Duration.ofSeconds(2)) {
        val cancel = CountDownLatch(1)
        activeLatches += cancel
        responses += { ctx ->
            cancel.await(delay.toMillis(), TimeUnit.MILLISECONDS)
            ctx.status(HttpStatus.GATEWAY_TIMEOUT)
        }
    }

    fun willDropConnection() {
        responses += { ctx ->
            ctx.contentType("application/json")
            ctx.res().setContentLength(TRUNCATED_CONTENT_LENGTH)
            ctx.res().outputStream.apply {
                write("""{"data":[""".toByteArray())
                flush()
            }
        }
    }

    fun forgetEverything() {
        releaseAllPending()
        responses.clear()
        requests.clear()
    }

    private fun handleJobs(ctx: Context) {
        requests +=
            RecordedRequest(
                category = ctx.pathParam("category"),
                page = ctx.queryParam("page")?.toIntOrNull(),
                perPage = ctx.queryParam("per_page")?.toIntOrNull(),
                expand = ctx.queryParams("expand[]"),
            )
        val respond = responses.poll() ?: throw IllegalStateException("No response queued")
        respond(ctx)
    }

    private fun releaseAllPending() {
        for (latch in activeLatches) {
            latch.countDown()
        }
        activeLatches.clear()
    }

    data class RecordedRequest(
        val category: String,
        val page: Int?,
        val perPage: Int?,
        val expand: List<String>,
    )

    data class JobFixture(
        val id: String = PostingExamples.EXTERNAL_ID_KOTLIN,
        val title: String = PostingExamples.TITLE_KOTLIN,
        val companyName: String? = PostingExamples.COMPANY_ACME,
        val publicUrl: String? = PostingExamples.URL_KOTLIN,
        val projectsHtml: String? = "<p>Core Latin America payments platform modernization.</p>",
        val descriptionHeadline: String? = "Requirements",
        val descriptionHtml: String? =
            "<p>Build resilient <strong>Kotlin</strong> and PostgreSQL pipelines.</p>",
        val functionsHeadline: String? = "Responsibilities",
        val functionsHtml: String? =
            "<ul><li>Design event-driven services</li><li>Own SLOs</li></ul>",
        val desirableHeadline: String? = "Nice to have",
        val desirableHtml: String? = "<p>Experience with pgvector &amp; distributed systems.</p>",
        val benefitsHeadline: String? = "Benefits",
        val benefitsHtml: String? = "<ul><li>100% remote</li><li>Learning budget</li></ul>",
        val remote: Boolean = true,
        val remoteModality: String? = "fully_remote",
        val countries: List<String> = listOf("AR", "CL", "UY"),
        val lang: String? = "en",
        val seniorityLocaleKey: String? = "senior",
        val seniorityName: String? = "Senior",
        val modalityLocaleKey: String? = "full_time",
        val modalityName: String? = "Full Time",
        val tags: List<Pair<String, String?>> =
            listOf("kotlin" to "Kotlin", "postgresql" to "PostgreSQL"),
        val minSalary: Int? = 5500,
        val maxSalary: Int? = 7500,
        val publishedAtEpochSeconds: Long? = PostingExamples.PUBLISHED_AT.epochSecond,
    ) {
        internal fun toJson(): JsonObject = buildJsonObject {
            put("id", id)
            put("type", "job")
            putJsonObject("attributes") {
                put("title", title)
                putNullableString("projects", projectsHtml)
                putNullableString("description_headline", descriptionHeadline)
                putNullableString("description", descriptionHtml)
                putNullableString("functions_headline", functionsHeadline)
                putNullableString("functions", functionsHtml)
                putNullableString("desirable_headline", desirableHeadline)
                putNullableString("desirable", desirableHtml)
                putNullableString("benefits_headline", benefitsHeadline)
                putNullableString("benefits", benefitsHtml)
                put("remote", remote)
                putNullableString("remote_modality", remoteModality)
                put("countries", JsonArray(countries.map(::JsonPrimitive)))
                putNullableString("lang", lang)
                putNullableInt("min_salary", minSalary)
                putNullableInt("max_salary", maxSalary)
                putNullableLong("published_at", publishedAtEpochSeconds)
                putJsonObject("company") {
                    if (companyName != null) {
                        putJsonObject("data") {
                            put("id", "company-1")
                            put("type", "company")
                            putJsonObject("attributes") { put("name", companyName) }
                        }
                    } else {
                        put("data", JsonPrimitive(null as String?))
                    }
                }
                putJsonObject("seniority") {
                    if (seniorityLocaleKey != null || seniorityName != null) {
                        putJsonObject("data") {
                            put("id", "4")
                            put("type", "seniority")
                            putJsonObject("attributes") {
                                putNullableString("name", seniorityName)
                                putNullableString("locale_key", seniorityLocaleKey)
                            }
                        }
                    } else {
                        put("data", JsonPrimitive(null as String?))
                    }
                }
                putJsonObject("modality") {
                    if (modalityLocaleKey != null || modalityName != null) {
                        putJsonObject("data") {
                            put("id", "1")
                            put("type", "modality")
                            putJsonObject("attributes") {
                                putNullableString("name", modalityName)
                                putNullableString("locale_key", modalityLocaleKey)
                            }
                        }
                    } else {
                        put("data", JsonPrimitive(null as String?))
                    }
                }
                putJsonObject("tags") {
                    putJsonArray("data") {
                        for ((tagId, tagName) in tags) {
                            addJsonObject {
                                put("id", tagId)
                                put("type", "tag")
                                if (tagName != null) {
                                    putJsonObject("attributes") { put("name", tagName) }
                                }
                            }
                        }
                    }
                }
            }
            putJsonObject("links") { putNullableString("public_url", publicUrl) }
        }

        private fun kotlinx.serialization.json.JsonObjectBuilder.putNullableString(
            key: String,
            value: String?,
        ) {
            if (value != null) put(key, value) else put(key, JsonPrimitive(null as String?))
        }

        private fun kotlinx.serialization.json.JsonObjectBuilder.putNullableInt(
            key: String,
            value: Int?,
        ) {
            if (value != null) put(key, value) else put(key, JsonPrimitive(null as String?))
        }

        private fun kotlinx.serialization.json.JsonObjectBuilder.putNullableLong(
            key: String,
            value: Long?,
        ) {
            if (value != null) put(key, value) else put(key, JsonPrimitive(null as String?))
        }
    }

    companion object {
        private const val TRUNCATED_CONTENT_LENGTH = 1_000_000
    }
}
