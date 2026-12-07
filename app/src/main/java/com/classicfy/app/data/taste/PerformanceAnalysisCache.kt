package com.classicfy.app.data.taste

import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.data.remote.dto.PerformanceDetailDto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What is known about one performance's own analysis. */
sealed interface PerformanceAnalysisLookup {
    /** The Backend answered; [analysis] is null when it has no features for the performance. */
    data class Found(val analysis: PerformanceAnalysis?) : PerformanceAnalysisLookup
    /** The request failed or answered for another performance; nothing is cached, a later call retries. */
    data object Unavailable : PerformanceAnalysisLookup
}

/**
 * Session-scoped cache of performance analyses read from the performance detail API
 * (`GET /api/v1/performances/{id}`). One instance belongs to one signed-in session, so another
 * account never sees its entries. Answers are cached (also "no features"); failures are not.
 * Concurrent requests for the same ID share one call. Recomposition does not call [lookup]
 * by itself: the caller decides when to load.
 */
class PerformanceAnalysisCache(
    private val fetch: suspend (String) -> ApiResult<PerformanceDetailDto>
) {
    private val mutex = Mutex()
    private val answered = HashMap<String, PerformanceAnalysis?>()
    private val inFlight = HashMap<String, CompletableDeferred<PerformanceAnalysisLookup>>()

    /** The cached answer, without a request. */
    suspend fun cached(performanceId: String): PerformanceAnalysisLookup.Found? = mutex.withLock {
        if (performanceId in answered) PerformanceAnalysisLookup.Found(answered[performanceId]) else null
    }

    suspend fun lookup(performanceId: String): PerformanceAnalysisLookup {
        val (deferred, owner) = mutex.withLock {
            if (performanceId in answered) return PerformanceAnalysisLookup.Found(answered[performanceId])
            inFlight[performanceId]?.let { it to false }
                ?: CompletableDeferred<PerformanceAnalysisLookup>().also { inFlight[performanceId] = it } to true
        }
        if (!owner) return deferred.await()
        var result: PerformanceAnalysisLookup = PerformanceAnalysisLookup.Unavailable
        try {
            val response = fetch(performanceId)
            if (response is ApiResult.Success && response.data.performanceID == performanceId) {
                result = PerformanceAnalysisLookup.Found(
                    PerformanceAnalysis.from(response.data.features, response.data.keywords)
                )
            }
        } finally {
            withContext(NonCancellable) { mutex.withLock {
                (result as? PerformanceAnalysisLookup.Found)?.let { answered[performanceId] = it.analysis }
                inFlight.remove(performanceId)
            } }
            deferred.complete(result)
        }
        return result
    }
}
