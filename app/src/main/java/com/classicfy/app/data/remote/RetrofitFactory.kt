package com.classicfy.app.data.remote

import com.classicfy.app.data.remote.auth.AccessTokenProvider
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

object RetrofitFactory {
    private val JSON_MEDIA_TYPE = "application/json; charset=UTF-8".toMediaType()

    /** Uses an existing client, so tests and later steps can share or replace it. */
    fun create(config: ApiConfig, client: OkHttpClient, json: Json = ClassicFyJson): Retrofit =
        Retrofit.Builder()
            .baseUrl(config.baseUrl)
            .client(client)
            .addConverterFactory(json.asConverterFactory(JSON_MEDIA_TYPE))
            .build()

    fun create(config: ApiConfig, tokens: AccessTokenProvider): Retrofit =
        create(config, HttpClientFactory.create(config, tokens))
}
