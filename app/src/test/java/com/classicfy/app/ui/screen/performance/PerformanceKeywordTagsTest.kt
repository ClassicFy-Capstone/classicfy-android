package com.classicfy.app.ui.screen.performance

import com.classicfy.app.data.remote.dto.PerformanceFeaturesDto
import com.classicfy.app.data.remote.dto.PerformanceKeywordsDto
import com.classicfy.app.data.remote.dto.PerformanceSummaryDto
import com.classicfy.app.data.remote.dto.RecommendedPerformanceDto
import com.classicfy.app.data.taste.KeywordAxis
import com.classicfy.app.data.taste.PerformanceAnalysis
import com.classicfy.app.ui.catalog.toRecommendation
import com.classicfy.app.ui.screen.search.Work
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** STEP 4-C-2: the gold tags above the video are the performance's own Backend keywords. */
class PerformanceKeywordTagsTest {
    private val features = PerformanceFeaturesDto(-0.2, -0.1, 0.0, 0.3, 0.1)

    private fun tags(energy: String?, flexibility: String?, texture: String?) =
        PerformanceAnalysis.from(features, PerformanceKeywordsDto(energy, flexibility, texture)).keywordTags()

    @Test fun keywordsShowInAxisOrderWithAHash() {
        val all = tags("차분한", "정석적인", "부드러운")
        assertEquals(listOf("#차분한", "#정석적인", "#부드러운"), all.map { it.label })
        assertEquals(KeywordAxis.entries, all.map { it.axis })
    }

    @Test fun nullAxesAreLeftOutAndNothingIsFilledIn() {
        assertEquals(listOf("#역동적인", "#또렷한"), tags("역동적인", null, "또렷한").map { it.label })
        assertEquals(listOf("#밀당하는"), tags(null, "밀당하는", null).map { it.label })
        assertEquals(listOf("#부드러운"), tags(null, null, "부드러운").map { it.label })
        assertTrue(tags(null, null, null).isEmpty())
        assertTrue((null as PerformanceAnalysis?).keywordTags().isEmpty())
    }

    @Test fun samePerformanceHasTheSameTagsInTheRecommendationAndTheListing() {
        val work = Work("composition_1", "Composer", "Title", null)
        val keywords = PerformanceKeywordsDto("역동적인", null, "부드러운")
        val listed = PerformanceSummaryDto("performance_1", "artist_1", "A", null, null, null, null, null, null,
            features, keywords).toRecommendation(work)!!
        val recommended = RecommendedPerformanceDto("performance_1", "artist_1", "A", null, null, null, null, null,
            null, rank = 1, similarityScore = 0.9, features = features, keywords = keywords)
            .toSummary().toRecommendation(work)!!.copy(rank = 1, similarityScore = 0.9f)
        assertEquals(listOf("#역동적인", "#부드러운"), listed.performance.analysis.keywordTags().map { it.label })
        assertEquals(listed.performance.analysis.keywordTags(), recommended.performance.analysis.keywordTags())
    }

    @Test fun anOlderBackendWithoutTheFieldsGivesNoTagAndKeepsPlayback() {
        val work = Work("composition_1", "Composer", "Title", null)
        val older = PerformanceSummaryDto("performance_1", "artist_1", "A", null, null, "video_a", 10.0, 40.0, 300.0)
            .toRecommendation(work)!!
        assertTrue(older.performance.analysis.keywordTags().isEmpty())
        assertEquals("video_a", older.videoId)
        assertEquals(10.0, older.highlightStartSeconds!!, 0.0)
    }
}
