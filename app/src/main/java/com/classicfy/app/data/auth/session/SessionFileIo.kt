package com.classicfy.app.data.auth.session

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** File operations behind [EncryptedSessionStore], replaceable so tests can make each one fail. */
interface SessionFileIo {
    fun exists(file: File): Boolean

    @Throws(IOException::class)
    fun size(file: File): Long

    @Throws(IOException::class)
    fun read(file: File): ByteArray

    /** Replaces [file] with [bytes] so a reader sees either the old or the new content, never a mix. */
    @Throws(IOException::class)
    fun writeAtomically(file: File, bytes: ByteArray)

    /** @return true when [file] no longer exists afterwards. */
    fun delete(file: File): Boolean

    /**
     * Overwrites the existing [file] in place (no rename), for when it cannot be deleted. Needs
     * only write access to the file itself, not to its directory.
     */
    @Throws(IOException::class)
    fun overwriteInPlace(file: File, bytes: ByteArray)
}

object DefaultSessionFileIo : SessionFileIo {
    override fun exists(file: File): Boolean = file.exists()

    override fun size(file: File): Long = Files.size(file.toPath())

    override fun read(file: File): ByteArray = file.readBytes()

    override fun writeAtomically(file: File, bytes: ByteArray) {
        val dir = file.parentFile ?: throw IOException("No parent directory")
        if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) throw IOException("Cannot create directory")
        val temp = File(dir, file.name + ".tmp")
        try {
            FileOutputStream(temp).use { out ->
                out.write(bytes)
                out.flush()
                out.fd.sync()
            }
            // Same directory, so the rename is atomic on Android's file systems.
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    override fun delete(file: File): Boolean {
        File(file.parentFile, file.name + ".tmp").let { if (it.exists()) it.delete() }
        return !file.exists() || (file.delete() && !file.exists())
    }

    override fun overwriteInPlace(file: File, bytes: ByteArray) {
        if (!file.exists()) throw IOException("No file to overwrite")
        FileOutputStream(file, false).use { out ->
            out.write(bytes)
            out.flush()
            out.fd.sync()
        }
    }
}
