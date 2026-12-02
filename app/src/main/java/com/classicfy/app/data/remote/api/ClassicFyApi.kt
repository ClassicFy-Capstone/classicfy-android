package com.classicfy.app.data.remote.api

import com.classicfy.app.data.remote.auth.RequiresAuth
import com.classicfy.app.data.remote.dto.CompositionPageDto
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.dto.HealthResponseDto
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Representative Backend endpoints. Paths are relative on purpose: they are appended to the
 * configured base URL, which must be the server root (or a reverse-proxy prefix that maps to it).
 *
 * A non-2xx status is thrown as retrofit2.HttpException (code and error body preserved) and is
 * never returned as data; step 4 turns it into a common result type.
 */
interface ClassicFyApi {
    /** No authentication; success only means the Backend process answered. */
    @GET("health")
    suspend fun health(): HealthResponseDto

    /**
     * Search and filter are done by the Backend, which also fixes the order. A null parameter is
     * omitted so the server defaults apply (limit 20, offset 0); the server validates the ranges.
     */
    @RequiresAuth
    @GET("api/v1/compositions")
    suspend fun compositions(
        @Query("q") query: String? = null,
        @Query("eraGroup") eraGroup: EraGroupDto? = null,
        @Query("limit") limit: Int? = null,
        @Query("offset") offset: Int? = null
    ): CompositionPageDto
}
