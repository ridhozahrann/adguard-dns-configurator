package dev.ridho.agdnsc.feature.home

import dev.ridho.agdnsc.domain.model.AccountLimits
import dev.ridho.agdnsc.domain.model.BlockingMode
import dev.ridho.agdnsc.domain.model.FilterItem
import dev.ridho.agdnsc.domain.model.FilterList
import dev.ridho.agdnsc.domain.model.Finding
import dev.ridho.agdnsc.domain.model.FixAction
import dev.ridho.agdnsc.domain.model.HealthReport
import dev.ridho.agdnsc.domain.model.LicenseType
import dev.ridho.agdnsc.domain.model.ServerSettings
import dev.ridho.agdnsc.domain.model.Severity

object HealthAudit {

    fun evaluate(
        settings: ServerSettings,
        devicesCount: Int,
        limits: AccountLimits,
        catalog: List<FilterList> = emptyList(),
        licenseType: LicenseType = LicenseType.UNKNOWN
    ): HealthReport {
        val findings = mutableListOf<Finding>()
        var score = 0

        if (settings.protectionEnabled) {
            score += 25
        } else {
            findings += Finding(
                id = "protection",
                weight = 25,
                severity = Severity.CRITICAL,
                fix = FixAction.SetProtection(true)
            )
        }

        if (settings.filterLists.hasActiveFilter) {
            score += 20
        } else {
            findings += Finding(
                id = "filters",
                weight = 20,
                severity = Severity.CRITICAL,
                fix = FixAction.OpenFilters
            )
        }

        if (settings.safebrowsing.enabled && settings.safebrowsing.blockDangerousDomains) {
            score += 15
        } else {
            findings += Finding(
                id = "safebrowsing",
                weight = 15,
                severity = Severity.WARNING,
                fix = FixAction.SetSafebrowsing(true)
            )
        }

        if (settings.blockingMode.mode != BlockingMode.NONE &&
            settings.blockingMode.mode != BlockingMode.UNKNOWN
        ) {
            score += 10
        } else {
            findings += Finding(
                id = "blocking_mode",
                weight = 10,
                severity = Severity.WARNING,
                fix = FixAction.SetBlockingMode(BlockingMode.NULL_IP)
            )
        }

        if (hasRuleConflict(settings.userRules.rules)) {
            findings += Finding(
                id = "rule_conflict",
                weight = 10,
                severity = Severity.WARNING,
                fix = FixAction.OpenUserRules
            )
        } else {
            score += 10
        }

        if (devicesCount > 0) {
            score += 10
        } else {
            findings += Finding(
                id = "devices",
                weight = 10,
                severity = Severity.WARNING,
                fix = FixAction.OpenDevices
            )
        }

        val quotaOk = limits.requests.limit <= 0 || limits.requests.fraction < 0.8f
        if (quotaOk) {
            score += 10
        } else {
            findings += Finding(
                id = "quota",
                weight = 10,
                severity = Severity.WARNING,
                fix = FixAction.None,
                arg = (limits.requests.fraction * 100).toInt().toString()
            )
        }

        // Pemeriksaan lanjutan tanpa mengubah bobot dasar 0–100.
        if (settings.userRules.rules.isNotEmpty() && !settings.userRules.enabled) {
            findings += Finding(
                id = "user_rules_off",
                weight = 0,
                severity = Severity.WARNING,
                fix = FixAction.SetUserRulesEnabled(true)
            )
        }

        if (settings.parental.enabled && !settings.blockPrivateRelay) {
            findings += Finding(
                id = "parental_bypass",
                weight = 0,
                severity = Severity.WARNING,
                fix = FixAction.SetBlockPrivateRelay(true)
            )
        }

        val activeFilters = settings.filterLists.filters.count { it.enabled }
        if (settings.filterLists.enabled && activeFilters >= 6) {
            findings += Finding(
                id = "too_many_filters",
                weight = 0,
                severity = Severity.WARNING,
                fix = FixAction.OpenFilters,
                arg = activeFilters.toString()
            )
        }

        if (limits.userRules.limit > 0 && settings.userRules.rules.size >= limits.userRules.limit * 0.9f) {
            findings += Finding(
                id = "user_rules_limit",
                weight = 0,
                severity = Severity.WARNING,
                fix = FixAction.OpenUserRules,
                arg = "${settings.userRules.rules.size}/${limits.userRules.limit}"
            )
        }

        val overlapping = overlappingFilters(settings.filterLists.filters, catalog)
        if (overlapping.size > 1) {
            findings += Finding(
                id = "filter_overlap",
                weight = 0,
                severity = Severity.WARNING,
                fix = FixAction.OpenFilters,
                arg = overlapping.size.toString()
            )
        }

        val activeRules = activeRulesCount(settings.filterLists.filters, catalog)
        val ruleThreshold = if (licenseType == LicenseType.STARTER) 100_000 else 300_000
        if (settings.filterLists.enabled && activeRules > ruleThreshold) {
            findings += Finding(
                id = "filter_rules_high",
                weight = 0,
                severity = Severity.WARNING,
                fix = FixAction.OpenFilters,
                arg = compactCount(activeRules)
            )
        }

        return HealthReport(
            score = score.coerceIn(0, 100),
            findings = findings.sortedByDescending { it.severity.ordinal }
        )
    }

