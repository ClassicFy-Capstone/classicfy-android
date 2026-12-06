package com.classicfy.app.data.repository

import com.classicfy.app.data.auth.AuthErrorKind
import com.classicfy.app.data.auth.AuthResult
import com.classicfy.app.data.auth.AuthSession
import com.classicfy.app.data.auth.AuthSessionCoordinator
import com.classicfy.app.data.auth.AuthState
import com.classicfy.app.data.auth.FakeAuthGateway
import com.classicfy.app.data.auth.FakeSessionStore
import com.classicfy.app.data.auth.TEST_EMAIL_A
import com.classicfy.app.data.auth.TEST_EMAIL_B
import com.classicfy.app.data.auth.TEST_PASSWORD
import com.classicfy.app.data.auth.TestClock
import com.classicfy.app.data.auth.USER_A
import com.classicfy.app.data.auth.USER_B
import com.classicfy.app.data.auth.testSession
import com.classicfy.app.data.profile.ProfileState
import com.classicfy.app.data.profile.UserProfileCoordinator
import com.classicfy.app.data.remote.ApiConfig
import com.classicfy.app.data.remote.HttpClientFactory
import com.classicfy.app.data.remote.RetrofitFactory
import com.classicfy.app.data.remote.api.ClassicFyApi
import com.classicfy.app.data.remote.auth.SessionBinding
import com.classicfy.app.data.remote.json
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

/**
 * STEP 5: profile API contract, per-request session binding, refresh / 401 policy and the profile
 * state, through the real HttpClientFactory + AuthInterceptor + Retrofit against MockWebServer,
 * with the session coordinator over fake auth and storage.
 */
