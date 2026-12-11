package com.example.webapi

import com.example.core.notes.app.notes.CreateNote
import com.example.core.notes.app.notes.GetNote
import com.example.platform.bus.Bus
import com.example.webapi.models.CreateNoteRequest
import io.javalin.config.RoutesConfig
import io.javalin.http.Context
import io.javalin.http.HttpStatus
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class NotesController(private val bus: Bus) {
    fun registerRoutes(routes: RoutesConfig) {
        routes.post("/notebooks/{notebookId}/notes", ::createNote)
        routes.get("/notes/{id}", ::getNote)
    }

    private fun createNote(ctx: Context) {
        val request = createNoteRequestOf(ctx)
        val created = bus.send(CreateNote(ctx.pathParam("notebookId"), request.body))
        ctx.status(HttpStatus.CREATED).json(created)
    }

    private fun getNote(ctx: Context) {
        ctx.json(bus.ask(GetNote(ctx.pathParam("id"))))
    }

    private fun createNoteRequestOf(ctx: Context): CreateNoteRequest =
        try {
            Json.decodeFromString(CreateNoteRequest.serializer(), ctx.body())
        } catch (e: SerializationException) {
            throw InvalidBodyError(e)
        }
}
