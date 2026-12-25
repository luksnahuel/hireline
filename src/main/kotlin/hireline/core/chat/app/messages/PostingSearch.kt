package hireline.core.chat.app.messages

interface PostingSearch {
    fun closestTo(question: String): List<FoundPosting>
}
