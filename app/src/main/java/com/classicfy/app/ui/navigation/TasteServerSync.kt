package com.classicfy.app.ui.navigation

import com.classicfy.app.data.remote.dto.ColdStartStatusDto
import com.classicfy.app.data.remote.dto.LikeListDto
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.data.repository.TasteRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** The server's likes and Cold Start state, read together when the signed-in app opens. */
internal data class TasteSnapshot(val likes: LikeListDto, val coldStart: ColdStartStatusDto)

/**
 * Both reads run together and both must succeed. A failure is returned as it is: it never stands
 * for an empty taste or a new user.
 */
internal suspend fun loadTasteSnapshot(taste: TasteRepository): ApiResult<TasteSnapshot> = coroutineScope {
    val likes = async { taste.likes() }
    val coldStart = async { taste.coldStartStatus() }
    val likesResult = likes.await()
    val coldStartResult = coldStart.await()
    when {
        likesResult is ApiResult.Failure -> likesResult
        coldStartResult is ApiResult.Failure -> coldStartResult
        else -> ApiResult.Success(TasteSnapshot(
            (likesResult as ApiResult.Success).data, (coldStartResult as ApiResult.Success).data
        ))
    }
}

internal fun tasteLoadErrorMessage(error: ApiError): String = when (error) {
    ApiError.AuthenticationRequired, is ApiError.Unauthorized ->
        "로그인 상태를 확인하지 못했습니다. 다시 시도해 주세요."
    ApiError.Network, ApiError.Timeout -> "네트워크 연결을 확인한 뒤 다시 시도해 주세요."
    is ApiError.ServiceUnavailable, is ApiError.ServerError ->
        "서버를 잠시 사용할 수 없습니다. 잠시 후 다시 시도해 주세요."
    else -> "취향 정보를 불러오지 못했습니다."
}

internal fun likeErrorMessage(liked: Boolean, error: ApiError): String {
    val action = if (liked) "좋아요를 저장하지" else "좋아요 취소를 저장하지"
    return when (error) {
        ApiError.Network, ApiError.Timeout -> "$action 못했어요. 네트워크 연결을 확인해 주세요."
        else -> "$action 못했어요. 잠시 후 다시 시도해 주세요."
    }
}

internal fun coldStartErrorMessage(error: ApiError): String = when (error) {
    is ApiError.Conflict -> "이 시대에는 이미 좋아요한 연주가 있어 비교를 진행할 수 없어요."
    ApiError.Network, ApiError.Timeout -> "선택을 저장하지 못했어요. 네트워크 연결을 확인한 뒤 다시 시도해 주세요."
    else -> "선택을 저장하지 못했어요. 잠시 후 다시 시도해 주세요."
}
