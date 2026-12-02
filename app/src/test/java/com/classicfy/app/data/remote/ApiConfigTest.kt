package com.classicfy.app.data.remote

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Duration

class ApiConfigTest {
    @Test fun httpsBaseUrlIsAccepted() {
        val config = ApiConfig.create("https://api.example.test/base/")
        assertEquals("https://api.example.test/base/", config.baseUrl.toString())
        assertEquals(ApiConfig.DEFAULT_CONNECT_TIMEOUT, config.connectTimeout)
        assertEquals(ApiConfig.DEFAULT_CALL_TIMEOUT, config.callTimeout)
    }

    @Test fun missingOrBlankBaseUrlFailsClearly() {
        listOf(null, "", "   ").forEach {
            val error = assertThrows(ApiConfigurationException::class.java) { ApiConfig.create(it) }
            assertEquals("Backend base URL is not configured", error.message)
        }
    }

    @Test fun invalidAndPlainHttpUrlsAreRejected() {
        listOf(
            "not a url", "ftp://api.example.test/", "http://api.example.test/",
            "http://localhost:8000/", "https://user:pw@api.example.test/",
            "https://api.example.test/?x=1", "https://api.example.test/no-trailing-slash"
        ).forEach { url ->
            assertThrows(url, ApiConfigurationException::class.java) { ApiConfig.create(url) }
        }
    }

    @Test fun nonPositiveTimeoutsAreRejected() {
        assertThrows(ApiConfigurationException::class.java) {
            ApiConfig.create("https://api.example.test/", readTimeout = Duration.ZERO)
        }
        assertThrows(ApiConfigurationException::class.java) {
            ApiConfig.create("https://api.example.test/", callTimeout = Duration.ofSeconds(-1))
        }
    }

    @Test fun customTimeoutsAreKept() {
        val config = ApiConfig.create("https://api.example.test/", connectTimeout = Duration.ofSeconds(3))
        assertEquals(Duration.ofSeconds(3), config.connectTimeout)
    }

    @Test fun loopbackHttpIsOnlyForInternalTestFactoryAndOnlyForLoopback() {
        val local = ApiConfig.createForLoopbackTest("http://127.0.0.1:1234/".toHttpUrl())
        assertEquals("127.0.0.1", local.baseUrl.host)
        assertThrows(ApiConfigurationException::class.java) {
            ApiConfig.createForLoopbackTest("http://api.example.test/".toHttpUrl())
        }
    }
}
