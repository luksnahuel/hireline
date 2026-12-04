package hireline.core.chat.app

import hireline.core.chat.domain.Message

interface LanguageModel {
    fun answer(history: List<Message>, onToken: (String) -> Unit): String
}
