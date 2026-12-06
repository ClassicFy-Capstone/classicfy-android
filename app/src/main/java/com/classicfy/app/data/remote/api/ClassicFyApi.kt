package com.classicfy.app.data.remote.api

import com.classicfy.app.data.remote.auth.RequiresAuth
import com.classicfy.app.data.remote.auth.SessionBinding
import com.classicfy.app.data.remote.dto.ColdStartSelectionDto
import com.classicfy.app.data.remote.dto.ColdStartSelectionResultDto
import com.classicfy.app.data.remote.dto.ColdStartStatusDto
import com.classicfy.app.data.remote.dto.CompositionDto
import com.classicfy.app.data.remote.dto.CompositionPageDto
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.dto.HealthResponseDto
import com.classicfy.app.data.remote.dto.LikeListDto
import com.classicfy.app.data.remote.dto.LikeMutationDto
import com.classicfy.app.data.remote.dto.NicknameUpdateDto
import com.classicfy.app.data.remote.dto.PerformanceDetailDto
import com.classicfy.app.data.remote.dto.PerformanceListDto
import com.classicfy.app.data.remote.dto.RecommendationResponseDto
import com.classicfy.app.data.remote.dto.UserProfileDto
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Tag

/**
 * Representative Backend endpoints. Paths are relative on purpose: they are appended to the
 * configured base URL, which must be the server root (or a reverse-proxy prefix that maps to it).
 *
 * A non-2xx status is thrown as retrofit2.HttpException (code and error body preserved) and is
 * never returned as data; step 4 turns it into a common result type.
 *
 * Protected methods take a [SessionBinding] tag. With the session coordinator as token provider a
 * protected request without one is not sent (see AuthInterceptor).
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
        @Query("offset") offset: Int? = null,
        @Tag binding: SessionBinding? = null
    ): CompositionPageDto

    /** One composition by its Backend ID (`composition_N`); 404 when it does not exist. */
    @RequiresAuth
    @GET("api/v1/compositions/{compositionId}")
    suspend fun composition(
        @Path("compositionId") compositionId: String,
        @Tag binding: SessionBinding? = null
    ): CompositionDto

    /** Every performance of one composition in the server's order (no paging); 404 for an unknown work. */
    @RequiresAuth
    @GET("api/v1/compositions/{compositionId}/performances")
    suspend fun compositionPerformances(
        @Path("compositionId") compositionId: String,
        @Tag binding: SessionBinding? = null
    ): PerformanceListDto

    /**
     * Every performance of one composition ranked for the caller (Backend cosine similarity to the
     * caller's era embedding). Personalization unavailable is still 200 with the whole list.
     */
    @RequiresAuth
    @GET("api/v1/compositions/{compositionId}/recommendations")
    suspend fun compositionRecommendations(
        @Path("compositionId") compositionId: String,
        @Tag binding: SessionBinding? = null
    ): RecommendationResponseDto

    /** One performance by its Backend ID (`performance_N`); 404 when it does not exist. */
    @RequiresAuth
    @GET("api/v1/performances/{performanceId}")
    suspend fun performance(
        @Path("performanceId") performanceId: String,
        @Tag binding: SessionBinding? = null
    ): PerformanceDetailDto

    /** Creates the caller's profile with DB defaults, or returns the existing one unchanged. No body. */
    @RequiresAuth
    @POST("api/v1/users/me/initialize")
    suspend fun initializeMyProfile(@Tag binding: SessionBinding): UserProfileDto

    /** 404 when the profile was never initialized (the Backend does not create it here). */
    @RequiresAuth
    @GET("api/v1/users/me")
    suspend fun myProfile(@Tag binding: SessionBinding): UserProfileDto

    /** Changes the nickname only; 404 without a profile, 422 for a nickname the Backend refuses. */
    @RequiresAuth
    @PATCH("api/v1/users/me")
    suspend fun updateMyNickname(@Body body: NicknameUpdateDto, @Tag binding: SessionBinding): UserProfileDto

    /** Likes a performance: 201 created or 200 already liked (`changed` false). 404 for an unknown ID. */
    @RequiresAuth
    @PUT("api/v1/users/me/likes/{performanceId}")
    suspend fun putLike(
        @Path("performanceId") performanceId: String,
        @Tag binding: SessionBinding
    ): LikeMutationDto

    /** Cancels a like; 200 also when it was not liked (`changed` false). */
    @RequiresAuth
    @DELETE("api/v1/users/me/likes/{performanceId}")
    suspend fun deleteLike(
        @Path("performanceId") performanceId: String,
        @Tag binding: SessionBinding
    ): LikeMutationDto

    /** All current likes of the caller, newest first (no paging). */
    @RequiresAuth
    @GET("api/v1/users/me/likes")
    suspend fun myLikes(@Tag binding: SessionBinding): LikeListDto

    /** Cold Start state and fixed A/B question of the three eras. */
    @RequiresAuth
    @GET("api/v1/users/me/cold-start")
    suspend fun coldStartStatus(@Tag binding: SessionBinding): ColdStartStatusDto

    /** 201 completes the era; 200 means it was already completed; 409 when likes or a taste exist. */
    @RequiresAuth
    @POST("api/v1/users/me/cold-start/{eraGroup}/selection")
    suspend fun submitColdStartSelection(
        @Path("eraGroup") eraGroup: String,
        @Body body: ColdStartSelectionDto,
        @Tag binding: SessionBinding
    ): ColdStartSelectionResultDto
}
