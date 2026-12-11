package com.example.core.notes.app.notes

import com.example.core.notes.domain.notebooks.NotebookId
import com.example.core.notes.domain.notes.Note
import com.example.core.notes.domain.notes.Notes
import com.example.platform.bus.Command
import com.example.platform.bus.CommandHandler
import com.example.platform.bus.CreatedDto

data class CreateNote(val notebookId: String, val body: String) : Command<CreatedDto> {
    override fun toString() = "CreateNote(notebookId=$notebookId, bodyLength=${body.length})"

    class Handler(private val notes: Notes) : CommandHandler<CreateNote, CreatedDto> {
        override fun handle(command: CreateNote): CreatedDto {
            val note = Note.draft(NotebookId(command.notebookId), command.body)
            notes.add(note)
            return CreatedDto(note.id.toString())
        }
    }
}
