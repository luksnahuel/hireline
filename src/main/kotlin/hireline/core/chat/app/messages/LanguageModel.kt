package hireline.core.chat.app.messages

import hireline.core.chat.domain.messages.Message

interface LanguageModel {
    fun answer(history: List<Message>): ModelAnswer
}