    /**
     * Deteksi dua blocklist dasar dari keluarga yang sama (mis. HaGeZi Pro + Pro++ atau
     * OISD Small + Big). Tracker/Threat list tidak dihitung karena memang aditif.
     */
    fun overlappingFilters(enabled: List<FilterItem>, catalog: List<FilterList>): List<String> {
        if (catalog.isEmpty()) return emptyList()
        val names = enabled.asSequence()
            .filter { it.enabled }
            .mapNotNull { item -> catalog.firstOrNull { it.id == item.filterId }?.name }
            .filter { isBaseBlocklist(it) }
            .toList()

        val hagezi = names.filter { it.contains("hagezi", ignoreCase = true) }
        val oisd = names.filter { it.contains("oisd", ignoreCase = true) }
        return if (hagezi.size > 1 || oisd.size > 1) names else emptyList()
    }

    fun activeRulesCount(enabled: List<FilterItem>, catalog: List<FilterList>): Long {
        if (catalog.isEmpty()) return 0
        val byId = catalog.associateBy { it.id }
        return enabled.asSequence()
            .filter { it.enabled }
            .sumOf { item -> (byId[item.filterId]?.rulesCount ?: 0).toLong() }
    }

    private fun isBaseBlocklist(name: String): Boolean {
        val n = name.lowercase()
        val hageziBase = n.contains("hagezi") && listOf(
            "normal blocklist",
            "pro blocklist",
            "pro++ blocklist",
            "ultimate blocklist"
        ).any { n.contains(it) }
        val oisdBase = n.contains("oisd") && (n.contains("small") || n.contains("big"))
        return hageziBase || oisdBase
    }

    private fun compactCount(value: Long): String = when {
        value >= 1_000_000 -> "%.1fM".format(java.util.Locale.US, value / 1_000_000f)
        value >= 1_000 -> "%.0fK".format(java.util.Locale.US, value / 1_000f)
        else -> value.toString()
    }

    fun hasRuleConflict(rules: List<String>): Boolean {
        val blocked = mutableSetOf<String>()
        val allowed = mutableSetOf<String>()

        rules.forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("!")) return@forEach
            val isAllow = line.startsWith("@@")
            val body = if (isAllow) line.removePrefix("@@") else line
            val domain = extractDomain(body) ?: return@forEach
            if (isAllow) allowed += domain else blocked += domain
        }
        return blocked.any { it in allowed }
    }

    /** Ambil hostname dari `||domain^`, `||domain^$important`, atau `domain`. */
    private fun extractDomain(rule: String): String? {
        val withoutModifiers = rule.substringBefore('$').trim()
        if (withoutModifiers.isEmpty()) return null
        val body = withoutModifiers
            .removePrefix("||")
            .removePrefix("|")
            .removeSuffix("^")
            .removeSuffix("|")
            .substringBefore('/')
            .lowercase()
        if (!body.contains('.') || body.any { it.isWhitespace() }) return null
        return body
    }
}
