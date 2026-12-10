package dev.ridho.agdnsc.feature.home

import dev.ridho.agdnsc.domain.model.AccountLimits
import dev.ridho.agdnsc.domain.model.BlockingMode
import dev.ridho.agdnsc.domain.model.Finding
import dev.ridho.agdnsc.domain.model.FixAction
import dev.ridho.agdnsc.domain.model.HealthReport
import dev.ridho.agdnsc.domain.model.ServerSettings
import dev.ridho.agdnsc.domain.model.Severity

object HealthAudit {

    fun evaluate(
        settings: ServerSettings,
        devicesCount: Int,
        limits: AccountLimits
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

        return HealthReport(score = score.coerceIn(0, 100), findings = findings)
    }

    fun hasRuleConflict(rules: List<String>): Boolean {
        val blocked = mutableSetOf<String>()
        val allowed = mutableSetOf<String>()
        val regex = Regex("""^\|\|([a-zA-Z0-9._-]+)\^?$""")

        rules.forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("!")) return@forEach
            val isAllow = line.startsWith("@@")
            val body = if (isAllow) line.removePrefix("@@") else line
            val match = regex.find(body) ?: return@forEach
            val domain = match.groupValues[1].lowercase()
            if (isAllow) allowed += domain else blocked += domain
        }
        return blocked.any { it in allowed }
    }
}
