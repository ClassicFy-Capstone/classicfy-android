package com.classicfy.app.ui.catalog

import com.classicfy.app.data.atepp.AteppIds
import com.classicfy.app.data.remote.dto.CompositionDto
import com.classicfy.app.data.remote.dto.PerformanceDetailDto
import com.classicfy.app.data.remote.dto.PerformanceListDto
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.ui.screen.performance.RecommendationTabs
import com.classicfy.app.ui.screen.search.Work
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** The Backend calls one work screen needs; the app passes the session-bound repository. */
internal interface WorkCatalogSource {
    suspend fun composition(compositionId: String): ApiResult<CompositionDto>
    suspend fun compositionPerformances(compositionId: String): ApiResult<PerformanceListDto>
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
 * Loads work detail, its performances and, when the screen was opened for one performance, that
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
    val performances = async { source.compositionPerformances(workId) }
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
    val all = list.items.distinctBy { it.performanceID }.mapNotNull { dto ->
        dto.toRecommendation(work, sourcePerfId(dto.performanceID))
    }
    WorkPerformancesState.Loaded(
        work = work,
        tabs = RecommendationTabs(all, emptyList(), emptyList()),
        selectedPerformanceId = confirmedSelection?.takeIf { id -> all.any { it.performance.id == id } }
    )
}
