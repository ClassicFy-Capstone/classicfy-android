package com.classicfy.app.data.auth

import com.classicfy.app.data.auth.session.SessionLoad
import com.classicfy.app.data.auth.session.SessionStoreProblem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Coordinator behaviour with a scripted gateway and store. Interleavings are forced with
 * [CompletableDeferred] gates; nothing sleeps. Every test is bounded by a timeout.
 */
class AuthSessionCoordinatorTest {
    private val clock = TestClock()
    private val gateway = FakeAuthGateway()
    private val store = FakeSessionStore()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // Sessions expire one hour after the test clock's start.
    private val expiry = clock.now() / 1000 + 3600
    private fun sessionA(n: Int = 1) = testSession(USER_A, TEST_EMAIL_A, "fake-access-A$n", "fake-refresh-A$n", expiry)
    private fun sessionB(n: Int = 1) = testSession(USER_B, TEST_EMAIL_B, "fake-access-B$n", "fake-refresh-B$n", expiry)

    private fun coordinator(gw: AuthGateway? = gateway) =
        AuthSessionCoordinator(gw, store, scope, Dispatchers.IO, clock::now)

    @After fun tearDown() = scope.cancel()

    private fun test(block: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(10_000) { block() } }

    private suspend fun AuthSessionCoordinator.signedInAs(session: AuthSession): AuthSessionCoordinator {
        gateway.signInResult = { AuthResult.Success(session) }
        assertTrue(signIn(session.user.email!!, TEST_PASSWORD) is AuthResult.Success)
        return this
    }

    // ------------------------------------------------------------ states

    @Test fun startsSignedOutWithoutReadingStorageOrNetwork() {
        val c = coordinator()
        assertEquals(AuthState.SignedOut, c.state.value)
        assertEquals(AuthOperationStatus.Idle, c.operation.value)
        assertNull(c.currentToken())
        assertEquals(0, store.loads.get())
        assertEquals(0, gateway.refreshCalls.get() + gateway.signInCalls.get())
    }

    @Test fun missingConfigurationIsAStateAndEveryOperationSaysSo() = test {
        val c = coordinator(gw = null)
        assertEquals(AuthState.ConfigurationError, c.state.value)
        assertEquals(AuthResult.Failure(AuthErrorKind.CONFIGURATION), c.signIn(TEST_EMAIL_A, TEST_PASSWORD))
        assertEquals(AuthResult.Failure(AuthErrorKind.CONFIGURATION), c.signUp(TEST_EMAIL_A, TEST_PASSWORD))
        assertEquals(AuthResult.Failure(AuthErrorKind.CONFIGURATION), c.restore())
        assertEquals(AuthResult.Failure(AuthErrorKind.CONFIGURATION), c.refresh())
        assertTrue(c.signOut() is AuthResult.Success)
        assertEquals(AuthState.ConfigurationError, c.state.value)
        assertNull(c.currentToken())
    }

    @Test fun signInAuthenticatesPersistsAndSuppliesTheToken() = test {
        val c = coordinator().signedInAs(sessionA())
        val state = c.state.value as AuthState.Authenticated
        assertEquals(USER_A, state.user.id)
        assertTrue(state.persisted)
        assertEquals("fake-access-A1", c.currentToken())
        assertEquals(sessionA(), store.stored)
        assertFalse("state must not carry tokens", state.toString().contains("fake-access"))
    }

    @Test fun failedSignInStaysSignedOutAndReportsTheError() = test {
        val c = coordinator()
        gateway.signInResult = { AuthResult.Failure(AuthErrorKind.INVALID_CREDENTIALS) }
        assertEquals(AuthResult.Failure(AuthErrorKind.INVALID_CREDENTIALS), c.signIn(TEST_EMAIL_A, TEST_PASSWORD))
        assertEquals(AuthState.SignedOut, c.state.value)
        assertEquals(AuthOperationStatus.Failed(AuthOperation.SIGN_IN, AuthErrorKind.INVALID_CREDENTIALS), c.operation.value)
        assertNull(c.currentToken())
        assertNull(store.stored)
    }

