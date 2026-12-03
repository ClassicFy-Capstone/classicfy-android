package com.classicfy.app.data.auth

/**
 * The signed-in Supabase user as the app sees it. It holds no token. The email is personal data,
 * so [toString] masks it in case the object ends up in a log or crash report.
 */
data class AuthUser(val id: String, val email: String?) {
    override fun toString(): String = "AuthUser(id=$id, email=${if (email == null) "null" else "<redacted>"})"
}

/**
 * One Supabase session. It is kept apart from the SDK's `UserSession`, whose generated
 * `toString()` prints both tokens. This class is only held in memory by the coordinator and,
 * encrypted, by [com.classicfy.app.data.auth.session.EncryptedSessionStore]. It never goes into
 * UI state, SavedState or navigation arguments.
 */
class AuthSession(
    val user: AuthUser,
    val accessToken: String,
    val refreshToken: String,
    /** When the access token expires, in Unix seconds. */
    val expiresAtEpochSeconds: Long
) {
    override fun equals(other: Any?): Boolean = other is AuthSession && user == other.user &&
        accessToken == other.accessToken && refreshToken == other.refreshToken &&
        expiresAtEpochSeconds == other.expiresAtEpochSeconds

    override fun hashCode(): Int = arrayOf<Any>(user, accessToken, refreshToken, expiresAtEpochSeconds).contentHashCode()

    override fun toString(): String =
        "AuthSession(user=$user, accessToken=<redacted>, refreshToken=<redacted>, expiresAt=$expiresAtEpochSeconds)"

    companion object {
        /** The token shape the Backend's AuthInterceptor accepts (RFC 6750 b64token). */
        private val TOKEN = Regex("[A-Za-z0-9\\-._~+/]+=*")
        private val REFRESH = Regex("[\\x21-\\x7E]{1,1024}")
        private const val MAX_TOKEN_LENGTH = 16 * 1024

        /** True when every field is something the app may safely send or store. */
        fun isWellFormed(userId: String, accessToken: String, refreshToken: String): Boolean =
            userId.isNotBlank() && userId.length <= 128 && userId.none { it.isWhitespace() || it.isISOControl() } &&
                accessToken.length <= MAX_TOKEN_LENGTH && TOKEN.matches(accessToken) &&
                REFRESH.matches(refreshToken)
    }
}

/**
 * Why an auth call failed. Each kind is a category only: no server message, URL, header or token
 * is kept, because the SDK's exception messages contain request URLs, headers (the apikey) and,
 * for decoding failures, the raw response body.
 */
enum class AuthErrorKind {
    /** Supabase is not configured for this build, or the configuration is invalid. */
    CONFIGURATION,
    /** Email or password is wrong. Says nothing about whether the account exists. */
    INVALID_CREDENTIALS,
    /** The account has to confirm its email before it can sign in. */
    EMAIL_CONFIRMATION_REQUIRED,
    /** The password does not meet the project's password rules. */
    WEAK_PASSWORD,
    /** The server refused the request for another reason (validation, sign-up disabled, ...). */
    REQUEST_REJECTED,
    /** Too many requests; try again later. */
    RATE_LIMITED,
    /** The server could not be reached or the connection broke. Transient. */
    NETWORK,
    /** The request took too long. Transient. */
    TIMEOUT,
    /** The server failed (5xx). Transient. */
    SERVER,
    /** The server definitely no longer accepts this session (refresh token revoked, reused, expired). */
    SESSION_REJECTED,
    /** The response did not match the expected contract. */
    UNEXPECTED_RESPONSE,
    /** The encrypted session file could not be read, written or deleted. */
    STORAGE,
    /** Coordinator only: there is no signed-in session to work with. */
    NOT_AUTHENTICATED,
    /** Coordinator only: a sign-out or newer sign-in replaced this operation; its result was dropped. */
    SUPERSEDED;

    /** Worth retrying later without the user doing anything. */
    val isTransient: Boolean
        get() = this == NETWORK || this == TIMEOUT || this == SERVER || this == RATE_LIMITED
}

sealed interface AuthResult<out T> {
    data class Success<out T>(val value: T) : AuthResult<T>
    data class Failure(val error: AuthErrorKind) : AuthResult<Nothing>
}

/** What a sign-up produced. Neither case says whether the email was already registered. */
sealed interface SignUpOutcome {
    /** The project issues a session at sign-up (email confirmation off). */
    class SignedIn(val session: AuthSession) : SignUpOutcome {
        override fun toString(): String = "SignedIn(session=$session)"
    }

    /** Accepted, but no session yet: the user has to confirm the email first. */
    data object ConfirmationRequired : SignUpOutcome
}
