package com.classicfy.app.ui.catalog

import com.classicfy.app.data.remote.dto.CompositionDto
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.dto.PerformanceDetailDto
import com.classicfy.app.data.remote.dto.PerformanceListDto
import com.classicfy.app.data.remote.dto.PerformanceSummaryDto
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.ui.screen.performance.AteppPlaybackState
import com.classicfy.app.ui.screen.search.MusicEra
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkPerformancesLoaderTest {
    private class FakeSource : WorkCatalogSource {
        val requested = mutableListOf<String>()
        var composition: ApiResult<CompositionDto> = ApiResult.Success(CompositionDto("composition_655",
            "Suite bergamasque: III. Clair de lune", "composer_3", "Claude Debussy",
            EraGroupDto.ROMANTIC_IMPRESSIONIST, 3))
        var list: ApiResult<PerformanceListDto> = ApiResult.Success(PerformanceListDto("composition_655", listOf(
            summary("performance_3108", "5U-SCt8XP5c", 14.9674, 41.3867),
            summary("performance_3104", "-w2XgZpMMwc", 14.8329, 43.4766),
            summary("performance_3110", "ABCDEFGHIJK", 14.0, 14.0),
            summary("performance_3111", null, null, null)
        ), 4))
        var detail: ApiResult<PerformanceDetailDto> = ApiResult.Success(detail("performance_3104", "composition_655"))

        override suspend fun composition(compositionId: String) = composition.also { requested += compositionId }
        override suspend fun compositionPerformances(compositionId: String) =
            list.also { requested += "$compositionId/performances" }
        override suspend fun performance(performanceId: String) = detail.also { requested += performanceId }
    }

    private companion object {
        fun summary(id: String, video: String?, start: Double?, end: Double?) = PerformanceSummaryDto(
            id, "artist", if (id == "performance_3111") null else "Artist $id", "Album",
            EraGroupDto.ROMANTIC_IMPRESSIONIST, video, start, end, 300.0)

        fun detail(id: String, composition: String) = PerformanceDetailDto(id, "03104", composition, "T",
            "composer_3", "Claude Debussy", "artist", "Emil Gilels", "Album", EraGroupDto.ROMANTIC_IMPRESSIONIST,
            "-w2XgZpMMwc", 14.8329, 43.4766, 300.0, listOf(1, 0, -1), listOf(0.5))
    }

    @Test fun workAndPerformancesComeFromTheBackendWithItsEraAndClips() = runBlocking {
        val source = FakeSource()
        val state = loadWorkPerformances(source, "composition_655", null) { id ->
            mapOf("performance_3104" to "03104", "performance_3108" to "03108")[id]
        } as WorkPerformancesState.Loaded
        assertEquals(listOf("composition_655", "composition_655/performances"), source.requested)
        assertEquals("Claude Debussy", state.work.composer)
        assertEquals(MusicEra.ROMANTIC, state.work.era)
        val all = state.tabs.all
        assertEquals("server order", listOf("performance_3108", "performance_3104", "performance_3110",
            "performance_3111"), all.map { it.performance.id })
        assertTrue(all.all { it.performance.workId == "composition_655" })
        assertEquals("03104", all[1].performance.ateppPerfId)
        assertEquals(AteppPlaybackState.SERVICE_REVIEWED, all[0].playbackState)
        assertEquals(AteppPlaybackState.SERVICE_REVIEWED, all[1].playbackState)
        assertEquals("-w2XgZpMMwc", all[1].videoId)
        assertEquals(43.4766, all[1].highlightEndSeconds!!, 0.0)
        assertEquals(AteppPlaybackState.INVALID_METADATA, all[2].playbackState)
        assertNull("an invalid range is never offered to the player", all[2].videoId)
        assertEquals(AteppPlaybackState.UNAVAILABLE, all[3].playbackState)
        assertEquals(UNKNOWN_ARTIST, all[3].performance.performer)
        assertNull(state.selectedPerformanceId)
    }

    @Test fun reviewedStateNeedsTheExactReviewedVideoAndRange() = runBlocking {
        val source = FakeSource().apply {
            list = ApiResult.Success(PerformanceListDto("composition_655",
                listOf(summary("performance_3104", "-w2XgZpMMwc", 14.8329, 44.0)), 1))
        }
        val state = loadWorkPerformances(source, "composition_655", null) as WorkPerformancesState.Loaded
        assertEquals(AteppPlaybackState.AUTO_CANDIDATE, state.tabs.all.single().playbackState)
    }

    @Test fun selectedPerformanceIsKeptOnlyWhenTheBackendConfirmsItsWork() = runBlocking {
        val confirmed = FakeSource()
        val state = loadWorkPerformances(confirmed, "composition_655", "performance_3104")
            as WorkPerformancesState.Loaded
        assertEquals("performance_3104", state.selectedPerformanceId)
        assertTrue("performance_3104" in confirmed.requested)

        val otherWork = FakeSource().apply { detail = ApiResult.Success(detail("performance_3104", "composition_1")) }
        assertNull((loadWorkPerformances(otherWork, "composition_655", "performance_3104")
            as WorkPerformancesState.Loaded).selectedPerformanceId)

        val missing = FakeSource().apply { detail = ApiResult.Failure(ApiError.NotFound(null)) }
        assertNull((loadWorkPerformances(missing, "composition_655", "performance_3104")
            as WorkPerformancesState.Loaded).selectedPerformanceId)
    }

    @Test fun mockIdsAreNeverSent() = runBlocking {
        val source = FakeSource()
        assertTrue(loadWorkPerformances(source, "bach_goldberg", null) is WorkPerformancesState.Failed)
        val state = loadWorkPerformances(source, "composition_655", "asap_Hebert03M") as WorkPerformancesState.Loaded
        assertNull(state.selectedPerformanceId)
        assertTrue(source.requested.none { it.startsWith("bach_") || it.startsWith("asap_") })
    }

    @Test fun anyFailureIsReturnedForRetryWithoutLocalFallback() = runBlocking {
        val down = FakeSource().apply { list = ApiResult.Failure(ApiError.ServiceUnavailable(null)) }
        val failed = loadWorkPerformances(down, "composition_655", null) as WorkPerformancesState.Failed
        assertTrue(failed.error is ApiError.ServiceUnavailable)

        val gone = FakeSource().apply { composition = ApiResult.Failure(ApiError.NotFound(null)) }
        assertTrue((loadWorkPerformances(gone, "composition_655", null) as WorkPerformancesState.Failed)
            .error is ApiError.NotFound)

        val detailDown = FakeSource().apply { detail = ApiResult.Failure(ApiError.Network) }
        assertSame(ApiError.Network, (loadWorkPerformances(detailDown, "composition_655", "performance_3104")
            as WorkPerformancesState.Failed).error)

        val wrongWork = FakeSource().apply {
            list = ApiResult.Success(PerformanceListDto("composition_1", emptyList(), 0))
        }
        assertSame(ApiError.ResponseContract, (loadWorkPerformances(wrongWork, "composition_655", null)
            as WorkPerformancesState.Failed).error)
    }

    @Test fun anEmptyWorkLoadsAsAnEmptyList() = runBlocking {
        val empty = FakeSource().apply { list = ApiResult.Success(PerformanceListDto("composition_655", emptyList(), 0)) }
        assertTrue((loadWorkPerformances(empty, "composition_655", null) as WorkPerformancesState.Loaded)
            .tabs.all.isEmpty())
    }
}
