package com.example.testsupport.core.notes.notes

import com.example.testsupport.fixtures.TestExamples
import java.time.Instant

object NoteExamples {
    const val ARCHITECTURE_SUMMARY =
        "Hexagonal components keep domain rules free of transport and SQL libraries."
    const val RELEASE_CHECKLIST =
        "Run full verification and check migration checksums before cutting a release."
    const val INCIDENT_RETRO =
        "Add connection pool wait metrics before raising the worker count."
    val DEFAULT_CREATED_AT: Instant = Instant.parse("2026-04-12T08:30:00Z")

    val draftBodies = TestExamples(ARCHITECTURE_SUMMARY, RELEASE_CHECKLIST)
    val pinnedBodies = TestExamples(RELEASE_CHECKLIST, INCIDENT_RETRO)
    val timestamps =
        TestExamples(
            DEFAULT_CREATED_AT,
            Instant.parse("2026-04-12T08:35:00Z"),
            Instant.parse("2026-04-12T08:40:00Z"),
        )
}
