package com.classicfy.app.ui.taste

import com.classicfy.app.data.remote.dto.ColdStartEraDto
import com.classicfy.app.data.remote.dto.ColdStartOptionDto
import com.classicfy.app.data.remote.dto.ColdStartQuestionDto
import com.classicfy.app.data.remote.dto.ColdStartStatusDto
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.dto.LikeListDto
import com.classicfy.app.data.remote.dto.LikedPerformanceDto
import com.classicfy.app.data.remote.dto.PerformanceDetailDto
import com.classicfy.app.data.remote.dto.PerformanceFeaturesDto
import com.classicfy.app.data.remote.dto.PerformanceKeywordsDto
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.data.taste.AxisKeywords
import com.classicfy.app.data.taste.PerformanceAnalysisCache
import com.classicfy.app.data.taste.PerformanceAnalysisLookup
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** STEP 4-C-1: the A/B selection follows the server's Cold Start status; per-performance analysis. */
class AbSelectionSyncTest {
    private fun era(group: EraGroupDto, completed: Boolean = false, selected: String? = null) =
        ColdStartEraDto(group, completed, !completed, completed, null,
            ColdStartQuestionDto("composition_1", listOf(ColdStartOptionDto("A", "performance_${group.ordinal}1"),
                ColdStartOptionDto("B", "performance_${group.ordinal}2"))), selected)

    private fun status(baroque: ColdStartEraDto = era(EraGroupDto.BAROQUE),
                       classical: ColdStartEraDto = era(EraGroupDto.CLASSICAL_TRANSITION)) =
        ColdStartStatusDto(listOf(baroque, classical, era(EraGroupDto.ROMANTIC_IMPRESSIONIST)))

    private val features = PerformanceFeaturesDto(0.1, 0.2, -0.3, 0.4, -0.5)

    private fun liked(id: String, withAnalysis: Boolean = true) = LikedPerformanceDto(
        id, "composition_9", "Title", "composer_1", "Composer", "artist_1", null, EraGroupDto.BAROQUE,
        "2026-12-01T10:00:00Z", features.takeIf { withAnalysis },
        PerformanceKeywordsDto("역동적인", "정석적인", null).takeIf { withAnalysis })

    private fun likes(vararg items: LikedPerformanceDto) = LikeListDto(items.toList(), items.size)

    /** Like ClassicFyApp before a work is loaded: nothing resolves an unknown Backend ID. */
    private fun state(abRecords: Map<TasteEraGroup, AbPreferenceRecord> = emptyMap()) =
        TasteSessionState(abRecords = abRecords).apply { eraResolver = { null } }

    private fun ids(state: TasteSessionState) = state.completedAbByEra.mapValues { it.value.performanceId }

    @Test fun serverSelectionRestoresTheRecordAndItsInput() {
        val s = state()
        s.applyServerSnapshot(likes(), status(baroque = era(EraGroupDto.BAROQUE, true, "performance_02")))
        assertEquals(mapOf(TasteEraGroup.BAROQUE to "performance_02"), ids(s))
        assertEquals(setOf("performance_02"), s.analysisPerformanceIdsFor(TasteEraGroup.BAROQUE))
        assertTrue(s.analysisPerformanceIdsFor(TasteEraGroup.CLASSICAL).isEmpty())
    }

    @Test fun nullKeepsALocalRecordAndTheServerWinsWhenItKnows() {
        val local = mapOf(TasteEraGroup.BAROQUE to AbPreferenceRecord(TasteEraGroup.BAROQUE, "performance_01"))
        val s = state(local)
        s.applyColdStartStatus(status(baroque = era(EraGroupDto.BAROQUE, completed = true)))
        assertEquals(mapOf(TasteEraGroup.BAROQUE to "performance_01"), ids(s)) // null: not "no selection"
        s.applyColdStartStatus(status(baroque = era(EraGroupDto.BAROQUE, true, "performance_02")))
        assertEquals(mapOf(TasteEraGroup.BAROQUE to "performance_02"), ids(s))
        s.applyColdStartStatus(status(baroque = era(EraGroupDto.BAROQUE, true, "performance_99")))
        assertEquals("not an option: ignored", mapOf(TasteEraGroup.BAROQUE to "performance_02"), ids(s))
    }

