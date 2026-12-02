package com.classicfy.app.data.repository

import com.classicfy.app.data.remote.FAKE_TOKEN
import com.classicfy.app.data.remote.RetrofitFactory
import com.classicfy.app.data.remote.TestHarness
import com.classicfy.app.data.remote.api.ClassicFyApi
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.harness
import com.classicfy.app.data.remote.json
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.Duration
import java.util.concurrent.TimeUnit

class RepositoryTest {
    private class Rig(val h: TestHarness) {
        val api: ClassicFyApi = RetrofitFactory.create(h.config, h.client).create(ClassicFyApi::class.java)
        val health = HealthRepository(api)
        val catalog = CatalogRepository(api)
    }

    private val rigs = mutableListOf<Rig>()
    private fun rig(token: String? = FAKE_TOKEN, read: Duration = Duration.ofSeconds(5)) =
        Rig(harness(token = token, read = read, basePath = "/")).also { rigs += it }

    @After fun tearDown() = rigs.forEach { it.h.shutdown() }

    private fun item(id: String, era: String? = "baroque") =
        """{"compositionID":"$id","title":"T","composerID":"c","composerName":"N","eraGroup":${era?.let { "\"$it\"" } ?: "null"},"performanceCount":1}"""

    private fun page(vararg items: String, total: Int = items.size, limit: Int = 20, offset: Int = 0) =
        """{"items":[${items.joinToString(",")}],"total":$total,"limit":$limit,"offset":$offset}"""

    private fun error(r: ApiResult<*>) = (r as ApiResult.Failure).error

    // ---- Health ----

