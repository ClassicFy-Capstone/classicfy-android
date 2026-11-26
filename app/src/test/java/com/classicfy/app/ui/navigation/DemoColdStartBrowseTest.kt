package com.classicfy.app.ui.navigation

import com.classicfy.app.data.atepp.AteppCatalog
import com.classicfy.app.ui.screen.performance.AteppServiceCatalog
import com.classicfy.app.ui.screen.performance.nextSequencedServiceWork
import com.classicfy.app.ui.taste.TasteEraGroup
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoColdStartBrowseTest {
    private fun service() = AteppServiceCatalog(File("src/main/assets/atepp_catalog.csv")
        .inputStream().use(AteppCatalog::fromCsv))

    @Test fun romanticDebugUsesOnlyTheFiveVerifiedWorkAndPerformancePairs() {
        val catalog = service()
        val ids = demoColdStartWorkIds(TasteEraGroup.ROMANTIC_IMPRESSIONIST,
            isDebuggable = true, catalog = catalog)
        assertEquals(listOf("atepp_composition_723", "atepp_composition_649",
            "atepp_composition_1544", "atepp_composition_667",
            "atepp_composition_673"), ids)
        val session = WorkBrowseSession()
        session.start(requireNotNull(ids).first(), PerformanceEntrySource.COLD_START,
            TasteEraGroup.ROMANTIC_IMPRESSIONIST, navigationLimit = ids.size + 1)
        assertEquals(listOf(ids.first()), session.trail.recentWorkIds)
        ids.drop(1).forEachIndexed { index, expected ->
            assertEquals(expected, nextSequencedServiceWork(ids[index], ids, catalog)?.id)
            session.next(expected)
        }
        assertEquals(ids.asReversed(), session.trail.recentWorkIds)
        val sixth = requireNotNull(nextSequencedServiceWork(ids.last(), ids, catalog))
        assertEquals("atepp_composition_674", sixth.id)
        assertTrue(sixth.id !in ids)
        assertTrue(catalog.performancesFor(sixth.id).isNotEmpty())
        session.next(sixth.id)
        assertEquals(listOf(sixth.id) + ids.drop(1).asReversed(),
            session.trail.recentWorkIds)
        assertEquals(ids + sixth.id, session.trail.workIds)
        (ids.asReversed()).forEach { expected ->
            assertEquals(expected, session.previous())
        }
        assertNull(session.previous())
        assertEquals(ids[1], session.next("unrelated"))
        assertEquals("atepp_composition_675",
            nextSequencedServiceWork(sixth.id, ids, catalog)?.id)
        val beforeRepeatedWork = catalog.catalogWorks[
            catalog.catalogWorks.indexOfFirst { it.id == "atepp_composition_1544" } - 1]
        assertEquals("atepp_composition_1544", catalog.nextWork(beforeRepeatedWork.id)?.id)
        assertEquals(catalog.nextWork("atepp_composition_1544")?.id,
            nextSequencedServiceWork(beforeRepeatedWork.id, ids, catalog)?.id)
        session.select(ids[2])
        session.useGeneralEntryForContinuation()
        assertEquals(PerformanceEntrySource.SEARCH, session.sourceFor(ids[2]))
        assertEquals(listOf(sixth.id) + ids.drop(1).asReversed(),
            session.trail.recentWorkIds)
    }

    @Test fun releaseOtherErasAndMissingCatalogKeepNormalPolicy() {
        val catalog = service()
        assertNull(demoColdStartWorkIds(TasteEraGroup.ROMANTIC_IMPRESSIONIST,
            isDebuggable = false, catalog = catalog))
        assertNull(demoColdStartWorkIds(TasteEraGroup.BAROQUE, true, catalog))
        assertNull(demoColdStartWorkIds(TasteEraGroup.CLASSICAL, true, catalog))
        assertNull(demoColdStartWorkIds(TasteEraGroup.ROMANTIC_IMPRESSIONIST, true, null))
    }
}
