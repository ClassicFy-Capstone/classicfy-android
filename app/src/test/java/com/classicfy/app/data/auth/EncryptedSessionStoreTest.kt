package com.classicfy.app.data.auth

import com.classicfy.app.data.auth.session.DefaultSessionFileIo
import com.classicfy.app.data.auth.session.EncryptedSessionStore
import com.classicfy.app.data.auth.session.SessionClear
import com.classicfy.app.data.auth.session.SessionFileIo
import com.classicfy.app.data.auth.session.SessionLoad
import com.classicfy.app.data.auth.session.SessionSave
import com.classicfy.app.data.auth.session.SessionStoreProblem
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer

class EncryptedSessionStoreTest {
    @get:Rule val temp = TemporaryFolder()

    private val origin = "https://abcdefghij.supabase.co"
    private val otherOrigin = "https://zyxwvutsrq.supabase.co"
    private val cipher = JcaTestCipher()

    /** Wraps the real file I/O and fails chosen steps. */
    private class FaultyIo : SessionFileIo {
        var failRead = false
        var failWriteBeforeRename = false
        var failDelete = false
        var failOverwrite = false
        var failRecordWrite = false
        override fun exists(file: File) = DefaultSessionFileIo.exists(file)
        override fun size(file: File) = DefaultSessionFileIo.size(file)
        override fun read(file: File): ByteArray {
            if (failRead) throw IOException("read failed")
            return DefaultSessionFileIo.read(file)
        }
        override fun writeAtomically(file: File, bytes: ByteArray) {
            if (failRecordWrite && file.name.endsWith(".revoked")) throw IOException("record write failed")
            if (failWriteBeforeRename) {
                // Simulates a crash after the temp file was written but before the rename.
                File(file.parentFile, file.name + ".tmp").writeBytes(bytes.copyOf(bytes.size / 2))
                throw IOException("disk full")
            }
            DefaultSessionFileIo.writeAtomically(file, bytes)
        }
        override fun delete(file: File): Boolean =
            if (failDelete && file.name.endsWith(".bin")) false else DefaultSessionFileIo.delete(file)
        override fun overwriteInPlace(file: File, bytes: ByteArray) {
            if (failOverwrite) throw IOException("overwrite failed")
            DefaultSessionFileIo.overwriteInPlace(file, bytes)
        }
    }

    private val io = FaultyIo()
    private fun store(o: String = origin, c: JcaTestCipher = cipher) = EncryptedSessionStore(temp.root, o, c, io)

    private fun loaded(result: SessionLoad): AuthSession {
        assertTrue("was $result", result is SessionLoad.Loaded)
        return (result as SessionLoad.Loaded).session
    }

    @Test fun nothingStoredLoadsAsNone() {
        assertEquals(SessionLoad.None, store().load())
    }

    @Test fun savedSessionDecryptsToTheSameValues() {
        val session = testSession()
        assertEquals(SessionSave.Saved, store().save(session))
        assertEquals(session, loaded(store().load()))
    }

    @Test fun fileContainsNoPlaintextTokensOrEmail() {
        val s = store()
        s.save(testSession())
        val bytes = s.file.readBytes().decodeToString(throwOnInvalidSequence = false)
        listOf("fake-access-1", "fake-refresh-1", TEST_EMAIL_A, USER_A, origin, TEST_PASSWORD).forEach {
            assertFalse("file leaks $it", bytes.contains(it))
        }
        assertTrue(bytes.startsWith("CFS1"))
    }

    @Test fun everySaveUsesAFreshIv() {
        val s = store()
        s.save(testSession())
        val first = s.file.readBytes()
        s.save(testSession())
        val second = s.file.readBytes()
        assertEquals(2, cipher.ivs.size)
        assertFalse(cipher.ivs[0].contentEquals(cipher.ivs[1]))
        assertFalse(first.contentEquals(second))
        assertArrayEquals(cipher.ivs[1], second.copyOfRange(6, 18))
    }

    @Test fun anyChangedByteFailsAuthentication() {
        val s = store()
        s.save(testSession())
        val original = s.file.readBytes()
        // Flip one bit in the IV, in the ciphertext and in the tag.
        for (index in listOf(8, 25, original.size - 1)) {
            val tampered = original.copyOf()
            tampered[index] = (tampered[index].toInt() xor 0x01).toByte()
            s.file.writeBytes(tampered)
            assertEquals(SessionLoad.Corrupt(SessionStoreProblem.TAG_MISMATCH), s.load())
        }
    }

