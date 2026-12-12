package com.example.core.notes.infrastructure.queries

import com.example.core.notes.app.notes.GetNote
import com.example.core.notes.app.notes.models.NoteDto
import com.example.core.notes.domain.notes.NoteId
import com.example.core.notes.domain.notes.NoteNotFoundError
import com.example.infrastructure.jooq.generated.Tables.NOTES
import com.example.platform.bus.QueryHandler
import org.jooq.DSLContext

class GetNoteHandler(private val database: DSLContext) : QueryHandler<GetNote, NoteDto> {
    override fun handle(query: GetNote): NoteDto {
        val id = NoteId(query.noteId)
        return database
            .select(NOTES.ID, NOTES.NOTEBOOK_ID, NOTES.KIND, NOTES.BODY, NOTES.CREATED_AT)
            .from(NOTES)
            .where(NOTES.ID.eq(id.value))
            .fetchOne { (noteId, notebookId, kind, body, createdAt) ->
                NoteDto(
                    id = noteId.toString(),
                    notebookId = notebookId.toString(),
                    kind = kind,
                    body = body,
                    createdAt = createdAt.toInstant().toString(),
                )
            } ?: throw NoteNotFoundError(id)
    }
}
