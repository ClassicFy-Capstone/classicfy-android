package com.classicfy.app.data.auth.session

import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.KeyGenParameterSpec
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AES-256-GCM with a non-exportable key in the Android Keystore. The Keystore picks a random
 * 12-byte IV for every encryption (randomized encryption is required), so the app never chooses
 * or reuses one. The key never leaves the device: a backed-up or copied session file cannot be
 * decrypted anywhere else.
 *
 * Not used in JVM tests (they need a device). An instrumented test exercises it; see
 * `KeystoreAesGcmCipherTest` in androidTest.
 */
class KeystoreAesGcmCipher(private val alias: String = DEFAULT_ALIAS) : SessionCipher {

    override fun encrypt(plaintext: ByteArray, aad: ByteArray): SessionCipher.Sealed = guarded {
        val key = existingKey() ?: createKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        try {
            cipher.init(Cipher.ENCRYPT_MODE, key)
        } catch (e: KeyPermanentlyInvalidatedException) {
            // An invalidated key cannot encrypt again. Replace it; files under the old key were
            // already unreadable.
            destroyKey()
            cipher.init(Cipher.ENCRYPT_MODE, createKey())
        }
        cipher.updateAAD(aad)
        val ciphertext = cipher.doFinal(plaintext)
        SessionCipher.Sealed(cipher.iv.copyOf(), ciphertext)
    }

    override fun decrypt(iv: ByteArray, ciphertext: ByteArray, aad: ByteArray): ByteArray = guarded {
        val key = existingKey() ?: throw SessionKeyUnavailableException()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        try {
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        } catch (e: KeyPermanentlyInvalidatedException) {
            throw SessionKeyUnavailableException()
        }
        cipher.updateAAD(aad)
        cipher.doFinal(ciphertext)
    }

    override fun hasKey(): Boolean = guarded { keyStore().containsAlias(alias) }

    override fun destroyKey() = guarded {
        val store = keyStore()
        if (store.containsAlias(alias)) store.deleteEntry(alias)
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun existingKey(): SecretKey? = (keyStore().getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.secretKey

    private fun createKey(): SecretKey {
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            .apply { init(spec) }
            .generateKey()
    }

    /**
     * Keystore failures surface as checked GeneralSecurityExceptions, a few as ProviderException
     * (unchecked). Both become a [GeneralSecurityException] without the original message.
     */
    private inline fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (e: AEADBadTagException) {
        throw e
    } catch (e: SessionKeyUnavailableException) {
        throw e
    } catch (e: KeyPermanentlyInvalidatedException) {
        throw SessionKeyUnavailableException()
    } catch (e: InvalidKeyException) {
        throw SessionKeyUnavailableException()
    } catch (e: GeneralSecurityException) {
        throw SessionCryptoException()
    } catch (e: ProviderException) {
        throw SessionCryptoException()
    } catch (e: java.io.IOException) {
        // KeyStore.load can fail with an I/O error.
        throw SessionCryptoException()
    }

    companion object {
        const val DEFAULT_ALIAS = "classicfy.auth.session.v1"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val TAG_BITS = 128
    }
}
