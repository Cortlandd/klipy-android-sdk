package com.klipy.sdk.data

import com.google.gson.JsonParseException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoriesJsonTest {
    private val gson = createApiGson()

    @Test
    fun `legacy category strings keep their search terms without inventing previews`() {
        val response = parse("""{"result":true,"data":["happy","Good morning"]}""")

        assertNull(response.data.locale)
        assertEquals(
            listOf(CategoryDto("happy", "happy", null), CategoryDto("Good morning", "Good morning", null)),
            response.data.categories
        )
    }

    @Test
    fun `structured categories preserve distinct labels queries previews and locale`() {
        val response = parse("""{
            "result":true,
            "data":{"locale":"tr","categories":[
                {"category":"Gunaydin","query":"good morning","preview_url":"https://example.invalid/preview.gif","future_field":true},
                {"category":"Happy","query":"happy","preview_url":null}
            ]},"future_field":{}
        }""")

        assertEquals("tr", response.data.locale)
        assertEquals(CategoryDto("Gunaydin", "good morning", "https://example.invalid/preview.gif"), response.data.categories[0])
        assertNull(response.data.categories[1].previewUrl)
    }

    @Test
    fun `both category formats allow a genuinely empty result`() {
        listOf("[]", """{"categories":[]}""").forEach { data ->
            assertTrue(parse("""{"result":true,"data":$data}""").data.categories.isEmpty())
        }
    }

    @Test
    fun `malformed category data fails instead of being coerced into an empty list`() {
        listOf(
            "42", "{}", "[42]", "[null]", "[\" \"]",
            """{"categories":{}}""",
            """{"categories":["happy"]}""",
            """{"categories":[{"category":"happy"}]}""",
            """{"categories":[{"category":true,"query":"happy"}]}""",
            """{"categories":[],"locale":17}"""
        ).forEach { data ->
            assertThrows(JsonParseException::class.java) {
                parse("""{"result":true,"data":$data}""")
            }
        }
    }

    private fun parse(json: String): CategoriesResponseDto =
        gson.fromJson(json, CategoriesResponseDto::class.java)
}
