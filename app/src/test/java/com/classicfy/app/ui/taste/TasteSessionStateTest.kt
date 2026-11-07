package com.classicfy.app.ui.taste

import com.classicfy.app.ui.screen.performance.allMockPerformances
import com.classicfy.app.ui.screen.performance.mockPerformancesFor
import com.classicfy.app.ui.screen.search.mockWorks
import org.junit.Assert.*
import org.junit.Test

class TasteSessionStateTest {
    @Test fun everyCatalogPerformanceResolvesThroughItsWork() {
        val works = mockWorks.associateBy { it.id }
        for (performance in allMockPerformances()) {
            val work = requireNotNull(works[performance.workId])
            assertEquals(work.tasteEraGroup, tasteEraGroupForPerformance(performance.id))
        }
        assertNull(tasteEraGroupForPerformance("unknown_performance"))
        assertNull(tasteEraGroupForPerformance("asap_MaslovV02M"))
        assertEquals(TasteEraGroup.IMPRESSIONIST, tasteEraGroupForPerformance("atepp_03104"))
        assertEquals(TasteEraGroup.IMPRESSIONIST, tasteEraGroupForPerformance("atepp_03108"))
        assertEquals(TasteEraGroup.IMPRESSIONIST, tasteEraGroupForPerformance("atepp_03117"))
        val unclassifiedWork = requireNotNull(mockWorks.find { it.id == "beethoven_sonata_op109_movement1" })
        assertNull(unclassifiedWork.tasteEraGroup)
        assertEquals(1, mockPerformancesFor(unclassifiedWork).size)
    }

    @Test fun explicitWorkGroupsCoverTheThreeTasteGroups() {
        assertEquals(TasteEraGroup.BAROQUE_CLASSICAL,
            mockWorks.first { it.id == "bach_goldberg" }.tasteEraGroup)
        assertEquals(TasteEraGroup.BAROQUE_CLASSICAL,
            mockWorks.first { it.id == "mozart_requiem" }.tasteEraGroup)
        assertEquals(TasteEraGroup.ROMANTIC,
            mockWorks.first { it.id == "chopin_nocturne" }.tasteEraGroup)
        assertEquals(TasteEraGroup.ROMANTIC,
            mockWorks.first { it.id == "tchaikovsky_swan_lake" }.tasteEraGroup)
        assertEquals(TasteEraGroup.IMPRESSIONIST,
            mockWorks.first { it.id == "debussy_clair_de_lune" }.tasteEraGroup)
    }

    @Test fun favoritesStartEmptyAndUseOneSourceForTabsAndEraProjection() {
        val state = TasteSessionState()
        assertTrue(state.favoritePerformanceIds.isEmpty())
        assertFalse(state.isColdStartCompleted)
        assertNull(state.initialEraChoice)
        state.addFavorite("atepp_03104", nowMs = 100L)
        state.addFavorite("atepp_03104", nowMs = 200L)
        assertEquals(setOf("atepp_03104"), state.favoritePerformanceIds)
        assertEquals(100L, state.favoriteAddedAtById["atepp_03104"])
        assertEquals(setOf("atepp_03104"), state.favoritesFor(TasteEraGroup.IMPRESSIONIST))
        assertTrue(state.hasTaste(TasteEraGroup.IMPRESSIONIST))
        assertFalse(state.hasTaste(TasteEraGroup.ROMANTIC))
        state.toggleFavorite("atepp_03104")
        assertTrue(state.favoritePerformanceIds.isEmpty())
        assertFalse(state.hasTaste(TasteEraGroup.IMPRESSIONIST))
    }

    @Test fun favoritesFromOtherErasDoNotChangeThisEra() {
        val state = TasteSessionState()
        state.addFavorite("bach_goldberg_0")
        state.addFavorite("chopin_nocturne_0")
        assertEquals(setOf("bach_goldberg_0"), state.favoritesFor(TasteEraGroup.BAROQUE_CLASSICAL))
        assertEquals(setOf("chopin_nocturne_0"), state.favoritesFor(TasteEraGroup.ROMANTIC))
        assertFalse(state.hasTaste(TasteEraGroup.IMPRESSIONIST))
        state.removeFavorite("bach_goldberg_0")
        assertFalse(state.hasTaste(TasteEraGroup.BAROQUE_CLASSICAL))
        assertTrue(state.hasTaste(TasteEraGroup.ROMANTIC))
    }

    @Test fun completedAbSurvivesFavoriteRemovalAndIsDistinctFromColdStart() {
        val state = TasteSessionState()
        state.recordCompletedAb(TasteEraGroup.ROMANTIC, "chopin_nocturne_0")
        assertTrue(state.hasTaste(TasteEraGroup.ROMANTIC))
        assertFalse(state.isColdStartCompleted)
        state.addFavorite("chopin_nocturne_1")
        state.removeFavorite("chopin_nocturne_1")
        assertTrue(state.hasTaste(TasteEraGroup.ROMANTIC))
        assertEquals("chopin_nocturne_0",
            state.completedAbByEra[TasteEraGroup.ROMANTIC]?.performanceId)
        assertThrows(IllegalArgumentException::class.java) {
            state.recordCompletedAb(TasteEraGroup.IMPRESSIONIST, "chopin_nocturne_0")
        }
    }

    @Test fun initialOptionCanBeUnsureWithoutInventingAnotherEra() {
        val state = TasteSessionState()
        state.completeColdStart(
            InitialEraChoice.UNSURE, TasteEraGroup.IMPRESSIONIST, "atepp_03104"
        )
        assertTrue(state.isColdStartCompleted)
        assertEquals(InitialEraChoice.UNSURE, state.initialEraChoice)
        assertEquals(TasteEraGroup.IMPRESSIONIST, state.coldStartRecord?.preference?.eraGroup)
        assertTrue(state.hasTaste(TasteEraGroup.IMPRESSIONIST))
        assertTrue(state.favoritePerformanceIds.isEmpty())
    }

    @Test fun removingAndRestoringFavoriteKeepsOneEntryAndLogoutStartsEmpty() {
        val state = TasteSessionState()
        state.addFavorite("bach_goldberg_0", 100L)
        state.removeFavorite("bach_goldberg_0")
        state.restoreFavorite("bach_goldberg_0")
        assertEquals(100L, state.favoriteAddedAtById["bach_goldberg_0"])
        state.removeFavorite("bach_goldberg_0")
        state.addFavorite("bach_goldberg_0", 200L)
        assertEquals(200L, state.favoriteAddedAtById["bach_goldberg_0"])
        assertEquals(1, state.favoritePerformanceIds.size)
        state.completeColdStart(
            InitialEraChoice.BAROQUE_CLASSICAL,
            TasteEraGroup.BAROQUE_CLASSICAL,
            "bach_goldberg_0"
        )
        state.clearForLogout()
        assertTrue(state.favoritePerformanceIds.isEmpty())
        assertTrue(state.favoriteAddedAtById.isEmpty())
        assertTrue(state.completedAbByEra.isEmpty())
        assertFalse(state.isColdStartCompleted)
    }
}