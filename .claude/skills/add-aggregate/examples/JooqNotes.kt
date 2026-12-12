package com.example.core.notes.infrastructure.repositories

import com.example.core.notes.domain.notebooks.NotebookId
import com.example.core.notes.domain.notebooks.NotebookNotFoundError
import com.example.core.notes.domain.notes.Note
import com.example.core.notes.domain.notes.NoteId
import com.example.core.notes.domain.notes.NoteKinds
import com.example.core.notes.domain.notes.Notes
import com.example.infrastructure.jooq.generated.Tables.NOTES
import com.example.infrastructure.jooq.generated.tables.records.NotesRecord
import java.time.ZoneOffset
import org.jooq.DSLContext
import org.jooq.exception.DataAccessException
import org.postgresql.util.PSQLException

class JooqNotes(private val database: DSLContext) : Notes {
    override fun add(note: Note) {
        val snapshot = note.snapshot()
        try {
            database
                .insertInto(NOTES)
                .set(NOTES.ID, snapshot.id.value)
                .set(NOTES.NOTEBOOK_ID, snapshot.notebookId.value)
                .set(NOTES.KIND, columnValueOf(snapshot.kind))
                .set(NOTES.BODY, snapshot.body)
                .set(NOTES.CREATED_AT, snapshot.createdAt.atOffset(ZoneOffset.UTC))
                .execute()
        } catch (e: DataAccessException) {
            if (e.isMissingNotebook()) throw NotebookNotFoundError(snapshot.notebookId)
            throw e
        }
    }

    override fun findBy(id: NoteId): Note? =
        database.fetchOne(NOTES, NOTES.ID.eq(id.value))?.let(::noteOf)

    private fun DataAccessException.isMissingNotebook(): Boolean {
        if (sqlState() != POSTGRES_FOREIGN_KEY_VIOLATION) return false
        val pgError = getCause(PSQLException::class.java) ?: return false
        return pgError.serverErrorMessage?.constraint == NOTEBOOK_FK_CONSTRAINT
    }

    private fun noteOf(record: NotesRecord) =
        Note.from(
            Note.Snapshot(
                NoteId(record.id),
                NotebookId(record.notebookId),
                kindOf(record.kind),
                record.body,
                record.createdAt.toInstant(),
            ),
        )

    private fun columnValueOf(kind: NoteKinds) =
        when (kind) {
            NoteKinds.Draft -> "draft"
            NoteKinds.Pinned -> "pinned"
        }

    private fun kindOf(columnValue: String) =
        when (columnValue) {
            "draft" -> NoteKinds.Draft
            "pinned" -> NoteKinds.Pinned
            else -> throw IllegalStateException("notes.kind holds an unknown kind: $columnValue")
        }

    companion object {
        private const val POSTGRES_FOREIGN_KEY_VIOLATION = "23503"
        private const val NOTEBOOK_FK_CONSTRAINT = "notes_notebook_id_fkey"
    }
}
