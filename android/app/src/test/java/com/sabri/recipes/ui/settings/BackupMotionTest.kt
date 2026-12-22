package com.sabri.recipes.ui.settings

import com.sabri.recipes.data.backup.BackupFlow
import com.sabri.recipes.data.backup.BackupProblem
import com.sabri.recipes.data.backup.BackupState
import com.sabri.recipes.data.backup.BackupSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BackupMotionTest {

    private val summary = BackupSummary(newRecipes = 5, newWithPictures = 5, skipped = 2, newCategories = listOf("Soups"))

    // ── Which flow a card belongs to ─────────────────────────────────────────

    @Test
    fun everyStateBelongsToItsFlow() {
        assertNull(BackupMotion.flowOf(BackupState.Idle))
        assertEquals(BackupFlow.EXPORT, BackupMotion.flowOf(BackupState.Packing(0, 1, emptyList())))
        assertEquals(BackupFlow.EXPORT, BackupMotion.flowOf(BackupState.Saved(1, 1, 0)))
        assertEquals(BackupFlow.IMPORT, BackupMotion.flowOf(BackupState.Checking))
        assertEquals(BackupFlow.IMPORT, BackupMotion.flowOf(BackupState.Asking(summary, emptyList())))
        assertEquals(BackupFlow.IMPORT, BackupMotion.flowOf(BackupState.Adding(0, 1, emptyList())))
        assertEquals(BackupFlow.IMPORT, BackupMotion.flowOf(BackupState.Added(1, 0, emptyList())))
        assertEquals(BackupFlow.IMPORT, BackupMotion.flowOf(BackupState.NothingNew))
        assertEquals(BackupFlow.EXPORT, BackupMotion.flowOf(BackupState.Failed(BackupProblem.NO_SPACE, BackupFlow.EXPORT)))
        assertEquals(BackupFlow.IMPORT, BackupMotion.flowOf(BackupState.Failed(BackupProblem.NO_SPACE, BackupFlow.IMPORT)))
    }

    @Test
    fun aNewCountIsNotANewPanelButANewStepIs() {
        assertEquals(
            BackupMotion.panelOf(BackupState.Packing(1, 42, emptyList())),
            BackupMotion.panelOf(BackupState.Packing(2, 42, emptyList())),
        )
        val kinds = listOf(
            BackupState.Packing(1, 42, emptyList()),
            BackupState.Saved(1, 1, 0),
            BackupState.Checking,
            BackupState.Asking(summary, emptyList()),
            BackupState.Adding(0, 1, emptyList()),
            BackupState.Added(1, 0, emptyList()),
            BackupState.NothingNew,
            BackupState.Failed(BackupProblem.DAMAGED, BackupFlow.IMPORT),
        ).map(BackupMotion::panelOf)
        assertEquals(kinds.size, kinds.toSet().size)
    }

    // ── The cards follow the real progress ───────────────────────────────────

    @Test
    fun cardsDropAsTheRealProgressPassesThem() {
        assertEquals(0, BackupMotion.cardsPassed(0, 42, 6))
        // One card per seventh of the work, so the last one is in before the work is done…
        assertEquals(1, BackupMotion.cardsPassed(6, 42, 6))
        assertEquals(3, BackupMotion.cardsPassed(21, 42, 6))
        assertEquals(6, BackupMotion.cardsPassed(36, 42, 6))
        // …and all of them are in at the end.
        assertEquals(6, BackupMotion.cardsPassed(42, 42, 6))
    }

    @Test
    fun cardsPassedNeverGoesBackOrPastTheCards() {
        for (cards in 0..6) {
            var last = 0
            for (done in 0..50) {
                val n = BackupMotion.cardsPassed(done, 50, cards)
                assertTrue(n >= last)
                assertTrue(n in 0..cards)
                last = n
            }
            assertEquals(cards, last)
        }
    }

    @Test
    fun oddProgressNeverBreaksTheCards() {
        assertEquals(3, BackupMotion.cardsPassed(0, 0, 3)) // nothing to do: all in at once
        assertEquals(3, BackupMotion.cardsPassed(9, 5, 3)) // more done than total
        assertEquals(0, BackupMotion.cardsPassed(-1, 5, 3))
        assertEquals(0, BackupMotion.cardsPassed(5, 5, 0))
    }

    // ── Where the cards are ──────────────────────────────────────────────────

    private fun hiddenBehindTheFront(pose: CardPose): Boolean {
        val card = BackupMotion.cardRect(pose)
        val body = BackupMotion.Body
        return card.left >= body.left && card.right <= body.right && card.top >= body.top && card.bottom <= body.bottom
    }

    @Test
    fun spreadCardsAreSymmetricAndAboveTheTin() {
        for (flow in BackupFlow.entries) {
            for (count in 1..6) {
                for (i in 0 until count) {
                    val pose = BackupMotion.spread(i, count, flow)
                    val mirror = BackupMotion.spread(count - 1 - i, count, flow)
                    assertEquals(-pose.x, mirror.x, 0.001f)
                    assertEquals(pose.y, mirror.y, 0.001f)
                    assertEquals(-pose.rotation, mirror.rotation, 0.001f)
                    val card = BackupMotion.cardRect(pose)
                    assertTrue("$flow $count $i above the opening", card.bottom <= BackupMotion.Opening.top)
                    assertTrue("$flow $count $i inside the room", card.left >= 0f && card.right <= BackupMotion.RoomWidth)
                }
            }
        }
    }

    @Test
    fun spreadFollowsTheSketch() {
        // Six cards for export, 53 dp apart; the middle of an odd row is straight above the tin.
        assertEquals(-2.5f * 53f, BackupMotion.spread(0, 6, BackupFlow.EXPORT).x, 0.001f)
        assertEquals(8f + 2.5f * 2.5f * 2.4f, BackupMotion.spread(0, 6, BackupFlow.EXPORT).y, 0.001f)
        assertEquals(-12.5f, BackupMotion.spread(0, 6, BackupFlow.EXPORT).rotation, 0.001f)
        assertEquals(CardPose(0f, 8f, 0f), BackupMotion.spread(2, 5, BackupFlow.IMPORT))
        assertEquals(-2f * 62f, BackupMotion.spread(0, 5, BackupFlow.IMPORT).x, 0.001f)
        assertEquals(8f + 4f * 4f, BackupMotion.spread(0, 5, BackupFlow.IMPORT).y, 0.001f)
    }

    @Test
    fun cardsInsideTheTinAreHiddenBehindItsFront() {
        for (i in 0 until 6) assertTrue("card $i", hiddenBehindTheFront(BackupMotion.inside(i)))
        // They lie a little crooked, every other one the other way.
        assertEquals(-BackupMotion.inside(0).x, BackupMotion.inside(1).x, 0.001f)
        assertEquals(-BackupMotion.inside(0).rotation, BackupMotion.inside(1).rotation, 0.001f)
    }

    @Test
    fun peekingCardsStickOutOfTheOpenTinButAreStillInIt() {
        assertEquals(3, BackupMotion.PeekCards)
        for (i in 0 until BackupMotion.PeekCards) {
            val card = BackupMotion.cardRect(BackupMotion.peek(i))
            assertTrue("card $i sticks out", card.top < BackupMotion.Body.top)
            assertTrue("card $i is in the tin", card.bottom > BackupMotion.Opening.top)
        }
        assertEquals(CardPose(0f, 34f, 0f), BackupMotion.peek(1))
        assertEquals(CardPose(-40f, 42f, -9f), BackupMotion.peek(0))
    }

    @Test
    fun addedCardsStayInARowBelowTheirSpreadPlaces() {
        for (i in 0 until 5) {
            val spread = BackupMotion.spread(i, 5, BackupFlow.IMPORT)
            val row = BackupMotion.row(i, 5)
            assertEquals(spread.x, row.x, 0.001f)
            assertEquals(spread.y + 36f, row.y, 0.001f)
        }
    }

    @Test
    fun theCheckSitsOnTheLidOrBelowTheRow() {
        val lid = BackupMotion.checkSpot(CheckSpot.LID)
        val below = BackupMotion.checkSpot(CheckSpot.BELOW)
        assertEquals(222f, lid.left, 0.001f)
        assertEquals(44f, lid.top, 0.001f)
        // Below the row, in the middle.
        assertEquals(BackupMotion.RoomWidth / 2f, below.left + below.width / 2f, 0.001f)
        val row = (0 until 5).maxOf { BackupMotion.cardRect(BackupMotion.row(it, 5)).bottom }
        assertTrue(below.top >= row - 20f)
    }

    // ── What the tin does in each step ───────────────────────────────────────

    private fun covers(n: Int) = List(n) { com.sabri.recipes.data.backup.BackupCover("Recipe $it", null) }

    @Test
    fun packingOpensTheLidAndDropsTheCardsTheProgressHasPassed() {
        val start = BackupMotion.scene(BackupState.Packing(0, 42, covers(6)), 6)
        assertTrue(start.lidOpen)
        assertTrue(start.cards.all { it.visible && it.flight == Flight.NONE })
        val half = BackupMotion.scene(BackupState.Packing(21, 42, covers(6)), 6)
        assertEquals(3, half.cards.count { it.flight == Flight.INTO })
        assertTrue(half.cards.take(3).all { hiddenBehindTheFront(it.pose) })
        assertFalse(half.wobbling || half.hop || half.away)
        assertEquals(CheckSpot.NONE, half.check)
    }

    @Test
    fun savedShutsTheLidOverEveryCardHopsAndShowsTheCheck() {
        val saved = BackupMotion.scene(BackupState.Saved(42, 40, 2), 6)
        assertFalse(saved.lidOpen)
        assertTrue(saved.cards.all { it.flight == Flight.INTO && hiddenBehindTheFront(it.pose) })
        assertTrue(saved.hop)
        assertEquals(CheckSpot.LID, saved.check)
    }

    @Test
    fun checkingWobblesTheShutTin() {
        val checking = BackupMotion.scene(BackupState.Checking, 0)
        assertFalse(checking.lidOpen)
        assertTrue(checking.wobbling)
        assertFalse(checking.hop)
        assertEquals(CheckSpot.NONE, checking.check)
    }

    @Test
    fun askingOpensTheLidAndUpToThreeRecipesPeekOut() {
        val asking = BackupMotion.scene(BackupState.Asking(summary, covers(3)), 3)
        assertTrue(asking.lidOpen)
        assertFalse(asking.wobbling)
        assertEquals(List(3) { Flight.PEEK }, asking.cards.map { it.flight })
    }

    @Test
    fun addingLetsTheRecipesHopOutAsTheProgressPassesThem() {
        val adding = BackupMotion.scene(BackupState.Adding(2, 5, covers(5)), 5)
        assertTrue(adding.lidOpen)
        val n = BackupMotion.cardsPassed(2, 5, 5)
        assertTrue(adding.cards.take(n).all { it.flight == Flight.OUT })
        assertTrue(adding.cards.drop(n).none { it.flight == Flight.OUT })
        assertEquals(BackupMotion.spread(0, 5, BackupFlow.IMPORT), adding.cards[0].pose)
    }

    @Test
    fun addedSlidesTheTinAwayAndKeepsTheRecipesInARow() {
        val added = BackupMotion.scene(BackupState.Added(5, 2, covers(5)), 5)
        assertTrue(added.away)
        assertTrue(added.cards.all { it.visible && it.flight == Flight.ROW })
        assertEquals(CheckSpot.BELOW, added.check)
    }

    @Test
    fun nothingNewAndErrorsShowTheShutTinWithoutCards() {
        for (state in listOf(
            BackupState.NothingNew,
            BackupState.Failed(BackupProblem.NOT_A_BACKUP, BackupFlow.IMPORT),
            BackupState.Failed(BackupProblem.EXPORT_FAILED, BackupFlow.EXPORT),
        )) {
            val scene = BackupMotion.scene(state, 4)
            assertFalse("$state", scene.lidOpen)
            assertTrue("$state", scene.cards.none { it.visible })
            assertFalse("$state", scene.wobbling || scene.hop || scene.away)
            assertEquals("$state", CheckSpot.NONE, scene.check)
        }
    }

    @Test
    fun fewerRecipesMeanFewerCards() {
        assertEquals(2, BackupMotion.scene(BackupState.Packing(0, 2, covers(2)), 2).cards.size)
        assertEquals(0, BackupMotion.scene(BackupState.Saved(0, 0, 0), 0).cards.size)
    }

    // ── The tin's own little moves ───────────────────────────────────────────

    @Test
    fun theWobbleIsGentleAndPauses() {
        val angles = (0..1000).map { BackupMotion.wobbleDegrees(it / 1000f) }
        val most = angles.maxOf { abs(it) }
        assertTrue("at most 5°, at least 3°: $most", most in 3f..5f)
        assertEquals(0f, angles.first(), 0.001f)
        assertEquals(0f, angles.last(), 0.001f)
        // The last part of every wobble stands still.
        assertTrue(angles.drop(750).all { it == 0f })
    }

    @Test
    fun theTinGivesThreeToFivePercentWithEachCard() {
        val steps = (0..1000).map { BackupMotion.give(it / 1000f) }
        assertEquals(Squash(1f, 1f), steps.first())
        assertEquals(Squash(1f, 1f), steps.last())
        val deepest = steps.minOf { it.y }
        assertTrue("$deepest", 1f - deepest in 0.03f..0.05f)
        assertTrue(steps.all { it.x in 1f..1.05f })
    }

    // ── One scroll per flow ──────────────────────────────────────────────────

    @Test
    fun aCardThatFitsDoesNotScroll() {
        assertEquals(0f, BackupMotion.scrollNeeded(top = 100f, tallest = 400f, viewport = 800f, margin = 24f, topMargin = 16f), 0.001f)
    }

    @Test
    fun itScrollsOnlyAsFarAsTheTallestCardNeeds() {
        assertEquals(
            100f,
            BackupMotion.scrollNeeded(top = 476f, tallest = 400f, viewport = 800f, margin = 24f, topMargin = 16f),
            0.001f,
        )
    }

    @Test
    fun itNeverScrollsTheCardsTopOutOfSight() {
        // A card taller than the screen (the largest font): its top stays just below the top edge.
        assertEquals(
            484f,
            BackupMotion.scrollNeeded(top = 500f, tallest = 1200f, viewport = 800f, margin = 24f, topMargin = 16f),
            0.001f,
        )
        assertEquals(0f, BackupMotion.scrollNeeded(top = 10f, tallest = 1200f, viewport = 800f, margin = 24f, topMargin = 16f), 0.001f)
    }

    @Test
    fun theTallestCardIsMeasuredWithEveryOptionalLine() {
        val export = BackupMotion.probes(BackupFlow.EXPORT)
        assertEquals(
            setOf(Panel.PACKING, Panel.SAVED, Panel.FAILED),
            export.map(BackupMotion::panelOf).toSet(),
        )
        assertTrue(export.filterIsInstance<BackupState.Saved>().all { it.missing > 1 })
        val longest = BackupProblem.entries.maxBy { BackupTexts.problem(it).length }
        val exportFailed = export.filterIsInstance<BackupState.Failed>().single()
        assertEquals(BackupFlow.EXPORT, exportFailed.flow)
        assertEquals(longest, exportFailed.problem)

        val import = BackupMotion.probes(BackupFlow.IMPORT)
        assertEquals(
            setOf(Panel.CHECKING, Panel.ASKING, Panel.ADDING, Panel.ADDED, Panel.NOTHING_NEW, Panel.FAILED),
            import.map(BackupMotion::panelOf).toSet(),
        )
        val asking = import.filterIsInstance<BackupState.Asking>().single().plan
        assertTrue(asking.newWithPictures > 0 && asking.skipped > 0 && asking.newCategories.size == 2)
        // Two long names, so a real "2 new categories: … and …" line wrapping onto more lines doesn't make
        // the real card taller than the one measured.
        assertTrue(asking.newCategories.all { it.length >= 24 })
        assertTrue(import.filterIsInstance<BackupState.Added>().all { it.skipped > 1 })
        // The longest of the error sentences.
        val importFailed = import.filterIsInstance<BackupState.Failed>().single()
        assertEquals(BackupFlow.IMPORT, importFailed.flow)
        assertEquals(longest, importFailed.problem)
    }
}
