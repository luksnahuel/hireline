package hireline.core.chat.app.messages

import hireline.core.chat.domain.messages.Message
import hireline.core.chat.domain.messages.Roles
import hireline.platform.llm.ChatClient
import hireline.platform.llm.TokenStream

class GroundedAnswers(
    private val postingSearch: PostingSearch,
    private val chatClient: ChatClient,
) {
    fun answerTo(history: List<Message>): TokenStream {
        val found = postingSearch.closestTo(searchTextOf(history))
        val postings = NumberedPostings(found)
        val prompt = ConversationPrompt.of(postings.instructions(), history)
        val tokens = chatClient.stream(prompt.messages)
        return if (found.isEmpty()) tokens else NonBlankTokens(CitedTokens(tokens, postings))
    }

    private fun searchTextOf(history: List<Message>): String =
        history
            .filter { it.role == Roles.User }
            .takeLast(SEARCHED_USER_MESSAGES)
            .joinToString("\n") { it.text }

    companion object {
        private const val SEARCHED_USER_MESSAGES = 3
    }
}
