package dev.ridho.agdnsc.data.repository

import dev.ridho.agdnsc.FakePrefs
import dev.ridho.agdnsc.FakeVault
import dev.ridho.agdnsc.TestJson
import dev.ridho.agdnsc.core.cache.SettingsCache
import dev.ridho.agdnsc.core.network.ApiClient
import dev.ridho.agdnsc.core.network.ApiError
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.AuthState
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SignIn401Test {

    private lateinit var server: MockWebServer
    private lateinit var dir: File
    private val vault = FakeVault()
    private val prefs = FakePrefs()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        dir = Files.createTempDirectory("agdnsc-401").toFile()
    }

    @After
    fun tearDown() {
        server.shutdown()
        dir.deleteRecursively()
    }

    private fun repository(): SessionRepository {
        val json = TestJson.instance
        val api = ApiClient(OkHttpClient(), json, server.url("/oapi/").toString())
        val cache = SettingsCache(File(dir, "settings"), json)
        return SessionRepository(
            api = api,
            vault = vault,
            prefs = prefs,
            authState = AuthState(),
            settingsCache = cache,
            serverRepository = DnsServerRepository(api, cache, json),
            json = json
        )
    }

    @Test
    fun `key salah tidak disimpan dan tidak crash`() = runTest {
        server.enqueue(MockResponse().setResponseCode(401))

        val result = repository().signIn("key-salah")

        assertTrue(result is ApiResult.Failure)
        assertTrue((result as ApiResult.Failure).error is ApiError.Unauthorized)
        assertNull(vault.key)
        assertNull(prefs.serverId)
        assertNull(prefs.accountId)
    }
}
