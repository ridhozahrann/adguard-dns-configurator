package dev.ridho.agdnsc.data.repository

import dev.ridho.agdnsc.TestJson
import dev.ridho.agdnsc.core.cache.SettingsCache
import dev.ridho.agdnsc.core.network.ApiClient
import dev.ridho.agdnsc.core.network.ApiResult
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DnsServersFallbackTest {

    private lateinit var server: MockWebServer
    private lateinit var dir: File

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        dir = Files.createTempDirectory("agdnsc-fallback").toFile()
    }

    @After
    fun tearDown() {
        server.shutdown()
        dir.deleteRecursively()
    }

    @Test
    fun `v2 404 memakai v1`() = runTest {
        val json = TestJson.instance
        val api = ApiClient(OkHttpClient(), json, server.url("/oapi/").toString())
        val repo = DnsServerRepository(api, SettingsCache(File(dir, "settings"), json), json)

        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"error_code":"NOT_FOUND"}"""))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"items":[{"id":"legacy-1","name":"Lama","default":true,"devices_count":0}]}"""
            )
        )

        val result = repo.listServers()

        assertTrue("hasil: $result", result is ApiResult.Success)
        val servers = (result as ApiResult.Success).data
        assertEquals(listOf("legacy-1"), servers.map { it.id })
        assertEquals("/oapi/v2/dns_servers?limit=100", server.takeRequest().path)
        assertEquals("/oapi/v1/dns_servers?limit=100", server.takeRequest().path)
    }
}
