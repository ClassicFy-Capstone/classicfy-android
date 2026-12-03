package com.classicfy.app.data.repository

import com.classicfy.app.data.auth.AuthResult
import com.classicfy.app.data.auth.AuthSession
import com.classicfy.app.data.auth.AuthSessionCoordinator
import com.classicfy.app.data.auth.FakeAuthGateway
import com.classicfy.app.data.auth.FakeSessionStore
import com.classicfy.app.data.auth.TEST_EMAIL_A
import com.classicfy.app.data.auth.TEST_EMAIL_B
import com.classicfy.app.data.auth.TEST_PASSWORD
import com.classicfy.app.data.auth.TestClock
import com.classicfy.app.data.auth.USER_A
import com.classicfy.app.data.auth.USER_B
import com.classicfy.app.data.auth.testSession
import com.classicfy.app.data.remote.ApiConfig
import com.classicfy.app.data.remote.HttpClientFactory
import com.classicfy.app.data.remote.RetrofitFactory
import com.classicfy.app.data.remote.api.ClassicFyApi
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.json
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

/** Likes and Cold Start contracts through the real HTTP stack against MockWebServer. */
class TasteRepositoryTest {
    private val clock = TestClock()
    private val gateway = FakeAuthGateway()
    private val store = FakeSessionStore()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val auth = AuthSessionCoordinator(gateway, store, scope, Dispatchers.IO, clock::now)

    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpClient
    private lateinit var taste: TasteRepository

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        val config = ApiConfig.createForLoopbackTest(server.url("/"))
        client = HttpClientFactory.create(config, auth)
        taste = TasteRepository(RetrofitFactory.create(config, client).create(ClassicFyApi::class.java), auth)
    }

    @After fun tearDown() {
        scope.cancel()
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
        server.shutdown()
    }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(10_000) { block() } }
    private fun take(): RecordedRequest = server.takeRequest(5, TimeUnit.SECONDS)!!
    private fun error(r: ApiResult<*>) = (r as ApiResult.Failure).error

    private suspend fun signIn(user: String = USER_A) {
        val s: AuthSession = testSession(user, if (user == USER_A) TEST_EMAIL_A else TEST_EMAIL_B,
            "fake-access-$user", "fake-refresh-$user", clock.now() / 1000 + 3600)
        gateway.signInResult = { AuthResult.Success(s) }
        assertTrue(auth.signIn(s.user.email!!, TEST_PASSWORD) is AuthResult.Success)
    }

    private fun liked(id: String, era: String = "baroque", at: String = "2026-12-01T10:00:00.123456Z") =
        """{"performanceID":"$id","compositionID":"composition_1","compositionTitle":"T",""" +
            """"composerID":"composer_1","composerName":null,"artistID":"artist_1","artistName":"A",""" +
            """"eraGroup":"$era","createdAt":"$at"}"""

    private fun era(name: String, completed: Boolean = false, canStart: Boolean = true, a: String = "performance_1",
                    b: String = "performance_2") =
        """{"eraGroup":"$name","isCompleted":$completed,"canStart":$canStart,"hasEmbedding":$completed,""" +
            """"reason":${if (completed) "\"already_completed\"" else "null"},""" +
            """"question":{"compositionID":"composition_9","options":[{"label":"A","performanceID":"$a"},""" +
            """{"label":"B","performanceID":"$b"}]}}"""

    private fun status(vararg eras: String) = """{"eras":[${eras.joinToString(",")}]}"""
    private val threeEras = arrayOf(era("baroque", completed = true, canStart = false),
        era("classical_transition"), era("romantic_impressionist", canStart = false))

    @Test fun likeListMapsFieldsAndSendsBearer() = test {
        signIn()
        server.enqueue(json("""{"items":[${liked("performance_3", "romantic_impressionist")},${liked("performance_1")}],"total":2}"""))
        val list = (taste.likes() as ApiResult.Success).data
        val req = take()
        assertEquals("GET", req.method)
        assertEquals("/api/v1/users/me/likes", req.path)
        assertEquals("Bearer fake-access-$USER_A", req.getHeader("Authorization"))
        assertEquals(listOf("performance_3", "performance_1"), list.items.map { it.performanceID })
        assertEquals(EraGroupDto.ROMANTIC_IMPRESSIONIST, list.items[0].eraGroup)
        assertEquals(null, list.items[0].composerName)
        assertEquals(1796119200123L, TasteRepository.parseTimestampMillis(list.items[0].createdAt))
    }

    @Test fun likeListWithMismatchedTotalOrBadTimeIsAContractError() = test {
        signIn()
        server.enqueue(json("""{"items":[${liked("performance_1")}],"total":2}"""))
        assertSame(ApiError.ResponseContract, error(taste.likes()))
        server.enqueue(json("""{"items":[${liked("performance_1", at = "yesterday")}],"total":1}"""))
        assertSame(ApiError.ResponseContract, error(taste.likes()))
    }

    @Test fun putAndDeleteUseThePerformancePathAndReturnServerState() = test {
        signIn()
        server.enqueue(json("""{"performanceID":"performance_7","isLiked":true,"changed":true,"createdAt":"2026-12-01T10:00:00Z"}""", 201))
        val put = (taste.setLiked("performance_7", true) as ApiResult.Success).data
        val putReq = take()
        assertEquals("PUT", putReq.method)
        assertEquals("/api/v1/users/me/likes/performance_7", putReq.path)
        assertTrue(put.isLiked && put.changed)

        server.enqueue(json("""{"performanceID":"performance_7","isLiked":false,"changed":false,"createdAt":null}"""))
        val delete = (taste.setLiked("performance_7", false) as ApiResult.Success).data
        val deleteReq = take()
        assertEquals("DELETE", deleteReq.method)
        assertEquals("/api/v1/users/me/likes/performance_7", deleteReq.path)
        assertFalse(delete.isLiked || delete.changed)
    }

    @Test fun nonBackendIdIsNotSentAndMismatchedAnswerIsRejected() = test {
        signIn()
        assertTrue(error(taste.setLiked("bach_goldberg_0", true)) is ApiError.Validation)
        assertEquals(0, server.requestCount)
        server.enqueue(json("""{"performanceID":"performance_8","isLiked":true,"changed":true,"createdAt":"2026-12-01T10:00:00Z"}"""))
        assertSame(ApiError.ResponseContract, error(taste.setLiked("performance_7", true)))
    }

    @Test fun likeFailuresKeepTheirKind() = test {
        signIn()
        server.enqueue(json("""{"detail":"Performance not found"}""", 404))
        assertTrue(error(taste.setLiked("performance_7", true)) is ApiError.NotFound)
        server.enqueue(json("""{"detail":"Catalog database unavailable"}""", 503))
        assertTrue(error(taste.setLiked("performance_7", false)) is ApiError.ServiceUnavailable)
    }

    @Test fun coldStartStatusRequiresTheThreeErasInOrder() = test {
        signIn()
        server.enqueue(json(status(*threeEras)))
        val s = (taste.coldStartStatus() as ApiResult.Success).data
        assertEquals("/api/v1/users/me/cold-start", take().path)
        assertEquals(listOf(true, false, false), s.eras.map { it.isCompleted })
        assertEquals(listOf(false, true, false), s.eras.map { it.canStart })

        server.enqueue(json(status(threeEras[1], threeEras[0], threeEras[2])))
        assertSame(ApiError.ResponseContract, error(taste.coldStartStatus()))
        server.enqueue(json(status(threeEras[0], threeEras[1])))
        assertSame(ApiError.ResponseContract, error(taste.coldStartStatus()))
    }

    @Test fun submitPostsOnlyThePerformanceAndReadsChanged() = test {
        signIn()
        server.enqueue(json("""{"eraGroup":"classical_transition","isCompleted":true,"changed":true}""", 201))
        val created = (taste.submitColdStart(EraGroupDto.CLASSICAL_TRANSITION, "performance_5753")
            as ApiResult.Success).data
        val req = take()
        assertEquals("POST", req.method)
        assertEquals("/api/v1/users/me/cold-start/classical_transition/selection", req.path)
        assertEquals("""{"performanceID":"performance_5753"}""", req.body.readUtf8())
        assertTrue(created.changed)

        server.enqueue(json("""{"eraGroup":"classical_transition","isCompleted":true,"changed":false}"""))
        assertFalse((taste.submitColdStart(EraGroupDto.CLASSICAL_TRANSITION, "performance_5755")
            as ApiResult.Success).data.changed)
    }

    @Test fun submitConflictAndWrongEraAnswer() = test {
        signIn()
        server.enqueue(json("""{"detail":"personalization exists"}""", 409))
        assertTrue(error(taste.submitColdStart(EraGroupDto.BAROQUE, "performance_2075")) is ApiError.Conflict)
        server.enqueue(json("""{"eraGroup":"classical_transition","isCompleted":true,"changed":true}"""))
        assertSame(ApiError.ResponseContract, error(taste.submitColdStart(EraGroupDto.BAROQUE, "performance_2075")))
    }

    @Test fun answerForAnEarlierAccountIsDropped() = test {
        signIn(USER_A)
        server.enqueue(json(status(*threeEras)).setBodyDelay(500, TimeUnit.MILLISECONDS))
        val pending = scope.async { taste.coldStartStatus() }
        take()
        signIn(USER_B)
        assertSame(ApiError.AuthenticationRequired, error(pending.await()))
    }
}
