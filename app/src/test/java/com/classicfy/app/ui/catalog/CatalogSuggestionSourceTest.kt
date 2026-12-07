package com.classicfy.app.ui.catalog

import com.classicfy.app.data.remote.dto.CompositionDto
import com.classicfy.app.data.remote.dto.CompositionPageDto
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.ui.screen.search.Work
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogSuggestionSourceTest {
    private fun composition(n: Int) =
        CompositionDto("composition_$n", "Title $n", "composer_1", "Wolfgang Amadeus Mozart", null, 1)

    private val calls = mutableListOf<Pair<Int, Int>>()

    /** A Backend with works 1..[total], answered page by page; [failAt] fails that offset. */
    private fun backend(total: Int, failAt: Int? = null, shrinkTotalTo: Int? = null) =
        CatalogSuggestionSource(pageSize = 2, fetch = { offset, limit ->
            calls += offset to limit
            if (offset == failAt) ApiResult.Failure(ApiError.Network)
            else ApiResult.Success(CompositionPageDto(
                (offset + 1..minOf(offset + limit, total)).map(::composition),
                shrinkTotalTo ?: total, limit, offset))
        })

    @Test fun allPagesAreLoadedOnceUntilTheReportedTotal() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val source = backend(total = 5)
        source.start(scope)
        source.start(scope)
        source.start(scope)
        assertEquals("one load per session, pages until total", listOf(0 to 2, 2 to 2, 4 to 2), calls)
        assertEquals((1..5).map { "composition_$it" }, source.works?.map(Work::id))
        assertEquals("Title 3", source.works?.get(2)?.title)
    }

    @Test fun aFailedPageKeepsNoPartialListAndIsNotResent() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val source = backend(total = 5, failAt = 2)
        source.start(scope)
        source.start(scope)
        assertNull(source.works)
        assertEquals(listOf(0 to 2, 2 to 2), calls)
    }

    @Test fun pagesThatDoNotAddUpToTotalAreNotKept() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        // A page that repeats IDs (the list shifted while paging) leaves a work out.
        val source = CatalogSuggestionSource(pageSize = 2, fetch = { offset, limit ->
            calls += offset to limit
            val ids = if (offset == 0) listOf(1, 2) else listOf(2, 3)
            ApiResult.Success(CompositionPageDto(ids.map(::composition), 4, limit, offset))
        })
        source.start(scope)
        assertNull(source.works)
    }

    @Test fun aCancelledSessionLeavesNothingBehind() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val answer = CompletableDeferred<ApiResult<CompositionPageDto>>()
        val source = CatalogSuggestionSource(pageSize = 2, fetch = { _, _ -> answer.await() })
        source.start(scope)
        scope.cancel()
        answer.complete(ApiResult.Success(CompositionPageDto(listOf(composition(1)), 1, 2, 0)))
        assertNull(source.works)
    }

    @Test fun suggestionsUseBackendTitlesAndNeverBundledVariants() {
        val bundled = listOf(Work("composition_1", "Wolfgang Amadeus Mozart", "Bundled title", null,
            searchAliases = listOf("Bundled title (Live)")))
        val backend = listOf(Work("composition_1", "Wolfgang Amadeus Mozart", "Backend title", null),
            Work("composition_655", "Claude Debussy", "Suite bergamasque: III. Clair de lune", null))

        val loaded = serverSuggestionTerms(backend, bundled)
        assertTrue("Backend title" in loaded && "Wolfgang Amadeus Mozart" in loaded)
        assertTrue("달빛" in loaded && "드뷔시" in loaded)
        assertFalse(loaded.any { it.startsWith("Bundled") })

        val fallback = serverSuggestionTerms(null, bundled)
        assertEquals(listOf("Wolfgang Amadeus Mozart", "드뷔시", "달빛", "Debussy", "Clair de lune"), fallback)
    }
}
