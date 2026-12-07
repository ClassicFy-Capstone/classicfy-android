package com.classicfy.app.ui.taste

import androidx.compose.runtime.saveable.SaverScope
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
    @Test fun myAdditionalAbSelectionPreservesColdStartAndFavoritesAcrossSaver() {
        val service = AteppServiceCatalog(File("src/main/assets/atepp_catalog.csv")
            .inputStream().use(AteppCatalog::fromCsv))
        val state = TasteSessionState()
        state.eraResolver = { id ->
            service.performanceByAndroidId(id)?.workId?.let { workId ->
                service.works.find { it.id == workId }?.tasteEraGroup
            }
        }
        state.completeColdStart(InitialEraChoice.BAROQUE,
            TasteEraGroup.BAROQUE, "performance_2686")
        state.addFavorite("performance_3104")
        assertNull(state.completedAbByEra[TasteEraGroup.CLASSICAL])

        state.recordCompletedAb(TasteEraGroup.CLASSICAL, "performance_6539")
        val saveScope = object : SaverScope {
            override fun canBeSaved(value: Any): Boolean = true
        }
        val saved = with(TasteSessionState.Saver) { with(saveScope) { save(state) } }
        val restored = requireNotNull(TasteSessionState.Saver.restore(requireNotNull(saved)))
        restored.eraResolver = state.eraResolver
        assertEquals("performance_2686", restored.coldStartRecord?.preference?.performanceId)
        assertEquals(InitialEraChoice.BAROQUE, restored.initialEraChoice)
        assertEquals("performance_6539", restored.completedAbByEra[TasteEraGroup.CLASSICAL]?.performanceId)
        assertEquals(setOf("performance_6539"),
            restored.analysisPerformanceIdsFor(TasteEraGroup.CLASSICAL))
        assertEquals(setOf("performance_3104"), restored.favoritePerformanceIds)
    }

    @Test fun everyCatalogPerformanceResolvesThroughItsWork() {
        val works = mockWorks.associateBy { it.id }
        for (performance in allMockPerformances()) {
            val work = requireNotNull(works[performance.workId])
            assertEquals(work.tasteEraGroup, tasteEraGroupForPerformance(performance.id))
        }
        assertNull(tasteEraGroupForPerformance("unknown_performance"))
        assertNull(tasteEraGroupForPerformance("asap_MaslovV02M"))
        assertEquals(TasteEraGroup.ROMANTIC_IMPRESSIONIST, tasteEraGroupForPerformance("performance_3104"))
        assertEquals(TasteEraGroup.ROMANTIC_IMPRESSIONIST, tasteEraGroupForPerformance("performance_3108"))
        assertNull(tasteEraGroupForPerformance("performance_3117"))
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
            mockWorks.first { it.id == "composition_655" }.tasteEraGroup)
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
        val singleId = service.performancesFor("composition_580").single().id
        state.addFavorite(singleId, nowMs = 10L)
        state.addFavorite("performance_3117", nowMs = 20L)
        assertEquals(setOf(singleId, "performance_3117"), state.favoritePerformanceIds)
        assertTrue(TasteEraGroup.activeEntries.all { singleId !in state.favoritesFor(it) })
        assertEquals(setOf("performance_3117"),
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
        val state = TasteSessionState(favoriteIds = setOf("performance_5798", "performance_3104"))
        state.performanceResolver = service::performanceByAndroidId
        state.eraResolver = { id ->
            state.performanceResolver(id)?.workId?.let { workId ->
                service.works.find { it.id == workId }?.tasteEraGroup
            }
        }
        assertEquals(setOf("performance_5798", "performance_3104"), state.favoritePerformanceIds)
        assertEquals(listOf("performance_3104"), state.favoritePerformanceIds.mapNotNull(
            service::performanceByAndroidId).map { it.id })
        assertEquals(setOf("performance_3104"),
            state.analysisPerformanceIdsFor(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
        assertNull(state.performanceResolver("performance_5798"))
    }

    @Test fun favoritesStartEmptyAndUseOneSourceForTabsAndEraProjection() {
        val state = TasteSessionState()
        assertTrue(state.favoritePerformanceIds.isEmpty())
        assertFalse(state.isColdStartCompleted)
        assertNull(state.initialEraChoice)
        state.addFavorite("performance_3104", nowMs = 100L)
        state.addFavorite("performance_3104", nowMs = 200L)
        assertEquals(setOf("performance_3104"), state.favoritePerformanceIds)
        assertEquals(100L, state.favoriteAddedAtById["performance_3104"])
        assertEquals(setOf("performance_3104"), state.favoritesFor(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
        assertTrue(state.hasTaste(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
        assertFalse(state.hasTaste(TasteEraGroup.CLASSICAL))
        state.toggleFavorite("performance_3104")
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
        state.recordCompletedAb(TasteEraGroup.ROMANTIC_IMPRESSIONIST, "performance_3104")
        state.addFavorite("performance_3104")
        state.addFavorite("chopin_nocturne_0")
        state.addFavorite("bach_goldberg_0")
        assertEquals(setOf("performance_3104", "chopin_nocturne_0"),
            state.analysisPerformanceIdsFor(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
        assertEquals(setOf("bach_goldberg_0"),
            state.analysisPerformanceIdsFor(TasteEraGroup.BAROQUE))
        state.removeFavorite("performance_3104")
        assertEquals(setOf("performance_3104", "chopin_nocturne_0"),
            state.analysisPerformanceIdsFor(TasteEraGroup.ROMANTIC_IMPRESSIONIST))
        state.removeFavorite("chopin_nocturne_0")
        assertEquals(setOf("performance_3104"),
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
        val service = AteppServiceCatalog(File("src/main/assets/atepp_catalog.csv")
            .inputStream().use(AteppCatalog::fromCsv))
        val state = TasteSessionState()
        state.eraResolver = { id ->
            service.performanceByAndroidId(id)?.workId?.let { workId ->
                service.works.find { it.id == workId }?.tasteEraGroup
            }
        }
        assertEquals(TasteEraGroup.CLASSICAL, state.assignUnsureEra { 1 })
        state.completeColdStart(
            InitialEraChoice.UNSURE, TasteEraGroup.CLASSICAL, "performance_6523"
        )
        assertTrue(state.isColdStartCompleted)
        assertEquals(InitialEraChoice.UNSURE, state.initialEraChoice)
        assertEquals(TasteEraGroup.CLASSICAL, state.coldStartRecord?.preference?.eraGroup)
        assertTrue(state.hasTaste(TasteEraGroup.CLASSICAL))
        assertTrue(state.favoritePerformanceIds.isEmpty())
        val ids = state.analysisPerformanceIdsFor(TasteEraGroup.CLASSICAL)
        assertEquals(setOf("performance_6523"), ids)
        assertNull(completedChoiceTasteAnalysisFor(TasteEraGroup.CLASSICAL, state))
        assertEquals(TasteAnalysisStatus.PENDING,
            EraTasteUiState(TasteEraGroup.CLASSICAL, ids).status)
        assertThrows(IllegalArgumentException::class.java) {
            TasteSessionState().apply { assignUnsureEra { 1 } }.completeColdStart(
                InitialEraChoice.UNSURE, TasteEraGroup.ROMANTIC_IMPRESSIONIST, "performance_3104")
        }
    }

    @Test fun unsureDrawCoversThreeErasAndIsSavedBeforeComparisonCompletion() {
        val saveScope = object : SaverScope {
            override fun canBeSaved(value: Any): Boolean = true
        }
        TasteEraGroup.activeEntries.forEachIndexed { index, expected ->
            val state = TasteSessionState()
            assertEquals(expected, state.assignUnsureEra { index })
            assertEquals(expected, state.assignUnsureEra {
                fail("An existing Cold Start draw must never be repeated")
                0
            })
            val saved = with(TasteSessionState.Saver) { with(saveScope) { save(state) } }
            val restored = requireNotNull(TasteSessionState.Saver.restore(requireNotNull(saved)))
            assertEquals(expected, restored.pendingUnsureEra)
            assertEquals(expected, restored.assignUnsureEra {
                fail("Restoration must retain the original draw")
                0
            })
            restored.clearForLogout()
            assertNull(restored.pendingUnsureEra)
        }
    }

    @Test fun savedStateFromBeforeUnsureDrawFieldRemainsReadable() {
        val service = AteppServiceCatalog(File("src/main/assets/atepp_catalog.csv")
            .inputStream().use(AteppCatalog::fromCsv))
        val state = TasteSessionState()
        state.eraResolver = { id ->
            service.performanceByAndroidId(id)?.workId?.let { workId ->
                service.works.find { it.id == workId }?.tasteEraGroup
            }
        }
        state.assignUnsureEra { 1 }
        state.completeColdStart(InitialEraChoice.UNSURE,
            TasteEraGroup.CLASSICAL, "performance_6523")
        val saveScope = object : SaverScope {
            override fun canBeSaved(value: Any): Boolean = true
        }
        val saved = with(TasteSessionState.Saver) { with(saveScope) { save(state) } }
        val savedList = requireNotNull(saved) as List<*>
        val keyIndex = savedList.indexOf("unsureEra")
        assertTrue(keyIndex >= 0)
        val legacySaved = savedList.filterIndexed { index, _ ->
            index != keyIndex && index != keyIndex + 1
        }
        val restored = requireNotNull(TasteSessionState.Saver.restore(legacySaved))
        assertNull(restored.pendingUnsureEra)
        assertEquals(InitialEraChoice.UNSURE, restored.initialEraChoice)
        assertEquals(TasteEraGroup.CLASSICAL, restored.coldStartRecord?.preference?.eraGroup)
        assertEquals("performance_6523", restored.coldStartRecord?.preference?.performanceId)
    }

    @Test fun selectedServicePairsRestoreTheirOriginalChoiceAndStayPendingWithoutAiAnalysis() {
        val service = AteppServiceCatalog(File("src/main/assets/atepp_catalog.csv")
            .inputStream().use(AteppCatalog::fromCsv))
        val cases = listOf(
            Triple(InitialEraChoice.BAROQUE, TasteEraGroup.BAROQUE, "performance_2686"),
            Triple(InitialEraChoice.CLASSICAL, TasteEraGroup.CLASSICAL, "performance_6539"),
            Triple(InitialEraChoice.ROMANTIC_IMPRESSIONIST,
                TasteEraGroup.ROMANTIC_IMPRESSIONIST, "performance_1392"),
            Triple(InitialEraChoice.UNSURE, TasteEraGroup.CLASSICAL, "performance_6523")
        )
        val saveScope = object : SaverScope {
            override fun canBeSaved(value: Any): Boolean = true
        }
        cases.forEach { (choice, era, id) ->
            val state = TasteSessionState()
            if (choice == InitialEraChoice.UNSURE) state.assignUnsureEra { 1 }
            state.eraResolver = { performanceId ->
                service.performanceByAndroidId(performanceId)?.workId?.let { workId ->
                    service.works.find { it.id == workId }?.tasteEraGroup
                }
            }
            state.completeColdStart(choice, era, id)
            val saved = with(TasteSessionState.Saver) { with(saveScope) { save(state) } }
            val restored = requireNotNull(TasteSessionState.Saver.restore(requireNotNull(saved)))
            restored.eraResolver = state.eraResolver
            assertEquals(choice, restored.initialEraChoice)
            assertEquals(era, restored.coldStartRecord?.preference?.eraGroup)
            assertEquals(id, restored.coldStartRecord?.preference?.performanceId)
            assertEquals(id, restored.completedAbByEra[era]?.performanceId)
            if (choice == InitialEraChoice.UNSURE) {
                assertEquals(era, restored.pendingUnsureEra)
            }
            val ids = restored.analysisPerformanceIdsFor(era)
            assertEquals(setOf(id), ids)
            assertNull(completedChoiceTasteAnalysisFor(era, restored))
            assertEquals(TasteAnalysisStatus.PENDING, EraTasteUiState(era, ids).status)
        }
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
        state.completeColdStart(InitialEraChoice.ROMANTIC_IMPRESSIONIST, era, "performance_3104")
        fun uiState(): EraTasteUiState = EraTasteUiState(
            era, state.analysisPerformanceIdsFor(era), completedChoiceTasteAnalysisFor(era, state)
        )
        assertEquals(TasteAnalysisStatus.MOCK_READY, uiState().status)
        state.addFavorite("performance_3117")
        assertEquals(setOf("performance_3104", "performance_3117"), state.analysisPerformanceIdsFor(era))
        val withFavorite = uiState()
        assertEquals(TasteAnalysisStatus.MOCK_READY, withFavorite.status)
        assertEquals(TasteAnalysisSource.MOCK, withFavorite.result?.source)
        assertEquals(setOf("performance_3104"), withFavorite.resultPerformanceIds)
        assertEquals("performance_3104", state.coldStartRecord?.preference?.performanceId)
        assertNull(completedChoiceTasteAnalysisFor(TasteEraGroup.CLASSICAL, state))
        assertEquals(TasteAnalysisStatus.EMPTY,
            EraTasteUiState(TasteEraGroup.CLASSICAL,
                state.analysisPerformanceIdsFor(TasteEraGroup.CLASSICAL)).status)
        state.removeFavorite("performance_3117")
        assertEquals(TasteAnalysisStatus.MOCK_READY, uiState().status)
        assertEquals(setOf("performance_3104"), state.analysisPerformanceIdsFor(era))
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
