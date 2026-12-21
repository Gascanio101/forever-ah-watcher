package dev.gabs.foreverahwatcher

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.gabs.foreverahwatcher.domain.CatalogSyncProgress
import dev.gabs.foreverahwatcher.ui.CATALOG_SYNC_DIALOG_TAG
import dev.gabs.foreverahwatcher.ui.CatalogSyncDialog
import dev.gabs.foreverahwatcher.ui.theme.ForeverAhTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CatalogSyncDialogTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun catalogSyncDialogShowsLiveCountsAndHideKeepsTheSyncRunning() {
        var hidden = 0
        compose.setContent {
            ForeverAhTheme {
                Box(Modifier.width(360.dp)) {
                    CatalogSyncDialog(
                        progress = CatalogSyncProgress(
                            running = true,
                            visible = true,
                            page = 12,
                            pageCount = 77,
                            itemsCached = 1200,
                            sampleName = "Linen Cloth",
                            totalItems = 7629,
                        ),
                        onHide = { hidden += 1 },
                    )
                }
            }
        }
        compose.onNodeWithTag(CATALOG_SYNC_DIALOG_TAG, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Updating item catalog", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Fetching page 12 / 77", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("1200 items cached", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("15%", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Latest: Linen Cloth", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Hide", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Run in background", useUnmergedTree = true).performClick()
        assertEquals(2, hidden)
    }
}
