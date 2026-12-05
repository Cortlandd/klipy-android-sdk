package com.klipy.sdk.data

import com.klipy.sdk.model.MediaRequestOptions
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.Response
import java.io.IOException
import java.util.concurrent.CancellationException

class MediaDataSourceApiCompatibilityTest {
    private val options = MediaRequestOptions()

    @Test
    fun `a failed first page is retryable for search trending and recent`() = runBlocking {
        listOf("happy", "trending", "recent").forEach { filter ->
            val service = ScriptedMediaService()
            val source = source(service)
            service.mediaResponse = { throw IOException("offline") }
            assertTrue(source.getMediaData(filter, options).isFailure)

            service.mediaResponse = { page(hasNext = true) }
            assertTrue(source.getMediaData(filter, options).isSuccess)
            assertTrue(source.getMediaData(filter, options).isSuccess)
            assertEquals(listOf(1, 1, 2), service.pages)
        }
    }

    @Test
    fun `a failed later page is retried without skipping or discarding successful pages`() = runBlocking {
        val service = ScriptedMediaService()
        val source = source(service)
        source.getMediaData("happy", options).getOrThrow()
        service.mediaResponse = { Response.error(503, "unavailable".toResponseBody()) }
        assertTrue(source.getMediaData("happy", options).isFailure)
        service.mediaResponse = { page(hasNext = false) }
        source.getMediaData("happy", options).getOrThrow()
        source.getMediaData("happy", options).getOrThrow()

        assertEquals(listOf(1, 2, 2), service.pages)
    }

    @Test
    fun `a valid empty last page stops requests until filter or options change or reset`() = runBlocking {
        val service = ScriptedMediaService().apply { mediaResponse = { page(hasNext = false) } }
        val source = source(service)
        repeat(2) { assertTrue(source.getMediaData("happy", options).getOrThrow().mediaItems.isEmpty()) }
        source.getMediaData("sad", options).getOrThrow()
        source.getMediaData("sad", MediaRequestOptions(locale = "tr")).getOrThrow()
        source.reset()
        source.getMediaData("sad", options).getOrThrow()

        assertEquals(listOf(1, 1, 1, 1), service.pages)
    }

    @Test
    fun `HTTP success with a failed or incomplete media envelope is not an empty feed`() = runBlocking {
        listOf(
            MediaItemResponseDto(result = false, data = DataDto(data = emptyList())),
            MediaItemResponseDto(result = true),
            MediaItemResponseDto(result = true, data = DataDto())
        ).forEach { invalid ->
            val service = ScriptedMediaService().apply { mediaResponse = { Response.success(invalid) } }
            val source = source(service)
            assertTrue(source.getMediaData("happy", options).exceptionOrNull() is InvalidApiResponseException)
            assertTrue(source.getItems(ids = listOf("1"), slugs = emptyList()).exceptionOrNull() is InvalidApiResponseException)
            service.mediaResponse = { page(hasNext = false) }
            source.getMediaData("happy", options).getOrThrow()
            assertEquals(listOf(1, 1), service.pages)
        }
    }

    @Test
    fun `valid empty items without optional metadata stay successful`() = runBlocking {
        val service = ScriptedMediaService().apply { mediaResponse = { page(hasNext = false) } }
        val data = source(service).getItems(ids = emptyList(), slugs = listOf("happy")).getOrThrow()

        assertTrue(data.mediaItems.isEmpty())
        assertEquals(0, data.itemMinWidth)
        assertEquals(0f, data.adMaxResizePercentage)
    }

    @Test
    fun `category failures are not cached and missing data cannot become empty categories`() = runBlocking {
        val gson = createApiGson()
        listOf("""{"result":false,"data":[]}""", """{"result":true}""").forEach { json ->
            val service = ScriptedMediaService().apply {
                categoriesResponse = Response.success(gson.fromJson(json, CategoriesResponseDto::class.java))
            }
            val source = source(service)
            assertTrue(source.getCategories(options).exceptionOrNull() is InvalidApiResponseException)
            service.categoriesResponse = Response.success(gson.fromJson(
                """{"result":true,"data":["happy"]}""", CategoriesResponseDto::class.java
            ))
            assertEquals("happy", source.getCategories(options).getOrThrow().single().query)
            source.getCategories(options).getOrThrow()
            source.getCategories(MediaRequestOptions(locale = "tr")).getOrThrow()
            assertEquals(3, service.categoryCalls)
        }
    }

    @Test
    fun `cancelled requests propagate cancellation and retry the same page`() = runBlocking {
        val service = ScriptedMediaService().apply {
            mediaResponse = { throw CancellationException("cancelled") }
        }
        val source = source(service)
        try {
            source.getMediaData("happy", options)
            fail("Cancellation must not become an ordinary failed result")
        } catch (_: CancellationException) {
            // The owner can now cancel an obsolete request without publishing an error state.
        }
        service.mediaResponse = { page(hasNext = false) }
        source.getMediaData("happy", options).getOrThrow()
        assertEquals(listOf(1, 1), service.pages)
    }

    private fun source(service: MediaService) = MediaDataSourceImpl(
        ApiCallHelper(), service, MediaItemMapperImpl(), object : DeviceInfoProvider {
            override fun getDeviceId() = "test-customer"
            override fun getUserAgent(): String? = null
            override fun getCarrier(): String? = null
            override fun getNetworkOperator(): String? = null
        }
    )

    private class ScriptedMediaService : MediaService {
        val pages = mutableListOf<Int>()
        var categoryCalls = 0
        var mediaResponse: () -> Response<MediaItemResponseDto> = { page(hasNext = true) }
        var categoriesResponse = Response.success(CategoriesResponseDto(true, CategoriesDataDto()))

        override suspend fun getCategories(locale: String?): Response<CategoriesResponseDto> {
            categoryCalls++
            return categoriesResponse
        }

        override suspend fun getTrending(page: Int, perPage: Int, customerId: String, locale: String?, formatFilter: String?) = request(page)
        override suspend fun getRecent(customerId: String, page: Int, perPage: Int) = request(page)
        override suspend fun search(query: String, page: Int, perPage: Int, customerId: String, locale: String?, contentFilter: String?, formatFilter: String?) = request(page)
        override suspend fun getItems(ids: String, slugs: String) = mediaResponse()
        override suspend fun triggerShare(slug: String, request: TriggerViewRequestDto): Response<Any> = error("Unused")
        override suspend fun triggerView(slug: String, request: TriggerViewRequestDto): Response<Any> = error("Unused")
        override suspend fun report(slug: String, request: ReportRequestDto): Response<Any> = error("Unused")
        override suspend fun hideFromRecent(customerId: String, slug: String): Response<Any> = error("Unused")

        private fun request(page: Int): Response<MediaItemResponseDto> {
            pages += page
            return mediaResponse()
        }
    }

    private companion object {
        fun page(hasNext: Boolean): Response<MediaItemResponseDto> = Response.success(
            MediaItemResponseDto(result = true, data = DataDto(data = emptyList(), hasNext = hasNext))
        )
    }
}
