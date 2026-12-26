package hireline

import hireline.core.chat.app.conversations.GetConversation
import hireline.core.chat.app.conversations.StartConversation
import hireline.core.chat.app.messages.GroundedAnswers
import hireline.core.chat.app.messages.Regenerate
import hireline.core.chat.app.messages.SendMessage
import hireline.core.chat.domain.conversations.Conversations
import hireline.core.chat.domain.messages.Messages
import hireline.core.chat.infrastructure.postings.StoredPostingSearch
import hireline.core.chat.infrastructure.queries.GetConversationHandler
import hireline.core.chat.infrastructure.repositories.JooqConversations
import hireline.core.chat.infrastructure.repositories.JooqMessages
import hireline.core.postings.app.postings.GetPosting
import hireline.core.postings.app.postings.GetPostings
import hireline.core.postings.app.postings.IngestPostings
import hireline.core.postings.app.postings.PostingFeed
import hireline.core.postings.app.postings.SearchPostings
import hireline.core.postings.domain.postings.PostingChunker
import hireline.core.postings.domain.postings.Postings
import hireline.core.postings.infrastructure.queries.GetPostingHandler
import hireline.core.postings.infrastructure.queries.GetPostingsHandler
import hireline.core.postings.infrastructure.queries.SearchPostingsHandler
import hireline.core.postings.infrastructure.repositories.JooqPostings
import hireline.core.postings.infrastructure.sources.GetOnBoardClient
import hireline.core.postings.infrastructure.sources.GetOnBoardPostingFeed
import hireline.http.HttpApi
import hireline.platform.bus.Bus
import hireline.platform.embeddings.Embeddings
import hireline.platform.embeddings.openai.OpenAiEmbeddingsClient
import hireline.platform.llm.ChatClient
import hireline.platform.llm.chatcompletions.ChatCompletionsClient
import hireline.startup.Database
import hireline.startup.Migrations
import hireline.startup.Settings
import org.jooq.DSLContext
import org.slf4j.LoggerFactory

class HirelineApp private constructor(private val httpApi: HttpApi) : AutoCloseable {
    fun port(): Int = httpApi.port()

    fun stop() = httpApi.stop()

    override fun close() = stop()

    companion object {
        fun start(settings: Settings): HirelineApp {
            log.info("Starting with {}", settings)
            val resources = mutableListOf<AutoCloseable>()
            try {
                val database = Database(settings.database).also(resources::add)
                val chatClient = ChatCompletionsClient(settings.llm).also(resources::add)
                val embeddingsClient =
                    OpenAiEmbeddingsClient(settings.embeddings).also(resources::add)
                val getOnBoardClient =
                    GetOnBoardClient(
                            baseUrl =
                                settings.getOnBoard.baseUrl ?: GetOnBoardClient.DEFAULT_BASE_URL,
                            perPage =
                                settings.getOnBoard.perPage ?: GetOnBoardClient.DEFAULT_PER_PAGE,
                            connectTimeout =
                                settings.getOnBoard.connectTimeout
                                    ?: GetOnBoardClient.DEFAULT_CONNECT_TIMEOUT,
                            requestTimeout =
                                settings.getOnBoard.requestTimeout
                                    ?: GetOnBoardClient.DEFAULT_REQUEST_TIMEOUT,
                        )
                        .also(resources::add)
                val postingFeed =
                    GetOnBoardPostingFeed(
                        fetchPage = getOnBoardClient::fetchPage,
                        retryDelays =
                            settings.getOnBoard.retryDelays
                                ?: GetOnBoardPostingFeed.DEFAULT_RETRY_DELAYS,
                    )

                database.waitUntilReady()
                Migrations(database.dataSource).run()

                val bus =
                    wireBus(
                        conversations = JooqConversations(database.dsl),
                        messages = JooqMessages(database.dsl),
                        chatClient = chatClient,
                        postings = JooqPostings(database.dsl),
                        postingFeed = postingFeed,
                        embeddings = embeddingsClient,
                        database = database.dsl,
                    )

                val httpApi =
                    HttpApi(
                            dataSource = database.dataSource,
                            bus = bus,
                            heartbeatInterval = settings.http.heartbeatInterval,
                            onStopped = { closeAll(resources) },
                        )
                        .start(settings.http.port)
                return HirelineApp(httpApi)
            } catch (e: Exception) {
                closeAll(resources)
                throw e
            }
        }

        fun wireBus(
            conversations: Conversations,
            messages: Messages,
            chatClient: ChatClient,
            postings: Postings,
            postingFeed: PostingFeed,
            embeddings: Embeddings,
            database: DSLContext,
        ): Bus {
            val bus = Bus()
            bus.register(StartConversation::class, StartConversation.Handler(conversations))
            val postingSearch = StoredPostingSearch(bus)
            val groundedAnswers = GroundedAnswers(postingSearch, chatClient)
            bus.register(SendMessage::class, SendMessage.Handler(messages, groundedAnswers))
            bus.register(
                Regenerate::class,
                Regenerate.Handler(conversations, messages, groundedAnswers),
            )
            bus.register(GetConversation::class, GetConversationHandler(database))
            bus.register(
                IngestPostings::class,
                IngestPostings.Handler(postingFeed, postings, PostingChunker(), embeddings),
            )
            bus.register(GetPostings::class, GetPostingsHandler(database))
            bus.register(GetPosting::class, GetPostingHandler(database))
            bus.register(SearchPostings::class, SearchPostingsHandler(database, embeddings))
            return bus
        }

        private fun closeAll(resources: List<AutoCloseable>) {
            for (resource in resources.asReversed()) {
                runCatching { resource.close() }
                    .onFailure { error ->
                        log.warn("Failed to close {}", resource.javaClass.simpleName, error)
                    }
            }
        }

        private val log = LoggerFactory.getLogger(HirelineApp::class.java)
    }
}
