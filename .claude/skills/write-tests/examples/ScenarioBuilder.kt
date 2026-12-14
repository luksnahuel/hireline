package com.example.testsupport

import com.example.core.notes.domain.notebooks.Notebook
import com.example.core.notes.domain.notebooks.NotebookId
import com.example.core.notes.domain.notes.Note
import com.example.core.notes.domain.notes.NoteKinds
import java.time.Instant

abstract class PersistentBuilder<T>(private val persist: ((T) -> Unit)? = null) {
    private val afterBuild = mutableListOf<(T) -> Unit>()

    protected abstract fun create(): T

    fun build(): T {
        val value = create()
        persist?.invoke(value)
        afterBuild.forEach { it(value) }
        return value
    }

    protected fun <C, B : PersistentBuilder<C>> child(
        createChild: (T) -> B,
        configure: B.() -> Unit = {},
    ) {
        afterBuild += { parent ->
            val childBuilder = createChild(parent)
            childBuilder.configure()
            childBuilder.build()
        }
    }
}

class NotebookBuilder(
    persist: ((Notebook) -> Unit)? = null,
    private val persistNote: ((Note) -> Unit)? = null,
) : PersistentBuilder<Notebook>(persist) {
    var id: NotebookId = NotebookId()
    var createdAt: Instant = Instant.parse("2026-04-12T08:00:00Z")

    fun note(body: String = NoteExamples.ARCHITECTURE_SUMMARY, configure: NoteBuilder.() -> Unit = {}) {
        child({ notebook -> NoteBuilder(notebook.id, persistNote) }) {
            this.body = body
            configure()
        }
    }

    override fun create(): Notebook = Notebook.from(Notebook.Snapshot(id, createdAt))
}

class ScenarioBuilder(private val repositories: NoteRepositories) {
    fun notebook(configure: NotebookBuilder.() -> Unit = {}): Notebook =
        NotebookBuilder(
                persist = repositories.notebooks::add,
                persistNote = repositories.notes::add,
            )
            .apply(configure)
            .build()

    fun note(
        notebookId: NotebookId,
        kind: NoteKinds = NoteKinds.Draft,
        configure: NoteBuilder.() -> Unit = {},
    ): Note =
        NoteBuilder(notebookId, persist = repositories.notes::add)
            .apply {
                this.kind = kind
                configure()
            }
            .build()
}