    @Test fun fileFromAnotherProjectDoesNotDecrypt() {
        val mine = store()
        val theirs = store(o = otherOrigin)
        assertNotEquals(mine.file.name, theirs.file.name)
        mine.save(testSession())
        // Even copied under the other project's name, the origin in the AAD does not match.
        mine.file.copyTo(theirs.file)
        assertEquals(SessionLoad.Corrupt(SessionStoreProblem.TAG_MISMATCH), theirs.load())
    }

    @Test fun payloadForAnotherOriginIsRejectedEvenWithValidEncryption() {
        val s = store()
        writeRaw(s, """{"origin":"$otherOrigin","uid":"$USER_A","at":"fake-access-1","rt":"fake-refresh-1","exp":1800003600}""")
        assertEquals(SessionLoad.Corrupt(SessionStoreProblem.WRONG_ORIGIN), s.load())
    }

    @Test fun malformedPayloadsAreCorrupt() {
        val s = store()
        listOf(
            "not json",
            """{"origin":"$origin"}""",
            """{"origin":"$origin","uid":"$USER_A","at":"bad token with spaces","rt":"r","exp":1800003600}""",
            """{"origin":"$origin","uid":"","at":"fake-access-1","rt":"fake-refresh-1","exp":1800003600}""",
            """{"origin":"$origin","uid":"$USER_A","at":"fake-access-1","rt":"fake-refresh-1","exp":0}""",
            """{"origin":"$origin","uid":"$USER_A","at":"fake-access-1","rt":"fake-refresh-1","exp":1,"extra":1}"""
        ).forEach {
            writeRaw(s, it)
            assertEquals(it, SessionLoad.Corrupt(SessionStoreProblem.BAD_PAYLOAD), s.load())
        }
    }

    @Test fun wrongMagicTruncationAndEmptyFilesAreBadFormat() {
        val s = store()
        s.save(testSession())
        val original = s.file.readBytes()
        val variants = listOf(
            ByteArray(0),
            "CFS".encodeToByteArray(),
            original.copyOf(20),
            original.copyOf().also { it[0] = 'X'.code.toByte() },
            original.copyOf().also { it[5] = 16 } // IV length other than 12
        )
        variants.forEach {
            s.file.writeBytes(it)
            assertEquals(SessionLoad.Corrupt(SessionStoreProblem.BAD_FORMAT), s.load())
        }
    }

    @Test fun unknownVersionIsRejected() {
        val s = store()
        s.save(testSession())
        val bytes = s.file.readBytes().also { it[4] = 2 }
        s.file.writeBytes(bytes)
        assertEquals(SessionLoad.Corrupt(SessionStoreProblem.UNSUPPORTED_VERSION), s.load())
    }

    @Test fun oversizedFileIsRejectedWithoutDecrypting() {
        val s = store()
        s.file.parentFile!!.mkdirs()
        s.file.writeBytes(ByteArray(EncryptedSessionStore.MAX_FILE_BYTES + 1))
        assertEquals(SessionLoad.Corrupt(SessionStoreProblem.TOO_LARGE), s.load())
    }

    @Test fun missingKeyMeansTheFileCanNeverBeRead() {
        val s = store()
        s.save(testSession())
        cipher.destroyKey()
        assertEquals(SessionLoad.Corrupt(SessionStoreProblem.KEY_MISSING), s.load())
    }

    @Test fun transientFailuresLeaveTheFileForALaterTry() {
        val s = store()
        s.save(testSession())
        io.failRead = true
        assertEquals(SessionLoad.Unavailable(SessionStoreProblem.READ_FAILED), s.load())
        io.failRead = false
        cipher.failDecryptTransiently = true
        assertEquals(SessionLoad.Unavailable(SessionStoreProblem.DECRYPT_FAILED), s.load())
        cipher.failDecryptTransiently = false
        assertEquals(testSession(), loaded(s.load()))
    }

