package com.sabri.recipes.data.local

import java.io.File

private const val LOOK_EVERY_MS = 50L
private const val KILL_AFTER_MS = 2_000L
private const val GIVE_UP_AFTER_MS = 5_000L

/** The ids of the running processes with [marker] in their command line. */
internal fun processesWith(marker: String, proc: File = File("/proc")): List<Int> =
    proc.listFiles().orEmpty().mapNotNull { dir ->
        val pid = dir.name.toIntOrNull() ?: return@mapNotNull null
        // Android only shows me the app's own processes. One that has just ended can't be read or is empty.
        val command = runCatching { File(dir, "cmdline").readText() }.getOrDefault("")
        pid.takeIf { marker in command }
    }

/**
 * Waits until [find] finds nothing anymore. youtubedl-android asks yt-dlp to stop but doesn't wait for
 * it, so for a moment it could still write into a folder I'm deleting. One that's still there after
 * [KILL_AFTER_MS] is killed. Returns false if even that didn't help; it never waits forever.
 */
internal suspend fun awaitProcessEnd(find: () -> List<Int>, kill: (Int) -> Unit, wait: suspend (Long) -> Unit): Boolean {
    var waited = 0L
    while (true) {
        val running = find()
        if (running.isEmpty()) return true
        if (waited >= GIVE_UP_AFTER_MS) return false
        if (waited >= KILL_AFTER_MS) running.forEach(kill)
        wait(LOOK_EVERY_MS)
        waited += LOOK_EVERY_MS
    }
}
