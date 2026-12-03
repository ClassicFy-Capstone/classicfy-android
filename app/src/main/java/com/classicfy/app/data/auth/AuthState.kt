package com.classicfy.app.data.auth

/** What the app may assume about the user. No state carries a token. */
sealed interface AuthState {
    /** [AuthSessionCoordinator.restore] is checking a stored session with the server. No token is handed out. */
    data object Restoring : AuthState

    /** No session. Also the starting state: nothing is trusted before [AuthSessionCoordinator.restore]. */
    data object SignedOut : AuthState

    /**
     * The server accepted the session. [generation] changes on every sign-in, sign-out and
     * rejection, including a sign-in again as the same user, so work started for one session can
     * tell that it is stale. [persisted] is false when the session lives in memory only because
     * saving it failed; it is then lost when the process ends.
     *
     * Authenticated does not promise a usable access token at every moment: from 30 seconds
     * before expiry the token is withheld until a refresh succeeds. A caller that finds no token
     * ([AuthSessionCoordinator.needsRefresh] is true) calls [AuthSessionCoordinator.refresh] once;
     * if that fails transiently the state becomes [RecoveryRequired].
     */
    data class Authenticated(val user: AuthUser, val generation: Long, val persisted: Boolean) : AuthState

    /**
     * No usable session right now; no token is handed out.
     *
     * [retryable] true: the session is kept (in memory and/or on disk) and
     * [AuthSessionCoordinator.restore] may be tried again. [reason] says why it failed: transient
     * ones (network, timeout, server, rate limit, storage read), or a rejection the app could not
     * classify as definite (REQUEST_REJECTED, UNEXPECTED_RESPONSE). For the latter a retry may keep
     * failing, so the UI should also offer signing in again.
     *
     * [retryable] false: the server definitely ended the session (explicit error code); it was
     * deleted and the user must sign in again.
     */
    data class RecoveryRequired(val retryable: Boolean, val reason: AuthErrorKind) : AuthState

    /** Supabase is not configured for this build. Nothing auth related can work. */
    data object ConfigurationError : AuthState
}

enum class AuthOperation { RESTORE, SIGN_UP, SIGN_IN, REFRESH, SIGN_OUT }

/** Progress of the last user-visible operation, kept apart from [AuthState]. */
sealed interface AuthOperationStatus {
    data object Idle : AuthOperationStatus
    data class Running(val operation: AuthOperation) : AuthOperationStatus
    data class Failed(val operation: AuthOperation, val error: AuthErrorKind) : AuthOperationStatus
}

/** Sign-up as the coordinator reports it: never with tokens. */
sealed interface SignUpResult {
    data class SignedIn(val user: AuthUser) : SignUpResult
    data object ConfirmationRequired : SignUpResult
}

/** What the server side of a sign-out achieved, as far as the app can know. */
enum class ServerSignOut {
    /** There was no session to revoke. */
    NO_SESSION,

    /**
     * The SDK's logout call finished without error. In supabase-kt 3.2.2 that covers a 2xx answer
     * (session revoked) and also 401, 403 and 404, which the SDK swallows. The app cannot tell them
     * apart, so this is NOT proof that the refresh token was revoked.
     */
    REQUEST_COMPLETED_UNVERIFIED,

    /** The logout call failed (network, timeout, 5xx, ...). The refresh token may still be valid until it expires. */
    FAILED,

    /** Supabase is not configured; no server call was possible. */
    NOT_CONFIGURED
}

/** What happened to the stored session. */
enum class LocalSessionCleanup {
    /** The session file is gone. */
    CLEARED,

    /** The file could not be deleted but was durably made unusable (revocation record, overwrite or key destruction). */
    INVALIDATED,

    /**
     * Nothing durable worked. This process refuses to restore it, but after a restart the old
     * session could come back if its refresh token is still valid on the server.
     */
    NOT_GUARANTEED
}

/**
 * Local sign-out always blocks tokens and clears memory at once. The rest is reported here and
 * must not be read as one "success" flag.
 *
 * @property accessTokenExpired the session's access token was already expired when the logout
 *   call was made. The server then answers 401, which the SDK hides; the refresh token is in that
 *   case most likely not revoked, whatever [server] says.
 */
data class SignOutReport(
    val server: ServerSignOut,
    val accessTokenExpired: Boolean,
    val storage: LocalSessionCleanup
)
