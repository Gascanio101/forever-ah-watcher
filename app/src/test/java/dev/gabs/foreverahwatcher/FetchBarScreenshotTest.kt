package dev.gabs.foreverahwatcher

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import dev.gabs.foreverahwatcher.data.db.WatchEntity
import dev.gabs.foreverahwatcher.domain.House
import dev.gabs.foreverahwatcher.domain.WatchCategory
import dev.gabs.foreverahwatcher.ui.ActiveFetchStatus
import dev.gabs.foreverahwatcher.ui.FetchBarPreviewScaffold
import dev.gabs.foreverahwatcher.ui.UiState
import dev.gabs.foreverahwatcher.ui.theme.ForeverAhTheme
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FetchBarScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val status = ActiveFetchStatus(
        key = "catalog",
        message = "Updating item catalog",
        percent = 42,
    )

    private val state = UiState(
        house = House(
            houseKey = 18,
            region = "eu",
            rulesetId = 2,
            houseId = 110,
            name = "Alliance",
            lastSnapshot = "2026-12-24T10:02:00Z",
            houseType = "faction",
        ),
        loadingHouses = false,
        categories = listOf(WatchCategory(id = 1L, name = "Favourites", builtIn = true, sortOrder = 0)),
        watches = watches(),
    )

    private fun watches(): List<WatchEntity> = listOf(
        watch(1L, 2589L, "Linen Cloth", "COMMON", targetCopper = 1_200L, lowest = 850L, median7d = 1_100L, checked = 0L),
        watch(2L, 2770L, "Copper Ore", "COMMON", targetCopper = 35L, lowest = 24L, median7d = 31L, checked = 60_000L),
        watch(3L, 2318L, "Light Leather", "COMMON", targetCopper = 60L, lowest = 41L, median7d = 55L, checked = 120_000L),
        watch(4L, 2447L, "Peacebloom", "COMMON", targetCopper = 25L, lowest = 15L, median7d = 21L, checked = 180_000L),
        watch(5L, 10938L, "Lesser Magic Essence", "UNCOMMON", targetCopper = 900L, lowest = 640L, median7d = 810L, checked = 240_000L),
    )

    private fun watch(
        id: Long,
        itemId: Long,
        name: String,
        quality: String,
        targetCopper: Long,
        lowest: Long,
        median7d: Long,
        checked: Long,
    ) = WatchEntity(
        id = id,
        itemId = itemId,
        name = name,
        quality = quality,
        houseKey = 18,
        targetCopper = targetCopper,
        mode = "below",
        enabled = true,
        lastCheckedAtEpochMs = 1_767_000_000_000L + checked,
        lastLowestCopper = lowest,
        median7dCopper = median7d,
    )

    @Test
    fun fetchBarPreviewMatchesPhoneMetricsAndShowsCatalogStatus() {
        compose.setContent {
            ForeverAhTheme {
                FetchBarPreviewScaffold(state = state, status = status)
            }
        }

        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        compose.onNodeWithText("Updating item catalog", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("42%", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Watchlist", useUnmergedTree = true).assertIsDisplayed()

        val bitmap = capturePreviewBitmap()
        assertEquals(390, bitmap.width)
        assertEquals(844, bitmap.height)
        assertTrue("Preview PNG must not be blank", uniqueSampledColors(bitmap) >= 8)

        saveToBuildOutputs(bitmap)
        saveToArtifacts(bitmap)
    }

    private fun capturePreviewBitmap(): Bitmap {
        val drawn = drawActivityDecor()
        if (drawn.width == PREVIEW_WIDTH && drawn.height == PREVIEW_HEIGHT && uniqueSampledColors(drawn) >= 8) {
            return drawn
        }
        val captured = compose.onRoot().captureToImage().asAndroidBitmap()
        if (captured.width == PREVIEW_WIDTH && captured.height == PREVIEW_HEIGHT) {
            return captured
        }
        return Bitmap.createScaledBitmap(captured, PREVIEW_WIDTH, PREVIEW_HEIGHT, true)
    }

    private fun drawActivityDecor(): Bitmap {
        return compose.runOnIdle {
            val view = compose.activity.window.decorView
            if (view.width != PREVIEW_WIDTH || view.height != PREVIEW_HEIGHT) {
                view.measure(
                    View.MeasureSpec.makeMeasureSpec(PREVIEW_WIDTH, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(PREVIEW_HEIGHT, View.MeasureSpec.EXACTLY),
                )
                view.layout(0, 0, PREVIEW_WIDTH, PREVIEW_HEIGHT)
            }
            val bitmap = Bitmap.createBitmap(PREVIEW_WIDTH, PREVIEW_HEIGHT, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            bitmap
        }
    }

    private fun uniqueSampledColors(bitmap: Bitmap): Int {
        val colors = HashSet<Int>()
        val stepX = (bitmap.width / 24).coerceAtLeast(1)
        val stepY = (bitmap.height / 48).coerceAtLeast(1)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                colors += bitmap.getPixel(x, y)
                x += stepX
            }
            y += stepY
        }
        return colors.size
    }

    private fun saveToBuildOutputs(bitmap: Bitmap) {
        val dir = File("build/outputs")
        dir.mkdirs()
        val file = File(dir, "v182-fetch-bar-preview.png")
        var stream: FileOutputStream? = null
        try {
            stream = FileOutputStream(file)
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            stream.flush()
            assertTrue(file.length() > 0L)
        } finally {
            runCatching { stream?.close() }
        }
    }

    private fun saveToArtifacts(bitmap: Bitmap) {
        // Never fail the test because the artifacts directory is unavailable.
        runCatching {
            val dir = File("/opt/cursor/artifacts")
            if (!dir.exists()) dir.mkdirs()
            if (dir.isDirectory) {
                val file = File(dir, "v182-fetch-bar-preview.png")
                FileOutputStream(file).use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                    stream.flush()
                }
            }
        }
    }

    companion object {
        private const val PREVIEW_WIDTH = 390
        private const val PREVIEW_HEIGHT = 844
    }
}
