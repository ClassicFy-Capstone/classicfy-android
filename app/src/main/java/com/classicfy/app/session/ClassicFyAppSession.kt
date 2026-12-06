package com.classicfy.app.session

import android.content.Context
import com.classicfy.app.BuildConfig
import com.classicfy.app.data.auth.AuthErrorKind
import com.classicfy.app.data.auth.AuthGateway
import com.classicfy.app.data.auth.AuthResult
import com.classicfy.app.data.auth.AuthSessionCoordinator
import com.classicfy.app.data.auth.AuthState
import com.classicfy.app.data.auth.AuthUser
import com.classicfy.app.data.auth.LocalSessionCleanup
import com.classicfy.app.data.auth.SignOutReport
import com.classicfy.app.data.auth.SignUpResult
import com.classicfy.app.data.auth.SupabaseAuthGateway
import com.classicfy.app.data.auth.session.EncryptedSessionStore
import com.classicfy.app.data.auth.session.SessionStore
import com.classicfy.app.data.profile.ProfileState
import com.classicfy.app.data.profile.UserProfileCoordinator
import com.classicfy.app.data.remote.ApiConfig
import com.classicfy.app.data.remote.ApiConfigurationException
import com.classicfy.app.data.remote.HttpClientFactory
import com.classicfy.app.data.remote.RetrofitFactory
import com.classicfy.app.data.remote.api.ClassicFyApi
import com.classicfy.app.data.remote.dto.UserProfileDto
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.data.remote.supabase.SupabaseClientFactory
import com.classicfy.app.data.remote.supabase.SupabaseConfig
import com.classicfy.app.data.remote.supabase.SupabaseConfigResult
import com.classicfy.app.data.repository.CatalogRepository
import com.classicfy.app.data.repository.TasteRepository
import com.classicfy.app.data.repository.UserRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/** Which part of the app may be shown right now. Only [Ready] opens the service screens. */
sealed interface AppGate {
    /** Supabase or Backend settings are missing or invalid. Never replaced by a mock sign-in. */
    data object ConfigurationError : AppGate
    /** The stored session is being checked. */
    data object Starting : AppGate
    data object SignedOut : AppGate
    /** A stored session could not be checked (network, storage); it is kept for a retry. */
    data object RestoreFailed : AppGate
    /** Signed in; the Backend profile is being initialized. */
    data object PreparingProfile : AppGate
    /** Signed in, but the profile could not be initialized. The session is kept. */
    data class ProfileFailed(val error: ApiError) : AppGate
    /** Signed in and the profile belongs to that same user and session. */
    data class Ready(val user: AuthUser, val generation: Long, val profile: UserProfileDto) : AppGate
}

sealed interface SignInOutcome {
    data object Success : SignInOutcome
    data class Failed(val reason: AuthErrorKind) : SignInOutcome
}

sealed interface SignUpOutcome {
    /** A session came back at once; the app continues into the service. */
    data object SignedIn : SignUpOutcome
    /** The project requires email confirmation (also the answer for an existing address). */
    data object ConfirmationRequired : SignUpOutcome
    data class Failed(val reason: AuthErrorKind) : SignUpOutcome
}

/**
 * The app's authentication and profile wiring, created once per process (see [AppSessionHolder]).
 * Screens ask [gate] what they may show; it re-checks the live session every time, so a profile
 * is only exposed while its user and session generation are the current ones, independent of how
 * quickly the profile flow is cleared.
 *
 * @param auth null when the build has no valid Supabase or Backend configuration.
 */
