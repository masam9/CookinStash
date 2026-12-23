package com.sabri.recipes.ui.add

import com.sabri.recipes.domain.ImportStage
import org.junit.Assert.assertEquals
import org.junit.Test

/** When the waiting screen says that slow internet can be the reason. */
class SlowImportTest {
    @Test fun firstStageForAMinuteIsSlow() {
        val slow = AddState.Working(ImportStage.READING).afterAMinute()
        assertEquals(AddState.Working(ImportStage.READING, slow = true), slow)
        // The worker reports the running stage again and again: the line stays.
        assertEquals(slow, slow.reached(ImportStage.READING))
    }

    @Test fun theNextStageEndsIt() {
        val slow = AddState.Working(ImportStage.READING, slow = true)
        assertEquals(AddState.Working(ImportStage.GEMINI), slow.reached(ImportStage.GEMINI))
        assertEquals(AddState.Working(ImportStage.SAVING), slow.reached(ImportStage.SAVING))
    }

    @Test fun laterStagesAreNeverSlow() {
        for (stage in listOf(ImportStage.GEMINI, ImportStage.SAVING, null)) {
            assertEquals(AddState.Working(stage), AddState.Working(stage).afterAMinute())
        }
    }
}
