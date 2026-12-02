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