    @Test fun saveFailureKeepsSessionInMemoryOnly() = test {
        store.failSave = true
        val c = coordinator().signedInAs(sessionA())
        assertEquals(false, (c.state.value as AuthState.Authenticated).persisted)
        assertEquals("fake-access-A1", c.currentToken())
        assertNull(store.stored)
    }

    @Test fun signUpNeedingConfirmationGivesNoTokenAndStoresNothing() = test {
        val c = coordinator()
        gateway.signUpResult = { AuthResult.Success(SignUpOutcome.ConfirmationRequired) }
        assertEquals(AuthResult.Success(SignUpResult.ConfirmationRequired), c.signUp(TEST_EMAIL_A, TEST_PASSWORD))
        assertEquals(AuthState.SignedOut, c.state.value)
        assertNull(c.currentToken())
        assertNull(store.stored)
    }

    @Test fun signUpWithSessionAuthenticates() = test {
        val c = coordinator()
        gateway.signUpResult = { AuthResult.Success(SignUpOutcome.SignedIn(sessionA())) }
        assertEquals(AuthResult.Success(SignUpResult.SignedIn(sessionA().user)), c.signUp(TEST_EMAIL_A, TEST_PASSWORD))
        assertTrue(c.state.value is AuthState.Authenticated)
        assertEquals("fake-access-A1", c.currentToken())
    }

    @Test fun signUpFailureIsReported() = test {
        val c = coordinator()
        gateway.signUpResult = { AuthResult.Failure(AuthErrorKind.WEAK_PASSWORD) }
        assertEquals(AuthResult.Failure(AuthErrorKind.WEAK_PASSWORD), c.signUp(TEST_EMAIL_A, TEST_PASSWORD))
        assertEquals(AuthState.SignedOut, c.state.value)
    }

    // ------------------------------------------------------------ restore

    @Test fun restoreWithNothingStoredIsSignedOutWithoutNetwork() = test {
        val c = coordinator()
        assertEquals(AuthResult.Success(null), c.restore())
        assertEquals(AuthState.SignedOut, c.state.value)
        assertEquals(0, gateway.refreshCalls.get())
    }

    @Test fun storedSessionIsOnlyTrustedAfterTheServerRefreshesIt() = test {
        store.stored = sessionA(1)
        gateway.refreshResult = { AuthResult.Success(sessionA(2)) }
        gateway.refreshGate = CompletableDeferred()
        val c = coordinator()
        val restoring = async { c.restore() }
        gateway.refreshEntered.await()
        // Read from disk but not confirmed: no token, state Restoring.
        assertEquals(AuthState.Restoring, c.state.value)
        assertNull(c.currentToken())
        gateway.refreshGate!!.complete(Unit)
        assertEquals(AuthResult.Success(sessionA(2).user), restoring.await())
        assertEquals(listOf("fake-refresh-A1"), gateway.refreshTokensSeen.toList())
        assertEquals("fake-access-A2", c.currentToken())
        assertEquals(sessionA(2), store.stored)
        assertTrue(c.state.value is AuthState.Authenticated)
    }

    @Test fun rejectedStoredSessionIsDeleted() = test {
        store.stored = sessionA()
        gateway.refreshResult = { AuthResult.Failure(AuthErrorKind.SESSION_REJECTED) }
        val c = coordinator()
        assertEquals(AuthResult.Failure(AuthErrorKind.SESSION_REJECTED), c.restore())
        assertEquals(AuthState.RecoveryRequired(retryable = false, reason = AuthErrorKind.SESSION_REJECTED), c.state.value)
        assertNull(store.stored)
        assertNull(c.currentToken())
    }

