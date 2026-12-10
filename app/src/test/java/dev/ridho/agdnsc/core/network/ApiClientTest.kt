package dev.ridho.agdnsc.core.network

import dev.ridho.agdnsc.TestJson
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ApiClientTest {

    private lateinit var server: MockWebServer
    private lateinit var api: ApiClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = ApiClient(
            http = OkHttpClient(),
            json = TestJson.instance,
            baseUrl = server.url("/oapi/").toString()
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `401 dipetakan ke Unauthorized tanpa body`() = runTest {
        server.enqueue(MockResponse().setResponseCode(401))

        val result = api.get("v1/user")

        assertTrue(result is ApiResult.Failure)
        assertEquals(ApiError.Unauthorized, (result as ApiResult.Failure).error)
    }

    @Test
    fun `429 membawa error code dan Retry-After`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(429)
                .setHeader("Retry-After", "7")
                .setBody("""{"error_code":"TOO_MANY_REQUESTS","message":"slow down"}""")
        )

        // PUT tidak di-retry otomatis, jadi test tidak menunggu 7 detik.
        val result = api.put("v1/dns_servers/s1/settings", buildJsonObject { put("a", true) })

        val error = (result as ApiResult.Failure).error as ApiError.Http
        assertEquals(429, error.status)
        assertEquals("TOO_MANY_REQUESTS", error.code)
        assertEquals(7L, error.retryAfterSeconds)
        assertTrue(ErrorMapper.isRateLimited(error))
    }

    @Test
    fun `error field limit membawa daftar field`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(400)
                .setBody(
                    """{"error_code":"FIELD_REACHED_LIMIT","message":"too many",
                       "fields":[{"field":"user_rules_settings.rules","msg":"max 100"}]}"""
                )
        )

        val result = api.put("v1/dns_servers/s1/settings", buildJsonObject { put("a", true) })
        val error = (result as ApiResult.Failure).error as ApiError.Http

        assertEquals("FIELD_REACHED_LIMIT", error.code)
        assertEquals(1, error.fields.size)
        assertEquals("user_rules_settings.rules", error.fields.first().field)
        assertTrue(ErrorMapper.isLimitError(error))
    }

    @Test
    fun `PUT 200 kosong tetap sukses`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody(""))

        val result = api.put("v1/dns_servers/s1/settings", buildJsonObject { put("a", true) })

        assertTrue(result is ApiResult.Success)
        assertEquals(200, (result as ApiResult.Success).data.status)
        assertEquals("", result.data.body)
    }

    @Test
    fun `Authorization dan X-Account-Id dikirim oleh interceptor`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))
        val auth = AuthState().apply {
            apiKey = "secret-key"
            accountId = 42L
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(auth))
            .addInterceptor(AccountInterceptor(auth))
            .build()
        val authed = ApiClient(client, TestJson.instance, server.url("/oapi/").toString())

        authed.get("v1/user")

        val request = server.takeRequest()
        assertEquals("ApiKey secret-key", request.getHeader("Authorization"))
        assertEquals("42", request.getHeader("X-Account-Id"))
    }
}
