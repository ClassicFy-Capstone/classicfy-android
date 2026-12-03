package com.classicfy.app.data.remote.auth

import java.io.IOException

/**
 * Supplies the current Access Token from memory. It must be fast and non-blocking: the OkHttp
 * interceptor that reads it is synchronous, so session refresh belongs outside the request path
 * (Android step 3 keeps this value current from the Supabase session).
 */
fun interface AccessTokenProvider {
    fun currentToken(): String?
}

/** For requests that need no authentication, and for builds without a session. */
object NoAccessToken : AccessTokenProvider {
    override fun currentToken(): String? = null
}

/** Marks an API method that needs `Authorization: Bearer`. Unmarked methods never receive a token. */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class RequiresAuth

/** The request was not sent: an authenticated call had no usable token. Never carries the token. */
class MissingAccessTokenException : IOException("Access token is missing or unusable")

/** The request was not sent: it targets something other than the configured Backend origin. */
class ForeignOriginException : IOException("Request does not target the configured Backend origin")

/**
 * A provider whose tokens belong to numbered sessions (generations). With such a provider every
 * [RequiresAuth] request must carry a [SessionBinding] tag naming its session; a request without
 * one is not sent. It never falls back to whatever token happens to be current.
 */
interface SessionBoundTokenProvider : AccessTokenProvider {
    fun currentGeneration(): Long

    /** The token of session [expectedGeneration] if it is still current and usable, else null. */
    fun accessTokenFor(expectedGeneration: Long): String?
}

/**
 * Ties one protected request to the session that started it (Retrofit `@Tag`). The interceptor
 * only attaches that session's token, so a request started for user A can never carry user B's
 * token, even when both are the same account signed in twice.
 *
 * [sentToken] is the token the interceptor actually attached, kept in memory only so that a 401
 * can be matched to that exact token. It is never printed.
 */
class SessionBinding(val generation: Long, val userId: String) {
    @Volatile
    internal var sentToken: String? = null

    override fun toString(): String = "SessionBinding(generation=$generation)"
}
