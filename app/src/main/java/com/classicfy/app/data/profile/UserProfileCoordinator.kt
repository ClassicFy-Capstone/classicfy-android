package com.classicfy.app.data.profile

import com.classicfy.app.data.auth.AuthSessionCoordinator
import com.classicfy.app.data.remote.dto.UserProfileDto
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.data.repository.UserRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Whether the signed-in user's Backend profile can be used. Separate from being authenticated. */
sealed interface ProfileState {
    /** No profile for the current session yet (also right after sign-in, sign-out or a switch). */
    data object NotReady : ProfileState
    data object Loading : ProfileState
    data class Ready(val profile: UserProfileDto) : ProfileState
    /** Initialize failed; the session is kept and [UserProfileCoordinator.initialize] may be retried. */
    data class Failed(val error: ApiError) : ProfileState
}

/**
 * Minimal profile state for the current session. Every state belongs to one auth generation: when
 * the session changes (sign-out, another sign-in, a rejected session) the profile is dropped, and
 * an answer that arrives for an older session is ignored.
 *
 * Calls are serialized; an initialize while the profile is already Ready for this session returns
 * it without a request. Nothing is retried automatically.
 */
class UserProfileCoordinator(
    private val auth: AuthSessionCoordinator,
    private val repository: UserRepository,
    scope: CoroutineScope
) {
    private val lock = Any()
    private val calls = Mutex()
    private var stateGeneration = auth.currentGeneration() // guarded by lock

    private val _state = MutableStateFlow<ProfileState>(ProfileState.NotReady)
    val state: StateFlow<ProfileState> = _state.asStateFlow()

    init {
        scope.launch { auth.state.collect { dropIfSessionChanged() } }
    }

    /**
     * The profile only if it belongs to the session that is current at this moment. Use this when a
     * strict answer matters; [state] is cleared on session change shortly after it happens.
     */
    fun currentProfile(): UserProfileDto? = synchronized(lock) {
        (_state.value as? ProfileState.Ready)?.profile?.takeIf { stateGeneration == auth.currentGeneration() }
    }

    /** [state] as it applies to the session that is current at this moment (NotReady otherwise). */
    fun currentState(): ProfileState = synchronized(lock) {
        if (stateGeneration == auth.currentGeneration()) _state.value else ProfileState.NotReady
    }

    /** Uses the initialize response directly (no follow-up GET). */
    suspend fun initialize(): ApiResult<UserProfileDto> = calls.withLock {
        currentProfile()?.let { return@withLock ApiResult.Success(it) }
        val gen = auth.currentGeneration()
        set(gen, ProfileState.Loading)
        val result = repository.initialize()
        when (result) {
            is ApiResult.Success -> set(gen, ProfileState.Ready(result.data))
            is ApiResult.Failure -> set(gen, ProfileState.Failed(result.error))
        }
        result
    }

    /**
     * Reads the profile again (`GET /users/me`), for values the Backend changes later such as
     * eraKeyword. Only while the profile is Ready for this session; on failure the previous
     * profile stays. Never retried or repeated by itself.
     */
    suspend fun refresh(): ApiResult<UserProfileDto>? = calls.withLock {
        currentProfile() ?: return@withLock null
        val gen = auth.currentGeneration()
        val result = repository.get()
        if (result is ApiResult.Success) set(gen, ProfileState.Ready(result.data))
        result
    }

    /** On failure the previous state (and profile) stays as it was. */
    suspend fun updateNickname(nickname: String): ApiResult<UserProfileDto> = calls.withLock {
        val gen = auth.currentGeneration()
        val result = repository.updateNickname(nickname)
        if (result is ApiResult.Success) set(gen, ProfileState.Ready(result.data))
        result
    }

    /** Applies [state] only while [gen] is still the current session. */
    private fun set(gen: Long, state: ProfileState) = synchronized(lock) {
        if (auth.currentGeneration() != gen) return@synchronized
        stateGeneration = gen
        _state.value = state
    }

    private fun dropIfSessionChanged() = synchronized(lock) {
        val current = auth.currentGeneration()
        if (stateGeneration != current) {
            stateGeneration = current
            _state.value = ProfileState.NotReady
        }
    }
}
