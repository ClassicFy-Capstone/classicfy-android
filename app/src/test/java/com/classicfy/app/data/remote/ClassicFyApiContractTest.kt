package com.classicfy.app.data.remote

import com.classicfy.app.data.remote.api.ClassicFyApi
import com.classicfy.app.data.remote.auth.MissingAccessTokenException
import com.classicfy.app.data.remote.dto.CompositionDto
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.dto.HealthStatusDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.HttpException
import java.util.concurrent.TimeUnit

class ClassicFyApiContractTest {
    private class Rig(val h: TestHarness) {
        val api: ClassicFyApi = RetrofitFactory.create(h.config, h.client).create(ClassicFyApi::class.java)
    }

    private val rigs = mutableListOf<Rig>()
    private fun rig(token: String? = FAKE_TOKEN, basePath: String = "/") =
        Rig(harness(token = token, basePath = basePath)).also { rigs += it }

    @After fun tearDown() = rigs.forEach { it.h.shutdown() }

    private fun page(vararg items: String, total: Int = items.size, limit: Int = 20, offset: Int = 0) =
        """{"items":[${items.joinToString(",")}],"total":$total,"limit":$limit,"offset":$offset}"""

    private fun item(
        id: String = "composition_1", title: String? = "Ballade No. 1", composerId: String = "composer_9",
        composer: String? = "Frédéric Chopin", era: String? = "romantic_impressionist", count: Int = 8
    ): String {
        fun s(v: String?) = v?.let { "\"$it\"" } ?: "null"
        return """{"compositionID":"$id","title":${s(title)},"composerID":"$composerId",""" +
            """"composerName":${s(composer)},"eraGroup":${s(era)},"performanceCount":$count}"""
    }

    // ---- Health ----

    @Test fun healthIsAPublicGetWithoutAnyAuthorization() = runBlocking {
        val r = rig(token = FAKE_TOKEN)
        r.h.server.enqueue(json("""{"status":"ok"}"""))
        assertEquals(HealthStatusDto.OK, r.api.health().status)
        val req = r.h.server.takeRequest()
        assertEquals("GET", req.method)
        assertEquals("/health", req.path)
        assertNull(req.getHeader("Authorization"))
        assertEquals(0, req.bodySize)
    }

    @Test fun healthWorksWithoutAToken() = runBlocking {
        val r = rig(token = null)
        r.h.server.enqueue(json("""{"status":"ok"}"""))
        r.api.health()
        assertEquals(1, r.h.server.requestCount)
    }

    @Test fun healthWithMissingNullOrWrongStatusIsNotAccepted() = runBlocking {
        val r = rig()
        listOf("""{}""", """{"status":null}""", """{"status":"down"}""", """{"status":"OK"}""", """{"status":1}""")
            .forEach { body ->
                r.h.server.enqueue(json(body))
                try { r.api.health(); fail("accepted $body") } catch (_: SerializationException) {}
            }
    }

