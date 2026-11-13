package com.sabri.recipes.domain

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The three steps of a link import, shown on the Add recipe screen while it runs:
 * 1. reading the post / fetching the video, 2. the Gemini request runs, 3. the answer is turned
 * into a recipe and saved. [number] is what the worker passes on as progress.
 */
enum class ImportStage(val number: Int) {
    READING(1),
    GEMINI(2),
    SAVING(3);

    /** How [this] stage looks while [current] is running. */
    fun statusWhile(current: ImportStage): Status = when {
        this < current -> Status.DONE
        this == current -> Status.CURRENT
        else -> Status.WAITING
    }

    enum class Status { DONE, CURRENT, WAITING }

    companion object {
        fun fromNumber(number: Int): ImportStage? = entries.firstOrNull { it.number == number }
    }
}

/**
 * Passes stages on in order only. The video download runs next to the first Gemini pass, so a
 * stage can be reached from two places; a stage that was already passed is never reported again,
 * and the screen never jumps back.
 */
class StageReporter(private val report: suspend (ImportStage) -> Unit) {
    private val mutex = Mutex()
    private var current: ImportStage? = null

    suspend fun reach(stage: ImportStage) = mutex.withLock {
        val now = current
        if (now == null || stage > now) {
            current = stage
            report(stage)
        }
    }
}
