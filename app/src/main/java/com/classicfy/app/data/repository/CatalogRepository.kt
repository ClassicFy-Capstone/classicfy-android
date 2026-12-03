package com.classicfy.app.data.repository

import com.classicfy.app.data.auth.AuthSessionCoordinator
import com.classicfy.app.data.remote.api.ClassicFyApi
import com.classicfy.app.data.remote.dto.CompositionPageDto
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.data.remote.result.executeApiCall

/**
 * Returns Backend DTOs unchanged (order and IDs preserved); mapping to UI models is a later step.
 *
 * @param session the signed-in session; each call is then bound to it (see [authorizedCall]).
 *   Null only with a plain token provider (tests, builds without Supabase): with the coordinator
 *   as provider an unbound call is never sent.
 */
class CatalogRepository(
    private val api: ClassicFyApi,
    private val session: AuthSessionCoordinator? = null
) {
    suspend fun compositions(
        query: String? = null,
        eraGroup: EraGroupDto? = null,
        limit: Int? = null,
        offset: Int? = null
    ): ApiResult<CompositionPageDto> =
        if (session == null) {
            executeApiCall { api.compositions(query, eraGroup, limit, offset) }
        } else {
            session.authorizedCall { api.compositions(query, eraGroup, limit, offset, it) }
        }
}
