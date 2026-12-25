package hireline.http.controllers

import hireline.core.postings.app.postings.GetPosting
import hireline.core.postings.app.postings.GetPostings
import hireline.core.postings.app.postings.IngestPostings
import hireline.core.postings.app.postings.SearchPostings
import hireline.http.errors.InvalidBodyError
import hireline.http.requests.IngestPostingsRequest
import hireline.platform.bus.Bus
import io.javalin.config.RoutesConfig
import io.javalin.http.Context
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class PostingsController(private val bus: Bus) {
    fun registerRoutes(routes: RoutesConfig) {
        routes.post("/postings/ingest", ::ingest)
        routes.get("/postings", ::list)
        routes.get("/postings/search", ::search)
        routes.get("/postings/{id}", ::get)
    }

    private fun ingest(ctx: Context) {
        val request = ingestRequestOf(ctx)
        ctx.json(bus.send(IngestPostings(request.category, request.maxPages)))
    }

    private fun list(ctx: Context) {
        ctx.json(bus.ask(GetPostings))
    }

    private fun search(ctx: Context) {
        ctx.json(bus.ask(SearchPostings(ctx.queryParam("question").orEmpty())))
    }

    private fun get(ctx: Context) {
        ctx.json(bus.ask(GetPosting(ctx.pathParam("id"))))
    }

    private fun ingestRequestOf(ctx: Context): IngestPostingsRequest {
        val body = ctx.body()
        if (body.isBlank()) return IngestPostingsRequest()
        return try {
            Json.decodeFromString(IngestPostingsRequest.serializer(), body)
        } catch (e: SerializationException) {
            throw InvalidBodyError(e)
        }
    }
}
