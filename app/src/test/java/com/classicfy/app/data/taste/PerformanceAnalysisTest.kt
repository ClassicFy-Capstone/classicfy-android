package com.classicfy.app.data.taste

import com.classicfy.app.data.remote.ClassicFyJson
import com.classicfy.app.data.remote.dto.ColdStartEraDto
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.dto.LikedPerformanceDto
import com.classicfy.app.data.remote.dto.PerformanceDetailDto
import com.classicfy.app.data.remote.dto.PerformanceFeaturesDto
import com.classicfy.app.data.remote.dto.PerformanceKeywordsDto
import com.classicfy.app.data.remote.dto.PerformanceSummaryDto
import com.classicfy.app.data.remote.dto.RecommendedPerformanceDto
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.ui.catalog.toRecommendation
import com.classicfy.app.ui.screen.search.Work
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** STEP 4-C-1: per-performance features/keywords and eraKeyword in the data layer. */
class PerformanceAnalysisTest {
    private val featuresJson =
        """{"tempo":0.11,"dynamics":-0.22,"rubato":0.0,"articulation":0.44,"pedaling":-1.0}"""
    private val features = PerformanceFeaturesDto(0.11, -0.22, 0.0, 0.44, -1.0)
    private val partialKeywordsJson = """{"energy":"역동적인","flexibility":null,"texture":"또렷한"}"""

    private fun summaryJson(extra: String) =
        """{"performanceID":"performance_1","artistID":"artist_1","artistName":"A","albumName":null,""" +
            """"eraGroup":"baroque","youtubeVideoID":null,"clipStartSeconds":null,"clipEndSeconds":null,""" +
            """"fullDurationSeconds":null$extra}"""

    private inline fun <reified T> decode(json: String): T = ClassicFyJson.decodeFromString(json)

    @Test fun everyPerformanceDtoDecodesFeaturesAndKeywordsByName() {
        val pair = ""","features":$featuresJson,"keywords":$partialKeywordsJson"""
        val summary = decode<PerformanceSummaryDto>(summaryJson(pair))
        assertEquals(features, summary.features)
        assertEquals(PerformanceKeywordsDto("역동적인", null, "또렷한"), summary.keywords)

        val recommended = decode<RecommendedPerformanceDto>(summaryJson(""","rank":1,"similarityScore":0.5$pair"""))
        assertEquals(features, recommended.features)
        val kept = recommended.toSummary()
        assertEquals(recommended.features, kept.features)
        assertEquals(recommended.keywords, kept.keywords)

        val detail = decode<PerformanceDetailDto>(
            """{"performanceID":"performance_1","sourcePerformanceID":null,"compositionID":"composition_1",""" +
                """"compositionTitle":null,"composerID":"composer_1","composerName":null,"artistID":"artist_1",""" +
                """"artistName":null,"albumName":null,"eraGroup":null,"youtubeVideoID":null,"clipStartSeconds":null,""" +
                """"clipEndSeconds":null,"fullDurationSeconds":null,"relativeBinary":[1,0],"relativeValue":[0.9,0.1]$pair}""")
        assertEquals(features, detail.features)
        assertEquals(listOf(0.9, 0.1), detail.relativeValue) // kept apart, never mixed in

        val liked = decode<LikedPerformanceDto>(
            """{"performanceID":"performance_1","compositionID":"composition_1","compositionTitle":null,""" +
                """"composerID":"composer_1","composerName":null,"artistID":"artist_1","artistName":null,""" +
                """"eraGroup":"baroque","createdAt":"2026-12-01T10:00:00Z"$pair}""")
        assertEquals(PerformanceAnalysis.from(features, liked.keywords), PerformanceAnalysis(
            PerformanceFeatures(0.11, -0.22, 0.0, 0.44, -1.0), AxisKeywords("역동적인", null, "또렷한")))
    }

    @Test fun nullAndMissingFieldsStayNull() {
        val explicit = decode<PerformanceSummaryDto>(summaryJson(""","features":null,"keywords":null"""))
        val older = decode<PerformanceSummaryDto>(summaryJson("")) // Backend before the fields existed
        listOf(explicit, older).forEach {
            assertNull(it.features); assertNull(it.keywords)
            assertNull(PerformanceAnalysis.from(it.features, it.keywords))
        }
        val era = decode<ColdStartEraDto>("""{"eraGroup":"baroque","isCompleted":true,"canStart":false,""" +
            """"hasEmbedding":true,"reason":null,"question":{"compositionID":"c","options":[]}}""")
        assertNull(era.selectedPerformanceID)
    }

