package com.classicfy.app.ui.catalog

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.classicfy.app.BuildConfig
import com.classicfy.app.data.remote.dto.CompositionDto
import com.classicfy.app.data.remote.dto.PerformanceDetailDto
import com.classicfy.app.data.remote.dto.RecommendationResponseDto
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.data.repository.CatalogRepository
import com.classicfy.app.ui.screen.search.Work

/** Fixed wording per error type; server `detail` text is never shown. */
internal fun catalogErrorMessage(error: ApiError): String = when (error) {
    ApiError.AuthenticationRequired, is ApiError.Unauthorized ->
        "로그인 상태를 확인하지 못했습니다. 다시 시도해 주세요."
    is ApiError.NotFound -> "작품 정보를 찾을 수 없습니다."
    ApiError.Network, ApiError.Timeout -> "네트워크 연결을 확인한 뒤 다시 시도해 주세요."
    is ApiError.ServiceUnavailable, is ApiError.ServerError ->
        "카탈로그 서버를 잠시 사용할 수 없습니다. 잠시 후 다시 시도해 주세요."
    else -> "카탈로그를 불러오지 못했습니다."
}

internal fun CatalogRepository.asWorkCatalogSource(): WorkCatalogSource = object : WorkCatalogSource {
    override suspend fun composition(compositionId: String): ApiResult<CompositionDto> =
        this@asWorkCatalogSource.composition(compositionId)
    override suspend fun compositionRecommendations(compositionId: String): ApiResult<RecommendationResponseDto> =
        this@asWorkCatalogSource.compositionRecommendations(compositionId).also(::logRecommendations)
    override suspend fun performance(performanceId: String): ApiResult<PerformanceDetailDto> =
        this@asWorkCatalogSource.performance(performanceId)
}

/**
 * Debug builds only: one logcat line per recommendation answer (IDs, state, ranks and scores) to
 * compare the screen with the Backend. No token, user ID or other account data is logged.
 */
private fun logRecommendations(result: ApiResult<RecommendationResponseDto>) {
    if (!BuildConfig.DEBUG) return
    when (result) {
        is ApiResult.Success -> with(result.data) {
            Log.d("ClassicFyRecommend", "composition=$compositionID era=$eraGroup " +
                "status=$personalizationStatus reason=$unavailableReason freshness=$embeddingFreshness " +
                "total=$total ranked=$rankedCount items=" +
                items.joinToString(",") { "${it.performanceID}:${it.rank}:${it.similarityScore}" })
        }
        is ApiResult.Failure -> Log.d("ClassicFyRecommend", "failure=${result.error::class.simpleName}")
    }
}

/**
 * Loaded work screens of the current account, so moving back and forth between works does not
 * request them again. It lives in the per-account part of the app and is dropped with it.
 */
internal class WorkPerformancesCache {
    private val loaded = HashMap<Pair<String, String?>, WorkPerformancesState.Loaded>()
    operator fun get(workId: String, selectedId: String?) = loaded[workId to selectedId]
    operator fun set(workId: String, selectedId: String?, value: WorkPerformancesState.Loaded) {
        loaded[workId to selectedId] = value
    }
    /** Rankings follow the user's likes and Cold Start, so those changes drop the saved screens. */
    fun clear() = loaded.clear()
}

/** Loads one work from the Backend and shows [content] once loaded, with loading and retry states. */
@Composable
internal fun RemoteWorkPerformances(
    workId: String,
    selectedPerformanceId: String?,
    source: WorkCatalogSource,
    cache: WorkPerformancesCache,
    sourcePerfId: (String) -> String?,
    onWorkLoaded: (Work) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (WorkPerformancesState.Loaded) -> Unit
) {
    var attempt by remember(workId, selectedPerformanceId) { mutableIntStateOf(0) }
    var state by remember(workId, selectedPerformanceId) {
        mutableStateOf<WorkPerformancesState>(cache[workId, selectedPerformanceId]
            ?: WorkPerformancesState.Loading)
    }
    val currentOnWorkLoaded by rememberUpdatedState(onWorkLoaded)
    // Runs once per screen entry (not per recomposition). A saved work is shown at once and only
    // its ranking is requested again, so a result computed since then is not missed.
    LaunchedEffect(workId, selectedPerformanceId, attempt) {
        val saved = state as? WorkPerformancesState.Loaded
        if (saved != null) {
            refreshRecommendations(source, saved, sourcePerfId)?.let { fresh ->
                cache[workId, selectedPerformanceId] = fresh
                state = fresh
            }
            return@LaunchedEffect
        }
        state = WorkPerformancesState.Loading
        val result = loadWorkPerformances(source, workId, selectedPerformanceId, sourcePerfId)
        if (result is WorkPerformancesState.Loaded) {
            cache[workId, selectedPerformanceId] = result
            currentOnWorkLoaded(result.work)
        }
        state = result
    }
    when (val current = state) {
        WorkPerformancesState.Loading -> CatalogLoadingView(modifier.testTag("catalog_work_loading"))
        is WorkPerformancesState.Failed -> CatalogErrorView(
            message = catalogErrorMessage(current.error),
            onRetry = { attempt++ },
            modifier = modifier.testTag("catalog_work_error")
        )
        is WorkPerformancesState.Loaded -> content(current)
    }
}

@Composable
internal fun CatalogLoadingView(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(Modifier.size(32.dp))
    }
}

@Composable
internal fun CatalogErrorView(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally) {
        CatalogErrorContent(message, onRetry)
    }
}

/** Message and retry button, also used inline in the search results. */
@Composable
internal fun CatalogErrorContent(message: String, onRetry: () -> Unit) {
    Text(message, style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth())
    TextButton(onClick = onRetry, modifier = Modifier.testTag("catalog_retry")) { Text("다시 시도") }
}
