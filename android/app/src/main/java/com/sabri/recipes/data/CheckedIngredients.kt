package com.sabri.recipes.data

import android.content.Context
import android.content.SharedPreferences

/**
 * Which ingredients are ticked on each recipe, so the ticks stay when I leave a recipe and come back,
 * switch apps, or the app is closed. Kept in its own SharedPreferences file, "checked_ingredients",
 * one key per recipe ("recipe_<id>") holding the ticked ingredient ids. Not in the Room database, so
 * it needs no schema change. It only holds ids; they're never logged.
 *
 * The toggle, clear and prune logic works on a plain [Storage], so it can be tested without Android.
 */
class CheckedIngredients internal constructor(private val storage: Storage) {

    /** Starts loading the file right away, so it's ready by the time a recipe opens. */
    constructor(context: Context) : this(PrefsStorage(context.getSharedPreferences(FILE, Context.MODE_PRIVATE)))

    /** Where the ticks are kept: one string set per key. */
    internal interface Storage {
        fun read(key: String): Set<String>?
        fun write(key: String, value: Set<String>)
        fun remove(key: String)
    }

    /** The ticked ingredient ids of recipe [recipeId]. */
    @Synchronized
    fun get(recipeId: Long): Set<Long> =
        storage.read(key(recipeId)).orEmpty().mapNotNullTo(mutableSetOf()) { it.toLongOrNull() }

    /** Ticks [ingredientId] if it wasn't, unticks it if it was. Returns the recipe's ticks after that. */
    @Synchronized
    fun toggle(recipeId: Long, ingredientId: Long): Set<Long> {
        val ticks = get(recipeId)
        val new = if (ingredientId in ticks) ticks - ingredientId else ticks + ingredientId
        put(recipeId, new)
        return new
    }

    /** Unticks everything on recipe [recipeId]. */
    @Synchronized
    fun clear(recipeId: Long) = storage.remove(key(recipeId))

    /** Drops ticks of ingredients that no longer belong to the recipe. Returns the ticks that are left. */
    @Synchronized
    fun prune(recipeId: Long, ingredientIds: Collection<Long>): Set<Long> {
        val ticks = get(recipeId)
        val kept = ticks.filterTo(mutableSetOf()) { it in ingredientIds }
        if (kept.size != ticks.size) put(recipeId, kept)
        return kept
    }

    private fun put(recipeId: Long, ticks: Set<Long>) {
        if (ticks.isEmpty()) storage.remove(key(recipeId))
        else storage.write(key(recipeId), ticks.mapTo(mutableSetOf()) { it.toString() })
    }

    private fun key(recipeId: Long) = "recipe_$recipeId"

    private class PrefsStorage(private val prefs: SharedPreferences) : Storage {
        // A copy: the set getStringSet returns must not be changed.
        override fun read(key: String): Set<String>? = prefs.getStringSet(key, null)?.toSet()
        override fun write(key: String, value: Set<String>) = prefs.edit().putStringSet(key, HashSet(value)).apply()
        override fun remove(key: String) = prefs.edit().remove(key).apply()
    }

    companion object {
        const val FILE = "checked_ingredients"
    }
}
