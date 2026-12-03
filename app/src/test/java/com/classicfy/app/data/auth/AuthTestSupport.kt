package com.classicfy.app.data.auth

import com.classicfy.app.data.auth.session.SessionCipher
import com.classicfy.app.data.auth.session.SessionClear
import com.classicfy.app.data.auth.session.SessionCryptoException
import com.classicfy.app.data.auth.session.SessionKeyUnavailableException
import com.classicfy.app.data.auth.session.SessionLoad
import com.classicfy.app.data.auth.session.SessionSave
import com.classicfy.app.data.auth.session.SessionStore
import com.classicfy.app.data.auth.session.SessionStoreProblem
import kotlinx.coroutines.CompletableDeferred
import java.security.SecureRandom
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/* All identifiers, emails and tokens in these tests are made up. */

const val USER_A = "aaaaaaaa-1111-4111-8111-111111111111"
const val USER_B = "bbbbbbbb-2222-4222-8222-222222222222"
const val TEST_EMAIL_A = "a.listener@example.test"
const val TEST_EMAIL_B = "b.listener@example.test"
const val TEST_PASSWORD = "fake-password-123"

/** A controllable wall clock, in milliseconds. */
class TestClock(start: Long = 1_800_000_000_000L) {
    private val now = AtomicLong(start)
    fun now(): Long = now.get()
    fun advanceMillis(ms: Long) { now.addAndGet(ms) }
}

fun testSession(
    userId: String = USER_A,
    email: String? = TEST_EMAIL_A,
    access: String = "fake-access-1",
    refresh: String = "fake-refresh-1",
    expiresAtSeconds: Long = 1_800_000_000L + 3600
) = AuthSession(AuthUser(userId, email), access, refresh, expiresAtSeconds)

/**
 * Scripted [AuthGateway]. Each call can be answered right away or held on a gate, so tests can
 * interleave operations deterministically without sleeping.
 */
class FakeAuthGateway : AuthGateway {
    var signInResult: (String) -> AuthResult<AuthSession> = { AuthResult.Failure(AuthErrorKind.INVALID_CREDENTIALS) }
    var signUpResult: (String) -> AuthResult<SignUpOutcome> = { AuthResult.Success(SignUpOutcome.ConfirmationRequired) }
    var refreshResult: (String) -> AuthResult<AuthSession> = { AuthResult.Failure(AuthErrorKind.SESSION_REJECTED) }
    var signOutResult: (AuthSession) -> AuthResult<Unit> = { AuthResult.Success(Unit) }

    /** When set, the next matching call suspends until the gate completes. */
    @Volatile var signInGate: CompletableDeferred<Unit>? = null
    @Volatile var refreshGate: CompletableDeferred<Unit>? = null
    @Volatile var signOutGate: CompletableDeferred<Unit>? = null
    /** Completed when a call reaches its gate. */
    val signInEntered = CompletableDeferred<Unit>()
    val refreshEntered = CompletableDeferred<Unit>()
    val signOutEntered = CompletableDeferred<Unit>()

    val signInCalls = AtomicInteger()
    val signUpCalls = AtomicInteger()
    val refreshCalls = AtomicInteger()
    val refreshTokensSeen = CopyOnWriteArrayList<String>()
    val signedOutSessions = CopyOnWriteArrayList<AuthSession>()

    override suspend fun signUp(email: String, password: String): AuthResult<SignUpOutcome> {
        signUpCalls.incrementAndGet()
        return signUpResult(email)
    }

    override suspend fun signIn(email: String, password: String): AuthResult<AuthSession> {
        signInCalls.incrementAndGet()
        signInEntered.complete(Unit)
        signInGate?.await()
        return signInResult(email)
    }

    override suspend fun refresh(refreshToken: String): AuthResult<AuthSession> {
        refreshCalls.incrementAndGet()
        refreshTokensSeen += refreshToken
        refreshEntered.complete(Unit)
        refreshGate?.await()
        return refreshResult(refreshToken)
    }

    override suspend fun fetchUser(accessToken: String): AuthResult<AuthUser> =
        AuthResult.Failure(AuthErrorKind.UNEXPECTED_RESPONSE)

    override suspend fun signOut(session: AuthSession): AuthResult<Unit> {
        signedOutSessions += session
        signOutEntered.complete(Unit)
        signOutGate?.await()
        return signOutResult(session)
    }
}

/** In-memory [SessionStore] with switchable failures and call counters. */
class FakeSessionStore(initial: AuthSession? = null) : SessionStore {
    @Volatile var stored: AuthSession? = initial
    @Volatile var loadOverride: SessionLoad? = null
    @Volatile var failSave = false
    @Volatile var failClear = false
    /** When set, clear() keeps the session and returns this (e.g. an Invalidated outcome). */
    @Volatile var clearOverride: SessionClear? = null
    val loads = AtomicInteger()
    val saves = AtomicInteger()
    val clears = AtomicInteger()

    override fun load(): SessionLoad {
        loads.incrementAndGet()
        loadOverride?.let { return it }
        return stored?.let { SessionLoad.Loaded(it) } ?: SessionLoad.None
    }

    override fun save(session: AuthSession): SessionSave {
        saves.incrementAndGet()
        if (failSave) return SessionSave.Failed(SessionStoreProblem.WRITE_FAILED)
        stored = session
        return SessionSave.Saved
    }

    override fun clear(): SessionClear {
        clears.incrementAndGet()
        clearOverride?.let { return it }
        if (failClear) return SessionClear.Failed(SessionStoreProblem.DELETE_FAILED)
        stored = null
        loadOverride = null
        return SessionClear.Cleared
    }
}

/**
 * The same AES-256-GCM construction as the Keystore cipher, with a key held in memory, so the
 * store's file handling can be tested on the JVM.
 */
class JcaTestCipher : SessionCipher {
    @Volatile private var key: SecretKey? = null
    private val random = SecureRandom()
    @Volatile var failEncrypt = false
    @Volatile var failDecryptTransiently = false
    @Volatile var failDestroy = false
    val ivs = CopyOnWriteArrayList<ByteArray>()

    override fun encrypt(plaintext: ByteArray, aad: ByteArray): SessionCipher.Sealed {
        if (failEncrypt) throw SessionCryptoException()
        val k = key ?: KeyGenerator.getInstance("AES").apply { init(256) }.generateKey().also { key = it }
        val iv = ByteArray(12).also(random::nextBytes)
        ivs += iv
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, iv))
        cipher.updateAAD(aad)
        return SessionCipher.Sealed(iv, cipher.doFinal(plaintext))
    }

    override fun decrypt(iv: ByteArray, ciphertext: ByteArray, aad: ByteArray): ByteArray {
        if (failDecryptTransiently) throw SessionCryptoException()
        val k = key ?: throw SessionKeyUnavailableException()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, iv))
        cipher.updateAAD(aad)
        return cipher.doFinal(ciphertext)
    }

    override fun hasKey(): Boolean = key != null

    override fun destroyKey() {
        if (failDestroy) throw SessionCryptoException()
        key = null
    }
}