    @Test fun healthIgnoresExtraFields() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json("""{"status":"ok","db":"up","extra":[1]}"""))
        assertEquals(HealthStatusDto.OK, r.api.health().status)
    }

    // ---- Compositions: request ----

    @Test fun defaultSearchSendsOnlyTheAuthenticatedPathWithNoQuery() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json(page()))
        r.api.compositions()
        val req = r.h.server.takeRequest()
        assertEquals("GET", req.method)
        assertEquals("/api/v1/compositions", req.path)
        assertEquals("Bearer $FAKE_TOKEN", req.getHeader("Authorization"))
        assertEquals(0, req.bodySize)
        assertTrue("no null/placeholder parameters", req.requestUrl!!.querySize == 0)
    }

    @Test fun allParametersAreSentWithWireValues() = runBlocking {
        val r = rig()
        EraGroupDto.entries.forEach { era ->
            r.h.server.enqueue(json(page()))
            r.api.compositions(query = "Chopin", eraGroup = era, limit = 100, offset = 40)
            val url = r.h.server.takeRequest().requestUrl!!
            assertEquals("Chopin", url.queryParameter("q"))
            assertEquals(era.wire, url.queryParameter("eraGroup"))
            assertEquals("100", url.queryParameter("limit"))
            assertEquals("40", url.queryParameter("offset"))
            assertEquals(setOf("q", "eraGroup", "limit", "offset"), url.queryParameterNames)
        }
        assertEquals(
            listOf("baroque", "classical_transition", "romantic_impressionist"),
            EraGroupDto.entries.map { it.wire }
        )
    }

    @Test fun eraAloneAndPagingAloneAreSentIndependently() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json(page())); r.h.server.enqueue(json(page()))
        r.api.compositions(eraGroup = EraGroupDto.BAROQUE)
        r.api.compositions(limit = 5)
        assertEquals(setOf("eraGroup"), r.h.server.takeRequest().requestUrl!!.queryParameterNames)
        assertEquals(setOf("limit"), r.h.server.takeRequest().requestUrl!!.queryParameterNames)
    }

    @Test fun specialCharactersSurviveEncodingExactlyOnce() = runBlocking {
        val r = rig()
        val terms = listOf(
            "쇼팽 발라드", "Chopin Ballade", "100%", "a_b", "wow!", "a&b=c", "1+1", "what?", "tag#1",
            "50%25", "한글 & English + 100% _!?#", " spaced "
        )
        terms.forEach { term ->
            r.h.server.enqueue(json(page()))
            r.api.compositions(query = term)
            val req = r.h.server.takeRequest()
            val url = req.requestUrl!!
            assertEquals("round trip of '$term'", term, url.queryParameter("q"))
            assertEquals(setOf("q"), url.queryParameterNames)
            assertNull("must not create a fragment", url.fragment)
            assertTrue(req.path!!.startsWith("/api/v1/compositions?q="))
        }
        r.h.server.enqueue(json(page()))
        r.api.compositions(query = "100%")
        assertTrue("percent is encoded once", r.h.server.takeRequest().path!!.endsWith("q=100%25"))
    }

    @Test fun missingTokenSendsNothingAndUserIdIsNeverSent() = runBlocking {
        val r = rig(token = null)
        for (bad in listOf(null, "", "  ")) {
            r.h.tokens.set(bad)
            try { r.api.compositions(query = "x"); fail() } catch (_: MissingAccessTokenException) {}
        }
        assertEquals(0, r.h.server.requestCount)
        r.h.tokens.set(FAKE_TOKEN)
        r.h.server.enqueue(json(page()))
        r.api.compositions()
        val req = r.h.server.takeRequest()
        assertEquals(setOf<String>(), req.requestUrl!!.queryParameterNames)
        assertNull(req.getHeader("X-User-Id"))
    }

    @Test fun changedTokenIsUsedByTheNextSearch() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json(page())); r.h.server.enqueue(json(page()))
        r.api.compositions()
        r.h.tokens.set("second-fake-token")
        r.api.compositions()
        assertEquals("Bearer $FAKE_TOKEN", r.h.server.takeRequest().getHeader("Authorization"))
        assertEquals("Bearer second-fake-token", r.h.server.takeRequest().getHeader("Authorization"))
    }

    // ---- Base URL path policy ----

    @Test fun serverRootBaseUrlProducesTheBackendPathsExactly() = runBlocking {
        val r = rig(basePath = "/")
        r.h.server.enqueue(json("""{"status":"ok"}""")); r.h.server.enqueue(json(page()))
        r.api.health(); r.api.compositions()
        assertEquals("/health", r.h.server.takeRequest().path)
        assertEquals("/api/v1/compositions", r.h.server.takeRequest().path)
    }

    @Test fun proxyPrefixBaseUrlIsPrependedOnceAndNeverDuplicated() = runBlocking {
        val r = rig(basePath = "/proxy/")
        r.h.server.enqueue(json("""{"status":"ok"}""")); r.h.server.enqueue(json(page()))
        r.api.health(); r.api.compositions()
        assertEquals("/proxy/health", r.h.server.takeRequest().path)
        assertEquals("/proxy/api/v1/compositions", r.h.server.takeRequest().path)
    }

    // ---- Compositions: response ----

    @Test fun decodesMultipleItemsKeepingServerOrderAndIds() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json(page(
            item("composition_10", "B", "composer_2", "Zed", "baroque", 1),
            item("composition_9", "A", "composer_1", "Amy", "classical_transition", 22),
            item("composition_100", "C", "composer_3", "Moe", "romantic_impressionist", 0)
        )))
        val result = r.api.compositions()
        assertEquals(listOf("composition_10", "composition_9", "composition_100"), result.items.map { it.compositionID })
        assertEquals(
            CompositionDto("composition_9", "A", "composer_1", "Amy", EraGroupDto.CLASSICAL_TRANSITION, 22),
            result.items[1]
        )
        assertEquals(listOf(EraGroupDto.BAROQUE, EraGroupDto.CLASSICAL_TRANSITION, EraGroupDto.ROMANTIC_IMPRESSIONIST),
            result.items.map { it.eraGroup })
        assertEquals(20, result.limit); assertEquals(0, result.offset)
    }

    @Test fun explicitNullsAreAcceptedForNullableFields() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json(page(item(title = null, composer = null, era = null))))
        val c = r.api.compositions().items.single()
        assertNull(c.title); assertNull(c.composerName); assertNull(c.eraGroup)
        assertEquals("composition_1", c.compositionID)
    }

    private fun itemWithout(omit: String): String {
        val fields = linkedMapOf(
            "compositionID" to "\"composition_1\"", "title" to "\"T\"", "composerID" to "\"composer_1\"",
            "composerName" to "null", "eraGroup" to "null", "performanceCount" to "3"
        )
        fields.remove(omit)
        return fields.entries.joinToString(",", "{", "}") { "\"${it.key}\":${it.value}" }
    }

    @Test fun missingKeysAreRejectedEvenForNullableFields() = runBlocking {
        val r = rig()
        listOf("title", "composerName", "eraGroup", "compositionID", "composerID", "performanceCount").forEach { key ->
            r.h.server.enqueue(json(page(itemWithout(key))))
            try { r.api.compositions(); fail("accepted a response without $key") } catch (_: SerializationException) {}
        }
        val one = itemWithout("none")
        listOf(
            """{"total":1,"limit":20,"offset":0}""",
            """{"items":[$one],"limit":20,"offset":0}""",
            """{"items":[$one],"total":1,"offset":0}""",
            """{"items":[$one],"total":1,"limit":20}"""
        ).forEach { body ->
            r.h.server.enqueue(json(body))
            try { r.api.compositions(); fail("accepted $body") } catch (_: SerializationException) {}
        }
    }

    @Test fun wrongTypesAndUnknownEraAreRejectedNotRemapped() = runBlocking {
        val r = rig()
        listOf(
            page(item().replace("\"performanceCount\":8", "\"performanceCount\":true")),
            page(item().replace("\"performanceCount\":8", "\"performanceCount\":1.5")),
            page(item().replace("\"composition_1\"", "1")),
            """{"items":{},"total":0,"limit":20,"offset":0}""",
            page(item(era = "modern")), page(item(era = "BAROQUE")), page(item(era = "")),
            """{"items":[""",
        ).forEach { body ->
            r.h.server.enqueue(json(body))
            try { r.api.compositions(); fail("accepted $body") }
            catch (_: SerializationException) {} catch (_: java.io.IOException) {}
        }
    }

    @Test fun unknownExtraFieldsAreIgnoredAtBothLevels() = runBlocking {
        val r = rig()
        val extraItem = item().dropLast(1) + ""","score":0.9}"""
        r.h.server.enqueue(json("""{"items":[$extraItem],"total":1,"limit":20,"offset":0,"rankedCount":3}"""))
        assertEquals(1, r.api.compositions().items.size)
    }

    @Test fun paginationNumbersAreKeptAsTheServerSentThem() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json(page(item("composition_1"), item("composition_2"), total = 45, limit = 2, offset = 10)))
        val first = r.api.compositions(limit = 2, offset = 10)
        assertEquals(45, first.total); assertEquals(2, first.items.size)
        assertEquals(2, first.limit); assertEquals(10, first.offset)

        r.h.server.enqueue(json(page(item("composition_45"), total = 45, limit = 2, offset = 44)))
        val last = r.api.compositions(limit = 2, offset = 44)
        assertEquals(1, last.items.size); assertEquals(45, last.total)

        r.h.server.enqueue(json(page(total = 45, limit = 20, offset = 100)))
        val beyond = r.api.compositions(offset = 100)
        assertTrue(beyond.items.isEmpty()); assertEquals(45, beyond.total)

        r.h.server.enqueue(json(page(total = 0)))
        val empty = r.api.compositions(query = "nothing")
        assertTrue(empty.items.isEmpty()); assertEquals(0, empty.total)
    }

    // ---- HTTP errors ----

    @Test fun errorStatusesAreThrownWithStatusAndBodyAndNeverBecomeData() = runBlocking {
        val r = rig()
        val bodies = mapOf(
            401 to """{"detail":"Invalid or missing access token"}""",
            403 to """{"detail":"Anonymous users are not allowed"}""",
            422 to """{"detail":[{"type":"greater_than_equal","loc":["query","limit"],"msg":"Input should be greater than or equal to 1"}]}""",
            500 to """{"detail":"Internal server error"}""",
            503 to """{"detail":"Catalog database unavailable"}"""
        )
        bodies.forEach { (code, body) ->
            r.h.server.enqueue(json(body, code))
            try {
                r.api.compositions(limit = 0)
                fail("status $code returned data")
            } catch (e: HttpException) {
                assertEquals(code, e.code())
                assertEquals(body, e.response()!!.errorBody()!!.string())
            }
        }
        assertEquals(bodies.size, r.h.server.requestCount)
    }

    // ---- Stability on the real endpoints ----

    @Test fun cancellingASearchPropagatesCancellation() = runBlocking {
        val r = rig()
        r.h.server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val call = async(start = CoroutineStart.UNDISPATCHED) { r.api.compositions(query = "slow") }
        assertNotNull(r.h.server.takeRequest(5, TimeUnit.SECONDS))
        call.cancel()
        var cancelled = false
        try { call.await() } catch (_: CancellationException) { cancelled = true }
        assertTrue(cancelled)
    }

    @Test fun redirectOnTheRealEndpointIsNotFollowedAndLeaksNoToken() = runBlocking {
        val r = rig(); val other = rig()
        r.h.server.enqueue(MockResponse().setResponseCode(307)
            .setHeader("Location", other.h.config.baseUrl.resolve("api/v1/compositions").toString()))
        try { r.api.compositions(); fail() } catch (e: HttpException) { assertEquals(307, e.code()) }
        assertEquals(0, other.h.server.requestCount)
    }
}
