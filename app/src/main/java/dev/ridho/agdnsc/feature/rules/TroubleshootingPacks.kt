package dev.ridho.agdnsc.feature.rules

import dev.ridho.agdnsc.R

data class AllowlistPack(
    val id: String,
    val titleRes: Int,
    val descriptionRes: Int,
    val domains: List<String>,
    val tradeoffRes: Int? = null
)

/**
 * Paket allowlist terkurasi untuk mengatasi breakage umum akibat filter ketat
 * (push notification, login Microsoft/Apple, captive portal, atau tautan referral).
 */
object TroubleshootingPacks {

    val all: List<AllowlistPack> = listOf(
        AllowlistPack(
            id = "messaging_push",
            titleRes = R.string.pack_messaging_title,
            descriptionRes = R.string.pack_messaging_desc,
            domains = listOf(
                "mtalk.google.com",
                "alt1-mtalk.google.com",
                "alt2-mtalk.google.com",
                "push.apple.com",
                "gateway.icloud.com",
                "graph.facebook.com",
                "mqtt-mini.facebook.com"
            )
        ),
        AllowlistPack(
            id = "microsoft_windows",
            titleRes = R.string.pack_microsoft_title,
            descriptionRes = R.string.pack_microsoft_desc,
            domains = listOf(
                "msftconnecttest.com",
                "msftncsi.com",
                "login.live.com",
                "login.microsoftonline.com",
                "officeclient.microsoft.com",
                "sls.update.microsoft.com"
            )
        ),
        AllowlistPack(
            id = "apple_icloud",
            titleRes = R.string.pack_apple_title,
            descriptionRes = R.string.pack_apple_desc,
            domains = listOf(
                "captive.apple.com",
                "ocsp.apple.com",
                "ocsp2.apple.com",
                "gsp-ssl.ls.apple.com",
                "mesu.apple.com",
                "swscan.apple.com"
            )
        ),
        AllowlistPack(
            id = "android_connectivity",
            titleRes = R.string.pack_android_title,
            descriptionRes = R.string.pack_android_desc,
            domains = listOf(
                "connectivitycheck.gstatic.com",
                "clients3.google.com",
                "clients4.google.com",
                "samsungcloudsolution.com"
            )
        ),
        AllowlistPack(
            id = "referral_links",
            titleRes = R.string.pack_referral_title,
            descriptionRes = R.string.pack_referral_desc,
            tradeoffRes = R.string.pack_referral_tradeoff,
            domains = listOf(
                "click.linksynergy.com",
                "go.skimresources.com",
                "anrdoezrs.net",
                "dpbolvw.net",
                "jdoqocy.com",
                "tkqlhce.com",
                "bit.ly"
            )
        )
    )

    fun allowedDomains(rules: List<String>): Set<String> =
        RuleCodec.domainRules(rules).filter { it.allow }.map { it.domain }.toSet()

    fun countAllowed(rules: List<String>, pack: AllowlistPack): Int {
        val allowed = allowedDomains(rules)
        return pack.domains.count { it in allowed }
    }

    fun applyPack(rules: List<String>, pack: AllowlistPack): List<String> =
        pack.domains.fold(rules) { acc, domain -> RuleCodec.withRule(acc, domain, allow = true) }

    fun removePack(rules: List<String>, pack: AllowlistPack): List<String> =
        pack.domains.fold(rules) { acc, domain -> RuleCodec.withoutDomain(acc, domain) }
}
