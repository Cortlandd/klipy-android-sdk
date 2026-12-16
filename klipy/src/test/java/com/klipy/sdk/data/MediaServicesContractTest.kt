package com.klipy.sdk.data

import com.google.gson.JsonParser
import com.klipy.sdk.KlipySdk
import com.klipy.sdk.model.MediaRequestOptions
import com.klipy.sdk.model.ShareTriggerOptions
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.CopyOnWriteArrayList

class MediaServicesContractTest {

    @Test
    fun `all media endpoints use the configured host key method and payload`() = runBlocking {
        val families = listOf(
            "gifs" to GifService::class.java,
            "stickers" to StickersService::class.java,
            "clips" to ClipsService::class.java,
            "static-memes" to MemesService::class.java
        )
        for (host in listOf("api.klipy.com", "api-playground.klipy.com")) {
            for ((family, serviceType) in families) {
                val requests = CopyOnWriteArrayList<Request>()
                val client = OkHttpClient.Builder().addInterceptor { chain ->
                    val request = chain.request()
                    requests += request
                    val body = when {
                        request.url.encodedPath.endsWith("/categories") ->
                            """{"result":true,"data":{"categories":[]}}"""
                        request.method == "GET" ->
                            """{"result":true,"data":{"data":[],"has_next":false}}"""
                        else -> """{"result":true}"""
                    }
                    Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                        .code(200).message("OK")
                        .body(body.toResponseBody("application/json".toMediaType())).build()
                }.build()
                try {
                    val service = Retrofit.Builder()
                        .baseUrl(KlipySdk.apiBaseUrl("$family-test-key", "https://$host/api/v1"))
                        .client(client)
                        .addConverterFactory(GsonConverterFactory.create(createApiGson()))
                        .build().create(serviceType)
                    val source = MediaDataSourceImpl(ApiCallHelper(), service, MediaItemMapperImpl(),
                        object : DeviceInfoProvider {
                            override fun getDeviceId() = "sdk-test-customer"
                            override fun getUserAgent(): String? = null
                            override fun getCarrier(): String? = null
                            override fun getNetworkOperator(): String? = null
                        })
                    val options = MediaRequestOptions(locale = "en-US")
                    source.getCategories(options).getOrThrow()
                    source.getMediaData("trending", options).getOrThrow()
                    source.getMediaData("hello", options).getOrThrow()
                    source.getMediaData("recent", options).getOrThrow()
                    source.getItems(emptyList(), listOf("sample-slug")).getOrThrow()
                    source.getItems(listOf("42"), emptyList()).getOrThrow()
                    source.triggerShare("sample-slug", ShareTriggerOptions(searchQuery = "hello")).getOrThrow()
                    source.triggerView("sample-slug").getOrThrow()
                    source.report("sample-slug", "test-reason").getOrThrow()
                    source.hideFromRecent("sample-slug").getOrThrow()

                    assertEquals(List(10) { host }, requests.map { it.url.host })
                    assertEquals(List(6) { "GET" } + List(3) { "POST" } + "DELETE", requests.map { it.method })
                    val prefix = "/api/v1/$family-test-key/$family"
                    assertEquals(listOf(
                        "$prefix/categories", "$prefix/trending", "$prefix/search",
                        "$prefix/recent/sdk-test-customer", "$prefix/items", "$prefix/items",
                        "$prefix/share/sample-slug", "$prefix/view/sample-slug",
                        "$prefix/report/sample-slug", "$prefix/recent/sdk-test-customer"
                    ), requests.map { it.url.encodedPath })
                    assertEquals("en-US", requests[0].url.queryParameter("locale"))
                    for (request in requests.subList(1, 4)) {
                        assertEquals("1", request.url.queryParameter("page"))
                        assertEquals("24", request.url.queryParameter("per_page"))
                    }
                    for (request in requests.subList(1, 3)) {
                        assertEquals("sdk-test-customer", request.url.queryParameter("customer_id"))
                        assertEquals("en-US", request.url.queryParameter("locale"))
                    }
                    assertEquals("hello", requests[2].url.queryParameter("q"))
                    assertNull(requests[4].url.queryParameter("ids"))
                    assertEquals("sample-slug", requests[4].url.queryParameter("slugs"))
                    assertEquals("42", requests[5].url.queryParameter("ids"))
                    assertNull(requests[5].url.queryParameter("slugs"))
                    for (index in 6..8) {
                        val body = JsonParser.parseString(Buffer().also { requests[index].body!!.writeTo(it) }
                            .readUtf8()).asJsonObject
                        assertEquals("sdk-test-customer", body["customer_id"].asString)
                        when (index) {
                            6 -> assertEquals("hello", body["q"].asString)
                            7 -> assertEquals(setOf("customer_id"), body.keySet())
                            8 -> assertEquals("test-reason", body["reason"].asString)
                        }
                    }
                    assertEquals("sample-slug", requests[9].url.queryParameter("slug"))
                    requests.forEach { assertNull(it.header("Authorization")) }
                } finally {
                    client.dispatcher.executorService.shutdown()
                    client.connectionPool.evictAll()
                }
            }
        }
    }