    @Test fun healthSuccessWithoutAuthorization() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json("""{"status":"ok"}"""))
        assertTrue(r.health.health() is ApiResult.Success)
        assertNull(r.h.server.takeRequest().getHeader("Authorization"))
    }

    @Test fun healthInvalidStatusIsAContractError() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json("""{"status":"degraded"}"""))
        assertSame(ApiError.ResponseContract, error(r.health.health()))
    }

    @Test fun healthHttpErrorAndConnectionFailure() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json("""{"detail":"Internal server error"}""", 500))
        assertEquals(500, error(r.health.health()).httpStatus)
        assertEquals(1, r.h.server.requestCount)
        r.h.server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
        assertSame(ApiError.Network, error(r.health.health()))
        assertEquals(2, r.h.server.requestCount) // no automatic retry
        r.h.server.shutdown()
        assertSame(ApiError.Network, error(r.health.health())) // connection refused
    }

    // ---- Catalog ----

    @Test fun catalogSuccessPreservesOrderIdsAndSendsQueryAndBearer() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json(page(item("b"), item("a", null), item("c", "classical_transition"), total = 9, limit = 3, offset = 3)))
        val res = r.catalog.compositions("바흐 & co", EraGroupDto.BAROQUE, 3, 3) as ApiResult.Success
        assertEquals(listOf("b", "a", "c"), res.data.items.map { it.compositionID })
        assertEquals(9, res.data.total)
        val req = r.h.server.takeRequest()
        assertEquals("Bearer $FAKE_TOKEN", req.getHeader("Authorization"))
        assertEquals("baroque", req.requestUrl!!.queryParameter("eraGroup"))
        assertEquals("바흐 & co", req.requestUrl!!.queryParameter("q"))
        assertEquals("3", req.requestUrl!!.queryParameter("limit"))
        assertEquals("3", req.requestUrl!!.queryParameter("offset"))
    }

    @Test fun emptyPageIsSuccess() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json(page()))
        val res = r.catalog.compositions() as ApiResult.Success
        assertTrue(res.data.items.isEmpty())
        assertNull(r.h.server.takeRequest().requestUrl!!.query)
    }

    @Test fun missingTokenSendsNothing() = runBlocking {
        val r = rig(token = null)
        assertSame(ApiError.AuthenticationRequired, error(r.catalog.compositions()))
        assertEquals(0, r.h.server.requestCount)
    }

    @Test fun httpErrorsAreClassifiedAndNeverRetried() = runBlocking {
        val r = rig()
        val cases = listOf(
            401 to ApiError.Unauthorized::class, 403 to ApiError.Forbidden::class,
            422 to ApiError.Validation::class, 500 to ApiError.ServerError::class,
            503 to ApiError.ServiceUnavailable::class
        )
        for ((code, type) in cases) {
            r.h.server.enqueue(json("""{"detail":"x"}""", code))
            val e = error(r.catalog.compositions())
            assertEquals(type, e::class)
            assertEquals(code, e.httpStatus)
        }
        assertEquals(cases.size, r.h.server.requestCount)
    }

    @Test fun badJsonAndUnknownEraAreContractErrors() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json("{not json"))
        assertSame(ApiError.ResponseContract, error(r.catalog.compositions()))
        r.h.server.enqueue(json(page(item("a", "futuristic"))))
        assertSame(ApiError.ResponseContract, error(r.catalog.compositions()))
    }

    @Test fun readTimeoutIsATimeout() = runBlocking {
        val r = rig(read = Duration.ofMillis(300))
        r.h.server.enqueue(json(page()).setSocketPolicy(SocketPolicy.NO_RESPONSE))
        assertSame(ApiError.Timeout, error(r.catalog.compositions()))
    }

    @Test fun redirectIsNotFollowedAndLeaksNoToken() = runBlocking {
        val r = rig()
        r.h.server.enqueue(MockResponse().setResponseCode(307).setHeader("Location", "http://127.0.0.1:1/x"))
        val e = error(r.catalog.compositions())
        assertEquals(ApiError.UnexpectedHttp(307, null), e)
        assertEquals(1, r.h.server.requestCount)
        assertTrue(!e.toString().contains(FAKE_TOKEN))
    }

    @Test fun errorResultsNeverContainTokenOrUrl() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json("""{"detail":"nope"}""", 403))
        val text = error(r.catalog.compositions()).toString()
        assertTrue(!text.contains(FAKE_TOKEN) && !text.contains("127.0.0.1") && !text.contains("localhost"))
    }

    @Test fun cancellationPropagatesFromTheRepository() = runBlocking {
        val r = rig(read = Duration.ofSeconds(5))
        r.h.server.enqueue(json(page()).setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val job = async(start = CoroutineStart.UNDISPATCHED) { r.catalog.compositions() }
        r.h.server.takeRequest(2, TimeUnit.SECONDS)
        job.cancel()
        try { job.await(); fail("expected cancellation") } catch (_: CancellationException) { }
    }

    @Test fun disconnectOnFreshConnectionIsNetwork() = runBlocking {
        val r = rig()
        r.h.server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        assertSame(ApiError.Network, error(r.health.health()))
    }

    @Test fun disconnectAtStartOnReusedConnectionIsAnEmpty200ContractError() = runBlocking {
        // Observed MockWebServer behaviour: on a kept-alive connection the "disconnected" request
        // is answered with a real HTTP 200 and an empty body, so ResponseContract is correct.
        val r = rig()
        r.h.server.enqueue(json("""{"status":"ok"}"""))
        r.h.server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        assertTrue(r.health.health() is ApiResult.Success)
        assertSame(ApiError.ResponseContract, error(r.health.health()))
    }

    @Test fun callTimeoutIsATimeout() = runBlocking {
        val h = harness(call = Duration.ofMillis(300), basePath = "/")
        rigs += Rig(h)
        val repo = HealthRepository(RetrofitFactory.create(h.config, h.client).create(ClassicFyApi::class.java))
        h.server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        assertSame(ApiError.Timeout, error(repo.health()))
    }

    @Test fun hugeErrorBodyKeepsStatusAndDropsDetail() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json("""{"detail":"${"a".repeat(200_000)}"}""", 500))
        val e = error(r.health.health())
        assertEquals(ApiError.ServerError(500, null), e)
    }
}
