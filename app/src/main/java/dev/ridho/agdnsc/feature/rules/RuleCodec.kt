package dev.ridho.agdnsc.feature.rules

/** Satu aturan domain sederhana: `||domain^` untuk blokir, `@@||domain^` untuk izin. */
data class DomainRule(val domain: String, val allow: Boolean)

/**
 * Parser dan compiler aturan domain. Hanya menangani bentuk domain sederhana;
 * aturan lain (cosmetic, wildcard kompleks) tetap ada di editor teks.
 */
object RuleCodec {

    private val DOMAIN_PATTERN = Regex("^\\*?\\.?[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$")

    /** Domain penting yang butuh konfirmasi sebelum diblokir. */
    private val IMPORTANT = listOf(
        "whatsapp.com",
        "whatsapp.net",
        "google.com",
        "googleapis.com",
        "gmail.com",
        "youtube.com",
        "facebook.com",
        "instagram.com",
        "adguard.com",
        "adguard-dns.io"
    )

    /** Domain jaringan iklan bersama yang berisiko memunculkan iklan lintas aplikasi jika diizinkan. */
    private val SHARED_AD_DOMAINS = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "app-measurement.com",
        "ads.facebook.com",
        "adnxs.com",
        "unityads.unity3d.com"
    )

    private val TWO_PART_SUFFIXES = setOf(
        "co.uk", "org.uk", "ac.uk", "co.id", "or.id", "ac.id", "go.id",
        "com.au", "net.au", "org.au", "co.jp", "ne.jp", "com.br", "com.sg"
    )

    fun parse(rule: String): DomainRule? {
        val text = rule.trim()
        val allow = when {
            text.startsWith("@@||") -> true
            text.startsWith("||") -> false
            else -> return null
        }
        if (!text.endsWith("^")) return null
        val start = if (allow) 4 else 2
        val domain = text.substring(start, text.length - 1)
        if (domain.isEmpty() || domain.any { it.isWhitespace() || it == '/' }) return null
        if (domain.contains('\u0024') || domain.contains('\u005E')) return null
        return DomainRule(domain.lowercase(), allow)
    }

    fun compile(domain: String, allow: Boolean): String =
        (if (allow) "@@||" else "||") + domain.lowercase() + "^"

    /** Terima input "example.com", "*.example.com", atau URL penuh. Null jika tidak valid. */
    fun normalizeDomain(input: String): String? {
        var text = input.trim().lowercase()
        if (text.isEmpty()) return null
        text = text.removePrefix("http://").removePrefix("https://")
        text = text.substringBefore('/').substringBefore(':').trimEnd('.')
        if (text.isEmpty()) return null
        if (!DOMAIN_PATTERN.matches(text)) return null
        return text
    }

    /** Domain yang punya aturan blokir dan izin sekaligus. */
    fun conflicts(rules: List<String>): Set<String> {
        val parsed = rules.mapNotNull { parse(it) }
        return parsed.groupBy { it.domain }
            .filterValues { list -> list.any { it.allow } && list.any { !it.allow } }
            .keys
    }

    fun isImportant(domain: String): Boolean {
        val clean = domain.lowercase().removePrefix("*.").removePrefix(".")
        if (IMPORTANT.any { clean == it || clean.endsWith(".$it") }) return true
        return clean.contains("bank")
    }

    fun isSharedAdDomain(domain: String): Boolean {
        val clean = domain.lowercase().removePrefix("*.").removePrefix(".")
        return SHARED_AD_DOMAINS.any { clean == it || clean.endsWith(".$it") }
    }

    /**
     * Ambil domain induk dari subdomain (mis. `sub.ads.example.com` -> `example.com`).
     * Mengembalikan null jika input sudah merupakan domain tingkat induk atau tidak punya subdomain.
     */
    fun rootDomain(domain: String): String? {
        val clean = domain.trim().lowercase().removePrefix("*.").removePrefix(".")
        val labels = clean.split('.').filter { it.isNotEmpty() }
        if (labels.size <= 2) return null
        val tail2 = "${labels[labels.size - 2]}.${labels.last()}"
        val keepCount = if (tail2 in TWO_PART_SUFFIXES) 3 else 2
        if (labels.size <= keepCount) return null
        return labels.takeLast(keepCount).joinToString(".")
    }

    /** Buang aturan blokir/izin untuk domain yang sama, lalu tambahkan aturan baru. */
    fun withRule(rules: List<String>, domain: String, allow: Boolean): List<String> {
        val rest = rules.filterNot { parse(it)?.domain == domain.lowercase() }
        return rest + compile(domain, allow)
    }

    fun withoutDomain(rules: List<String>, domain: String): List<String> =
        rules.filterNot { parse(it)?.domain == domain.lowercase() }

    fun domainRules(rules: List<String>): List<DomainRule> =
        rules.mapNotNull { parse(it) }.distinctBy { it.domain + ":" + it.allow }
}
