package com.classicfy.app.session

import com.classicfy.app.data.auth.AuthErrorKind
import com.classicfy.app.data.auth.AuthResult
import com.classicfy.app.data.auth.AuthSession
import com.classicfy.app.data.auth.FakeAuthGateway
import com.classicfy.app.data.auth.FakeSessionStore
import com.classicfy.app.data.auth.LocalSessionCleanup
import com.classicfy.app.data.auth.TEST_EMAIL_A
import com.classicfy.app.data.auth.TEST_EMAIL_B
import com.classicfy.app.data.auth.TEST_PASSWORD
import com.classicfy.app.data.auth.TestClock
import com.classicfy.app.data.auth.USER_A
import com.classicfy.app.data.auth.USER_B
import com.classicfy.app.data.auth.testSession
import com.classicfy.app.data.remote.api.ClassicFyApi
import com.classicfy.app.data.remote.auth.SessionBinding
import com.classicfy.app.data.remote.dto.CompositionPageDto
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.dto.HealthResponseDto
import com.classicfy.app.data.remote.dto.NicknameUpdateDto
import com.classicfy.app.data.remote.dto.UserProfileDto
import com.classicfy.app.data.remote.result.ApiError
import com.classicfy.app.data.remote.result.ApiResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.util.concurrent.CopyOnWriteArrayList
import com.classicfy.app.data.auth.SignUpOutcome as GatewaySignUp

/**
 * STEP 6: the app's entry gate over the real AuthSessionCoordinator and UserProfileCoordinator,
 * with fakes of the existing AuthGateway, SessionStore and ClassicFyApi interfaces.
 */
class ClassicFyAppSessionTest {
    private val clock = TestClock()
    private val gateway = FakeAuthGateway()
    private val store = FakeSessionStore()
    private val api = FakeProfileApi()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val app = ClassicFyAppSession.forTesting(gateway, store, api, scope, clock::now)
    private val expiry = clock.now() / 1000 + 3600