    @Test fun aRecordTheServerDoesNotConfirmIsDropped() {
        // For example one restored by the Saver from an earlier account or a reset server state.
        val s = state(mapOf(TasteEraGroup.CLASSICAL to AbPreferenceRecord(TasteEraGroup.CLASSICAL, "performance_11")))
        s.applyServerSnapshot(likes(), status(classical = era(EraGroupDto.CLASSICAL_TRANSITION, completed = false,
            selected = "performance_11")))
        assertTrue(s.completedAbByEra.isEmpty())
        assertTrue(s.analysisPerformanceIdsFor(TasteEraGroup.CLASSICAL).isEmpty())
    }

    @Test fun logoutLeavesNothingForTheNextAccount() {
        val s = state()
        s.applyServerSnapshot(likes(liked("performance_7")), status(baroque = era(EraGroupDto.BAROQUE, true, "performance_01")))
        s.clearForLogout()
        assertTrue(s.completedAbByEra.isEmpty() && s.favoriteDetails.isEmpty())
        s.applyServerSnapshot(likes(), status())
        assertTrue(s.completedAbByEra.isEmpty())
        assertTrue(TasteEraGroup.activeEntries.all { s.analysisPerformanceIdsFor(it).isEmpty() })
    }

    @Test fun aSelectionThatIsAlsoLikedCountsOnceAndKeepsTheLikeAnalysis() {
        val s = state()
        s.applyServerSnapshot(likes(liked("performance_01"), liked("performance_5", withAnalysis = false)),
            status(baroque = era(EraGroupDto.BAROQUE, true, "performance_01")))
        assertEquals(setOf("performance_01", "performance_5"), s.analysisPerformanceIdsFor(TasteEraGroup.BAROQUE))
        assertEquals(AxisKeywords("역동적인", "정석적인", null), s.favoriteDetails["performance_01"]?.analysis?.keywords)
        assertNull(s.favoriteDetails["performance_5"]?.analysis)
    }

    @Test fun abAnalysesUseLikesFirstAndCallTheDetailApiOnceEach() = runBlocking {
        val calls = mutableListOf<String>()
        val cache = PerformanceAnalysisCache { id ->
            calls += id
            ApiResult.Success(PerformanceDetailDto(id, null, "composition_1", null, "composer_1", null, "artist_1",
                null, null, null, null, null, null, null, null, null, features, PerformanceKeywordsDto("차분한", null, null)))
        }
        val s = state()
        s.applyServerSnapshot(likes(liked("performance_01")), status(
            baroque = era(EraGroupDto.BAROQUE, true, "performance_01"),
            classical = era(EraGroupDto.CLASSICAL_TRANSITION, true, "performance_12")))
        repeat(3) {
            val result = s.abPerformanceAnalyses(cache)
            assertEquals(AxisKeywords("역동적인", "정석적인", null),
                (result.getValue(TasteEraGroup.BAROQUE) as PerformanceAnalysisLookup.Found).analysis?.keywords)
            assertEquals(AxisKeywords("차분한", null, null),
                (result.getValue(TasteEraGroup.CLASSICAL) as PerformanceAnalysisLookup.Found).analysis?.keywords)
        }
        assertEquals(listOf("performance_12"), calls) // the liked selection needs no call; no repeats
    }

    @Test fun aPreviousOptionOfTheSameEraIsRestoredOtherErasPreviousOptionsAreNot() {
        // The Backend may report a selection of the question served before the current one.
        val s = state()
        s.applyColdStartStatus(status(baroque = era(EraGroupDto.BAROQUE, true, "performance_2075"),
            classical = era(EraGroupDto.CLASSICAL_TRANSITION, true, "performance_2077")))
        assertEquals(mapOf(TasteEraGroup.BAROQUE to "performance_2075"), ids(s)) // 2077 is baroque's, not classical's
        assertEquals(setOf("performance_2075"), s.analysisPerformanceIdsFor(TasteEraGroup.BAROQUE))
        s.applyColdStartStatus(status(baroque = era(EraGroupDto.BAROQUE, false, "performance_2075")))
        assertTrue("an incomplete era keeps no record", s.completedAbByEra.isEmpty())
    }
}
