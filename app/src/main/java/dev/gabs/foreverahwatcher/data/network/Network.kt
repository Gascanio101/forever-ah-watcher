package dev.gabs.foreverahwatcher.data.network

import android.content.Context
import dev.gabs.foreverahwatcher.R
import dev.gabs.foreverahwatcher.data.api.ForeverAhApi
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.Cache
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response

private const val REQUEST_SPACING_MS = 1_000L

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
 * Keeps traffic to Forever AH near one request a second. Cache hits do not
 * pass through this network interceptor. Successful item icons are cached for
 * a day so the watchlist does not refetch them on every scroll.
 */
private class PoliteInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val host = chain.request().url.host
        if (host != "forever-ah.com" && host != "auctionhouse.tk.gg") {
            return chain.proceed(chain.request())
        }
        synchronized(lock) {
            val wait = nextAt - System.currentTimeMillis()
            if (wait > 0) Thread.sleep(wait)
            nextAt = System.currentTimeMillis() + REQUEST_SPACING_MS
        }
        val response = chain.proceed(chain.request())
        val path = chain.request().url.encodedPath
        if (!response.isSuccessful || !path.endsWith("/icon")) return response
        return response.newBuilder()
            .header("Cache-Control", "public, max-age=86400")
            .build()
    }

    companion object {
        private val lock = Any()
        private var nextAt = 0L
    }
}
