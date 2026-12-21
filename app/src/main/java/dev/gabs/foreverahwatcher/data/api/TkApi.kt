package dev.gabs.foreverahwatcher.data.api

import dev.gabs.foreverahwatcher.domain.TkItemHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Public JSON from https://auctionhouse.tk.gg. Docs: https://auctionhouse.tk.gg/data/.
 * Market keys are `{region}-2-{houseId}`, for example `eu-2-110`.
 */
class TkApi(
    private val client: OkHttpClient,
    private val baseUrl: String = BASE_URL,
) {
    suspend fun markets(): List<String> {
        val body = getText("/api/markets") ?: throw ForeverAhException("auctionhouse.tk.gg returned no market list")
        return parseTkMarkets(parseJsonBody(body, source = "auctionhouse.tk.gg"))
    }

    /** One house overview. Used to refresh every watched item with a single request. */
    suspend fun overview(marketKey: String): dev.gabs.foreverahwatcher.domain.TkOverview {
        val body = getText("/api/m/$marketKey", allowNotFound = true) ?: throw TkNotFoundException(marketKey)
        return parseTkOverview(parseJsonBody(body, source = "auctionhouse.tk.gg"), marketKey)
    }

    /**
     * Hourly flow, order book, and daily candles. [hours] is 1 to 720.
     * A 404 means the market is unknown. An item with no listings still returns 200
     * and an empty series.
     */
    suspend fun itemHistory(marketKey: String, itemId: Long, hours: Int = 24): TkItemHistory {
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegments("api/m/$marketKey/item/$itemId")
            .addQueryParameter("hours", hours.coerceIn(1, 720).toString())
            .build()
        val body = getText(url.toString(), allowNotFound = true)
            ?: throw TkNotFoundException(marketKey)
        return withContext(Dispatchers.IO) {
            parseTkItemHistory(parseJsonBody(body, source = "auctionhouse.tk.gg"), marketKey, itemId)
        }
    }

    suspend fun itemHistoryRaw(marketKey: String, itemId: Long, hours: Int = 24): Pair<String, TkItemHistory> {
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegments("api/m/$marketKey/item/$itemId")
            .addQueryParameter("hours", hours.coerceIn(1, 720).toString())
            .build()
        val body = getText(url.toString(), allowNotFound = true)
            ?: throw TkNotFoundException(marketKey)
        val parsed = withContext(Dispatchers.IO) {
            parseTkItemHistory(parseJsonBody(body, source = "auctionhouse.tk.gg"), marketKey, itemId)
        }
        return body to parsed
    }

    private suspend fun getText(pathOrUrl: String, allowNotFound: Boolean = false): String? {
        val url = if (pathOrUrl.startsWith("http")) pathOrUrl else baseUrl + pathOrUrl
        var last: ForeverAhException? = null
        repeat(3) { attempt ->
            val result = withContext(Dispatchers.IO) {
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .header("Cache-Control", "no-store")
                    .build()
                client.newCall(request).execute().use { response ->
                    HttpResult(response.code, response.header("Retry-After"), response.body?.string().orEmpty())
                }
            }
            if (result.code in 200..299) return result.text
            if (allowNotFound && result.code == 404) return null
            val retryable = result.code == 429 || result.code == 503
            last = ForeverAhException(parseApiError(result.text, result.code), retryable)
            if (!retryable || attempt == 2) throw last
            val seconds = result.retryAfter?.toLongOrNull() ?: 2L
            delay((seconds.coerceIn(1, 30) + 1) * 1000)
        }
        throw last ?: ForeverAhException("Request failed", retryable = true)
    }

    private data class HttpResult(val code: Int, val retryAfter: String?, val text: String)

    companion object {
        const val BASE_URL = "https://auctionhouse.tk.gg"
    }
}

class TkNotFoundException(val marketKey: String) : Exception("auctionhouse.tk.gg has no market $marketKey")

internal fun parseJsonBody(body: String, source: String): kotlinx.serialization.json.JsonElement {
    val trimmed = body.trim()
    if (trimmed.isEmpty()) throw ForeverAhException("$source returned an empty response")
    return try {
        kotlinx.serialization.json.Json.parseToJsonElement(trimmed)
    } catch (_: Exception) {
        throw ForeverAhException("$source sent a response the app couldn't read")
    }
}
