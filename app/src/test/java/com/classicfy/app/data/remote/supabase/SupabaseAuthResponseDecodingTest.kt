package com.classicfy.app.data.remote.supabase

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionSource
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserInfo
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
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Runs the real supabase-kt 3.2.2 Auth calls (signUpWith, signInWith, refreshCurrentSession)
 * against canned GoTrue responses, so the SDK's own UserSession/UserInfo decoding, including its
 * kotlin.time.Instant fields, executes on this project's resolved serialization runtime.
 *
 * Every request goes to a MockEngine; a request no scenario expects fails the test. All emails,
 * IDs and tokens are made up. Responses follow the fields UserSession/UserInfo declare in 3.2.2.
 */
@OptIn(ExperimentalTime::class)
class SupabaseAuthResponseDecodingTest {
    private val config = SupabaseConfig.require(
        "https://abcdefghij.supabase.co", "sb_publishable_FAKEFAKEFAKEFAKE_1234567890"
    )
    private val userId = "11111111-2222-4333-8444-555555555555"
    private val email = "listener@example.test"
    private val password = "fake-password-123"
    private val createdAt = "2026-12-01T10:00:00.123456Z"
    private val confirmedAt = "2026-12-01T10:05:00Z"

    private fun userJson(confirmed: Boolean) = """
        {
          "id": "$userId",
          "aud": "authenticated",
          "role": "authenticated",
          "email": "$email",
          "phone": "",
          ${if (confirmed) "\"email_confirmed_at\": \"$confirmedAt\", \"confirmed_at\": \"$confirmedAt\", \"last_sign_in_at\": \"$confirmedAt\"," else "\"confirmation_sent_at\": \"$createdAt\","}
          "app_metadata": {"provider": "email", "providers": ["email"]},
          "user_metadata": {},
          "identities": [{
            "identity_id": "66666666-7777-4888-9999-000000000000",
            "id": "$userId",
            "user_id": "$userId",
            "identity_data": {"email": "$email", "sub": "$userId"},
            "provider": "email",
            "created_at": "$createdAt",
            "updated_at": "$createdAt"
          }],
          "created_at": "$createdAt",
          "updated_at": "$createdAt"
        }
    """.trimIndent()

    private fun sessionJson(access: String, refresh: String) = """
        {
          "access_token": "$access",
          "token_type": "bearer",
          "expires_in": 3600,
          "expires_at": 1764586800,
          "refresh_token": "$refresh",
          "user": ${userJson(confirmed = true)}
        }
    """.trimIndent()

    /** One expected call: method, path, optional grant_type, and the JSON to answer with. */
    private data class Expected(val method: HttpMethod, val path: String, val grantType: String?, val body: String)

    private class Recorder(expected: List<Expected>) {
        private val queue = ArrayDeque(expected)
        val unexpected = mutableListOf<String>()
        val requests = mutableListOf<HttpRequestData>()

        fun MockRequestHandleScope.answer(request: HttpRequestData): HttpResponseData {
            requests += request
            val next = queue.firstOrNull()
            val grant = request.url.parameters["grant_type"]
            return if (next != null && request.method == next.method &&
                request.url.encodedPath == next.path && grant == next.grantType &&
                request.url.host == "abcdefghij.supabase.co"
            ) {
                queue.removeFirst()
                respond(
                    next.body, HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                // Only method and path are kept; bodies may hold credentials.
                unexpected += "${request.method.value} ${request.url.encodedPath}"
                respond("{}", HttpStatusCode.InternalServerError)
            }
        }

        fun assertAllServed() {
            assertTrue("unexpected requests: $unexpected", unexpected.isEmpty())
            assertTrue("unserved responses remain: ${queue.size}", queue.isEmpty())
        }
    }

    private fun withClient(expected: List<Expected>, block: suspend (SupabaseClient, Recorder) -> Unit) {
        val recorder = Recorder(expected)
        val engine = MockEngine { request -> with(recorder) { answer(request) } }
        val client = SupabaseClientFactory.create(config, engine = engine)
        try {
            runBlocking { block(client, recorder) }
            recorder.assertAllServed()
        } finally {
            runBlocking { client.close() }
        }
    }

    private fun requestJson(request: HttpRequestData): JsonObject {
        val bytes = (request.body as OutgoingContent.ByteArrayContent).bytes()
        return Json.parseToJsonElement(bytes.decodeToString()).jsonObject
    }

    private fun assertDecodedUser(user: UserInfo?, confirmed: Boolean) {
        assertNotNull(user)
        user!!
        assertEquals(userId, user.id)
        assertEquals(email, user.email)
        assertEquals("authenticated", user.aud)
        assertEquals(Instant.parse(createdAt), user.createdAt)
        assertEquals(1, user.identities?.size)
        if (confirmed) {
            assertEquals(Instant.parse(confirmedAt), user.emailConfirmedAt)
            assertNull(user.confirmationSentAt)
        } else {
            assertNull(user.emailConfirmedAt)
            assertEquals(Instant.parse(createdAt), user.confirmationSentAt)
        }
    }

