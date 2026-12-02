package com.classicfy.app.data.remote.supabase

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Why a Supabase setting was rejected. Names only: input values are never put into messages. */
enum class SupabaseConfigIssue {
    URL_MISSING,
    KEY_MISSING,
    URL_INVALID,
    URL_NOT_HTTPS,
    URL_HAS_CREDENTIALS,
    URL_HAS_QUERY_OR_FRAGMENT,
    URL_HAS_PATH,
    URL_HAS_PORT,
    URL_HOST_NOT_ALLOWED,
    KEY_SECRET_NOT_ALLOWED,
    KEY_LEGACY_JWT_NOT_SUPPORTED,
    KEY_INVALID_FORMAT
}

/** The four states a build can be in; callers must not treat a partial setup as "configured". */
sealed interface SupabaseConfigResult {
    /** Neither value was supplied: the app keeps running without Supabase. */
    data object NotConfigured : SupabaseConfigResult

    /** Exactly one of the two values was supplied. [missing] says which one is absent. */
    data class Incomplete(val missing: SupabaseConfigIssue) : SupabaseConfigResult

    /** Both values were supplied but at least one is unsafe or malformed. */
    data class Invalid(val issue: SupabaseConfigIssue) : SupabaseConfigResult

    data class Valid(val config: SupabaseConfig) : SupabaseConfigResult
}

/** Thrown by [SupabaseConfig.require]; the message carries only the issue name. */
class SupabaseConfigurationException(val issue: SupabaseConfigIssue) :
    IllegalStateException("Supabase configuration rejected: $issue")

/**
 * Validated public Supabase settings: an HTTPS origin and a Publishable Key.
 *
 * The key is a public client credential, but it is still kept out of [toString]. A prefix check only
 * catches obvious mistakes (a secret or legacy JWT key); it does not prove the key is accepted by
 * the project, which only the Supabase server can decide.
 */
class SupabaseConfig private constructor(
    /** `https://host` without a trailing slash, in the form the Supabase client expects. */
    val origin: String,
    val publishableKey: String
) {
    override fun toString(): String = "SupabaseConfig(origin=$origin, publishableKey=<redacted>)"

    companion object {
        private const val MAX_URL_LENGTH = 2048
        private val PUBLISHABLE_KEY = Regex("sb_publishable_[A-Za-z0-9_-]{16,200}")
        private val SECRET_KEY_PREFIX = Regex("sb_secret_.*", RegexOption.IGNORE_CASE)

        // Header.Payload.Signature in base64url; legacy anon and service_role keys have this shape.
        private val LEGACY_JWT = Regex("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]*")
        private val IPV4_LIKE = Regex("[0-9.]+")

        /**
         * Classifies the two raw build values. Whitespace is not trimmed here (the build already does);
         * a value with spaces or control characters is rejected, not repaired.
         */
        fun parse(url: String?, publishableKey: String?): SupabaseConfigResult {
            val rawUrl = url.orEmpty()
            val rawKey = publishableKey.orEmpty()
            if (rawUrl.isEmpty() && rawKey.isEmpty()) return SupabaseConfigResult.NotConfigured
            if (rawUrl.isEmpty()) return SupabaseConfigResult.Incomplete(SupabaseConfigIssue.URL_MISSING)
            if (rawKey.isEmpty()) return SupabaseConfigResult.Incomplete(SupabaseConfigIssue.KEY_MISSING)

            val urlIssue = checkUrl(rawUrl)
            if (urlIssue != null) return SupabaseConfigResult.Invalid(urlIssue)
            val keyIssue = checkKey(rawKey)
            if (keyIssue != null) return SupabaseConfigResult.Invalid(keyIssue)

            val parsed = requireNotNull(rawUrl.toHttpUrlOrNull())
            return SupabaseConfigResult.Valid(SupabaseConfig("https://${parsed.host}", rawKey))
        }

        /** For callers that only continue with a fully valid pair. */
        fun require(url: String?, publishableKey: String?): SupabaseConfig =
            when (val result = parse(url, publishableKey)) {
                is SupabaseConfigResult.Valid -> result.config
                SupabaseConfigResult.NotConfigured ->
                    throw SupabaseConfigurationException(SupabaseConfigIssue.URL_MISSING)
                is SupabaseConfigResult.Incomplete -> throw SupabaseConfigurationException(result.missing)
                is SupabaseConfigResult.Invalid -> throw SupabaseConfigurationException(result.issue)
            }

        private fun checkUrl(raw: String): SupabaseConfigIssue? {
            if (raw.length > MAX_URL_LENGTH || raw.any { it.isWhitespace() || it.isISOControl() }) {
                return SupabaseConfigIssue.URL_INVALID
            }
            // Credentials, query and fragment are checked on the raw text as well, because the
            // parser may normalise an empty one away.
            if (raw.contains('@')) return SupabaseConfigIssue.URL_HAS_CREDENTIALS
            if (raw.contains('?') || raw.contains('#')) return SupabaseConfigIssue.URL_HAS_QUERY_OR_FRAGMENT
            val url: HttpUrl = raw.toHttpUrlOrNull() ?: return SupabaseConfigIssue.URL_INVALID
            if (!url.isHttps) return SupabaseConfigIssue.URL_NOT_HTTPS
            if (url.username.isNotEmpty() || url.password.isNotEmpty()) {
                return SupabaseConfigIssue.URL_HAS_CREDENTIALS
            }
            if (url.query != null || url.fragment != null) return SupabaseConfigIssue.URL_HAS_QUERY_OR_FRAGMENT
            if (url.encodedPath != "/") return SupabaseConfigIssue.URL_HAS_PATH
            // The Supabase client pins its requests to port 443, so another port would be ignored.
            if (url.port != 443) return SupabaseConfigIssue.URL_HAS_PORT
            val host = url.host
            if (!host.contains('.') || host.contains(':') || IPV4_LIKE.matches(host) ||
                host == "localhost" || host.endsWith(".localhost")
            ) return SupabaseConfigIssue.URL_HOST_NOT_ALLOWED
            return null
        }

        private fun checkKey(raw: String): SupabaseConfigIssue? = when {
            SECRET_KEY_PREFIX.matches(raw) -> SupabaseConfigIssue.KEY_SECRET_NOT_ALLOWED
            LEGACY_JWT.matches(raw) -> SupabaseConfigIssue.KEY_LEGACY_JWT_NOT_SUPPORTED
            PUBLISHABLE_KEY.matches(raw) -> null
            else -> SupabaseConfigIssue.KEY_INVALID_FORMAT
        }
    }
}
