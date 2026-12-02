package com.classicfy.app.data.auth.session

import com.classicfy.app.data.auth.AuthSession

/**
 * Keeps at most one session across process restarts. Implementations are blocking (file and
 * Keystore I/O); the coordinator calls them on its I/O dispatcher and serializes them.
 */
interface SessionStore {
    fun load(): SessionLoad
    fun save(session: AuthSession): SessionSave
    fun clear(): SessionClear
}

sealed interface SessionLoad {
    /** Nothing stored. */
    data object None : SessionLoad

    /** Decrypted and well formed. Still only a candidate: the server has not confirmed it. */
    class Loaded(val session: AuthSession) : SessionLoad {
        override fun toString(): String = "Loaded(session=$session)"
    }

    /** The file exists but can never be used (revoked, tampered, wrong project, wrong format, key gone). */
    data class Corrupt(val problem: SessionStoreProblem) : SessionLoad

    /** Reading failed in a way that may be temporary; the file is left alone. */
    data class Unavailable(val problem: SessionStoreProblem) : SessionLoad
}

sealed interface SessionSave {
    data object Saved : SessionSave
    data class Failed(val problem: SessionStoreProblem) : SessionSave
}

sealed interface SessionClear {
    /** No session file remains. */
    data object Cleared : SessionClear

    /**
     * The file could not be deleted, but at least one durable measure makes sure no later process
     * restores it: a revocation record naming the file ([recorded]), the file overwritten with an
     * unusable marker ([overwritten]) or its encryption key destroyed ([keyDestroyed]).
     */
    data class Invalidated(val recorded: Boolean, val overwritten: Boolean, val keyDestroyed: Boolean) : SessionClear

    /** Nothing worked. The old session may be restorable after a process restart. */
    data class Failed(val problem: SessionStoreProblem) : SessionClear
}

enum class SessionStoreProblem {
    READ_FAILED, WRITE_FAILED, DELETE_FAILED,
    TOO_LARGE, BAD_FORMAT, UNSUPPORTED_VERSION, TAG_MISMATCH, WRONG_ORIGIN, BAD_PAYLOAD,
    KEY_MISSING, ENCRYPT_FAILED, DECRYPT_FAILED,
    /** A sign-out marked this file as revoked. */
    REVOKED
}
