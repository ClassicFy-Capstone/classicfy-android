package com.classicfy.app.data.auth

import com.classicfy.app.data.auth.session.DefaultSessionFileIo
import com.classicfy.app.data.auth.session.EncryptedSessionStore
import com.classicfy.app.data.auth.session.SessionFileIo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/**
 * R01: a sign-out whose file deletion fails must still keep the old session from coming back
 * after the process restarts. A "restart" here discards the coordinator and store and builds new
 * ones over the same directory. The cipher instance is reused on purpose: a Keystore key survives
 * a process restart.
 */
class SessionRevocationPersistenceTest {
    @get:Rule val temp = TemporaryFolder()

    private val origin = "https://abcdefghij.supabase.co"
    private val cipher = JcaTestCipher()
    private val clock = TestClock()
    private val scopes = mutableListOf<CoroutineScope>()
    private val expiry = clock.now() / 1000 + 3600

    private fun sessionA(n: Int) = testSession(USER_A, TEST_EMAIL_A, "fake-access-A$n", "fake-refresh-A$n", expiry)

    @After fun tearDown() = scopes.forEach { it.cancel() }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(10_000) { block() } }

    /** One "process": fresh store, gateway and coordinator over the shared directory. */
    private inner class Process(val io: SessionFileIo = DefaultSessionFileIo) {
        val gateway = FakeAuthGateway()
        val store = EncryptedSessionStore(temp.root, origin, cipher, io)
        val coordinator = AuthSessionCoordinator(
            gateway, store, CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it },
            Dispatchers.IO, clock::now
        )

        suspend fun signIn(session: AuthSession) {
            gateway.signInResult = { AuthResult.Success(session) }
            assertTrue(coordinator.signIn(TEST_EMAIL_A, TEST_PASSWORD) is AuthResult.Success)
        }
    }

    /** Real file I/O where each step of removing a session file can be made to fail. */
    private class UndeletableIo : SessionFileIo by DefaultSessionFileIo {
        @Volatile var failDelete = true
        @Volatile var failRecord = false
        @Volatile var failOverwrite = false
        @Volatile var failSessionWrite = false
        override fun delete(file: File): Boolean =
            if (failDelete && file.name.endsWith(".bin")) false else DefaultSessionFileIo.delete(file)
        override fun writeAtomically(file: File, bytes: ByteArray) {
            if (failRecord && file.name.endsWith(".revoked")) throw IOException("record write failed")
            if (failSessionWrite && file.name.endsWith(".bin")) throw IOException("disk full")
            DefaultSessionFileIo.writeAtomically(file, bytes)
        }
        override fun overwriteInPlace(file: File, bytes: ByteArray) {
            if (failOverwrite) throw IOException("overwrite failed")
            DefaultSessionFileIo.overwriteInPlace(file, bytes)
        }
    }

    private suspend fun assertRestartDoesNotRestore(io: SessionFileIo) {
        val next = Process(io)
        next.gateway.refreshResult = { AuthResult.Success(sessionA(9)) }
        next.coordinator.restore()
        assertEquals("the old refresh token must not even be sent", 0, next.gateway.refreshCalls.get())
        assertNull(next.coordinator.currentToken())
        assertTrue(next.coordinator.state.value !is AuthState.Authenticated)
    }

    /** Reproduced before R01: delete and key destruction failed, and the restart restored the session. */
    @Test fun oldSessionIsNotRestoredAfterRestartWhenDeleteAndKeyDestructionFailed() = test {
        val io = UndeletableIo()
        val first = Process(io)
        first.signIn(sessionA(1))
        cipher.failDestroy = true
        val report = (first.coordinator.signOut() as AuthResult.Success).value
        assertEquals(LocalSessionCleanup.INVALIDATED, report.storage)
        assertNull(first.coordinator.currentToken())
        assertRestartDoesNotRestore(io)
    }

    @Test fun revocationRecordAloneSurvivesARestart() = test {
        val io = UndeletableIo().apply { failOverwrite = true }
        val first = Process(io)
        first.signIn(sessionA(1))
        cipher.failDestroy = true
        assertEquals(LocalSessionCleanup.INVALIDATED, (first.coordinator.signOut() as AuthResult.Success).value.storage)
        assertRestartDoesNotRestore(io)
    }

    @Test fun keyDestructionAloneSurvivesARestart() = test {
        val io = UndeletableIo().apply { failRecord = true; failOverwrite = true }
        val first = Process(io)
        first.signIn(sessionA(1))
        assertEquals(LocalSessionCleanup.INVALIDATED, (first.coordinator.signOut() as AuthResult.Success).value.storage)
        assertRestartDoesNotRestore(io)
    }

    @Test fun whenNothingDurableWorksTheReportSaysSoAndOnlyThisProcessRefuses() = test {
        val io = UndeletableIo().apply { failRecord = true; failOverwrite = true }
        val first = Process(io)
        first.signIn(sessionA(1))
        cipher.failDestroy = true
        val report = (first.coordinator.signOut() as AuthResult.Success).value
        assertEquals(LocalSessionCleanup.NOT_GUARANTEED, report.storage)
        assertNull(first.coordinator.currentToken())
        // Same process: refuses to read the file.
        first.gateway.refreshResult = { AuthResult.Success(sessionA(2)) }
        assertEquals(AuthResult.Failure(AuthErrorKind.STORAGE), first.coordinator.restore())
        assertEquals(0, first.gateway.refreshCalls.get())
        // Documented limit: after a restart nothing remembers the sign-out, so the stored refresh
        // token is offered to the server again; only server-side revocation can stop it then.
        val next = Process(io)
        next.gateway.refreshResult = { AuthResult.Failure(AuthErrorKind.SESSION_REJECTED) }
        next.coordinator.restore()
        assertEquals(listOf("fake-refresh-A1"), next.gateway.refreshTokensSeen.toList())
    }

    @Test fun newSignInAfterAnInvalidatedSignOutRestoresNormally() = test {
        val io = UndeletableIo()
        val first = Process(io)
        first.signIn(sessionA(1))
        first.coordinator.signOut()
        io.failDelete = false
        val second = Process(io)
        second.signIn(sessionA(2))
        val third = Process(io)
        third.gateway.refreshResult = { AuthResult.Success(sessionA(3)) }
        assertTrue(third.coordinator.restore() is AuthResult.Success)
        assertEquals(listOf("fake-refresh-A2"), third.gateway.refreshTokensSeen.toList())
        assertEquals("fake-access-A3", third.coordinator.currentToken())
    }

    @Test fun staleFileFromAFailedRefreshSaveIsNotUsedAfterRestart() = test {
        val io = UndeletableIo().apply { failDelete = false }
        val first = Process(io)
        first.signIn(sessionA(1))
        // The refresh rotates the tokens, but the new ones cannot be saved and the file holding the
        // now-used fake-refresh-A1 cannot be deleted.
        io.failDelete = true
        io.failSessionWrite = true
        first.gateway.refreshResult = { AuthResult.Success(sessionA(2)) }
        assertEquals(AuthResult.Success(Unit), first.coordinator.refresh())
        assertEquals("fake-access-A2", first.coordinator.currentToken())
        assertTrue(first.coordinator.state.value.let { it is AuthState.Authenticated && !it.persisted })
        assertRestartDoesNotRestore(io)
    }
}
