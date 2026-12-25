package hireline.testsupport.core.chat.messages

import hireline.testsupport.fixtures.TestExamples
import java.time.Instant

object MessageExamples {
    const val HIRING_BRIEF = "I am hiring a senior Kotlin backend engineer for our billing team."
    const val FOLLOW_UP_STACK = "Focus on PostgreSQL tuning and event-driven architecture."
    const val ASSISTANT_CLARIFICATION =
        "Should the role emphasize hands-on system design or team leadership?"
    const val ROLE_DESCRIPTION =
        "We are looking for a senior Kotlin engineer with deep PostgreSQL and event-driven systems experience."
    const val TAGLINE_PROMPT = "Draft a concise tagline for an engineering hiring platform."
    const val INITIAL_TAGLINE = "Hire engineers faster."
    const val REVISED_TAGLINE = "Better engineering hires, less noise."
    const val ROLES_QUESTION = "Which remote Kotlin roles are there?"
    const val COUNTRY_FOLLOW_UP = "And the ones in Chile?"
    val DEFAULT_CREATED_AT: Instant = Instant.parse("2026-03-10T09:01:00Z")

    val userPrompts = TestExamples(HIRING_BRIEF, FOLLOW_UP_STACK, TAGLINE_PROMPT)

    val assistantReplies = TestExamples(ASSISTANT_CLARIFICATION, ROLE_DESCRIPTION, REVISED_TAGLINE)

    val timestamps =
        TestExamples(
            DEFAULT_CREATED_AT,
            Instant.parse("2026-03-10T09:02:00Z"),
            Instant.parse("2026-03-10T09:03:00Z"),
        )
}
