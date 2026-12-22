package com.sabri.recipes.data.backup

import com.sabri.recipes.data.backup.BackupTestData.NOW
import com.sabri.recipes.data.backup.BackupTestData.recipe
import com.sabri.recipes.data.db.CategoryEntity
import com.sabri.recipes.domain.CategoryName
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class BackupPlanTest {
    private fun r(
        title: String,
        link: String? = null,
        ingredients: List<String> = listOf("egg"),
        categories: List<String> = emptyList(),
        picture: File? = null,
    ) = ImportRecipe(
        title = title, servings = 2, prepMinutes = null, cookMinutes = null, author = null, sourceUrl = link,
        platform = null, notes = null, warnings = emptyList(), steps = listOf("Cook."), createdAt = NOW - 5,
        categories = categories, picture = picture,
        ingredients = ingredients.map { ImportIngredient(null, 1.0, null, it, null) },
    )

    private fun content(recipes: List<ImportRecipe>, categories: List<ImportCategory> = emptyList()) =
        BackupContent(categories, recipes, recipes.count { it.picture != null })

    private val mine = listOf(
        ExistingRecipe("https://www.tiktok.com/@cook/video/1", "Pancakes", listOf("flour", "egg")),
        ExistingRecipe(null, "  Grandma's Soup ", listOf("Water", "salt ")),
        ExistingRecipe("https://www.youtube.com/watch?v=abc&si=xyz", "Shakshuka", listOf("egg")),
    )
    private val myCategories = listOf(CategoryName(1, "Breakfast"), CategoryName(2, "Dinner"))

    @Test fun newRecipesAreNew() {
        val plan = BackupPlan.make(content(listOf(r("Toast", "https://www.tiktok.com/@cook/video/2"), r("Salad"))), mine, myCategories)
        assertEquals(listOf("Toast", "Salad"), plan.newRecipes.map { it.title })
        assertEquals(0, plan.skipped)
    }

    @Test fun sameLinkIsAlreadyThereAlsoWithTrackingParameters() {
        val plan = BackupPlan.make(
            content(
                listOf(
                    r("Pancakes renamed", "https://www.tiktok.com/@cook/video/1?is_from_webapp=1&_r=1"),
                    r("Shakshuka", "https://www.youtube.com/watch?v=abc#t=3"),
                    r("Other video", "https://www.youtube.com/watch?v=abd"),
                ),
            ),
            mine, myCategories,
        )
        assertEquals(listOf("Other video"), plan.newRecipes.map { it.title })
        assertEquals(2, plan.skipped)
    }

    @Test fun withoutALinkTheTitleAndIngredientNamesInOrderCount() {
        val plan = BackupPlan.make(
            content(
                listOf(
                    r("grandma's soup", ingredients = listOf("water", "Salt")), // same, ignoring case and spaces at the ends
                    r("Grandma's Soup", ingredients = listOf("salt", "water")), // other order: another recipe
                    r("Grandma's Soup", ingredients = listOf("water")), // fewer ingredients: another recipe
                    r("PANCAKES", ingredients = listOf("flour", "egg")), // my Pancakes has a link, but it's the same recipe
                ),
            ),
            mine, myCategories,
        )
        assertEquals(2, plan.skipped)
        assertEquals(listOf(listOf("salt", "water"), listOf("water")), plan.newRecipes.map { r -> r.ingredients.map { it.name } })
    }

    @Test fun theSameRecipeTwiceInOneFileIsAddedOnce() {
        val plan = BackupPlan.make(
            content(
                listOf(
                    r("Toast", "https://youtu.be/x1?si=a"), r("Toast again", "https://youtu.be/x1"),
                    r("Salad"), r(" salad", ingredients = listOf("EGG")),
                ),
            ),
            mine, myCategories,
        )
        assertEquals(listOf("Toast", "Salad"), plan.newRecipes.map { it.title })
        assertEquals(2, plan.skipped)
    }

    @Test fun categoriesMatchIgnoringCaseAndNewOnesKeepTheFilesOrder() {
        val cats = listOf(ImportCategory("dinner", "🍝"), ImportCategory("Soups", "🍲"), ImportCategory("Asian", "🥢"), ImportCategory("BREAKFAST", ""))
        val plan = BackupPlan.make(content(listOf(r("Ramen", categories = listOf("Asian", "dinner"))), cats), mine, myCategories)
        assertEquals(listOf("Soups", "Asian"), plan.newCategories.map { it.name })
        assertEquals(BackupSummary(newRecipes = 1, newWithPictures = 0, skipped = 0, newCategories = listOf("Soups", "Asian")), plan.summary)
    }

    @Test fun nothingNewHasNoNewCategoriesEither() {
        val plan = BackupPlan.make(content(listOf(r("Pancakes", "https://www.tiktok.com/@cook/video/1")), listOf(ImportCategory("Soups", ""))), mine, myCategories)
        assertTrue(plan.newRecipes.isEmpty())
        assertTrue(plan.newCategories.isEmpty())
        assertEquals(1, plan.skipped)
    }

    @Test fun summaryCountsPictures() {
        val pic = File("p1")
        val plan = BackupPlan.make(content(listOf(r("A", picture = pic), r("B"), r("C", picture = pic))), emptyList(), emptyList())
        assertEquals(BackupSummary(3, 2, 0, emptyList()), plan.summary)
    }

    // --- The commit (what runs inside the transaction) ---------------------------------------------

    @Test fun commitAddsRecipesAndNewCategoriesAtTheEndAndKeepsMine() = runTest {
        val dinner = CategoryEntity(2, "Dinner", "🍝", 1)
        val lib = FakeLibrary(recipes = mutableListOf(recipe(1, "Pancakes", categories = listOf(dinner))))
        val before = lib.categories.toList()
        val file = content(
            listOf(
                r("Ramen", "https://www.youtube.com/watch?v=r", categories = listOf("Asian", "dinner")),
                r("Pancakes", "https://www.tiktok.com/@cook/video/1"),
                r("Soup", categories = listOf("Soups")),
            ),
            listOf(ImportCategory("DINNER", "x"), ImportCategory("Soups", "🍲"), ImportCategory("Asian", "🥢")),
        )
        val done = lib.transaction { BackupImporter.commit(file, it) }
        assertEquals(1, done.skipped)
        assertEquals(listOf("Ramen", "Soup"), done.added.map { it.recipe.title })
        // Mine are untouched, new ones come after them in the file's order.
        assertEquals(before, lib.categories.take(2))
        assertEquals(listOf("Soups" to 2, "Asian" to 3), lib.categories.drop(2).map { it.name to it.sortOrder })
        assertEquals(listOf("🍲", "🥢"), lib.categories.drop(2).map { it.emoji })
        val ramen = lib.recipes.first { it.recipe.title == "Ramen" }
        assertEquals(setOf("Asian", "Dinner"), ramen.categories.map { it.name }.toSet())
        assertEquals(NOW - 5, ramen.recipe.createdAt) // keeps its date
        assertEquals(null, ramen.recipe.thumbnailUrl)
        assertEquals(listOf("Soups"), lib.recipes.first { it.recipe.title == "Soup" }.categories.map { it.name })
        assertEquals(3, lib.recipes.size)
    }

    @Test fun commitMakesThePlanAgainSoARecipeSavedMeanwhileIsSkipped() = runTest {
        val lib = FakeLibrary()
        val file = content(listOf(r("Toast", "https://youtu.be/t"), r("Salad")))
        val asked = BackupPlan.make(file, lib.existingRecipes(), lib.categories())
        assertEquals(2, asked.newRecipes.size)
        lib.recipes += recipe(5, "Toast", sourceUrl = "https://youtu.be/t?si=shared") // shared while the question was open
        val done = lib.transaction { BackupImporter.commit(file, it) }
        assertEquals(listOf("Salad"), done.added.map { it.recipe.title })
        assertEquals(1, done.skipped)
    }

    @Test fun aFailingInsertLeavesTheLibraryAsItWas() = runTest {
        val lib = FakeLibrary()
        lib.failOnRecipe = 1
        val before = lib.recipes.toList() to lib.categories.toList()
        try {
            lib.transaction { BackupImporter.commit(content(listOf(r("A", categories = listOf("New")), r("B"))), it) }
            fail("should have thrown")
        } catch (e: IllegalStateException) {
            // expected
        }
        assertEquals(before, lib.recipes.toList() to lib.categories.toList())
    }

    @Test fun entitiesGetNoPictureLinkAndThePlatformFromTheLink() {
        val e = r("Ramen", "https://m.youtube.com/watch?v=r").copy(platform = "youtube").toEntity()
        assertEquals(0L, e.id)
        assertEquals(null, e.thumbnailUrl)
        assertEquals("youtube", e.platform)
        assertEquals(NOW - 5, e.createdAt)
        val ings = r("Ramen", ingredients = listOf("a", "b")).toIngredientEntities()
        assertEquals(listOf(0, 1), ings.map { it.position })
        assertEquals(listOf("a", "b"), ings.map { it.name })
    }
}
