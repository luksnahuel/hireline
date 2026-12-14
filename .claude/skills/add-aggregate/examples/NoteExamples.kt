package com.example.testsupport

import java.time.Instant

object NoteExamples {
    const val ARCHITECTURE_SUMMARY =
        "Hexagonal components keep domain rules free of transport and SQL libraries."
    const val RELEASE_CHECKLIST =
        "Run full verification and check migration checksums before cutting a release."
    val DEFAULT_CREATED_AT: Instant = Instant.parse("2026-04-12T08:30:00Z")
}
