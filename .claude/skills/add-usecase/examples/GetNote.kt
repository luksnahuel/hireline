package com.example.core.notes.app.notes

import com.example.core.notes.app.notes.models.NoteDto
import com.example.platform.bus.Query

data class GetNote(val noteId: String) : Query<NoteDto>