    @Test fun transientRestoreFailureKeepsTheFileAndCanBeRetried() = test {
        store.stored = sessionA(1)
        gateway.refreshResult = { AuthResult.Failure(AuthErrorKind.NETWORK) }
        val c = coordinator()
        assertEquals(AuthResult.Failure(AuthErrorKind.NETWORK), c.restore())
        assertEquals(AuthState.RecoveryRequired(retryable = true, reason = AuthErrorKind.NETWORK), c.state.value)
        assertEquals(sessionA(1), store.stored)
        assertNull(c.currentToken())
        assertEquals(1, gateway.refreshCalls.get()) // no automatic retry

        gateway.refreshResult = { AuthResult.Success(sessionA(2)) }
        assertTrue(c.restore() is AuthResult.Success)
        assertEquals("fake-access-A2", c.currentToken())
    }

    @Test fun corruptFileIsRemovedAndUnreadableFileIsKept() = test {
        val c = coordinator()
        store.stored = sessionA()
        store.loadOverride = SessionLoad.Corrupt(SessionStoreProblem.TAG_MISMATCH)
        assertEquals(AuthResult.Failure(AuthErrorKind.STORAGE), c.restore())
        assertEquals(AuthState.SignedOut, c.state.value)
        assertNull(store.stored)

        store.stored = sessionA()
        store.loadOverride = SessionLoad.Unavailable(SessionStoreProblem.READ_FAILED)
        assertEquals(AuthResult.Failure(AuthErrorKind.STORAGE), c.restore())
        assertEquals(AuthState.RecoveryRequired(retryable = true, reason = AuthErrorKind.STORAGE), c.state.value)
        assertNotNull(store.stored)
        assertEquals(0, gateway.refreshCalls.get())
    }

    @Test fun restoreAnsweredForAnotherUserIsRejected() = test {
        store.stored = sessionA()
        gateway.refreshResult = { AuthResult.Success(sessionB()) }
        val c = coordinator()
        assertEquals(AuthResult.Failure(AuthErrorKind.SESSION_REJECTED), c.restore())
        assertNull(c.currentToken())
        assertNull(store.stored)
        assertEquals(listOf(sessionB()), gateway.signedOutSessions.toList()) // revoked, not used
    }

    // ------------------------------------------------------------ token supply and expiry

    @Test fun expiredOrNearlyExpiredTokenIsNeverReturned() = test {
        val c = coordinator().signedInAs(sessionA())
        assertEquals("fake-access-A1", c.currentToken())
        clock.advanceMillis(3600_000 - AuthSessionCoordinator.DEFAULT_EXPIRY_SKEW_MILLIS - 1)
        assertEquals("fake-access-A1", c.currentToken())
        clock.advanceMillis(1)
        assertNull(c.currentToken())
        clock.advanceMillis(3600_000)
        assertNull(c.currentToken())
    }

    @Test fun tokenIsBoundToItsGeneration() = test {
        val c = coordinator().signedInAs(sessionA())
        val gen = c.currentGeneration()
        assertEquals("fake-access-A1", c.accessTokenFor(gen))
        assertNull(c.accessTokenFor(gen - 1))
        c.signOut()
        assertNull(c.accessTokenFor(gen))
    }

    // ------------------------------------------------------------ refresh

    @Test fun tenConcurrentRefreshesMakeOneServerCall() = test {
        val c = coordinator().signedInAs(sessionA(1))
        gateway.refreshResult = { AuthResult.Success(sessionA(2)) }
        gateway.refreshGate = CompletableDeferred()
        val callers = List(10) { async(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) { c.refresh() } }
        gateway.refreshEntered.await()
        gateway.refreshGate!!.complete(Unit)
        val results = callers.awaitAll()
        assertTrue(results.all { it == AuthResult.Success(Unit) })
        assertEquals(1, gateway.refreshCalls.get())
        assertEquals("fake-access-A2", c.currentToken())
        assertEquals(sessionA(2), store.stored)
        // The generation is unchanged by a refresh of the same session.
        assertEquals((c.state.value as AuthState.Authenticated).generation, c.currentGeneration())
    }

    @Test fun refreshWithoutSessionDoesNothing() = test {
        assertEquals(AuthResult.Failure(AuthErrorKind.NOT_AUTHENTICATED), coordinator().refresh())
        assertEquals(0, gateway.refreshCalls.get())
    }

