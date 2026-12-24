package dev.gabs.foreverahwatcher

import android.app.Application
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import dev.gabs.foreverahwatcher.ui.FETCH_STATUS_BAR_TAG
import dev.gabs.foreverahwatcher.ui.ActiveFetchStatus
import dev.gabs.foreverahwatcher.ui.FetchStatusBar
import dev.gabs.foreverahwatcher.ui.theme.ForeverAhTheme
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FetchStatusBarTest {

    @get:Rule
    val compose = createComposeRule()

    private val catalogStatus = ActiveFetchStatus(
        key = "catalog",
        message = "Updating item catalog",
        percent = 42,
    )

    @Test
    fun activeStatusShowsMessageAndPercent() {
        compose.setContent {
            ForeverAhTheme {
                FetchStatusBar(status = catalogStatus)
            }
        }

        compose.onNodeWithTag(FETCH_STATUS_BAR_TAG).assertIsDisplayed()
        compose.onNodeWithText("Updating item catalog", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("42%", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun nullStatusRendersNothing() {
        compose.setContent {
            ForeverAhTheme {
                FetchStatusBar(status = null)
            }
        }

        compose.onNodeWithTag(FETCH_STATUS_BAR_TAG).assertDoesNotExist()
        compose.onNodeWithText("Updating item catalog", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun fetchStatusBarIsNotClickable() {
        compose.setContent {
            ForeverAhTheme {
                FetchStatusBar(status = catalogStatus)
            }
        }

        compose.onNodeWithTag(FETCH_STATUS_BAR_TAG).fetchSemanticsNode().assertNoClickActionRecursively()
    }

    @Test
    fun fetchStatusBarExposesDeterminateRangeAtFortyTwoPercent() {
        compose.setContent {
            ForeverAhTheme {
                FetchStatusBar(status = catalogStatus)
            }
        }

        compose.onNodeWithTag(FETCH_STATUS_BAR_TAG).assertRangeInfoEquals(
            ProgressBarRangeInfo(current = 0.42f, range = 0f..1f),
        )
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private fun SemanticsNodeInteraction.assertNoClickActionRecursively() {
        fetchSemanticsNode().assertNoClickActionRecursively()
    }

    private fun SemanticsNode.assertNoClickActionRecursively() {
        assertFalse(
            "Fetch status bar must not be interactive, but a semantics node has an OnClick action",
            config.contains(SemanticsActions.OnClick),
        )
        children.forEach { child -> child.assertNoClickActionRecursively() }
    }
}
