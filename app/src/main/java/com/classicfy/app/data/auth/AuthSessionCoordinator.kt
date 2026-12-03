package com.classicfy.app.data.auth

import com.classicfy.app.data.auth.session.SessionClear
import com.classicfy.app.data.auth.session.SessionLoad
import com.classicfy.app.data.auth.session.SessionSave
import com.classicfy.app.data.auth.session.SessionStore
import com.classicfy.app.data.remote.auth.SessionBinding
import com.classicfy.app.data.remote.auth.SessionBoundTokenProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Single owner of the Supabase session: what is signed in, what is stored, and which access token
 * the Backend client may send. Not wired into the app yet (Android step 3 STEP 4).
 *
 * Rules it keeps:
 * - A token is handed out only for a session the server accepted in this process (sign-in,
 *   sign-up with session, or a successful refresh during [restore]). A stored file alone is never
 *   proof.
 * - Every sign-in, sign-out, restore and rejection starts a new *generation*. Tokens, refresh
 *   results and saves from an older generation are ignored, so a late answer can never revive a
 *   signed-out session or leak user A's token to user B (also when B is the same account).
 * - [currentToken] only reads memory: no disk, network, locking wait or refresh.
 * - Refresh is single-flight per generation, never retried automatically, and never done by the
 *   SDK (its auto refresh is off and it holds no session).
 *
 * @param gateway null when Supabase is not configured; the coordinator then stays in
 *   [AuthState.ConfigurationError].
 * @param scope runs shared refreshes so one caller's cancellation does not cancel the others.
 * @param nowMillis wall clock, replaceable in tests.
 */