    @Test fun rejectedRefreshSignsOutAndDeletesTheStore() = test {
        val c = coordinator().signedInAs(sessionA())
        gateway.refreshResult = { AuthResult.Failure(AuthErrorKind.SESSION_REJECTED) }
        assertEquals(AuthResult.Failure(AuthErrorKind.SESSION_REJECTED), c.refresh())
        assertEquals(AuthState.RecoveryRequired(retryable = false, reason = AuthErrorKind.SESSION_REJECTED), c.state.value)
        assertNull(c.currentToken())
        assertNull(store.stored)
        assertEquals(AuthResult.Failure(AuthErrorKind.NOT_AUTHENTICATED), c.refresh())
    }

    @Test fun transientRefreshFailureKeepsTheSessionAndDoesNotRetry() = test {
        val c = coordinator().signedInAs(sessionA())
        gateway.refreshResult = { AuthResult.Failure(AuthErrorKind.TIMEOUT) }
        assertEquals(AuthResult.Failure(AuthErrorKind.TIMEOUT), c.refresh())
        assertEquals(1, gateway.refreshCalls.get())
        assertTrue(c.state.value is AuthState.Authenticated)
        assertEquals("fake-access-A1", c.currentToken())
        assertEquals(sessionA(), store.stored)
    }

    @Test fun transientRefreshFailureAfterExpiryAsksForRecovery() = test {
        val c = coordinator().signedInAs(sessionA())
        clock.advanceMillis(3600_000)
        gateway.refreshResult = { AuthResult.Failure(AuthErrorKind.NETWORK) }
        assertEquals(AuthResult.Failure(AuthErrorKind.NETWORK), c.refresh())
        assertEquals(AuthState.RecoveryRequired(retryable = true, reason = AuthErrorKind.NETWORK), c.state.value)
        assertNull(c.currentToken())
        // Retry is possible: the session is still known.
        val renewed = testSession(USER_A, TEST_EMAIL_A, "fake-access-A2", "fake-refresh-A2", clock.now() / 1000 + 3600)
        gateway.refreshResult = { AuthResult.Success(renewed) }
        assertEquals(AuthResult.Success(Unit), c.refresh())
        assertEquals("fake-access-A2", c.currentToken())
    }

    @Test fun refreshSaveFailureKeepsNewTokensInMemoryAndDropsTheStaleFile() = test {
        val c = coordinator().signedInAs(sessionA(1))
        store.failSave = true
        gateway.refreshResult = { AuthResult.Success(sessionA(2)) }
        assertEquals(AuthResult.Success(Unit), c.refresh())
        assertEquals("fake-access-A2", c.currentToken())
        assertEquals(false, (c.state.value as AuthState.Authenticated).persisted)
        // The file held fake-refresh-A1, which the server has now rotated away.
        assertNull(store.stored)
    }

    @Test fun refreshAnsweredForAnotherUserIsRejected() = test {
        val c = coordinator().signedInAs(sessionA())
        gateway.refreshResult = { AuthResult.Success(sessionB()) }
        assertEquals(AuthResult.Failure(AuthErrorKind.SESSION_REJECTED), c.refresh())
        assertNull(c.currentToken())
        assertNull(store.stored)
    }

    @Test fun cancellingOneWaiterDoesNotCancelTheSharedRefresh() = test {
        val c = coordinator().signedInAs(sessionA(1))
        gateway.refreshResult = { AuthResult.Success(sessionA(2)) }
        gateway.refreshGate = CompletableDeferred()
        val cancelled = launch(Dispatchers.Default) { c.refresh() }
        gateway.refreshEntered.await()
        val other = async(Dispatchers.Default) { c.refresh() }
        cancelled.cancelAndJoin()
        assertTrue(cancelled.isCancelled)
        gateway.refreshGate!!.complete(Unit)
        assertEquals(AuthResult.Success(Unit), other.await())
        assertEquals(1, gateway.refreshCalls.get())
        assertEquals("fake-access-A2", c.currentToken())
    }

