package com.example.webapi

import com.example.core.notes.domain.notes.NoteId
import com.example.testsupport.core.notes.notebooks.notebook
import com.example.testsupport.core.notes.notes.NoteExamples
import com.example.testsupport.core.notes.notes.draftNote
import com.example.testsupport.testing.ApiTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test

class NotesApiTest : ApiTest() {
    @Test
    fun `POST notes creates and persists a draft note`() {
        val notebook = scenario.notebook()

        val id = api.createNote(notebook.id.toString(), NoteExamples.ARCHITECTURE_SUMMARY)

        val stored = repositories.notes.findBy(NoteId(id))
        assertNotNull(stored)
        assertEquals(NoteExamples.ARCHITECTURE_SUMMARY, stored?.body)
    }

    @Test
    fun `GET notes returns 200 with the persisted note payload`() {
        val notebook = scenario.notebook()
        val note = scenario.draftNote(notebook.id, NoteExamples.RELEASE_CHECKLIST)

        val payload = api.readNote(note.id.toString())

        assertEquals(note.id.toString(), payload.id)
        assertEquals(NoteExamples.RELEASE_CHECKLIST, payload.body)
    }

    @Test
    fun `POST notes with malformed JSON returns 400 with InvalidBodyError`() {
        val notebook = scenario.notebook()

        val error = api.createNoteRawExpectingError(notebook.id.toString(), "{not json")

        assertEquals(400, error.status)
        assertEquals("InvalidBodyError", error.parsed.error)
    }

    @Test
    fun `GET missing note returns 404 with NoteNotFoundError`() {
        val error = api.readNoteExpectingError(NoteId().toString())

        assertEquals(404, error.status)
        assertEquals("NoteNotFoundError", error.parsed.error)
    }
}
