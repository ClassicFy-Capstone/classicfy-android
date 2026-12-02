package com.classicfy.app.data.auth

/**
 * The Supabase Auth calls the app uses: email + password only. It keeps no session of its own;
 * [AuthSessionCoordinator] owns the session, its storage and its refresh.
 *
 * Every function rethrows `CancellationException`. Programming errors (state errors, linkage
 * errors and the like) are not turned into [AuthResult.Failure].
 */
interface AuthGateway {
    suspend fun signUp(email: String, password: String): AuthResult<SignUpOutcome>

    suspend fun signIn(email: String, password: String): AuthResult<AuthSession>

    /** Exchanges a refresh token for a new session. Has no effect on any stored state. */
    suspend fun refresh(refreshToken: String): AuthResult<AuthSession>

    /** Asks the server who the access token belongs to. */
    suspend fun fetchUser(accessToken: String): AuthResult<AuthUser>

    /**
     * Revokes [session] on the server (local scope: this device only) and always clears the SDK's
     * in-memory state, even when the server call fails. A failure means only that the server
     * revocation is not confirmed.
     */
    suspend fun signOut(session: AuthSession): AuthResult<Unit>
}
