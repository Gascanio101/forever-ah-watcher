package dev.gabs.foreverahwatcher.data.api

import dev.gabs.foreverahwatcher.domain.AuctionSnapshot
import dev.gabs.foreverahwatcher.domain.HistoryRange
import dev.gabs.foreverahwatcher.domain.HistorySeries
import dev.gabs.foreverahwatcher.domain.House
import dev.gabs.foreverahwatcher.domain.ItemStats
import dev.gabs.foreverahwatcher.domain.ItemSummary
import dev.gabs.foreverahwatcher.domain.historyWindow
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

data class HousesDocument(val raw: String, val houses: List<House>)

/**
 * Live JSON is served at [BASE_URL]/v1. `https://forever-ah.com/api/` is the
 * human docs page; `https://forever-ah.com/api/v1/houses` returns 404.
 * Paths take the numeric `house_key`, not the website slug (`eu-110`).
 */
class ForeverAhApi(
    private val client: OkHttpClient,
    private val baseUrl: String = BASE_URL,
) {
    suspend fun fetchHouses(): HousesDocument {
        val raw = getText("/v1/houses")
        return HousesDocument(raw = raw, houses = parseHouses(parseJsonBody(raw)))
    }

    suspend fun searchItems(query: String): List<ItemSummary> {
        val trimmed = query.trim().take(64)
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.length < 2 && trimmed.any { !it.isDigit() }) return emptyList()
        return parseItems(getElement(itemSearchUrl(baseUrl, trimmed)))
    }

    suspend fun item(itemId: Long): ItemSummary? {
        return parseItemDetails(getElement("/v1/items/$itemId"))
    }

    /**
     * One page of the house market table. Forever AH pages with `limit` and
     * `offset`. A full house is a few thousand listed items, so 200 per page
     * keeps a house at roughly 38 pages instead of 76.
     */
    suspend fun marketPage(houseKey: Int, limit: Int = MARKET_PAGE_SIZE, offset: Int = 0): MarketPage {
        val safeLimit = limit.coerceIn(1, MARKET_PAGE_SIZE)
        val safeOffset = offset.coerceAtLeast(0)
        return parseMarketPage(getElement("/v1/houses/$houseKey/market?limit=$safeLimit&offset=$safeOffset"))
    }

    suspend fun auctions(houseKey: Int, itemId: Long): AuctionSnapshot {
        val first = auctionPage(houseKey, itemId, limit = 2000)
        if (first.complete) return first
        val second = auctionPage(houseKey, itemId, limit = 8000)
        return if (second.lots.size >= first.lots.size) second else first
    }

    /** Smallest current buyout from `GET /v1/houses/{key}/items/{id}/latest`, or null when unlisted. */
    suspend fun latestMin(houseKey: Int, itemId: Long): Long? {
        return parseLatestMin(getElement("/v1/houses/$houseKey/items/$itemId/latest"))
    }

    suspend fun latest(houseKey: Int, itemId: Long): Pair<Long?, String?> {
        val element = getElement("/v1/houses/$houseKey/items/$itemId/latest")
        return parseLatestMin(element) to parseLatestTs(element)
    }

    /**
     * Batch quotes from `GET /v1/houses/{key}/market?ids=1,2,3`.
     * One request covers a chunk of watched items, including the 14-day market value.
     */
    suspend fun market(houseKey: Int, itemIds: List<Long>): dev.gabs.foreverahwatcher.domain.MarketBatch {
        if (itemIds.isEmpty()) return dev.gabs.foreverahwatcher.domain.MarketBatch(null, emptyMap())
        val ids = itemIds.distinct().joinToString(",")
        return parseMarketBatch(getElement("/v1/houses/$houseKey/market?ids=$ids"))
    }

    suspend fun stats(houseKey: Int, itemId: Long): ItemStats {
        return parseStats(getElement("/v1/houses/$houseKey/items/$itemId/stats"))
    }

    suspend fun historyHourly(houseKey: Int, itemId: Long, now: Instant = Instant.now()): HistorySeries {
        val to = now.truncatedTo(ChronoUnit.MINUTES)
        val from = to.minus(6, ChronoUnit.HOURS)
        return parseHistory(getElement(historyUrl(baseUrl, houseKey, itemId, "hour", from, to)))
    }

    /**
     * Price history for the chart. Hourly for 24h, 7d, and 30d. Daily for All,
     * because hourly history is rejected past 62 days.
     */
    suspend fun history(
        houseKey: Int,
        itemId: Long,
        range: HistoryRange,
        now: Instant = Instant.now(),
    ): HistorySeries {
        val window = historyWindow(range, now)
        return parseHistory(getElement(historyUrl(baseUrl, houseKey, itemId, window.resolution, window.from, window.to)))
    }

    fun iconUrl(itemId: Long): String = "$baseUrl/v1/items/$itemId/icon"

    private suspend fun auctionPage(houseKey: Int, itemId: Long, limit: Int): AuctionSnapshot {
        return parseAuctions(getElement("/v1/houses/$houseKey/items/$itemId/auctions?limit=$limit"))
    }

    private suspend fun getElement(path: String) = getElement(url(path))

    private suspend fun getElement(url: HttpUrl) = withContext(Dispatchers.IO) {
        parseJsonBody(getText(url))
    }

    private fun url(path: String): HttpUrl {
        return try {
            (baseUrl + path).toHttpUrl()
        } catch (e: IllegalArgumentException) {
            throw ForeverAhException("Bad request URL", cause = e)
        }
    }

    private suspend fun getText(path: String): String = getText(url(path))

    /**
     * Bounded retry budget: at most 4 attempts, short linear backoff on IO
     * failures (1s, 2s, 3s = 6s total) and `Retry-After` capped at 10s, so one
     * transient 503 can never stall a call for minutes.
     */
    private suspend fun getText(url: HttpUrl): String {
        var last: ForeverAhException? = null
        repeat(4) { attempt ->
            val result = try {
                withContext(Dispatchers.IO) {
                    val request = Request.Builder()
                        .url(url)
                        .header("Accept", "application/json")
                        .header("Cache-Control", "no-store")
                        .build()
                    client.newCall(request).execute().use { response ->
                        HttpResult(
                            code = response.code,
                            retryAfter = response.header("Retry-After"),
                            text = response.body?.string().orEmpty(),
                        )
                    }
                }
            } catch (e: java.io.IOException) {
                last = ForeverAhException("Forever AH timed out or could not be reached", retryable = true, cause = e)
                if (attempt == 3) throw last!!
                delay(1_000L * (attempt + 1))
                null
            }
            if (result != null) {
                if (result.code in 200..299) return result.text
                val retryable = result.code == 429 || result.code == 503
                last = ForeverAhException(parseApiError(result.text, result.code), retryable)
                if (!retryable || attempt == 3) throw last!!
                val seconds = result.retryAfter?.toLongOrNull() ?: (2L + attempt)
                delay((seconds.coerceIn(1L, 10L) + 1) * 1000)
            }
        }
        throw last ?: ForeverAhException("Request failed", retryable = true)
    }

    private data class HttpResult(val code: Int, val retryAfter: String?, val text: String)

    companion object {
        const val BASE_URL = "https://forever-ah.com"
        const val USER_AGENT = "ForeverAHWatcher/1.0 (dev.gabs.foreverahwatcher)"
        const val MARKET_PAGE_SIZE = 200
    }
}

internal fun historyUrl(
    baseUrl: String,
    houseKey: Int,
    itemId: Long,
    resolution: String,
    from: Instant,
    to: Instant,
): HttpUrl {
    return baseUrl.toHttpUrl().newBuilder()
        .addPathSegments("v1/houses/$houseKey/items/$itemId/history")
        .addQueryParameter("resolution", resolution)
        .addQueryParameter("from", from.toString())
        .addQueryParameter("to", to.toString())
        .build()
}

/** Search URL. Spaces are `%20`, matching a normal query string rather than a form `+`. */
internal fun itemSearchUrl(baseUrl: String, query: String): HttpUrl {
    return baseUrl.toHttpUrl().newBuilder()
        .addPathSegments("v1/items/search")
        .addQueryParameter("q", query.trim().take(64))
        .addQueryParameter("limit", "25")
        .build()
}
