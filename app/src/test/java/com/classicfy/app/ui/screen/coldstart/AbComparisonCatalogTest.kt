package com.classicfy.app.ui.screen.coldstart

import com.classicfy.app.data.atepp.AteppCatalog
import com.classicfy.app.ui.component.formatHighlightRemaining
import com.classicfy.app.ui.component.highlightProgress
import com.classicfy.app.ui.component.highlightSeekSeconds
import com.classicfy.app.ui.taste.InitialEraChoice
import com.classicfy.app.ui.taste.TasteEraGroup
import com.classicfy.app.ui.taste.TasteSessionState
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class AbComparisonCatalogTest {
    @Test fun onlyConfiguredImpressionistPairIsAvailable() {
        assertNull(comparisonFor(TasteEraGroup.BAROQUE))
        assertNull(comparisonFor(TasteEraGroup.CLASSICAL))
        assertNull(comparisonFor(null)) // UNSURE has no confirmed default work.
        val pair = requireNotNull(comparisonFor(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
        assertEquals("debussy_clair_de_lune", pair.workId)
        assertEquals("atepp_03104", pair.performanceAId)
        assertEquals("atepp_03108", pair.performanceBId)
        assertNotEquals(pair.performanceAId, pair.performanceBId)
        assertNotEquals(pair.videoAId, pair.videoBId)
        assertEquals(11, pair.videoAId.length)
        assertEquals(11, pair.videoBId.length)
        assertEquals(pair.performanceAId, pair.videoA.performanceId)
        assertEquals(pair.performanceBId, pair.videoB.performanceId)
        assertEquals("03104", pair.videoA.ateppPerfId)
        assertEquals("03108", pair.videoB.ateppPerfId)
        assertEquals("-w2XgZpMMwc", pair.videoA.videoId)
        assertEquals("5U-SCt8XP5c", pair.videoB.videoId)
        assertEquals(14.8329, pair.videoA.startSeconds!!, 0.00001)
        assertEquals(43.4766, pair.videoA.endSeconds!!, 0.00001)
        assertEquals(14.9674, pair.videoB.startSeconds!!, 0.00001)
        assertEquals(41.3867, pair.videoB.endSeconds!!, 0.00001)
        assertEquals("matched_auto", pair.videoA.matchStatus)
        assertEquals("matched_auto", pair.videoB.matchStatus)
        assertEquals(false, pair.videoA.humanVerified)
        assertEquals(false, pair.videoB.humanVerified)
        assertTrue(pair.videoA.endSeconds!! > pair.videoA.startSeconds!!)
        assertTrue(pair.videoB.endSeconds!! > pair.videoB.startSeconds!!)
    }

    @Test fun coldStartRangesMatchProjectedAteppSource() {
        val source = File("src/main/assets/atepp_catalog.csv").inputStream()
            .use(AteppCatalog::fromCsv)
        val pair = requireNotNull(comparisonFor(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
        listOf(pair.videoA, pair.videoB).forEach { video ->
            val performance = requireNotNull(source.performanceBySourceId(
                requireNotNull(video.ateppPerfId)))
            assertEquals("655", performance.compositionId)
            assertEquals(performance.androidPerformanceId, video.performanceId)
            assertEquals(performance.youtube.videoId, video.videoId)
            assertEquals(performance.youtube.startSeconds, video.startSeconds)
            assertEquals(performance.youtube.endSeconds, video.endSeconds)
            assertEquals(performance.youtube.matchStatus, video.matchStatus)
            assertEquals(performance.youtube.humanVerified, video.humanVerified)
        }
    }

    @Test fun actualRangesDriveRelativeProgressAndRemainingTime() {
        val pair = requireNotNull(comparisonFor(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
        val aStart = requireNotNull(pair.videoA.startSeconds)
        val aEnd = requireNotNull(pair.videoA.endSeconds)
        val bStart = requireNotNull(pair.videoB.startSeconds)
        val bEnd = requireNotNull(pair.videoB.endSeconds)
        assertEquals(28.6437, aEnd - aStart, 0.00001)
        assertEquals(26.4193, bEnd - bStart, 0.00001)
        assertEquals(0f, highlightProgress(aStart, aEnd, aStart.toFloat()), 0.00001f)
        assertEquals(.5f, highlightProgress(aStart, aEnd, ((aStart + aEnd) / 2).toFloat()), 0.00001f)
        assertEquals(1f, highlightProgress(bStart, bEnd, bEnd.toFloat()), 0.00001f)
        assertEquals(((aStart + aEnd) / 2).toFloat(),
            highlightSeekSeconds(aStart, aEnd, .5f), 0.00001f)
        assertEquals("-0:29", formatHighlightRemaining(aStart, aEnd, 0f, false))
        assertEquals("-0:27", formatHighlightRemaining(bStart, bEnd, 0f, false))
        assertEquals("-0:00", formatHighlightRemaining(aStart, aEnd, aEnd.toFloat(), true))
    }

    @Test fun bothDistinctPlaybackEventsAndOneSelectionAreRequired() {
        val pair = requireNotNull(comparisonFor(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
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
        state.completeColdStart(InitialEraChoice.ROMANTIC_IMPRESSIONIST,
            TasteEraGroup.ROMANTIC_IMPRESSIONIST, "atepp_03104")
        assertThrows(IllegalArgumentException::class.java) {
            state.recordCompletedAb(TasteEraGroup.ROMANTIC_IMPRESSIONIST, "atepp_03108")
        }
        assertThrows(IllegalArgumentException::class.java) {
            state.completeColdStart(InitialEraChoice.ROMANTIC_IMPRESSIONIST,
                TasteEraGroup.ROMANTIC_IMPRESSIONIST, "atepp_03108")
        }
        assertEquals("atepp_03104",
            state.completedAbByEra[TasteEraGroup.ROMANTIC_IMPRESSIONIST]?.performanceId)
        assertEquals("atepp_03104", state.coldStartRecord?.preference?.performanceId)
    }
}
