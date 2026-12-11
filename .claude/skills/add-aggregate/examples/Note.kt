package com.example.core.notes.domain.notes

import com.example.core.notes.domain.notebooks.NotebookId
import com.example.platform.time.Clock
import java.time.Instant

class Note
private constructor(
    val id: NoteId,
    val notebookId: NotebookId,
    val kind: NoteKinds,
    val body: String,
    val createdAt: Instant,
) {
    fun snapshot() = Snapshot(id, notebookId, kind, body, createdAt)

    override fun equals(other: Any?) = other is Note && id == other.id

    override fun hashCode() = id.hashCode()

    override fun toString() =
        "Note(id=$id, notebookId=$notebookId, kind=$kind, bodyLength=${body.length})"

    data class Snapshot(
        val id: NoteId,
        val notebookId: NotebookId,
        val kind: NoteKinds,
        val body: String,
        val createdAt: Instant,
    )

    companion object {
        fun draft(notebookId: NotebookId, body: String): Note {
            if (body.isBlank()) throw EmptyNoteError()
            return Note(NoteId(), notebookId, NoteKinds.Draft, body, Clock.now())
        }

        fun from(snapshot: Snapshot) =
            Note(snapshot.id, snapshot.notebookId, snapshot.kind, snapshot.body, snapshot.createdAt)
    }
}
