package com.classicfy.app.ui.catalog

import com.classicfy.app.data.remote.dto.CompositionDto
import com.classicfy.app.data.remote.dto.CompositionPageDto
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.ui.screen.search.MusicEra
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogSearchControllerTest {
    private data class Call(val q: String, val offset: Int, val limit: Int,
        val answer: CompletableDeferred<ApiResult<CompositionPageDto>> = CompletableDeferred())

    private val calls = mutableListOf<Call>()
    private val loaded = mutableListOf<String>()
    private val controller = CatalogSearchController(
        fetch = { q, offset, limit -> Call(q, offset, limit).also { calls += it }.answer.await() },
        pageSize = 2,
        onWorksLoaded = { works -> loaded += works.map { it.id } }
    )

    private fun composition(n: Int, era: EraGroupDto? = EraGroupDto.CLASSICAL_TRANSITION) =
        CompositionDto("composition_$n", "Title $n", "composer_1", "Ludwig van Beethoven", era, 3)

    private fun page(total: Int, offset: Int, vararg ids: Int) =
        ApiResult.Success(CompositionPageDto(ids.map { composition(it) }, total, 2, offset))

    @Test fun koreanQueryIsConvertedAndPagesAreAppendedInServerOrder() = runBlocking {
        val first = async(start = CoroutineStart.UNDISPATCHED) { controller.search("베토벤") }
        assertEquals(Call("Beethoven", 0, 2).copy(answer = calls[0].answer), calls[0])
        assertTrue(controller.state.loading)
        calls[0].answer.complete(page(3, 0, 10, 2))
        first.await()
        val state = controller.state
        assertEquals("베토벤", state.query)
        assertEquals(listOf("composition_10", "composition_2"), state.works.map { it.id })
        assertEquals(MusicEra.CLASSICAL, state.works.first().era)
        assertTrue(state.hasMore)

        val more = async(start = CoroutineStart.UNDISPATCHED) { controller.loadMore() }
        assertEquals("Beethoven" to 2, calls[1].q to calls[1].offset)
        calls[1].answer.complete(page(3, 2, 7))
        more.await()
        assertEquals(listOf("composition_10", "composition_2", "composition_7"), controller.state.works.map { it.id })
        assertFalse(controller.state.hasMore)
        controller.loadMore()
        assertEquals("no request past the end", 2, calls.size)
        assertEquals(listOf("composition_10", "composition_2", "composition_7"), loaded)
    }

    @Test fun anAnswerForAnEarlierQueryNeverReplacesTheNewerOne() = runBlocking {
        val old = async(start = CoroutineStart.UNDISPATCHED) { controller.search("Chopin") }
        val new = async(start = CoroutineStart.UNDISPATCHED) { controller.search("Bach") }
        calls[1].answer.complete(page(1, 0, 397))
        new.await()
        calls[0].answer.complete(page(1, 0, 76))
        old.await()
        assertEquals("Bach", controller.state.query)
        assertEquals(listOf("composition_397"), controller.state.works.map { it.id })
        assertEquals(listOf("composition_397"), loaded)
    }

    @Test fun aLatePageForAClearedOrChangedSearchIsIgnored() = runBlocking {
        val first = async(start = CoroutineStart.UNDISPATCHED) { controller.search("Chopin") }
        calls[0].answer.complete(page(5, 0, 1, 2))
        first.await()
        val more = async(start = CoroutineStart.UNDISPATCHED) { controller.loadMore() }
        controller.clear()
        calls[1].answer.complete(page(5, 2, 3, 4))
        more.await()
        assertNull(controller.state.query)
        assertTrue(controller.state.works.isEmpty())
    }

    @Test fun firstPageFailureShowsTheErrorAndRetryRepeatsTheSameQuery() = runBlocking {
        val first = async(start = CoroutineStart.UNDISPATCHED) { controller.search("달빛") }
        calls[0].answer.complete(ApiResult.Failure(ApiError.ServiceUnavailable(null)))
        first.await()
        assertTrue(controller.state.error is ApiError.ServiceUnavailable)
        assertTrue(controller.state.works.isEmpty())
        // The same submitted query again does not resend while the error is shown ...
        val retry = async(start = CoroutineStart.UNDISPATCHED) { controller.retry() }
        assertEquals("Clair de lune", calls[1].q)
        calls[1].answer.complete(page(1, 0, 655))
        retry.await()
        assertNull(controller.state.error)
        assertEquals(listOf("composition_655"), controller.state.works.map { it.id })
        // ... and an identical search while results are shown sends nothing.
        controller.search("달빛")
        assertEquals(2, calls.size)
    }

    @Test fun nextPageFailureKeepsResultsAndRetryLoadsThatPage() = runBlocking {
        val first = async(start = CoroutineStart.UNDISPATCHED) { controller.search("Mozart") }
        calls[0].answer.complete(page(4, 0, 1, 2))
        first.await()
        val more = async(start = CoroutineStart.UNDISPATCHED) { controller.loadMore() }
        calls[1].answer.complete(ApiResult.Failure(ApiError.Network))
        more.await()
        assertSame(ApiError.Network, controller.state.error)
        assertEquals(2, controller.state.works.size)
        val retry = async(start = CoroutineStart.UNDISPATCHED) { controller.retry() }
        assertEquals(2, calls[2].offset)
        calls[2].answer.complete(page(4, 2, 3, 4))
        retry.await()
        assertEquals(4, controller.state.works.size)
    }

    @Test fun cancelledRequestDoesNotLeaveTheSearchLoading() = runBlocking {
        val job = async(start = CoroutineStart.UNDISPATCHED) { controller.search("Chopin") }
        job.cancel()
        yield()
        assertFalse(controller.state.loading)
        assertNull(controller.state.query)
        val again = async(start = CoroutineStart.UNDISPATCHED) { controller.search("Chopin") }
        assertEquals("the same query is requested again", 2, calls.size)
        calls[1].answer.complete(page(0, 0))
        again.await()
        assertTrue(controller.state.works.isEmpty())
        assertNull(controller.state.error)
    }

    @Test fun blankSearchSendsNothingAndNonBackendIdsAreLeftOut() = runBlocking {
        controller.search("   ")
        assertTrue(calls.isEmpty())
        val first = async(start = CoroutineStart.UNDISPATCHED) { controller.search("x") }
        calls[0].answer.complete(ApiResult.Success(CompositionPageDto(listOf(
            composition(1), composition(2).copy(compositionID = "bach_goldberg"), composition(3, era = null)
        ), 3, 2, 0)))
        first.await()
        assertEquals(listOf("composition_1", "composition_3"), controller.state.works.map { it.id })
        assertNull(controller.state.works[1].era)
        assertEquals("offset counts every received item", 3, controller.state.nextOffset)
    }
}
