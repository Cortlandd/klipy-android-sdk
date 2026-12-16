package com.klipy.sdk

import android.content.Context
import com.klipy.sdk.data.GifService
import com.klipy.sdk.data.TriggerViewRequestDto
import com.klipy.sdk.data.createApiGson
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.lang.reflect.Modifier

class KlipySdkTest {

    @Test
    fun `the default API root remains Production`() {
        assertEquals(
            "https://api.klipy.com/api/v1/test-key/",
            KlipySdk.apiBaseUrl("test-key").toString()
        )
    }

    @Test
    fun `explicit Playground roots retain the API path with or without a trailing slash`() {
        listOf(
            "https://api-playground.klipy.com/api/v1",
            "https://api-playground.klipy.com/api/v1/"
        ).forEach { root ->
            assertEquals(
                "https://api-playground.klipy.com/api/v1/test-key/",
                KlipySdk.apiBaseUrl("test-key", root).toString()
            )
        }
    }

    @Test
    fun `the API key is encoded as one path segment`() {
        val base = KlipySdk.apiBaseUrl("key/with?query#fragment%value")

        assertEquals("/api/v1/key%2Fwith%3Fquery%23fragment%25value/", base.encodedPath)
        assertEquals(listOf("api", "v1", "key/with?query#fragment%value", ""), base.pathSegments)
        assertNull(base.query)
        assertNull(base.fragment)
    }

    @Test
    fun `existing key trailing separators are normalized`() {
        assertEquals(
            "https://api.klipy.com/api/v1/test-key/",
            KlipySdk.apiBaseUrl("test-key///").toString()
        )
    }

    @Test
    fun `existing static factory and default helper signatures remain available`() {
        val context = Context::class.java
        val string = String::class.java
        val boolean = Boolean::class.javaPrimitiveType!!
        val integer = Int::class.javaPrimitiveType!!
        val config = KlipyClientConfig::class.java

        listOf(
            arrayOf(context, string, boolean),
            arrayOf(context, string, config, boolean),
            arrayOf(context, string, string, config, boolean)
        ).forEach { signature ->
            val factory = KlipySdk::class.java.getDeclaredMethod("create", *signature)
            assertTrue(Modifier.isStatic(factory.modifiers))
            assertEquals(KlipyRepository::class.java, factory.returnType)
        }
        listOf(
            arrayOf(context, string, boolean, integer, Any::class.java),
            arrayOf(context, string, config, boolean, integer, Any::class.java)
        ).forEach { signature ->
            val helper = KlipySdk::class.java.getDeclaredMethod("create\$default", *signature)
            assertTrue(Modifier.isStatic(helper.modifiers))
            assertEquals(KlipyRepository::class.java, helper.returnType)
        }
    }

    @Test
    fun `category and share requests use their configured root and key`() = runBlocking {
        listOf("api.klipy.com", "api-playground.klipy.com").forEach { host ->
            val requests = mutableListOf<Request>()
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                requests += request
                val body = if (request.method == "GET") """{"result":true,"data":[]}""" else "{}"
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }.build()
            val service = Retrofit.Builder()
                .baseUrl(KlipySdk.apiBaseUrl("test-key", "https://$host/api/v1"))
                .client(client)
                .addConverterFactory(GsonConverterFactory.create(createApiGson()))
                .build()
                .create(GifService::class.java)

            assertTrue(service.getCategories("en-US").isSuccessful)
            assertTrue(service.triggerShare("sample-slug", TriggerViewRequestDto("installation-id", "hello")).isSuccessful)

            assertEquals(listOf(host, host), requests.map { it.url.host })
            assertEquals("/api/v1/test-key/gifs/categories", requests[0].url.encodedPath)
            assertEquals("en-US", requests[0].url.queryParameter("locale"))
            assertEquals("/api/v1/test-key/gifs/share/sample-slug", requests[1].url.encodedPath)
            val body = Buffer().also { requests[1].body!!.writeTo(it) }.readUtf8()
            assertEquals("""{"customer_id":"installation-id","q":"hello"}""", body)
        }
    }
}
