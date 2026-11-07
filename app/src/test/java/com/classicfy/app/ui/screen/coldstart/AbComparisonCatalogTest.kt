package com.classicfy.app.ui.screen.coldstart

import com.classicfy.app.ui.taste.InitialEraChoice
import com.classicfy.app.ui.taste.TasteEraGroup
import com.classicfy.app.ui.taste.TasteSessionState
import org.junit.Assert.*
import org.junit.Test

class AbComparisonCatalogTest {
    @Test fun onlyVerifiedImpressionistPairIsAvailable() {
        assertNull(comparisonFor(TasteEraGroup.BAROQUE_CLASSICAL))
        assertNull(comparisonFor(TasteEraGroup.ROMANTIC))
        assertNull(comparisonFor(null)) // UNSURE has no confirmed default work.
        val pair = requireNotNull(comparisonFor(TasteEraGroup.IMPRESSIONIST))
        assertEquals("debussy_clair_de_lune", pair.workId)
        assertEquals("atepp_03104", pair.performanceAId)
        assertEquals("atepp_03108", pair.performanceBId)
        assertNotEquals(pair.performanceAId, pair.performanceBId)
        assertNotEquals(pair.videoAId, pair.videoBId)
        assertEquals(11, pair.videoAId.length)
        assertEquals(11, pair.videoBId.length)
    }

    @Test fun bothDistinctPlaybackEventsAndOneSelectionAreRequired() {
        val pair = requireNotNull(comparisonFor(TasteEraGroup.IMPRESSIONIST))
        val initial = AbComparisonAttempt()
        assertFalse(initial.canComplete)
        val selectedFirst = initial.select(AbSide.A)
        assertFalse(selectedFirst.canComplete)
        val onlyA = selectedFirst.playbackStarted(AbSide.A).playbackStarted(AbSide.A)
        assertFalse(onlyA.canComplete)
        val onlyB = selectedFirst.playbackStarted(AbSide.B).playbackStarted(AbSide.B)
        assertFalse(onlyB.canComplete)
        val bothWithoutChoice = initial.playbackStarted(AbSide.A).playbackStarted(AbSide.B)
        assertFalse(bothWithoutChoice.canComplete)
        assertEquals(pair.performanceAId, onlyA.playbackStarted(AbSide.B)
            .selectedPerformanceId(pair))
        assertEquals(pair.performanceBId, bothWithoutChoice.select(AbSide.A)
            .select(AbSide.B).selectedPerformanceId(pair))
        assertNull(onlyA.selectedPerformanceId(pair))
    }

    @Test fun completedEraAndColdStartCannotBeOverwritten() {
        val state = TasteSessionState()
        state.completeColdStart(InitialEraChoice.IMPRESSIONIST,
            TasteEraGroup.IMPRESSIONIST, "atepp_03104")
        assertThrows(IllegalArgumentException::class.java) {
            state.recordCompletedAb(TasteEraGroup.IMPRESSIONIST, "atepp_03108")
        }
        assertThrows(IllegalArgumentException::class.java) {
            state.completeColdStart(InitialEraChoice.IMPRESSIONIST,
                TasteEraGroup.IMPRESSIONIST, "atepp_03108")
        }
        assertEquals("atepp_03104",
            state.completedAbByEra[TasteEraGroup.IMPRESSIONIST]?.performanceId)
        assertEquals("atepp_03104", state.coldStartRecord?.preference?.performanceId)
    }
}