    @Test
    fun `gif search uses the documented Klipy query parameters`() {
        val method = GifService::class.java.declaredMethods.single { it.name == "search" }

        assertEquals("gifs/search", method.requireAnnotation(GET::class.java).value)
        assertEquals(
            listOf("q", "page", "per_page", "customer_id", "locale", "content_filter", "format_filter"),
            queryNames(method)
        )
    }

    @Test
    fun `gif trending uses customer_id instead of the legacy customerId query name`() {
        val method = GifService::class.java.declaredMethods.single { it.name == "getTrending" }

        assertEquals("gifs/trending", method.requireAnnotation(GET::class.java).value)
        val queries = queryNames(method)
        assertEquals(listOf("page", "per_page", "customer_id", "locale", "format_filter"), queries)
        assertFalse(queries.contains("customerId"))
    }

    @Test
    fun `sticker clip and meme services expose the documented items endpoints`() {
        assertEquals(
            "stickers/items",
            StickersService::class.java.declaredMethods
                .single { it.name == "getItems" }
                .requireAnnotation(GET::class.java)
                .value
        )
        assertEquals(
            "clips/items",
            ClipsService::class.java.declaredMethods
                .single { it.name == "getItems" }
                .requireAnnotation(GET::class.java)
                .value
        )
        assertEquals(
            "static-memes/items",
            MemesService::class.java.declaredMethods
                .single { it.name == "getItems" }
                .requireAnnotation(GET::class.java)
                .value
        )
    }

    @Test
    fun `share and report contracts match the live Klipy docs`() {
        val shareMethod = GifService::class.java.declaredMethods.single { it.name == "triggerShare" }
        val reportMethod = GifService::class.java.declaredMethods.single { it.name == "report" }
        val hideMethod = GifService::class.java.declaredMethods.single { it.name == "hideFromRecent" }

        assertEquals("gifs/share/{slug}", shareMethod.requireAnnotation(POST::class.java).value)
        assertEquals(listOf("slug"), pathNames(shareMethod))
        assertEquals(1, bodyCount(shareMethod))

        assertEquals("gifs/report/{slug}", reportMethod.requireAnnotation(POST::class.java).value)
        assertEquals(listOf("slug"), pathNames(reportMethod))
        assertEquals(1, bodyCount(reportMethod))

        assertEquals("gifs/recent/{customerId}", hideMethod.requireAnnotation(DELETE::class.java).value)
        assertEquals(listOf("customerId"), pathNames(hideMethod))
        assertEquals(listOf("slug"), queryNames(hideMethod))
    }

    private fun queryNames(method: java.lang.reflect.Method): List<String> =
        method.parameterAnnotations.mapNotNull { annotations ->
            annotations.filterIsInstance<Query>().firstOrNull()?.value
        }

    private fun pathNames(method: java.lang.reflect.Method): List<String> =
        method.parameterAnnotations.mapNotNull { annotations ->
            annotations.filterIsInstance<Path>().firstOrNull()?.value
        }

    private fun bodyCount(method: java.lang.reflect.Method): Int =
        method.parameterAnnotations.count { annotations ->
            annotations.any { it is Body }
        }

    private fun <T : Annotation> java.lang.reflect.Method.requireAnnotation(annotation: Class<T>): T =
        requireNotNull(getAnnotation(annotation)) {
            "Expected ${annotation.simpleName} on ${declaringClass.simpleName}.${name}"
        }
}
