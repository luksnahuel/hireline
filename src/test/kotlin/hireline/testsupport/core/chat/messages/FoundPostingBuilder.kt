package hireline.testsupport.core.chat.messages

import hireline.core.chat.app.messages.FoundPosting
import hireline.testsupport.core.postings.postings.PostingExamples
import hireline.testsupport.fixtures.ScenarioDsl

@ScenarioDsl
class FoundPostingBuilder {
    private var title: String = PostingExamples.TITLE_KOTLIN
    private var company: String = PostingExamples.COMPANY_ACME
    private var url: String = PostingExamples.URL_KOTLIN
    private var remote: Boolean = true
    private var countries: List<String> = listOf("AR", "CL")
    private var seniority: String? = "senior"
    private var excerpt: String = PostingExamples.DESCRIPTION_KOTLIN

    fun title(value: String) = apply { title = value }

    fun company(value: String) = apply { company = value }

    fun url(value: String) = apply { url = value }

    fun remote(value: Boolean) = apply { remote = value }

    fun countries(value: List<String>) = apply { countries = value }

    fun seniority(value: String?) = apply { seniority = value }

    fun excerpt(value: String) = apply { excerpt = value }

    fun build(): FoundPosting =
        FoundPosting(
            title = title,
            company = company,
            url = url,
            remote = remote,
            countries = countries,
            seniority = seniority,
            excerpt = excerpt,
        )
}

fun foundPosting(configure: FoundPostingBuilder.() -> Unit = {}): FoundPosting =
    FoundPostingBuilder().apply(configure).build()
