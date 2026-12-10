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
                title = "Proteksi dimatikan",
                detail = "Semua perangkat di server ini tidak difilter.",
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
                title = "Belum ada filter list aktif",
                detail = "Aktifkan minimal satu filter agar iklan dan pelacak diblokir.",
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
                title = "Perlindungan situs berbahaya mati",
                detail = "Aktifkan safebrowsing untuk memblokir domain phishing dan malware.",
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
                title = "Mode blokir belum diatur",
                detail = "Gunakan Null IP agar halaman yang diblokir tidak menggantung.",
                weight = 10,
                severity = Severity.WARNING,
                fix = FixAction.SetBlockingMode(BlockingMode.NULL_IP)
            )
        }

        if (hasRuleConflict(settings.userRules.rules)) {
            findings += Finding(
                id = "rule_conflict",
                title = "Aturan blokir dan izin bentrok",
                detail = "Ada domain yang sekaligus diblokir dan diizinkan.",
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
                title = "Belum ada device terhubung",
                detail = "Tambahkan device dan pasang DNS-nya agar proteksi berlaku.",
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
                title = "Kuota permintaan hampir penuh",
                detail = "Pemakaian sudah ${(limits.requests.fraction * 100).toInt()}% dari batas bulan ini.",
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
