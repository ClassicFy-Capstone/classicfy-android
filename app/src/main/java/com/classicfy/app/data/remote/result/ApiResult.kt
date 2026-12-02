package com.classicfy.app.data.remote.result

/**
 * Outcome of one Backend call. It carries no UI state: loading/idle belong to the UI layer, and an
 * empty list is a [Success]. Cancellation is never a [Failure]; it propagates as an exception.
 */
sealed interface ApiResult<out T> {
    data class Success<out T>(val data: T) : ApiResult<T>
    data class Failure(val error: ApiError) : ApiResult<Nothing>
}
