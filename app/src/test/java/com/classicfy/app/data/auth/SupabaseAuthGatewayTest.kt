package com.classicfy.app.data.auth

import com.classicfy.app.data.remote.supabase.SupabaseClientFactory
import com.classicfy.app.data.remote.supabase.SupabaseConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.logging.LogLevel
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.milliseconds

/**
 * The real supabase-kt 3.2.2 Auth module behind [SupabaseAuthGateway], answered by a MockEngine.
 * Response shapes follow GoTrue's documented JSON; every value is made up.
 */
class SupabaseAuthGatewayTest {
    private val config = SupabaseConfig.require("https://abcdefghij.supabase.co", "sb_publishable_FAKEFAKEFAKEFAKE_1234567890")
    private val userId = "11111111-2222-4333-8444-555555555555"
    private val email = "listener@example.test"
    private val password = "fake-password-123"

    private fun userJson(confirmed: Boolean = true) = """
        {"id":"$userId","aud":"authenticated","role":"authenticated","email":"$email","phone":"",
         ${if (confirmed) "\"email_confirmed_at\":\"2026-12-01T10:05:00Z\"," else "\"confirmation_sent_at\":\"2026-12-01T10:00:00Z\","}
         "app_metadata":{"provider":"email","providers":["email"]},"user_metadata":{},"identities":[],
         "created_at":"2026-12-01T10:00:00Z","updated_at":"2026-12-01T10:00:00Z"}
    """.trimIndent()

    private fun sessionJson(access: String, refresh: String, user: String = userJson()) =
        """{"access_token":"$access","token_type":"bearer","expires_in":3600,"expires_at":1764586800,"refresh_token":"$refresh","user":$user}"""

    private fun errorJson(code: String?, status: Int) =
        if (code == null) """{"error":"invalid_grant","error_description":"fake description"}"""
        else """{"code":$status,"error_code":"$code","msg":"fake message"}"""

    /** A canned answer: status + body, or an exception thrown by the "network". */
    private class Answer(val status: Int = 200, val body: String = "{}", val failure: Throwable? = null, val hang: Boolean = false)

    private class Server(answers: List<Answer>) {
        private val queue = ArrayDeque(answers)
        val requests = CopyOnWriteArrayList<HttpRequestData>()
        val reachedHang = CompletableDeferred<Unit>()

        suspend fun MockRequestHandleScope.answer(request: HttpRequestData): HttpResponseData {
            requests += request
            val next = queue.removeFirstOrNull() ?: return respond("{}", HttpStatusCode.InternalServerError)
            next.failure?.let { throw it }
            if (next.hang) {
                reachedHang.complete(Unit)
                awaitCancellation()
            }
            return respond(next.body, HttpStatusCode.fromValue(next.status), headersOf(HttpHeaders.ContentType, "application/json"))
        }
    }

    private fun withGateway(
        vararg answers: Answer,
        timeout: kotlin.time.Duration = SupabaseClientFactory.DEFAULT_REQUEST_TIMEOUT,
        block: suspend (SupabaseAuthGateway, SupabaseClient, Server) -> Unit
    ) {
        val server = Server(answers.toList())
        val engine = MockEngine { request -> with(server) { answer(request) } }
        val client = SupabaseClientFactory.create(config, engine = engine, requestTimeout = timeout)
        try {
            runBlocking { withTimeout(10_000) { block(SupabaseAuthGateway(client), client, server) } }
        } finally {
            runBlocking { client.close() }
        }
    }

