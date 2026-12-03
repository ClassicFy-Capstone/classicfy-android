package com.classicfy.app.data.remote

import com.classicfy.app.data.remote.api.ClassicFyApi
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.data.repository.CatalogRepository
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.TimeUnit

/** STEP 2 (stage 4): work detail, performances per work and performance detail against MockWebServer. */
class CatalogDetailContractTest {
    private class Rig(val h: TestHarness) {
        val api: ClassicFyApi = RetrofitFactory.create(h.config, h.client).create(ClassicFyApi::class.java)
        val repository = CatalogRepository(api)
    }

    private val rigs = mutableListOf<Rig>()
    private fun rig(token: String? = FAKE_TOKEN, basePath: String = "/") =
        Rig(harness(token = token, basePath = basePath)).also { rigs += it }

    @After fun tearDown() = rigs.forEach { it.h.shutdown() }

    private fun Rig.take() = h.server.takeRequest(5, TimeUnit.SECONDS)!!

    private val composition = """{"compositionID":"composition_655","title":"Suite bergamasque: III. Clair de lune",""" +
        """"composerID":"composer_3","composerName":"Claude Debussy","eraGroup":"romantic_impressionist","performanceCount":2}"""

    private fun summary(id: String, video: String? = "-w2XgZpMMwc", start: String = "14.8329", end: String = "43.4766") =
        """{"performanceID":"$id","artistID":"artist_1","artistName":"Emil Gilels","albumName":"Album",""" +
            """"eraGroup":"romantic_impressionist","youtubeVideoID":${video?.let { "\"$it\"" } ?: "null"},""" +
            """"clipStartSeconds":$start,"clipEndSeconds":$end,"fullDurationSeconds":301.5}"""

    private val detail = """{"performanceID":"performance_3104","artistID":"artist_1","artistName":"Emil Gilels",""" +
        """"albumName":"Album","eraGroup":"romantic_impressionist","youtubeVideoID":"-w2XgZpMMwc",""" +
        """"clipStartSeconds":14.8329,"clipEndSeconds":43.4766,"fullDurationSeconds":301.5,""" +
        """"sourcePerformanceID":"03104","compositionID":"composition_655",""" +
        """"compositionTitle":"Suite bergamasque: III. Clair de lune","composerID":"composer_3",""" +
        """"composerName":"Claude Debussy","relativeBinary":[-1,0,1],"relativeValue":[0.1,-0.25]}"""

    @Test fun compositionDetailIsAnAuthenticatedGetOnTheBackendPath() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json(composition))
        val result = r.api.composition("composition_655")
        val req = r.take()
        assertEquals("GET", req.method)
        assertEquals("/api/v1/compositions/composition_655", req.path)
        assertEquals("Bearer $FAKE_TOKEN", req.getHeader("Authorization"))
        assertEquals(0L, req.bodySize)
        assertEquals("composition_655", result.compositionID)
        assertEquals(EraGroupDto.ROMANTIC_IMPRESSIONIST, result.eraGroup)
    }

    @Test fun performancesPerWorkKeepServerOrderAndNullableFields() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json("""{"compositionID":"composition_655","items":[""" +
            summary("performance_3108") + "," + summary("performance_3104", video = null, start = "null", end = "null") +
            """],"total":2}"""))
        val list = r.api.compositionPerformances("composition_655")
        assertEquals("/api/v1/compositions/composition_655/performances", r.take().path)
        assertEquals(listOf("performance_3108", "performance_3104"), list.items.map { it.performanceID })
        assertEquals(2, list.total)
        assertNull(list.items[1].youtubeVideoID)
        assertNull(list.items[1].clipStartSeconds)
        assertEquals(14.8329, list.items[0].clipStartSeconds!!, 0.0)
    }

    @Test fun performanceDetailDecodesAllFieldsIncludingRelativeFeatures() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json(detail))
        val d = r.api.performance("performance_3104")
        assertEquals("/api/v1/performances/performance_3104", r.take().path)
        assertEquals("composition_655", d.compositionID)
        assertEquals("03104", d.sourcePerformanceID)
        assertEquals(listOf(-1, 0, 1), d.relativeBinary)
        assertEquals(listOf(0.1, -0.25), d.relativeValue)
    }

    @Test fun missingKeysAreRejectedEvenForNullableFields() = runBlocking {
        val r = rig()
        listOf("youtubeVideoID", "clipStartSeconds", "relativeBinary", "sourcePerformanceID", "compositionID")
            .forEach { key ->
                val broken = detail.replace(Regex(""""$key":(\[[^\]]*\]|"[^"]*"|[^,}]*),?"""), "")
                    .replace(",}", "}")
                r.h.server.enqueue(json(broken))
                try { r.api.performance("performance_3104"); fail("accepted a detail without $key") }
                catch (_: SerializationException) {}
            }
    }

    @Test fun pathIdsAreEncodedAsOneSegmentAndProxyPrefixIsKept() = runBlocking {
        val r = rig(basePath = "/proxy/")
        r.h.server.enqueue(json("""{"compositionID":"a/b?c","items":[],"total":0}"""))
        r.api.compositionPerformances("a/b?c")
        assertEquals("/proxy/api/v1/compositions/a%2Fb%3Fc/performances", r.take().path)
    }

    @Test fun repositoryMapsNotFoundValidationAndUnavailable() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json("""{"detail":"Composition not found"}""", 404))
        assertTrue((r.repository.composition("composition_999999") as ApiResult.Failure).error is ApiError.NotFound)
        r.h.server.enqueue(json("""{"detail":[{"type":"string_too_short","loc":["path","compositionID"],"msg":"x"}]}""", 422))
        assertTrue((r.repository.compositionPerformances("composition_1") as ApiResult.Failure).error is ApiError.Validation)
        r.h.server.enqueue(json("""{"detail":"Catalog database unavailable"}""", 503))
        assertTrue((r.repository.performance("performance_1") as ApiResult.Failure).error is ApiError.ServiceUnavailable)
        assertEquals("no automatic retry", 3, r.h.server.requestCount)
    }

    @Test fun repositoryReturnsDetailsUnchanged() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json(composition))
        r.h.server.enqueue(json("""{"compositionID":"composition_655","items":[${summary("performance_3104")}],"total":1}"""))
        r.h.server.enqueue(json(detail))
        assertEquals("Claude Debussy", (r.repository.composition("composition_655") as ApiResult.Success).data.composerName)
        assertEquals(1, (r.repository.compositionPerformances("composition_655") as ApiResult.Success).data.total)
        assertEquals("performance_3104", (r.repository.performance("performance_3104") as ApiResult.Success).data.performanceID)
    }

    @Test fun missingTokenSendsNothing() = runBlocking {
        val r = rig(token = null)
        assertSame(ApiError.AuthenticationRequired, (r.repository.composition("composition_655") as ApiResult.Failure).error)
        assertSame(ApiError.AuthenticationRequired, (r.repository.performance("performance_1") as ApiResult.Failure).error)
        assertEquals(0, r.h.server.requestCount)
    }
}
