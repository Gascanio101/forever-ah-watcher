package dev.gabs.foreverahwatcher.data.api

import dev.gabs.foreverahwatcher.domain.AppRelease
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class GitHubReleaseApi(
    client: OkHttpClient,
    private val versionName: String,
    private val latestUrl: String = LATEST_RELEASE_URL,
) {
    private val client = client
    private val downloadClient = client.newBuilder()
        .callTimeout(10, TimeUnit.MINUTES)
        .readTimeout(2, TimeUnit.MINUTES)
        .build()
    suspend fun latestRelease(): AppRelease? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(latestUrl)
            .header("User-Agent", userAgent(versionName))
            .header("Accept", "application/vnd.github+json")
            .header("Cache-Control", "no-cache")
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code == 404) return@withContext null
            if (!response.isSuccessful) {
                throw ForeverAhException("GitHub returned HTTP ${response.code} while checking for updates.")
            }
            val body = response.body?.string().orEmpty()
            parseGithubRelease(body)
        }
    }

    suspend fun downloadApk(
        url: String,
        destination: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ) = withContext(Dispatchers.IO) {
        destination.parentFile?.mkdirs()
        if (destination.exists()) destination.delete()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent(versionName))
            .header("Accept", "application/octet-stream")
            .build()
        downloadClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw ForeverAhException("GitHub returned HTTP ${response.code} while downloading the update.")
            }
            val body = response.body ?: throw ForeverAhException("The update download was empty.")
            val total = body.contentLength().takeIf { it > 0L }
            destination.outputStream().use { output ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(16 * 1024)
                    var downloaded = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, total)
                    }
                }
            }
        }
        if (!destination.isFile || destination.length() <= 0L) {
            throw ForeverAhException("The update download did not finish.")
        }
    }

    companion object {
        const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/Gascanio101/forever-ah-watcher/releases/latest"

        fun userAgent(versionName: String): String = "ForeverAHWatcher/$versionName"
    }
}
