package com.classicfy.app.ui.screen.performance

import com.classicfy.app.ui.screen.search.mockWorks
import com.classicfy.app.ui.component.formatHighlightRemaining
import com.classicfy.app.ui.component.highlightProgress
import com.classicfy.app.ui.component.highlightSeekSeconds
import com.classicfy.app.ui.taste.TasteEraGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationCatalogTest {
    private fun work(id: String) = requireNotNull(mockWorks.find { it.id == id })

    @Test fun fourCandidatesUseDistinctNearAndFarTabs() {
        val tabs = recommendationsFor(work("bach_goldberg"))
        assertEquals(4, tabs.all.size)
        assertEquals(2, tabs.myStyle.size)
        assertEquals(2, tabs.differentStyle.size)
        assertEquals(4, (tabs.myStyle + tabs.differentStyle).map { it.performance.id }.toSet().size)
        assertEquals(tabs.all.first().performance.id, tabs.myStyle.first().performance.id)
        assertEquals(tabs.all.last().performance.id, tabs.differentStyle.first().performance.id)
        assertTrue(tabs.all.zipWithNext().all { (a, b) -> requireNotNull(a.similarityScore) >= requireNotNull(b.similarityScore) })
    }

    @Test fun smallCatalogDoesNotRepeatPerformancesToFillTabs() {
        val unavailable = recommendationsFor(work("debussy_clair_de_lune"))
        assertTrue(unavailable.all.isEmpty())
        val one = recommendationsFor(work("beethoven_sonata_op109_movement1"))
        assertEquals(1, one.myStyle.size)
        assertTrue(one.differentStyle.isEmpty())
    }

    @Test fun allViewKeepsEveryCandidateAndScoresAreExplicit() {
        mockWorks.forEach { candidate ->
            val tabs = recommendationsFor(candidate)
            assertEquals(if (candidate.id == "debussy_clair_de_lune") 0 else mockPerformancesFor(candidate).size, tabs.all.size)
            assertEquals(tabs.all.size, tabs.all.map { it.performance.id }.toSet().size)
            tabs.all.forEach { assertTrue(requireNotNull(it.similarityScore) in 0f..1f) }
        }
    }

    @Test fun highlightSliderUsesOnlySelectedRange() {
        assertEquals(70f, highlightSeekSeconds(70.0, 100.0, -1f))
        assertEquals(85f, highlightSeekSeconds(70.0, 100.0, .5f))
        assertEquals(100f, highlightSeekSeconds(70.0, 100.0, 2f))
        assertEquals(.5f, highlightProgress(70.0, 100.0, 85f))
        assertEquals(0f, highlightProgress(70.0, 100.0, 0f))
        assertEquals(1f, highlightProgress(70.0, 100.0, 130f))
    }

    @Test fun highlightRemainingTracksReportedPlaybackTimeAndSegmentEnd() {
        assertEquals("-0:30", formatHighlightRemaining(70.0, 100.0, 0f, false))
        assertEquals("-0:18", formatHighlightRemaining(70.0, 100.0, 82f, false))
        assertEquals("-0:01", formatHighlightRemaining(70.0, 100.0, 99.5f, false))
        assertEquals("-0:00", formatHighlightRemaining(70.0, 100.0, 100f, false))
        assertEquals("-0:00", formatHighlightRemaining(70.0, 100.0, 99f, true))
        assertEquals("-1:05", formatHighlightRemaining(0.0, 65.0, 0f, false))
    }

    @Test fun nextWorkFollowsDeterministicCatalogAndStopsAtEnd() {
        assertEquals("bach_cello_suites", nextCatalogWork("bach_goldberg", TasteEraGroup.BAROQUE)?.id)
        assertNull(nextCatalogWork("vivaldi_four_seasons", TasteEraGroup.BAROQUE))
        assertEquals("bach_goldberg", firstCatalogWork(TasteEraGroup.BAROQUE)?.id)
    }
}
