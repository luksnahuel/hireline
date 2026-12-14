package com.example.testsupport

import com.example.core.notes.domain.notebooks.NotebookId
import com.example.core.notes.domain.notes.Note
import com.example.core.notes.domain.notes.NoteId
import com.example.core.notes.domain.notes.NoteKinds
import java.time.Instant

class NoteBuilder(
    var notebookId: NotebookId = NotebookId(),
    persist: ((Note) -> Unit)? = null,
) : PersistentBuilder<Note>(persist) {
    var id: NoteId = NoteId()
    var kind: NoteKinds = NoteKinds.Draft
    var body: String = NoteExamples.ARCHITECTURE_SUMMARY
    var createdAt: Instant = NoteExamples.DEFAULT_CREATED_AT

    override fun create(): Note = Note.from(Note.Snapshot(id, notebookId, kind, body, createdAt))
}
