package hireline.testsupport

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
    val DEFAULT_CREATED_AT: Instant = Instant.parse("2026-03-10T09:01:00Z")
}