class UserProfileFlowTest {
    private val clock = TestClock()
    private val gateway = FakeAuthGateway()
    private val store = FakeSessionStore()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val auth = AuthSessionCoordinator(gateway, store, scope, Dispatchers.IO, clock::now)
    private val expiry = clock.now() / 1000 + 3600

    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpClient
    private lateinit var api: ClassicFyApi
    private lateinit var users: UserRepository
    private lateinit var profile: UserProfileCoordinator

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        val config = ApiConfig.createForLoopbackTest(server.url("/"))
        client = HttpClientFactory.create(config, auth)
        api = RetrofitFactory.create(config, client).create(ClassicFyApi::class.java)
        users = UserRepository(api, auth)
        profile = UserProfileCoordinator(auth, users, scope)
    }

    @After fun tearDown() {
        scope.cancel()
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
        server.shutdown()
    }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(10_000) { block() } }

    private fun session(user: String, n: Int, expiresAt: Long = expiry): AuthSession {
        val tag = if (user == USER_A) "A" else "B"
        return testSession(user, if (user == USER_A) TEST_EMAIL_A else TEST_EMAIL_B,
            "fake-access-$tag$n", "fake-refresh-$tag$n", expiresAt)
    }

    private suspend fun signIn(s: AuthSession) {
        gateway.signInResult = { AuthResult.Success(s) }
        assertTrue(auth.signIn(s.user.email!!, TEST_PASSWORD) is AuthResult.Success)
    }

    private fun profileJson(
        id: String = USER_A, nickname: String? = null, coldStart: String = "[0,0,0]",
        eraKeyword: String = "null"
    ) = """{"userID":"$id","nickname":${nickname?.let { "\"$it\"" } ?: "null"},""" +
        """"isEraColdStart":$coldStart,"eraKeyword":$eraKeyword}"""

    private fun take(): RecordedRequest = server.takeRequest(5, TimeUnit.SECONDS)!!
    private fun error(r: ApiResult<*>) = (r as ApiResult.Failure).error

    // ---------------------------------------------------------------- API contract

    @Test fun initializeIsABodylessPostWithTheBearerAndKeepsFieldsAsReceived() = test {
        signIn(session(USER_A, 1))
        server.enqueue(json(profileJson(eraKeyword = """[[null],["baroque"],["romantic"]]""")))
        val p = (users.initialize() as ApiResult.Success).data
        val req = take()
        assertEquals("POST", req.method)
        assertEquals("/api/v1/users/me/initialize", req.path)
        assertEquals(0L, req.bodySize)
        assertEquals("Bearer fake-access-A1", req.getHeader("Authorization"))
        assertEquals(USER_A, p.userID)
        assertNull("a null nickname stays null", p.nickname)
        assertEquals(listOf(0, 0, 0), p.isEraColdStart)
        assertEquals(listOf(listOf(null), listOf("baroque"), listOf("romantic")), p.eraKeyword)
    }

    @Test fun getIsABodylessGetWithTheBearer() = test {
        signIn(session(USER_A, 1))
        server.enqueue(json(profileJson(nickname = "Classic Lover", coldStart = "[1,0,1]")))
        val p = (users.get() as ApiResult.Success).data
        val req = take()
        assertEquals("GET", req.method)
        assertEquals("/api/v1/users/me", req.path)
        assertEquals(0L, req.bodySize)
        assertEquals("Bearer fake-access-A1", req.getHeader("Authorization"))
        assertEquals("Classic Lover", p.nickname)
        assertEquals(listOf(1, 0, 1), p.isEraColdStart)
        assertNull(p.eraKeyword)
    }

    @Test fun patchSendsOnlyTheTrimmedNickname() = test {
        signIn(session(USER_A, 1))
        server.enqueue(json(profileJson(nickname = "클래식 🎻")))
        val p = (users.updateNickname("  클래식 🎻  ") as ApiResult.Success).data
        val req = take()
        assertEquals("PATCH", req.method)
        assertEquals("/api/v1/users/me", req.path)
        assertEquals("Bearer fake-access-A1", req.getHeader("Authorization"))
        assertEquals("""{"nickname":"클래식 🎻"}""", req.body.readUtf8())
        assertEquals("클래식 🎻", p.nickname)
    }

    @Test fun nicknameRulesFollowTheBackend() {
        assertEquals("a", UserRepository.normalizeNickname("  a \n"))
        assertNull(UserRepository.normalizeNickname(""))
        assertNull(UserRepository.normalizeNickname("   "))
        assertNull(UserRepository.normalizeNickname("A\u0000B"))
        assertEquals(30, UserRepository.normalizeNickname("가".repeat(30))!!.length)
        assertNull(UserRepository.normalizeNickname("가".repeat(31)))
        // Code points, not UTF-16 units: 30 emoji are 60 chars and still allowed.
        assertEquals(60, UserRepository.normalizeNickname("🎻".repeat(30))!!.length)
        assertNull(UserRepository.normalizeNickname("🎻".repeat(31)))
    }

    @Test fun invalidNicknameIsNotSent() = test {
        signIn(session(USER_A, 1))
        for (bad in listOf("", "   ", "A\u0000B", "x".repeat(31))) {
            assertEquals(ApiError.Validation(null), error(users.updateNickname(bad)))
        }
        assertEquals(0, server.requestCount)
    }

    @Test fun profilesThatBreakTheContractAreRejected() = test {
        signIn(session(USER_A, 1))
        val bad = listOf(
            profileJson(id = "not-a-uuid"),
            profileJson(id = USER_B), // someone else's profile
            profileJson(coldStart = "[0,0]"),
            profileJson(coldStart = "[0,0,0,0]"),
            profileJson(coldStart = "[0,2,0]"),
            """{"userID":"$USER_A","isEraColdStart":[0,0,0],"eraKeyword":null}""" // nickname key missing
        )
        for (body in bad) {
            server.enqueue(json(body))
            assertSame(body, ApiError.ResponseContract, error(users.get()))
        }
    }

    // ---------------------------------------------------------------- auth and isolation

    @Test fun blockedBeforeSignInAndAfterSignOut() = test {
        assertSame(ApiError.AuthenticationRequired, error(users.initialize()))
        signIn(session(USER_A, 1))
        auth.signOut()
        assertSame(ApiError.AuthenticationRequired, error(users.get()))
        assertSame(ApiError.AuthenticationRequired, error(users.updateNickname("ok")))
        assertEquals(0, server.requestCount)
    }

    @Test fun tokenNearExpiryIsRefreshedBeforeTheCall() = test {
        signIn(session(USER_A, 1))
        clock.advanceMillis(3600_000 - 10_000) // inside the 30 s margin
        gateway.refreshResult = { AuthResult.Success(session(USER_A, 2, clock.now() / 1000 + 3600)) }
        server.enqueue(json(profileJson()))
        assertTrue(users.get() is ApiResult.Success)
        assertEquals(1, gateway.refreshCalls.get())
        assertEquals("Bearer fake-access-A2", take().getHeader("Authorization"))
    }

    @Test fun failedRefreshStopsTheCallSafely() = test {
        signIn(session(USER_A, 1))
        clock.advanceMillis(3600_000 - 10_000)
        gateway.refreshResult = { AuthResult.Failure(AuthErrorKind.NETWORK) }
        assertSame(ApiError.AuthenticationRequired, error(users.get()))
        assertEquals(0, server.requestCount)
        assertTrue("a transient refresh failure keeps the stored session", store.stored != null)
    }

    @Test fun lateAnswerForUserAIsNotAppliedAfterSwitchingToUserB() = test {
        signIn(session(USER_A, 1))
        server.enqueue(json(profileJson()).setBodyDelay(500, TimeUnit.MILLISECONDS))
        val pending = scope.async { profile.initialize() }
        assertEquals("Bearer fake-access-A1", take().getHeader("Authorization"))
        signIn(session(USER_B, 1))
        assertSame(ApiError.AuthenticationRequired, error(pending.await()))
        assertNull(profile.currentProfile())
        assertSame(ProfileState.NotReady, profile.state.value)
    }

    @Test fun backend401BlocksThatTokenUntilAnExplicitRetryRefreshes() = test {
        signIn(session(USER_A, 1))
        server.enqueue(json("""{"detail":"Invalid or missing access token"}""", 401))
        assertTrue(error(users.get()) is ApiError.Unauthorized)
        assertEquals("not resent automatically", 1, server.requestCount)
        assertNull("the rejected token is not handed out again", auth.currentToken())
        assertTrue(auth.needsRefresh())
        assertTrue("no sign-out on a Backend 401", store.stored != null)
        assertEquals(AuthState.RecoveryRequired(retryable = true, reason = AuthErrorKind.REQUEST_REJECTED), auth.state.value)
        assertEquals(0, gateway.refreshCalls.get())

        gateway.refreshResult = { AuthResult.Success(session(USER_A, 2)) }
        server.enqueue(json(profileJson()))
        take()
        assertTrue(users.get() is ApiResult.Success)
        assertEquals("Bearer fake-access-A2", take().getHeader("Authorization"))
        assertEquals(1, gateway.refreshCalls.get())
        assertTrue(auth.state.value is AuthState.Authenticated)
    }

    @Test fun a401ForAnOldSessionOrAnAlreadyReplacedTokenChangesNothing() = test {
        signIn(session(USER_A, 1))
        val old = auth.bindCurrentSession()!!.apply { sentToken = "fake-access-A1" }
        gateway.refreshResult = { AuthResult.Success(session(USER_A, 2)) }
        assertEquals(AuthResult.Success(Unit), auth.refresh())
        assertFalse(auth.reportBackendRejected(old))
        assertEquals("fake-access-A2", auth.currentToken())

        signIn(session(USER_B, 1))
        val stale = SessionBinding(old.generation, USER_A).apply { sentToken = "fake-access-B1" }
        assertFalse(auth.reportBackendRejected(stale))
        assertEquals("fake-access-B1", auth.currentToken())
    }

    @Test fun forbiddenServerErrorsAndNetworkFailuresKeepTheSession() = test {
        signIn(session(USER_A, 1))
        val clearsBefore = store.clears.get()
        server.enqueue(json("""{"detail":"Anonymous users are not allowed"}""", 403))
        assertTrue(error(users.get()) is ApiError.Forbidden)
        server.enqueue(json("""{"detail":"Internal server error"}""", 500))
        assertTrue(error(users.get()) is ApiError.ServerError)
        server.enqueue(json("""{"detail":"Authentication service unavailable"}""", 503))
        assertTrue(error(users.get()) is ApiError.ServiceUnavailable)
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
        assertSame(ApiError.Network, error(users.get()))
        assertEquals("fake-access-A1", auth.currentToken())
        assertTrue(auth.state.value is AuthState.Authenticated)
        assertEquals(clearsBefore, store.clears.get())
        assertEquals(0, gateway.refreshCalls.get())
    }

    @Test fun catalogIsBoundToTheSessionAndHealthStaysPublic() = test {
        signIn(session(USER_A, 1))
        server.enqueue(json("""{"items":[],"total":0,"limit":20,"offset":0}"""))
        assertTrue(CatalogRepository(api, auth).compositions() is ApiResult.Success)
        assertEquals("Bearer fake-access-A1", take().getHeader("Authorization"))
        // Without a binding the coordinator's token is never used as a fallback.
        assertSame(ApiError.AuthenticationRequired, error(CatalogRepository(api).compositions()))
        server.enqueue(json("""{"status":"ok"}"""))
        assertTrue(HealthRepository(api).health() is ApiResult.Success)
        val health = take()
        assertEquals("/health", health.path)
        assertNull(health.getHeader("Authorization"))
        assertEquals(2, server.requestCount)
    }

    @Test fun lateCatalogAnswersForUserAAreDroppedAfterSwitchingToUserB() = test {
        signIn(session(USER_A, 1))
        val catalog = CatalogRepository(api, auth)
        server.enqueue(json("""{"compositionID":"composition_655","items":[],"total":0}""")
            .setBodyDelay(500, TimeUnit.MILLISECONDS))
        val pendingList = scope.async { catalog.compositionPerformances("composition_655") }
        assertEquals("Bearer fake-access-A1", take().getHeader("Authorization"))
        server.enqueue(json("""{"items":[],"total":0,"limit":20,"offset":0}""")
            .setBodyDelay(500, TimeUnit.MILLISECONDS))
        val pendingSearch = scope.async { catalog.compositions("Chopin", limit = 20, offset = 20) }
        assertEquals("/api/v1/compositions?q=Chopin&limit=20&offset=20", take().path)
        signIn(session(USER_B, 1))
        assertSame(ApiError.AuthenticationRequired, error(pendingList.await()))
        assertSame(ApiError.AuthenticationRequired, error(pendingSearch.await()))
        server.enqueue(json("""{"detail":"Performance not found"}""", 404))
        assertTrue(error(catalog.performance("performance_1")) is ApiError.NotFound)
        assertEquals("the next call uses user B", "Bearer fake-access-B1", take().getHeader("Authorization"))
    }

    @Test fun catalogCallsAfterSignOutSendNothing() = test {
        signIn(session(USER_A, 1))
        auth.signOut()
        val catalog = CatalogRepository(api, auth)
        assertSame(ApiError.AuthenticationRequired, error(catalog.composition("composition_655")))
        assertSame(ApiError.AuthenticationRequired, error(catalog.compositionPerformances("composition_655")))
        assertSame(ApiError.AuthenticationRequired, error(catalog.performance("performance_3104")))
        assertEquals(0, server.requestCount)
    }

    // ---------------------------------------------------------------- profile state

    @Test fun initializeMakesTheProfileReadyWithoutAnExtraGet() = test {
        signIn(session(USER_A, 1))
        assertSame(ProfileState.NotReady, profile.state.value)
        server.enqueue(json(profileJson()))
        assertTrue(profile.initialize() is ApiResult.Success)
        assertTrue(profile.state.value is ProfileState.Ready)
        assertTrue("signed in is not the same as profile ready", auth.state.value is AuthState.Authenticated)
        // A second initialize for the same session sends nothing.
        assertTrue(profile.initialize() is ApiResult.Success)
        assertEquals(1, server.requestCount)
        assertEquals("/api/v1/users/me/initialize", take().path)
    }

    @Test fun initializeFailureKeepsTheSessionAndCanBeRetried() = test {
        signIn(session(USER_A, 1))
        server.enqueue(json("""{"detail":"Catalog database unavailable"}""", 503))
        assertTrue(error(profile.initialize()) is ApiError.ServiceUnavailable)
        assertTrue(profile.state.value is ProfileState.Failed)
        assertEquals("fake-access-A1", auth.currentToken())
        server.enqueue(json(profileJson()))
        assertTrue(profile.initialize() is ApiResult.Success)
        assertTrue(profile.state.value is ProfileState.Ready)
    }

    @Test fun nicknameUpdateReplacesTheProfileAndAFailureKeepsTheOldOne() = test {
        signIn(session(USER_A, 1))
        server.enqueue(json(profileJson()))
        profile.initialize()
        server.enqueue(json(profileJson(nickname = "Bach Fan")))
        assertTrue(profile.updateNickname("Bach Fan") is ApiResult.Success)
        assertEquals("Bach Fan", profile.currentProfile()!!.nickname)

        server.enqueue(json("""{"detail":[{"type":"string_too_long","loc":["body","nickname"],"msg":"x"}]}""", 422))
        assertTrue(error(profile.updateNickname("Mozart")) is ApiError.Validation)
        assertEquals("Bach Fan", profile.currentProfile()!!.nickname)
        assertEquals("Bach Fan", (profile.state.value as ProfileState.Ready).profile.nickname)
    }

    @Test fun refreshReadsTheProfileAgainOnlyWhenReadyAndKeepsItOnFailure() = test {
        signIn(session(USER_A, 1))
        assertNull("nothing to refresh before the profile is ready", profile.refresh())
        assertEquals(0, server.requestCount)
        server.enqueue(json(profileJson()))
        profile.initialize()
        assertNull(profile.currentProfile()!!.eraKeyword) // not computed yet
        val keywords = """[["차분한",null,"또렷한"],[null,null,null],[null,"밀당하는",null]]"""
        server.enqueue(json(profileJson(eraKeyword = keywords)))
        assertTrue(profile.refresh() is ApiResult.Success)
        assertEquals(listOf("차분한", null, "또렷한"), profile.currentProfile()!!.eraKeyword!![0])
        take(); assertEquals("GET", take().method)
        server.enqueue(json("""{"detail":"Internal server error"}""", 500))
        assertTrue(profile.refresh() is ApiResult.Failure)
        assertEquals(listOf("차분한", null, "또렷한"), profile.currentProfile()!!.eraKeyword!![0])
        // Another account never sees A's keywords.
        signIn(session(USER_B, 1))
        assertNull(profile.currentProfile())
        assertNull(profile.refresh())
    }

    @Test fun signOutAndUserSwitchClearTheProfile() = test {
        signIn(session(USER_A, 1))
        server.enqueue(json(profileJson(nickname = "A")))
        profile.initialize()
        signIn(session(USER_B, 1))
        assertNull("never A's profile under B", profile.currentProfile())
        assertSame(ProfileState.NotReady, profile.state.first { it === ProfileState.NotReady })

        server.enqueue(json(profileJson(id = USER_B, nickname = "B")))
        assertEquals("B", (profile.initialize() as ApiResult.Success).data.nickname)
        assertEquals("Bearer fake-access-B1", server.let { take(); take() }.getHeader("Authorization"))
        auth.signOut()
        assertNull(profile.currentProfile())
        assertSame(ProfileState.NotReady, profile.state.first { it === ProfileState.NotReady })
    }
}
