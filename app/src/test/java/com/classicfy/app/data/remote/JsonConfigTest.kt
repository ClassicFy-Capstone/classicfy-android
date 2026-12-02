package com.classicfy.app.data.remote

import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class JsonConfigTest {
    private fun parse(text: String) = ClassicFyJson.decodeFromString(TestItem.serializer(), text)

    @Test fun decodesExactFieldNamesAndNullableValues() {
        val item = parse("""{"id":"a","name":null,"count":2,"ratio":null}""")
        assertEquals(TestItem("a", null, 2, null), item)
    }

    @Test fun unknownFieldsAreIgnored() {
        assertEquals("a", parse("""{"id":"a","name":"n","count":1,"ratio":1.5,"extra":{"k":[1]}}""").id)
    }

    @Test fun missingRequiredOrNullableWithoutDefaultFails() {
        assertThrows(SerializationException::class.java) { parse("""{"name":"n","count":1}""") }
        assertThrows(SerializationException::class.java) { parse("""{"id":"a","count":1}""") }
    }

    @Test fun missingFieldWithDeclaredDefaultUsesOnlyThatDefault() {
        assertNull(parse("""{"id":"a","name":"n","count":1}""").ratio)
    }

    @Test fun nullForNonNullAndWrongTypesAreNotCoerced() {
        assertThrows(SerializationException::class.java) { parse("""{"id":"a","name":"n","count":null}""") }
        assertThrows(SerializationException::class.java) { parse("""{"id":"a","name":"n","count":true}""") }
        assertThrows(SerializationException::class.java) { parse("""{"id":"a","name":"n","count":1.5}""") }
        assertThrows(SerializationException::class.java) { parse("""{"id":"a","name":"n","count":[1]}""") }
        assertThrows(SerializationException::class.java) { parse("""{"id":1,"name":"n","count":3}""") }
    }

    /** Known library behavior, recorded rather than hidden: a quoted number is read as a number. */
    @Test fun quotedNumbersAreAcceptedByTheLibrary() {
        assertEquals(3, parse("""{"id":"a","name":"n","count":"3"}""").count)
    }

    @Test fun malformedJsonFails() {
        assertThrows(SerializationException::class.java) { parse("""{"id":"a",""") }
        assertThrows(SerializationException::class.java) { parse("""{id:a,name:n,count:1}""") }
    }

    @Test fun requestBodyOmitsDefaultsAndKeepsNames() {
        assertEquals("""{"label":"L"}""", ClassicFyJson.encodeToString(TestRequest.serializer(), TestRequest("L")))
    }
}