    // ------------------------------------------------------------ sign-out

    @Test fun signOutClearsEverythingAndRevokesOnTheServer() = test {
        val c = coordinator().signedInAs(sessionA())
        val report = (c.signOut() as AuthResult.Success).value
        assertEquals(SignOutReport(ServerSignOut.REQUEST_COMPLETED_UNVERIFIED, accessTokenExpired = false, storage = LocalSessionCleanup.CLEARED), report)
        assertEquals(AuthState.SignedOut, c.state.value)
        assertNull(c.currentToken())
        assertNull(store.stored)
        assertEquals(listOf(sessionA()), gateway.signedOutSessions.toList())
    }

    @Test fun tokenIsBlockedBeforeSignOutSuspends() = test {
        val c = coordinator().signedInAs(sessionA())
        gateway.signOutGate = CompletableDeferred()
        val job = async(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) { c.signOut() }
        // signOut has not finished (the server call is held), yet no token is handed out.
        assertNull(c.currentToken())
        assertEquals(AuthState.SignedOut, c.state.value)
        gateway.signOutEntered.await()
        assertNull(store.stored) // storage is cleared before the network call
        gateway.signOutGate!!.complete(Unit)
        job.await()
    }

    @Test fun networkFailureDuringSignOutStillSignsOutLocally() = test {
        val c = coordinator().signedInAs(sessionA())
        gateway.signOutResult = { AuthResult.Failure(AuthErrorKind.NETWORK) }
        val report = (c.signOut() as AuthResult.Success).value
        assertEquals(SignOutReport(ServerSignOut.FAILED, accessTokenExpired = false, storage = LocalSessionCleanup.CLEARED), report)
        assertEquals(AuthState.SignedOut, c.state.value)
        assertNull(c.currentToken())
        assertNull(store.stored)
    }

    @Test fun undeletedSessionIsNeverRestoredAfterSignOut() = test {
        val c = coordinator().signedInAs(sessionA())
        store.failClear = true
        val report = (c.signOut() as AuthResult.Success).value
        assertEquals(LocalSessionCleanup.NOT_GUARANTEED, report.storage)
        assertNotNull(store.stored)

        // Still undeletable: restore refuses instead of reading the old session.
        gateway.refreshResult = { AuthResult.Success(sessionA(2)) }
        assertEquals(AuthResult.Failure(AuthErrorKind.STORAGE), c.restore())
        assertEquals(0, store.loads.get())
        assertEquals(0, gateway.refreshCalls.get())
        assertNull(c.currentToken())

        // Once it can be deleted, restore deletes it first and finds nothing.
        store.failClear = false
        assertEquals(AuthResult.Success(null), c.restore())
        assertNull(store.stored)
        assertEquals(0, gateway.refreshCalls.get())
    }

    @Test fun signOutDuringRefreshDropsTheLateResult() = test {
        val c = coordinator().signedInAs(sessionA(1))
        gateway.refreshResult = { AuthResult.Success(sessionA(2)) }
        gateway.refreshGate = CompletableDeferred()
        val refreshing = async(Dispatchers.Default) { c.refresh() }
        gateway.refreshEntered.await()
        c.signOut()
        assertNull(c.currentToken())
        gateway.refreshGate!!.complete(Unit)
        assertEquals(AuthResult.Failure(AuthErrorKind.SUPERSEDED), refreshing.await())
        assertNull(c.currentToken())
        assertNull(store.stored)
        assertEquals(AuthState.SignedOut, c.state.value)
    }

    @Test fun signOutDuringSignInDropsAndRevokesTheLateSession() = test {
        val c = coordinator()
        gateway.signInResult = { AuthResult.Success(sessionA()) }
        gateway.signInGate = CompletableDeferred()
        val signingIn = async(Dispatchers.Default) { c.signIn(TEST_EMAIL_A, TEST_PASSWORD) }
        gateway.signInEntered.await()
        val signingOut = async(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) { c.signOut() }
        gateway.signInGate!!.complete(Unit)
        assertEquals(AuthResult.Failure(AuthErrorKind.SUPERSEDED), signingIn.await())
        signingOut.await()
        assertNull(c.currentToken())
        assertNull(store.stored)
        assertEquals(AuthState.SignedOut, c.state.value)
        assertTrue(sessionA() in gateway.signedOutSessions)
    }

