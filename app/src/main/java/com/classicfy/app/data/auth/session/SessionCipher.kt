package com.classicfy.app.data.auth.session

import java.security.GeneralSecurityException

/**
 * Authenticated encryption for the session file. Production uses [KeystoreAesGcmCipher]; JVM tests
 * use a plain javax.crypto AES-GCM cipher so the file logic runs without Android.
 */
interface SessionCipher {
    /** A fresh IV for every call; [aad] is authenticated but not stored. */
    @Throws(GeneralSecurityException::class)
    fun encrypt(plaintext: ByteArray, aad: ByteArray): Sealed

    /**
     * @throws javax.crypto.AEADBadTagException when the data or [aad] was changed.
     * @throws SessionKeyUnavailableException when the key is gone or permanently invalid.
     */
    @Throws(GeneralSecurityException::class)
    fun decrypt(iv: ByteArray, ciphertext: ByteArray, aad: ByteArray): ByteArray

    /** Whether a key exists at all. Without one, no stored file can ever be decrypted. */
    @Throws(GeneralSecurityException::class)
    fun hasKey(): Boolean

    /** Deletes the key, which makes every file it encrypted unreadable (crypto-shredding). */
    @Throws(GeneralSecurityException::class)
    fun destroyKey()

    class Sealed(val iv: ByteArray, val ciphertext: ByteArray)
}

/** The key is missing or can never be used again (for example invalidated by the system). */
class SessionKeyUnavailableException : GeneralSecurityException("Session key unavailable")

/** A crypto provider failure that may be temporary. Carries no data. */
class SessionCryptoException : GeneralSecurityException("Session crypto operation failed")
