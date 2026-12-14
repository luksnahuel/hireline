package com.example.core.notes.infrastructure.queries

import com.example.core.notes.app.notes.GetNote
import com.example.core.notes.app.notes.models.NoteDto
import com.example.core.notes.domain.notes.NoteId
import com.example.core.notes.domain.notes.NoteNotFoundError
import com.example.core.sharedkernel.InvalidIdError
import com.example.testsupport.core.notes.notebooks.notebook
import com.example.testsupport.core.notes.notes.NoteExamples
import com.example.testsupport.core.notes.notes.draftNote
import com.example.testsupport.testing.DbTest
import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class GetNoteHandlerTest : DbTest() {
    @Test
    fun `reading an existing note returns its exact DTO fields`() {
        val timestamp = Instant.parse("2026-04-12T08:30:00Z")
        val notebook = scenario.notebook()
        val note =
            scenario.draftNote(notebook.id, NoteExamples.RELEASE_CHECKLIST) { createdAt(timestamp) }

        val result = GetNoteHandler(dsl).handle(GetNote(note.id.toString()))

        assertEquals(
            NoteDto(
                id = note.id.toString(),
                notebookId = notebook.id.toString(),
                kind = "draft",
                body = NoteExamples.RELEASE_CHECKLIST,
                createdAt = timestamp.toString(),
            ),
            result,
        )
    }

    @Test
    fun `reading a missing note throws NoteNotFoundError`() {
        assertThrows<NoteNotFoundError> { GetNoteHandler(dsl).handle(GetNote(NoteId().toString())) }
    }

    @Test
    fun `reading a malformed note id throws InvalidIdError`() {
        assertThrows<InvalidIdError> { GetNoteHandler(dsl).handle(GetNote("not-a-uuid")) }
    }
}
