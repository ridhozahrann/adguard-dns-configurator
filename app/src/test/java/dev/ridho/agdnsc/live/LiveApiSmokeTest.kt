package dev.ridho.agdnsc.live

import dev.ridho.agdnsc.TestJson
import dev.ridho.agdnsc.core.cache.SettingsCache
import dev.ridho.agdnsc.core.network.AccountInterceptor
import dev.ridho.agdnsc.core.network.ApiClient
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.AuthInterceptor
import dev.ridho.agdnsc.core.network.AuthState
import dev.ridho.agdnsc.data.mapper.DnsSettingsPatch
import dev.ridho.agdnsc.data.repository.DnsServerRepository
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Smoke test opsional ke API AdGuard DNS nyata.
 *
 * Aktif hanya jika environment variable berikut tersedia:
 * ADGUARD_API_KEY, ADGUARD_ACCOUNT_ID, ADGUARD_SERVER_ID.
 *
 * Test mengirim PUT dengan nilai yang sama (no-op), jadi tidak mengubah konfigurasi.
 */
class LiveApiSmokeTest {

    private val apiKey = System.getenv("ADGUARD_API_KEY")
    private val accountId = System.getenv("ADGUARD_ACCOUNT_ID")?.toLongOrNull()
    private val serverId = System.getenv("ADGUARD_SERVER_ID")

    @Test
    fun `patch minimal no-op diterima dan settings tidak berubah`() = runTest {
        assumeTrue(
            "Env ADGUARD_API_KEY/ACCOUNT_ID/SERVER_ID tidak diset",
            !apiKey.isNullOrBlank() && accountId != null && !serverId.isNullOrBlank()
        )

        val json = TestJson.instance
        val auth = AuthState().apply {
            this.apiKey = this@LiveApiSmokeTest.apiKey
            this.accountId = this@LiveApiSmokeTest.accountId
        }
        val http = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(auth))
            .addInterceptor(AccountInterceptor(auth))
            .build()
        val api = ApiClient(http, json)
        val dir = Files.createTempDirectory("agdnsc-live").toFile()

        try {
            val repo = DnsServerRepository(api, SettingsCache(dir, json), json)

            val beforeResult = repo.fetchSettings(serverId!!)
            assertTrue("GET settings gagal: $beforeResult", beforeResult is ApiResult.Success)
            val before = (beforeResult as ApiResult.Success).data

            val patch = DnsSettingsPatch()
                .protectionEnabled(before.protectionEnabled)
                .blockTtlSeconds(before.blockTtlSeconds)
                .nestedBoolean("safebrowsing_settings", "enabled", before.safebrowsing.enabled)
                .nestedBoolean(
                    "parental_control_settings",
                    "block_adult_websites_enabled",
                    before.parental.blockAdult
                )
                .nestedBoolean("filter_lists_settings", "enabled", before.filterLists.enabled)
                .nestedBoolean("user_rules_settings", "enabled", before.userRules.enabled)
                .nestedBoolean(
                    "access_settings",
                    "block_known_scanners",
                    before.access.blockKnownScanners
                )
                .apply {
                    before.blockingMode.mode.apiValue?.let {
                        nestedString("blocking_mode_settings", "blocking_mode", it)
                    }
                }
                .build()

            val putResult = repo.patchSettings(serverId!!, patch)
            assertTrue("PUT settings gagal: $putResult", putResult is ApiResult.Success)

            val afterResult = repo.fetchSettings(serverId!!)
            assertTrue("GET settings setelah PUT gagal: $afterResult", afterResult is ApiResult.Success)
            val after = (afterResult as ApiResult.Success).data

            assertEquals(before, after)
        } finally {
            dir.deleteRecursively()
        }
    }
}
