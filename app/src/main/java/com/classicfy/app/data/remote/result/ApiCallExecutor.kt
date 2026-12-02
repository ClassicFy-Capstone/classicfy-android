package com.classicfy.app.data.remote.result

import com.classicfy.app.data.remote.ApiConfigurationException
import com.classicfy.app.data.remote.auth.ForeignOriginException
import com.classicfy.app.data.remote.auth.MissingAccessTokenException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.io.InterruptedIOException

/**
 * Runs one Retrofit suspend call and maps the outcome to [ApiResult].
 *
 * Policy:
 * - [CancellationException] is always rethrown; a cancelled coroutine never gets a Failure, even
 *   when OkHttp reports the cancel as an IOException (checked with ensureActive).
 * - Only known failure types are mapped. Programming errors (IllegalArgument/State, NPE, Error)
 *   are not caught: hiding them as "network failure" would mask bugs.
 * - No retry, no token refresh, no re-authentication here.
 * - [ApiConfigurationException] happens before a client exists, so it is handled by
 *   [configurationResult], not by this executor.
 */
suspend fun <T> executeApiCall(call: suspend () -> T): ApiResult<T> =
    try {
        ApiResult.Success(call())
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        ApiResult.Failure(classifyHttp(e.code(), ApiErrorParser.parse(e.response()?.errorBody())))
    } catch (e: SerializationException) {
        ApiResult.Failure(ApiError.ResponseContract)
    } catch (e: MissingAccessTokenException) { // IOException subclass: must precede IOException
        ApiResult.Failure(ApiError.AuthenticationRequired)
    } catch (e: ForeignOriginException) {
        ApiResult.Failure(ApiError.ForeignOrigin)
    } catch (e: InterruptedIOException) { // SocketTimeoutException and OkHttp call timeout
        currentCoroutineContext().ensureActive()
        ApiResult.Failure(ApiError.Timeout)
    } catch (e: IOException) {
        currentCoroutineContext().ensureActive()
        ApiResult.Failure(ApiError.Network)
    }

/** Builds a client/config step that may throw [ApiConfigurationException]. */
fun <T> configurationResult(create: () -> T): ApiResult<T> =
    try {
        ApiResult.Success(create())
    } catch (e: ApiConfigurationException) {
        ApiResult.Failure(ApiError.Configuration)
    }

internal fun classifyHttp(status: Int, detail: ErrorDetail?): ApiError = when (status) {
    401 -> ApiError.Unauthorized(detail)
    403 -> ApiError.Forbidden(detail)
    404 -> ApiError.NotFound(detail)
    409 -> ApiError.Conflict(detail)
    422 -> ApiError.Validation(detail)
    503 -> ApiError.ServiceUnavailable(detail)
    in 500..599 -> ApiError.ServerError(status, detail)
    else -> ApiError.UnexpectedHttp(status, detail)
}