    @Test fun encryptionFailureWritesNothingAtAll() {
        val s = store()
        cipher.failEncrypt = true
        assertEquals(SessionSave.Failed(SessionStoreProblem.ENCRYPT_FAILED), s.save(testSession()))
        assertFalse(s.file.exists())
        assertTrue(temp.root.listFiles().orEmpty().isEmpty())
    }

    @Test fun failedWriteKeepsThePreviousFileIntact() {
        val s = store()
        s.save(testSession(access = "fake-access-old", refresh = "fake-refresh-old"))
        io.failWriteBeforeRename = true
        assertEquals(
            SessionSave.Failed(SessionStoreProblem.WRITE_FAILED),
            s.save(testSession(access = "fake-access-new", refresh = "fake-refresh-new"))
        )
        io.failWriteBeforeRename = false
        assertEquals("fake-access-old", loaded(s.load()).accessToken)
    }

    @Test fun atomicWriteLeavesNoTemporaryFile() {
        val s = store()
        s.save(testSession())
        s.save(testSession(access = "fake-access-2"))
        assertEquals(listOf(s.file.name), s.file.parentFile!!.list()!!.toList())
    }

    @Test fun clearDeletesTheFile() {
        val s = store()
        s.save(testSession())
        assertEquals(SessionClear.Cleared, s.clear())
        assertEquals(SessionLoad.None, s.load())
        assertEquals(SessionClear.Cleared, s.clear())
    }

    @Test fun undeletableFileIsInvalidatedByEveryDurableMeasure() {
        val s = store()
        s.save(testSession())
        io.failDelete = true
        assertEquals(SessionClear.Invalidated(recorded = true, overwritten = true, keyDestroyed = true), s.clear())
        assertTrue(s.file.exists())
        assertEquals(SessionLoad.Corrupt(SessionStoreProblem.REVOKED), s.load())
        // A later save works with a new key and replaces the revoked file.
        assertEquals(SessionSave.Saved, s.save(testSession(access = "fake-access-2")))
        assertEquals("fake-access-2", loaded(s.load()).accessToken)
    }

    @Test fun revocationRecordAloneKeepsTheFileFromLoading() {
        val s = store()
        s.save(testSession())
        io.failDelete = true
        io.failOverwrite = true
        cipher.failDestroy = true
        assertEquals(SessionClear.Invalidated(recorded = true, overwritten = false, keyDestroyed = false), s.clear())
        // File and key are intact; only the record stops it.
        assertEquals(SessionLoad.Corrupt(SessionStoreProblem.REVOKED), store().load())
        // The record holds a ciphertext fingerprint only.
        val record = s.revocationFile.readText()
        assertTrue(Regex("[0-9a-f]{64}\\n").matches(record))
    }

    @Test fun overwriteAloneKeepsTheFileFromLoading() {
        val s = store()
        s.save(testSession())
        io.failDelete = true
        io.failRecordWrite = true
        cipher.failDestroy = true
        assertEquals(SessionClear.Invalidated(recorded = false, overwritten = true, keyDestroyed = false), s.clear())
        assertEquals(SessionLoad.Corrupt(SessionStoreProblem.REVOKED), store().load())
    }

    @Test fun keyDestructionAloneKeepsTheFileFromLoading() {
        val s = store()
        s.save(testSession())
        io.failDelete = true
        io.failRecordWrite = true
        io.failOverwrite = true
        assertEquals(SessionClear.Invalidated(recorded = false, overwritten = false, keyDestroyed = true), s.clear())
        assertEquals(SessionLoad.Corrupt(SessionStoreProblem.KEY_MISSING), store().load())
    }

    @Test fun clearReportsFailureWhenNoDurableMeasureWorks() {
        val s = store()
        s.save(testSession())
        io.failDelete = true
        io.failRecordWrite = true
        io.failOverwrite = true
        cipher.failDestroy = true
        assertEquals(SessionClear.Failed(SessionStoreProblem.DELETE_FAILED), s.clear())
        // Documented limit: with every measure failed, the file still decrypts.
        assertTrue(store().load() is SessionLoad.Loaded)
    }

