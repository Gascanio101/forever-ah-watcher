package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.data.network.PoliteInterceptor
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PoliteInterceptorTest {
    @Test
    fun burstOfFourForeverAhRequestsOverlapsInsteadOfSerializing() {
        TinyHttpServer().use { server ->
            val client = OkHttpClient.Builder()
                .dns(object : Dns {
                    override fun lookup(hostname: String): List<InetAddress> {
                        return if (hostname == "forever-ah.com") {
                            listOf(InetAddress.getByName("127.0.0.1"))
                        } else {
                            Dns.SYSTEM.lookup(hostname)
                        }
                    }
                })
                .addNetworkInterceptor(PoliteInterceptor())
                .build()
            val pool = Executors.newFixedThreadPool(4)
            val started = System.nanoTime()
            val futures = (1..4).map {
                pool.submit {
                    client.newCall(
                        Request.Builder().url("http://forever-ah.com:${server.port}/v1/houses").build(),
                    ).execute().use { response ->
                        assertTrue(response.isSuccessful)
                    }
                }
            }
            futures.forEach { it.get(5, TimeUnit.SECONDS) }
            val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
            pool.shutdownNow()
            assertEquals(4, server.hits.get())
            assertTrue(
                "four-request burst should finish well under the old 1 req/s gate, took ${elapsedMs}ms",
                elapsedMs < 1_500L,
            )
        }
    }

    @Test
    fun unrelatedHostsSkipTheForeverAhLimiter() {
        TinyHttpServer().use { server ->
            val client = OkHttpClient.Builder()
                .addNetworkInterceptor(PoliteInterceptor())
                .build()
            client.newCall(Request.Builder().url("http://127.0.0.1:${server.port}/health").build()).execute().use { response ->
                assertTrue(response.isSuccessful)
            }
            assertEquals(1, server.hits.get())
        }
    }
}

private class TinyHttpServer : AutoCloseable {
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val port: Int = server.localPort
    val hits = AtomicInteger()
    private val acceptor = thread(name = "tiny-http", isDaemon = true) {
        while (!server.isClosed) {
            val socket = try {
                server.accept()
            } catch (_: Exception) {
                break
            }
            thread(isDaemon = true) { handle(socket) }
        }
    }

    private fun handle(socket: Socket) {
        socket.use { client ->
            val reader = client.getInputStream().bufferedReader()
            while (true) {
                val line = reader.readLine() ?: return
                if (line.isEmpty()) break
            }
            hits.incrementAndGet()
            val body = "ok"
            val response = "HTTP/1.1 200 OK\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
            client.getOutputStream().write(response.toByteArray())
            client.getOutputStream().flush()
        }
    }

    override fun close() {
        server.close()
        acceptor.join(1_000)
    }
}
