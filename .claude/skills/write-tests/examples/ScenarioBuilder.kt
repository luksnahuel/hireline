package com.example.testsupport.fixtures

import com.example.core.notes.domain.notebooks.Notebook
import com.example.core.notes.domain.notebooks.NotebookId
import com.example.core.notes.domain.notebooks.Notebooks
import com.example.core.notes.domain.notes.Notes
import com.example.core.notes.infrastructure.repositories.JooqNotebooks
import com.example.core.notes.infrastructure.repositories.JooqNotes
import com.example.testsupport.core.notes.notebooks.MemoryNotebooks
import com.example.testsupport.core.notes.notes.MemoryNotes
import com.example.testsupport.core.notes.notes.NoteBuilder
import com.example.testsupport.core.notes.notes.NoteExamples
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger
import org.jooq.DSLContext

@DslMarker annotation class ScenarioDsl

@ScenarioDsl
abstract class PersistentBuilder<T>(protected val repositories: RepositoryProvider? = null) {
    private val afterBuild = mutableListOf<(T) -> Unit>()

    fun build(): T {
        val value = doBuild()
        if (repositories != null) {
            doSave(value)
        }
        afterBuild.forEach { it(value) }
        return value
    }

    protected abstract fun doBuild(): T

    protected abstract fun doSave(value: T)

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

class TestExamples<T>(private vararg val values: T) {
    private val index = AtomicInteger(0)

    init {
        require(values.isNotEmpty()) { "TestExamples requires at least one value" }
    }

    fun one(): T = values[Math.floorMod(index.getAndIncrement(), values.size)]
}

interface RepositoryProvider {
    val notebooks: Notebooks
    val notes: Notes
}

class MemoryRepositoryProvider : RepositoryProvider {
    override val notebooks = MemoryNotebooks()
    override val notes = MemoryNotes()
}

class JooqRepositoryProvider(database: DSLContext) : RepositoryProvider {
    override val notebooks = JooqNotebooks(database)
    override val notes = JooqNotes(database)
}

class ScenarioBuilder(val repositories: RepositoryProvider)

class NotebookBuilder(repositories: RepositoryProvider? = null) :
    PersistentBuilder<Notebook>(repositories) {
    private var id: NotebookId = NotebookId()
    private var createdAt: Instant = Instant.parse("2026-04-12T08:00:00Z")

    fun id(value: NotebookId) = apply { id = value }

    fun createdAt(value: Instant) = apply { createdAt = value }

    fun note(configure: NoteBuilder.() -> Unit = {}) = apply {
        child({ notebook -> NoteBuilder(notebook.id, repositories) }, configure)
    }

    fun draftNote(
        body: String = NoteExamples.draftBodies.one(),
        configure: NoteBuilder.() -> Unit = {},
    ) = apply {
        note {
            draft(body)
            configure()
        }
    }

    override fun doBuild(): Notebook = Notebook.from(Notebook.Snapshot(id, createdAt))

    override fun doSave(value: Notebook) {
        repositories?.notebooks?.add(value)
    }
}

fun notebook(configure: NotebookBuilder.() -> Unit = {}): Notebook =
    NotebookBuilder().apply(configure).build()

fun ScenarioBuilder.notebook(configure: NotebookBuilder.() -> Unit = {}): Notebook =
    NotebookBuilder(repositories).apply(configure).build()
