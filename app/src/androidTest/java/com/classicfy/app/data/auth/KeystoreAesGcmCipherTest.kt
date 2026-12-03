package com.classicfy.app.data.auth

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.classicfy.app.data.auth.session.KeystoreAesGcmCipher
import com.classicfy.app.data.auth.session.SessionKeyUnavailableException
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.AEADBadTagException

/**
 * Exercises the real Android Keystore key. Needs a device or emulator, so in Android step 3 STEP 4
 * it is compiled but not run. Uses its own alias so it never touches the app's session key.
 */
@RunWith(AndroidJUnit4::class)
class KeystoreAesGcmCipherTest {
    private val cipher = KeystoreAesGcmCipher(alias = "classicfy.auth.session.instrumented-test")
    private val aad = "classicfy-session|v1|https://abcdefghij.supabase.co".encodeToByteArray()
    private val plaintext = """{"at":"fake-access-1","rt":"fake-refresh-1"}""".encodeToByteArray()

    @After fun tearDown() = cipher.destroyKey()

    @Test fun roundTripWithAFreshIvEachTime() {
        val first = cipher.encrypt(plaintext, aad)
        val second = cipher.encrypt(plaintext, aad)
        assertEquals(12, first.iv.size)
        assertFalse(first.iv.contentEquals(second.iv))
        assertFalse(first.ciphertext.contentEquals(second.ciphertext))
        assertArrayEquals(plaintext, cipher.decrypt(first.iv, first.ciphertext, aad))
        assertTrue(cipher.hasKey())
    }

    @Test fun tamperedCiphertextOrWrongAadFails() {
        val sealed = cipher.encrypt(plaintext, aad)
        val tampered = sealed.ciphertext.copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() }
        assertThrows(AEADBadTagException::class.java) { cipher.decrypt(sealed.iv, tampered, aad) }
        assertThrows(AEADBadTagException::class.java) {
            cipher.decrypt(sealed.iv, sealed.ciphertext, "classicfy-session|v1|https://other.example.com".encodeToByteArray())
        }
    }

    @Test fun destroyedKeyMakesOldDataUnreadable() {
        val sealed = cipher.encrypt(plaintext, aad)
        cipher.destroyKey()
        assertFalse(cipher.hasKey())
        assertThrows(SessionKeyUnavailableException::class.java) { cipher.decrypt(sealed.iv, sealed.ciphertext, aad) }
    }
}
