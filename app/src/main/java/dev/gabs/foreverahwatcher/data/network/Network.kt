package dev.gabs.foreverahwatcher.data.network

import android.content.Context
import dev.gabs.foreverahwatcher.R
import dev.gabs.foreverahwatcher.data.api.ForeverAhApi
import java.io.File
import java.util.concurrent.Semaphore
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import java.util.concurrent.TimeUnit
import okhttp3.Cache
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response

private const val MAX_IN_FLIGHT = 4
private const val BUCKET_CAPACITY = 4.0
private const val REFILL_PER_SEC = 4.0
private const val MAX_PARK_MS = 2_000L

fun createOkHttp(context: Context): OkHttpClient {
    val cacheDir = File(context.cacheDir, "http")
    val anchors = listOf(
        R.raw.isrg_root_x1,
        R.raw.isrg_root_x2,
        R.raw.isrg_root_ye,
        R.raw.gts_root_r4,
        R.raw.globalsign_root_ca,
    ).flatMap { id ->
        context.resources.openRawResource(id).use { x509Certificates(it) }
    }
    return OkHttpClient.Builder()
        .cache(Cache(cacheDir, 40L * 1024L * 1024L))
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(90, TimeUnit.SECONDS)
        .trustSystemAnd(anchors)
        .addInterceptor(UserAgentInterceptor())
        .addNetworkInterceptor(PoliteInterceptor())
        .build()
}

private class UserAgentInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val existing = chain.request().header("User-Agent")
        val request = if (existing.isNullOrBlank()) {
            chain.request().newBuilder()
                .header("User-Agent", ForeverAhApi.USER_AGENT)
                .build()
        } else {
            chain.request()
        }
        return chain.proceed(request)
    }
}

/**
 * Bounds Forever AH traffic with at most [MAX_IN_FLIGHT] concurrent requests and a
 * token bucket (burst [BUCKET_CAPACITY], refill [REFILL_PER_SEC]/s). Threads only park
 * when the bucket is empty, so parallel fallback fetches overlap instead of being
 * serialized to one request per second. Cache hits never reach this interceptor.
 * Successful item icons are cached for a day so the watchlist does not refetch them.
 */
internal class PoliteInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val host = request.url.host
        if (host != "forever-ah.com" && host != "auctionhouse.tk.gg") {
            return chain.proceed(request)
        }
        inFlight.acquire()
        try {
            awaitToken()
            val response = chain.proceed(request)
            val path = request.url.encodedPath
            if (!response.isSuccessful || !path.endsWith("/icon")) return response
            return response.newBuilder()
                .header("Cache-Control", "public, max-age=86400")
                .build()
        } finally {
            inFlight.release()
        }
    }

    private fun awaitToken() {
        bucketLock.withLock {
            while (true) {
                val now = System.nanoTime()
                val elapsedSec = (now - lastRefillNanos).coerceAtLeast(0L) / 1_000_000_000.0
                if (elapsedSec > 0.0) {
                    tokens = (tokens + elapsedSec * REFILL_PER_SEC).coerceAtMost(BUCKET_CAPACITY)
                    lastRefillNanos = now
                }
                if (tokens >= 1.0) {
                    tokens -= 1.0
                    return
                }
                val waitMs = (((1.0 - tokens) / REFILL_PER_SEC) * 1000.0)
                    .toLong()
                    .coerceIn(1L, MAX_PARK_MS)
                bucketReady.await(waitMs, TimeUnit.MILLISECONDS)
            }
        }
    }

    companion object {
        private val inFlight = Semaphore(MAX_IN_FLIGHT)
        private val bucketLock = ReentrantLock()
        private val bucketReady = bucketLock.newCondition()
        private var tokens = BUCKET_CAPACITY
        private var lastRefillNanos = System.nanoTime()
    }
}
