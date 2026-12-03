package com.classicfy.app.data.repository

import com.classicfy.app.data.auth.AuthSessionCoordinator
import com.classicfy.app.data.remote.api.ClassicFyApi
import com.classicfy.app.data.remote.auth.SessionBinding
import com.classicfy.app.data.remote.dto.NicknameUpdateDto
import com.classicfy.app.data.remote.dto.UserProfileDto
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * The signed-in user's Backend profile. Every call is bound to the session current when it starts
 * ([authorizedCall]). A profile is returned only if its userID is a well-formed UUID equal to that
 * session's user and it has exactly three 0/1 cold-start flags; otherwise the result is
 * [ApiError.ResponseContract]. Fields are returned as received (no defaults filled in).
 */
class UserRepository(
    private val api: ClassicFyApi,
    private val session: AuthSessionCoordinator
) {
    /** Idempotent on the Backend: creates the profile with DB defaults or returns the existing one. */
    suspend fun initialize(): ApiResult<UserProfileDto> = profileCall { api.initializeMyProfile(it) }

    /** [ApiError.NotFound] when the profile was never initialized. */
    suspend fun get(): ApiResult<UserProfileDto> = profileCall { api.myProfile(it) }

    /**
     * Sends the trimmed nickname. A value the Backend would refuse ([normalizeNickname] is null) is
     * not sent and yields [ApiError.Validation] without detail; the Backend still decides finally.
     */
    suspend fun updateNickname(nickname: String): ApiResult<UserProfileDto> {
        val normalized = normalizeNickname(nickname) ?: return ApiResult.Failure(ApiError.Validation(null))
        return profileCall { api.updateMyNickname(NicknameUpdateDto(normalized), it) }
    }

    private suspend fun profileCall(call: suspend (SessionBinding) -> UserProfileDto): ApiResult<UserProfileDto> {
        var owner: String? = null
        val result = session.authorizedCall { binding ->
            owner = binding.userId
            call(binding)
        }
        if (result !is ApiResult.Success) return result
        if (isValidProfile(result.data, owner)) return result
        currentCoroutineContext().ensureActive()
        return ApiResult.Failure(ApiError.ResponseContract)
    }

    companion object {
        const val NICKNAME_MAX_CODE_POINTS = 30
        const val ERA_COUNT = 3
        private val UUID_FORMAT = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

        /**
         * The Backend's rule: leading and trailing whitespace removed, then 1 to 30 Unicode code
         * points (not grapheme clusters, so Korean and emoji count per code point), no NUL.
         * Returns the value to send, or null when it would be refused.
         */
        fun normalizeNickname(raw: String): String? {
            val trimmed = raw.trim()
            if ('\u0000' in trimmed) return null
            val length = trimmed.codePointCount(0, trimmed.length)
            return trimmed.takeIf { length in 1..NICKNAME_MAX_CODE_POINTS }
        }

        internal fun isValidProfile(profile: UserProfileDto, expectedUserId: String?): Boolean =
            expectedUserId != null &&
                UUID_FORMAT.matches(profile.userID) &&
                profile.userID.equals(expectedUserId, ignoreCase = true) &&
                profile.isEraColdStart.size == ERA_COUNT &&
                profile.isEraColdStart.all { it == 0 || it == 1 }
    }
}
