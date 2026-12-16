package com.klipy.sdk.data

import com.google.gson.JsonParseException
import com.klipy.sdk.model.MediaRequestOptions
import com.klipy.sdk.model.ShareTriggerOptions
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.io.File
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

    @Test
    fun `all mutation methods preserve successful acknowledgements and legacy bodies`() = runBlocking {
        val bodies = listOf<Any>(
            mapOf("result" to true),
            mapOf("message" to "recorded"),
            listOf("recorded"),
            "recorded",
            true
        )
        Mutation.entries.forEach { mutation ->
            bodies.forEach { body ->
                val service = ScriptedMediaService().apply {
                    mutationResponse = { Response.success(body) }
                }
                assertSame(body, source(service).mutate(mutation).getOrThrow())
            }
        }
    }

    @Test
    fun `all mutation methods reject explicit API failures despite HTTP success`() = runBlocking {
        val body = createApiGson().fromJson("""{"result":false,"message":"rejected"}""", Any::class.java)
        Mutation.entries.forEach { mutation ->
            val service = ScriptedMediaService().apply {
                mutationResponse = { Response.success(body) }
            }
            assertTrue(mutation.name, source(service).mutate(mutation).exceptionOrNull() is InvalidApiResponseException)
        }
    }

    @Test
    fun `all mutation methods reject malformed result attributes`() = runBlocking {
        listOf(null, "true", "false", 1.0, emptyList<Any>(), emptyMap<String, Any>()).forEach { invalid ->
            Mutation.entries.forEach { mutation ->
                val service = ScriptedMediaService().apply {
                    mutationResponse = { Response.success(mapOf("result" to invalid)) }
                }
                assertTrue(mutation.name, source(service).mutate(mutation).exceptionOrNull() is InvalidApiResponseException)
            }
        }
    }

    @Test
    fun `all mutation methods preserve HTTP failures`() = runBlocking {
        Mutation.entries.forEach { mutation ->
            val service = ScriptedMediaService().apply {
                mutationResponse = { Response.error(503, "unavailable".toResponseBody()) }
            }
            val error = source(service).mutate(mutation).exceptionOrNull()
            assertTrue(mutation.name, error is HttpException)
            assertEquals(503, (error as HttpException).code())
        }
    }

    @Test
    fun `all mutation methods require a response body including for HTTP 204`() = runBlocking {
        listOf(200, 204).forEach { status ->
            Mutation.entries.forEach { mutation ->
                val service = ScriptedMediaService().apply {
                    mutationResponse = { Response.success<Any>(status, null as Any?) }
                }
                assertTrue(mutation.name, source(service).mutate(mutation).exceptionOrNull() is EmptyResponseBodyException)
            }
        }
    }

    @Test
    fun `all mutation methods preserve malformed JSON failures`() = runBlocking {
        Mutation.entries.forEach { mutation ->
            val service = ScriptedMediaService().apply {
                mutationResponse = {
                    Response.success(createApiGson().fromJson("{\"result\":", Any::class.java))
                }
            }
            assertTrue(mutation.name, source(service).mutate(mutation).exceptionOrNull() is JsonParseException)
        }
    }

    @Test
    fun `all mutation methods preserve transport failures`() = runBlocking {
        Mutation.entries.forEach { mutation ->
            val error = IOException("offline")
            val service = ScriptedMediaService().apply { mutationResponse = { throw error } }
            assertSame(error, source(service).mutate(mutation).exceptionOrNull())
        }
    }

    @Test
    fun `all mutation methods propagate cancellation`() = runBlocking {
        Mutation.entries.forEach { mutation ->
            val cancellation = CancellationException("cancelled")
            val service = ScriptedMediaService().apply { mutationResponse = { throw cancellation } }
            try {
                source(service).mutate(mutation)
                fail("$mutation cancellation must propagate to its owner")
            } catch (error: CancellationException) {
                assertSame(cancellation, error)
            }
        }
    }

    @Test
    fun `optional live read captures decode and map through the SDK`() = runBlocking {
        val captureDirectory = System.getenv("KLIPY_SDK_LIVE_CAPTURES")
        assumeTrue("Live captures were not supplied", !captureDirectory.isNullOrBlank())
        val root = File(requireNotNull(captureDirectory))
        val gson = createApiGson()
        val captures = gson.fromJson(File(root, "manifest.json").readText(), Array<LiveCapture>::class.java)
        assertTrue("The capture manifest must contain reads", captures.isNotEmpty())

        captures.forEach { capture ->
            val label = "${capture.environment}/${capture.family}/${capture.operation}"
            assertEquals(label, 200, capture.http)
            assertEquals(label, true, capture.result)
            val json = File(root, capture.capture).readText()
            val service = ScriptedMediaService()
            if (capture.operation == "categories") {
                service.categoriesResponse = Response.success(gson.fromJson(json, CategoriesResponseDto::class.java))
                val result = source(service).getCategories(options)
                assertTrue(label, result.isSuccess)
                assertEquals(label, capture.rows, result.getOrThrow().size)
            } else {
                val response = gson.fromJson(json, MediaItemResponseDto::class.java)
                assertEquals(label, true, response.result)
                service.mediaResponse = { Response.success(response) }
                val source = source(service)
                val result = when (capture.operation) {
                    "search" -> source.getMediaData("hello", options)
                    "trending", "recent" -> source.getMediaData(capture.operation, options)
                    "items" -> source.getItems(ids = emptyList(), slugs = listOf("captured-item"))
                    else -> error("Unknown captured operation: $label")
                }
                assertTrue(label, result.isSuccess)
                val rows = requireNotNull(response.data?.data) { "Missing media rows: $label" }
                assertEquals(label, capture.rows, rows.size)
                if (rows.isNotEmpty()) {
                    assertTrue("Nonempty live response must yield usable media: $label", result.getOrThrow().mediaItems.isNotEmpty())
                }
            }
        }
    }

    private data class LiveCapture(
        val environment: String,
        val family: String,
        val operation: String,
        val http: Int,
        val capture: String,
        val result: Boolean,
        val rows: Int
    )

    private enum class Mutation { Share, View, Report, HideFromRecent }

    private suspend fun MediaDataSource.mutate(mutation: Mutation): Result<Any> = when (mutation) {
        Mutation.Share -> triggerShare("sample", ShareTriggerOptions(searchQuery = "hello"))
        Mutation.View -> triggerView("sample")
        Mutation.Report -> report("sample", "broken")
        Mutation.HideFromRecent -> hideFromRecent("sample")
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
        var mutationResponse: () -> Response<Any> = { Response.success(mapOf("result" to true)) }

        override suspend fun getCategories(locale: String?): Response<CategoriesResponseDto> {
            categoryCalls++
            return categoriesResponse
        }

        override suspend fun getTrending(page: Int, perPage: Int, customerId: String, locale: String?, formatFilter: String?) = request(page)
        override suspend fun getRecent(customerId: String, page: Int, perPage: Int) = request(page)
        override suspend fun search(query: String, page: Int, perPage: Int, customerId: String, locale: String?, contentFilter: String?, formatFilter: String?) = request(page)
        override suspend fun getItems(ids: String?, slugs: String?) = mediaResponse()
        override suspend fun triggerShare(slug: String, request: TriggerViewRequestDto): Response<Any> = mutationResponse()
        override suspend fun triggerView(slug: String, request: TriggerViewRequestDto): Response<Any> = mutationResponse()
        override suspend fun report(slug: String, request: ReportRequestDto): Response<Any> = mutationResponse()
        override suspend fun hideFromRecent(customerId: String, slug: String): Response<Any> = mutationResponse()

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
