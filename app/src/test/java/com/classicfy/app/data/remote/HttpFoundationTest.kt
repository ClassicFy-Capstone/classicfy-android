package com.classicfy.app.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.Duration
import java.util.concurrent.TimeUnit

class HttpFoundationTest {
    private val created = mutableListOf<TestHarness>()
    private fun harness(
        token: String? = FAKE_TOKEN, read: Duration = Duration.ofSeconds(5),
        call: Duration = Duration.ofSeconds(10)
    ) = com.classicfy.app.data.remote.harness(token = token, read = read, call = call).also { created += it }

    @After fun tearDown() = created.forEach { it.shutdown() }

    @Test fun publicRequestReachesServerWithMethodPathAndNoAuthorization() = runBlocking {
        val h = harness()
        h.server.enqueue(json(ITEM_JSON))
        val item = h.api.ping()
        val recorded = h.server.takeRequest()
        assertEquals("GET", recorded.method)
        assertEquals("/api/public/ping", recorded.path)
        assertNull("public calls must not carry a token", recorded.getHeader("Authorization"))
        assertEquals(TestItem("x1", "Name", 3, 0.5), item)
    }

    @Test fun authenticatedRequestCarriesBearerAndEncodesQuery() = runBlocking {
        val h = harness()
        h.server.enqueue(json(ITEM_JSON))
        h.api.item("a b", "한글 & 100%")
        val recorded = h.server.takeRequest()
        assertEquals("Bearer $FAKE_TOKEN", recorded.getHeader("Authorization"))
        assertEquals("/api/private/items/a%20b?q=%ED%95%9C%EA%B8%80%20%26%20100%25", recorded.path)
    }

    @Test fun requestBodyIsSerializedAsJson() = runBlocking {
        val h = harness()
        h.server.enqueue(json(ITEM_JSON))
        h.api.create(TestRequest("라벨"))
        val recorded = h.server.takeRequest()
        assertEquals("POST", recorded.method)
        assertTrue(recorded.getHeader("Content-Type")!!.startsWith("application/json"))
        assertEquals("""{"label":"라벨"}""", recorded.body.readUtf8())
    }

    @Test fun missingBlankOrMalformedTokenSendsNothing() = runBlocking {
        val h = harness(token = null)
        for (bad in listOf(null, "", "   ", "has space", "line\nbreak", "bad\"quote", "non-ascii-한글")) {
            h.tokens.set(bad)
            try {
                h.api.item("1")
                fail("expected a failure for token '$bad'")
            } catch (e: com.classicfy.app.data.remote.auth.MissingAccessTokenException) {
                assertFalse(e.message.orEmpty().contains(bad.orEmpty().ifEmpty { "\u0000" }))
            }
        }
        assertEquals("no request may reach the server", 0, h.server.requestCount)
    }

    @Test fun tokenChangesAreAppliedToTheSameClient() = runBlocking {
        val h = harness()
        h.server.enqueue(json(ITEM_JSON)); h.server.enqueue(json(ITEM_JSON))
        h.api.item("1")
        h.tokens.set("second-fake-token")
        h.api.item("1")
        assertEquals("Bearer $FAKE_TOKEN", h.server.takeRequest().getHeader("Authorization"))
        assertEquals("Bearer second-fake-token", h.server.takeRequest().getHeader("Authorization"))
    }

    @Test fun manuallyAddedAuthorizationIsNotForwardedOnPublicCalls() {
        val h = harness()
        h.server.enqueue(json(ITEM_JSON))
        val request = okhttp3.Request.Builder().url(h.config.baseUrl.resolve("public/ping")!!)
            .header("Authorization", "Bearer manual-fake").build()
        h.client.newCall(request).execute().close()
        assertNull(h.server.takeRequest().getHeader("Authorization"))
    }

    @Test fun requestToAnotherOriginIsRefusedBeforeSending() {
        val h = harness()
        val other = harness()
        val request = okhttp3.Request.Builder().url(other.config.baseUrl.resolve("x")!!).build()
        try {
            h.client.newCall(request).execute().close()
            fail("expected ForeignOriginException")
        } catch (_: com.classicfy.app.data.remote.auth.ForeignOriginException) {
        }
        assertEquals(0, other.server.requestCount)
        assertEquals(0, h.server.requestCount)
    }

