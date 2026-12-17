package hireline.core.postings.app.postings

import hireline.core.postings.app.postings.models.IngestPostingsResultDto
import hireline.core.postings.domain.postings.EmbeddingVector
import hireline.core.postings.domain.postings.InvalidPostingError
import hireline.core.postings.domain.postings.Posting
import hireline.core.postings.domain.postings.PostingChanges
import hireline.core.postings.domain.postings.PostingChunk
import hireline.core.postings.domain.postings.PostingChunker
import hireline.core.postings.domain.postings.PostingDetails
import hireline.core.postings.domain.postings.Postings
import hireline.platform.bus.Command
import hireline.platform.bus.CommandHandler
import hireline.platform.embeddings.Embeddings
import hireline.platform.errors.UpstreamError
import org.slf4j.LoggerFactory

data class IngestPostings(
    val category: String = DEFAULT_CATEGORY,
    val maxPages: Int = DEFAULT_MAX_PAGES,
) : Command<IngestPostingsResultDto> {
    class Handler(
        private val feed: PostingFeed,
        private val postings: Postings,
        private val chunker: PostingChunker,
        private val embeddings: Embeddings,
    ) : CommandHandler<IngestPostings, IngestPostingsResultDto> {
        override fun handle(command: IngestPostings): IngestPostingsResultDto {
            validate(command)
            val items = deduplicate(feed.fetch(command.category, command.maxPages))
            val counters = BatchCounters()
            for (item in items) {
                counters.record(ingestOne(item))
            }
            return counters.toResult(fetched = items.size)
        }

        private fun validate(command: IngestPostings) {
            if (command.category.isBlank()) {
                throw InvalidPostingError("Ingest category must not be blank")
            }
            if (command.maxPages <= 0) {
                throw InvalidPostingError("Ingest maxPages must be positive: ${command.maxPages}")
            }
        }

        private fun deduplicate(items: List<FeedPosting>): List<FeedPosting> {
            val seen = HashSet<Pair<String, String>>(items.size)
            return items.filter { item ->
                item.externalId.isBlank() || seen.add(item.source to item.externalId)
            }
        }

        private fun ingestOne(item: FeedPosting): ItemOutcomes =
            try {
                val details = detailsOf(item)
                val existing =
                    if (item.source.isNotBlank() && item.externalId.isNotBlank()) {
                        postings.findByExternalId(item.source, item.externalId)
                    } else {
                        null
                    }
                if (existing == null) {
                    createPosting(item, details)
                } else {
                    updatePosting(existing, item, details)
                }
            } catch (e: InvalidPostingError) {
                log.warn(
                    "Skipping malformed posting {}/{}: {}",
                    item.source,
                    item.externalId,
                    e.message,
                )
                ItemOutcomes.Failed
            } catch (e: UpstreamError) {
                if (!e.isRetryable) throw e
                log.atWarn()
                    .setCause(e.cause)
                    .log(
                        "Transient embedding failure for posting {}/{}: {}",
                        item.source,
                        item.externalId,
                        e.message,
                    )
                ItemOutcomes.Failed
            }

        private fun createPosting(item: FeedPosting, details: PostingDetails): ItemOutcomes {
            val posting = Posting.create(item.source, item.externalId, details)
            val chunks = embedChunks(posting, item)
            postings.saveWithChunks(posting, chunks)
            return ItemOutcomes.Created
        }

        private fun updatePosting(
            existing: Posting,
            item: FeedPosting,
            details: PostingDetails,
        ): ItemOutcomes =
            when (existing.updateFrom(details)) {
                PostingChanges.Unchanged -> ItemOutcomes.Unchanged
                PostingChanges.MetadataUpdated -> {
                    postings.save(existing)
                    ItemOutcomes.Updated
                }
                PostingChanges.ContentChanged -> {
                    val chunks = embedChunks(existing, item)
                    postings.saveWithChunks(existing, chunks)
                    ItemOutcomes.Updated
                }
            }

        private fun embedChunks(posting: Posting, item: FeedPosting): List<PostingChunk> {
            val chunkTexts = chunker.chunk(item.title, item.company, item.sections)
            val embedded = embeddings.embed(chunkTexts)
            return chunkTexts.zip(embedded.embeddings).mapIndexed { index, (content, vector) ->
                PostingChunk.create(
                    postingId = posting.id,
                    chunkIndex = index,
                    content = content,
                    embeddingModel = embedded.model,
                    embedding = EmbeddingVector(vector.toFloatArray()),
                )
            }
        }

        private fun detailsOf(item: FeedPosting): PostingDetails =
            PostingDetails(
                title = item.title,
                company = item.company,
                publicUrl = item.publicUrl,
                description = item.renderedDescription(),
                remote = item.remote,
                remoteModality = item.remoteModality,
                countries = item.countries,
                lang = item.lang,
                seniority = item.seniority,
                modality = item.modality,
                tags = item.tags,
                minSalary = item.minSalary,
                maxSalary = item.maxSalary,
                publishedAt = item.publishedAt,
                contentHash = item.contentHash,
            )

        private enum class ItemOutcomes {
            Created,
            Updated,
            Unchanged,
            Failed,
        }

        private class BatchCounters {
            private var created = 0
            private var updated = 0
            private var unchanged = 0
            private var failed = 0

            fun record(outcome: ItemOutcomes) {
                when (outcome) {
                    ItemOutcomes.Created -> created++
                    ItemOutcomes.Updated -> updated++
                    ItemOutcomes.Unchanged -> unchanged++
                    ItemOutcomes.Failed -> failed++
                }
            }

            fun toResult(fetched: Int) =
                IngestPostingsResultDto(
                    fetched = fetched,
                    created = created,
                    updated = updated,
                    unchanged = unchanged,
                    failed = failed,
                )
        }

        private val log = LoggerFactory.getLogger(Handler::class.java)
    }

    companion object {
        const val DEFAULT_CATEGORY = "programming"
        const val DEFAULT_MAX_PAGES = 5
    }
}
