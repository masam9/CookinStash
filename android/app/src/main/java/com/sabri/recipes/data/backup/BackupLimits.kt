package com.sabri.recipes.data.backup

import com.sabri.recipes.data.PictureStore

/**
 * How much a backup file may hold. The import measures these on what it really unpacks or reads,
 * never on the sizes the zip claims, and stops the moment one is crossed ("This backup is too big").
 * The defaults are the limits; tests pass smaller ones.
 */
data class BackupLimits(
    /** backup.json, unpacked. */
    val jsonBytes: Long = JSON_BYTES,
    /** One picture, unpacked. The same as the picture store takes. */
    val pictureBytes: Long = PICTURE_BYTES,
    /** Everything unpacked together, skipped entries included. */
    val totalBytes: Long = TOTAL_BYTES,
    /** Entries in the zip, skipped ones included. */
    val entries: Int = ENTRIES,
    val recipes: Int = RECIPES,
    val categories: Int = CATEGORIES,
    /** Ingredients, steps, warnings or categories of one recipe, each. */
    val listItems: Int = LIST_ITEMS,
    /** Characters in one step or in the notes. */
    val longText: Int = LONG_TEXT,
    /** Characters in any other text: titles, names, links, units… */
    val text: Int = TEXT,
) {
    companion object {
        const val JSON_BYTES = 20L * 1024 * 1024
        const val PICTURE_BYTES = PictureStore.MAX_BYTES
        const val TOTAL_BYTES = 2L * 1024 * 1024 * 1024
        const val ENTRIES = 10_000
        const val RECIPES = 5_000
        const val CATEGORIES = 500
        const val LIST_ITEMS = 500
        const val LONG_TEXT = 10_000
        const val TEXT = 2_000
    }
}
