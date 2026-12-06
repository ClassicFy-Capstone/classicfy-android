package com.classicfy.app.data.repository

import com.classicfy.app.data.auth.AuthSessionCoordinator
import com.classicfy.app.data.remote.api.ClassicFyApi
import com.classicfy.app.data.remote.auth.SessionBinding
import com.classicfy.app.data.remote.dto.CompositionDto
import com.classicfy.app.data.remote.dto.CompositionPageDto
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.dto.PerformanceDetailDto
import com.classicfy.app.data.remote.dto.PerformanceListDto
import com.classicfy.app.data.remote.dto.RecommendationResponseDto
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.data.remote.result.executeApiCall

/**
 * Returns Backend DTOs unchanged (order and IDs preserved); mapping to UI models is done by the
 * catalog UI layer. Only Backend IDs (`composition_N`, `performance_N`) may be passed in: the
 * callers check this, so local mock IDs are never sent.
 *
 * @param session the signed-in session; each call is then bound to it (see [authorizedCall]).
 *   Null only with a plain token provider (tests, builds without Supabase): with the coordinator
 *   as provider an unbound call is never sent.
 */
class CatalogRepository(
    private val api: ClassicFyApi,
    private val session: AuthSessionCoordinator? = null
) {
    private suspend fun <T> call(block: suspend (SessionBinding?) -> T): ApiResult<T> =
        if (session == null) executeApiCall { block(null) }
        else session.authorizedCall { block(it) }

    suspend fun compositions(
        query: String? = null,
        eraGroup: EraGroupDto? = null,
        limit: Int? = null,
        offset: Int? = null
    ): ApiResult<CompositionPageDto> = call { api.compositions(query, eraGroup, limit, offset, it) }

    suspend fun composition(compositionId: String): ApiResult<CompositionDto> =
        call { api.composition(compositionId, it) }

    suspend fun compositionPerformances(compositionId: String): ApiResult<PerformanceListDto> =
        call { api.compositionPerformances(compositionId, it) }

    /** A response that breaks the documented invariants is a [ApiError.ResponseContract] failure. */
    suspend fun compositionRecommendations(compositionId: String): ApiResult<RecommendationResponseDto> =
        when (val result = call { api.compositionRecommendations(compositionId, it) }) {
            is ApiResult.Success -> if (RecommendationResponseDto.isValid(result.data, compositionId)) result
                else ApiResult.Failure(ApiError.ResponseContract)
            is ApiResult.Failure -> result
        }

    suspend fun performance(performanceId: String): ApiResult<PerformanceDetailDto> =
        call { api.performance(performanceId, it) }
}
