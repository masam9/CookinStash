package com.sabri.recipes.data

import java.io.File

/** Every import's folder in the cache starts with this (see [LocalExtractor]). */
internal const val IMPORT_FOLDER_PREFIX = "extract-"
private const val HOUR_MS = 60L * 60 * 1000

/** Something directly in the cache folder. [changedAtMs] has its own time and those of everything in it. */
internal data class CacheEntry(val name: String, val isFolder: Boolean, val changedAtMs: List<Long>)

/**
 * True for the folder of an import that never got to delete it, because Android killed the app. This
 * runs at app start, so an import that's running has only just made its folder: it's never more than an
 * hour old. A time in the future, or one that can't be read (0), means: leave it.
 */
internal fun isImportLeftover(entry: CacheEntry, now: Long): Boolean =
    entry.isFolder && entry.name.startsWith(IMPORT_FOLDER_PREFIX) &&
        entry.changedAtMs.all { it > 0 && now - it > HOUR_MS }

/** Deletes the leftovers in [cacheDir] and returns how many. One that can't be deleted waits for the next start. */
internal fun deleteImportLeftovers(cacheDir: File, now: Long = System.currentTimeMillis()): Int =
    cacheDir.listFiles { f -> f.name.startsWith(IMPORT_FOLDER_PREFIX) }.orEmpty().count { f ->
        val entry = CacheEntry(f.name, f.isDirectory, f.walkTopDown().map { it.lastModified() }.toList())
        isImportLeftover(entry, now) && f.deleteRecursively()
    }
