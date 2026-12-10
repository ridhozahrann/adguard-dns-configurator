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
                title = "Protection is off",
                detail = "All devices on this server are unfiltered.",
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
                title = "No active filter list",
                detail = "Enable at least one filter so ads and trackers are blocked.",
                weight = 20,
                severity = Severity.CRITICAL,
                fix = FixAction.None
            )
        }

        if (settings.safebrowsing.enabled && settings.safebrowsing.blockDangerousDomains) {
            score += 15
        } else {
            findings += Finding(
                id = "safebrowsing",
                title = "Dangerous site protection is off",
                detail = "Enable safebrowsing to block phishing and malware domains.",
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
                title = "Blocking mode is not set",
                detail = "Use Null IP so blocked pages do not hang.",
                weight = 10,
                severity = Severity.WARNING,
                fix = FixAction.SetBlockingMode(BlockingMode.NULL_IP)
            )
        }

        if (hasRuleConflict(settings.userRules.rules)) {
            findings += Finding(
                id = "rule_conflict",
                title = "Block and allow rules conflict",
                detail = "A domain is blocked and allowed at the same time.",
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
                title = "No device is connected",
                detail = "Add a device and set its DNS so protection applies.",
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
                title = "Request quota is almost full",
                detail = "Usage is ${(limits.requests.fraction * 100).toInt()}% of this month limit.",
                weight = 10,
                severity = Severity.WARNING,
                fix = FixAction.None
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