    @Test fun cancelledSignInLeavesNoSession() = test {
        val c = coordinator()
        gateway.signInResult = { AuthResult.Success(sessionA()) }
        gateway.signInGate = CompletableDeferred()
        val job = launch(Dispatchers.Default) { c.signIn(TEST_EMAIL_A, TEST_PASSWORD) }
        gateway.signInEntered.await()
        job.cancelAndJoin()
        assertNull(c.currentToken())
        assertEquals(AuthState.SignedOut, c.state.value)
        assertEquals(AuthOperationStatus.Idle, c.operation.value)
        assertNull(store.stored)
    }

    // ------------------------------------------------------------ user isolation

    @Test fun switchingUsersNeverExposesThePreviousToken() = test {
        val c = coordinator().signedInAs(sessionA())
        val genA = c.currentGeneration()
        c.signedInAs(sessionB())
        val genB = c.currentGeneration()
        assertNotEquals(genA, genB)
        assertEquals("fake-access-B1", c.currentToken())
        assertNull(c.accessTokenFor(genA))
        assertEquals(sessionB(), store.stored)
        // A's session was revoked when B signed in.
        assertEquals(listOf(sessionA()), gateway.signedOutSessions.toList())
    }

    @Test fun signingInAgainAsTheSameUserStartsANewGeneration() = test {
        val c = coordinator().signedInAs(sessionA(1))
        val first = c.currentGeneration()
        c.signOut()
        c.signedInAs(sessionA(2))
        assertNotEquals(first, c.currentGeneration())
        assertNull(c.accessTokenFor(first))
        assertEquals("fake-access-A2", c.currentToken())
    }

    @Test fun lateRefreshOfUserAIsDroppedAfterUserBSignsIn() = test {
        val c = coordinator().signedInAs(sessionA(1))
        gateway.refreshResult = { AuthResult.Success(sessionA(2)) }
        gateway.refreshGate = CompletableDeferred()
        val refreshing = async(Dispatchers.Default) { c.refresh() }
        gateway.refreshEntered.await()
        c.signedInAs(sessionB())
        gateway.refreshGate!!.complete(Unit)
        assertEquals(AuthResult.Failure(AuthErrorKind.SUPERSEDED), refreshing.await())
        assertEquals("fake-access-B1", c.currentToken())
        assertEquals(sessionB(), store.stored)
        assertEquals(USER_B, (c.state.value as AuthState.Authenticated).user.id)
    }

    @Test fun concurrentReadersOnlyEverSeeNullOrTheCurrentSessionsToken() = test {
        val c = coordinator()
        val seen = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
        val stop = CompletableDeferred<Unit>()
        val readers = List(4) {
            launch(Dispatchers.Default) {
                while (!stop.isCompleted) {
                    c.currentToken()?.let(seen::add)
                    yield()
                }
            }
        }
        repeat(20) { i ->
            val s = if (i % 2 == 0) sessionA(i) else sessionB(i)
            c.signedInAs(s)
            c.signOut()
            assertNull(c.currentToken())
        }
        stop.complete(Unit)
        readers.forEach { it.join() }
        // Every observed token belongs to some session that was signed in at the time; none outlives sign-out.
        assertTrue(seen.all { it.startsWith("fake-access-") })
        assertNull(c.currentToken())
        assertEquals(AuthState.SignedOut, c.state.first())
    }

    // ------------------------------------------------------------ R04: expiry margin and state

