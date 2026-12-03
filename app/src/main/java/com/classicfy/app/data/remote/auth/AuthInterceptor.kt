package com.classicfy.app.data.remote.auth

import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import retrofit2.Invocation

/**
 * Adds the Bearer header only to [RequiresAuth] methods, and only for the configured origin.
 * A missing, blank or malformed token stops the call before anything is sent.
 *
 * With a [SessionBoundTokenProvider] the token comes from the session named by the request's
 * [SessionBinding] tag; a protected request without a binding is not sent. Reads memory only:
 * no network, disk, blocking wait or refresh happens here.
 */
internal class AuthInterceptor(
    private val baseUrl: HttpUrl,
    private val tokens: AccessTokenProvider
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val needsAuth = request.tag(Invocation::class.java)
            ?.method()?.isAnnotationPresent(RequiresAuth::class.java) == true
        if (!sameOrigin(request.url)) throw ForeignOriginException()
        if (!needsAuth) {
            // A public call must not carry credentials, even if a caller added a header by hand.
            return chain.proceed(request.newBuilder().removeHeader("Authorization").build())
        }
        val binding = request.tag(SessionBinding::class.java)
        val token = if (tokens is SessionBoundTokenProvider) {
            // No fallback to the current session: an unbound request has no owner to check.
            binding ?: throw MissingAccessTokenException()
            tokens.accessTokenFor(binding.generation)
        } else {
            tokens.currentToken()
        }
        if (token.isNullOrBlank() || !TOKEN_FORMAT.matches(token)) throw MissingAccessTokenException()
        binding?.sentToken = token
        return chain.proceed(request.newBuilder().header("Authorization", "Bearer $token").build())
    }

    private fun sameOrigin(url: HttpUrl) =
        url.scheme == baseUrl.scheme && url.host == baseUrl.host && url.port == baseUrl.port

    private companion object {
        // Same character set the Backend accepts; the token is not interpreted as a JWT.
        val TOKEN_FORMAT = Regex("[A-Za-z0-9\\-._~+/]+=*")
    }
}
