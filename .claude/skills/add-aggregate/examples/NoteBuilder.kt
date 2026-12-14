package com.example.testsupport.core.notes.notes

import com.example.core.notes.domain.notebooks.NotebookId
import com.example.core.notes.domain.notes.Note
import com.example.core.notes.domain.notes.NoteId
import com.example.core.notes.domain.notes.NoteKinds
import com.example.testsupport.fixtures.PersistentBuilder
import com.example.testsupport.fixtures.RepositoryProvider
import com.example.testsupport.fixtures.ScenarioBuilder
import java.time.Instant

class NoteBuilder(
    private val notebookId: NotebookId = NotebookId(),
    repositories: RepositoryProvider? = null,
) : PersistentBuilder<Note>(repositories) {
    private var id: NoteId = NoteId()
    private var kind: NoteKinds = NoteKinds.Draft
    private var body: String = NoteExamples.draftBodies.one()
    private var createdAt: Instant = NoteExamples.timestamps.one()

    fun id(value: NoteId) = apply { id = value }

    fun draft(body: String = NoteExamples.draftBodies.one()) = apply {
        kind = NoteKinds.Draft
        this.body = body
    }

    fun pinned(body: String = NoteExamples.pinnedBodies.one()) = apply {
        kind = NoteKinds.Pinned
        this.body = body
    }

    fun body(value: String) = apply { body = value }

    fun createdAt(value: Instant) = apply { createdAt = value }

    override fun doBuild(): Note = Note.from(Note.Snapshot(id, notebookId, kind, body, createdAt))

    override fun doSave(value: Note) {
        repositories?.notes?.add(value)
    }
}

fun note(
    notebookId: NotebookId = NotebookId(),
    configure: NoteBuilder.() -> Unit = {},
): Note = NoteBuilder(notebookId).apply(configure).build()

fun ScenarioBuilder.note(
    notebookId: NotebookId,
    configure: NoteBuilder.() -> Unit = {},
): Note = NoteBuilder(notebookId, repositories).apply(configure).build()

fun ScenarioBuilder.draftNote(
    notebookId: NotebookId,
    body: String = NoteExamples.draftBodies.one(),
    configure: NoteBuilder.() -> Unit = {},
): Note =
    note(notebookId) {
        draft(body)
        configure()
    }

fun ScenarioBuilder.pinnedNote(
    notebookId: NotebookId,
    body: String = NoteExamples.pinnedBodies.one(),
    configure: NoteBuilder.() -> Unit = {},
): Note =
    note(notebookId) {
        pinned(body)
        configure()
    }
