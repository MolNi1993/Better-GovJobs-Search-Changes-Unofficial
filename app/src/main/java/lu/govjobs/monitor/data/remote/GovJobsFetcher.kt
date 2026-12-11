package lu.govjobs.monitor.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import lu.govjobs.monitor.BuildConfig
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/** A page that was loaded and parsed into a Jsoup document. */
data class FetchedPage(
    val requestedUrl: String,
    val finalUrl: String,
    val httpStatus: Int,
    val attempts: Int,
    val document: Document
)

/** Raised when a page could not be loaded after all retries. */
class PageFetchException(
    val url: String,
    val attempts: Int,
    val kind: Kind,
    message: String,
    cause: Throwable? = null
) : IOException(message, cause) {
    enum class Kind { NO_NETWORK, DNS, TIMEOUT, HTTP, EMPTY, OTHER }
}

/**
 * Loads GovJobs result and detail pages over plain HTTP. No WebView: GovJobs renders its results
 * server side, so the HTML can be parsed directly.
 *
 * Crawling is sequential and polite; failures are retried up to [MAX_ATTEMPTS] times with
 * exponential backoff before the caller aborts the scan.
 */
class GovJobsFetcher(
    private val client: OkHttpClient = defaultClient()
) {

    suspend fun fetch(
        url: String,
        onRetry: suspend (attempt: Int, delayMs: Long, reason: String) -> Unit = { _, _, _ -> }
    ): FetchedPage = withContext(Dispatchers.IO) {
        var lastError: PageFetchException? = null
        for (attempt in 1..MAX_ATTEMPTS) {
            try {
                return@withContext attemptFetch(url, attempt)
            } catch (e: PageFetchException) {
                lastError = e
                if (attempt == MAX_ATTEMPTS) break
                val backoff = BASE_BACKOFF_MS * (1L shl (attempt - 1))
                onRetry(attempt, backoff, e.message ?: e.kind.name)
                delay(backoff)
            }
        }
        throw lastError ?: PageFetchException(url, MAX_ATTEMPTS, PageFetchException.Kind.OTHER, "Unknown error")
    }

    private suspend fun attemptFetch(url: String, attempt: Int): FetchedPage {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml")
            .header("Accept-Language", "fr-LU,fr;q=0.9,de;q=0.8,en;q=0.7")
            .get()
            .build()
        try {
            client.newCall(request).await().use { response ->
                if (!response.isSuccessful) {
                    throw PageFetchException(
                        url, attempt, PageFetchException.Kind.HTTP,
                        "HTTP ${response.code} ${response.message}"
                    )
                }
                val body = response.body
                    ?: throw PageFetchException(url, attempt, PageFetchException.Kind.EMPTY, "Response without body")
                val finalUrl = response.request.url.toString()
                val stream = body.byteStream()
                // charsetName = null lets Jsoup honour the meta charset / BOM of the document.
                val document = Jsoup.parse(stream, null, finalUrl)
                if (document.body().children().isEmpty()) {
                    throw PageFetchException(url, attempt, PageFetchException.Kind.EMPTY, "Empty page received")
                }
                return FetchedPage(url, finalUrl, response.code, attempt, document)
            }
        } catch (e: PageFetchException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnknownHostException) {
            throw PageFetchException(url, attempt, PageFetchException.Kind.DNS, "DNS lookup failed", e)
        } catch (e: SocketTimeoutException) {
            throw PageFetchException(url, attempt, PageFetchException.Kind.TIMEOUT, "Timeout", e)
        } catch (e: IOException) {
            throw PageFetchException(url, attempt, PageFetchException.Kind.OTHER, e.message ?: "Network error", e)
        } catch (e: Exception) {
            throw PageFetchException(url, attempt, PageFetchException.Kind.OTHER, e.message ?: "Unexpected error", e)
        }
    }

    companion object {
        const val MAX_ATTEMPTS = 3
        const val BASE_BACKOFF_MS = 1000L
        private val USER_AGENT =
            "GovJobsUnofficial/${BuildConfig.VERSION_NAME} (Android; independent job-offer monitor)"

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            // A single connection is plenty: the crawl is intentionally sequential.
            .dispatcher(okhttp3.Dispatcher().apply { maxRequests = 2; maxRequestsPerHost = 2 })
            .build()
    }
}

/** Suspends until the response arrives; cancelling the coroutine cancels the HTTP call at once. */
private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { runCatching { cancel() } }
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) {
            if (cont.isActive) cont.resume(response) else response.close()
        }

        override fun onFailure(call: Call, e: java.io.IOException) {
            if (cont.isActive) cont.resumeWithException(e)
        }
    })
}
