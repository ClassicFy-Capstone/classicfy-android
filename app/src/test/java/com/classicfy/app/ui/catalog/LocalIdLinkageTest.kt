package com.classicfy.app.ui.catalog

import com.classicfy.app.data.atepp.AteppCatalog
import com.classicfy.app.data.atepp.AteppIds
import com.classicfy.app.ui.screen.coldstart.comparisonFor
import com.classicfy.app.ui.screen.performance.AteppServiceCatalog
import com.classicfy.app.ui.screen.performance.mockPerformanceById
import com.classicfy.app.ui.screen.search.allHomeCuratedTracks
import com.classicfy.app.ui.screen.search.mockWorks
import com.classicfy.app.ui.taste.TasteEraGroup
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Local features that stay for now (curation, Cold Start, A/B, tags, reviews) use Backend IDs. */
class LocalIdLinkageTest {
    private val service = AteppServiceCatalog(
        File("src/main/assets/atepp_catalog.csv").inputStream().use { catalog ->
            File("src/main/assets/atepp_performance_display_metadata.csv").inputStream()
                .use { display -> AteppCatalog.fromCsv(catalog, display) }
        })

    @Test fun homeCurationUsesBackendIdsThatResolveLocally() {
        assertEquals(20, allHomeCuratedTracks.size)
        allHomeCuratedTracks.forEach { track ->
            assertTrue(track.workId, AteppIds.isBackendCompositionId(track.workId))
            assertTrue(track.performanceId, AteppIds.isBackendPerformanceId(track.performanceId))
            assertEquals(track.workId, service.performanceByAndroidId(track.performanceId)?.workId)
        }
    }

    @Test fun coldStartAndAbPairsUseBackendIds() {
        TasteEraGroup.activeEntries.forEach { era ->
            val pair = assertNotNullAndGet(comparisonFor(era, service))
            assertTrue(AteppIds.isBackendPerformanceId(pair.performanceAId))
            assertTrue(AteppIds.isBackendPerformanceId(pair.performanceBId))
        }
        val firstByEra = TasteEraGroup.activeEntries.associateWith { era ->
            service.catalogWorks.first { it.tasteEraGroup == era }.id
        }
        // Bundled catalog order only: the current A/B works come first in their era (before the mapped
        // Clair de lune work). This is not a navigation target in server mode.
        assertEquals(mapOf(TasteEraGroup.BAROQUE to "composition_555",
            TasteEraGroup.CLASSICAL to "composition_1190",
            TasteEraGroup.ROMANTIC_IMPRESSIONIST to "composition_274"), firstByEra)
    }

    @Test fun featureTagsAndReviewsAreFoundByBackendPerformanceId() {
        val tagged = service.catalogPerformances.first { service.featureTagsFor(it.androidPerformanceId).isNotEmpty() }
        assertTrue(tagged.androidPerformanceId.startsWith("performance_"))
        assertTrue(service.featureTagsFor("atepp_" + tagged.perfId).isEmpty())
        assertEquals("performance_3104", service.metadataFor("performance_3104")?.performanceId)
    }

    @Test fun mockDataNeverCarriesABackendIdExceptTheMappedClairDeLune() {
        assertEquals(listOf("composition_655"), mockWorks.map { it.id }.filter(AteppIds::isBackendCompositionId))
        assertFalse(AteppIds.isBackendPerformanceId(requireNotNull(mockPerformanceById("asap_Hebert03M")).id))
        assertEquals("composition_655", mockPerformanceById("performance_3104")?.workId)
    }

    private fun <T> assertNotNullAndGet(value: T?): T { assertNotNull(value); return value!! }
}
