package com.classicfy.app.data.remote.supabase

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.annotations.SupabaseInternal
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.CodeVerifierCache
import io.github.jan.supabase.auth.MemoryCodeVerifierCache
import io.github.jan.supabase.auth.MemorySessionManager
import io.github.jan.supabase.auth.SessionManager
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.logging.LogLevel
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.android.Android
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Automatic Auth behaviours. Every one is off in Android step 3 STEP 3: building a client must
 * neither read stored tokens nor start refreshing them, and must not contact the server.
 * A later step turns on exactly the ones it implements and tests.
 */
data class SupabaseAuthOptions(
    /** Load a saved session when the client is created (and start auto refresh for it). */
    val autoLoadFromStorage: Boolean = false,
    /** Write every session change to the [SessionManager]. */
    val autoSaveToStorage: Boolean = false,
    /** Refresh an expiring session in the background. */
    val alwaysAutoRefresh: Boolean = false,
    /** Pause/resume refresh with the process lifecycle (needs a running Android process). */
    val enableLifecycleCallbacks: Boolean = false
)

/**
 * Builds the Supabase client with only the Auth module. It has its own HTTP engine and is never
 * connected to the Backend's [com.classicfy.app.data.remote.HttpClientFactory]: that client rejects
 * foreign origins on purpose, and the Backend token must not travel to Supabase or back.
 *
 * Nothing in the app calls this yet.
 */
object SupabaseClientFactory {
    val DEFAULT_REQUEST_TIMEOUT: Duration = 10.seconds
    private const val ENGINE_TIMEOUT_MILLIS = 10_000

    /**
     * @param sessionManager where a session would be saved; the default keeps it in memory only, so
     * no token reaches disk until a later step chooses an encrypted store.
     * @param codeVerifierCache same idea for the PKCE code verifier.
     * @param engine replaceable so tests never open a socket.
     */
    @OptIn(SupabaseInternal::class)
    fun create(
        config: SupabaseConfig,
        sessionManager: SessionManager = MemorySessionManager(),
        codeVerifierCache: CodeVerifierCache = MemoryCodeVerifierCache(),
        options: SupabaseAuthOptions = SupabaseAuthOptions(),
        engine: HttpClientEngine = defaultEngine(),
        requestTimeout: Duration = DEFAULT_REQUEST_TIMEOUT
    ): SupabaseClient = createSupabaseClient(config.origin, config.publishableKey) {
        httpEngine = engine
        this.requestTimeout = requestTimeout
        // The SDK logs through a process-wide level. NONE keeps URLs and session events out of
        // Logcat; there is no SDK setting that would make those lines safe.
        defaultLogLevel = LogLevel.NONE
        httpConfig {
            // A redirect would resend the request (apikey, and later the user's token) elsewhere.
            followRedirects = false
        }
        install(Auth) {
            this.sessionManager = sessionManager
            this.codeVerifierCache = codeVerifierCache
            autoLoadFromStorage = options.autoLoadFromStorage
            autoSaveToStorage = options.autoSaveToStorage
            alwaysAutoRefresh = options.alwaysAutoRefresh
            enableLifecycleCallbacks = options.enableLifecycleCallbacks
        }
    }

    private fun defaultEngine(): HttpClientEngine = Android.create {
        connectTimeout = ENGINE_TIMEOUT_MILLIS
        socketTimeout = ENGINE_TIMEOUT_MILLIS
    }
}