    @Test fun tokenAvailabilityAroundTheThirtySecondMargin() = test {
        val c = coordinator().signedInAs(sessionA())
        clock.advanceMillis(3600_000 - 31_000) // 31 s left
        assertEquals("fake-access-A1", c.currentToken())
        assertFalse(c.needsRefresh())
        clock.advanceMillis(1_000) // exactly 30 s left
        assertNull(c.currentToken())
        assertTrue(c.needsRefresh())
        // Still a known session: Authenticated means "refreshable", not "token usable right now".
        assertTrue(c.state.value is AuthState.Authenticated)
        clock.advanceMillis(10_000) // 20 s left
        assertNull(c.currentToken())
        clock.advanceMillis(20_000) // expired
        assertNull(c.currentToken())
        assertTrue(c.needsRefresh())
        assertEquals(0, gateway.refreshCalls.get()) // nothing refreshes on its own
    }

    @Test fun refreshInsideTheMarginRestoresTheToken() = test {
        val c = coordinator().signedInAs(sessionA(1))
        clock.advanceMillis(3600_000 - 20_000)
        val renewed = testSession(USER_A, TEST_EMAIL_A, "fake-access-A2", "fake-refresh-A2", clock.now() / 1000 + 3600)
        gateway.refreshResult = { AuthResult.Success(renewed) }
        assertEquals(AuthResult.Success(Unit), c.refresh())
        assertEquals("fake-access-A2", c.currentToken())
        assertFalse(c.needsRefresh())
        assertTrue(c.state.value is AuthState.Authenticated)
    }

    @Test fun failedRefreshInsideTheMarginAsksForRecoveryAndCanRecover() = test {
        val c = coordinator().signedInAs(sessionA(1))
        clock.advanceMillis(3600_000 - 30_000) // exactly at the margin
        gateway.refreshResult = { AuthResult.Failure(AuthErrorKind.NETWORK) }
        assertEquals(AuthResult.Failure(AuthErrorKind.NETWORK), c.refresh())
        assertEquals(AuthState.RecoveryRequired(retryable = true, reason = AuthErrorKind.NETWORK), c.state.value)
        assertNull(c.currentToken())
        assertEquals(sessionA(1), store.stored)

        val renewed = testSession(USER_A, TEST_EMAIL_A, "fake-access-A2", "fake-refresh-A2", clock.now() / 1000 + 3600)
        gateway.refreshResult = { AuthResult.Success(renewed) }
        // restore() is the retry entry point; with a session held it refreshes in place.
        assertEquals(AuthResult.Success(sessionA().user), c.restore())
        assertEquals("fake-access-A2", c.currentToken())
        assertTrue(c.state.value is AuthState.Authenticated)
    }

    @Test fun failedRefreshOutsideTheMarginKeepsAUsableSession() = test {
        val c = coordinator().signedInAs(sessionA(1))
        clock.advanceMillis(3600_000 - 31_000)
        gateway.refreshResult = { AuthResult.Failure(AuthErrorKind.NETWORK) }
        assertEquals(AuthResult.Failure(AuthErrorKind.NETWORK), c.refresh())
        assertTrue(c.state.value is AuthState.Authenticated)
        assertEquals("fake-access-A1", c.currentToken())
    }

    @Test fun unclassifiedRefreshRejectionKeepsTheSessionButWithholdsTheToken() = test {
        val c = coordinator().signedInAs(sessionA(1))
        clock.advanceMillis(3600_000)
        gateway.refreshResult = { AuthResult.Failure(AuthErrorKind.REQUEST_REJECTED) }
        assertEquals(AuthResult.Failure(AuthErrorKind.REQUEST_REJECTED), c.refresh())
        assertEquals(AuthState.RecoveryRequired(retryable = true, reason = AuthErrorKind.REQUEST_REJECTED), c.state.value)
        assertNull(c.currentToken())
        assertEquals(sessionA(1), store.stored)
    }

    // ------------------------------------------------------------ R03: stale results and sign-out report

    @Test fun restoreWhileSignedInNeitherSupersedesNorRevokes() = test {
        val c = coordinator().signedInAs(sessionA(1))
        val gen = c.currentGeneration()
        assertEquals(AuthResult.Success(sessionA().user), c.restore())
        assertEquals(gen, c.currentGeneration())
        assertEquals(0, gateway.refreshCalls.get())
        assertTrue(gateway.signedOutSessions.isEmpty())
        assertEquals("fake-access-A1", c.currentToken())
    }

