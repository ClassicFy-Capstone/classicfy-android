package com.classicfy.app.data.remote

import com.classicfy.app.data.remote.api.ClassicFyApi
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.data.repository.CatalogRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

/** Android 6단계 STEP 3-A: `GET /api/v1/compositions/{id}/recommendations` against MockWebServer. */
class RecommendationContractTest {
    private class Rig(val h: TestHarness) {
        val api: ClassicFyApi = RetrofitFactory.create(h.config, h.client).create(ClassicFyApi::class.java)
        val repository = CatalogRepository(api)
    }

    private val rigs = mutableListOf<Rig>()
    private fun rig() = Rig(harness(token = FAKE_TOKEN, basePath = "/")).also { rigs += it }

    @After fun tearDown() = rigs.forEach { it.h.shutdown() }

    private fun item(id: String, rank: Int?, score: String?) =
        """{"performanceID":"$id","artistID":"artist_1","artistName":"Artist","albumName":null,""" +
            """"eraGroup":"baroque","youtubeVideoID":"video_a","clipStartSeconds":10.0,"clipEndSeconds":40.0,""" +
            """"fullDurationSeconds":300.0,"rank":${rank ?: "null"},"similarityScore":${score ?: "null"}}"""

    private fun response(status: String, reason: String?, items: List<String>, ranked: Int,
                         id: String = "composition_1", freshness: String = "unknown", total: Int = items.size) =
        """{"compositionID":"$id","eraGroup":"baroque","personalizationStatus":"$status",""" +
            """"unavailableReason":${reason?.let { "\"$it\"" } ?: "null"},"embeddingFreshness":"$freshness",""" +
            """"total":$total,"rankedCount":$ranked,"items":[${items.joinToString(",")}]}"""

    private val personalized = response("personalized", null, listOf(
        item("performance_2", 1, "0.912345"), item("performance_1", 2, "-0.1"), item("performance_3", null, null)), 2)

    @Test fun personalizedResponseIsAnAuthenticatedGetAndKeepsServerOrder() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json(personalized))
        val result = r.repository.compositionRecommendations("composition_1") as ApiResult.Success
        val req = r.h.server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("GET", req.method)
        assertEquals("/api/v1/compositions/composition_1/recommendations", req.path)
        assertEquals("Bearer $FAKE_TOKEN", req.getHeader("Authorization"))
        val data = result.data
        assertEquals("personalized", data.personalizationStatus)
        assertNull(data.unavailableReason)
        assertEquals(EraGroupDto.BAROQUE, data.eraGroup)
        assertEquals(listOf("performance_2", "performance_1", "performance_3"), data.items.map { it.performanceID })
        assertEquals(listOf(1, 2, null), data.items.map { it.rank })
        assertEquals(-0.1, data.items[1].similarityScore!!, 0.0)
    }

    @Test fun unavailableIsANormalResponseWithTheWholeList() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json(response("unavailable", "no_taste_input",
            listOf(item("performance_1", null, null), item("performance_2", null, null)), 0)))
        val data = (r.repository.compositionRecommendations("composition_1") as ApiResult.Success).data
        assertEquals("no_taste_input", data.unavailableReason)
        assertEquals(2, data.items.size)
    }

    @Test fun contractViolationsAreRejected() = runBlocking {
        val bad = listOf(
            // other work
            response("personalized", null, listOf(item("performance_1", 1, "0.5")), 1, id = "composition_9"),
            // counts do not match
            response("personalized", null, listOf(item("performance_1", 1, "0.5")), 1, total = 2),
            response("personalized", null, listOf(item("performance_1", 1, "0.5")), 0),
            // ranks not 1..n in order, or unranked before ranked
            response("personalized", null, listOf(item("performance_1", 2, "0.5")), 1),
            response("personalized", null, listOf(item("performance_1", null, null), item("performance_2", 1, "0.5")), 1),
            // rank and score must come together
            response("personalized", null, listOf(item("performance_1", 1, null)), 1),
            // status and reason must agree
            response("personalized", "not_computed", listOf(item("performance_1", 1, "0.5")), 1),
            response("unavailable", null, listOf(item("performance_1", null, null)), 0),
            response("unavailable", "no_taste_input", listOf(item("performance_1", 1, "0.5")), 1),
            response("personalized", null, listOf(item("performance_1", null, null)), 0),
            // unknown values and duplicates
            response("unavailable", "something_new", listOf(item("performance_1", null, null)), 0),
            response("maybe", null, listOf(item("performance_1", 1, "0.5")), 1),
            response("personalized", null, listOf(item("performance_1", 1, "0.5")), 1, freshness = "stale"),
            response("personalized", null, listOf(item("performance_1", 1, "0.5"), item("performance_1", 2, "0.4")), 2),
            response("personalized", null, listOf(item("performance_1", 1, "1.5")), 1)
        )
        bad.forEach { body ->
            val r = rig()
            r.h.server.enqueue(json(body))
            assertSame(body, ApiError.ResponseContract,
                (r.repository.compositionRecommendations("composition_1") as ApiResult.Failure).error)
        }
    }

    @Test fun httpErrorsStayErrorsAndAreNotTurnedIntoRecommendations() = runBlocking {
        val r = rig()
        r.h.server.enqueue(json("""{"detail":"Composition not found"}""", 404))
        assertTrue((r.repository.compositionRecommendations("composition_1") as ApiResult.Failure).error is ApiError.NotFound)
        r.h.server.enqueue(json("""{"detail":"Catalog database unavailable"}""", 503))
        assertTrue((r.repository.compositionRecommendations("composition_1") as ApiResult.Failure).error
            is ApiError.ServiceUnavailable)
    }
}
