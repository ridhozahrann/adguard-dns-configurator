package dev.ridho.agdnsc.feature.home

import dev.ridho.agdnsc.domain.model.AccountLimits
import dev.ridho.agdnsc.domain.model.BlockingMode
import dev.ridho.agdnsc.domain.model.BlockingModeSettings
import dev.ridho.agdnsc.domain.model.FilterItem
import dev.ridho.agdnsc.domain.model.FilterList
import dev.ridho.agdnsc.domain.model.FilterListsSettings
import dev.ridho.agdnsc.domain.model.FixAction
import dev.ridho.agdnsc.domain.model.Limit
import dev.ridho.agdnsc.domain.model.ParentalSettings
import dev.ridho.agdnsc.domain.model.SafebrowsingSettings
import dev.ridho.agdnsc.domain.model.ServerSettings
import dev.ridho.agdnsc.domain.model.Severity
import dev.ridho.agdnsc.domain.model.UserRulesSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class HealthAuditTest {

    private val healthy = ServerSettings(
        protectionEnabled = true,
        blockingMode = BlockingModeSettings(mode = BlockingMode.NULL_IP),
        safebrowsing = SafebrowsingSettings(enabled = true, blockDangerousDomains = true, blockNrd = true),
        filterLists = FilterListsSettings(
            enabled = true,
            filters = listOf(FilterItem("1", true))
        )
    )

    private val healthyLimits = AccountLimits(requests = Limit(limit = 100, used = 10))

    @Test
    fun `konfigurasi lengkap mendapat 100`() {
        val report = HealthAudit.evaluate(healthy, devicesCount = 2, limits = healthyLimits)

        assertEquals(100, report.score)
        assertEquals(Severity.GOOD, report.severity)
        assertEquals(0, report.findings.size)
    }

    @Test
    fun `proteksi mati memotong 25 poin`() {
        val report = HealthAudit.evaluate(
            healthy.copy(protectionEnabled = false),
            devicesCount = 2,
            limits = healthyLimits
        )

        assertEquals(75, report.score)
        assertEquals(Severity.WARNING, report.severity)
        assertEquals("protection", report.findings.first().id)
    }

    @Test
    fun `konfigurasi terburuk mendapat 0`() {
        val bad = ServerSettings(
            protectionEnabled = false,
            blockingMode = BlockingModeSettings(mode = BlockingMode.NONE),
            safebrowsing = SafebrowsingSettings(enabled = false, blockDangerousDomains = false),
            filterLists = FilterListsSettings(enabled = false),
            userRules = UserRulesSettings(
                enabled = true,
                rules = listOf("||ads.example^", "@@||ads.example^"),
                rulesCount = 2
            )
        )

        val report = HealthAudit.evaluate(
            bad,
            devicesCount = 0,
            limits = AccountLimits(requests = Limit(limit = 100, used = 95))
        )

        assertEquals(0, report.score)
        assertEquals(Severity.CRITICAL, report.severity)
        assertEquals(
            setOf("protection", "filters", "safebrowsing", "blocking_mode", "rule_conflict", "devices", "quota"),
            report.findings.map { it.id }.toSet()
        )
    }

    @Test
    fun `aturan blokir dan izin yang sama terdeteksi konflik`() {
        assertEquals(
            true,
            HealthAudit.hasRuleConflict(listOf("||ads.example^", "@@||ads.example^"))
        )
        assertEquals(
            false,
            HealthAudit.hasRuleConflict(listOf("||ads.example^", "@@||ok.example^"))
        )
        assertEquals(
            false,
            HealthAudit.hasRuleConflict(listOf("! komentar", "", "   "))
        )
    }

    @Test
    fun `filter enabled tapi tidak ada item aktif tidak dihitung`() {
        val report = HealthAudit.evaluate(
            healthy.copy(filterLists = FilterListsSettings(enabled = true, filters = emptyList())),
            devicesCount = 2,
            limits = healthyLimits
        )

        assertEquals(80, report.score)
        assertEquals("filters", report.findings.first().id)
        assertEquals(FixAction.OpenFilters, report.findings.first().fix)
    }

    @Test
    fun `dua blocklist dasar dari keluarga sama terdeteksi tumpang tindih`() {
        val catalog = listOf(
            FilterList("hagezi_pro", "HaGeZi's Pro Blocklist", rulesCount = 150_000),
            FilterList("hagezi_pp", "HaGeZi's Pro++ Blocklist", rulesCount = 200_000),
            FilterList("oisd_small", "OISD Blocklist Small", rulesCount = 80_000)
        )
        val settings = healthy.copy(
            filterLists = FilterListsSettings(
                enabled = true,
                filters = listOf(
                    FilterItem("hagezi_pro", true),
                    FilterItem("hagezi_pp", true),
                    FilterItem("oisd_small", true)
                )
            )
        )

        val report = HealthAudit.evaluate(settings, 2, healthyLimits, catalog = catalog)
        assertEquals(
            setOf("filter_overlap", "filter_rules_high"),
            report.findings.map { it.id }.toSet()
        )
        assertEquals(FixAction.OpenFilters, report.findings.first().fix)
    }

    @Test
    fun `satu blocklist per keluarga tidak dianggap tumpang tindih`() {
        val catalog = listOf(
            FilterList("hagezi_pro", "HaGeZi's Pro Blocklist"),
            FilterList("oisd_small", "OISD Blocklist Small"),
            FilterList("hagezi_threat", "HaGeZi's Threat Intelligence Feeds")
        )
        val settings = healthy.copy(
            filterLists = FilterListsSettings(
                enabled = true,
                filters = catalog.map { FilterItem(it.id, true) }
            )
        )

        val report = HealthAudit.evaluate(settings, 2, healthyLimits, catalog = catalog)
        assertEquals(emptyList<String>(), report.findings.map { it.id })
    }

    @Test
    fun `jumlah aturan aktif di atas batas tier memunculkan peringatan`() {
        val catalog = listOf(
            FilterList("big", "Custom Big List", rulesCount = 120_000)
        )
        val settings = healthy.copy(
            filterLists = FilterListsSettings(
                enabled = true,
                filters = listOf(FilterItem("big", true))
            )
        )

        val report = HealthAudit.evaluate(
            settings,
            2,
            healthyLimits,
            catalog = catalog,
            licenseType = dev.ridho.agdnsc.domain.model.LicenseType.STARTER
        )
        assertEquals(listOf("filter_rules_high"), report.findings.map { it.id })
        assertEquals("120K", report.findings.first().arg)
    }

    @Test
    fun `konflik terdeteksi walau ada modifier dan aturan domain polos`() {
        assertEquals(
            true,
            HealthAudit.hasRuleConflict(
                listOf("||ads.example^\$important", "@@||ads.example^")
            )
        )
        assertEquals(
            true,
            HealthAudit.hasRuleConflict(listOf("ads.example", "@@||ads.example^"))
        )
        assertEquals(
            false,
            HealthAudit.hasRuleConflict(listOf("||sub.ads.example^", "@@||ads.example^"))
        )
    }

    @Test
    fun `advisory findings detect disabled user rules, parental bypass, filter bloat, and rule limit`() {
        val bloatedFilters = (1..6).map { FilterItem(it.toString(), true) }
        val tricky = healthy.copy(
            userRules = UserRulesSettings(enabled = false, rules = listOf("@@||example.com^"), rulesCount = 1),
            parental = ParentalSettings(enabled = true),
            blockPrivateRelay = false,
            filterLists = FilterListsSettings(enabled = true, filters = bloatedFilters)
        )
        val limits = healthyLimits.copy(userRules = Limit(limit = 1, used = 1))

        val report = HealthAudit.evaluate(tricky, devicesCount = 2, limits = limits)
        val ids = report.findings.map { it.id }.toSet()
        assertEquals(
            setOf("user_rules_off", "parental_bypass", "too_many_filters", "user_rules_limit"),
            ids
        )
    }
}
