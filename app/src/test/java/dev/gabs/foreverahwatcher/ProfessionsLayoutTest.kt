package dev.gabs.foreverahwatcher

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import dev.gabs.foreverahwatcher.domain.HouseFaction
import dev.gabs.foreverahwatcher.domain.Profession
import dev.gabs.foreverahwatcher.domain.ProfessionSection
import dev.gabs.foreverahwatcher.domain.TrainerSpot
import dev.gabs.foreverahwatcher.domain.TrainerUnlock
import dev.gabs.foreverahwatcher.domain.UnlockKind
import dev.gabs.foreverahwatcher.ui.ProfessionDropdown
import dev.gabs.foreverahwatcher.ui.ProfessionSectionSwitcher
import dev.gabs.foreverahwatcher.ui.SkillLevelBar
import dev.gabs.foreverahwatcher.ui.TrainerUnlockCard
import dev.gabs.foreverahwatcher.ui.theme.ForeverAhTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProfessionsLayoutTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun skillLevelBarStaysSingleRowAt360dpWithResetVisible() {
        compose.setContent {
            ForeverAhTheme {
                Box(Modifier.width(360.dp)) {
                    SkillLevelBar(professionId = "alchemy", skillLevel = 110, onSkillLevel = {})
                }
            }
        }
        compose.onNodeWithText("Reset", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("110 → 300", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("−5", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("+5", useUnmergedTree = true).assertIsDisplayed()
        val reset = compose.onNodeWithText("Reset", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val range = compose.onNodeWithText("110 → 300", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val minus = compose.onNodeWithText("−5", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("Reset wrapped or stretched: ${reset.height}", reset.height <= 36.dp)
        assertTrue("Range pill wrapped: ${range.height}", range.height <= 36.dp)
        assertTrue("−5 wrapped: ${minus.height}", minus.height <= 36.dp)
        assertTrue("Skill controls overflowed 360dp: reset=${reset.right} range=${range.right}", range.right <= 360.dp)
        assertTrue("Reset collided with range pill", reset.right <= range.left)
        assertTrue("Skill bar controls left the 360dp screen", minus.left >= 0.dp)
    }

    @Test
    fun craftingGatheringSwitcherStaysSingleLineAt360dp() {
        compose.setContent {
            ForeverAhTheme {
                Box(Modifier.width(360.dp)) {
                    ProfessionSectionSwitcher(section = ProfessionSection.CRAFTING, onSelect = {})
                }
            }
        }
        val crafting = compose.onNodeWithText("Crafting (8)", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val gathering = compose.onNodeWithText("Gathering (4)", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("Crafting label wrapped: ${crafting.height}", crafting.height <= 24.dp)
        assertTrue("Gathering label wrapped: ${gathering.height}", gathering.height <= 24.dp)
        assertTrue("Switcher labels overlapped", crafting.right <= gathering.left)
    }

    @Test
    fun professionDropdownTriggerStaysCompactAt360dp() {
        compose.setContent {
            ForeverAhTheme {
                Box(Modifier.width(360.dp)) {
                    ProfessionDropdown(
                        professions = listOf(Profession("alchemy", "Alchemy", "", emptyList())),
                        selectedId = "alchemy",
                        expanded = false,
                        onToggle = {},
                        onSelect = {},
                    )
                }
            }
        }
        val title = compose.onNodeWithText("Alchemy", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val primary = compose.onNodeWithText("Primary", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("Dropdown title wrapped: ${title.height}", title.height <= 28.dp)
        assertTrue("Primary pill wrapped: ${primary.height}", primary.height <= 24.dp)
        assertTrue("Dropdown trigger overflowed 360dp", primary.right <= 360.dp)
    }

    @Test
    fun gatheringTrainerMapButtonStaysSingleLineAt360dp() {
        val spot = TrainerSpot(
            npcName = "Arnold Leland",
            zone = "Stormwind City",
            subzone = "The Canals",
            x = 45.8,
            y = 58.2,
            mapUrl = "https://example.invalid/map.jpg",
            note = "Teaches Apprentice & Journeyman (1–150).",
            kind = UnlockKind.TRAINER,
        )
        compose.setContent {
            ForeverAhTheme {
                Box(Modifier.width(360.dp)) {
                    TrainerUnlockCard(
                        unlock = TrainerUnlock(
                            professionId = "fishing",
                            bracketId = "75-150",
                            thresholdLabel = "Journeyman (75)",
                            alliance = spot,
                        ),
                        houseFaction = HouseFaction.ALLIANCE,
                        neutralChoice = HouseFaction.ALLIANCE,
                        onNeutralChoice = {},
                        onOpenMap = {},
                    )
                }
            }
        }
        val map = compose.onNodeWithText("Map ↗", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val badge = compose.onNodeWithText("TRAINER", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("Map button wrapped: ${map.height}", map.height <= 32.dp)
        assertTrue("Trainer badge wrapped: ${badge.height}", badge.height <= 24.dp)
        assertTrue("Map button overflowed 360dp: ${map.right}", map.right <= 360.dp)
        assertTrue("Map button overlapped badge", badge.right <= map.left)
    }
}
