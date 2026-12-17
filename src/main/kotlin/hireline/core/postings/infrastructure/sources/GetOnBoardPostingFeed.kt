package hireline.core.postings.infrastructure.sources

import hireline.core.postings.app.postings.FeedPosting
import hireline.core.postings.app.postings.PostingFeed
import hireline.platform.errors.UpstreamError
import hireline.platform.errors.UpstreamRateLimitedError
import hireline.platform.errors.UpstreamTimeoutError
import hireline.platform.upstream.ProviderErrorMessage
import hireline.platform.upstream.RetryPolicy
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodyHandlers
import java.net.http.HttpTimeoutException
import java.time.Duration

class GetOnBoardPostingFeed(
    baseUrl: String = DEFAULT_BASE_URL,
    private val perPage: Int = DEFAULT_PER_PAGE,
    connectTimeout: Duration = DEFAULT_CONNECT_TIMEOUT,
    private val requestTimeout: Duration = DEFAULT_REQUEST_TIMEOUT,
    retryDelays: List<Duration> = DEFAULT_RETRY_DELAYS,
) : PostingFeed, AutoCloseable {
    private val normalizedBaseUrl = baseUrl.trim().trimEnd('/')
    private val http = HttpClient.newBuilder().connectTimeout(connectTimeout).build()
    private val retryPolicy = RetryPolicy(retryDelays)
    private val parser = GetOnBoardResponseParser()

    override fun fetch(category: String, maxPages: Int): List<FeedPosting> {
        val collected = mutableListOf<FeedPosting>()
        for (page in 1..maxPages) {
            val result = retryPolicy.execute { fetchPage(category, page) }
            if (result.postings.isEmpty()) break
            collected += result.postings
            if (page >= result.totalPages) break
        }
        return collected
    }

    override fun close() = http.close()

    private fun fetchPage(category: String, page: Int): GetOnBoardPage {
        val request = requestFor(category, page)
        val response = send(request)
        val status = response.statusCode()
        if (status != HTTP_OK) {
            throw errorFor(status, response.body())
        }
        return parser.parse(response.body())
    }

    private fun requestFor(category: String, page: Int): HttpRequest {
        val encodedCategory = URLEncoder.encode(category.trim(), Charsets.UTF_8).replace("+", "%20")
        val uri =
            URI(
                "$normalizedBaseUrl/api/v0/categories/$encodedCategory/jobs" +
                    "?per_page=$perPage&page=$page&$EXPAND_QUERY",
            )
        return HttpRequest.newBuilder(uri)
            .timeout(requestTimeout)
            .header("Accept", "application/json")
            .GET()
            .build()
    }

    private fun send(request: HttpRequest): HttpResponse<String> =
        try {
            http.send(request, BodyHandlers.ofString())
        } catch (e: HttpTimeoutException) {
            throw UpstreamTimeoutError(
                clientMessage = "Get on Board didn't answer in time",
                message = "Get on Board didn't answer in time: ${e.message}",
                cause = e,
            )
        } catch (e: IOException) {
            throw UpstreamError(
                clientMessage = "Get on Board could not be reached",
                message = "Get on Board could not be reached: ${e.message}",
                cause = e,
                isRetryable = true,
            )
        }

    private fun errorFor(status: Int, body: String): UpstreamError =
        if (status == TOO_MANY_REQUESTS) {
            UpstreamRateLimitedError(
                clientMessage = "Get on Board is temporarily rate limited",
                message =
                    ProviderErrorMessage("Get on Board rate-limited the request", body).format(),
            )
        } else {
            UpstreamError(
                clientMessage = "Get on Board failed",
                message = ProviderErrorMessage("Get on Board answered $status", body).format(),
                isRetryable = status in SERVER_ERROR_RANGE,
            )
        }

    companion object {
        const val DEFAULT_BASE_URL = "https://www.getonbrd.com"
        const val DEFAULT_PER_PAGE = 100
        val DEFAULT_CONNECT_TIMEOUT: Duration = Duration.ofSeconds(10)
        val DEFAULT_REQUEST_TIMEOUT: Duration = Duration.ofSeconds(30)
        val DEFAULT_RETRY_DELAYS: List<Duration> =
            listOf(Duration.ofMillis(500), Duration.ofSeconds(2))
        private const val HTTP_OK = 200
        private const val TOO_MANY_REQUESTS = 429
        private val SERVER_ERROR_RANGE = 500..599
        private const val EXPAND_QUERY =
            "expand%5B%5D=company&expand%5B%5D=seniority&expand%5B%5D=tags&expand%5B%5D=modality"
    }
}
