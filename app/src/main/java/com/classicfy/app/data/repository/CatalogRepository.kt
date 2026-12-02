package com.classicfy.app.data.repository

import com.classicfy.app.data.remote.api.ClassicFyApi
import com.classicfy.app.data.remote.dto.CompositionPageDto
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.data.remote.result.executeApiCall

/** Returns Backend DTOs unchanged (order and IDs preserved); mapping to UI models is a later step. */
class CatalogRepository(private val api: ClassicFyApi) {
    suspend fun compositions(
        query: String? = null,
        eraGroup: EraGroupDto? = null,
        limit: Int? = null,
        offset: Int? = null
    ): ApiResult<CompositionPageDto> =
        executeApiCall { api.compositions(query, eraGroup, limit, offset) }
}