    private fun bodyOf(request: HttpRequestData) =
        Json.parseToJsonElement((request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()).jsonObject

    private fun assertSdkHoldsNoSession(client: SupabaseClient) {
        assertNull(client.auth.currentSessionOrNull())
        assertTrue(client.auth.sessionStatus.value is SessionStatus.NotAuthenticated)
        assertFalse(client.auth.isAutoRefreshRunning)
    }

    // ------------------------------------------------------------ sign-up

    @Test fun signUpWithoutSessionAsksForConfirmation() = withGateway(Answer(body = userJson(confirmed = false))) { gw, client, server ->
        assertEquals(AuthResult.Success(SignUpOutcome.ConfirmationRequired), gw.signUp(email, password))
        assertSdkHoldsNoSession(client)
        val request = server.requests.single()
        assertEquals("/auth/v1/signup", request.url.encodedPath)
        assertEquals(config.publishableKey, request.headers["apikey"])
    }

    @Test fun signUpWithSessionSignsIn() = withGateway(Answer(body = sessionJson("fake-access-1", "fake-refresh-1"))) { gw, client, _ ->
        val outcome = (gw.signUp(email, password) as AuthResult.Success).value as SignUpOutcome.SignedIn
        assertEquals("fake-access-1", outcome.session.accessToken)
        assertEquals("fake-refresh-1", outcome.session.refreshToken)
        assertEquals(userId, outcome.session.user.id)
        assertEquals(email, outcome.session.user.email)
        assertSdkHoldsNoSession(client)
    }

    @Test fun signUpWithUndecodableSessionIsUnexpectedNotConfirmation() = withGateway(
        // Tokens present, so the SDK tries to import a session, but refresh_token is missing and
        // signUpWith swallows the failure and returns null.
        Answer(body = """{"access_token":"fake-access-1","token_type":"bearer","expires_in":3600,"user":${userJson()}}""")
    ) { gw, client, _ ->
        assertEquals(AuthResult.Failure(AuthErrorKind.UNEXPECTED_RESPONSE), gw.signUp(email, password))
        assertSdkHoldsNoSession(client)
    }

    @Test fun signUpErrorsAreCategorised() = withGateway(
        Answer(422, """{"code":422,"error_code":"weak_password","msg":"fake","weak_password":{"reasons":["length"]}}"""),
        Answer(422, errorJson("email_exists", 422)),
        Answer(429, errorJson("over_email_send_rate_limit", 429)),
        Answer(429, """{"message":"fake"}"""),
        Answer(500, """{"message":"fake"}""")
    ) { gw, _, _ ->
        assertEquals(AuthResult.Failure(AuthErrorKind.WEAK_PASSWORD), gw.signUp(email, password))
        // Reported as a plain rejection; the app does not tell anyone the address exists.
        assertEquals(AuthResult.Failure(AuthErrorKind.REQUEST_REJECTED), gw.signUp(email, password))
        assertEquals(AuthResult.Failure(AuthErrorKind.RATE_LIMITED), gw.signUp(email, password))
        assertEquals(AuthResult.Failure(AuthErrorKind.RATE_LIMITED), gw.signUp(email, password))
        assertEquals(AuthResult.Failure(AuthErrorKind.SERVER), gw.signUp(email, password))
    }

    // ------------------------------------------------------------ sign-in

    @Test fun signInReturnsTheSessionAndLeavesTheSdkEmpty() = withGateway(Answer(body = sessionJson("fake-access-1", "fake-refresh-1"))) { gw, client, server ->
        val session = (gw.signIn(email, password) as AuthResult.Success).value
        assertEquals("fake-access-1", session.accessToken)
        assertEquals(userId, session.user.id)
        assertTrue(session.expiresAtEpochSeconds > 0)
        assertSdkHoldsNoSession(client)
        val request = server.requests.single()
        assertEquals("password", request.url.parameters["grant_type"])
        assertEquals(email, bodyOf(request)["email"]?.jsonPrimitive?.content)
    }

    @Test fun signInErrorsAreCategorised() = withGateway(
        Answer(400, errorJson("invalid_credentials", 400)),
        Answer(400, errorJson("email_not_confirmed", 400)),
        Answer(400, errorJson(null, 400)),
        Answer(429, errorJson("over_request_rate_limit", 429)),
        Answer(503, "<html>maintenance</html>")
    ) { gw, client, _ ->
        assertEquals(AuthResult.Failure(AuthErrorKind.INVALID_CREDENTIALS), gw.signIn(email, password))
        assertEquals(AuthResult.Failure(AuthErrorKind.EMAIL_CONFIRMATION_REQUIRED), gw.signIn(email, password))
        assertEquals(AuthResult.Failure(AuthErrorKind.REQUEST_REJECTED), gw.signIn(email, password))
        assertEquals(AuthResult.Failure(AuthErrorKind.RATE_LIMITED), gw.signIn(email, password))
        // An HTML error page breaks the SDK's error parser before the status is looked at, so it
        // can only be reported as an unexpected response (not SERVER); it is still not a crash.
        assertEquals(AuthResult.Failure(AuthErrorKind.UNEXPECTED_RESPONSE), gw.signIn(email, password))
        assertSdkHoldsNoSession(client)
    }

    @Test fun malformedSuccessResponsesAreUnexpected() = withGateway(
        Answer(body = "not json at all"),
        Answer(body = "{}"),
        Answer(body = sessionJson("fake access with spaces", "fake-refresh-1")),
        Answer(body = """{"access_token":"fake-access-1","token_type":"bearer","expires_in":3600,"refresh_token":"fake-refresh-1"}""")
    ) { gw, client, _ ->
        repeat(4) { assertEquals("answer $it", AuthResult.Failure(AuthErrorKind.UNEXPECTED_RESPONSE), gw.signIn(email, password)) }
        assertSdkHoldsNoSession(client)
    }

    @Test fun networkFailureIsNetwork() = withGateway(Answer(failure = IOException("connection reset"))) { gw, client, _ ->
        assertEquals(AuthResult.Failure(AuthErrorKind.NETWORK), gw.signIn(email, password))
        assertSdkHoldsNoSession(client)
    }

    @Test fun slowServerIsTimeout() = withGateway(Answer(hang = true), timeout = 200.milliseconds) { gw, _, _ ->
        assertEquals(AuthResult.Failure(AuthErrorKind.TIMEOUT), gw.signIn(email, password))
    }

    @Test fun cancellationIsRethrownNotMappedToAFailure() = withGateway(Answer(hang = true)) { gw, client, server ->
        var result: AuthResult<AuthSession>? = null
        kotlinx.coroutines.coroutineScope {
            val call = async(start = CoroutineStart.UNDISPATCHED) { result = gw.signIn(email, password) }
            server.reachedHang.await()
            call.cancel()
            call.join()
            assertTrue(call.isCancelled)
        }
        assertNull(result)
        assertSdkHoldsNoSession(client)
    }

    // ------------------------------------------------------------ refresh

    @Test fun refreshRotatesBothTokensWithoutAuthorizationHeader() = withGateway(Answer(body = sessionJson("fake-access-2", "fake-refresh-2"))) { gw, client, server ->
        val session = (gw.refresh("fake-refresh-1") as AuthResult.Success).value
        assertEquals("fake-access-2", session.accessToken)
        assertEquals("fake-refresh-2", session.refreshToken)
        val request = server.requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("refresh_token", request.url.parameters["grant_type"])
        assertEquals("fake-refresh-1", bodyOf(request)["refresh_token"]?.jsonPrimitive?.content)
        assertNull(request.headers[HttpHeaders.Authorization])
        assertSdkHoldsNoSession(client)
    }

    @Test fun onlyDocumentedSessionEndingCodesAreDefiniteRejections() = withGateway(
        Answer(400, errorJson("refresh_token_already_used", 400)),
        Answer(400, errorJson("refresh_token_not_found", 400)),
        Answer(403, errorJson("session_not_found", 403)),
        Answer(403, errorJson("session_expired", 403)),
        Answer(404, errorJson("user_not_found", 404))
    ) { gw, client, _ ->
        repeat(5) { assertEquals("answer $it", AuthResult.Failure(AuthErrorKind.SESSION_REJECTED), gw.refresh("fake-refresh-1")) }
        assertSdkHoldsNoSession(client)
    }

    @Test fun unexplainedRefreshRejectionsAreNotDefinite() = withGateway(
        // Before R02 the bare 400/401/403 cases counted as SESSION_REJECTED and deleted the session.
        Answer(400, errorJson(null, 400)),
        Answer(401, """{"message":"fake"}"""),
        Answer(403, """{"message":"fake"}"""),
        Answer(400, errorJson("some_future_code", 400)),
        Answer(403, errorJson("user_banned", 403)),
        Answer(401, errorJson("bad_jwt", 401)),
        Answer(400, errorJson("invalid_credentials", 400)),
        Answer(400, errorJson("validation_failed", 400))
    ) { gw, client, _ ->
        repeat(8) { assertEquals("answer $it", AuthResult.Failure(AuthErrorKind.REQUEST_REJECTED), gw.refresh("fake-refresh-1")) }
        assertSdkHoldsNoSession(client)
    }

    @Test fun refreshOutagesAndOddResponsesAreTransientOrUnexpected() = withGateway(
        Answer(500, """{"message":"fake"}"""),
        Answer(502, errorJson("unexpected_failure", 502)),
        Answer(429, errorJson("over_request_rate_limit", 429)),
        Answer(429, """{"message":"fake"}"""),
        Answer(failure = IOException("unreachable")),
        Answer(503, "<html>maintenance</html>"),
        Answer(400, "[1,2,3]"),
        Answer(200, "not json")
    ) { gw, client, _ ->
        assertEquals(AuthResult.Failure(AuthErrorKind.SERVER), gw.refresh("fake-refresh-1"))
        assertEquals(AuthResult.Failure(AuthErrorKind.SERVER), gw.refresh("fake-refresh-1"))
        assertEquals(AuthResult.Failure(AuthErrorKind.RATE_LIMITED), gw.refresh("fake-refresh-1"))
        assertEquals(AuthResult.Failure(AuthErrorKind.RATE_LIMITED), gw.refresh("fake-refresh-1"))
        assertEquals(AuthResult.Failure(AuthErrorKind.NETWORK), gw.refresh("fake-refresh-1"))
        // Error bodies that are not JSON objects break the SDK's parser (bare IllegalArgumentException).
        assertEquals(AuthResult.Failure(AuthErrorKind.UNEXPECTED_RESPONSE), gw.refresh("fake-refresh-1"))
        assertEquals(AuthResult.Failure(AuthErrorKind.UNEXPECTED_RESPONSE), gw.refresh("fake-refresh-1"))
        assertEquals(AuthResult.Failure(AuthErrorKind.UNEXPECTED_RESPONSE), gw.refresh("fake-refresh-1"))
        assertSdkHoldsNoSession(client)
    }

    @Test fun fetchUserReadsTheUserOrReportsRejection() = withGateway(
        Answer(body = userJson()),
        Answer(403, errorJson("session_not_found", 403)),
        // bad_jwt concerns the access token, not the session: refreshing may still work.
        Answer(401, errorJson("bad_jwt", 401))
    ) { gw, _, server ->
        assertEquals(AuthResult.Success(AuthUser(userId, email)), gw.fetchUser("fake-access-1"))
        assertEquals("Bearer fake-access-1", server.requests[0].headers[HttpHeaders.Authorization])
        assertEquals(AuthResult.Failure(AuthErrorKind.SESSION_REJECTED), gw.fetchUser("fake-access-1"))
        assertEquals(AuthResult.Failure(AuthErrorKind.REQUEST_REJECTED), gw.fetchUser("fake-access-1"))
    }

    // ------------------------------------------------------------ sign-out

    private val session = AuthSession(AuthUser(userId, email), "fake-access-1", "fake-refresh-1", 4_000_000_000L)

    @Test fun signOutRevokesLocallyScopedWithTheSessionToken() = withGateway(Answer(204, "")) { gw, client, server ->
        assertEquals(AuthResult.Success(Unit), gw.signOut(session))
        val request = server.requests.single()
        assertEquals("/auth/v1/logout", request.url.encodedPath)
        assertEquals("local", request.url.parameters["scope"])
        assertEquals("Bearer fake-access-1", request.headers[HttpHeaders.Authorization])
        assertSdkHoldsNoSession(client)
    }

    @Test fun signOutOfAnAlreadyInvalidSessionSucceeds() = withGateway(Answer(401, errorJson("bad_jwt", 401))) { gw, client, _ ->
        assertEquals(AuthResult.Success(Unit), gw.signOut(session))
        assertSdkHoldsNoSession(client)
    }

    @Test fun signOutNetworkFailureStillClearsTheSdk() = withGateway(Answer(failure = IOException("offline"))) { gw, client, _ ->
        // The SDK itself would keep the session here; the gateway clears it regardless.
        assertEquals(AuthResult.Failure(AuthErrorKind.NETWORK), gw.signOut(session))
        assertSdkHoldsNoSession(client)
    }

    @Test fun signOutIgnoredStatusesLookLikeSuccessToTheApp() = withGateway(
        Answer(403, """{"message":"fake"}"""),
        Answer(404, errorJson("session_not_found", 404))
    ) { gw, client, server ->
        // supabase-kt 3.2.2 swallows 401/403/404 on logout, so these are indistinguishable from a
        // real revocation. The coordinator reports them as REQUEST_COMPLETED_UNVERIFIED.
        assertEquals(AuthResult.Success(Unit), gw.signOut(session))
        assertEquals(AuthResult.Success(Unit), gw.signOut(session))
        assertEquals(2, server.requests.size)
        assertSdkHoldsNoSession(client)
    }

    @Test fun signOutServerErrorIsReportedAndClearSessionMakesNoRequest() = withGateway(
        Answer(500, """{"message":"fake"}""")
    ) { gw, client, server ->
        assertEquals(AuthResult.Failure(AuthErrorKind.SERVER), gw.signOut(session))
        // Exactly the logout call: the local clearSession afterwards does not touch the network.
        assertEquals(1, server.requests.size)
        assertSdkHoldsNoSession(client)
    }

    @Test fun temporaryImportForSignOutNeitherSavesNorStartsAutoRefresh() {
        val manager = CountingSessionManager()
        val engine = MockEngine { respond("", HttpStatusCode.NoContent) }
        val client = SupabaseClientFactory.create(config, sessionManager = manager, engine = engine)
        try {
            runBlocking {
                assertEquals(AuthResult.Success(Unit), SupabaseAuthGateway(client).signOut(session))
            }
            assertEquals(0, manager.saves)
            assertEquals(0, manager.loads)
            assertFalse(client.auth.isAutoRefreshRunning)
            assertSdkHoldsNoSession(client)
        } finally {
            runBlocking { client.close() }
        }
    }

    @Test fun cleanupFailureNeverReplacesACancellation() {
        val manager = CountingSessionManager(failDelete = true)
        val gate = CompletableDeferred<Unit>()
        val engine = MockEngine { gate.complete(Unit); awaitCancellation() }
        val client = SupabaseClientFactory.create(config, sessionManager = manager, engine = engine)
        try {
            runBlocking {
                withTimeout(10_000) {
                    var seen: Throwable? = null
                    val call = async(start = CoroutineStart.UNDISPATCHED) {
                        try {
                            SupabaseAuthGateway(client).signOut(session)
                        } catch (e: Throwable) {
                            seen = e
                            throw e
                        }
                    }
                    gate.await()
                    call.cancel()
                    call.join()
                    assertTrue(call.isCancelled)
                    // The gateway rethrew the cancellation, with the cleanup failure attached.
                    assertTrue("was $seen", seen is kotlinx.coroutines.CancellationException)
                    assertTrue(seen!!.suppressed.any { it is IllegalStateException })
                }
            }
        } finally {
            runBlocking { client.close() }
        }
    }

    @Test fun cleanupFailureAfterANormalResultSurfacesAsABug() {
        val manager = CountingSessionManager(failDelete = true)
        val engine = MockEngine { respond(sessionJson("fake-access-1", "fake-refresh-1"), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json")) }
        val client = SupabaseClientFactory.create(config, sessionManager = manager, engine = engine)
        try {
            val error = runCatching { runBlocking { SupabaseAuthGateway(client).signIn(email, password) } }.exceptionOrNull()
            assertTrue("was $error", error is IllegalStateException)
        } finally {
            runBlocking { client.close() }
        }
    }

    private class CountingSessionManager(private val failDelete: Boolean = false) : io.github.jan.supabase.auth.SessionManager {
        var saves = 0
        var loads = 0
        override suspend fun saveSession(session: io.github.jan.supabase.auth.user.UserSession) { saves++ }
        override suspend fun loadSession(): io.github.jan.supabase.auth.user.UserSession? { loads++; return null }
        override suspend fun deleteSession() { if (failDelete) throw IllegalStateException("test cleanup failure") }
    }

    // ------------------------------------------------------------ hygiene

    @Test fun sdkLoggingStaysOffAndResultsHideTokens() = withGateway(Answer(body = sessionJson("fake-access-1", "fake-refresh-1"))) { gw, _, _ ->
        val result = gw.signIn(email, password)
        assertEquals(LogLevel.NONE, SupabaseClient.DEFAULT_LOG_LEVEL)
        val text = result.toString()
        assertFalse(text.contains("fake-access-1"))
        assertFalse(text.contains("fake-refresh-1"))
        assertFalse(text.contains(email))
        assertFalse(text.contains(password))
    }
}
