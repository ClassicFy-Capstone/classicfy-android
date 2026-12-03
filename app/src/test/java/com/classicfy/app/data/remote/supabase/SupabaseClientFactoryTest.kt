package com.classicfy.app.data.remote.supabase

import io.github.jan.supabase.auth.MemorySessionManager
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserSession
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Builds the client against a [MockEngine] that fails every request, so the tests prove the
 * Factory's wiring without touching any network. Keys and tokens are made-up strings.
 */
@OptIn(kotlin.time.ExperimentalTime::class)
class SupabaseClientFactoryTest {
    private val config = SupabaseConfig.require(
        "https://abcdefghij.supabase.co", "sb_publishable_FAKEFAKEFAKEFAKE_1234567890"
    )

    private fun engine() = MockEngine { respondError(HttpStatusCode.InternalServerError) }

    @Test fun buildingTheClientSendsNoRequest() {
        val engine = engine()
        val client = SupabaseClientFactory.create(config, engine = engine)
        try {
            assertEquals(0, engine.requestHistory.size)
            assertEquals("abcdefghij.supabase.co", client.supabaseUrl)
            assertEquals(config.publishableKey, client.supabaseKey)
        } finally {
            runBlocking { client.close() }
        }
        assertEquals(0, engine.requestHistory.size)
    }

    @Test fun clientStartsSignedOutWithoutReadingStorage() {
        val stored = UserSession(
            accessToken = "fake.access.token", refreshToken = "fake-refresh", expiresIn = 3600L,
            tokenType = "bearer"
        )
        val manager = CountingSessionManager(stored)
        val engine = engine()
        val client = SupabaseClientFactory.create(config, sessionManager = manager, engine = engine)
        try {
            val status = client.auth.sessionStatus.value
            assertTrue("was $status", status is SessionStatus.NotAuthenticated)
            assertNull(client.auth.currentSessionOrNull())
            assertNull(client.auth.currentAccessTokenOrNull())
            assertEquals(0, manager.loads)
            assertEquals(0, manager.saves)
            assertEquals(0, engine.requestHistory.size)
        } finally {
            runBlocking { client.close() }
        }
    }

    @Test fun autoRefreshAndLifecycleHooksAreOffByDefault() {
        val options = SupabaseAuthOptions()
        assertEquals(false, options.autoLoadFromStorage)
        assertEquals(false, options.autoSaveToStorage)
        assertEquals(false, options.alwaysAutoRefresh)
        assertEquals(false, options.enableLifecycleCallbacks)
        val client = SupabaseClientFactory.create(config, engine = engine())
        try {
            assertEquals(false, client.auth.config.alwaysAutoRefresh)
            assertEquals(false, client.auth.config.autoLoadFromStorage)
            assertEquals(false, client.auth.config.autoSaveToStorage)
            assertEquals(false, client.auth.config.enableLifecycleCallbacks)
            assertEquals(false, client.auth.isAutoRefreshRunning)
        } finally {
            runBlocking { client.close() }
        }
    }

    @Test fun defaultSessionManagerKeepsSessionsInMemoryOnly() {
        val client = SupabaseClientFactory.create(config, engine = engine())
        try {
            assertTrue(client.auth.sessionManager is MemorySessionManager)
        } finally {
            runBlocking { client.close() }
        }
    }

    @Test fun redirectsAreNotFollowedSoNothingIsResentToAnotherHost() {
        val engine = MockEngine {
            respond(
                content = "", status = HttpStatusCode.Found,
                headers = headersOf(HttpHeaders.Location, "https://other.example.com/steal")
            )
        }
        val client = SupabaseClientFactory.create(config, engine = engine)
        try {
            // Any Auth call will do; the answer is a redirect and must end the exchange.
            assertThrows(Exception::class.java) {
                runBlocking { client.auth.retrieveUser("fake.jwt.value") }
            }
            assertEquals(1, engine.requestHistory.size)
            val request = engine.requestHistory.single()
            assertEquals("abcdefghij.supabase.co", request.url.host)
            assertEquals("https", request.url.protocol.name)
            assertEquals(config.publishableKey, request.headers["apikey"])
        } finally {
            runBlocking { client.close() }
        }
    }

    private class CountingSessionManager(private val session: UserSession) :
        io.github.jan.supabase.auth.SessionManager {
        var loads = 0
        var saves = 0
        override suspend fun saveSession(session: UserSession) { saves++ }
        override suspend fun loadSession(): UserSession? { loads++; return session }
        override suspend fun deleteSession() = Unit
    }
}
