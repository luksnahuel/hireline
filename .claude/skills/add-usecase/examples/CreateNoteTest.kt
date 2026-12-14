package com.example.core.notes.app.notes

import com.example.core.notes.domain.notes.EmptyNoteError
import com.example.core.notes.domain.notes.NoteId
import com.example.core.sharedkernel.InvalidIdError
import com.example.platform.time.Clock
import com.example.testsupport.core.notes.notebooks.notebook
import com.example.testsupport.core.notes.notes.NoteExamples
import com.example.testsupport.fixtures.MemoryRepositoryProvider
import com.example.testsupport.fixtures.RepositoryProvider
import com.example.testsupport.fixtures.ScenarioBuilder
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class CreateNoteTest {
    @Test
    fun `creating a note stores a draft note and returns its id`() {
        val notebook = scenario.notebook()

        val created =
            handler.handle(CreateNote(notebook.id.toString(), NoteExamples.ARCHITECTURE_SUMMARY))

        val stored = repositories.notes.findBy(NoteId(created.id))
        assertNotNull(stored)
        assertEquals(NoteExamples.ARCHITECTURE_SUMMARY, stored?.body)
    }

    @Test
    fun `creating a blank note throws EmptyNoteError without storing anything`() {
        val notebook = scenario.notebook()

        assertThrows<EmptyNoteError> { handler.handle(CreateNote(notebook.id.toString(), "   ")) }

        assertEquals(emptyList<Any>(), repositories.notes.inNotebook(notebook.id))
    }

    @Test
    fun `creating a note with a malformed notebook id throws InvalidIdError`() {
        assertThrows<InvalidIdError> {
            handler.handle(CreateNote("not-a-uuid", NoteExamples.ARCHITECTURE_SUMMARY))
        }
    }

    @BeforeEach
    fun stopClock() {
        Clock.stoppedAt(NoteExamples.DEFAULT_CREATED_AT)
    }

    @AfterEach
    fun resetClock() {
        Clock.live()
    }

    private val repositories: RepositoryProvider = MemoryRepositoryProvider()
    private val scenario = ScenarioBuilder(repositories)
    private val handler = CreateNote.Handler(repositories.notes)
}
