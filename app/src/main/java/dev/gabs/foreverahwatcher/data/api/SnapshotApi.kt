package dev.gabs.foreverahwatcher.data.api

import dev.gabs.foreverahwatcher.data.HouseSnapshot
import dev.gabs.foreverahwatcher.data.SnapshotManifest
import dev.gabs.foreverahwatcher.data.parseHouseSnapshot
import dev.gabs.foreverahwatcher.data.parseSnapshotManifest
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

    suspend fun fetchSnapshot(fileName: String): HouseSnapshot = withContext(Dispatchers.IO) {
        val bytes = getBytes(fileUrl(fileName))
        val text = decodeSnapshotBytes(bytes)
        withContext(Dispatchers.Default) {
            parseHouseSnapshot(parseJsonBody(text))
        }
    }

    fun fileUrl(fileName: String): String {
        val trimmed = fileName.trim().trimStart('/')
        return fileBaseUrl.trimEnd('/') + "/" + trimmed
    }

    private suspend fun getBytes(url: String): ByteArray = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json, application/gzip, application/octet-stream")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw ForeverAhException("Snapshot returned HTTP ${response.code}")
            }
            response.body?.bytes() ?: throw ForeverAhException("Snapshot download was empty")
        }
    }

    companion object {
        const val FILE_BASE_URL =
            "https://raw.githubusercontent.com/Gascanio101/forever-ah-watcher/ah-snapshots"
        const val MANIFEST_URL = "$FILE_BASE_URL/manifest.json"
        const val DEFAULT_HOUSE_KEY = 18
        const val DEFAULT_SNAPSHOT_FILE = "snapshot-house-18.json.gz"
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