    @Test fun onlyContractValuesBecomeAnAnalysis() {
        val keywords = PerformanceKeywordsDto(null, null, null)
        assertEquals(AxisKeywords(null, null, null), PerformanceAnalysis.from(features, keywords)?.keywords)
        assertNull(PerformanceAnalysis.from(features, null))
        assertNull(PerformanceAnalysis.from(null, keywords))
        assertNull(PerformanceAnalysis.from(features.copy(tempo = 1.01), keywords))
        assertNull(PerformanceAnalysis.from(features.copy(pedaling = Double.NaN), keywords))
        assertNull(PerformanceAnalysis.from(features, PerformanceKeywordsDto("밀당하는", null, null)))
    }

    @Test fun catalogMappingKeepsEachPerformancesOwnAnalysis() {
        val work = Work("composition_1", "Composer", "Title", null)
        val withData = decode<PerformanceSummaryDto>(summaryJson(""","features":$featuresJson,"keywords":$partialKeywordsJson"""))
        assertEquals(AxisKeywords("역동적인", null, "또렷한"),
            withData.toRecommendation(work)!!.performance.analysis?.keywords)
        assertNull(decode<PerformanceSummaryDto>(summaryJson("")).toRecommendation(work)!!.performance.analysis)
    }

    @Test fun eraKeywordStatesAreKeptApart() {
        assertEquals(UserEraKeywords.NotComputed, UserEraKeywords.from(null))
        val raw = listOf(listOf(null, "정석적인", "또렷한"), listOf<String?>(null, null, null),
            listOf("역동적인", "밀당하는", "부드러운"))
        val computed = UserEraKeywords.from(raw)
        fun state(era: EraGroupDto, input: Boolean = true) = eraKeywordDataState(computed, era, input)
        assertEquals(EraKeywordDataState.PARTIAL, state(EraGroupDto.BAROQUE))
        assertEquals(EraKeywordDataState.ALL_NULL, state(EraGroupDto.CLASSICAL_TRANSITION))
        assertEquals(EraKeywordDataState.NO_INPUT, state(EraGroupDto.CLASSICAL_TRANSITION, input = false))
        assertEquals(EraKeywordDataState.COMPLETE, state(EraGroupDto.ROMANTIC_IMPRESSIONIST))
        assertEquals(EraKeywordDataState.NOT_COMPUTED,
            eraKeywordDataState(UserEraKeywords.NotComputed, EraGroupDto.BAROQUE, hasInput = true))
        // Null axes stay null: nothing is filled in.
        assertEquals(AxisKeywords(null, "정석적인", "또렷한"),
            (computed as UserEraKeywords.Computed).byEra[EraGroupDto.BAROQUE])
        listOf(listOf(listOf<String?>(null, null, null)), raw.map { it.take(2) },
            listOf(listOf("밀당하는", null, null)) + raw.drop(1)).forEach {
            assertEquals(UserEraKeywords.Malformed, UserEraKeywords.from(it))
        }
    }

    private fun detailDto(id: String, withFeatures: Boolean) = PerformanceDetailDto(
        id, null, "composition_1", null, "composer_1", null, "artist_1", null, null, null, null, null, null,
        null, null, null,
        features = features.takeIf { withFeatures },
        keywords = PerformanceKeywordsDto("차분한", null, null).takeIf { withFeatures })

    @Test fun cacheCallsTheDetailApiOncePerAnsweredPerformance() = runBlocking {
        val calls = mutableListOf<String>()
        val gate = CompletableDeferred<Unit>()
        var fail = true
        val cache = PerformanceAnalysisCache { id ->
            calls += id
            if (id == "performance_1") gate.await()
            when {
                id == "performance_3" && fail -> ApiResult.Failure(ApiError.Network)
                else -> ApiResult.Success(detailDto(id, withFeatures = id == "performance_1"))
            }
        }
        val first = async { cache.lookup("performance_1") }
        val second = async { cache.lookup("performance_1") }
        yield()
        gate.complete(Unit)
        assertEquals(first.await(), second.await()) // concurrent lookups share one call
        assertEquals(AxisKeywords("차분한", null, null),
            (first.await() as PerformanceAnalysisLookup.Found).analysis?.keywords)
        cache.lookup("performance_1")
        assertEquals(PerformanceAnalysisLookup.Found(null), cache.lookup("performance_2")) // "no data" is an answer
        cache.lookup("performance_2")
        assertEquals(PerformanceAnalysisLookup.Unavailable, cache.lookup("performance_3"))
        fail = false
        assertEquals(PerformanceAnalysisLookup.Found(null), cache.lookup("performance_3")) // failures retry
        assertEquals(listOf("performance_1", "performance_2", "performance_3", "performance_3"), calls)
    }
}
