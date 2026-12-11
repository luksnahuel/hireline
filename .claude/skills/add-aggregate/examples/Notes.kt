package com.example.core.notes.domain.notes

interface Notes {
    fun add(note: Note)

    fun findBy(id: NoteId): Note?

    fun get(id: NoteId): Note = findBy(id) ?: throw NoteNotFoundError(id)
}
