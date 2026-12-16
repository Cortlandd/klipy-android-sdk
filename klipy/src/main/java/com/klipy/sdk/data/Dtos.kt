package com.klipy.sdk.data

import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName
import com.klipy.sdk.model.Category
import java.lang.reflect.Type

data class CategoriesResponseDto(
    @SerializedName("result")
    val result: Boolean,

    @SerializedName("data")
    val data: CategoriesDataDto
)

data class CategoriesDataDto(
    @SerializedName("locale")
    val locale: String? = null,

    @SerializedName("categories")
    val categories: List<CategoryDto> = emptyList()
)

data class CategoryDto(
    @SerializedName("category")
    val category: String,

    @SerializedName("query")
    val query: String,

    @SerializedName("preview_url")
    val previewUrl: String?
)

fun CategoryDto.toDomain(): Category = Category(
    title = category,
    query = query,
    previewUrl = previewUrl
)

data class MediaItemResponseDto(
    @SerializedName("result")
    val result: Boolean? = null,
    @SerializedName("data")
    val data: DataDto? = null
)

data class DataDto(
    @SerializedName("data")
    val data: List<MediaItemDto>? = null,
    @SerializedName("has_next")
    val hasNext: Boolean? = null,
    @SerializedName("meta")
    val meta: MetaDto? = null
)

data class MetaDto(
    @SerializedName("item_min_width")
    val itemMinWidth: Int? = null,
    @SerializedName("ad_max_resize_percent")
    val adMaxResizePercentage: Int? = null
)

data class FileMetaDataDto(
    @SerializedName("url")
    val url: String? = null,
    @SerializedName("width")
    val width: Int? = null,
    @SerializedName("height")
    val height: Int? = null,
    @SerializedName("size")
    val size: Long? = null
)

data class FileTypesDto(
    @SerializedName("gif")
    val gif: FileMetaDataDto? = null,
    @SerializedName("webp")
    val webp: FileMetaDataDto? = null,
    @SerializedName("mp4")
    val mp4: FileMetaDataDto? = null,
    @SerializedName("png")
    val png: FileMetaDataDto? = null,
    @SerializedName("jpg")
    val jpg: FileMetaDataDto? = null
)

data class DimensionsDto(
    @SerializedName("hd")
    val hd: FileTypesDto? = null,
    @SerializedName("md")
    val md: FileTypesDto? = null,
    @SerializedName("sm")
    val sm: FileTypesDto? = null,
    @SerializedName("xs")
    val xs: FileTypesDto? = null
)

data class ClipFileDto(
    @SerializedName("gif")
    val gif: String? = null,
    @SerializedName("mp4")
    val mp4: String? = null,
    @SerializedName("webp")
    val webp: String? = null
) {
    // Wire-only fields preserve the existing constructor, component and copy signatures.
    @SerializedName("url")
    val url: String? = null
    @SerializedName("thumbnail_url")
    val thumbnailUrl: String? = null
    @SerializedName("thumbnail_url_webp")
    val thumbnailUrlWebp: String? = null
}

/**
 * Polymorphic media item for parsing JSON.
 */
sealed interface MediaItemDto {
    data class GeneralMediaItemDto(
        @SerializedName("slug")
        val slug: String? = null,
        @SerializedName("title")
        val title: String? = null,
        @SerializedName("blur_preview")
        val blurPreview: String? = null,
        @SerializedName("file")
        val file: DimensionsDto? = null,
        @SerializedName("type")
        val type: String? = null,
        @SerializedName("tags")
        val tags: List<String>? = null
    ) : MediaItemDto

    data class ClipMediaItemDto(
        @SerializedName("slug")
        val slug: String? = null,
        @SerializedName("title")
        val title: String? = null,
        @SerializedName("blur_preview")
        val blurPreview: String? = null,
        @SerializedName("file_meta")
        val fileMeta: FileTypesDto? = null,
        @SerializedName("file")
        val file: ClipFileDto? = null,
        @SerializedName("type")
        val type: String? = null,
        @SerializedName("tags")
        val tags: List<String>? = null
    ) : MediaItemDto

    data class AdMediaItemDto(
        @SerializedName("width")
        val width: Int? = null,
        @SerializedName("height")
        val height: Int? = null,
        @SerializedName("content")
        val content: String? = null,
        @SerializedName("type")
        val type: String? = null
    ) : MediaItemDto
}

data class TriggerViewRequestDto(
    @SerializedName("customer_id")
    val customerId: String,
    @SerializedName("q")
    val query: String? = null
)

data class ReportRequestDto(
    @SerializedName("customer_id")
    val customerId: String,
    @SerializedName("reason")
    val reason: String
)

class MediaItemDtoDeserializer : JsonDeserializer<MediaItemDto> {
    override fun deserialize(
        json: JsonElement,
        typeOfT: Type,
        context: JsonDeserializationContext
    ): MediaItemDto {
        val jsonObject = json.asJsonObject
        val type = jsonObject.get("type")?.asString

        return when (type) {
            "clip" -> context.deserialize(jsonObject, MediaItemDto.ClipMediaItemDto::class.java)
            "ad" -> context.deserialize(jsonObject, MediaItemDto.AdMediaItemDto::class.java)
            else -> context.deserialize(jsonObject, MediaItemDto.GeneralMediaItemDto::class.java)
        }
    }
}

/** Thrown when Retrofit returns a successful response but the body is null. */
class EmptyResponseBodyException : RuntimeException("Response body was null")

/** A successful HTTP status did not contain a successful, usable API response. */
class InvalidApiResponseException : RuntimeException("Klipy API returned an unsuccessful or incomplete response")
