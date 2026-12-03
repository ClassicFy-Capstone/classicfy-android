package com.classicfy.app.data.remote

import com.classicfy.app.data.remote.auth.AccessTokenProvider
import com.classicfy.app.data.remote.auth.AuthInterceptor
import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient

/** Builds the single shared OkHttp client. Create it once and reuse it for every Retrofit service. */
object HttpClientFactory {
    fun create(config: ApiConfig, tokens: AccessTokenProvider): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(config.connectTimeout)
            .readTimeout(config.readTimeout)
            .writeTimeout(config.writeTimeout)
            .callTimeout(config.callTimeout)
            // A dropped connection is not silently replayed; a write could otherwise be sent twice.
            .retryOnConnectionFailure(false)
            // Idle connections are dropped before the server's (nginx ~75 s) keep-alive closes them,
            // so a request after an idle period never reuses a dead connection.
            .connectionPool(ConnectionPool(5, 60, TimeUnit.SECONDS))
            // A redirect could carry credentials elsewhere. The Backend does not need it to work.
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor(AuthInterceptor(config.baseUrl, tokens))
            // No logging interceptor: headers and bodies contain tokens and personal data.
            .build()
}