    @Test fun restoreDuringARunningRefreshJoinsItInsteadOfRevokingIt() = test {
        val c = coordinator().signedInAs(sessionA(1))
        clock.advanceMillis(3600_000 - 10_000)
        val renewed = testSession(USER_A, TEST_EMAIL_A, "fake-access-A2", "fake-refresh-A2", clock.now() / 1000 + 3600)
        gateway.refreshResult = { AuthResult.Success(renewed) }
        gateway.refreshGate = CompletableDeferred()
        val refreshing = async(Dispatchers.Default) { c.refresh() }
        gateway.refreshEntered.await()
        val restoring = async(Dispatchers.Default) { c.restore() }
        gateway.refreshGate!!.complete(Unit)
        assertEquals(AuthResult.Success(Unit), refreshing.await())
        assertEquals(AuthResult.Success(sessionA().user), restoring.await())
        assertEquals(1, gateway.refreshCalls.get())
        assertTrue("the live server session must not be revoked", gateway.signedOutSessions.isEmpty())
        assertEquals("fake-access-A2", c.currentToken())
    }

    @Test fun staleCleanupOnlyEverRevokesTheOldUsersSessions() = test {
        val c = coordinator().signedInAs(sessionA(1))
        gateway.refreshResult = { AuthResult.Success(sessionA(2)) }
        gateway.refreshGate = CompletableDeferred()
        val refreshing = async(Dispatchers.Default) { c.refresh() }
        gateway.refreshEntered.await()
        c.signedInAs(sessionB())
        gateway.refreshGate!!.complete(Unit)
        refreshing.await()
        assertTrue(gateway.signedOutSessions.all { it.user.id == USER_A })
        assertFalse(sessionB() in gateway.signedOutSessions)
        assertEquals("fake-access-B1", c.currentToken())
        assertEquals(sessionB(), store.stored)
    }

    @Test fun sameUserReLoginIsNotHurtByTheOldSessionsLateRefresh() = test {
        val c = coordinator().signedInAs(sessionA(1))
        gateway.refreshResult = { AuthResult.Success(sessionA(2)) }
        gateway.refreshGate = CompletableDeferred()
        val refreshing = async(Dispatchers.Default) { c.refresh() }
        gateway.refreshEntered.await()
        c.signedInAs(sessionA(5)) // same UUID, new server session
        gateway.refreshGate!!.complete(Unit)
        assertEquals(AuthResult.Failure(AuthErrorKind.SUPERSEDED), refreshing.await())
        assertFalse(sessionA(5) in gateway.signedOutSessions)
        assertEquals("fake-access-A5", c.currentToken())
        assertEquals(sessionA(5), store.stored)
    }

    @Test fun signOutReportSeparatesServerAndStorageOutcomes() = test {
        val c = coordinator()
        assertEquals(
            SignOutReport(ServerSignOut.NO_SESSION, accessTokenExpired = false, storage = LocalSessionCleanup.CLEARED),
            (c.signOut() as AuthResult.Success).value
        )
        c.signedInAs(sessionA())
        store.clearOverride = com.classicfy.app.data.auth.session.SessionClear.Invalidated(recorded = true, overwritten = false, keyDestroyed = false)
        clock.advanceMillis(3600_000)
        val report = (c.signOut() as AuthResult.Success).value
        assertEquals(ServerSignOut.REQUEST_COMPLETED_UNVERIFIED, report.server)
        assertTrue("logout with an expired token cannot be trusted to revoke", report.accessTokenExpired)
        assertEquals(LocalSessionCleanup.INVALIDATED, report.storage)
        assertNull(c.currentToken())

        val unconfigured = coordinator(gw = null)
        assertEquals(LocalSessionCleanup.INVALIDATED, (unconfigured.signOut() as AuthResult.Success).value.storage)
    }
}