    @Test fun unreadableFileIsRevokedByWildcardUntilANewSessionReplacesIt() {
        val s = store()
        s.save(testSession())
        io.failRead = true
        io.failDelete = true
        io.failOverwrite = true
        cipher.failDestroy = true
        assertEquals(SessionClear.Invalidated(recorded = true, overwritten = false, keyDestroyed = false), s.clear())
        assertEquals("*\n", s.revocationFile.readText())
        io.failRead = false
        assertEquals(SessionLoad.Corrupt(SessionStoreProblem.REVOKED), s.load())
        // A new session replaces the file, after which the wildcard is lifted.
        io.failDelete = false
        assertEquals(SessionSave.Saved, s.save(testSession(access = "fake-access-2")))
        assertFalse(s.revocationFile.exists())
        assertEquals("fake-access-2", loaded(s.load()).accessToken)
    }

    @Test fun malformedRevocationRecordFailsClosed() {
        val s = store()
        s.save(testSession())
        s.revocationFile.writeText("not-a-fingerprint\n")
        assertEquals(SessionLoad.Corrupt(SessionStoreProblem.REVOKED), s.load())
    }

    @Test fun unreadableRevocationRecordLeavesTheSessionUnusedForNow() {
        val s = store()
        s.save(testSession())
        s.revocationFile.writeText("*\n")
        val io2 = object : SessionFileIo by DefaultSessionFileIo {
            override fun read(file: File): ByteArray =
                if (file.name.endsWith(".revoked")) throw IOException("busy") else DefaultSessionFileIo.read(file)
        }
        assertEquals(
            SessionLoad.Unavailable(SessionStoreProblem.READ_FAILED),
            EncryptedSessionStore(temp.root, origin, cipher, io2).load()
        )
    }

    @Test fun successfulClearAlsoRemovesTheRevocationRecord() {
        val s = store()
        s.save(testSession())
        io.failDelete = true
        s.clear()
        assertTrue(s.revocationFile.exists())
        io.failDelete = false
        assertEquals(SessionClear.Cleared, s.clear())
        assertFalse(s.file.exists())
        assertFalse(s.revocationFile.exists())
    }

    @Test fun newSessionIsNotBlockedByAnOlderFingerprint() {
        val s = store()
        s.save(testSession(access = "fake-access-old"))
        io.failDelete = true
        io.failOverwrite = true
        cipher.failDestroy = true
        s.clear()
        cipher.failDestroy = false
        assertEquals(SessionSave.Saved, s.save(testSession(access = "fake-access-new")))
        assertTrue(s.revocationFile.exists())
        assertEquals("fake-access-new", loaded(store().load()).accessToken)
    }

    @Test fun eachOriginHasItsOwnFileRecordAndKeyAlias() {
        val mine = store()
        val theirs = store(o = otherOrigin)
        assertNotEquals(mine.file, theirs.file)
        assertNotEquals(mine.revocationFile, theirs.revocationFile)
        assertNotEquals(EncryptedSessionStore.keyAliasFor(origin), EncryptedSessionStore.keyAliasFor(otherOrigin))
        assertTrue(EncryptedSessionStore.keyAliasFor(origin).startsWith("classicfy.auth.session.v1."))
        // Revoking one origin's session leaves the other's loadable.
        val otherCipher = JcaTestCipher()
        val theirStore = EncryptedSessionStore(temp.root, otherOrigin, otherCipher, io)
        theirStore.save(testSession(access = "fake-access-other"))
        mine.save(testSession())
        io.failDelete = true
        mine.clear()
        io.failDelete = false
        assertEquals("fake-access-other", loaded(theirStore.load()).accessToken)
    }

    @Test fun resultsNeverPrintTokens() {
        val s = store()
        s.save(testSession())
        val text = s.load().toString() + testSession().toString()
        assertFalse(text.contains("fake-access-1"))
        assertFalse(text.contains("fake-refresh-1"))
        assertFalse(text.contains(TEST_EMAIL_A))
    }

    /** Writes a correctly encrypted file around an arbitrary payload. */
    private fun writeRaw(s: EncryptedSessionStore, json: String) {
        val sealed = cipher.encrypt(json.encodeToByteArray(), "classicfy-session|v1|$origin".encodeToByteArray())
        val bytes = ByteBuffer.allocate(6 + sealed.iv.size + sealed.ciphertext.size)
            .put("CFS1".encodeToByteArray()).put(1).put(sealed.iv.size.toByte())
            .put(sealed.iv).put(sealed.ciphertext).array()
        s.file.parentFile!!.mkdirs()
        s.file.writeBytes(bytes)
    }
}
