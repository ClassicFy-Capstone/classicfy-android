package com.classicfy.app.data.auth

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.SignOutScope
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthErrorCode
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.exception.AuthWeakPasswordException
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionSource
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.exceptions.SupabaseEncodingException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import java.io.IOException
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * [AuthGateway] over supabase-kt 3.2.2.
 *
 * The client must come from [com.classicfy.app.data.remote.supabase.SupabaseClientFactory] with
 * every automatic option off (the default): then the SDK neither stores nor refreshes anything.
 * On top of that, this gateway leaves no session in the SDK after a call: it reads what the call
 * produced and clears the SDK's in-memory state again. The SDK therefore cannot refresh or reuse
 * a token behind the coordinator's back, and its own background `clearSession` (sent when the
 * server answers `session_not_found`) has nothing to act on.
 *
 * Calls are serialized by a [Mutex] because they all go through the SDK's shared session state.
 * Exceptions are mapped by type and error code only; their messages are never read or kept.
 */
@OptIn(ExperimentalTime::class)
class SupabaseAuthGateway(private val client: SupabaseClient) : AuthGateway {
    private val sdkLock = Mutex()

    private enum class Op { SIGN_UP, SIGN_IN, REFRESH, FETCH_USER, SIGN_OUT }

    override suspend fun signUp(email: String, password: String): AuthResult<SignUpOutcome> =
        call(Op.SIGN_UP) {
            val user = client.auth.signUpWith(Email) {
                this.email = email
                this.password = password
            }
            // signUpWith runs session import inside runCatching and returns null on any failure,
            // which also swallows a cancellation. Check for it before trusting the outcome.
            currentCoroutineContext().ensureActive()
            val session = client.auth.currentSessionOrNull()
            val status = client.auth.sessionStatus.value
            when {
                // The response carried tokens and the SDK imported them as a sign-up session.
                session != null && status is SessionStatus.Authenticated && status.source is SessionSource.SignUp ->
                    session.toAuthSession()?.let { AuthResult.Success(SignUpOutcome.SignedIn(it)) }
                        ?: AuthResult.Failure(AuthErrorKind.UNEXPECTED_RESPONSE)
                // Tokens were present but could not be decoded or imported: the SDK returned null.
                user == null -> AuthResult.Failure(AuthErrorKind.UNEXPECTED_RESPONSE)
                // A user object without tokens: the project requires email confirmation. The same
                // answer comes back for an address that is already registered, on purpose.
                session == null && user.id.isNotBlank() -> AuthResult.Success(SignUpOutcome.ConfirmationRequired)
                else -> AuthResult.Failure(AuthErrorKind.UNEXPECTED_RESPONSE)
            }
        }

    override suspend fun signIn(email: String, password: String): AuthResult<AuthSession> =
        call(Op.SIGN_IN) {
            client.auth.signInWith(Email) {
                this.email = email
                this.password = password
            }
            currentCoroutineContext().ensureActive()
            client.auth.currentSessionOrNull()?.toAuthSession()?.let { AuthResult.Success(it) }
                ?: AuthResult.Failure(AuthErrorKind.UNEXPECTED_RESPONSE)
        }

    override suspend fun refresh(refreshToken: String): AuthResult<AuthSession> =
        call(Op.REFRESH) {
            // Stateless in the SDK: one POST token?grant_type=refresh_token, no session import.
            val session = client.auth.refreshSession(refreshToken)
            currentCoroutineContext().ensureActive()
            session.toAuthSession()?.let { AuthResult.Success(it) }
                ?: AuthResult.Failure(AuthErrorKind.UNEXPECTED_RESPONSE)
        }

    override suspend fun fetchUser(accessToken: String): AuthResult<AuthUser> =
        call(Op.FETCH_USER) {
            val user = client.auth.retrieveUser(accessToken)
            currentCoroutineContext().ensureActive()
            user.toAuthUser()?.let { AuthResult.Success(it) } ?: AuthResult.Failure(AuthErrorKind.UNEXPECTED_RESPONSE)
        }

    override suspend fun signOut(session: AuthSession): AuthResult<Unit> =
        call(Op.SIGN_OUT) {
            // The SDK's signOut only calls the server when it holds a session, so hand it this one
            // for the duration of the call. No auto refresh, and nothing is saved (autoSave is off).
            client.auth.importSession(session.toUserSession(), autoRefresh = false, source = SessionSource.Unknown)
            // LOCAL revokes this device's refresh token only. 401/403/404 are treated as already
            // signed out by the SDK; anything else is thrown before it clears local state, which
            // `call` does in any case.
            client.auth.signOut(SignOutScope.LOCAL)
            AuthResult.Success(Unit)
        }

