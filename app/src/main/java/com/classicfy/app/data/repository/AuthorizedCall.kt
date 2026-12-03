package com.classicfy.app.data.repository

import com.classicfy.app.data.auth.AuthSessionCoordinator
import com.classicfy.app.data.remote.auth.SessionBinding
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.data.remote.result.executeApiCall
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Runs one protected Backend call for the session that is current when it starts.
 *
 * 1. If the token needs a refresh, refreshes once; if the session changed meanwhile, stops.
 * 2. Binds the request to that session ([SessionBinding]); without a usable token nothing is sent
 *    and the result is [ApiError.AuthenticationRequired].
 * 3. On 401 tells the coordinator, which blocks that exact token if it is still current.
 * 4. If the session changed while the call ran, the result is dropped (AuthenticationRequired):
 *    a late answer for user A never reaches user B.
 *
 * Nothing is resent automatically; a retry is the caller's explicit new call, which refreshes
 * first. 403, 5xx and network errors are returned as they are and never touch the session.
 */
internal suspend fun <T> AuthSessionCoordinator.authorizedCall(
    call: suspend (SessionBinding) -> T
): ApiResult<T> {
    if (needsRefresh()) {
        val before = currentGeneration()
        refresh()
        if (currentGeneration() != before) return authenticationRequired()
    }
    val binding = bindCurrentSession() ?: return authenticationRequired()
    val result = executeApiCall { call(binding) }
    if (result is ApiResult.Failure && result.error is ApiError.Unauthorized) reportBackendRejected(binding)
    if (currentGeneration() != binding.generation) return authenticationRequired()
    return result
}

private suspend fun authenticationRequired(): ApiResult.Failure {
    currentCoroutineContext().ensureActive()
    return ApiResult.Failure(ApiError.AuthenticationRequired)
}