class ClassicFyAppSession internal constructor(
    val auth: AuthSessionCoordinator?,
    val profile: UserProfileCoordinator?,
    private val scope: CoroutineScope,
    /** Catalog calls bound to [auth]'s current session; null in an unconfigured build. */
    val catalog: CatalogRepository? = null,
    /** Likes and Cold Start calls bound to [auth]'s current session; null in an unconfigured build. */
    val taste: TasteRepository? = null
) {
    private val started = AtomicBoolean(false)
    private val _restoreFinished = MutableStateFlow(auth == null)
    /** False until the first [start] has finished checking the stored session. */
    val restoreFinished: StateFlow<Boolean> = _restoreFinished.asStateFlow()

    private val _cleanupIncomplete = MutableStateFlow(false)
    /** The last sign-out could not guarantee that the stored session is gone from this device. */
    val cleanupIncomplete: StateFlow<Boolean> = _cleanupIncomplete.asStateFlow()

    /** Nickname typed at sign-up, kept in memory only until that account's profile has one. */
    private class PendingNickname(val email: String, val nickname: String)
    @Volatile private var pendingNickname: PendingNickname? = null

    val isConfigured: Boolean get() = auth != null && profile != null

    /** Checks the stored session once per process. Later calls do nothing. */
    fun start() {
        val coordinator = auth ?: return
        if (!started.compareAndSet(false, true)) return
        scope.launch {
            try {
                coordinator.restore()
            } finally {
                _restoreFinished.value = true
            }
        }
    }

    /** Computed from the live session on every call; never cached. */
    fun gate(): AppGate {
        val coordinator = auth ?: return AppGate.ConfigurationError
        val profiles = profile ?: return AppGate.ConfigurationError
        if (!_restoreFinished.value) return AppGate.Starting
        val generation = coordinator.currentGeneration()
        val user = coordinator.currentUser()
        if (user == null) {
            return when (val state = coordinator.state.value) {
                AuthState.Restoring -> AppGate.Starting
                AuthState.ConfigurationError -> AppGate.ConfigurationError
                is AuthState.RecoveryRequired -> if (state.retryable) AppGate.RestoreFailed else AppGate.SignedOut
                else -> AppGate.SignedOut
            }
        }
        val current = profiles.currentProfile()
        val profileState = profiles.currentState()
        if (coordinator.currentGeneration() != generation) return AppGate.Starting
        if (current != null && current.userID.equals(user.id, ignoreCase = true)) {
            return AppGate.Ready(user, generation, current)
        }
        return if (profileState is ProfileState.Failed) AppGate.ProfileFailed(profileState.error)
        else AppGate.PreparingProfile
    }

    /** Retries the restore after [AppGate.RestoreFailed]. */
    suspend fun retryRestore() {
        auth?.restore()
    }

    suspend fun signIn(email: String, password: String): SignInOutcome {
        val coordinator = auth ?: return SignInOutcome.Failed(AuthErrorKind.CONFIGURATION)
        _cleanupIncomplete.value = false
        return when (val result = coordinator.signIn(email.trim(), password)) {
            is AuthResult.Success -> SignInOutcome.Success
            is AuthResult.Failure -> SignInOutcome.Failed(result.error)
        }
    }

    suspend fun signUp(email: String, password: String, nickname: String): SignUpOutcome {
        val coordinator = auth ?: return SignUpOutcome.Failed(AuthErrorKind.CONFIGURATION)
        val address = email.trim()
        _cleanupIncomplete.value = false
        pendingNickname = UserRepository.normalizeNickname(nickname)?.let { PendingNickname(address, it) }
        return when (val result = coordinator.signUp(address, password)) {
            is AuthResult.Success -> when (result.value) {
                is SignUpResult.SignedIn -> SignUpOutcome.SignedIn
                SignUpResult.ConfirmationRequired -> SignUpOutcome.ConfirmationRequired
            }
            is AuthResult.Failure -> {
                pendingNickname = null
                SignUpOutcome.Failed(result.error)
            }
        }
    }

    private val profileRequest = AtomicBoolean(false)

    /**
     * Runs [prepareProfile] in the session's own scope, so leaving a screen cannot cancel it
     * half-way. A request while one is running is ignored (no duplicate initialize).
     */
    fun requestProfile() {
        if (!isConfigured || !profileRequest.compareAndSet(false, true)) return
        scope.launch {
            try {
                prepareProfile()
            } finally {
                profileRequest.set(false)
            }
        }
    }

    /**
     * Initializes the current user's profile (deduplicated by the profile coordinator) and, for a
     * brand-new profile without a nickname, applies the nickname typed at sign-up for this same
     * email. An existing nickname is never overwritten.
     */
    suspend fun prepareProfile() {
        val coordinator = auth ?: return
        val profiles = profile ?: return
        val result = profiles.initialize()
        if (result !is ApiResult.Success || result.data.nickname != null) return
        val pending = pendingNickname ?: return
        val email = coordinator.currentUser()?.email ?: return
        if (!email.equals(pending.email, ignoreCase = true)) return
        if (profiles.updateNickname(pending.nickname) is ApiResult.Success) pendingNickname = null
    }

    /** Reads the ready profile again; see [UserProfileCoordinator.refresh]. */
    suspend fun refreshProfile() {
        profile?.refresh()
    }

    suspend fun updateNickname(nickname: String): ApiResult<UserProfileDto> =
        profile?.updateNickname(nickname) ?: ApiResult.Failure(ApiError.Configuration)

    /**
     * Signs out. Protected screens close as soon as this starts (the coordinator blocks the session
     * before it suspends). [cleanupIncomplete] reports a NOT_GUARANTEED local cleanup; a server
     * result is never presented as a confirmed revocation.
     */
    suspend fun signOut(): SignOutReport? {
        val coordinator = auth ?: return null
        pendingNickname = null
        val report = (coordinator.signOut() as? AuthResult.Success)?.value
        _cleanupIncomplete.value = report?.storage == LocalSessionCleanup.NOT_GUARANTEED
        return report
    }

    companion object {
        /** Production wiring from BuildConfig. Invalid or missing settings give [AppGate.ConfigurationError]. */
        fun create(context: Context): ClassicFyAppSession {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val supabase = SupabaseConfig.parse(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            val apiConfig = try {
                ApiConfig.create(BuildConfig.API_BASE_URL)
            } catch (_: ApiConfigurationException) {
                null
            }
            if (supabase !is SupabaseConfigResult.Valid || apiConfig == null) {
                return ClassicFyAppSession(null, null, scope)
            }
            val gateway = SupabaseAuthGateway(SupabaseClientFactory.create(supabase.config))
            val store = EncryptedSessionStore.create(context.applicationContext, supabase.config.origin)
            val auth = AuthSessionCoordinator(gateway, store, scope)
            val api = RetrofitFactory.create(apiConfig, HttpClientFactory.create(apiConfig, auth))
                .create(ClassicFyApi::class.java)
            return assemble(auth, api, scope)
        }

        /** Explicit test wiring with fakes of the existing interfaces. Never used by the app itself. */
        fun forTesting(
            gateway: AuthGateway,
            store: SessionStore,
            api: ClassicFyApi,
            scope: CoroutineScope,
            nowMillis: () -> Long = System::currentTimeMillis
        ): ClassicFyAppSession =
            assemble(AuthSessionCoordinator(gateway, store, scope, Dispatchers.IO, nowMillis), api, scope)

        /** A session with no configuration, as an unconfigured build has. */
        fun unconfigured(scope: CoroutineScope): ClassicFyAppSession = ClassicFyAppSession(null, null, scope)

        private fun assemble(auth: AuthSessionCoordinator, api: ClassicFyApi, scope: CoroutineScope) =
            ClassicFyAppSession(auth, UserProfileCoordinator(auth, UserRepository(api, auth), scope), scope,
                CatalogRepository(api, auth), TasteRepository(api, auth))
    }
}

/** Holds the single [ClassicFyAppSession] of the process, so screens and activity recreation share it. */
object AppSessionHolder {
    @Volatile private var instance: ClassicFyAppSession? = null

    fun get(context: Context): ClassicFyAppSession =
        instance ?: synchronized(this) {
            instance ?: ClassicFyAppSession.create(context.applicationContext).also { instance = it }
        }
}
