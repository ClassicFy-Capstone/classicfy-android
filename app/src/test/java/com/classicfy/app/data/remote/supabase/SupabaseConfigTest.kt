package com.classicfy.app.data.remote.supabase

import com.classicfy.app.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** All keys below are made-up strings; none belongs to a real project. */
class SupabaseConfigTest {
    private val url = "https://abcdefghij.supabase.co"
    private val key = "sb_publishable_FAKEFAKEFAKEFAKE_1234567890"

    private fun valid(u: String = url, k: String = key) =
        (SupabaseConfig.parse(u, k) as SupabaseConfigResult.Valid).config

    private fun invalid(u: String?, k: String?): SupabaseConfigIssue =
        (SupabaseConfig.parse(u, k) as SupabaseConfigResult.Invalid).issue

    @Test fun validHttpsOriginAndPublishableKey() {
        val config = valid()
        assertEquals("https://abcdefghij.supabase.co", config.origin)
        assertEquals(key, config.publishableKey)
    }

    @Test fun trailingSlashIsAcceptedAndNormalisedAway() {
        assertEquals("https://abcdefghij.supabase.co", valid(u = "$url/").origin)
    }

    @Test fun hostIsLowercasedAndCustomDomainsAreAllowed() {
        assertEquals("https://auth.example.com", valid(u = "https://AUTH.Example.com/").origin)
    }

    @Test fun nothingSuppliedIsNotConfigured() {
        assertSame(SupabaseConfigResult.NotConfigured, SupabaseConfig.parse("", ""))
        assertSame(SupabaseConfigResult.NotConfigured, SupabaseConfig.parse(null, null))
    }

    @Test fun onlyOneValueIsIncompleteAndNamesTheMissingOne() {
        assertEquals(
            SupabaseConfigResult.Incomplete(SupabaseConfigIssue.KEY_MISSING),
            SupabaseConfig.parse(url, "")
        )
        assertEquals(
            SupabaseConfigResult.Incomplete(SupabaseConfigIssue.URL_MISSING),
            SupabaseConfig.parse("", key)
        )
    }

    @Test fun urlProblemsAreClassified() {
        assertEquals(SupabaseConfigIssue.URL_NOT_HTTPS, invalid("http://abcdefghij.supabase.co", key))
        assertEquals(SupabaseConfigIssue.URL_INVALID, invalid("not a url", key))
        assertEquals(SupabaseConfigIssue.URL_INVALID, invalid("abcdefghij.supabase.co", key))
        assertEquals(SupabaseConfigIssue.URL_INVALID, invalid("ftp://abcdefghij.supabase.co", key))
        assertEquals(SupabaseConfigIssue.URL_INVALID, invalid(" $url", key))
        assertEquals(SupabaseConfigIssue.URL_INVALID, invalid("$url ", key))
        assertEquals(SupabaseConfigIssue.URL_INVALID, invalid("https://abc def.supabase.co", key))
        assertEquals(SupabaseConfigIssue.URL_INVALID, invalid("https://abc\u0000.supabase.co", key))
        assertEquals(SupabaseConfigIssue.URL_INVALID, invalid("https://", key))
        assertEquals(SupabaseConfigIssue.URL_HAS_CREDENTIALS, invalid("https://user:pw@abcdefghij.supabase.co", key))
        assertEquals(SupabaseConfigIssue.URL_HAS_CREDENTIALS, invalid("https://user@abcdefghij.supabase.co", key))
        assertEquals(SupabaseConfigIssue.URL_HAS_CREDENTIALS, invalid("https://@abcdefghij.supabase.co", key))
        assertEquals(SupabaseConfigIssue.URL_HAS_QUERY_OR_FRAGMENT, invalid("$url/?a=b", key))
        assertEquals(SupabaseConfigIssue.URL_HAS_QUERY_OR_FRAGMENT, invalid("$url/?", key))
        assertEquals(SupabaseConfigIssue.URL_HAS_QUERY_OR_FRAGMENT, invalid("$url/#frag", key))
        assertEquals(SupabaseConfigIssue.URL_HAS_PATH, invalid("$url/auth/v1", key))
        assertEquals(SupabaseConfigIssue.URL_HAS_PATH, invalid("$url/rest/v1/", key))
        assertEquals(SupabaseConfigIssue.URL_HAS_PORT, invalid("https://abcdefghij.supabase.co:8443", key))
    }

