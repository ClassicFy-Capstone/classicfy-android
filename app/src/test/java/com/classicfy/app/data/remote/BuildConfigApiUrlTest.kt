package com.classicfy.app.data.remote

import com.classicfy.app.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Checks how the build-time URL reaches ApiConfig without assuming a particular value. */
class BuildConfigApiUrlTest {
    @Test fun buildConfigUrlIsEitherUnconfiguredOrAValidHttpsConfig() {
        val value = BuildConfig.API_BASE_URL
        if (value.isEmpty()) {
            val error = assertThrows(ApiConfigurationException::class.java) { ApiConfig.create(value) }
            assertEquals("Backend base URL is not configured", error.message)
        } else {
            assertEquals(value, ApiConfig.create(value).baseUrl.toString())
        }
    }
}
