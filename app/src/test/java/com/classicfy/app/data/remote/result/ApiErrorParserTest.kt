package com.classicfy.app.data.remote.result

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiErrorParserTest {
    private fun parse(s: String?) = ApiErrorParser.parse(s)

    @Test fun stringDetail() {
        assertEquals("User profile not found", parse("""{"detail":"User profile not found"}""")?.message)
    }

    @Test fun validationArrayWithMixedLocation() {
        val d = parse("""{"detail":[{"type":"int_parsing","loc":["query","limit"],"msg":"bad"},
            {"type":"x","loc":["body","items",0,"id"],"msg":"m"}]}""")!!
        assertEquals(2, d.issues.size)
        assertEquals(listOf("query", "limit"), d.issues[0].location)
        assertEquals(listOf("body", "items", "0", "id"), d.issues[1].location)
        assertEquals("int_parsing", d.issues[0].type)
        assertNull(d.message)
    }

    @Test fun partiallyInvalidItemsAreSkipped() {
        val d = parse("""{"detail":[1,"x",null,{"loc":"notarray"},{"type":"t","loc":["q"],"msg":"ok"}]}""")!!
        assertEquals(1, d.issues.size)
        assertEquals("t", d.issues[0].type)
    }

    @Test fun nothingUsableYieldsNull() {
        listOf(
            null, "", "   ", "{}", """{"detail":null}""", """{"detail":42}""", """{"detail":{"a":1}}""",
            """{"detail":true}""", """{"detail":[]}""", """{"detail":[1,2]}""", "not json", "{broken",
            "<html><body>503</body></html>", "[1,2]", "\"text\"", """{"detail":"x""""
        ).forEach { assertNull("input=$it", parse(it)) }
    }

    @Test fun textIsBoundedAndStrippedOfControlCharacters() {
        val long = "a".repeat(5000)
        assertEquals(ApiErrorParser.MAX_TEXT, parse("""{"detail":"$long"}""")!!.message!!.length)
        assertEquals("ab", parse("""{"detail":"a\u0000\n\u001bb"}""")!!.message)
        assertNull(parse("""{"detail":"\n\t "}"""))
    }

    @Test fun issueCountAndLocationAreBounded() {
        val items = (1..50).joinToString(",") { """{"type":"t$it","loc":[${(1..30).joinToString(",")}],"msg":"m"}""" }
        val d = parse("""{"detail":[$items]}""")!!
        assertEquals(ApiErrorParser.MAX_ISSUES, d.issues.size)
        assertEquals(ApiErrorParser.MAX_LOCATION, d.issues[0].location.size)
    }

    @Test fun bodyIsClosedAfterReading() {
        var closed = false
        val inner = """{"detail":"x"}""".toResponseBody("application/json".toMediaType())
        val body = object : okhttp3.ResponseBody() {
            override fun contentType() = inner.contentType()
            override fun contentLength() = inner.contentLength()
            override fun source() = inner.source()
            override fun close() { closed = true; inner.close() }
        }
        assertEquals("x", ApiErrorParser.parse(body)?.message)
        assertTrue(closed)
    }

    @Test fun nullBodyAndOversizedBodyYieldNull() {
        assertNull(ApiErrorParser.parse(null as okhttp3.ResponseBody?))
        val big = ("""{"detail":"""" + "a".repeat(20_000) + """"}""").toResponseBody()
        assertNull(ApiErrorParser.parse(big))
    }

    @Test fun invalidUtf8DoesNotThrow() {
        val body = okio.Buffer().writeUtf8("""{"detail":"a""").writeByte(0xC3).writeUtf8("""b"}""")
            .readByteString().toResponseBody(null)
        assertNotNull(ApiErrorParser.parse(body))
    }

    private fun failingBody(onClose: () -> Unit) = object : okhttp3.ResponseBody() {
        override fun contentType() = null
        override fun contentLength() = -1L
        override fun source() = object : okio.Source {
            override fun read(sink: okio.Buffer, byteCount: Long): Long = throw java.io.IOException("read failed")
            override fun timeout() = okio.Timeout.NONE
            override fun close() = onClose()
        }.buffer()
    }

    @Test fun bodyReadFailureYieldsNullAndStillCloses() {
        var closed = false
        assertNull(ApiErrorParser.parse(failingBody { closed = true }))
        assertTrue(closed)
    }

    @Test fun serverDetailIsKeptVerbatimAsUntrustedText() {
        // Documented policy: server text is stored (bounded, control chars stripped) but never
        // filtered for secrets, so the UI must not display it automatically.
        assertEquals(
            "Invalid token: fake-secret-token",
            parse("""{"detail":"Invalid token: fake-secret-token"}""")?.message
        )
    }
}