    /**
     * Runs one SDK call and then leaves no session in the SDK, whatever happened (clearSession is
     * local only: no network). If the call ended in an exception (cancellation, or a bug), that
     * exception is what the caller sees; a cleanup failure is only attached to it as suppressed.
     * If the call returned normally and the cleanup fails, the cleanup failure is thrown: with the
     * in-memory SessionManager the factory installs that can only be a bug, and the gateway's
     * "no SDK session" guarantee would no longer hold.
     */
    private suspend fun <T> call(op: Op, block: suspend () -> AuthResult<T>): AuthResult<T> = sdkLock.withLock {
        val outcome = try {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val kind = classify(e, op) ?: throw e
                currentCoroutineContext().ensureActive()
                AuthResult.Failure(kind)
            }
        } catch (primary: Throwable) {
            try {
                withContext(NonCancellable) { clearSdkSession() }
            } catch (cleanup: Throwable) {
                if (cleanup !== primary) primary.addSuppressed(cleanup)
            }
            throw primary
        }
        withContext(NonCancellable) { clearSdkSession() }
        outcome
    }

    private suspend fun clearSdkSession() {
        if (client.auth.currentSessionOrNull() != null ||
            client.auth.sessionStatus.value !is SessionStatus.NotAuthenticated
        ) {
            client.auth.clearSession()
        }
    }

    private companion object {
        /**
         * Error codes whose documented meaning is that the session can never be used again
         * (Supabase Auth error code reference): the refresh token's session is gone, the token was
         * revoked outside the reuse interval, the session was signed out, deleted or timed out, or
         * the user no longer exists. Only these end a session. Not included on purpose:
         * `user_banned` (lasts only while banned_until is active), `bad_jwt` (about the access
         * token, not the session) and every bare HTTP status, which the docs say not to rely on.
         */
        private val SESSION_ENDED = setOf(
            AuthErrorCode.RefreshTokenNotFound, AuthErrorCode.RefreshTokenAlreadyUsed,
            AuthErrorCode.SessionNotFound, AuthErrorCode.SessionExpired, AuthErrorCode.UserNotFound
        )
        private val RATE_LIMITS = setOf(
            AuthErrorCode.OverRequestRateLimit, AuthErrorCode.OverEmailSendRateLimit,
            AuthErrorCode.OverSmsSendRateLimit
        )

        /**
         * Maps an SDK failure to a category, or null for anything that is not an expected I/O,
         * HTTP or response-shape failure (those are bugs and must surface).
         */
        fun classify(e: Exception, op: Op): AuthErrorKind? {
            val sessionCall = op == Op.REFRESH || op == Op.FETCH_USER
            val credentialCall = op == Op.SIGN_IN || op == Op.SIGN_UP
            return when (e) {
                is AuthWeakPasswordException -> if (credentialCall) AuthErrorKind.WEAK_PASSWORD else AuthErrorKind.REQUEST_REJECTED
                is AuthRestException -> when (val code = e.errorCode) {
                    in SESSION_ENDED -> if (sessionCall) AuthErrorKind.SESSION_REJECTED else AuthErrorKind.REQUEST_REJECTED
                    AuthErrorCode.InvalidCredentials ->
                        if (credentialCall) AuthErrorKind.INVALID_CREDENTIALS else AuthErrorKind.REQUEST_REJECTED
                    AuthErrorCode.EmailNotConfirmed ->
                        if (credentialCall) AuthErrorKind.EMAIL_CONFIRMATION_REQUIRED else AuthErrorKind.REQUEST_REJECTED
                    AuthErrorCode.WeakPassword ->
                        if (credentialCall) AuthErrorKind.WEAK_PASSWORD else AuthErrorKind.REQUEST_REJECTED
                    AuthErrorCode.RequestTimeout -> AuthErrorKind.TIMEOUT
                    in RATE_LIMITS -> AuthErrorKind.RATE_LIMITED
                    // Unknown or unlisted code (errorCode is null for codes the SDK enum lacks).
                    else -> byStatus(e.statusCode)
                }
                is RestException -> byStatus(e.statusCode)
                is HttpRequestTimeoutException -> AuthErrorKind.TIMEOUT
                // Body is not the JSON the SDK expects (Ktor's converter or kotlinx decoding).
                is SupabaseEncodingException, is SerializationException, is ContentConvertException ->
                    AuthErrorKind.UNEXPECTED_RESPONSE
                // The SDK's error-body parser calls `jsonObject` on whatever the server sent, so an
                // HTML or plain-text error page fails with a bare IllegalArgumentException from
                // kotlinx JSON element access. Only that origin counts as a response problem; any
                // other IllegalArgumentException is a bug and is rethrown.
                is IllegalArgumentException ->
                    if (e.stackTrace.take(3).any { it.className.startsWith("kotlinx.serialization.json.") }) {
                        AuthErrorKind.UNEXPECTED_RESPONSE
                    } else null
                // HttpRequestException (connection failures) and other I/O errors.
                is IOException -> AuthErrorKind.NETWORK
                else -> null
            }
        }

        /**
         * Without a known error code the status alone never ends a session: an unexplained 400,
         * 401 or 403 is REQUEST_REJECTED, which keeps the stored session (no token is handed out
         * while it is unusable, regardless).
         */
        private fun byStatus(status: Int): AuthErrorKind = when {
            status == 429 -> AuthErrorKind.RATE_LIMITED
            status == 408 -> AuthErrorKind.TIMEOUT
            status >= 500 -> AuthErrorKind.SERVER
            status in 400..499 -> AuthErrorKind.REQUEST_REJECTED
            else -> AuthErrorKind.UNEXPECTED_RESPONSE
        }

        fun UserInfo.toAuthUser(): AuthUser? =
            if (id.isBlank()) null else AuthUser(id = id, email = email?.takeIf { it.isNotBlank() })

        fun UserSession.toAuthSession(): AuthSession? {
            val user = user?.toAuthUser() ?: return null
            if (!tokenType.equals("bearer", ignoreCase = true)) return null
            if (expiresIn <= 0) return null
            if (!AuthSession.isWellFormed(user.id, accessToken, refreshToken)) return null
            return AuthSession(user, accessToken, refreshToken, expiresAt.epochSeconds)
        }

        fun AuthSession.toUserSession(): UserSession {
            val expiresAt = Instant.fromEpochSeconds(expiresAtEpochSeconds)
            return UserSession(
                accessToken = accessToken, refreshToken = refreshToken,
                expiresIn = 3600L, tokenType = "bearer", expiresAt = expiresAt
            )
        }
    }
}
