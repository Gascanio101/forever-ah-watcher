package dev.gabs.foreverahwatcher

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import dev.gabs.foreverahwatcher.domain.BracketGuideSection
import dev.gabs.foreverahwatcher.domain.BracketPlan
import dev.gabs.foreverahwatcher.domain.BracketProgress
import dev.gabs.foreverahwatcher.domain.BuyVerdict
import dev.gabs.foreverahwatcher.domain.CashBack
import dev.gabs.foreverahwatcher.domain.CraftSourceType
import dev.gabs.foreverahwatcher.domain.HouseFaction
import dev.gabs.foreverahwatcher.domain.MatSource
import dev.gabs.foreverahwatcher.domain.ProfessionBracket
import dev.gabs.foreverahwatcher.domain.ProfessionCraft
import dev.gabs.foreverahwatcher.domain.ProfessionFilter
import dev.gabs.foreverahwatcher.domain.ProfessionMat
import dev.gabs.foreverahwatcher.domain.ProfessionRecipe
import dev.gabs.foreverahwatcher.domain.RecipeSource
import dev.gabs.foreverahwatcher.domain.RecipeSourceType
import dev.gabs.foreverahwatcher.domain.TrainerSpot
import dev.gabs.foreverahwatcher.domain.TrainerUnlock
import dev.gabs.foreverahwatcher.domain.UnlockKind
import dev.gabs.foreverahwatcher.ui.CraftStepRow
import dev.gabs.foreverahwatcher.ui.FocusedBracketGuide
import dev.gabs.foreverahwatcher.ui.RecipeSourceCard
import dev.gabs.foreverahwatcher.ui.TrainerMapDialog
import dev.gabs.foreverahwatcher.ui.ZoomableZoneMap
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
class FocusedBracketLayoutTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun focusedBracketViewKeepsChipsCraftsAndTrainerOnOneLineAt360dp() {
        compose.setContent {
            ForeverAhTheme {
                Box(Modifier.width(360.dp).height(800.dp)) {
                    FocusedBracketGuide(
                        professionName = "Alchemy",
                        plan = samplePlan(),
                        skillLevel = 225,
                        section = BracketGuideSection.ALL,
                        trainer = sampleTrainer(),
                        houseFaction = HouseFaction.ALLIANCE,
                        neutralChoice = HouseFaction.ALLIANCE,
                        watchedIds = emptySet(),
                        professionFilter = ProfessionFilter.ALL,
                        iconUrl = { "https://example.invalid/icon" },
                        onBack = {},
                        onSection = {},
                        onNeutralChoice = {},
                        onOpenMap = {},
                        onOwned = { _, _ -> },
                        onOpenItem = { _, _ -> },
                        onWatch = { _, _ -> },
                    )
                }
            }
        }
        compose.onNodeWithText("Alchemy · 225–300", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Artisan · Focused Bracket Guide", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("All", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Crafts", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Recipes", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Materials", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Trainer", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("ITEMS TO CRAFT", useUnmergedTree = true).assertIsDisplayed()
        val title = compose.onNodeWithText("Alchemy · 225–300", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val crafts = compose.onNodeWithText("Crafts", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val recipes = compose.onNodeWithText("Recipes", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("Title wrapped: ${title.height}", title.height <= 28.dp)
        assertTrue("Crafts chip wrapped: ${crafts.height}", crafts.height <= 24.dp)
        assertTrue("Recipes chip wrapped: ${recipes.height}", recipes.height <= 24.dp)
        assertTrue("Focused title overflowed 360dp", title.right <= 360.dp)
    }

    @Test
    fun craftRowAndRecipeCardStaySingleLineAt360dp() {
        compose.setContent {
            ForeverAhTheme {
                Box(Modifier.width(360.dp)) {
                    androidx.compose.foundation.layout.Column {
                        CraftStepRow(
                            craft = samplePlan().bracket.crafts.first(),
                            quantity = 31,
                            iconUrl = null,
                            onOpenWowhead = {},
                            onOpen = {},
                        )
                        RecipeSourceCard(
                            source = samplePlan().bracket.recipes.first().sources.first(),
                            recipeUrl = "https://www.wowhead.com/classic/item=13478",
                            onOpenMap = {},
                        )
                    }
                }
            }
        }
        val recipeBadge = compose.onNodeWithText("RECIPE REQ", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val vendor = compose.onNodeWithText("VENDOR", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val alliance = compose.onNodeWithText("ALLIANCE", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val map = compose.onNodeWithText("Map ↗", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val range = compose.onNodeWithText("225–235", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("RECIPE REQ wrapped: ${recipeBadge.height}", recipeBadge.height <= 24.dp)
        assertTrue("VENDOR badge wrapped: ${vendor.height}", vendor.height <= 24.dp)
        assertTrue("ALLIANCE pill wrapped: ${alliance.height}", alliance.height <= 24.dp)
        assertTrue("Map button wrapped: ${map.height}", map.height <= 32.dp)
        assertTrue("Skill badge wrapped: ${range.height}", range.height <= 28.dp)
        assertTrue("Map button overflowed 360dp: ${map.right}", map.right <= 360.dp)
        assertTrue("Map button overlapped faction pill", alliance.right <= map.left)
        compose.onNodeWithText("Soolie Berryfizz", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Ironforge · Tinker Town (66.4, 54.4)", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun zoomableMapControlsStaySingleLineAt360dp() {
        val spot = TrainerSpot(
            npcName = "Soolie Berryfizz",
            zone = "Ironforge",
            subzone = "Tinker Town",
            x = 66.4,
            y = 54.4,
            mapUrl = "https://example.invalid/map.jpg",
            kind = UnlockKind.VENDOR_BOOK,
            roleLabel = "VENDOR",
        )
        compose.setContent {
            ForeverAhTheme {
                Box(Modifier.width(360.dp).height(640.dp)) {
                    ZoomableZoneMap(spot = spot, modifier = Modifier.fillMaxSize())
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Pinch or double-tap to zoom · Drag to pan", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Reset", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("−", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("+", useUnmergedTree = true).assertIsDisplayed()
        val hint = compose.onNodeWithText("Pinch or double-tap to zoom · Drag to pan", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val reset = compose.onNodeWithText("Reset", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val zoom = compose.onNodeWithText("2.2×", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("Hint wrapped: ${hint.height}", hint.height <= 28.dp)
        assertTrue("Reset wrapped: ${reset.height}", reset.height <= 32.dp)
        assertTrue("Zoom label wrapped: ${zoom.height}", zoom.height <= 28.dp)
        assertTrue("Hint overflowed 360dp: ${hint.right}", hint.right <= 360.dp)
        assertTrue("Reset overflowed 360dp: ${reset.right}", reset.right <= 360.dp)
    }

    @Test
    fun zoomableMapDialogShowsVendorHeaderAndCloseAt360dp() {
        val spot = TrainerSpot(
            npcName = "Soolie Berryfizz",
            zone = "Ironforge",
            subzone = "The Great Forge",
            x = 66.2,
            y = 54.5,
            mapUrl = "https://example.invalid/map.jpg",
            kind = UnlockKind.VENDOR_BOOK,
            roleLabel = "VENDOR",
        )
        compose.setContent {
            ForeverAhTheme {
                TrainerMapDialog(spot = spot, onDismiss = {})
            }
        }
        compose.onNodeWithText("Soolie Berryfizz", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("VENDOR", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Close map").assertIsDisplayed()
        val badge = compose.onNodeWithText("VENDOR", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("Vendor badge wrapped: ${badge.height}", badge.height <= 24.dp)
    }

    private fun samplePlan(): BracketPlan {
        val craft = ProfessionCraft(
            skillRange = "225–235",
            name = "Nature Protection Potion",
            quantity = 31,
            itemId = 6052,
            spellId = 7256,
            wowheadUrl = "https://www.wowhead.com/classic/item=6052",
            matsSummary = "1 Liferoot + 1 Stranglekelp + 1 Leaded Vial",
            sourceType = CraftSourceType.RECIPE,
            recipeItemId = 6057,
        )
        val source = RecipeSource(
            type = RecipeSourceType.VENDOR,
            faction = "alliance",
            title = "Soolie Berryfizz",
            npcId = 5178,
            zone = "Ironforge",
            zoneId = 1537,
            subzone = "Tinker Town",
            x = 66.4,
            y = 54.4,
            mapUrl = "https://wow.zamimg.com/images/wow/classic/maps/enus/normal/1537.jpg",
            note = "~1g 30s · limited supply (1), restocks over time",
        )
        val recipe = ProfessionRecipe(
            recipeItemId = 13478,
            name = "Recipe: Elixir of Superior Defense",
            teaches = "Elixir of Superior Defense",
            skillRange = "265–300",
            wowheadUrl = "https://www.wowhead.com/classic/item=13478",
            sources = listOf(source),
        )
        val mat = ProfessionMat(3357, "Liferoot", 31, MatSource.AH, null, "31 Nature Protection Potion")
        val bracket = ProfessionBracket(
            id = "225-300",
            tier = "Artisan",
            range = "225–300",
            mats = listOf(mat),
            recipesSummary = "Nature Protection Potion",
            crafts = listOf(craft),
            recipes = listOf(recipe),
        )
        return BracketPlan(
            bracket = bracket,
            mats = emptyList(),
            remainingCopper = 146200,
            medianRemainingCopper = 146200,
            ownedCount = 0,
            opportunityCount = 0,
            cheapCount = 0,
            highCount = 0,
            verdict = BuyVerdict.WAIT,
            deltaPct = 0.0,
            cashBack = CashBack(146200, 0, 0, -146200, -146200, 0.0, 76.0),
            remainingFraction = 1.0,
            progress = BracketProgress.FULL,
        )
    }

    private fun sampleTrainer() = TrainerUnlock(
        professionId = "alchemy",
        bracketId = "225-300",
        thresholdLabel = "Unlock Artisan (lvl 225)",
        alliance = TrainerSpot(
            npcName = "Kylanna Windwhisper",
            zone = "Feralas",
            subzone = "Feathermoon Stronghold",
            x = 32.4,
            y = 43.8,
            mapUrl = "https://example.invalid/map.jpg",
            note = "Requires level 35 and Alchemy 200 (cost 5g).",
            kind = UnlockKind.TRAINER,
        ),
    )
}
