package com.example.core.notes.infrastructure.repositories

import com.example.core.notes.domain.notebooks.Notebooks
import com.example.core.notes.domain.notes.NoteId
import com.example.core.notes.domain.notes.NoteNotFoundError
import com.example.core.notes.domain.notes.Notes
import com.example.testsupport.core.notes.notebooks.notebook
import com.example.testsupport.core.notes.notes.note
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

abstract class NotesContractTest {
    @Test
    fun `finding an added note returns an equal note with the same snapshot`() {
        val notebook = notebook().also(notebooks()::add)
        val note = note(notebook.id)
        notes().add(note)

        val found = notes().findBy(note.id)

        assertEquals(note.snapshot(), found?.snapshot())
    }

    @Test
    fun `finding a missing note returns null`() {
        assertNull(notes().findBy(NoteId()))
    }

    @Test
    fun `getting a missing note throws NoteNotFoundError`() {
        assertThrows<NoteNotFoundError> { notes().get(NoteId()) }
    }

    @Test
    fun `reading a note reconstructs a fresh instance from its stored snapshot`() {
        val notebook = notebook().also(notebooks()::add)
        val note = note(notebook.id)
        notes().add(note)

        val firstRead = notes().findBy(note.id)
        val secondRead = notes().findBy(note.id)

        assertNotSame(note, firstRead)
        assertNotSame(firstRead, secondRead)
    }

    protected abstract fun notebooks(): Notebooks

    protected abstract fun notes(): Notes
}
