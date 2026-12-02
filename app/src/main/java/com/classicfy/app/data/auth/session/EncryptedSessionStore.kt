package com.classicfy.app.data.auth.session

import android.content.Context
import com.classicfy.app.data.auth.AuthSession
import com.classicfy.app.data.auth.AuthUser
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.MessageDigest
import javax.crypto.AEADBadTagException

/**
 * One encrypted session file per Supabase project, in the app's no-backup directory.
 *
 * File layout (version 1):
 * ```
 * "CFS1" | version (1 byte) | IV length (1 byte) | IV | AES-GCM ciphertext with 16-byte tag
 * ```
 * The associated data binds the ciphertext to the format version and the Supabase origin, so a
 * file from another project (or another build's project) fails authentication instead of
 * restoring a foreign session. The file name is derived from the origin too.
 *
 * There is no plaintext fallback: if encryption fails, nothing is written. Passwords are never
 * stored; only the two tokens, their expiry and the user's id and email.
 */
class EncryptedSessionStore(
    directory: File,
    private val origin: String,
    private val cipher: SessionCipher,
    private val io: SessionFileIo = DefaultSessionFileIo
) : SessionStore {

    val file: File = File(directory, fileNameFor(origin))
    private val aad: ByteArray = "classicfy-session|v$VERSION|$origin".encodeToByteArray()

    override fun load(): SessionLoad {
        if (!io.exists(file)) return SessionLoad.None
        val bytes = try {
            if (io.size(file) > MAX_FILE_BYTES) return SessionLoad.Corrupt(SessionStoreProblem.TOO_LARGE)
            io.read(file)
        } catch (e: IOException) {
            return SessionLoad.Unavailable(SessionStoreProblem.READ_FAILED)
        }
        if (bytes.size > MAX_FILE_BYTES) return SessionLoad.Corrupt(SessionStoreProblem.TOO_LARGE)

        // A sign-out that could not delete the file left one of two durable marks: the file
        // overwritten with REVOKED_MARKER, or its fingerprint in the revocation record.
        if (bytes.startsWith(REVOKED_MARKER)) return SessionLoad.Corrupt(SessionStoreProblem.REVOKED)
        when (val record = readRevocations()) {
            Revocations.Unreadable -> return SessionLoad.Unavailable(SessionStoreProblem.READ_FAILED)
            is Revocations.Known -> if (record.covers(fingerprint(bytes))) {
                return SessionLoad.Corrupt(SessionStoreProblem.REVOKED)
            }
        }

        val header = parseHeader(bytes) ?: return SessionLoad.Corrupt(SessionStoreProblem.BAD_FORMAT)
        if (header.version != VERSION) return SessionLoad.Corrupt(SessionStoreProblem.UNSUPPORTED_VERSION)

        val plaintext = try {
            if (!cipher.hasKey()) return SessionLoad.Corrupt(SessionStoreProblem.KEY_MISSING)
            cipher.decrypt(header.iv, header.ciphertext, aad)
        } catch (e: AEADBadTagException) {
            return SessionLoad.Corrupt(SessionStoreProblem.TAG_MISMATCH)
        } catch (e: SessionKeyUnavailableException) {
            return SessionLoad.Corrupt(SessionStoreProblem.KEY_MISSING)
        } catch (e: GeneralSecurityException) {
            return SessionLoad.Unavailable(SessionStoreProblem.DECRYPT_FAILED)
        }
        try {
            val payload = try {
                PAYLOAD_JSON.decodeFromString(Payload.serializer(), plaintext.decodeToString(throwOnInvalidSequence = true))
            } catch (e: SerializationException) {
                return SessionLoad.Corrupt(SessionStoreProblem.BAD_PAYLOAD)
            } catch (e: CharacterCodingException) {
                return SessionLoad.Corrupt(SessionStoreProblem.BAD_PAYLOAD)
            } catch (e: IllegalArgumentException) {
                return SessionLoad.Corrupt(SessionStoreProblem.BAD_PAYLOAD)
            }
            // Already covered by the AAD; checked again so a payload can never cross projects.
            if (payload.origin != origin) return SessionLoad.Corrupt(SessionStoreProblem.WRONG_ORIGIN)
            if (!AuthSession.isWellFormed(payload.userId, payload.accessToken, payload.refreshToken) ||
                payload.expiresAt <= 0
            ) {
                return SessionLoad.Corrupt(SessionStoreProblem.BAD_PAYLOAD)
            }
            return SessionLoad.Loaded(
                AuthSession(
                    user = AuthUser(payload.userId, payload.email),
                    accessToken = payload.accessToken,
                    refreshToken = payload.refreshToken,
                    expiresAtEpochSeconds = payload.expiresAt
                )
            )
        } finally {
            plaintext.fill(0)
        }
    }

    override fun save(session: AuthSession): SessionSave {
        val payload = Payload(
            origin = origin, userId = session.user.id, email = session.user.email,
            accessToken = session.accessToken, refreshToken = session.refreshToken,
            expiresAt = session.expiresAtEpochSeconds
        )
        val plaintext = PAYLOAD_JSON.encodeToString(Payload.serializer(), payload).encodeToByteArray()
        val sealed = try {
            cipher.encrypt(plaintext, aad)
        } catch (e: GeneralSecurityException) {
            return SessionSave.Failed(SessionStoreProblem.ENCRYPT_FAILED)
        } finally {
            plaintext.fill(0)
        }
        if (sealed.iv.size !in 1..255) return SessionSave.Failed(SessionStoreProblem.ENCRYPT_FAILED)
        val bytes = ByteBuffer.allocate(MAGIC.size + 2 + sealed.iv.size + sealed.ciphertext.size)
            .put(MAGIC).put(VERSION.toByte()).put(sealed.iv.size.toByte())
            .put(sealed.iv).put(sealed.ciphertext)
            .array()
        if (bytes.size > MAX_FILE_BYTES) return SessionSave.Failed(SessionStoreProblem.TOO_LARGE)
        try {
            io.writeAtomically(file, bytes)
        } catch (e: IOException) {
            return SessionSave.Failed(SessionStoreProblem.WRITE_FAILED)
        }
        // Fingerprint entries never match the new file (fresh IV), so they can stay. A wildcard
        // entry would block it; it may go now because the revoked file was just replaced. If that
        // removal fails, the new session is refused on the next start: safe, merely inconvenient.
        val record = readRevocations()
        if (record is Revocations.Known && record.wildcard) io.delete(revocationFile)
        return SessionSave.Saved
    }

    /**
     * Removes the session. If the file cannot be deleted, every durable measure is tried so that
     * no later process restores it, and the result says which ones worked. The revocation record
     * is only ever removed after the session file is confirmed gone.
     */
    override fun clear(): SessionClear {
        val fingerprint = try {
            if (io.exists(file)) fingerprint(io.read(file)) else null
        } catch (e: IOException) {
            null
        }
        if (io.delete(file)) {
            // No session file left, so the record has nothing to protect.
            if (io.exists(revocationFile)) io.delete(revocationFile)
            return SessionClear.Cleared
        }
        val recorded = recordRevocation(fingerprint ?: WILDCARD)
        val overwritten = try {
            io.overwriteInPlace(file, REVOKED_MARKER)
            true
        } catch (e: IOException) {
            false
        }
        val keyDestroyed = try {
            cipher.destroyKey()
            true
        } catch (e: GeneralSecurityException) {
            false
        }
        return if (recorded || overwritten || keyDestroyed) {
            SessionClear.Invalidated(recorded = recorded, overwritten = overwritten, keyDestroyed = keyDestroyed)
        } else {
            SessionClear.Failed(SessionStoreProblem.DELETE_FAILED)
        }
    }

    // ---------------------------------------------------------------- revocation record

    /**
     * A small plain-text file next to the session file: one SHA-256 fingerprint (hex) of a revoked
     * session file per line, or `*` for "whatever session file is there now". It holds no secret:
     * the fingerprint is of ciphertext.
     */
    val revocationFile: File = File(directory, file.name + ".revoked")

    private sealed interface Revocations {
        data object Unreadable : Revocations
        class Known(val fingerprints: Set<String>, val wildcard: Boolean) : Revocations {
            fun covers(fingerprint: String) = wildcard || fingerprint in fingerprints
        }
    }

    private fun readRevocations(): Revocations {
        if (!io.exists(revocationFile)) return Revocations.Known(emptySet(), wildcard = false)
        val text = try {
            if (io.size(revocationFile) > MAX_REVOCATION_BYTES) return Revocations.Known(emptySet(), wildcard = true)
            io.read(revocationFile).decodeToString()
        } catch (e: IOException) {
            return Revocations.Unreadable
        }
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        // Anything not understood fails closed, like a wildcard.
        val malformed = lines.any { it != WILDCARD && !FINGERPRINT.matches(it) }
        return Revocations.Known(lines.filter { it != WILDCARD }.toSet(), wildcard = malformed || WILDCARD in lines)
    }

    private fun recordRevocation(entry: String): Boolean {
        val existing = (readRevocations() as? Revocations.Known)
            ?.let { it.fingerprints + if (it.wildcard) setOf(WILDCARD) else emptySet() }
            .orEmpty()
        val entries = (existing + entry).toList().takeLast(MAX_REVOCATIONS)
        return try {
            io.writeAtomically(revocationFile, entries.joinToString("\n", postfix = "\n").encodeToByteArray())
            true
        } catch (e: IOException) {
            false
        }
    }

    private fun fingerprint(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun ByteArray.startsWith(prefix: ByteArray): Boolean =
        size >= prefix.size && copyOfRange(0, prefix.size).contentEquals(prefix)

    private class Header(val version: Int, val iv: ByteArray, val ciphertext: ByteArray)

    private fun parseHeader(bytes: ByteArray): Header? {
        if (bytes.size < MAGIC.size + 2) return null
        if (!bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) return null
        val version = bytes[MAGIC.size].toInt() and 0xFF
        val ivLength = bytes[MAGIC.size + 1].toInt() and 0xFF
        if (ivLength != GCM_IV_BYTES) return null
        val ivStart = MAGIC.size + 2
        val ctStart = ivStart + ivLength
        if (bytes.size < ctStart + GCM_TAG_BYTES + 1) return null
        return Header(version, bytes.copyOfRange(ivStart, ctStart), bytes.copyOfRange(ctStart, bytes.size))
    }

    @Serializable
    private class Payload(
        @SerialName("origin") val origin: String,
        @SerialName("uid") val userId: String,
        @SerialName("email") val email: String? = null,
        @SerialName("at") val accessToken: String,
        @SerialName("rt") val refreshToken: String,
        @SerialName("exp") val expiresAt: Long
    ) {
        override fun toString(): String = "Payload(<redacted>)"
    }

    companion object {
        const val VERSION = 1
        const val MAX_FILE_BYTES = 64 * 1024
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BYTES = 16
        private val MAGIC = "CFS1".encodeToByteArray()
        private val PAYLOAD_JSON = Json { ignoreUnknownKeys = false; explicitNulls = false }
        /** Written over a session file that could not be deleted. Not a valid file header. */
        private val REVOKED_MARKER = "CFSX-revoked".encodeToByteArray()
        private const val WILDCARD = "*"
        private val FINGERPRINT = Regex("[0-9a-f]{64}")
        private const val MAX_REVOCATIONS = 16
        private const val MAX_REVOCATION_BYTES = 4 * 1024

        private fun originHash(origin: String): String =
            MessageDigest.getInstance("SHA-256").digest(origin.encodeToByteArray())
                .take(12).joinToString("") { "%02x".format(it) }

        fun fileNameFor(origin: String): String = "auth-session-${originHash(origin)}.bin"

        /** One Keystore key per Supabase project, so destroying one never affects another. */
        fun keyAliasFor(origin: String): String = "classicfy.auth.session.v1.${originHash(origin)}"

        /**
         * The production store: `noBackupFilesDir`, which Auto Backup never copies, and a Keystore
         * key that cannot leave the device.
         */
        fun create(context: Context, origin: String): EncryptedSessionStore =
            EncryptedSessionStore(File(context.noBackupFilesDir, "auth"), origin, KeystoreAesGcmCipher(keyAliasFor(origin)))
    }
}
