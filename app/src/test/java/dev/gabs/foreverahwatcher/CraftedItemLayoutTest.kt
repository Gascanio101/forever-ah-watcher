package dev.gabs.foreverahwatcher

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.gabs.foreverahwatcher.domain.CraftSourceType
import dev.gabs.foreverahwatcher.domain.ProfessionCraft
import dev.gabs.foreverahwatcher.ui.CraftStepRow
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
class CraftedItemLayoutTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun tappingACraftedItemOpensInAppDetailInsteadOfWowhead() {
        var openedId: Long? = null
        var wowhead = 0
        val craft = ProfessionCraft(
            skillRange = "1–50",
            name = "Runed Copper Rod",
            quantity = 1,
            itemId = 6218,
            spellId = 7421,
            wowheadUrl = "https://www.wowhead.com/classic/item=6218",
            matsSummary = "1 Copper Rod + 1 Strange Dust",
            sourceType = CraftSourceType.TRAINER,
        )
        compose.setContent {
            ForeverAhTheme {
                Box(Modifier.width(360.dp)) {
                    CraftStepRow(
                        craft = craft,
                        quantity = 1,
                        iconUrl = null,
                        onOpenWowhead = { wowhead += 1 },
                        onOpen = { openedId = craft.itemId },
                    )
                }
            }
        }
        compose.onNodeWithText("×1 Runed Copper Rod", useUnmergedTree = true).performClick()
        assertEquals(6218L, openedId)
        assertEquals(0, wowhead)
        compose.onNodeWithText("↗", useUnmergedTree = true).performClick()
        assertEquals(1, wowhead)
        assertEquals(6218L, openedId)
    }
}
