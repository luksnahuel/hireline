package com.example.testsupport.core.notes.notes

import com.example.core.notes.domain.notes.Note
import com.example.core.notes.domain.notes.NoteId
import com.example.core.notes.domain.notes.Notes

class MemoryNotes : Notes {
    private val records = LinkedHashMap<NoteId, Note.Snapshot>()

    override fun add(note: Note) {
        val snapshot = note.snapshot()
        records[snapshot.id] = snapshot
    }

    override fun findBy(id: NoteId): Note? = records[id]?.let(Note::from)
}
