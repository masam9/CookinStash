package com.sabri.recipes.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckedIngredientsTest {
    private class MemoryStorage : CheckedIngredients.Storage {
        val map = mutableMapOf<String, Set<String>>()
        override fun read(key: String) = map[key]
        override fun write(key: String, value: Set<String>) { map[key] = value.toSet() }
        override fun remove(key: String) { map.remove(key) }
    }

    private val storage = MemoryStorage()
    private val ticks = CheckedIngredients(storage)

    @Test fun nothingTickedAtFirst() {
        assertTrue(ticks.get(1).isEmpty())
    }

    @Test fun toggleTicksAndUnticks() {
        assertEquals(setOf(10L), ticks.toggle(1, 10))
        assertEquals(setOf(10L, 11L), ticks.toggle(1, 11))
        assertEquals(setOf(11L), ticks.toggle(1, 10))
        assertEquals(setOf(11L), ticks.get(1))
        assertEquals(setOf("11"), storage.map["recipe_1"])
    }

    @Test fun untickingTheLastOneLeavesNoKey() {
        ticks.toggle(1, 10)
        ticks.toggle(1, 10)
        assertTrue(ticks.get(1).isEmpty())
        assertTrue("recipe_1" !in storage.map)
    }

    @Test fun clearUnticksEverything() {
        ticks.toggle(1, 10)
        ticks.toggle(1, 11)
        ticks.clear(1)
        assertTrue(ticks.get(1).isEmpty())
        assertTrue(storage.map.isEmpty())
    }

    @Test fun pruneDropsUnknownIds() {
        ticks.toggle(1, 10)
        ticks.toggle(1, 11)
        ticks.toggle(1, 99)
        assertEquals(setOf(10L, 11L), ticks.prune(1, listOf(10L, 11L, 12L)))
        assertEquals(setOf(10L, 11L), ticks.get(1))
    }

    @Test fun pruneWithNothingLeftLeavesNoKey() {
        ticks.toggle(1, 99)
        assertTrue(ticks.prune(1, listOf(10L)).isEmpty())
        assertTrue(storage.map.isEmpty())
    }

    @Test fun twoRecipesDontAffectEachOther() {
        ticks.toggle(1, 10)
        ticks.toggle(2, 20)
        ticks.toggle(2, 10)
        ticks.clear(1)
        assertTrue(ticks.get(1).isEmpty())
        assertEquals(setOf(20L, 10L), ticks.get(2))
        ticks.prune(2, listOf(20L))
        assertEquals(setOf(20L), ticks.get(2))
        assertTrue(ticks.get(1).isEmpty())
    }

    @Test fun brokenStoredValuesAreIgnored() {
        storage.map["recipe_1"] = setOf("10", "not a number")
        assertEquals(setOf(10L), ticks.get(1))
    }
}
