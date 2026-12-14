package com.sabri.recipes.domain

/** A category's id and name, without the database around it. */
data class CategoryName(val id: Long, val name: String)

/**
 * When a category name is taken. Two names are the same when they only differ in case or in spaces
 * at the start and end ("Dinner", " dinner "). The emoji doesn't count.
 */
object CategoryNames {
    /**
     * True when another category in [all] already has [name]. [editing] is the category being renamed
     * (null for a new one): it may take its own name in another case, and keeping its name unchanged
     * is always fine, even next to an old near-duplicate. Blank is never taken (Save is off for blank).
     */
    fun isTaken(name: String, all: List<CategoryName>, editing: CategoryName? = null): Boolean {
        if (name.isBlank()) return false
        val trimmed = name.trim()
        if (editing != null && trimmed == editing.name) return false
        val wanted = key(trimmed)
        return all.any { it.id != editing?.id && key(it.name) == wanted }
    }

    /**
     * The id of the category in [all] that already has [name], or null when it's free or blank. Among
     * old near-duplicates ("Dinner" and "dinner") the exact name wins.
     */
    fun existingId(name: String, all: List<CategoryName>): Long? {
        if (name.isBlank()) return null
        val trimmed = name.trim()
        val wanted = key(trimmed)
        val same = all.filter { key(it.name) == wanted }
        return (same.firstOrNull { it.name.trim() == trimmed } ?: same.firstOrNull())?.id
    }

    /** lowercase() without a locale, so "I" in Turkish settings doesn't make two names differ. */
    private fun key(name: String): String = name.trim().lowercase()
}
