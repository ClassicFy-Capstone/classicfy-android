package com.classicfy.app.ui.navigation

import androidx.compose.runtime.saveable.SaverScope
import com.classicfy.app.ui.screen.performance.PerformanceScreenSnapshot
import com.classicfy.app.ui.screen.performance.RecommendationSort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkBrowseSessionTest {
    @Test fun demoNavigationKeepsSixWorkBackPathButOnlyFiveRecentCardsAfterSaver() {
        val session = WorkBrowseSession()
        session.start("A", PerformanceEntrySource.COLD_START,
            com.classicfy.app.ui.taste.TasteEraGroup.ROMANTIC_IMPRESSIONIST,
            navigationLimit = 6)
        listOf("B", "C", "D", "E", "F").forEach(session::next)
        assertEquals(listOf("A", "B", "C", "D", "E", "F"), session.trail.workIds)
        assertEquals(listOf("F", "E", "D", "C", "B"), session.trail.recentWorkIds)
        val scope = object : SaverScope {
            override fun canBeSaved(value: Any): Boolean = true
        }
        val saved = with(WorkBrowseSession.Saver) { with(scope) { save(session) } }
        val restored = requireNotNull(WorkBrowseSession.Saver.restore(requireNotNull(saved)))
        repeat(5) { restored.previous() }
        assertEquals("A", restored.trail.currentWorkId)
        assertNull(restored.previous())
        repeat(5) { restored.next("unrelated") }
        assertEquals("F", restored.trail.currentWorkId)
        assertEquals("G", restored.next("G"))
        assertEquals(listOf("B", "C", "D", "E", "F", "G"), restored.trail.workIds)
        assertEquals(listOf("G", "F", "E", "D", "C"), restored.trail.recentWorkIds)
    }

    @Test fun myAbEntryKeepsItsEraAndGeneralTabsOriginAcrossNavigationAndSaver() {
        val session = WorkBrowseSession()
        session.start("first", PerformanceEntrySource.MY_AB,
            com.classicfy.app.ui.taste.TasteEraGroup.CLASSICAL)
        assertEquals(PerformanceEntrySource.MY_AB, session.sourceFor("first"))
        assertNull(session.homeSelectionFor("first"))
        session.next("second")
        assertEquals(PerformanceEntrySource.MY_AB, session.sourceFor("second"))
        session.previous()
        val saveScope = object : SaverScope {
            override fun canBeSaved(value: Any): Boolean = true
        }
        val saved = with(WorkBrowseSession.Saver) { with(saveScope) { save(session) } }
        val restored = requireNotNull(WorkBrowseSession.Saver.restore(requireNotNull(saved)))
        assertEquals(com.classicfy.app.ui.taste.TasteEraGroup.CLASSICAL, restored.eraGroup)
        assertEquals(PerformanceEntrySource.MY_AB, restored.sourceFor("first"))
        assertEquals("second", restored.next("unrelated"))
    }

    @Test fun fiveWorkLimitAlsoLimitsPreviousNavigationAndSnapshots() {
        val session = WorkBrowseSession()
        session.start("A", PerformanceEntrySource.SEARCH)
        session.saveSnapshot("A", PerformanceScreenSnapshot(selectedPerformanceId = "A1"))
        listOf("B", "C", "D", "E", "F").forEach(session::next)

        assertEquals(listOf("B", "C", "D", "E", "F"), session.trail.workIds)
        assertEquals(listOf("F", "E", "D", "C", "B"), session.trail.recentWorkIds)
        assertNull(session.snapshotFor("A"))
        repeat(4) { session.previous() }
        assertEquals("B", session.trail.currentWorkId)
        assertNull(session.previous())
    }

    @Test fun homePerformanceOriginSurvivesNextPreviousAndSaverButRecentUsesGeneralEntry() {
        val session = WorkBrowseSession()
        session.start("A", PerformanceEntrySource.HOME_PERFORMANCE,
            selectedPerformanceId = "A2")
        assertEquals(PerformanceEntrySource.HOME_PERFORMANCE, session.sourceFor("A"))
        assertEquals("A2", session.homeSelectionFor("A"))
        assertEquals("A2", session.coverPerformanceFor("A"))
        session.next("B")
        assertEquals(PerformanceEntrySource.SEARCH, session.sourceFor("B"))
        session.previous()
        val saveScope = object : SaverScope {
            override fun canBeSaved(value: Any): Boolean = true
        }
        val saved = with(WorkBrowseSession.Saver) { with(saveScope) { save(session) } }
        val restored = requireNotNull(WorkBrowseSession.Saver.restore(requireNotNull(saved)))
        assertEquals(PerformanceEntrySource.HOME_PERFORMANCE, restored.sourceFor("A"))
        assertEquals("A2", restored.homeSelectionFor("A"))
        assertEquals("A2", restored.coverPerformanceFor("A"))
        restored.useGeneralEntryForContinuation()
        assertEquals(PerformanceEntrySource.SEARCH, restored.sourceFor("A"))
        assertNull(restored.homeSelectionFor("A"))
        assertEquals("A2", restored.coverPerformanceFor("A"))
        restored.saveSnapshot("A", PerformanceScreenSnapshot(selectedPerformanceId = "A3"))
        assertNull(restored.coverPerformanceFor("A"))
    }

    @Test fun previousThenNextRevisitsForwardHistoryWithoutReordering() {
        val trail = WorkBrowseTrail.start("A").next("B").next("C")
        val previous = trail.previous()
        assertEquals("B", previous.currentWorkId)
        val forward = previous.next("unrelated")
        assertEquals("C", forward.currentWorkId)
        assertEquals(listOf("A", "B", "C"), forward.workIds)
        assertEquals(trail, forward)
    }

    @Test fun continuationSelectionKeepsBothNeighborsAndVisitOrder() {
        val trail = WorkBrowseTrail.start("A").next("B").next("C")
            .next("D").next("E").select("C")
        assertEquals("B", trail.previousWorkId)
        assertEquals("D", trail.forwardWorkId)
        assertEquals(listOf("E", "D", "C", "B", "A"), trail.recentWorkIds)
        assertEquals("D", trail.next("other").currentWorkId)
    }

    @Test fun newEntryAndLogoutResetThePathButNotAnExistingSnapshotUntilThen() {
        val session = WorkBrowseSession()
        session.start("A", PerformanceEntrySource.COLD_START,
            selectedPerformanceId = "A1")
        session.next("B")
        assertEquals("A", session.previous())
        assertEquals("A1", session.snapshotFor("A")?.selectedPerformanceId)
        session.start("C", PerformanceEntrySource.SEARCH)
        assertEquals(listOf("C"), session.trail.workIds)
        assertNull(session.snapshotFor("A"))
        session.clearForLogout()
        assertEquals(WorkBrowseTrail.Empty, session.trail)
    }

    @Test fun savedSessionRestoresCursorAndPerWorkScreenState() {
        val session = WorkBrowseSession()
        session.start("A", PerformanceEntrySource.SEARCH)
        session.next("B")
        session.saveSnapshot("B", PerformanceScreenSnapshot(
            selectedPerformanceId = "B2", allMode = true,
            expandedPerformanceId = "B2", contentScroll = 42,
            listIndex = 3, listOffset = 12, tabScroll = 18
        ))
        session.previous()

        val saveScope = object : SaverScope {
            override fun canBeSaved(value: Any): Boolean = true
        }
        val saved = with(WorkBrowseSession.Saver) { with(saveScope) { save(session) } }
        val restored = WorkBrowseSession.Saver.restore(requireNotNull(saved))
        assertEquals("A", restored?.trail?.currentWorkId)
        assertEquals("B", restored?.trail?.forwardWorkId)
        assertEquals(PerformanceScreenSnapshot(
            selectedPerformanceId = "B2", allMode = true,
            expandedPerformanceId = "B2", contentScroll = 42,
            listIndex = 3, listOffset = 12, tabScroll = 18
        ), restored?.snapshotFor("B"))
    }

    @Test fun recentCardSelectionReusesThePathAndKeepsTheWorkSnapshot() {
        val session = WorkBrowseSession()
        session.start("A", PerformanceEntrySource.SEARCH)
        listOf("B", "C", "D", "E").forEach(session::next)
        val snapshot = PerformanceScreenSnapshot(selectedPerformanceId = "C2",
            allMode = true, expandedPerformanceId = "C2", sort = RecommendationSort.FAR,
            contentScroll = 32, listIndex = 2, listOffset = 11, tabScroll = 7)
        session.saveSnapshot("C", snapshot)

        assertEquals("C", session.select("C"))
        assertEquals(listOf("A", "B", "C", "D", "E"), session.trail.workIds)
        assertEquals("B", session.trail.previousWorkId)
        assertEquals("D", session.trail.forwardWorkId)
        assertEquals(snapshot, session.snapshotFor("C"))
        assertEquals("B", session.previous())
        assertEquals("C", session.next("unrelated"))
        assertEquals("D", session.next("unrelated"))
        assertEquals("E", session.next("unrelated"))
        assertEquals("F", session.next("F"))
        assertEquals(listOf("F", "E", "D", "C", "B"), session.trail.recentWorkIds)
        assertNull(session.select("A"))
        assertEquals(snapshot, session.snapshotFor("C"))
    }
}
