package com.classicfy.app.ui.screen.performance

import com.classicfy.app.data.atepp.AteppCatalog
import com.classicfy.app.data.atepp.AteppFeatures
import com.classicfy.app.data.atepp.AteppPerformance
import com.classicfy.app.data.atepp.AteppYouTube
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AteppFeatureTagsTest {
    private fun sample(index: Int, features: AteppFeatures, compositionId: String = "1") =
        AteppPerformance(index.toString().padStart(5, '0'), compositionId, "Composer", "Work",
            "Artist $index", AteppYouTube(null, null, "failed", false, false, null, null),
            features)

    private fun tempo(vararg values: Double?) = AteppFeatureTagIndex(values.mapIndexed { index, value ->
        sample(index, AteppFeatures(value, null, null, null, null))
    })

    @Test fun fiveDistinctValuesOnlyTagTheTwoEndsAndNegativeValuesAreValid() {
        val index = tempo(-10.0, -5.0, 0.0, 3.0, 1e300)
        assertEquals("#템포지표_하위20%", index.tagsFor("performance_0").single().label)
        assertTrue(index.tagsFor("performance_1").isEmpty())
        assertTrue(index.tagsFor("performance_2").isEmpty())
        assertTrue(index.tagsFor("performance_3").isEmpty())
        assertEquals("#템포지표_상위20%", index.tagsFor("performance_4").single().label)
        assertEquals(0.1, index.tagsFor("performance_0").single().percentile, 1e-12)
        assertEquals(0.9, index.tagsFor("performance_4").single().percentile, 1e-12)
    }

    @Test fun tenValuesIncludeMidrankBoundariesAndEqualValuesStayCentral() {
        val lowTie = tempo(1.0, 2.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0)
        assertEquals(0.2, lowTie.tagsFor("performance_1").single().percentile, 1e-12)
        assertEquals(0.2, lowTie.tagsFor("performance_2").single().percentile, 1e-12)
        assertTrue(lowTie.tagsFor("performance_3").isEmpty())
        val highTie = tempo(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 8.0, 9.0)
        assertEquals(0.8, highTie.tagsFor("performance_7").single().percentile, 1e-12)
        assertEquals(0.8, highTie.tagsFor("performance_8").single().percentile, 1e-12)
        assertEquals("#템포지표_상위20%", highTie.tagsFor("performance_8").single().label)
        val allEqual = tempo(3.0, 3.0, 3.0, 3.0, 3.0)
        assertTrue((0..4).all { allEqual.tagsFor("performance_$it").isEmpty() })
    }

    @Test fun missingNonfiniteAndSmallGroupsNeverProduceTags() {
        val index = tempo(-2.0, -1.0, 0.0, 1.0, null, Double.NaN,
            Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)
        assertTrue((0..7).all { index.tagsFor("performance_$it").isEmpty() })
        assertTrue(index.tagsFor("wrong_id").isEmpty())
        assertTrue(tempo(1.0, 2.0, 3.0, 4.0).tagsFor("performance_0").isEmpty())
    }

    @Test fun eachCompositionUsesOnlyItsOwnServiceValues() {
        val first = (0..4).map { sample(it, AteppFeatures(it.toDouble(), null, null, null, null)) }
        val second = (0..4).map { sample(it + 5,
            AteppFeatures(100.0 + it, null, null, null, null), "2") }
        val index = AteppFeatureTagIndex(first + second)
        assertEquals("#템포지표_하위20%", index.tagsFor("performance_5").single().label)
        assertEquals("2", index.tagsFor("performance_5").single().referenceCompositionId)
    }

    @Test fun atMostThreeCandidatesUseDistanceThenFixedFeatureOrder() {
        fun index(candidateCount: Int): AteppFeatureTagIndex = AteppFeatureTagIndex((0..4).map { row ->
            val values = (0..4).map { feature ->
                if (row == 0 && feature >= candidateCount) 2.0 else row.toDouble()
            }
            sample(row, AteppFeatures(values[0], values[1], values[2], values[3], values[4]))
        })
        (0..3).forEach { count ->
            assertEquals(count, index(count).tagsFor("performance_0").size)
        }
        val four = index(4).tagsFor("performance_0")
        assertEquals(listOf(AteppTagFeature.TEMPO, AteppTagFeature.RUBATO,
            AteppTagFeature.DYNAMICS), four.map { it.feature })
        assertEquals(four, index(4).tagsFor("performance_0"))
        assertTrue(four.all { it.source == AteppTagSource.ATEPP_DERIVED &&
            it.referenceCompositionId == "1" &&
            it.ruleVersion == AteppFeatureTagIndex.RULE_VERSION })

        val ranks = listOf(
            listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9),
            listOf(1, 0, 2, 3, 4, 5, 6, 7, 8, 9),
            listOf(8, 0, 1, 2, 3, 4, 5, 6, 7, 9),
            listOf(9, 0, 1, 2, 3, 4, 5, 6, 7, 8),
            listOf(4, 0, 1, 2, 3, 5, 6, 7, 8, 9)
        )
        val distances = AteppFeatureTagIndex((0..9).map { row ->
            sample(row, AteppFeatures(ranks[0][row].toDouble(), ranks[1][row].toDouble(),
                ranks[2][row].toDouble(), ranks[3][row].toDouble(), ranks[4][row].toDouble()))
        }).tagsFor("performance_0")
        assertEquals(listOf(AteppTagFeature.TEMPO, AteppTagFeature.ARTICULATION,
            AteppTagFeature.RUBATO), distances.map { it.feature })
    }

    @Test fun realServiceCatalogCoversIdsAndReportsActualTagCounts() {
        val source = File("src/main/assets/atepp_catalog.csv").inputStream().use { catalog ->
            File("src/main/assets/atepp_performance_display_metadata.csv").inputStream().use { display ->
                AteppCatalog.fromCsv(catalog, display)
            }
        }
        val service = AteppServiceCatalog(source)
        val works = service.catalogWorks
        val items = works.flatMap { service.performancesFor(it.id) }
        assertEquals(471, works.size)
        assertEquals(4120, items.size)
        assertEquals(4120, items.map { it.id }.toSet().size)
        assertTrue(items.all { source.performanceByAndroidId(it.id)?.features != null })
        assertTrue(items.all { service.featureTagsFor(it.id).size <= 3 })
        assertTrue(service.featureTagsFor("performance_5798").isEmpty())
        assertTrue(service.featureTagsFor("not_a_performance").isEmpty())
        val groupSizes = works.associate { it.id to service.performancesFor(it.id).size }
        assertEquals(306, groupSizes.count { it.value >= 5 })
        val small = groupSizes.filterValues { it < 5 }
        assertTrue(small.keys.all { id -> service.performancesFor(id).all { service.featureTagsFor(it.id).isEmpty() } })
        val counts = (0..3).associateWith { count -> items.count { service.featureTagsFor(it.id).size == count } }
        assertEquals(4120, counts.values.sum())
        println("ATEPP_FEATURE_TAG_COUNTS works=${works.size} items=${items.size} " +
            "smallWorks=${small.size} smallItems=${small.values.sum()} " +
            "missingOrInvalid=${items.count { item ->
                val f = source.performanceByAndroidId(item.id)?.features
                f == null || listOf(f.tempoMean, f.rubatoMedianAbs, f.dynamicsMean,
                    f.articulationMean, f.pedalDepthMean).any { it == null || !it.isFinite() }
            }} counts=$counts")
    }
}
