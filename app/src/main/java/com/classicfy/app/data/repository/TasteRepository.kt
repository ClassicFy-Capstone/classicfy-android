package com.classicfy.app.data.repository

import com.classicfy.app.data.atepp.AteppIds
import com.classicfy.app.data.auth.AuthSessionCoordinator
import com.classicfy.app.data.remote.api.ClassicFyApi
import com.classicfy.app.data.remote.dto.ColdStartSelectionDto
import com.classicfy.app.data.remote.dto.ColdStartSelectionResultDto
import com.classicfy.app.data.remote.dto.ColdStartStatusDto
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.dto.LikeListDto
import com.classicfy.app.data.remote.dto.LikeMutationDto
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/**
 * The signed-in user's likes and Cold Start state on the Backend. Every call is bound to the session
 * current when it starts ([authorizedCall]), so an answer for an earlier account is dropped.
 *
 * Only Backend performance IDs (`performance_N`) are sent; any other ID fails with
 * [ApiError.Validation] without a request. A response that does not match the request or the
 * documented contract is [ApiError.ResponseContract]. Nothing is retried automatically.
 */
class TasteRepository(
    private val api: ClassicFyApi,
    private val session: AuthSessionCoordinator
) {
    suspend fun likes(): ApiResult<LikeListDto> =
        checked(session.authorizedCall { api.myLikes(it) }) { isValidLikeList(it) }

    /** PUT when [liked], DELETE otherwise. The returned `isLiked` is the server's final state. */
    suspend fun setLiked(performanceId: String, liked: Boolean): ApiResult<LikeMutationDto> {
        if (!AteppIds.isBackendPerformanceId(performanceId)) return ApiResult.Failure(ApiError.Validation(null))
        val result = session.authorizedCall { binding ->
            if (liked) api.putLike(performanceId, binding) else api.deleteLike(performanceId, binding)
        }
        return checked(result) { isValidMutation(it, performanceId, liked) }
    }

    suspend fun coldStartStatus(): ApiResult<ColdStartStatusDto> =
        checked(session.authorizedCall { api.coldStartStatus(it) }) { isValidColdStartStatus(it) }

    /** Submits the chosen A/B performance of [eraGroup]. 409 arrives as [ApiError.Conflict]. */
    suspend fun submitColdStart(eraGroup: EraGroupDto, performanceId: String): ApiResult<ColdStartSelectionResultDto> {
        if (!AteppIds.isBackendPerformanceId(performanceId)) return ApiResult.Failure(ApiError.Validation(null))
        val result = session.authorizedCall {
            api.submitColdStartSelection(eraGroup.wire, ColdStartSelectionDto(performanceId), it)
        }
        return checked(result) { it.eraGroup == eraGroup && it.isCompleted }
    }

    private suspend fun <T> checked(result: ApiResult<T>, valid: (T) -> Boolean): ApiResult<T> {
        if (result !is ApiResult.Success || valid(result.data)) return result
        currentCoroutineContext().ensureActive()
        return ApiResult.Failure(ApiError.ResponseContract)
    }

    companion object {
        /** ISO-8601 with offset (the Backend sends UTC) as epoch milliseconds; null if malformed. */
        fun parseTimestampMillis(value: String): Long? = try {
            OffsetDateTime.parse(value).toInstant().toEpochMilli()
        } catch (_: DateTimeParseException) {
            null
        }

        internal fun isValidLikeList(list: LikeListDto): Boolean =
            list.total == list.items.size &&
                list.items.map { it.performanceID }.toSet().size == list.items.size &&
                list.items.all {
                    AteppIds.isBackendPerformanceId(it.performanceID) &&
                        AteppIds.isBackendCompositionId(it.compositionID) &&
                        parseTimestampMillis(it.createdAt) != null
                }

        internal fun isValidMutation(dto: LikeMutationDto, performanceId: String, liked: Boolean): Boolean =
            dto.performanceID == performanceId && dto.isLiked == liked &&
                if (liked) dto.createdAt?.let(::parseTimestampMillis) != null else dto.createdAt == null

        internal fun isValidColdStartStatus(status: ColdStartStatusDto): Boolean =
            status.eras.map { it.eraGroup } == EraGroupDto.entries &&
                status.eras.all { era ->
                    val options = era.question.options
                    options.map { it.label } == listOf("A", "B") &&
                        options[0].performanceID != options[1].performanceID &&
                        options.all { AteppIds.isBackendPerformanceId(it.performanceID) } &&
                        !(era.isCompleted && era.canStart)
                }
    }
}
