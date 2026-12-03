package com.classicfy.app.ui.catalog

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.classicfy.app.data.remote.dto.CompositionPageDto
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.ui.screen.search.Work

/** What the search screen shows for one submitted query. */
internal data class CatalogSearchState(
    /** The text the user submitted; null when no search is active. */
    val query: String? = null,
    /** The converted Backend `q` that produced [works]. */
    val backendQuery: String? = null,
    val works: List<Work> = emptyList(),
    /** Backend count of all matches for the query. */
    val total: Int = 0,
    /** Next Backend offset (items received so far, including any left out by the mapping). */
    val nextOffset: Int = 0,
    val loading: Boolean = false,
    /** Failure of the last request; with no [works] it is the first page that failed. */
    val error: ApiError? = null
) {
    val hasMore: Boolean get() = query != null && nextOffset < total
}

/**
 * Backend catalog search with offset paging. Every request carries a token; a response is applied
 * only while its token is still the latest one, so an answer for an earlier query, an earlier page
 * or a cleared search never replaces newer results. Results of another session never arrive here:
 * the repository drops a response once the session changed, and the controller lives inside the
 * per-account part of the app.
 *
 * Calls are made by the screen's coroutine (cancelled when the query changes or the screen goes).
 */
internal class CatalogSearchController(
    private val fetch: suspend (query: String, offset: Int, limit: Int) -> ApiResult<CompositionPageDto>,
    private val pageSize: Int = PAGE_SIZE,
    /** Works seen in results, e.g. for a session cache; called only for applied results. */
    private val onWorksLoaded: (List<Work>) -> Unit = {}
) {
    var state by mutableStateOf(CatalogSearchState())
        private set

    private var token = 0L

    /**
     * Starts a search for [query] unless the same query is already shown or loading; [force]
     * repeats it (retry). A blank query clears the search without a request.
     */
    suspend fun search(query: String, force: Boolean = false) {
        val text = query.trim()
        val backendQuery = KoreanCatalogQuery.toBackendQuery(text)
        if (backendQuery == null) {
            clear()
            return
        }
        val current = state
        if (!force && current.query == text && (current.loading || current.error == null)) return
        val myToken = ++token
        state = CatalogSearchState(query = text, backendQuery = backendQuery, loading = true)
        val result = fetchOrReset(myToken, backendQuery, 0) { CatalogSearchState() }
        if (myToken != token) return
        state = when (result) {
            is ApiResult.Success -> {
                val works = result.data.items.mapNotNull { it.toWork() }
                onWorksLoaded(works)
                state.copy(works = works, total = result.data.total,
                    nextOffset = result.data.items.size, loading = false)
            }
            is ApiResult.Failure -> state.copy(loading = false, error = result.error)
        }
    }

    /** Loads the next page of the current query; a failure keeps the results shown so far. */
    suspend fun loadMore() {
        val current = state
        val backendQuery = current.backendQuery ?: return
        if (current.loading || !current.hasMore || current.works.isEmpty() && current.error != null) return
        val myToken = ++token
        state = current.copy(loading = true, error = null)
        val result = fetchOrReset(myToken, backendQuery, current.nextOffset) { current }
        if (myToken != token) return
        state = when (result) {
            is ApiResult.Success -> {
                val more = result.data.items.mapNotNull { it.toWork() }
                onWorksLoaded(more)
                val known = state.works.mapTo(HashSet()) { it.id }
                // An empty page would never advance; stop paging instead of asking again.
                val total = if (result.data.items.isEmpty()) state.nextOffset else result.data.total
                state.copy(works = state.works + more.filter { it.id !in known }, total = total,
                    nextOffset = state.nextOffset + result.data.items.size, loading = false)
            }
            is ApiResult.Failure -> state.copy(loading = false, error = result.error)
        }
    }

    /**
     * Runs one request. If the calling coroutine is cancelled (query changed, screen left) while
     * this request is still the latest, the state goes back to [onCancel] so it is not left
     * "loading" with nobody to finish it.
     */
    private suspend fun fetchOrReset(
        myToken: Long, backendQuery: String, offset: Int, onCancel: () -> CatalogSearchState
    ): ApiResult<CompositionPageDto> {
        var finished = false
        try {
            return fetch(backendQuery, offset, pageSize).also { finished = true }
        } finally {
            if (!finished && myToken == token) {
                token++
                state = onCancel()
            }
        }
    }

    /** Retries whatever failed last: the first page or the next page. */
    suspend fun retry() {
        val current = state
        val query = current.query ?: return
        if (current.works.isEmpty()) search(query, force = true) else loadMore()
    }

    /** Ends the search; any response still on its way is ignored. */
    fun clear() {
        token++
        state = CatalogSearchState()
    }

    companion object { const val PAGE_SIZE = 20 }
}