class AuthSessionCoordinator(
    private val gateway: AuthGateway?,
    private val store: SessionStore,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val expirySkewMillis: Long = DEFAULT_EXPIRY_SKEW_MILLIS
) : SessionBoundTokenProvider {

    private class Active(val generation: Long, val session: AuthSession)
    private class TokenSnapshot(val generation: Long, val value: String, val expiresAtMillis: Long)
    private class RefreshFlight(val generation: Long, val deferred: Deferred<AuthResult<Unit>>)

    private val lock = Any()
    private val generation = AtomicLong(0)
    private val token = AtomicReference<TokenSnapshot?>(null)

    // Guarded by [lock].
    private var active: Active? = null
    private var refreshFlight: RefreshFlight? = null
    private var wipePending = false

    /** Serializes restore, sign-up, sign-in and the clean-up half of sign-out. */
    private val operationMutex = Mutex()
    /** Serializes every store access; saves check the generation inside it. */
    private val storeMutex = Mutex()

    private val _state = MutableStateFlow<AuthState>(
        if (gateway == null) AuthState.ConfigurationError else AuthState.SignedOut
    )
    val state: StateFlow<AuthState> = _state.asStateFlow()

    private val _operation = MutableStateFlow<AuthOperationStatus>(AuthOperationStatus.Idle)
    val operation: StateFlow<AuthOperationStatus> = _operation.asStateFlow()

    // ---------------------------------------------------------------- token supply

    /**
     * The access token for the Backend, or null: before restore/sign-in, during restore, after
     * sign-out or rejection, and from [expirySkewMillis] before expiry onwards (an expired token
     * is never returned). Safe from any thread; reads memory only.
     */
    override fun currentToken(): String? {
        val snapshot = token.get() ?: return null
        return snapshot.takeIf { usable(it, generation.get()) }?.value
    }

    /** The generation of the current session, for binding one request to one session (STEP 5). */
    override fun currentGeneration(): Long = generation.get()

    /** Like [currentToken], but only if the session is still the one of [expectedGeneration]. */
    override fun accessTokenFor(expectedGeneration: Long): String? {
        val snapshot = token.get() ?: return null
        if (snapshot.generation != expectedGeneration) return null
        return snapshot.takeIf { usable(it, generation.get()) }?.value
    }

    /** The user of the session that is current right now, or null. Reads memory only. */
    fun currentUser(): AuthUser? = synchronized(lock) {
        active?.takeIf { it.generation == generation.get() }?.session?.user
    }

    /**
     * A binding for the current session if it has a usable token right now, else null. Reads
     * memory only.
     */
    fun bindCurrentSession(): SessionBinding? = synchronized(lock) {
        val current = active?.takeIf { it.generation == generation.get() } ?: return null
        if (accessTokenFor(current.generation) == null) return null
        SessionBinding(current.generation, current.session.user.id)
    }

    /**
     * The Backend answered 401 to a request bound by [binding]. If that request's token is still
     * the current one, it is not handed out again; the session itself, the stored file and the
     * refresh token are kept, so an explicit retry refreshes first ([needsRefresh] becomes true).
     * A 401 for an older session, or for a token that a refresh has already replaced, changes
     * nothing. Never signs out and never refreshes by itself.
     *
     * @return true when the current token was blocked.
     */
    fun reportBackendRejected(binding: SessionBinding): Boolean = synchronized(lock) {
        val sent = binding.sentToken ?: return false
        val snapshot = token.get() ?: return false
        if (binding.generation != generation.get() || snapshot.generation != binding.generation) return false
        if (snapshot.value != sent) return false
        token.set(null)
        _state.value = AuthState.RecoveryRequired(retryable = true, reason = AuthErrorKind.REQUEST_REJECTED)
        true
    }

    private fun usable(snapshot: TokenSnapshot, current: Long): Boolean =
        snapshot.generation == current && nowMillis() < snapshot.expiresAtMillis - expirySkewMillis

    // ---------------------------------------------------------------- operations

    /**
     * Checks a stored session with the server and adopts it only if the server refreshes it.
     * Not called automatically; the caller decides when (STEP 5 wires it).
     *
     * @return the user, or null when nothing was stored.
     */
    suspend fun restore(): AuthResult<AuthUser?> {
        val gw = gateway ?: return AuthResult.Failure(AuthErrorKind.CONFIGURATION)
        // A session is already held: refreshing it is the retry. Starting over from the file would
        // supersede it, and dropping a session that shares the same server session would revoke
        // the very session being restored.
        synchronized(lock) { active?.takeIf { it.generation == generation.get() } }?.let { held ->
            if (currentToken() != null) return AuthResult.Success(held.session.user)
            return when (val refreshed = refresh()) {
                is AuthResult.Success -> AuthResult.Success(held.session.user)
                is AuthResult.Failure -> refreshed
            }
        }
        return userOperation(AuthOperation.RESTORE) {
            val gen = beginGeneration()
            synchronized(lock) { active = null }
            setStateIf(gen, AuthState.Restoring)

            if (synchronized(lock) { wipePending }) {
                // An earlier sign-out could not remove the file. Never restore it; try again now.
                if (clearStoreNow() is SessionClear.Failed) {
                    setStateIf(gen, AuthState.RecoveryRequired(retryable = true, reason = AuthErrorKind.STORAGE))
                    return@userOperation AuthResult.Failure(AuthErrorKind.STORAGE)
                }
                synchronized(lock) { wipePending = false }
            }

            when (val loaded = storeMutex.withLock { withContext(ioDispatcher) { store.load() } }) {
                SessionLoad.None -> {
                    setStateIf(gen, AuthState.SignedOut)
                    AuthResult.Success(null)
                }
                is SessionLoad.Corrupt -> {
                    // Unusable for good: remove it so it is not tried again.
                    clearStoreNow()
                    setStateIf(gen, AuthState.SignedOut)
                    AuthResult.Failure(AuthErrorKind.STORAGE)
                }
                is SessionLoad.Unavailable -> {
                    setStateIf(gen, AuthState.RecoveryRequired(retryable = true, reason = AuthErrorKind.STORAGE))
                    AuthResult.Failure(AuthErrorKind.STORAGE)
                }
                is SessionLoad.Loaded -> restoreLoaded(gw, gen, loaded.session)
            }
        }
    }

    private suspend fun restoreLoaded(gw: AuthGateway, gen: Long, stored: AuthSession): AuthResult<AuthUser?> =
        when (val refreshed = gw.refresh(stored.refreshToken)) {
            is AuthResult.Success -> {
                if (refreshed.value.user.id != stored.user.id) {
                    // The server answered for someone else: trust neither.
                    discard(refreshed.value)
                    clearStoreNow()
                    setStateIf(gen, AuthState.RecoveryRequired(retryable = false, reason = AuthErrorKind.SESSION_REJECTED))
                    AuthResult.Failure(AuthErrorKind.SESSION_REJECTED)
                } else {
                    establish(gen, refreshed.value)
                }
            }
            is AuthResult.Failure -> {
                if (refreshed.error == AuthErrorKind.SESSION_REJECTED) {
                    clearStoreNow()
                    setStateIf(gen, AuthState.RecoveryRequired(retryable = false, reason = AuthErrorKind.SESSION_REJECTED))
                } else {
                    // Transient: keep the file, hand out no token, let the caller retry restore().
                    setStateIf(gen, AuthState.RecoveryRequired(retryable = true, reason = refreshed.error))
                }
                refreshed
            }
        }

    suspend fun signIn(email: String, password: String): AuthResult<AuthUser> {
        val gw = gateway ?: return AuthResult.Failure(AuthErrorKind.CONFIGURATION)
        return userOperation(AuthOperation.SIGN_IN) {
            val gen = replaceCurrentSession(gw)
            when (val result = gw.signIn(email, password)) {
                is AuthResult.Success -> establish(gen, result.value)
                is AuthResult.Failure -> result
            }
        }
    }

    suspend fun signUp(email: String, password: String): AuthResult<SignUpResult> {
        val gw = gateway ?: return AuthResult.Failure(AuthErrorKind.CONFIGURATION)
        return userOperation(AuthOperation.SIGN_UP) {
            val gen = replaceCurrentSession(gw)
            when (val result = gw.signUp(email, password)) {
                is AuthResult.Success -> when (val outcome = result.value) {
                    is SignUpOutcome.SignedIn -> when (val established = establish(gen, outcome.session)) {
                        is AuthResult.Success -> AuthResult.Success(SignUpResult.SignedIn(established.value))
                        is AuthResult.Failure -> established
                    }
                    SignUpOutcome.ConfirmationRequired -> AuthResult.Success(SignUpResult.ConfirmationRequired)
                }
                is AuthResult.Failure -> result
            }
        }
    }

    /**
     * Refreshes the current session with the SDK's refresh API. Concurrent callers share one
     * server call. Nothing retries automatically. A definite rejection signs the user out
     * ([AuthState.RecoveryRequired] with retryable = false); a transient failure keeps the session.
     */
    suspend fun refresh(): AuthResult<Unit> {
        val gw = gateway ?: return AuthResult.Failure(AuthErrorKind.CONFIGURATION)
        val deferred = synchronized(lock) {
            val current = active?.takeIf { it.generation == generation.get() }
                ?: return AuthResult.Failure(AuthErrorKind.NOT_AUTHENTICATED)
            refreshFlight?.takeIf { it.generation == current.generation }?.deferred
                ?: scope.async(start = CoroutineStart.LAZY) { performRefresh(gw, current) }
                    .also { refreshFlight = RefreshFlight(current.generation, it) }
        }
        deferred.start()
        return try {
            deferred.await()
        } catch (e: CancellationException) {
            // Either this caller was cancelled (rethrown by ensureActive) or a sign-out cancelled
            // the shared refresh, which is not this caller's failure.
            currentCoroutineContext().ensureActive()
            AuthResult.Failure(AuthErrorKind.SUPERSEDED)
        }
    }

    private suspend fun performRefresh(gw: AuthGateway, current: Active): AuthResult<Unit> {
        val gen = current.generation
        try {
            return when (val result = gw.refresh(current.session.refreshToken)) {
                is AuthResult.Success -> {
                    if (result.value.user.id != current.session.user.id) {
                        discard(result.value)
                        reject(gen, AuthErrorKind.SESSION_REJECTED)
                        AuthResult.Failure(AuthErrorKind.SESSION_REJECTED)
                    } else {
                        when (val established = establish(gen, result.value)) {
                            is AuthResult.Success -> AuthResult.Success(Unit)
                            is AuthResult.Failure -> established
                        }
                    }
                }
                is AuthResult.Failure -> {
                    if (result.error == AuthErrorKind.SESSION_REJECTED) {
                        reject(gen, AuthErrorKind.SESSION_REJECTED)
                    } else if (nowMillis() >= current.session.expiresAtEpochSeconds * 1000 - expirySkewMillis) {
                        // Same boundary as currentToken(): the old token is no longer handed out,
                        // so the state must not keep claiming a usable session.
                        setStateIf(gen, AuthState.RecoveryRequired(retryable = true, reason = result.error))
                    }
                    result
                }
            }
        } finally {
            synchronized(lock) {
                if (refreshFlight?.generation == gen) refreshFlight = null
            }
        }
    }

    /**
     * Signs out on this device. Tokens are blocked before this function suspends; a running
     * refresh is cancelled and its late result dropped. Then the stored session is removed and,
     * best effort, the server revokes the refresh token (local scope). Never fails as a whole:
     * see [SignOutReport] for what could not be done.
     */
    suspend fun signOut(): AuthResult<SignOutReport> {
        val gen = beginGeneration()
        if (gateway != null) setStateIf(gen, AuthState.SignedOut)
        return userOperation(AuthOperation.SIGN_OUT) {
            val previous = synchronized(lock) { active.also { active = null } }
            val storage = when (clearStoreNow()) {
                SessionClear.Cleared -> LocalSessionCleanup.CLEARED
                is SessionClear.Invalidated -> LocalSessionCleanup.INVALIDATED
                is SessionClear.Failed -> LocalSessionCleanup.NOT_GUARANTEED
            }
            // In-process backstop for the case where nothing durable worked.
            synchronized(lock) { wipePending = storage == LocalSessionCleanup.NOT_GUARANTEED }
            val expired = previous != null && nowMillis() >= previous.session.expiresAtEpochSeconds * 1000
            val server = when {
                previous == null -> ServerSignOut.NO_SESSION
                gateway == null -> ServerSignOut.NOT_CONFIGURED
                gateway.signOut(previous.session) is AuthResult.Success -> ServerSignOut.REQUEST_COMPLETED_UNVERIFIED
                else -> ServerSignOut.FAILED
            }
            AuthResult.Success(SignOutReport(server = server, accessTokenExpired = expired, storage = storage))
        }
    }

    /**
     * True when a session is held but its access token is not handed out any more (within the
     * expiry margin or past expiry). The caller should then call [refresh] once.
     */
    fun needsRefresh(): Boolean {
        val current = synchronized(lock) { active?.takeIf { it.generation == generation.get() } } ?: return false
        return currentToken() == null && current.generation == generation.get()
    }

    // ---------------------------------------------------------------- internals

    private suspend fun <T> userOperation(type: AuthOperation, block: suspend () -> AuthResult<T>): AuthResult<T> =
        operationMutex.withLock {
            _operation.value = AuthOperationStatus.Running(type)
            try {
                block().also {
                    _operation.value = when (it) {
                        is AuthResult.Failure -> AuthOperationStatus.Failed(type, it.error)
                        is AuthResult.Success -> AuthOperationStatus.Idle
                    }
                }
            } catch (e: CancellationException) {
                _operation.value = AuthOperationStatus.Idle
                throw e
            }
        }

    /** New generation: blocks the current token at once and cancels any running refresh. */
    private fun beginGeneration(): Long = synchronized(lock) {
        val next = generation.incrementAndGet()
        token.set(null)
        refreshFlight?.deferred?.cancel()
        refreshFlight = null
        next
    }

    /**
     * Before a sign-in or sign-up: whoever was signed in is signed out first (memory, store and,
     * best effort, the server), so nothing of theirs survives into the new session.
     */
    private suspend fun replaceCurrentSession(gw: AuthGateway): Long {
        val gen = beginGeneration()
        val previous = synchronized(lock) { active.also { active = null } }
        clearStoreNow()
        if (previous != null) withContext(NonCancellable) { gw.signOut(previous.session) }
        setStateIf(gen, AuthState.SignedOut)
        return gen
    }

    /**
     * Saves and adopts [session] for generation [gen]. If the generation moved on meanwhile the
     * session is dropped and revoked. If saving fails the session is kept in memory only and any
     * older file is removed: after a refresh it holds an already used refresh token.
     */
    private suspend fun establish(gen: Long, session: AuthSession): AuthResult<AuthUser> {
        val saved = storeMutex.withLock {
            if (generation.get() != gen) return@withLock null
            withContext(NonCancellable + ioDispatcher) { store.save(session) }
        }
        if (saved == null) {
            discard(session)
            return AuthResult.Failure(AuthErrorKind.SUPERSEDED)
        }
        val persisted = saved is SessionSave.Saved
        if (!persisted) clearStoreIf(gen)
        val adopted = synchronized(lock) {
            if (generation.get() != gen) return@synchronized false
            active = Active(gen, session)
            token.set(TokenSnapshot(gen, session.accessToken, session.expiresAtEpochSeconds * 1000))
            _state.value = AuthState.Authenticated(session.user, gen, persisted)
            true
        }
        if (!adopted) {
            discard(session)
            return AuthResult.Failure(AuthErrorKind.SUPERSEDED)
        }
        return AuthResult.Success(session.user)
    }

    /** The server rejected generation [gen]'s session: block it, forget it, delete it. */
    private suspend fun reject(gen: Long, reason: AuthErrorKind) {
        val next = synchronized(lock) {
            if (generation.get() != gen) return
            val next = generation.incrementAndGet()
            token.set(null)
            active = null
            _state.value = AuthState.RecoveryRequired(retryable = false, reason = reason)
            next
        }
        clearStoreIf(next)
    }

    /** Revokes a session the coordinator will not use. Best effort; its outcome does not matter. */
    private suspend fun discard(session: AuthSession) {
        val gw = gateway ?: return
        withContext(NonCancellable) { gw.signOut(session) }
    }

    private suspend fun clearStoreNow(): SessionClear =
        withContext(NonCancellable) { storeMutex.withLock { withContext(ioDispatcher) { store.clear() } } }

    /** Clears the store unless a newer operation has taken over storage. */
    private suspend fun clearStoreIf(gen: Long) {
        withContext(NonCancellable) {
            storeMutex.withLock {
                if (generation.get() == gen) withContext(ioDispatcher) { store.clear() }
            }
        }
    }

    private fun setStateIf(gen: Long, state: AuthState) = synchronized(lock) {
        if (generation.get() == gen) _state.value = state
    }

    companion object {
        const val DEFAULT_EXPIRY_SKEW_MILLIS = 30_000L
    }
}
