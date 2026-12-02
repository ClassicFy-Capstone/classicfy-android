package com.classicfy.app.data.remote.result

import com.classicfy.app.data.remote.ClassicFyJson
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.ResponseBody
import java.io.IOException

/**
 * Reads the FastAPI error body `{"detail": <string | [{type, loc, msg}]>}` defensively. The body
 * is untrusted: any problem yields `null` so the caller keeps the HTTP-status classification.
 */
internal object ApiErrorParser {
    const val MAX_BODY_BYTES = 16L * 1024
    const val MAX_TEXT = 200
    const val MAX_ISSUES = 20
    const val MAX_LOCATION = 10

    /** Reads at most [MAX_BODY_BYTES] and always closes [body]. */
    fun parse(body: ResponseBody?): ErrorDetail? {
        if (body == null) return null
        val text = try {
            body.use { b ->
                val source = b.source()
                source.request(MAX_BODY_BYTES + 1)
                val size = source.buffer.size
                if (size > MAX_BODY_BYTES) return null // too large to be a normal error body
                source.buffer.readUtf8(size)
            }
        } catch (_: IOException) {
            return null
        }
        return parse(text)
    }

    fun parse(text: String?): ErrorDetail? {
        if (text.isNullOrBlank()) return null
        val root = try {
            ClassicFyJson.parseToJsonElement(text)
        } catch (_: SerializationException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }
        val detail = (root as? JsonObject)?.get("detail") ?: return null
        return when (detail) {
            is JsonPrimitive -> if (detail.isString) {
                clean(detail.content)?.let { ErrorDetail(message = it) }
            } else null
            is JsonArray -> {
                val issues = detail.asSequence().mapNotNull(::issue).take(MAX_ISSUES).toList()
                if (issues.isEmpty()) null else ErrorDetail(issues = issues)
            }
            else -> null
        }
    }

    private fun issue(element: JsonElement): ValidationIssue? {
        val obj = element as? JsonObject ?: return null
        val type = text(obj["type"])
        val message = text(obj["msg"])
        val location = (obj["loc"] as? JsonArray)?.asSequence()
            ?.mapNotNull { text(it, allowNumber = true) }?.take(MAX_LOCATION)?.toList().orEmpty()
        if (type == null && message == null && location.isEmpty()) return null
        return ValidationIssue(type, location, message)
    }

    private fun text(e: JsonElement?, allowNumber: Boolean = false): String? {
        val p = e as? JsonPrimitive ?: return null
        if (!p.isString && !allowNumber) return null
        if (!p.isString && (p.content == "null" || p.content == "true" || p.content == "false")) return null
        return clean(p.content)
    }

    private fun clean(raw: String): String? {
        val s = raw.filter { !it.isISOControl() }.trim().take(MAX_TEXT)
        return s.ifEmpty { null }
    }
}
