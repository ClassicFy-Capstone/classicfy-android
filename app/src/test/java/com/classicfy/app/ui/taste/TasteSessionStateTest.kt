package com.classicfy.app.ui.taste

import com.classicfy.app.data.atepp.AteppCatalog
import com.classicfy.app.ui.screen.performance.AteppServiceCatalog
import com.classicfy.app.ui.screen.performance.mockPerformanceById
import java.io.File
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
        assertEquals(TasteEraGroup.ROMANTIC_IMPRESSIONIST, tasteEraGroupForPerformance("atepp_03104"))
        assertEquals(TasteEraGroup.ROMANTIC_IMPRESSIONIST, tasteEraGroupForPerformance("atepp_03108"))
        assertNull(tasteEraGroupForPerformance("atepp_03117"))
        val unclassifiedWork = requireNotNull(mockWorks.find { it.id == "beethoven_sonata_op109_movement1" })
        assertNull(unclassifiedWork.tasteEraGroup)
        assertEquals(1, mockPerformancesFor(unclassifiedWork).size)
    }

    @Test fun explicitWorkGroupsCoverTheThreeTasteGroups() {
        assertEquals(TasteEraGroup.BAROQUE,
            mockWorks.first { it.id == "bach_goldberg" }.tasteEraGroup)
        assertEquals(TasteEraGroup.CLASSICAL,
            mockWorks.first { it.id == "mozart_requiem" }.tasteEraGroup)
        assertEquals(TasteEraGroup.ROMANTIC_IMPRESSIONIST,
            mockWorks.first { it.id == "chopin_nocturne" }.tasteEraGroup)
        assertEquals(TasteEraGroup.ROMANTIC_IMPRESSIONIST,
            mockWorks.first { it.id == "tchaikovsky_swan_lake" }.tasteEraGroup)
        assertEquals(TasteEraGroup.ROMANTIC_IMPRESSIONIST,
            mockWorks.first { it.id == "debussy_clair_de_lune" }.tasteEraGroup)
    }

    @Test fun fullCatalogFavoritesResolveWithoutInventingAnEra() {
        val source = File("src/main/assets/atepp_catalog.csv").inputStream()
            .use(AteppCatalog::fromCsv)
        val service = AteppServiceCatalog(source)
        val state = TasteSessionState()
        state.performanceResolver = { id ->
            service.performanceByAndroidId(id) ?: mockPerformanceById(id)
        }
        state.eraResolver = { id ->
            state.performanceResolver(id)?.workId?.let { workId ->
                service.works.find { it.id == workId }?.tasteEraGroup
            }
        }
        val singleId = service.performancesFor("atepp_composition_580").single().id
        state.addFavorite(singleId, nowMs = 10L)
        state.addFavorite("atepp_03117", nowMs = 20L)
        assertEquals(setOf(singleId, "atepp_03117"), state.favoritePerformanceIds)
        assertTrue(TasteEraGroup.activeEntries.all { singleId !in state.favoritesFor(it) })
        assertEquals(setOf("atepp_03117"),
            state.favoritesFor(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
        state.removeFavorite(singleId)
        state.restoreFavorite(singleId)
        assertTrue(singleId in state.favoritePerformanceIds)
        assertEquals(10L, state.favoriteAddedAtById[singleId])
    }

    @Test fun savedReviewFavoriteRemainsStoredButDoesNotEnterServiceOrTaste() {
        val source = File("src/main/assets/atepp_catalog.csv").inputStream()
            .use(AteppCatalog::fromCsv)
        val service = AteppServiceCatalog(source)
        val state = TasteSessionState(favoriteIds = setOf("atepp_05798", "atepp_03104"))
        state.performanceResolver = service::performanceByAndroidId
        state.eraResolver = { id ->
            state.performanceResolver(id)?.workId?.let { workId ->
                service.works.find { it.id == workId }?.tasteEraGroup
            }
        }
        assertEquals(setOf("atepp_05798", "atepp_03104"), state.favoritePerformanceIds)
        assertEquals(listOf("atepp_03104"), state.favoritePerformanceIds.mapNotNull(
            service::performanceByAndroidId).map { it.id })
        assertEquals(setOf("atepp_03104"),
            state.analysisPerformanceIdsFor(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
        assertNull(state.performanceResolver("atepp_05798"))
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
        assertEquals(setOf("atepp_03104"), state.favoritesFor(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
        assertTrue(state.hasTaste(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
        assertFalse(state.hasTaste(TasteEraGroup.CLASSICAL))
        state.toggleFavorite("atepp_03104")
        assertTrue(state.favoritePerformanceIds.isEmpty())
        assertFalse(state.hasTaste(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
    }

    @Test fun favoritesFromOtherErasDoNotChangeThisEra() {
        val state = TasteSessionState()
        state.addFavorite("bach_goldberg_0")
        state.addFavorite("chopin_nocturne_0")
        assertEquals(setOf("bach_goldberg_0"), state.favoritesFor(TasteEraGroup.BAROQUE))
        assertEquals(setOf("chopin_nocturne_0"), state.favoritesFor(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
        assertFalse(state.hasTaste(TasteEraGroup.CLASSICAL))
        state.removeFavorite("bach_goldberg_0")
        assertFalse(state.hasTaste(TasteEraGroup.BAROQUE))
        assertTrue(state.hasTaste(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
    }

    @Test fun completedAbSurvivesFavoriteRemovalAndIsDistinctFromColdStart() {
        val state = TasteSessionState()
        state.recordCompletedAb(TasteEraGroup.ROMANTIC_IMPRESSIONIST, "chopin_nocturne_0")
        assertTrue(state.hasTaste(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
        assertFalse(state.isColdStartCompleted)
        state.addFavorite("chopin_nocturne_1")
        state.removeFavorite("chopin_nocturne_1")
        assertTrue(state.hasTaste(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
        assertEquals("chopin_nocturne_0",
            state.completedAbByEra[TasteEraGroup.ROMANTIC_IMPRESSIONIST]?.performanceId)
        assertThrows(IllegalArgumentException::class.java) {
            state.recordCompletedAb(TasteEraGroup.CLASSICAL, "chopin_nocturne_0")
        }
    }

    @Test fun analysisInputsUnionSelectedAbAndFavoritesWithoutDuplicates() {
        val state = TasteSessionState()
        state.recordCompletedAb(TasteEraGroup.ROMANTIC_IMPRESSIONIST, "atepp_03104")
        state.addFavorite("atepp_03104")
        state.addFavorite("chopin_nocturne_0")
        state.addFavorite("bach_goldberg_0")
        assertEquals(setOf("atepp_03104", "chopin_nocturne_0"),
            state.analysisPerformanceIdsFor(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
        assertEquals(setOf("bach_goldberg_0"),
            state.analysisPerformanceIdsFor(TasteEraGroup.BAROQUE))
        state.removeFavorite("atepp_03104")
        assertEquals(setOf("atepp_03104", "chopin_nocturne_0"),
            state.analysisPerformanceIdsFor(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
        state.removeFavorite("chopin_nocturne_0")
        assertEquals(setOf("atepp_03104"),
            state.analysisPerformanceIdsFor(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
    }

    @Test fun legacyGroupRecordUsesPerformanceMetadataInsteadOfAmbiguousOldLabel() {
        val legacy = TasteEraGroup.BAROQUE_CLASSICAL
        val state = TasteSessionState(abRecords = mapOf(
            legacy to AbPreferenceRecord(legacy, "mozart_requiem_0")
        ))
        assertFalse(state.hasTaste(TasteEraGroup.BAROQUE))
        assertEquals(setOf("mozart_requiem_0"),
            state.analysisPerformanceIdsFor(TasteEraGroup.CLASSICAL))
        assertTrue(state.hasCompletedAbForEra(TasteEraGroup.CLASSICAL))
    }

    @Test fun initialOptionCanBeUnsureWithoutInventingAnotherEra() {
        val state = TasteSessionState()
        state.completeColdStart(
            InitialEraChoice.UNSURE, TasteEraGroup.ROMANTIC_IMPRESSIONIST, "atepp_03104"
        )
        assertTrue(state.isColdStartCompleted)
        assertEquals(InitialEraChoice.UNSURE, state.initialEraChoice)
        assertEquals(TasteEraGroup.ROMANTIC_IMPRESSIONIST, state.coldStartRecord?.preference?.eraGroup)
        assertTrue(state.hasTaste(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
        assertTrue(state.favoritePerformanceIds.isEmpty())
        val ids = state.analysisPerformanceIdsFor(TasteEraGroup.ROMANTIC_IMPRESSIONIST)
        assertEquals(setOf("atepp_03104"), ids)
        val result = requireNotNull(mockTasteAnalysisFor(TasteEraGroup.ROMANTIC_IMPRESSIONIST, ids))
        assertEquals(TasteAnalysisSource.MOCK, result.source)
        assertEquals(TasteAnalysisStatus.MOCK_READY,
            EraTasteUiState(TasteEraGroup.ROMANTIC_IMPRESSIONIST, ids, result).status)
    }

    @Test fun completedColdStartExampleSurvivesSameEraServiceFavorite() {
        val service = AteppServiceCatalog(File("src/main/assets/atepp_catalog.csv")
            .inputStream().use(AteppCatalog::fromCsv))
        val state = TasteSessionState()
        state.performanceResolver = { id ->
            service.performanceByAndroidId(id) ?: mockPerformanceById(id)
        }
        state.eraResolver = { id ->
            state.performanceResolver(id)?.workId?.let { workId ->
                service.works.find { it.id == workId }?.tasteEraGroup
            }
        }
        val era = TasteEraGroup.ROMANTIC_IMPRESSIONIST
        state.completeColdStart(InitialEraChoice.ROMANTIC_IMPRESSIONIST, era, "atepp_03104")
        fun uiState(): EraTasteUiState = EraTasteUiState(
            era, state.analysisPerformanceIdsFor(era), completedChoiceTasteAnalysisFor(era, state)
        )
        assertEquals(TasteAnalysisStatus.MOCK_READY, uiState().status)
        state.addFavorite("atepp_03117")
        assertEquals(setOf("atepp_03104", "atepp_03117"), state.analysisPerformanceIdsFor(era))
        val withFavorite = uiState()
        assertEquals(TasteAnalysisStatus.MOCK_READY, withFavorite.status)
        assertEquals(TasteAnalysisSource.MOCK, withFavorite.result?.source)
        assertEquals(setOf("atepp_03104"), withFavorite.resultPerformanceIds)
        assertEquals("atepp_03104", state.coldStartRecord?.preference?.performanceId)
        assertNull(completedChoiceTasteAnalysisFor(TasteEraGroup.CLASSICAL, state))
        assertEquals(TasteAnalysisStatus.EMPTY,
            EraTasteUiState(TasteEraGroup.CLASSICAL,
                state.analysisPerformanceIdsFor(TasteEraGroup.CLASSICAL)).status)
        state.removeFavorite("atepp_03117")
        assertEquals(TasteAnalysisStatus.MOCK_READY, uiState().status)
        assertEquals(setOf("atepp_03104"), state.analysisPerformanceIdsFor(era))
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
            InitialEraChoice.BAROQUE,
            TasteEraGroup.BAROQUE,
            "bach_goldberg_0"
        )
        state.clearForLogout()
        assertTrue(state.favoritePerformanceIds.isEmpty())
        assertTrue(state.favoriteAddedAtById.isEmpty())
        assertTrue(state.completedAbByEra.isEmpty())
        assertFalse(state.isColdStartCompleted)
    }
}
