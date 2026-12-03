package com.classicfy.app.data.atepp

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The bundled CSV maps onto the Backend IDs exactly as the Backend import does
 * (`performance_{int(perf_id)}`, `composition_{composition_id}`).
 */
class BackendIdMappingTest {
    private val catalog = File("src/main/assets/atepp_catalog.csv").inputStream().use(AteppCatalog::fromCsv)

    @Test fun sourceIdsBecomeBackendIdsWithoutZeroPadding() {
        assertEquals("performance_3104", AteppIds.androidPerformanceId("03104"))
        assertEquals("performance_206", AteppIds.androidPerformanceId("00206"))
        assertEquals("performance_10798", AteppIds.androidPerformanceId("10798"))
        assertEquals("performance_0", AteppIds.androidPerformanceId("00000"))
        assertEquals("composition_655", AteppIds.androidWorkId("655"))
        assertEquals("composition_397", AteppIds.androidWorkId("0397"))
    }

    @Test fun onlyCanonicalBackendIdsAreRecognised() {
        assertEquals("655", AteppIds.compositionId("composition_655"))
        assertEquals(3104, AteppIds.sourcePerformanceNumber("performance_3104"))
        listOf("composition_0655", "composition_", "composition_6a5", "composition_-1",
            "atepp_composition_655", "debussy_clair_de_lune", "bach_goldberg", " composition_655")
            .forEach { assertNull(it, AteppIds.compositionId(it)) }
        listOf("performance_03104", "performance_", "atepp_03104", "asap_Hebert03M", "performance_1x")
            .forEach { assertFalse(it, AteppIds.isBackendPerformanceId(it)) }
    }

    @Test fun everyServicePerformanceAndWorkMapsToOneDistinctBackendId() {
        val service = catalog.performances.filter { it.youtube.matchStatus == "matched_auto" }
        assertEquals(4120, service.size)
        assertEquals(4120, service.map { it.androidPerformanceId }.toSet().size)
        assertEquals(471, service.map { it.androidWorkId }.toSet().size)
        assertTrue(catalog.performances.all { AteppIds.isBackendPerformanceId(it.androidPerformanceId) })
        assertTrue(catalog.compositions.all { AteppIds.compositionId(it.androidWorkId) == it.compositionId })
        // Round trip for every row, including review_required / failed rows.
        catalog.performances.forEach { assertSame(it, catalog.performanceByAndroidId(it.androidPerformanceId)) }
        assertNull(catalog.performanceByAndroidId("atepp_03104"))
        assertNull(catalog.performanceByAndroidId("performance_03104"))
    }

    @Test fun formerExceptionWorkIsTheBackendClairDeLune() {
        val a = requireNotNull(catalog.performanceBySourceId("03104"))
        assertEquals("composition_655", a.androidWorkId)
        assertEquals("performance_3104", a.androidPerformanceId)
        assertTrue(catalog.performancesForAndroidWork("composition_655").any { it.perfId == "03108" })
        assertTrue(catalog.performancesForAndroidWork("debussy_clair_de_lune").isEmpty())
    }
}
