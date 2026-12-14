package com.example.core.notes.infrastructure.repositories

import com.example.core.notes.domain.notebooks.NotebookId
import com.example.core.notes.domain.notebooks.NotebookNotFoundError
import com.example.core.notes.domain.notebooks.Notebooks
import com.example.core.notes.domain.notes.Notes
import com.example.testsupport.core.notes.notes.note
import com.example.testsupport.testing.DbTestExtension
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.RegisterExtension

@Tag("slow")
class JooqNotesTest : NotesContractTest() {
    @Test
    fun `adding a note to a missing notebook throws NotebookNotFoundError`() {
        val orphan = note(NotebookId())

        assertThrows<NotebookNotFoundError> { notes().add(orphan) }
    }

    override fun notebooks(): Notebooks = db.repositories.notebooks

    override fun notes(): Notes = db.repositories.notes

    @JvmField @RegisterExtension val db = DbTestExtension()
}
