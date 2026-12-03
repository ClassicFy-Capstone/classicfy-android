package com.classicfy.app.data.auth

import com.classicfy.app.data.remote.supabase.SupabaseClientFactory
import com.classicfy.app.data.remote.supabase.SupabaseConfig
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * R02 end to end: the real SDK (MockEngine) behind the real gateway behind the coordinator. A
 * stored session is restored against one canned refresh answer; the test checks what the
 * coordinator then does with the session. All values are made up.
 */
class CoordinatorSdkErrorPolicyTest {
    private val config = SupabaseConfig.require("https://abcdefghij.supabase.co", "sb_publishable_FAKEFAKEFAKEFAKE_1234567890")
    private val clock = TestClock()
    private val stored = testSession(USER_A, TEST_EMAIL_A, "fake-access-A1", "fake-refresh-A1", clock.now() / 1000 + 3600)

    private fun errorJson(code: String) = """{"code":400,"error_code":"$code","msg":"fake message"}"""

    private fun restoreAgainst(status: Int, body: String): Pair<AuthState, FakeSessionStore> {
        val store = FakeSessionStore(stored)
        val engine = MockEngine { respond(body, HttpStatusCode.fromValue(status), headersOf(HttpHeaders.ContentType, "application/json")) }
        val client = SupabaseClientFactory.create(config, engine = engine)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val coordinator = AuthSessionCoordinator(SupabaseAuthGateway(client), store, scope, Dispatchers.IO, clock::now)
            runBlocking { withTimeout(10_000) { coordinator.restore() } }
            assertNull("no token may be handed out after a failed restore", coordinator.currentToken())
            assertEquals(1, engine.requestHistory.size) // no automatic retry
            return coordinator.state.value to store
        } finally {
            scope.cancel()
            runBlocking { client.close() }
        }
    }

    private fun assertDeleted(status: Int, body: String) {
        val (state, store) = restoreAgainst(status, body)
        assertEquals(AuthState.RecoveryRequired(retryable = false, reason = AuthErrorKind.SESSION_REJECTED), state)
        assertNull(store.stored)
    }

    private fun assertKept(status: Int, body: String, reason: AuthErrorKind) {
        val (state, store) = restoreAgainst(status, body)
        assertEquals(AuthState.RecoveryRequired(retryable = true, reason = reason), state)
        assertEquals(stored, store.stored)
    }

    @Test fun documentedSessionEndingCodesDeleteTheStoredSession() {
        assertDeleted(400, errorJson("refresh_token_already_used"))
        assertDeleted(400, errorJson("refresh_token_not_found"))
        assertDeleted(403, errorJson("session_not_found"))
        assertDeleted(403, errorJson("session_expired"))
        assertDeleted(404, errorJson("user_not_found"))
    }

    @Test fun unexplainedRejectionsKeepTheStoredSessionButGiveNoToken() {
        assertKept(400, """{"error":"invalid_grant","error_description":"fake"}""", AuthErrorKind.REQUEST_REJECTED)
        assertKept(401, """{"message":"fake"}""", AuthErrorKind.REQUEST_REJECTED)
        assertKept(403, """{"message":"fake"}""", AuthErrorKind.REQUEST_REJECTED)
        assertKept(400, errorJson("a_code_this_app_does_not_know"), AuthErrorKind.REQUEST_REJECTED)
        assertKept(403, errorJson("user_banned"), AuthErrorKind.REQUEST_REJECTED)
    }

    @Test fun outagesAndOddBodiesKeepTheStoredSession() {
        assertKept(429, errorJson("over_request_rate_limit"), AuthErrorKind.RATE_LIMITED)
        assertKept(500, """{"message":"fake"}""", AuthErrorKind.SERVER)
        assertKept(503, "<html>maintenance</html>", AuthErrorKind.UNEXPECTED_RESPONSE)
        assertKept(200, "not json", AuthErrorKind.UNEXPECTED_RESPONSE)
    }
}
