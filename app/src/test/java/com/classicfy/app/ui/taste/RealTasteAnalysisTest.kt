package com.classicfy.app.ui.taste

import com.classicfy.app.data.taste.AxisKeywords
import com.classicfy.app.data.taste.PerformanceAnalysis
import com.classicfy.app.data.taste.PerformanceFeatures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** STEP 4-C-4: the MY detail shows each performance's own Backend features and keywords. */
class RealTasteAnalysisTest {
    private fun analysis(g: Double, energy: String?, flexibility: String?, texture: String?) =
        PerformanceAnalysis(PerformanceFeatures(g, -g, g / 2, 0.0, 1.0), AxisKeywords(energy, flexibility, texture))

    private val data = mapOf(
        "performance_1" to analysis(1.0, "역동적인", "밀당하는", "부드러운"),
        "performance_2" to analysis(-1.0, "차분한", null, "또렷한"),          // partial keywords
        "performance_3" to analysis(0.0, null, null, null)                    // all null, features present
        // performance_4: no data (not loaded / request failed)
    )
    private val ids = linkedSetOf("performance_1", "performance_2", "performance_3", "performance_4")

    private fun result(eraKeywords: List<TasteKeyword>) =
        realTasteAnalysisFor(TasteEraGroup.CLASSICAL, eraKeywords, ids) { data[it] }

    private fun TasteAnalysisResult.axis(axis: TasteAxis) = axes.first { it.axis == axis }

    @Test fun eachPerformanceKeepsItsOwnPositionsOnTheMinusOneToOneScale() {
        val energy = result(listOf(TasteKeyword.DYNAMIC)).axis(TasteAxis.ENERGY)
        fun tempo(id: String) = energy.featuresFor(id).first { it.feature == TasteFeature.TEMPO }
        assertEquals(1f, tempo("performance_1").normalizedPosition!!, 0f)
        assertEquals(0f, tempo("performance_2").normalizedPosition!!, 0f)
        assertEquals(0.5f, tempo("performance_3").normalizedPosition!!, 0f) // 0 is data, not "missing"
        assertEquals(0f, energy.featuresFor("performance_1")
            .first { it.feature == TasteFeature.DYNAMICS }.normalizedPosition!!, 0f)
        // Reference line fixed at 0.5; no data -> no position (never 0 or an average).
        TasteAxis.entries.forEach { axis ->
            ids.forEach { id ->
                val positions = result(emptyList()).axis(axis).featuresFor(id)
                assertEquals(axis.features(), positions.map { it.feature })
                assertTrue(positions.all { it.normalizedReferenceAverage == 0.5f && it.source == TasteAnalysisSource.REAL })
            }
        }
        assertTrue(energy.featuresFor("performance_4").all { it.normalizedPosition == null })
        assertEquals(0.75f, result(emptyList()).axis(TasteAxis.RUBATO).featuresFor("performance_1")
            .single().normalizedPosition!!, 0f)
    }

    @Test fun countsUseEachPerformancesOwnKeywordWithoutWeights() {
        // Era keyword first; null axis keywords and missing data count for neither side.
        val r = result(listOf(TasteKeyword.CALM, TasteKeyword.CLEAR))
        with(r.axis(TasteAxis.ENERGY)) {
            assertEquals(TasteKeyword.CALM, countKeyword); assertEquals(1, preferredPerformanceCount)
            assertEquals(1, oppositePerformanceCount)
        }
        with(r.axis(TasteAxis.RUBATO)) {
            assertNull(keyword); assertEquals(TasteKeyword.PUSH_PULL, countKeyword)
            assertEquals(1, preferredPerformanceCount); assertEquals(0, oppositePerformanceCount)
        }
        with(r.axis(TasteAxis.CONNECTION)) {
            assertEquals(TasteKeyword.CLEAR, keyword); assertEquals(1, preferredPerformanceCount)
            assertEquals(1, oppositePerformanceCount)
        }
    }

    @Test fun partialAndAllNullEraKeywordsAreReadyWithoutInventedKeywords() {
        val allNull = EraTasteUiState(TasteEraGroup.CLASSICAL, ids, result(emptyList()), serverKeywords = emptyList())
        assertEquals(TasteAnalysisStatus.REAL_READY, allNull.status)
        assertTrue(allNull.displayKeywords.isEmpty())
        assertTrue(allNull.result!!.axes.all { it.keyword == null })
        assertEquals(ids, allNull.resultPerformanceIds)
        val partial = EraTasteUiState(TasteEraGroup.CLASSICAL, ids, result(listOf(TasteKeyword.STEADY)),
            serverKeywords = listOf(TasteKeyword.STEADY))
        assertEquals(listOf(TasteKeyword.STEADY), partial.displayKeywords)
        assertEquals(TasteAxis.entries, partial.result!!.axes.map { it.axis })
    }
}
