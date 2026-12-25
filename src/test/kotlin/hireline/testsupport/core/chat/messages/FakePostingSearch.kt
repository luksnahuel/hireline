package hireline.testsupport.core.chat.messages

import hireline.core.chat.app.messages.FoundPosting
import hireline.core.chat.app.messages.PostingSearch
import hireline.platform.errors.UpstreamError

class FakePostingSearch : PostingSearch {
    private var found = emptyList<FoundPosting>()
    private var nextFailure: UpstreamError? = null
    private val recordedQuestions = mutableListOf<String>()

    val questions: List<String>
        get() = recordedQuestions.toList()

    val lastQuestion: String
        get() = recordedQuestions.last()

    fun willFind(vararg postings: FoundPosting) {
        found = postings.toList()
    }

    fun willFail(error: UpstreamError) {
        nextFailure = error
    }

    override fun closestTo(question: String): List<FoundPosting> {
        recordedQuestions += question
        val failure = nextFailure
        nextFailure = null
        if (failure != null) throw failure
        return found
    }
}
