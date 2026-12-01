package com.sabri.recipes.data

import android.util.Log
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Remembers which recipes' pictures couldn't be found, so a dead post isn't tried on every start.
 * After a failed attempt the recipe rests 1 day, then 3, then 7. After 4 failures it isn't tried
 * automatically anymore. A success removes its entry.
 *
 * Kept as a small JSON file in noBackupFilesDir: after a restore every recipe gets a fresh chance.
 * An unreadable or broken file just means an empty record.
 */
class PictureAttempts(private val file: File, private val now: () -> Long = System::currentTimeMillis) {

    @Serializable
    private data class Entry(val failures: Int, val last: Long)

    private val entries: MutableMap<Long, Entry> by lazy { load() }

    /** False while the recipe is resting after a failure, or once it has failed [GIVE_UP_AFTER] times. */
    @Synchronized
    fun shouldTry(id: Long): Boolean {
        val entry = entries[id] ?: return true
        if (entry.failures >= GIVE_UP_AFTER) return false
        return now() - entry.last >= restAfter(entry.failures)
    }

    /** Every source failed for recipe [id]. */
    @Synchronized
    fun failed(id: Long) {
        val failures = (entries[id]?.failures ?: 0) + 1
        entries[id] = Entry(failures, now())
        save()
    }

    /** Recipe [id] has its picture now. */
    @Synchronized
    fun succeeded(id: Long) {
        if (entries.remove(id) != null) save()
    }

    /** Forgets recipes that were deleted. */
    @Synchronized
    fun keepOnly(ids: Set<Long>) {
        if (entries.keys.retainAll(ids)) save()
    }

    private fun load(): MutableMap<Long, Entry> = try {
        if (!file.isFile) {
            mutableMapOf()
        } else {
            json.decodeFromString<Map<String, Entry>>(file.readText())
                .mapNotNull { (key, entry) -> key.toLongOrNull()?.let { it to entry } }
                .toMap(mutableMapOf())
        }
    } catch (e: Exception) {
        Log.w(TAG, "picture attempts unreadable, starting over (${e.javaClass.simpleName})")
        mutableMapOf()
    }

    private fun save() {
        try {
            file.parentFile?.mkdirs()
            val tmp = File(file.path + ".tmp")
            tmp.writeText(json.encodeToString(entries.mapKeys { it.key.toString() }))
            if (!tmp.renameTo(file)) tmp.delete()
        } catch (e: Exception) {
            Log.w(TAG, "couldn't save picture attempts (${e.javaClass.simpleName})")
        }
    }

    companion object {
        private const val TAG = "Pictures"
        private val json = Json { ignoreUnknownKeys = true }
        private const val DAY = 24 * 60 * 60 * 1000L

        const val GIVE_UP_AFTER = 4

        /** How long a recipe rests after its [failures]th failure. */
        fun restAfter(failures: Int): Long = when {
            failures <= 1 -> DAY
            failures == 2 -> 3 * DAY
            else -> 7 * DAY
        }
    }
}