    @After fun tearDown() = scope.cancel()

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(10_000) { block() } }

    private fun sessionA(n: Int = 1) = testSession(USER_A, TEST_EMAIL_A, "fake-access-A$n", "fake-refresh-A$n", expiry)
    private fun sessionB(n: Int = 1) = testSession(USER_B, TEST_EMAIL_B, "fake-access-B$n", "fake-refresh-B$n", expiry)

    private suspend fun started() {
        app.start()
        app.restoreFinished.first { it }
    }

    private suspend fun signIn(session: AuthSession): SignInOutcome {
        gateway.signInResult = { AuthResult.Success(session) }
        return app.signIn(session.user.email!!, TEST_PASSWORD)
    }

    private suspend fun ready(): AppGate.Ready {
        app.prepareProfile()
        return app.gate() as AppGate.Ready
    }

    // ---------------------------------------------------------------- configuration and restore

    @Test fun unconfiguredBuildShowsAConfigurationErrorAndNeverFallsBackToAMock() = test {
        val unconfigured = ClassicFyAppSession.unconfigured(scope)
        unconfigured.start()
        assertSame(AppGate.ConfigurationError, unconfigured.gate())
        assertEquals(SignInOutcome.Failed(AuthErrorKind.CONFIGURATION), unconfigured.signIn(TEST_EMAIL_A, TEST_PASSWORD))
        assertSame(AppGate.ConfigurationError, unconfigured.gate())
    }

    @Test fun nothingStoredOpensTheLogin() = test {
        assertSame("protected screens wait for the restore", AppGate.Starting, app.gate())
        started()
        assertSame(AppGate.SignedOut, app.gate())
    }

    @Test fun restoredSessionInitializesTheProfileOnceAndEntersWithoutAGet() = test {
        store.stored = sessionA(1)
        gateway.refreshResult = { AuthResult.Success(sessionA(2)) }
        started()
        assertSame("authenticated is not yet profile-ready", AppGate.PreparingProfile, app.gate())
        val gate = ready()
        assertEquals(USER_A, gate.user.id)
        assertEquals(USER_A, gate.profile.userID)
        assertEquals(listOf("initialize"), api.calls.toList())
    }

    @Test fun transientRestoreFailureKeepsTheStoredSessionForARetry() = test {
        store.stored = sessionA(1)
        gateway.refreshResult = { AuthResult.Failure(AuthErrorKind.NETWORK) }
        started()
        assertSame(AppGate.RestoreFailed, app.gate())
        assertNotNull(store.stored)
        gateway.refreshResult = { AuthResult.Success(sessionA(2)) }
        app.retryRestore()
        assertSame(AppGate.PreparingProfile, app.gate())
    }

    // ---------------------------------------------------------------- sign-in and sign-up

    @Test fun signInLeadsToTheServiceOnlyAfterTheProfileIsReady() = test {
        started()
        assertEquals(SignInOutcome.Success, signIn(sessionA()))
        assertSame(AppGate.PreparingProfile, app.gate())
        assertEquals(USER_A, ready().profile.userID)
    }

    @Test fun failedSignInStaysOnTheLogin() = test {
        started()
        gateway.signInResult = { AuthResult.Failure(AuthErrorKind.INVALID_CREDENTIALS) }
        assertEquals(SignInOutcome.Failed(AuthErrorKind.INVALID_CREDENTIALS), app.signIn(TEST_EMAIL_A, TEST_PASSWORD))
        assertSame(AppGate.SignedOut, app.gate())
        app.prepareProfile()
        assertTrue("no Backend call without a session", api.calls.isEmpty())
    }

    @Test fun signUpWithAnImmediateSessionSavesTheTypedNicknameOnANewProfile() = test {
        started()
        gateway.signUpResult = { AuthResult.Success(GatewaySignUp.SignedIn(sessionA())) }
        assertEquals(SignUpOutcome.SignedIn, app.signUp(TEST_EMAIL_A, TEST_PASSWORD, "  바흐 🎻 "))
        assertEquals("바흐 🎻", ready().profile.nickname)
        assertEquals(listOf("initialize", "patch"), api.calls.toList())
    }

    @Test fun signUpNeverOverwritesAnExistingNickname() = test {
        started()
        api.nicknames[USER_A] = "Existing"
        gateway.signUpResult = { AuthResult.Success(GatewaySignUp.SignedIn(sessionA())) }
        app.signUp(TEST_EMAIL_A, TEST_PASSWORD, "New")
        assertEquals("Existing", ready().profile.nickname)
        assertEquals(listOf("initialize"), api.calls.toList())
    }

    @Test fun confirmationRequiredStaysSignedOutAndUsesTheNicknameOnlyForThatEmail() = test {
        started()
        gateway.signUpResult = { AuthResult.Success(GatewaySignUp.ConfirmationRequired) }
        assertEquals(SignUpOutcome.ConfirmationRequired, app.signUp(TEST_EMAIL_A, TEST_PASSWORD, "Mozart"))
        assertSame(AppGate.SignedOut, app.gate())

        signIn(sessionB())
        assertNull("another account never gets it", ready().profile.nickname)
        signIn(sessionA()) // the coordinator signs B out first
        assertEquals("Mozart", ready().profile.nickname)
    }

    // ---------------------------------------------------------------- profile

    @Test fun profileFailureKeepsTheSessionAndCanBeRetried() = test {
        started()
        signIn(sessionA())
        api.failStatus = 503
        app.prepareProfile()
        val failed = app.gate() as AppGate.ProfileFailed
        assertTrue(failed.error is ApiError.ServiceUnavailable)
        assertEquals("fake-access-A1", app.auth!!.currentToken())
        assertNotNull("a Backend outage does not delete the session", store.stored)
        api.failStatus = null
        app.requestProfile()
        withTimeout(5_000) { while (app.gate() !is AppGate.Ready) delay(10) }
    }

    @Test fun nicknameUpdateShowsTheReturnedProfileAndAFailureKeepsTheOldOne() = test {
        started()
        signIn(sessionA())
        ready()
        assertTrue(app.updateNickname("Chopin") is ApiResult.Success)
        assertEquals("Chopin", (app.gate() as AppGate.Ready).profile.nickname)
        api.failStatus = 500
        assertTrue(app.updateNickname("Liszt") is ApiResult.Failure)
        assertEquals("Chopin", (app.gate() as AppGate.Ready).profile.nickname)
    }

    // ---------------------------------------------------------------- isolation and sign-out

    @Test fun userSwitchNeverShowsThePreviousProfile() = test {
        started()
        signIn(sessionA())
        ready()
        signIn(sessionB())
        assertSame("A's profile must not be shown for B", AppGate.PreparingProfile, app.gate())
        assertEquals(USER_B, ready().profile.userID)
    }

    @Test fun signingInAgainAsTheSameUserIsANewSession() = test {
        started()
        signIn(sessionA(1))
        val first = ready()
        app.signOut()
        signIn(sessionA(2))
        assertSame(AppGate.PreparingProfile, app.gate())
        val second = ready()
        assertEquals(first.user.id, second.user.id)
        assertTrue(second.generation != first.generation)
    }

    @Test fun signOutClosesTheServiceBeforeTheServerAnswers() = test {
        started()
        signIn(sessionA())
        ready()
        gateway.signOutGate = CompletableDeferred()
        val pending = scope.async { app.signOut() }
        gateway.signOutEntered.await()
        assertSame(AppGate.SignedOut, app.gate())
        gateway.signOutGate!!.complete(Unit)
        assertEquals(LocalSessionCleanup.CLEARED, pending.await()!!.storage)
        assertEquals(false, app.cleanupIncomplete.value)
    }

    @Test fun incompleteLocalCleanupIsReportedAndNotShownAsANormalSignOut() = test {
        started()
        signIn(sessionA())
        ready()
        store.failClear = true
        val report = app.signOut()!!
        assertEquals(LocalSessionCleanup.NOT_GUARANTEED, report.storage)
        assertTrue(app.cleanupIncomplete.value)
        assertSame(AppGate.SignedOut, app.gate())
        store.failClear = false
        assertEquals(LocalSessionCleanup.CLEARED, app.signOut()!!.storage)
        assertEquals(false, app.cleanupIncomplete.value)
    }

    /** Backend profile fake: one profile per user, created by initialize. */
    private class FakeProfileApi : ClassicFyApi {
        val nicknames = java.util.Collections.synchronizedMap(HashMap<String, String?>())
        val calls = CopyOnWriteArrayList<String>()
        @Volatile var failStatus: Int? = null

        private fun maybeFail() {
            failStatus?.let { throw HttpException(Response.error<Any>(it, "{}".toResponseBody())) }
        }

        private fun profile(userId: String) =
            UserProfileDto(userId, nicknames[userId], listOf(0, 0, 0), null)

        override suspend fun health(): HealthResponseDto = error("not used")
        override suspend fun compositions(
            query: String?, eraGroup: EraGroupDto?, limit: Int?, offset: Int?, binding: SessionBinding?
        ): CompositionPageDto = error("not used")
        override suspend fun composition(compositionId: String, binding: SessionBinding?) =
            error("not used")
        override suspend fun compositionPerformances(compositionId: String, binding: SessionBinding?) =
            error("not used")
        override suspend fun compositionRecommendations(compositionId: String, binding: SessionBinding?) =
            error("not used")
        override suspend fun performance(performanceId: String, binding: SessionBinding?) =
            error("not used")

        override suspend fun initializeMyProfile(binding: SessionBinding): UserProfileDto {
            calls += "initialize"
            maybeFail()
            if (!nicknames.containsKey(binding.userId)) nicknames[binding.userId] = null
            return profile(binding.userId)
        }

        override suspend fun myProfile(binding: SessionBinding): UserProfileDto {
            calls += "get"
            maybeFail()
            return profile(binding.userId)
        }

        override suspend fun updateMyNickname(body: NicknameUpdateDto, binding: SessionBinding): UserProfileDto {
            calls += "patch"
            maybeFail()
            nicknames[binding.userId] = body.nickname
            return profile(binding.userId)
        }

        override suspend fun putLike(performanceId: String, binding: SessionBinding) =
            error("not used in session tests")
        override suspend fun deleteLike(performanceId: String, binding: SessionBinding) =
            error("not used in session tests")
        override suspend fun myLikes(binding: SessionBinding) = error("not used in session tests")
        override suspend fun coldStartStatus(binding: SessionBinding) = error("not used in session tests")
        override suspend fun submitColdStartSelection(
            eraGroup: String, body: com.classicfy.app.data.remote.dto.ColdStartSelectionDto, binding: SessionBinding
        ) = error("not used in session tests")
    }
}
