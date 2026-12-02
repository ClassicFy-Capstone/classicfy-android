package com.classicfy.app.data.remote

import com.classicfy.app.data.remote.auth.AccessTokenProvider
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import java.time.Duration
import java.util.concurrent.atomic.AtomicReference

const val FAKE_TOKEN = "fake-test-token.NOT-REAL_123"

class MutableToken(initial: String? = FAKE_TOKEN) : AccessTokenProvider {
    private val value = AtomicReference(initial)
    fun set(token: String?) = value.set(token)
    override fun currentToken(): String? = value.get()
}

class TestHarness(
    val server: MockWebServer,
    val tokens: MutableToken,
    val config: ApiConfig,
    val client: OkHttpClient
) {
    val api: TestApi = RetrofitFactory.create(config, client).create(TestApi::class.java)
    fun shutdown() {
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
        server.shutdown()
    }
}

fun harness(
    token: String? = FAKE_TOKEN,
    connect: Duration = Duration.ofSeconds(5),
    read: Duration = Duration.ofSeconds(5),
    call: Duration = Duration.ofSeconds(10),
    basePath: String = "/api/"
): TestHarness {
    val server = MockWebServer().also { it.start() }
    val tokens = MutableToken(token)
    val config = ApiConfig.createForLoopbackTest(
        server.url(basePath), connectTimeout = connect, readTimeout = read,
        writeTimeout = Duration.ofSeconds(5), callTimeout = call
    )
    return TestHarness(server, tokens, config, HttpClientFactory.create(config, tokens))
}

fun json(body: String, code: Int = 200) = MockResponse().setResponseCode(code)
    .setHeader("Content-Type", "application/json").setBody(body)

const val ITEM_JSON = """{"id":"x1","name":"Name","count":3,"ratio":0.5}"""
