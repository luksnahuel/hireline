package com.example.core.notes.domain.notes

import com.example.core.sharedkernel.Id
import java.util.UUID

class NoteId : Id {
    constructor() : super()

    constructor(raw: String) : super(raw)

    constructor(value: UUID) : super(value)
}
