package hireline.testsupport.core.postings.postings

import hireline.testsupport.fixtures.ScenarioDsl
import java.time.Instant
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

@ScenarioDsl
class GetOnBoardJobBuilder {
    private var id: String = PostingExamples.nextExternalId()
    private var title: String = PostingExamples.titles.one()
    private var company: String = PostingExamples.companies.one()
    private var publicUrl: String = PostingExamples.URL_KOTLIN
    private var projects: String? = null
    private var description =
        Section("Requirements", "<p>${PostingExamples.DESCRIPTION_KOTLIN}</p>")
    private var functions = Section()
    private var desirable = Section()
    private var benefits = Section()
    private var remote: Boolean = true
    private var remoteModality: String? = "fully_remote"
    private var countries: List<String> = listOf("AR", "CL")
    private var lang: String = "en"
    private var seniority = Level("senior", "Senior")
    private var modality = Level("full_time", "Full Time")
    private var tags: List<Pair<String, String?>> = listOf("kotlin" to "Kotlin")
    private var minSalary: Int? = 5500
    private var maxSalary: Int? = 7500
    private var publishedAt: Instant? = PostingExamples.PUBLISHED_AT

    fun id(value: String) = apply { id = value }

    fun title(value: String) = apply { title = value }

    fun company(value: String) = apply { company = value }

    fun publicUrl(value: String) = apply { publicUrl = value }

    fun projects(html: String?) = apply { projects = html }

    fun description(headline: String, html: String) = apply {
        description = Section(headline, html)
    }

    fun functions(headline: String, html: String) = apply { functions = Section(headline, html) }

    fun desirable(headline: String, html: String?) = apply { desirable = Section(headline, html) }

    fun benefits(headline: String, html: String) = apply { benefits = Section(headline, html) }

    fun remote(value: Boolean) = apply { remote = value }

    fun remoteModality(value: String?) = apply { remoteModality = value }

    fun countries(vararg value: String) = apply { countries = value.toList() }

    fun lang(value: String) = apply { lang = value }

    fun seniority(localeKey: String?, name: String) = apply { seniority = Level(localeKey, name) }

    fun modality(localeKey: String?, name: String) = apply { modality = Level(localeKey, name) }

    fun tags(vararg idToName: Pair<String, String?>) = apply { tags = idToName.toList() }

    fun minSalary(value: Int?) = apply { minSalary = value }

    fun maxSalary(value: Int?) = apply { maxSalary = value }

    fun publishedAt(value: Instant?) = apply { publishedAt = value }

    fun build(): JsonObject = buildJsonObject {
        put("id", id)
        put("type", "job")
        putJsonObject("attributes") {
            put("title", title)
            put("projects", projects)
            putSection("description", description)
            putSection("functions", functions)
            putSection("desirable", desirable)
            putSection("benefits", benefits)
            put("remote", remote)
            put("remote_modality", remoteModality)
            putJsonArray("countries") { countries.forEach { add(it) } }
            put("lang", lang)
            put("min_salary", minSalary)
            put("max_salary", maxSalary)
            put("published_at", publishedAt?.epochSecond)
            putRelation("company") { put("name", company) }
            putRelation("seniority") { putLevel(seniority) }
            putRelation("modality") { putLevel(modality) }
            putTags()
        }
        putJsonObject("links") { put("public_url", publicUrl) }
    }

    private fun JsonObjectBuilder.putSection(field: String, section: Section) {
        put("${field}_headline", section.headline)
        put(field, section.html)
    }

    private fun JsonObjectBuilder.putRelation(
        type: String,
        attributes: JsonObjectBuilder.() -> Unit,
    ) {
        putJsonObject(type) {
            putJsonObject("data") {
                put("id", "$type-1")
                put("type", type)
                putJsonObject("attributes", attributes)
            }
        }
    }

    private fun JsonObjectBuilder.putLevel(level: Level) {
        put("name", level.name)
        put("locale_key", level.localeKey)
    }

    private fun JsonObjectBuilder.putTags() {
        putJsonObject("tags") {
            putJsonArray("data") {
                for ((tagId, tagName) in tags) {
                    addJsonObject {
                        put("id", tagId)
                        put("type", "tag")
                        if (tagName != null) putJsonObject("attributes") { put("name", tagName) }
                    }
                }
            }
        }
    }

    private class Section(val headline: String? = null, val html: String? = null)

    private class Level(val localeKey: String?, val name: String)
}

fun getOnBoardJob(configure: GetOnBoardJobBuilder.() -> Unit = {}): JsonObject =
    GetOnBoardJobBuilder().apply(configure).build()
