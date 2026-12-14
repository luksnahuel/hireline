package hireline.testsupport.core.chat.conversations

import hireline.testsupport.fixtures.TestExamples
import java.time.Instant

object ConversationExamples {
    val DEFAULT_CREATED_AT: Instant = Instant.parse("2026-03-10T09:00:00Z")
    val LATER_CREATED_AT: Instant = Instant.parse("2026-03-10T09:05:00Z")

    val timestamps =
        TestExamples(
            DEFAULT_CREATED_AT,
            LATER_CREATED_AT,
            Instant.parse("2026-03-10T09:10:00Z"),
        )
}
