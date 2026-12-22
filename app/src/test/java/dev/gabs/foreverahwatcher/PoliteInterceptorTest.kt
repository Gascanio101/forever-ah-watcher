package dev.gabs.foreverahwatcher

import com.sun.net.httpserver.HttpServer
import dev.gabs.foreverahwatcher.data.network.PoliteInterceptor
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PoliteInterceptorTest {
    @Test
    fun burstOfFourForeverAhRequestsOverlapsInsteadOfSerializing() {
        val hits = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            hits.incrementAndGet()
            val body = """{"ok":true}""".toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.executor = Executors.newCachedThreadPool()
        server.start()
        try {
            val port = server.address.port
            val client = OkHttpClient.Builder()
                .dns(Dns { hostname ->
                    if (hostname == "forever-ah.com") Dns.SYSTEM.lookup("127.0.0.1") else Dns.SYSTEM.lookup(hostname)
                })
                .addNetworkInterceptor(PoliteInterceptor())
                .build()
            val pool = Executors.newFixedThreadPool(4)
            val started = System.nanoTime()
            val futures = (1..4).map {
                pool.submit {
                    client.newCall(
                        Request.Builder().url("http://forever-ah.com:$port/v1/houses").build(),
                    ).execute().use { response ->
                        assertTrue(response.isSuccessful)
                    }
                }
            }
            futures.forEach { it.get(5, TimeUnit.SECONDS) }
            val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
            pool.shutdownNow()
            assertEquals(4, hits.get())
            assertTrue("four-request burst should finish well under the old 1 req/s gate, took ${elapsedMs}ms", elapsedMs < 1_500L)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun unrelatedHostsSkipTheForeverAhLimiter() {
        val hits = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            hits.incrementAndGet()
            val body = "ok".toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val port = server.address.port
            val client = OkHttpClient.Builder()
                .addNetworkInterceptor(PoliteInterceptor())
                .build()
            client.newCall(Request.Builder().url("http://127.0.0.1:$port/health").build()).execute().use { response ->
                assertTrue(response.isSuccessful)
            }
            assertEquals(1, hits.get())
        } finally {
            server.stop(0)
        }
    }
}
