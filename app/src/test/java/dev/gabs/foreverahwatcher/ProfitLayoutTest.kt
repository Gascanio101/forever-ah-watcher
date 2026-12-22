package dev.gabs.foreverahwatcher

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import dev.gabs.foreverahwatcher.domain.CatalogMarketQuote
import dev.gabs.foreverahwatcher.domain.CraftBreakEven
import dev.gabs.foreverahwatcher.domain.CraftFlip
import dev.gabs.foreverahwatcher.domain.CraftMat
import dev.gabs.foreverahwatcher.domain.CraftRecipe
import dev.gabs.foreverahwatcher.domain.CraftSellFilter
import dev.gabs.foreverahwatcher.domain.MarginStepMode
import dev.gabs.foreverahwatcher.domain.MarginStepRow
import dev.gabs.foreverahwatcher.domain.MatSource
import dev.gabs.foreverahwatcher.domain.MoverFilter
import dev.gabs.foreverahwatcher.domain.ProfitMode
import dev.gabs.foreverahwatcher.domain.SellTarget
import dev.gabs.foreverahwatcher.domain.TopMover
import dev.gabs.foreverahwatcher.ui.CraftBreakEvenCard
import dev.gabs.foreverahwatcher.ui.MainBottomBar
import dev.gabs.foreverahwatcher.ui.MainTab
import dev.gabs.foreverahwatcher.ui.ProfitFinderContent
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
class ProfitLayoutTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun bottomBarKeepsWatchlistProfitAndProfessionsOnOneLineAt360dp() {
        compose.setContent {
            ForeverAhTheme {
                Box(Modifier.width(360.dp)) {
                    MainBottomBar(selected = MainTab.PROFIT, onSelect = {})
                }
            }
        }
        val watchlist = compose.onNodeWithText("Watchlist", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val profit = compose.onNodeWithText("Profit", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val professions = compose.onNodeWithText("Professions", useUnmergedTree = true).getUnclippedBoundsInRoot()
        compose.onNodeWithText("Watchlist").assertIsDisplayed()
        compose.onNodeWithText("Profit").assertIsDisplayed()
        compose.onNodeWithText("Professions").assertIsDisplayed()
        assertTrue("Watchlist label wrapped: ${watchlist.height}", watchlist.height <= 20.dp)
        assertTrue("Profit label wrapped: ${profit.height}", profit.height <= 20.dp)
        assertTrue("Professions label wrapped: ${professions.height}", professions.height <= 20.dp)
        assertTrue("Bottom tabs overlapped", watchlist.right <= profit.left && profit.right <= professions.left)
        assertTrue("Professions overflowed 360dp: ${professions.right}", professions.right <= 360.dp)
    }

    @Test
    fun profitFinderCraftFlipsStayCompactAt360dp() {
        val recipe = CraftRecipe(
            itemId = 14048,
            name = "Bolt of Runecloth",
            professionId = "tailoring",
            professionName = "Tailoring",
            matsSummary = "5× Runecloth",
            vendorSellCopper = 2000,
            mats = listOf(CraftMat(14047, "Runecloth", 5, MatSource.AH)),
        )
        compose.setContent {
            ForeverAhTheme {
                Box(Modifier.width(360.dp)) {
                    ProfitFinderContent(
                        houseLabel = "EU · PvP · Alliance",
                        snapshot = "snap",
                        mode = ProfitMode.CRAFT_FLIPS,
                        craftFilter = CraftSellFilter.BEST,
                        moverFilter = MoverFilter.ALL,
                        marginStepMode = MarginStepMode.FIVE,
                        craftFlips = listOf(
                            CraftFlip(
                                rank = 1,
                                recipe = recipe,
                                matCostCopper = 2440,
                                sellTarget = SellTarget.AH,
                                revenueCopper = 2613,
                                netCopper = 173,
                                marginPct = 7.1,
                                primaryMat = recipe.mats.first(),
                                maxBuyPerUnitCopper = 523,
                            ),
                        ),
                        topMovers = emptyList(),
                        loading = false,
                        catalogReady = true,
                        onMode = {},
                        onCraftFilter = {},
                        onMoverFilter = {},
                        onToggleMarginStep = {},
                        onOpenCraft = {},
                        onOpenMover = {},
                    )
                }
            }
        }
        compose.onNodeWithText("Profit Finder").assertIsDisplayed()
        compose.onNodeWithText("Craft Flips").assertIsDisplayed()
        compose.onNodeWithText("Top Movers").assertIsDisplayed()
        compose.onNodeWithText("Best").assertIsDisplayed()
        compose.onNodeWithText("Vendor Only").assertIsDisplayed()
        compose.onAllNodesWithText("AH −5%")[0].assertIsDisplayed()
        compose.onNodeWithText("5% steps").assertIsDisplayed()
        compose.onNodeWithText("#1 Bolt of Runecloth").assertIsDisplayed()
        val title = compose.onNodeWithText("Profit Finder", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val steps = compose.onNodeWithText("5% steps", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("Title overflowed 360dp", title.right <= 360.dp)
        assertTrue("5% steps overflowed 360dp: ${steps.right}", steps.right <= 360.dp)
    }

    @Test
    fun topMoversAndBreakEvenCardStayOnScreenAt360dp() {
        compose.setContent {
            ForeverAhTheme {
                Box(Modifier.width(360.dp)) {
                    CraftBreakEvenCard(
                        card = CraftBreakEven(
                            recipe = CraftRecipe(
                                itemId = 14048,
                                name = "Bolt of Runecloth",
                                professionId = "tailoring",
                                professionName = "Tailoring",
                                matsSummary = "5× Runecloth",
                                vendorSellCopper = 2000,
                                mats = listOf(CraftMat(14047, "Runecloth", 5, MatSource.AH)),
                            ),
                            sellTarget = SellTarget.AH,
                            vendorRevenueCopper = 2000,
                            ahRevenueCopper = 2613,
                            netRevenueCopper = 2613,
                            vendorReagentCostCopper = 0,
                            otherAhMatCostCopper = 0,
                            breakEvenTotalMatBudgetCopper = 2613,
                            primaryMat = CraftMat(14047, "Runecloth", 5, MatSource.AH),
                            breakEvenTotalCopper = 2613,
                            breakEvenPerUnitCopper = 523,
                            steps = listOf(
                                MarginStepRow(5, 2482, 496, true),
                                MarginStepRow(10, 2352, 470, false),
                                MarginStepRow(15, 2221, 444, false),
                            ),
                            liveMatCostCopper = 2440,
                            livePrimaryUnitCopper = 488,
                            liveNetCopper = 173,
                            liveAboveBreakEven = false,
                            banner = "Runecloth now 4s 88c — below break-even 5s 23c and past the +5% step (≤ 4s 97c margin)",
                        ),
                        stepMode = MarginStepMode.FIVE,
                        onSellTarget = {},
                        onStepMode = {},
                    )
                }
            }
        }
        compose.onNodeWithText("Break-even & margin thresholds").assertIsDisplayed()
        compose.onNodeWithText("Vendor").assertIsDisplayed()
        compose.onNodeWithText("AH (−5%)").assertIsDisplayed()
        compose.onNodeWithText("Break-even").assertIsDisplayed()
        compose.onNodeWithText("+5%").assertIsDisplayed()
        compose.onNodeWithText("+10%").assertIsDisplayed()
        compose.onNodeWithText("+15%").assertIsDisplayed()
        compose.onNodeWithText("Live mat cost").assertIsDisplayed()
        val header = compose.onNodeWithText("Break-even & margin thresholds", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val buy = compose.onNodeWithText("Max buy / unit", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("Break-even header overflowed 360dp", header.right <= 360.dp)
        assertTrue("Max buy / unit overflowed 360dp: ${buy.right}", buy.right <= 360.dp)
    }

    @Test
    fun topMoverPillsStaySingleLineAt360dp() {
        compose.setContent {
            ForeverAhTheme {
                Box(Modifier.width(360.dp)) {
                    ProfitFinderContent(
                        houseLabel = "EU · PvP · Alliance",
                        snapshot = null,
                        mode = ProfitMode.TOP_MOVERS,
                        craftFilter = CraftSellFilter.BEST,
                        moverFilter = MoverFilter.ALL,
                        marginStepMode = MarginStepMode.FIVE,
                        craftFlips = emptyList(),
                        topMovers = listOf(
                            TopMover(
                                quote = CatalogMarketQuote(13468, "Black Lotus", 165, 400, 10_477),
                                deltaPct = -59.0,
                                drop = true,
                            ),
                        ),
                        loading = false,
                        catalogReady = true,
                        onMode = {},
                        onCraftFilter = {},
                        onMoverFilter = {},
                        onToggleMarginStep = {},
                        onOpenCraft = {},
                        onOpenMover = {},
                    )
                }
            }
        }
        compose.onNodeWithText("Drops (Buy)").assertIsDisplayed()
        compose.onNodeWithText("Risers (Sell)").assertIsDisplayed()
        compose.onNodeWithText("Black Lotus").assertIsDisplayed()
        val drops = compose.onNodeWithText("Drops (Buy)", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val risers = compose.onNodeWithText("Risers (Sell)", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("Drops pill wrapped: ${drops.height}", drops.height <= 36.dp)
        assertTrue("Mover filters overflowed 360dp", risers.right <= 360.dp)
    }
}