    @Test fun signUpNeedingEmailConfirmationReturnsUserWithoutSession() = withClient(
        listOf(Expected(HttpMethod.Post, "/auth/v1/signup", null, userJson(confirmed = false)))
    ) { client, recorder ->
        val user = client.auth.signUpWith(Email) {
            this.email = this@SupabaseAuthResponseDecodingTest.email
            this.password = this@SupabaseAuthResponseDecodingTest.password
        }
        assertDecodedUser(user, confirmed = false)
        assertTrue(client.auth.sessionStatus.value is SessionStatus.NotAuthenticated)
        assertNull(client.auth.currentSessionOrNull())

        val request = recorder.requests.single()
        assertEquals(config.publishableKey, request.headers["apikey"])
        val body = requestJson(request)
        assertEquals(email, body["email"]?.jsonPrimitive?.content)
        assertEquals(password, body["password"]?.jsonPrimitive?.content)
    }

    @Test fun signUpWithImmediateSessionImportsTheSession() = withClient(
        listOf(Expected(HttpMethod.Post, "/auth/v1/signup", null, sessionJson("fake-access-1", "fake-refresh-1")))
    ) { client, _ ->
        // signUp swallows a session decode failure and returns null, so a non-null user plus an
        // Authenticated status shows the session was really decoded.
        val user = client.auth.signUpWith(Email) {
            this.email = this@SupabaseAuthResponseDecodingTest.email
            this.password = this@SupabaseAuthResponseDecodingTest.password
        }
        assertDecodedUser(user, confirmed = true)
        val status = client.auth.sessionStatus.value
        assertTrue("was ${status::class.simpleName}", status is SessionStatus.Authenticated)
        status as SessionStatus.Authenticated
        assertTrue(status.source is SessionSource.SignUp)
        assertEquals("fake-access-1", status.session.accessToken)
        assertEquals("fake-refresh-1", status.session.refreshToken)
        assertEquals(3600L, status.session.expiresIn)
        assertDecodedUser(status.session.user, confirmed = true)
    }

    @Test fun passwordSignInDecodesSessionAndUser() = withClient(
        listOf(Expected(HttpMethod.Post, "/auth/v1/token", "password", sessionJson("fake-access-1", "fake-refresh-1")))
    ) { client, recorder ->
        client.auth.signInWith(Email) {
            this.email = this@SupabaseAuthResponseDecodingTest.email
            this.password = this@SupabaseAuthResponseDecodingTest.password
        }
        val status = client.auth.sessionStatus.value
        assertTrue(status is SessionStatus.Authenticated)
        assertTrue((status as SessionStatus.Authenticated).source is SessionSource.SignIn)
        assertEquals("fake-access-1", client.auth.currentAccessTokenOrNull())
        assertEquals("fake-refresh-1", client.auth.currentSessionOrNull()?.refreshToken)
        assertDecodedUser(client.auth.currentUserOrNull(), confirmed = true)
        assertEquals(false, client.auth.isAutoRefreshRunning)

        val body = requestJson(recorder.requests.single())
        assertEquals(email, body["email"]?.jsonPrimitive?.content)
    }

    @Test fun refreshReplacesBothTokensUsingTheCurrentRefreshToken() = withClient(
        listOf(
            Expected(HttpMethod.Post, "/auth/v1/token", "password", sessionJson("fake-access-1", "fake-refresh-1")),
            Expected(HttpMethod.Post, "/auth/v1/token", "refresh_token", sessionJson("fake-access-2", "fake-refresh-2"))
        )
    ) { client, recorder ->
        client.auth.signInWith(Email) {
            this.email = this@SupabaseAuthResponseDecodingTest.email
            this.password = this@SupabaseAuthResponseDecodingTest.password
        }
        client.auth.refreshCurrentSession()

        val status = client.auth.sessionStatus.value as SessionStatus.Authenticated
        assertTrue(status.source is SessionSource.Refresh)
        assertEquals("fake-access-2", status.session.accessToken)
        assertEquals("fake-refresh-2", status.session.refreshToken)
        assertDecodedUser(status.session.user, confirmed = true)

        val refreshRequest = recorder.requests[1]
        assertEquals("fake-refresh-1", requestJson(refreshRequest)["refresh_token"]?.jsonPrimitive?.content)
        assertNull(refreshRequest.headers[HttpHeaders.Authorization])
        assertEquals(config.publishableKey, refreshRequest.headers["apikey"])
    }

    @Test fun factoryLeavesSdkLoggingOffProcessWide() {
        val client = SupabaseClientFactory.create(config, engine = MockEngine { respond("", HttpStatusCode.InternalServerError) })
        try {
            // Global level (SupabaseClient.DEFAULT_LOG_LEVEL): the Auth logger has no own level in
            // 3.2.2, so this gate is what keeps the SDK's session debug lines out of Logcat.
            assertEquals(LogLevel.NONE, SupabaseClient.DEFAULT_LOG_LEVEL)
            assertNull(io.github.jan.supabase.auth.Auth.logger.level)
        } finally {
            runBlocking { client.close() }
        }
    }
}
