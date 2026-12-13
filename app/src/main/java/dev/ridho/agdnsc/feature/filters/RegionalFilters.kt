package dev.ridho.agdnsc.feature.filters

import dev.ridho.agdnsc.domain.model.FilterList
import java.util.Locale
import java.util.TimeZone

/**
 * Menyarankan filter regional berdasarkan locale atau zona waktu perangkat (tanpa GPS atau pelacakan IP).
 */
object RegionalFilters {

    private val COUNTRY_KEYWORDS: Map<String, List<String>> = mapOf(
        "ID" to listOf("IDN:", "Indonesia"),
        "JP" to listOf("JPN:", "Japan"),
        "DE" to listOf("DEU:", "Germany", "German"),
        "FR" to listOf("FRA:", "France", "French"),
        "RU" to listOf("RUS:", "Russia", "Russian"),
        "KR" to listOf("KOR:", "Korea", "Korean"),
        "CN" to listOf("CHN:", "China", "Chinese"),
        "VN" to listOf("VNM:", "Vietnam", "Vietnamese"),
        "PL" to listOf("POL:", "Poland", "Polish"),
        "BR" to listOf("BRA:", "Brazil", "Portuguese"),
        "NL" to listOf("NLD:", "Dutch", "Netherlands"),
        "TR" to listOf("TUR:", "Turkey", "Turkish"),
        "SE" to listOf("SWE:", "Sweden", "Swedish"),
        "NO" to listOf("NOR:", "Norway", "Norwegian"),
        "FI" to listOf("FIN:", "Finland", "Finnish"),
        "IT" to listOf("ITA:", "Italy", "Italian"),
        "ES" to listOf("ESP:", "Spain", "Spanish"),
        "IL" to listOf("ISR:", "Israel", "Hebrew"),
        "IR" to listOf("IRN:", "Iran", "Persian"),
        "CZ" to listOf("CZE:", "Czech")
    )

    private val TIMEZONE_HINTS: Map<String, String> = mapOf(
        "Jakarta" to "ID",
        "Makassar" to "ID",
        "Jayapura" to "ID",
        "Tokyo" to "JP",
        "Berlin" to "DE",
        "Paris" to "FR",
        "Moscow" to "RU",
        "Seoul" to "KR",
        "Shanghai" to "CN",
        "Ho_Chi_Minh" to "VN",
        "Warsaw" to "PL",
        "Sao_Paulo" to "BR",
        "Amsterdam" to "NL",
        "Istanbul" to "TR",
        "Stockholm" to "SE",
        "Oslo" to "NO",
        "Helsinki" to "FI",
        "Rome" to "IT",
        "Madrid" to "ES",
        "Jerusalem" to "IL",
        "Tehran" to "IR",
        "Prague" to "CZ"
    )

    fun detectCountryCode(
        locale: Locale = Locale.getDefault(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String? {
        val tzId = timeZone.id
        val tzMatch = TIMEZONE_HINTS.entries.firstOrNull { tzId.contains(it.key, ignoreCase = true) }?.value
        val country = locale.country.uppercase(Locale.US).takeIf { it.length == 2 }
        return country?.takeIf { it in COUNTRY_KEYWORDS } ?: tzMatch ?: country
    }

    fun suggest(
        catalog: List<FilterList>,
        countryCode: String? = detectCountryCode()
    ): List<FilterList> {
        val code = countryCode?.uppercase(Locale.US) ?: return emptyList()
        val keywords = COUNTRY_KEYWORDS[code] ?: return emptyList()
        return catalog.filter { filter ->
            val inRegional = filter.categories.any { it.equals("REGIONAL", ignoreCase = true) } ||
                keywords.any { kw -> filter.name.startsWith(kw, ignoreCase = true) }
            inRegional && keywords.any { kw -> filter.name.contains(kw, ignoreCase = true) }
        }
    }
}
