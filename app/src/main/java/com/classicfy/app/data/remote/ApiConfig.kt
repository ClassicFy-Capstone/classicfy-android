package com.classicfy.app.data.remote

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.time.Duration

/** Thrown when the Backend origin is missing or unsafe; the app itself keeps running on local data. */
class ApiConfigurationException(message: String) : IllegalStateException(message)

/**
 * Validated settings for the Backend HTTP client. A real service origin must be HTTPS.
 * Nothing here is read automatically, so an unconfigured build never touches the network.
 */
class ApiConfig private constructor(
    val baseUrl: HttpUrl,
    val connectTimeout: Duration,
    val readTimeout: Duration,
    val writeTimeout: Duration,
    val callTimeout: Duration
) {
    init {
        listOf(connectTimeout, readTimeout, writeTimeout, callTimeout).forEach {
            if (it.isZero || it.isNegative) throw ApiConfigurationException("Timeouts must be positive")
        }
        if (baseUrl.username.isNotEmpty() || baseUrl.password.isNotEmpty() ||
            baseUrl.query != null || baseUrl.fragment != null
        ) throw ApiConfigurationException("Base URL must not contain credentials, query or fragment")
        if (!baseUrl.encodedPath.endsWith("/")) {
            throw ApiConfigurationException("Base URL path must end with '/'")
        }
    }

    companion object {
        // The Backend authenticates through Supabase (5 s per HTTP phase) and queries the DB (5 s),
        // so a request can legitimately take several seconds; the call limit bounds the total wait.
        val DEFAULT_CONNECT_TIMEOUT: Duration = Duration.ofSeconds(10)
        val DEFAULT_READ_TIMEOUT: Duration = Duration.ofSeconds(20)
        val DEFAULT_WRITE_TIMEOUT: Duration = Duration.ofSeconds(10)
        val DEFAULT_CALL_TIMEOUT: Duration = Duration.ofSeconds(30)

        /** Production entry point (for example `BuildConfig.API_BASE_URL`): HTTPS only. */
        fun create(
            baseUrl: String?,
            connectTimeout: Duration = DEFAULT_CONNECT_TIMEOUT,
            readTimeout: Duration = DEFAULT_READ_TIMEOUT,
            writeTimeout: Duration = DEFAULT_WRITE_TIMEOUT,
            callTimeout: Duration = DEFAULT_CALL_TIMEOUT
        ): ApiConfig {
            if (baseUrl.isNullOrBlank()) throw ApiConfigurationException("Backend base URL is not configured")
            val url = baseUrl.toHttpUrlOrNull() ?: throw ApiConfigurationException("Base URL is invalid")
            if (!url.isHttps) throw ApiConfigurationException("Base URL must use HTTPS")
            return ApiConfig(url, connectTimeout, readTimeout, writeTimeout, callTimeout)
        }

        /** JVM tests only (internal): plain HTTP is allowed solely for a loopback MockWebServer. */
        internal fun createForLoopbackTest(
            baseUrl: HttpUrl,
            connectTimeout: Duration = DEFAULT_CONNECT_TIMEOUT,
            readTimeout: Duration = DEFAULT_READ_TIMEOUT,
            writeTimeout: Duration = DEFAULT_WRITE_TIMEOUT,
            callTimeout: Duration = DEFAULT_CALL_TIMEOUT
        ): ApiConfig {
            if (baseUrl.host !in LOOPBACK_HOSTS) {
                throw ApiConfigurationException("Plain HTTP is limited to loopback test hosts")
            }
            return ApiConfig(baseUrl, connectTimeout, readTimeout, writeTimeout, callTimeout)
        }

        private val LOOPBACK_HOSTS = setOf("localhost", "127.0.0.1", "[::1]", "::1")
    }
}
