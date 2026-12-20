package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.data.api.parseGithubRelease
import dev.gabs.foreverahwatcher.domain.UPDATE_CHECK_THROTTLE_MS
import dev.gabs.foreverahwatcher.domain.compareVersions
import dev.gabs.foreverahwatcher.domain.isNewerVersion
import dev.gabs.foreverahwatcher.domain.normalizeVersionTag
import dev.gabs.foreverahwatcher.domain.shouldCheckForUpdates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateTest {
    @Test
    fun semverTagsCompareAgainstTheInstalledVersion() {
        assertEquals("1.1.1", normalizeVersionTag("v1.1.1"))
        assertEquals("1.1.1", normalizeVersionTag("V1.1.1"))
        assertTrue(isNewerVersion("v1.1.1", "1.1.0"))
        assertTrue(isNewerVersion("1.10.0", "1.9.0"))
        assertEquals(0, compareVersions("v1.1.0", "1.1.0"))
        assertFalse(isNewerVersion("v1.1.0", "1.1.0"))
        assertFalse(isNewerVersion("v1.0.9", "1.1.0"))
        assertFalse(isNewerVersion("not-a-version", "1.1.0"))
    }

    @Test
    fun githubReleaseParserTakesTheFirstApkAsset() {
        val release = parseGithubRelease(
            """
            {
              "tag_name": "v1.1.1",
              "body": "Fixes the watchlist refresh.",
              "assets": [
                {"name": "notes.txt", "browser_download_url": "https://example.test/notes.txt", "size": 12},
                {"name": "forever-ah-watcher-debug.apk", "browser_download_url": "https://example.test/forever-ah-watcher-debug.apk", "size": 18457598},
                {"name": "other.apk", "browser_download_url": "https://example.test/other.apk", "size": 10}
              ]
            }
            """.trimIndent(),
        )
        assertEquals("1.1.1", release!!.versionName)
        assertEquals("v1.1.1", release.tagName)
        assertEquals("https://example.test/forever-ah-watcher-debug.apk", release.apkUrl)
        assertEquals(18457598L, release.apkSize)
        assertEquals("Fixes the watchlist refresh.", release.notes)
        assertNull(
            parseGithubRelease(
                """{"tag_name":"v1.1.1","assets":[{"name":"notes.txt","browser_download_url":"https://example.test/notes.txt","size":12}]}""",
            ),
        )
    }

    @Test
    fun automaticUpdateChecksWaitThirtyMinutes() {
        val now = 1_000_000L
        assertTrue(shouldCheckForUpdates(null, now, force = false))
        assertFalse(shouldCheckForUpdates(now - 10 * 60 * 1000L, now, force = false))
        assertTrue(shouldCheckForUpdates(now - UPDATE_CHECK_THROTTLE_MS, now, force = false))
        assertTrue(shouldCheckForUpdates(now - 1_000L, now, force = true))
        assertEquals(30L * 60L * 1000L, UPDATE_CHECK_THROTTLE_MS)
    }
}