    @Test fun redirectIsNotFollowedAndTokenNeverReachesTheTarget() = runBlocking {
        val h = harness()
        val target = harness()
        h.server.enqueue(MockResponse().setResponseCode(307)
            .setHeader("Location", target.config.baseUrl.resolve("private/items/1").toString()))
        try {
            h.api.item("1")
            fail("a redirect is not a successful response")
        } catch (e: HttpException) {
            assertEquals(307, e.code())
        }
        assertEquals(1, h.server.requestCount)
        assertEquals("redirect target must receive nothing", 0, target.server.requestCount)
    }

    @Test fun errorStatusSurfacesAsHttpExceptionWithoutParsing() = runBlocking {
        val h = harness()
        h.server.enqueue(json("""{"detail":"Invalid or missing access token"}""", 401))
        try { h.api.item("1"); fail() } catch (e: HttpException) { assertEquals(401, e.code()) }
    }

    @Test fun malformedWrongTypeAndMissingFieldResponsesFail() = runBlocking {
        val h = harness()
        listOf("""{"id":"x""", """{"id":"x","name":"n","count":true}""", """{"name":"n","count":3}""")
            .forEach { body ->
                h.server.enqueue(json(body))
                try { h.api.ping(); fail("expected failure for $body") }
                catch (_: SerializationException) {} catch (_: IOException) {}
            }
    }

    @Test fun unknownFieldsAndNullsInResponsesAreHandled() = runBlocking {
        val h = harness()
        h.server.enqueue(json("""{"id":"x","name":null,"count":0,"ratio":null,"newField":true}"""))
        assertEquals(TestItem("x", null, 0, null), h.api.ping())
    }

    @Test fun connectionFailureIsAnIoException() = runBlocking {
        val h = harness()
        h.server.shutdown()
        try { h.api.ping(); fail() } catch (_: IOException) {}
    }

    @Test fun readTimeoutIsApplied() = runBlocking {
        val h = harness(read = Duration.ofMillis(300))
        h.server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        try { h.api.ping(); fail() } catch (_: SocketTimeoutException) {}
    }

    @Test fun callTimeoutBoundsTheTotalWait() = runBlocking {
        val h = harness(read = Duration.ofSeconds(5), call = Duration.ofMillis(400))
        h.server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        try { h.api.ping(); fail() } catch (_: IOException) {}
    }

    @Test fun failedWriteIsNotReplayedAutomatically() = runBlocking {
        val h = harness()
        h.server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
        h.server.enqueue(json(ITEM_JSON))
        try { h.api.create(TestRequest("once")); fail() } catch (_: IOException) {}
        assertEquals("the write must be attempted exactly once", 1, h.server.requestCount)
    }

    @Test fun cancellationPropagatesAndIsNotWrappedAsANetworkError() = runBlocking {
        val h = harness()
        h.server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val call = async(start = CoroutineStart.UNDISPATCHED) { runCatching { h.api.ping() } }
        assertNotNull(h.server.takeRequest(5, TimeUnit.SECONDS))
        call.cancel()
        var cancelled = false
        try { call.await() } catch (_: CancellationException) { cancelled = true }
        assertTrue("the caller must observe cancellation", cancelled)
        delay(50)
        assertTrue(call.isCancelled)
    }

    @Test fun clientHasNoLoggingAndIsReusable() {
        val h = harness()
        assertEquals(1, h.client.interceptors.size)
        assertTrue(h.client.interceptors.single() is com.classicfy.app.data.remote.auth.AuthInterceptor)
        assertTrue(h.client.networkInterceptors.isEmpty())
        assertFalse(h.client.followRedirects)
        assertFalse(h.client.followSslRedirects)
        assertFalse(h.client.retryOnConnectionFailure)
        assertEquals(h.config.callTimeout.toMillis().toInt(), h.client.callTimeoutMillis)
        assertEquals(h.config.readTimeout.toMillis().toInt(), h.client.readTimeoutMillis)
    }
}
