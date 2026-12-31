package com.example.data.model

import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
data class EconomicCalendarResponse(
    val syncedAt: String = "",
    val events: List<EconomicEventItem> = emptyList(),
)

@Serializable
data class EconomicEventItem(
    val id: String = "",
    val date: String = "",
    val timeIst: String = "",
    val sortTs: Long = 0L,
    val country: String = "",
    val countryNm: String = "",
    val currency: String = "",
    val title: String = "",
    val impact: String = "",
    val actual: String = "",
    val expected: String = "",
    val previous: String = "",
    val better: Boolean? = null,
    val period: String = "",
    val impacted: List<String> = emptyList(),
    val note: String = "",
) {
    val impactLevel: EconomicImpact
        get() = EconomicImpact.fromApi(impact)

    /**
     * Always resolves a readable country name (never raw 2-letter codes like "JP").
     */
    val displayCountryName: String
        get() {
            val named = countryNm.trim()
            if (named.isNotEmpty() && !isBareCountryCode(named)) return named
            return EconomicCalendarUtils.fallbackCountryName(country.ifBlank { named })
        }

    val flagEmoji: String
        get() = EconomicCalendarUtils.countryFlagEmoji(country)

    val displayTimeIst: String
        get() = timeIst.trim().ifBlank { "All Day" }

    val hasValues: Boolean
        get() = actual.trim().isNotEmpty() || expected.trim().isNotEmpty() || previous.trim().isNotEmpty()

    val isIndia: Boolean
        get() = country.equals("IN", ignoreCase = true) ||
            displayCountryName.equals("India", ignoreCase = true) ||
            currency.equals("INR", ignoreCase = true)

    val isUsa: Boolean
        get() = country.equals("US", ignoreCase = true) ||
            country.equals("USA", ignoreCase = true) ||
            displayCountryName.contains("USA", ignoreCase = true) ||
            displayCountryName.contains("United States", ignoreCase = true) ||
            currency.equals("USD", ignoreCase = true)

    val stableKey: String
        get() = id.trim().ifBlank { "${date}_${sortTs}_${country}_${title}" }

    private fun isBareCountryCode(value: String): Boolean =
        value.length == 2 && value.all { it.isLetter() }
}

enum class EconomicImpact(
    val apiKey: String,
    val label: String,
) {
    HIGH("high", "HIGH"),
    MEDIUM("medium", "MEDIUM"),
    LOW("low", "LOW"),
    ;

    companion object {
        fun fromApi(raw: String): EconomicImpact = when (raw.trim().lowercase(Locale.US)) {
            "high", "3" -> HIGH
            "medium", "med", "2" -> MEDIUM
            else -> LOW
        }
    }
}

object EconomicCalendarUtils {
    private val COUNTRY_NAMES = mapOf(
        "IN" to "India",
        "US" to "USA",
        "USA" to "USA",
        "JP" to "Japan",
        "CN" to "China",
        "GB" to "United Kingdom",
        "UK" to "United Kingdom",
        "EU" to "Euro Area",
        "EZ" to "Euro Area",
        "DE" to "Germany",
        "FR" to "France",
        "IT" to "Italy",
        "ES" to "Spain",
        "CA" to "Canada",
        "AU" to "Australia",
        "NZ" to "New Zealand",
        "CH" to "Switzerland",
        "KR" to "South Korea",
        "SG" to "Singapore",
        "HK" to "Hong Kong",
        "BR" to "Brazil",
        "RU" to "Russia",
        "ZA" to "South Africa",
        "MX" to "Mexico",
        "ID" to "Indonesia",
        "TW" to "Taiwan",
        "TH" to "Thailand",
        "MY" to "Malaysia",
        "VN" to "Vietnam",
        "AE" to "UAE",
        "SA" to "Saudi Arabia",
    )

    fun fallbackCountryName(rawCode: String): String {
        val upper = rawCode.trim().uppercase(Locale.US)
        if (upper.isEmpty()) return "Global"
        return COUNTRY_NAMES[upper] ?: rawCode.trim()
    }

    fun countryFlagEmoji(rawCode: String): String {
        val normalized = when (val upper = rawCode.trim().uppercase(Locale.US)) {
            "UK" -> "GB"
            "EZ" -> "EU"
            "USA" -> "US"
            else -> upper
        }
        if (normalized.length != 2 || !normalized[0].isLetter() || !normalized[1].isLetter()) {
            return "🌐"
        }
        val first = Character.codePointAt(normalized, 0) - 'A'.code + 0x1F1E6
        val second = Character.codePointAt(normalized, 1) - 'A'.code + 0x1F1E6
        return String(Character.toChars(first)) + String(Character.toChars(second))
    }
}