    @Test fun explicitDefaultPortIsEquivalentToNone() {
        assertEquals("https://abcdefghij.supabase.co", valid(u = "https://abcdefghij.supabase.co:443").origin)
    }

    @Test fun localAndIpHostsAreRejected() {
        listOf(
            "https://localhost", "https://127.0.0.1", "https://[::1]", "https://10.0.0.5",
            "https://intranet", "https://app.localhost"
        ).forEach { assertEquals(it, SupabaseConfigIssue.URL_HOST_NOT_ALLOWED, invalid(it, key)) }
    }

    @Test fun secretKeysAreRejectedBeforeAnythingElse() {
        val secret = "sb_secret_FAKEFAKEFAKEFAKE_1234567890"
        assertEquals(SupabaseConfigIssue.KEY_SECRET_NOT_ALLOWED, invalid(url, secret))
        assertEquals(SupabaseConfigIssue.KEY_SECRET_NOT_ALLOWED, invalid(url, secret.uppercase()))
    }

    @Test fun legacyJwtKeysAreRejectedAsUnsupported() {
        // Same shape as an anon or service_role key, built from placeholder segments.
        val jwtShaped = "eyJhbGciOiJIUzI1NiJ9.eyJyb2xlIjoiZmFrZSJ9.ZmFrZXNpZ25hdHVyZQ"
        assertEquals(SupabaseConfigIssue.KEY_LEGACY_JWT_NOT_SUPPORTED, invalid(url, jwtShaped))
    }

    @Test fun malformedKeysAreRejected() {
        listOf(
            "sb_publishable_", "sb_publishable_short", "publishable_FAKEFAKEFAKEFAKE_1234",
            "$key ", " $key", "sb_publishable_FAKE FAKE FAKE FAKE", "sb_publishable_FAKE\"FAKEFAKEFAKEFAKE",
            "sb_publishable_FAKEFAKEFAKEFAKE\\1234", "random-text"
        ).forEach { assertEquals(it, SupabaseConfigIssue.KEY_INVALID_FORMAT, invalid(url, it)) }
    }

    @Test fun urlProblemIsReportedBeforeKeyProblem() {
        assertEquals(SupabaseConfigIssue.URL_NOT_HTTPS, invalid("http://abcdefghij.supabase.co", "bad"))
    }

    @Test fun neitherToStringNorErrorsRepeatTheKeyOrCredentials() {
        assertFalse(valid().toString().contains(key))
        assertTrue(valid().toString().contains("<redacted>"))
        val secret = "sb_secret_FAKEFAKEFAKEFAKE_1234567890"
        val error = assertThrows(SupabaseConfigurationException::class.java) {
            SupabaseConfig.require("https://user:hunter2@abcdefghij.supabase.co", secret)
        }
        assertFalse(error.message.orEmpty().contains("hunter2"))
        val secretError = assertThrows(SupabaseConfigurationException::class.java) {
            SupabaseConfig.require(url, secret)
        }
        assertFalse(secretError.message.orEmpty().contains(secret))
        assertEquals(SupabaseConfigIssue.KEY_SECRET_NOT_ALLOWED, secretError.issue)
        assertFalse(SupabaseConfigResult.Invalid(SupabaseConfigIssue.KEY_SECRET_NOT_ALLOWED).toString().contains("FAKE"))
    }

    @Test fun requireReturnsConfigOnlyForAFullyValidPair() {
        assertEquals(url, SupabaseConfig.require(url, key).origin)
        assertEquals(
            SupabaseConfigIssue.URL_MISSING,
            assertThrows(SupabaseConfigurationException::class.java) { SupabaseConfig.require("", "") }.issue
        )
        assertEquals(
            SupabaseConfigIssue.KEY_MISSING,
            assertThrows(SupabaseConfigurationException::class.java) { SupabaseConfig.require(url, "") }.issue
        )
    }

    @Test fun buildConfigValuesAreEitherUnsetOrFormAValidOrExplainedPair() {
        // The build rejects secret keys and malformed values, so whatever -P supplied must either be
        // empty or parse. A one-sided setup is the only non-Valid outcome the build lets through.
        val result = SupabaseConfig.parse(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY)
        if (BuildConfig.SUPABASE_URL.isEmpty() && BuildConfig.SUPABASE_PUBLISHABLE_KEY.isEmpty()) {
            assertSame(SupabaseConfigResult.NotConfigured, result)
        } else {
            assertTrue(result is SupabaseConfigResult.Valid || result is SupabaseConfigResult.Incomplete)
        }
    }
}
