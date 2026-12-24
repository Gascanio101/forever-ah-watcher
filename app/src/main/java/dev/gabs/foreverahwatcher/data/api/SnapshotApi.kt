package dev.gabs.foreverahwatcher.data.api

import dev.gabs.foreverahwatcher.data.HouseSnapshot
import dev.gabs.foreverahwatcher.data.SnapshotManifest
import dev.gabs.foreverahwatcher.data.parseHouseSnapshot
import dev.gabs.foreverahwatcher.data.parseSnapshotManifest
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class SnapshotApi(
    private val client: OkHttpClient,
    private val manifestUrl: String = MANIFEST_URL,
    private val fileBaseUrl: String = FILE_BASE_URL,
) {
    /**
     * No `Cache-Control: no-cache` here on purpose: OkHttp's disk cache must be free to
     * revalidate with ETag/Last-Modified and answer `304 Not Modified`.
     */
    suspend fun fetchManifest(): SnapshotManifest = withContext(Dispatchers.IO) {
        val text = getBytes(manifestUrl).toString(Charsets.UTF_8)
        withContext(Dispatchers.Default) {
            parseSnapshotManifest(parseJsonBody(text))
        }
    }

    suspend fun fetchSnapshot(
        fileName: String,
        onBytes: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
    ): HouseSnapshot = withContext(Dispatchers.IO) {
        val bytes = getBytes(fileUrl(fileName), onBytes)
        val text = decodeSnapshotBytes(bytes)
        withContext(Dispatchers.Default) {
            parseHouseSnapshot(parseJsonBody(text))
        }
    }

    fun fileUrl(fileName: String): String {
        val trimmed = fileName.trim().trimStart('/')
        return fileBaseUrl.trimEnd('/') + "/" + trimmed
    }

    private suspend fun getBytes(
        url: String,
        onBytes: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
    ): ByteArray = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json, application/gzip, application/octet-stream")
            // Ask for identity encoding so Content-Length matches the bytes we read (progress %).
            .header("Accept-Encoding", "identity")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw ForeverAhException("Snapshot returned HTTP ${response.code}")
            }
            val body = response.body ?: throw ForeverAhException("Snapshot download was empty")
            val contentLength = body.contentLength()
            val input = body.byteStream()
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(CHUNK_SIZE)
            var downloaded = 0L
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read == 0) continue
                out.write(buffer, 0, read)
                downloaded += read
                onBytes(downloaded, contentLength)
            }
            out.toByteArray()
        }
    }

    companion object {
        const val FILE_BASE_URL =
            "https://raw.githubusercontent.com/Gascanio101/forever-ah-watcher/ah-snapshots"
        const val MANIFEST_URL = "$FILE_BASE_URL/manifest.json"
        const val DEFAULT_HOUSE_KEY = 18
        const val DEFAULT_SNAPSHOT_FILE = "snapshot-house-18.json.gz"
        const val CHUNK_SIZE = 16 * 1024
    }
}

internal fun decodeSnapshotBytes(bytes: ByteArray): String {
    if (bytes.isEmpty()) throw ForeverAhException("Snapshot download was empty")
    val gzip = bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()
    val raw = if (gzip) {
        GZIPInputStream(bytes.inputStream()).use { it.readBytes() }
    } else {
        bytes
    }
    val text = raw.toString(Charsets.UTF_8).trim()
    if (text.isEmpty()) throw ForeverAhException("Snapshot JSON was empty")
    return text
}
