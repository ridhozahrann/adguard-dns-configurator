package dev.ridho.agdnsc.data.repository

import dev.ridho.agdnsc.FakePrefs
import dev.ridho.agdnsc.FakeVault
import dev.ridho.agdnsc.TestJson
import dev.ridho.agdnsc.core.cache.SettingsCache
import dev.ridho.agdnsc.core.network.ApiClient
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.AuthState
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

class SignInTest {

    private lateinit var server: MockWebServer
    private lateinit var dir: File
    private val vault = FakeVault()
    private val prefs = FakePrefs()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        dir = Files.createTempDirectory("agdnsc-signin").toFile()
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

    private fun enqueueSession() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"email":null}"""))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """[{"account_id":42,"access_level":"OWNER","owner_email":"a@b.c"}]"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"license_type":"STARTER","status":"ACTIVE","expiration_date":null}""")
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"requests":{"limit":300000,"used":10},
                   "devices":{"limit":5,"used":1},
                   "dns_servers":{"limit":5,"used":1},
                   "user_rules":{"limit":100,"used":0},
                   "access_rules":{"limit":100,"used":0},
                   "dedicated_ipv4":{"limit":0,"used":0}}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"items":[{"id":"srv-1","name":"Rumah","default":true,"devices_count":1}],
                   "navigation":{"next":null}}"""
            )
        )
    }

    @Test
    fun `login sukses menyimpan key dan memilih server default`() = runTest {
        enqueueSession()

        val result = repository().signIn("key-baru")

        assertTrue("hasil: $result", result is ApiResult.Success)
        assertEquals("key-baru", vault.key)
        assertEquals(42L, prefs.accountId)
        assertEquals("srv-1", prefs.serverId)

        val paths = (1..5).map { server.takeRequest().path }
        assertEquals(
            listOf(
                "/oapi/v1/user",
                "/oapi/v1/accounts",
                "/oapi/v1/account/license",
                "/oapi/v1/account/limits",
                "/oapi/v2/dns_servers?limit=100"
            ),
            paths
        )
    }
}
