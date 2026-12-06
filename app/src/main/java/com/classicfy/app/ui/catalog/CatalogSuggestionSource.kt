package com.classicfy.app.ui.catalog

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.classicfy.app.data.remote.dto.CompositionPageDto
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.ui.screen.search.Work
import com.classicfy.app.ui.screen.search.verifiedSearchAliases
import com.classicfy.app.ui.screen.search.searchTerms
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The Backend's whole work list, for the typing suggestions of the server-backed search: a
 * suggestion is then a Backend title or composer name, which the same Backend search finds.
 *
 * It is loaded at most once per signed-in session with the existing list API (no `q`), page by
 * page until the reported `total`. Only a complete list is kept; a failed or incomplete load
 * leaves [works] null for the rest of the session (nothing is resent automatically, as elsewhere
 * in the app). It lives inside the per-account part of the app, so another session starts empty
 * and a late answer of an ended session never reaches it.
 */
internal class CatalogSuggestionSource(
    private val fetch: suspend (offset: Int, limit: Int) -> ApiResult<CompositionPageDto>,
    private val pageSize: Int = PAGE_SIZE
) {
    /** Every Backend work, in Backend order; null until a complete list arrived. */
    var works by mutableStateOf<List<Work>?>(null)
        private set

    private var started = false

    /** Starts the session's single load in [scope]; later calls do nothing. */
    fun start(scope: CoroutineScope) {
        if (started) return
        started = true
        scope.launch { works = loadAll() }
    }

    /** All pages, or null when a page fails or the pages do not add up to `total`. */
    internal suspend fun loadAll(): List<Work>? {
        val ids = HashSet<String>()
        val loaded = ArrayList<Work>()
        var offset = 0
        while (true) {
            val page = when (val result = fetch(offset, pageSize)) {
                is ApiResult.Success -> result.data
                is ApiResult.Failure -> return null
            }
            for (item in page.items) {
                if (ids.add(item.compositionID)) item.toWork()?.let(loaded::add)
            }
            offset += page.items.size
            if (offset >= page.total) return loaded.takeIf { ids.size == page.total }
            if (page.items.isEmpty()) return null
        }
    }

    companion object { const val PAGE_SIZE = 100 }
}

/**
 * Typing suggestions of the server-backed search (the Korean names are added by the screen).
 * With the Backend list: its titles and composer names. Before it arrives or without it: the
 * composer names only, which the Backend stores the same way, and the aliases known to find
 * their work; the bundled per-performance title variants are not offered.
 */
internal fun serverSuggestionTerms(backendWorks: List<Work>?, bundledWorks: List<Work>): List<String> =
    backendWorks?.flatMap(Work::searchTerms)
        ?: (bundledWorks.map(Work::composer).filter(String::isNotBlank) + verifiedSearchAliases)
