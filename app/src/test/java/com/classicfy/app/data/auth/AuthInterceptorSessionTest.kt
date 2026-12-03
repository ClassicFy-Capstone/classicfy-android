package com.classicfy.app.data.auth

import com.classicfy.app.data.remote.ApiConfig
import com.classicfy.app.data.remote.HttpClientFactory
import com.classicfy.app.data.remote.ITEM_JSON
import com.classicfy.app.data.remote.RetrofitFactory
import com.classicfy.app.data.remote.TestApi
import com.classicfy.app.data.remote.auth.ForeignOriginException
import com.classicfy.app.data.remote.auth.MissingAccessTokenException
import com.classicfy.app.data.remote.auth.SessionBinding
import com.classicfy.app.data.remote.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

/**
 * The real Backend client (HttpClientFactory + AuthInterceptor + Retrofit) with the coordinator as
 * its AccessTokenProvider, against a local MockWebServer. Shows which token each request carries
 * through sign-in, refresh, user switch and sign-out. Protected calls are bound to the session
 * current when they start (STEP 5); an unbound protected call is never sent.
 */
class AuthInterceptorSessionTest {
    private val clock = TestClock()
    private val gateway = FakeAuthGateway()
    private val store = FakeSessionStore()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val coordinator = AuthSessionCoordinator(gateway, store, scope, Dispatchers.IO, clock::now)
    private val expiry = clock.now() / 1000 + 3600

    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpClient
    private lateinit var api: TestApi

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        val config = ApiConfig.createForLoopbackTest(server.url("/api/"))
        client = HttpClientFactory.create(config, coordinator)
        api = RetrofitFactory.create(config, client).create(TestApi::class.java)
    }

    @After fun tearDown() {
        scope.cancel()
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
        server.shutdown()
    }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(10_000) { block() } }

    private suspend fun signIn(session: AuthSession) {
        gateway.signInResult = { AuthResult.Success(session) }
        assertTrue(coordinator.signIn(session.user.email!!, TEST_PASSWORD) is AuthResult.Success)
    }

    private suspend fun authorizationOfNextProtectedCall(): String? {
        server.enqueue(json(ITEM_JSON))
        api.boundItem("x1", SessionBinding(coordinator.currentGeneration(), USER_A))
        return server.takeRequest(5, TimeUnit.SECONDS)!!.getHeader("Authorization")
    }

    private suspend fun assertProtectedCallIsBlocked(
        binding: SessionBinding? = SessionBinding(coordinator.currentGeneration(), USER_A)
    ) {
        val before = server.requestCount
        try {
            api.boundItem("x1", binding)
            fail("expected MissingAccessTokenException")
        } catch (_: MissingAccessTokenException) {
        }
        assertEquals("nothing may reach the server without a token", before, server.requestCount)
    }

    @Test fun protectedCallIsBlockedBeforeSignIn() = test {
        assertProtectedCallIsBlocked()
    }

    @Test fun signedInCallCarriesTheCurrentBearer() = test {
        signIn(testSession(USER_A, TEST_EMAIL_A, "fake-access-A1", "fake-refresh-A1", expiry))
        assertEquals("Bearer fake-access-A1", authorizationOfNextProtectedCall())
    }

    @Test fun refreshedTokenIsUsedForTheNextCall() = test {
        signIn(testSession(USER_A, TEST_EMAIL_A, "fake-access-A1", "fake-refresh-A1", expiry))
        gateway.refreshResult = { AuthResult.Success(testSession(USER_A, TEST_EMAIL_A, "fake-access-A2", "fake-refresh-A2", expiry)) }
        assertEquals(AuthResult.Success(Unit), coordinator.refresh())
        assertEquals("Bearer fake-access-A2", authorizationOfNextProtectedCall())
    }

    @Test fun expiredTokenIsNotSent() = test {
        signIn(testSession(USER_A, TEST_EMAIL_A, "fake-access-A1", "fake-refresh-A1", expiry))
        clock.advanceMillis(3600_000)
        assertProtectedCallIsBlocked()
    }

    @Test fun tokenInsideTheExpiryMarginIsNotSentUntilRefreshed() = test {
        signIn(testSession(USER_A, TEST_EMAIL_A, "fake-access-A1", "fake-refresh-A1", expiry))
        clock.advanceMillis(3600_000 - 31_000)
        assertEquals("Bearer fake-access-A1", authorizationOfNextProtectedCall())
        clock.advanceMillis(1_000) // exactly 30 s before expiry
        assertProtectedCallIsBlocked()
        assertTrue(coordinator.needsRefresh())
        gateway.refreshResult = { AuthResult.Success(testSession(USER_A, TEST_EMAIL_A, "fake-access-A2", "fake-refresh-A2", clock.now() / 1000 + 3600)) }
        assertEquals(AuthResult.Success(Unit), coordinator.refresh())
        assertEquals("Bearer fake-access-A2", authorizationOfNextProtectedCall())
    }

    @Test fun signOutBlocksTheNextCall() = test {
        signIn(testSession(USER_A, TEST_EMAIL_A, "fake-access-A1", "fake-refresh-A1", expiry))
        assertEquals("Bearer fake-access-A1", authorizationOfNextProtectedCall())
        coordinator.signOut()
        assertProtectedCallIsBlocked()
    }

    @Test fun afterUserSwitchOnlyTheNewUsersTokenIsSent() = test {
        signIn(testSession(USER_A, TEST_EMAIL_A, "fake-access-A1", "fake-refresh-A1", expiry))
        assertEquals("Bearer fake-access-A1", authorizationOfNextProtectedCall())
        signIn(testSession(USER_B, TEST_EMAIL_B, "fake-access-B1", "fake-refresh-B1", expiry))
        repeat(3) { assertEquals("Bearer fake-access-B1", authorizationOfNextProtectedCall()) }
    }

    @Test fun unboundProtectedCallIsNotSentEvenWithAUsableSession() = test {
        signIn(testSession(USER_A, TEST_EMAIL_A, "fake-access-A1", "fake-refresh-A1", expiry))
        assertProtectedCallIsBlocked(binding = null)
        val before = server.requestCount
        try {
            api.item("x1")
            fail("expected MissingAccessTokenException")
        } catch (_: MissingAccessTokenException) {
        }
        assertEquals(before, server.requestCount)
    }

    @Test fun requestBoundToUserANeverCarriesUserBsToken() = test {
        signIn(testSession(USER_A, TEST_EMAIL_A, "fake-access-A1", "fake-refresh-A1", expiry))
        val boundToA = SessionBinding(coordinator.currentGeneration(), USER_A)
        signIn(testSession(USER_B, TEST_EMAIL_B, "fake-access-B1", "fake-refresh-B1", expiry))
        assertProtectedCallIsBlocked(boundToA)
        // Same account signed in again is a new session too.
        val boundToB = SessionBinding(coordinator.currentGeneration(), USER_B)
        signIn(testSession(USER_B, TEST_EMAIL_B, "fake-access-B2", "fake-refresh-B2", expiry))
        assertProtectedCallIsBlocked(boundToB)
    }

    @Test fun publicCallsStillCarryNoAuthorizationWhenSignedIn() = test {
        signIn(testSession(USER_A, TEST_EMAIL_A, "fake-access-A1", "fake-refresh-A1", expiry))
        server.enqueue(json(ITEM_JSON))
        api.ping()
        assertNull(server.takeRequest(5, TimeUnit.SECONDS)!!.getHeader("Authorization"))
    }

    @Test fun manualAuthorizationOnPublicCallIsStillStripped() = test {
        signIn(testSession(USER_A, TEST_EMAIL_A, "fake-access-A1", "fake-refresh-A1", expiry))
        server.enqueue(json(ITEM_JSON))
        val request = Request.Builder().url(server.url("/api/public/ping"))
            .header("Authorization", "Bearer manual-fake").build()
        client.newCall(request).execute().close()
        assertNull(server.takeRequest(5, TimeUnit.SECONDS)!!.getHeader("Authorization"))
    }

    @Test fun foreignOriginIsStillRefusedWhileSignedIn() = test {
        signIn(testSession(USER_A, TEST_EMAIL_A, "fake-access-A1", "fake-refresh-A1", expiry))
        val other = MockWebServer().also { it.start() }
        try {
            val request = Request.Builder().url(other.url("/api/private/items/x1")).build()
            try {
                client.newCall(request).execute().close()
                fail("expected ForeignOriginException")
            } catch (_: ForeignOriginException) {
            }
            assertEquals(0, other.requestCount)
        } finally {
            other.shutdown()
        }
    }
}
