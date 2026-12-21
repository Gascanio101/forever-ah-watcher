package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.data.parseProfessionCatalog
import dev.gabs.foreverahwatcher.domain.BracketGuideSection
import dev.gabs.foreverahwatcher.domain.BracketProgress
import dev.gabs.foreverahwatcher.domain.CraftSourceType
import dev.gabs.foreverahwatcher.domain.RecipeSourceType
import dev.gabs.foreverahwatcher.domain.bracketGuideChipLabel
import dev.gabs.foreverahwatcher.domain.bracketGuideChips
import dev.gabs.foreverahwatcher.domain.canOpenMap
import dev.gabs.foreverahwatcher.domain.coerceBracketSection
import dev.gabs.foreverahwatcher.domain.craftInitials
import dev.gabs.foreverahwatcher.domain.craftSourceLabel
import dev.gabs.foreverahwatcher.domain.focusedBracketCostPill
import dev.gabs.foreverahwatcher.domain.focusedBracketSubtitle
import dev.gabs.foreverahwatcher.domain.focusedBracketTitle
import dev.gabs.foreverahwatcher.domain.openFocusedBracket
import dev.gabs.foreverahwatcher.domain.recipeFactionLabel
import dev.gabs.foreverahwatcher.domain.recipeSourceLabel
import dev.gabs.foreverahwatcher.domain.recipeSourcePlace
import dev.gabs.foreverahwatcher.domain.scaledCraftQuantity
import dev.gabs.foreverahwatcher.domain.selectFocusedBracketSection
import dev.gabs.foreverahwatcher.domain.displayRole
import dev.gabs.foreverahwatcher.domain.showsBracketSection
import dev.gabs.foreverahwatcher.domain.toTrainerSpot
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfessionGuideTest {
    private val catalog = parseProfessionCatalog(catalogJson())

    @Test
    fun bundledCatalogParsesEveryCraftRecipeAndAcquisitionSource() {
        assertEquals(8, catalog.size)
        val crafts = catalog.flatMap { profession -> profession.brackets.flatMap { it.crafts } }
        val recipes = catalog.flatMap { profession -> profession.brackets.flatMap { it.recipes } }
        val sources = recipes.flatMap { it.sources }
        assertEquals(156, crafts.size)
        assertEquals(28, recipes.size)
        assertEquals(67, sources.size)
        catalog.forEach { profession ->
            assertEquals(listOf("1-75", "75-150", "150-225", "225-300"), profession.brackets.map { it.id })
            profession.brackets.forEach { bracket ->
                assertTrue("${profession.id} ${bracket.id} has no crafts", bracket.crafts.isNotEmpty())
                bracket.crafts.forEach { craft ->
                    assertTrue(craft.name.isNotBlank())
                    assertTrue(craft.quantity > 0)
                    assertTrue(craft.wowheadUrl.startsWith("https://www.wowhead.com/"))
                    assertTrue(craft.skillRange.isNotBlank())
                    if (craft.sourceType == CraftSourceType.RECIPE) {
                        assertTrue(
                            "${profession.id} ${craft.name} is missing a matching recipe",
                            bracket.recipes.any { recipe ->
                                recipe.recipeItemId == craft.recipeItemId || recipe.teaches == craft.name || recipe.name.contains(craft.name)
                            } || profession.brackets.any { other -> other.recipes.any { it.teaches == craft.name } },
                        )
                    }
                }
                bracket.recipes.forEach { recipe ->
                    assertTrue(recipe.name.isNotBlank())
                    assertTrue(recipe.wowheadUrl.startsWith("https://"))
                    assertTrue(recipe.sources.isNotEmpty())
                    recipe.sources.forEach { source ->
                        assertTrue(source.title.isNotBlank())
                        if (source.x != null && source.y != null) {
                            assertTrue(source.x in 0.0..100.0)
                            assertTrue(source.y in 0.0..100.0)
                            assertTrue(source.canOpenMap())
                            assertTrue(source.mapUrl!!.startsWith("https://wow.zamimg.com/images/wow/classic/maps/enus/normal/"))
                            assertNotNull(source.toTrainerSpot())
                        } else {
                            assertFalse(source.canOpenMap())
                            assertNull(source.toTrainerSpot())
                        }
                    }
                }
            }
        }
        val alchemy = catalog.first { it.id == "alchemy" }.brackets.first { it.id == "225-300" }
        assertEquals(5, alchemy.crafts.size)
        assertEquals("Nature Protection Potion", alchemy.crafts.first().name)
        assertEquals(CraftSourceType.RECIPE, alchemy.crafts.first().sourceType)
        assertEquals("Elixir of Greater Defense", alchemy.crafts.last().name)
        assertEquals(2, alchemy.recipes.size)
        val defense = alchemy.recipes.first { it.name.contains("Superior Defense") }
        assertEquals("Soolie Berryfizz", defense.sources.first { it.faction == "alliance" }.title)
        assertEquals(66.4, defense.sources.first { it.faction == "alliance" }.x!!, 0.0)
        assertEquals(RecipeSourceType.AH, defense.sources.last().type)
        val enchanting = catalog.first { it.id == "enchanting" }
        assertTrue(enchanting.brackets.all { it.recipes.isEmpty() })
        assertTrue(enchanting.brackets.first().crafts.any { it.itemId == null && it.wowheadUrl.contains("item=10940") })
        assertEquals(128, crafts.count { it.sourceType == CraftSourceType.TRAINER })
        assertEquals(28, crafts.count { it.sourceType == CraftSourceType.RECIPE })
        assertEquals(37, sources.count { it.type == RecipeSourceType.VENDOR })
        assertEquals(22, sources.count { it.type == RecipeSourceType.AH })
        assertEquals(4, sources.count { it.type == RecipeSourceType.DROP })
        assertEquals(2, sources.count { it.type == RecipeSourceType.REPUTATION })
        assertEquals(2, sources.count { it.type == RecipeSourceType.QUEST })
    }

    @Test
    fun focusedBracketStateFiltersSectionsAndHidesRecipesWhenNoneExist() {
        val opened = openFocusedBracket("alchemy", "225-300")
        assertEquals("alchemy", opened.professionId)
        assertEquals("225-300", opened.bracketId)
        assertEquals(BracketGuideSection.ALL, opened.section)
        assertEquals(
            listOf(
                BracketGuideSection.ALL,
                BracketGuideSection.CRAFTS,
                BracketGuideSection.RECIPES,
                BracketGuideSection.MATERIALS,
                BracketGuideSection.TRAINER,
            ),
            bracketGuideChips(hasRecipes = true),
        )
        assertEquals(
            listOf(
                BracketGuideSection.ALL,
                BracketGuideSection.CRAFTS,
                BracketGuideSection.MATERIALS,
                BracketGuideSection.TRAINER,
            ),
            bracketGuideChips(hasRecipes = false),
        )
        assertEquals("Recipes", bracketGuideChipLabel(BracketGuideSection.RECIPES))
        val craftsOnly = selectFocusedBracketSection(opened, BracketGuideSection.CRAFTS, hasRecipes = true)
        assertEquals(BracketGuideSection.CRAFTS, craftsOnly.section)
        assertTrue(showsBracketSection(craftsOnly.section, BracketGuideSection.CRAFTS))
        assertFalse(showsBracketSection(craftsOnly.section, BracketGuideSection.MATERIALS))
        assertTrue(showsBracketSection(BracketGuideSection.ALL, BracketGuideSection.TRAINER))
        val coerced = selectFocusedBracketSection(opened, BracketGuideSection.RECIPES, hasRecipes = false)
        assertEquals(BracketGuideSection.ALL, coerced.section)
        assertEquals(BracketGuideSection.ALL, coerceBracketSection(BracketGuideSection.RECIPES, hasRecipes = false))
        assertEquals("Alchemy · 225–300", focusedBracketTitle("Alchemy", "225–300"))
        assertEquals("Artisan · Focused Bracket Guide", focusedBracketSubtitle("Artisan"))
        assertTrue(focusedBracketCostPill(146200, 76.0).contains("AH 76%"))
        assertEquals("RECIPE REQ", craftSourceLabel(CraftSourceType.RECIPE))
        assertEquals("TRAINER", craftSourceLabel(CraftSourceType.TRAINER))
        assertEquals("WORLD DROP", recipeSourceLabel(RecipeSourceType.DROP))
        assertEquals("AUCTION HOUSE", recipeSourceLabel(RecipeSourceType.AH))
        assertEquals("ALLIANCE", recipeFactionLabel("alliance"))
        assertNull(recipeFactionLabel("both"))
        assertEquals(31, scaledCraftQuantity(31, 1.0, BracketProgress.FULL))
        assertEquals(31, scaledCraftQuantity(31, 0.0, BracketProgress.COMPLETED))
        assertEquals(16, scaledCraftQuantity(31, 0.5, BracketProgress.PARTIAL))
        assertEquals("NP", craftInitials("Nature Protection Potion"))
        val vendor = catalog.first { it.id == "alchemy" }.brackets.last().recipes
            .first { it.name.contains("Superior Defense") }
            .sources.first { it.faction == "alliance" }
        assertEquals("Ironforge · Tinker Town (66.4, 54.4)", recipeSourcePlace(vendor))
        assertEquals("VENDOR", vendor.toTrainerSpot()!!.displayRole())
    }

    private fun catalogJson(): String {
        val dirs = listOf(File("src/main/assets"), File("app/src/main/assets"))
        val file = dirs.map { File(it, "professions-1-300.json") }.firstOrNull { it.isFile }
            ?: error("profession catalog not found from ${File(".").absolutePath}")
        return file.readText()
    }
}
