package com.klipy.sdk.data

import com.klipy.sdk.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Tests for mapping clip DTOs into [MediaItem]s.
 */
class MediaItemMapperClipTest {

    private val mapper = MediaItemMapperImpl()

    @Test
    fun `mapToDomain maps clip dto into clip media item`() {
        val dto = MediaItemDto.ClipMediaItemDto(
            slug = "awesome-clip",
            title = "Awesome clip",
            blurPreview = null,
            fileMeta = FileTypesDto(
                gif = FileMetaDataDto(
                    url = "https://cdn.example.com/clip/selector.gif",
                    width = 200,
                    height = 150
                ),
                mp4 = FileMetaDataDto(
                    url = "https://cdn.example.com/clip/preview.mp4",
                    width = 400,
                    height = 300
                )
            ),
            file = ClipFileDto(
                gif = "https://cdn.example.com/clip/selector.gif",
                mp4 = "https://cdn.example.com/clip/preview.mp4",
                webp = null
            ),
            type = "clip"
        )

        val result = mapper.mapToDomain(dto)
        assertNotNull(result)
        requireNotNull(result)

        assertEquals("awesome-clip", result.id)
        assertEquals(MediaType.CLIP, result.mediaType)
        assertEquals("Awesome clip", result.title)
        assertNull(result.blurPreview)

        requireNotNull(result.lowQualityMetaData)
        requireNotNull(result.highQualityMetaData)

        assertEquals("https://cdn.example.com/clip/selector.gif", result.lowQualityMetaData!!.url)
        assertEquals(200, result.lowQualityMetaData!!.width)
        assertEquals(150, result.lowQualityMetaData!!.height)

        assertEquals("https://cdn.example.com/clip/preview.mp4", result.highQualityMetaData!!.url)
        assertEquals(400, result.highQualityMetaData!!.width)
        assertEquals(300, result.highQualityMetaData!!.height)
    }

    @Test
    fun `mapToDomain falls back to the preview asset when clip selector data is missing`() {
        val dto = MediaItemDto.ClipMediaItemDto(
            slug = "preview-only-clip",
            title = "Preview only clip",
            fileMeta = FileTypesDto(
                mp4 = FileMetaDataDto(
                    url = "https://cdn.example.com/clip/preview.mp4",
                    width = 400,
                    height = 300
                )
            ),
            file = ClipFileDto(
                gif = null,
                mp4 = "https://cdn.example.com/clip/preview.mp4",
                webp = null
            ),
            type = "clip"
        )

        val result = mapper.mapToDomain(dto)
        assertNotNull(result)
        requireNotNull(result)

        assertEquals("preview-only-clip", result.id)
        assertEquals("https://cdn.example.com/clip/preview.mp4", result.lowQualityMetaData?.url)
        assertEquals("https://cdn.example.com/clip/preview.mp4", result.highQualityMetaData?.url)
    }

    @Test
    fun `current clip responses map thumbnail and video URLs with their format dimensions`() {
        val dto = decodeClip("""{
            "slug":"current-clip",
            "title":"Current clip",
            "type":"clip",
            "file":{
                "url":"https://cdn.example.com/current/video.mp4",
                "thumbnail_url":"https://cdn.example.com/current/thumbnail.gif",
                "thumbnail_url_webp":"https://cdn.example.com/current/thumbnail.webp"
            },
            "file_meta":{
                "gif":{"width":200,"height":150},
                "webp":{"width":240,"height":180},
                "mp4":{"width":400,"height":300}
            }
        }""")

        val result = requireNotNull(mapper.mapToDomain(dto))

        assertEquals("current-clip", result.id)
        assertEquals(MediaType.CLIP, result.mediaType)
        assertEquals("https://cdn.example.com/current/thumbnail.gif", result.lowQualityMetaData?.url)
        assertEquals(200, result.lowQualityMetaData?.width)
        assertEquals(150, result.lowQualityMetaData?.height)
        assertEquals("https://cdn.example.com/current/video.mp4", result.highQualityMetaData?.url)
        assertEquals(400, result.highQualityMetaData?.width)
        assertEquals(300, result.highQualityMetaData?.height)
    }

    @Test
    fun `current clip responses can render a WebP thumbnail without GIF or video assets`() {
        val dto = decodeClip("""{
            "slug":"webp-only-clip",
            "type":"clip",
            "file":{"thumbnail_url_webp":"https://cdn.example.com/current/thumbnail.webp"},
            "file_meta":{"webp":{"width":240,"height":180}}
        }""")

        val result = requireNotNull(mapper.mapToDomain(dto))

        assertEquals("https://cdn.example.com/current/thumbnail.webp", result.lowQualityMetaData?.url)
        assertEquals(240, result.lowQualityMetaData?.width)
        assertEquals(180, result.lowQualityMetaData?.height)
        assertEquals(result.lowQualityMetaData, result.highQualityMetaData)
    }

    @Test
    fun `current clip responses can render the video when thumbnail assets are absent`() {
        val dto = decodeClip("""{
            "slug":"video-only-clip",
            "type":"clip",
            "file":{"url":"https://cdn.example.com/current/video.mp4"},
            "file_meta":{"mp4":{"width":400,"height":300}}
        }""")

        val result = requireNotNull(mapper.mapToDomain(dto))

        assertEquals("https://cdn.example.com/current/video.mp4", result.lowQualityMetaData?.url)
        assertEquals(400, result.lowQualityMetaData?.width)
        assertEquals(300, result.lowQualityMetaData?.height)
        assertEquals(result.lowQualityMetaData, result.highQualityMetaData)
    }

    private fun decodeClip(json: String): MediaItemDto.ClipMediaItemDto =
        createApiGson().fromJson(json, MediaItemDto::class.java) as MediaItemDto.ClipMediaItemDto
}
