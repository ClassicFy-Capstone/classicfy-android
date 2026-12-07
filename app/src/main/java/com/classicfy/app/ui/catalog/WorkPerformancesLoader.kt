package com.classicfy.app.ui.catalog

import com.classicfy.app.data.atepp.AteppIds
import com.classicfy.app.data.remote.dto.CompositionDto
import com.classicfy.app.data.remote.dto.PerformanceDetailDto
import com.classicfy.app.data.remote.dto.RecommendationResponseDto
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.ui.screen.performance.RecommendationPersonalization
import com.classicfy.app.ui.screen.performance.RecommendationTabs
import com.classicfy.app.ui.screen.search.Work
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** The Backend calls one work screen needs; the app passes the session-bound repository. */
internal interface WorkCatalogSource {
    suspend fun composition(compositionId: String): ApiResult<CompositionDto>
    /** Every performance of the work with the caller's ranking (also when not personalized). */
    suspend fun compositionRecommendations(compositionId: String): ApiResult<RecommendationResponseDto>
    suspend fun performance(performanceId: String): ApiResult<PerformanceDetailDto>
}

internal sealed interface WorkPerformancesState {
    data object Loading : WorkPerformancesState
    data class Failed(val error: ApiError) : WorkPerformancesState
    /**
     * [selectedPerformanceId] is the requested performance only if the Backend confirmed it
     * belongs to this work; otherwise null and the screen opens on its first entry.
     */
    data class Loaded(
        val work: Work,
        val tabs: RecommendationTabs,
        val selectedPerformanceId: String?
    ) : WorkPerformancesState
}

/**
 * Loads work detail, its performances with the caller's ranking (one recommendations request gives
 * the whole list, so the plain performance list is not requested) and, when the screen was opened for one performance, that
 * performance's detail. Only Backend IDs are sent; any other ID fails here without a request.
 * There is no fallback to the bundled CSV: a failure is returned for the screen to show with retry.
 *
 * @param sourcePerfId the local CSV perf_id for a Backend performance ID (feature tags, reviews).
 */
internal suspend fun loadWorkPerformances(
    source: WorkCatalogSource,
    workId: String,
    selectedPerformanceId: String?,
    sourcePerfId: (String) -> String? = { null }
): WorkPerformancesState = coroutineScope {
    if (!AteppIds.isBackendCompositionId(workId)) {
        return@coroutineScope WorkPerformancesState.Failed(ApiError.NotFound(null))
    }
    val selected = selectedPerformanceId?.takeIf(AteppIds::isBackendPerformanceId)
    val composition = async { source.composition(workId) }
    val performances = async { source.compositionRecommendations(workId) }
    val detail = selected?.let { id -> async { source.performance(id) } }
    // All requests run together; the results are judged once every one has answered.
    val compositionResult = composition.await()
    val performancesResult = performances.await()
    val detailResult = detail?.await()

    val work = when (val result = compositionResult) {
        is ApiResult.Failure -> return@coroutineScope WorkPerformancesState.Failed(result.error)
        is ApiResult.Success -> result.data.takeIf { it.compositionID == workId }?.toWork()
            ?: return@coroutineScope WorkPerformancesState.Failed(ApiError.ResponseContract)
    }
    val list = when (val result = performancesResult) {
        is ApiResult.Failure -> return@coroutineScope WorkPerformancesState.Failed(result.error)
        is ApiResult.Success -> result.data.takeIf { it.compositionID == workId }
            ?: return@coroutineScope WorkPerformancesState.Failed(ApiError.ResponseContract)
    }
    val confirmedSelection = when (val result = detailResult) {
        null -> null
        // An unknown or moved performance only drops the preselection; the work still opens.
        is ApiResult.Failure -> if (result.error is ApiError.NotFound) null
            else return@coroutineScope WorkPerformancesState.Failed(result.error)
        is ApiResult.Success -> selected.takeIf {
            result.data.performanceID == selected && result.data.compositionID == workId
        }
    }
    val tabs = recommendationTabs(work, list, sourcePerfId)
    WorkPerformancesState.Loaded(
        work = work,
        tabs = tabs,
        selectedPerformanceId = confirmedSelection?.takeIf { id -> tabs.all.any { it.performance.id == id } }
    )
}

/** Server order: ranked first in rank order, then unranked. The score is kept for ordering only. */
private fun recommendationTabs(
    work: Work, list: RecommendationResponseDto, sourcePerfId: (String) -> String?
): RecommendationTabs {
    val all = list.items.distinctBy { it.performanceID }.mapNotNull { dto ->
        dto.toSummary().toRecommendation(work, sourcePerfId(dto.performanceID))
            ?.copy(rank = dto.rank, similarityScore = dto.similarityScore?.toFloat())
    }
    return RecommendationTabs(all, emptyList(), emptyList(),
        RecommendationPersonalization(list.unavailableReason, list.embeddingFreshness))
}

/**
 * Requests only the ranking of an already loaded work again (the work detail and the confirmed
 * selection are static and kept). Rankings change once the AI has computed the user's embedding,
 * so a screen entry must not keep showing an older answer. Null when the request fails: the caller
 * keeps what it shows.
 */
internal suspend fun refreshRecommendations(
    source: WorkCatalogSource,
    loaded: WorkPerformancesState.Loaded,
    sourcePerfId: (String) -> String? = { null }
): WorkPerformancesState.Loaded? {
    val workId = loaded.work.id
    val list = (source.compositionRecommendations(workId) as? ApiResult.Success)?.data
        ?.takeIf { it.compositionID == workId } ?: return null
    val tabs = recommendationTabs(loaded.work, list, sourcePerfId)
    return loaded.copy(tabs = tabs, selectedPerformanceId = loaded.selectedPerformanceId
        ?.takeIf { id -> tabs.all.any { it.performance.id == id } })
}
