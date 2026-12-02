package com.classicfy.app.data.remote

import kotlinx.serialization.json.Json

/**
 * Strict by default so a contract change is visible instead of silently becoming a default value:
 * - ignoreUnknownKeys: the Backend may add response fields without breaking the app.
 * - explicitNulls (default true): a nullable field must still be present; a missing key is an error.
 * - no coerceInputValues / isLenient: wrong types and malformed JSON fail, they are never repaired
 *   (NaN/Infinity literals are likewise rejected by default).
 * - encodeDefaults stays false so request bodies carry only what the client deliberately sets.
 */
val ClassicFyJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = true
    isLenient = false
    coerceInputValues = false
    encodeDefaults = false
}
