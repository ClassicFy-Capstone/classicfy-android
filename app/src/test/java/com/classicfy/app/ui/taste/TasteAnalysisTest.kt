package com.classicfy.app.ui.taste

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TasteAnalysisTest {
    @Test fun emptyAndUnavailableInputsNeverProduceAnInventedResult() {
        assertNull(mockTasteAnalysisFor(TasteEraGroup.CLASSICAL, emptySet()))
        assertNull(mockTasteAnalysisFor(TasteEraGroup.BAROQUE, setOf("bach_goldberg_0")))
        assertEquals(TasteAnalysisStatus.EMPTY,
            EraTasteUiState(TasteEraGroup.BAROQUE, emptySet()).status)
        assertEquals(TasteAnalysisStatus.PENDING,
            EraTasteUiState(TasteEraGroup.BAROQUE, setOf("bach_goldberg_0")).status)
    }

    @Test fun mockResultHasThreeAxesAndOnlyTheirRelatedFeatures() {
        val ids = setOf("beethoven_moonlight_0")
        val result = requireNotNull(mockTasteAnalysisFor(TasteEraGroup.CLASSICAL, ids))
        assertEquals(TasteAnalysisSource.MOCK, result.source)
        assertEquals(ids, result.comparedPerformanceIds)
        assertEquals(listOf(TasteAxis.ENERGY, TasteAxis.RUBATO, TasteAxis.CONNECTION),
            result.axes.map { it.keyword.axis })
        assertEquals(listOf(TasteFeature.TEMPO, TasteFeature.DYNAMICS),
            result.axes[0].features.map { it.feature })
        assertEquals(listOf(TasteFeature.RUBATO),
            result.axes[1].features.map { it.feature })
        assertEquals(listOf(TasteFeature.ARTICULATION, TasteFeature.PEDALING),
            result.axes[2].features.map { it.feature })
        assertTrue(result.axes.flatMap { it.features }.all {
            it.source == TasteAnalysisSource.MOCK
        })
        assertTrue(result.axes.all {
            it.preferredPerformanceCount == null && it.oppositePerformanceCount == null &&
                it.explanation == null
        })
        val firstChoice = requireNotNull(mockTasteAnalysisFor(
            TasteEraGroup.ROMANTIC_IMPRESSIONIST, setOf("performance_3104")))
        val secondChoice = requireNotNull(mockTasteAnalysisFor(
            TasteEraGroup.ROMANTIC_IMPRESSIONIST, setOf("performance_3108")))
        assertEquals(TasteKeyword.CALM, firstChoice.axes.first().keyword)
        assertEquals(TasteKeyword.DYNAMIC, secondChoice.axes.first().keyword)
    }

    @Test fun eachFeatureUsesItsDirectionColorsWithoutMovingItsValues() {
        val neutral = Color(0xFFB8B8B3)
        for (feature in TasteFeature.entries) {
            val left = TasteFeaturePosition(feature, 0.2f, 0.5f, TasteAnalysisSource.MOCK)
            val center = left.copy(normalizedPosition = 0.5f)
            val right = left.copy(normalizedPosition = 0.8f)
            assertEquals(feature.lowKeyword.color, left.indicatorColor(neutral))
            assertEquals(neutral, center.indicatorColor(neutral))
            assertEquals(feature.highKeyword.color, right.indicatorColor(neutral))
            assertEquals(0.5f, right.normalizedReferenceAverage)
        }
        assertNull(TasteFeaturePosition(TasteFeature.TEMPO, null, 0.5f,
            TasteAnalysisSource.REAL).indicatorColor(neutral))
        assertEquals(TasteKeyword.CALM, TasteKeyword.DYNAMIC.opposite())
        assertEquals(TasteKeyword.STEADY, TasteKeyword.PUSH_PULL.opposite())
        assertEquals(TasteKeyword.CLEAR, TasteKeyword.SOFT.opposite())
    }
}
