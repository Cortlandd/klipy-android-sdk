package com.klipy.sdk.data

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import java.lang.reflect.Type

/** The converter used by every media service, including categories. */
internal fun createApiGson(): Gson = GsonBuilder()
    .registerTypeAdapter(MediaItemDto::class.java, MediaItemDtoDeserializer())
    .registerTypeAdapter(CategoriesDataDto::class.java, CategoriesDataDtoDeserializer())
    .create()

/** Supports the two category data formats returned by existing Klipy app keys. */
private class CategoriesDataDtoDeserializer : JsonDeserializer<CategoriesDataDto> {
    override fun deserialize(
        json: JsonElement,
        typeOfT: Type,
        context: JsonDeserializationContext
    ): CategoriesDataDto {
        if (json.isJsonArray) {
            return CategoriesDataDto(categories = json.asJsonArray.map { value ->
                val title = value.requireString("category")
                CategoryDto(category = title, query = title, previewUrl = null)
            })
        }
        if (!json.isJsonObject) throw JsonParseException("Invalid categories data format")

        val data = json.asJsonObject
        val categories = data.get("categories")
            ?.takeIf { it.isJsonArray }
            ?: throw JsonParseException("Missing categories array")
        return CategoriesDataDto(
            locale = data.optionalString("locale"),
            categories = categories.asJsonArray.map { value ->
                if (!value.isJsonObject) throw JsonParseException("Invalid category record")
                val category = value.asJsonObject
                CategoryDto(
                    category = category.get("category").requireString("category"),
                    query = category.get("query").requireString("query"),
                    previewUrl = category.optionalString("preview_url")
                )
            }
        )
    }

    private fun JsonElement?.requireString(field: String): String {
        if (this == null || !isJsonPrimitive || !asJsonPrimitive.isString) {
            throw JsonParseException("Invalid category $field")
        }
        return asString.takeIf { it.isNotBlank() }
            ?: throw JsonParseException("Empty category $field")
    }

    private fun JsonObject.optionalString(field: String): String? {
        val value = get(field)?.takeUnless { it.isJsonNull } ?: return null
        if (!value.isJsonPrimitive || !value.asJsonPrimitive.isString) {
            throw JsonParseException("Invalid category $field")
        }
        return value.asString
    }
}
