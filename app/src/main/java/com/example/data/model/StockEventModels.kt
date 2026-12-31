package com.example.data.model

import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@Serializable
data class StockEventsResponse(
    val syncedAt: String = "",
    val events: List<StockEventItem> = emptyList(),
)

@Serializable
data class StockEventItem(
    val id: String = "",
    val date: String = "",
    val region: String = "IN",
    val type: String = "",
    val badge: String = "",
    val company: String = "",
    val ticker: String = "",
    val exchange: String = "",
    val ltp: String = "",
    val detail: String = "",
    val sub: String = "",
    val url: String = "",
    val logoUrl: String = "",
) {
    val eventType: StockEventType?
        get() = StockEventType.fromApi(type)

    /**
     * Formats the CMP text without adding a duplicate currency symbol.
     * Backend `ltp` already includes `₹` when non-empty (e.g. `"₹747.60"`).
     */
    val formattedCmp: String
        get() {
            val cleaned = ltp.trim()
            if (cleaned.isEmpty()) return ""
            return if (cleaned.startsWith("CMP", ignoreCase = true)) {
                cleaned
            } else {
                "CMP $cleaned"
            }
        }

    val metaLine: String
        get() = listOf(exchange.trim(), ticker.trim(), formattedCmp)
            .filter { it.isNotEmpty() }
            .joinToString(" · ")

    val stableKey: String
        get() = id.trim().ifBlank { "${date}_${ticker}_${type}_${company}" }
}

enum class StockEventType(
    val apiKey: String,
    val label: String,
) {
    DIVIDEND("dividend", "Dividend"),
    BONUS("bonus", "Bonus"),
    SPLIT("split", "Split"),
    RIGHTS("rights", "Rights"),
    RESULTS("results", "Results"),
    AGM("agm", "AGM"),
    ;

    companion object {
        fun fromApi(raw: String): StockEventType? {
            val key = raw.trim().lowercase(Locale.US)
            return entries.firstOrNull { it.apiKey == key }
        }
    }
}

/**
 * API 24-safe calendar date key (avoids `java.time` desugaring requirements on minSdk 24).
 * All calculations and formatting operate in `Asia/Kolkata` (IST).
 */
data class StockDayKey(
    val year: Int,
    val month: Int, // 1..12
    val day: Int,   // 1..31
) : Comparable<StockDayKey> {

    private val sortValue: Int
        get() = year * 10_000 + month * 100 + day

    override fun compareTo(other: StockDayKey): Int = sortValue.compareTo(other.sortValue)

    fun toIsoString(): String = String.format(Locale.US, "%04d-%02d-%02d", year, month, day)

    fun plusDays(days: Int): StockDayKey {
        val cal = toIstCalendar()
        cal.add(Calendar.DAY_OF_YEAR, days)
        return StockDayKey(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH),
        )
    }

    fun formatShort(): String {
        val monthLabel = SHORT_MONTHS.getOrElse(month - 1) { "" }
        return "$day $monthLabel"
    }

    fun formatDayHeader(): String {
        val cal = toIstCalendar()
        val dow = SHORT_DAYS.getOrElse(cal.get(Calendar.DAY_OF_WEEK) - 1) { "" }
        return "${formatShort()}, $dow"
    }

    private fun toIstCalendar(): Calendar =
        Calendar.getInstance(StockEventDateUtils.IST_TIME_ZONE).apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 12)
        }

    companion object {
        private val SHORT_MONTHS = arrayOf(
            "Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
        )
        private val SHORT_DAYS = arrayOf(
            "Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat",
        )
        private val ISO_DATE_REGEX = Regex("""^(\d{4})-(\d{2})-(\d{2})""")

        fun parse(iso: String): StockDayKey? {
            val match = ISO_DATE_REGEX.find(iso.trim()) ?: return null
            val year = match.groupValues[1].toIntOrNull() ?: return null
            val month = match.groupValues[2].toIntOrNull() ?: return null
            val day = match.groupValues[3].toIntOrNull() ?: return null
            if (month !in 1..12 || day !in 1..31) return null
            return StockDayKey(year = year, month = month, day = day)
        }
    }
}

object StockEventDateUtils {
    val IST_TIME_ZONE: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    private val ISO_PATTERNS = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSZ",
        "yyyy-MM-dd'T'HH:mm:ssZ",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd HH:mm:ss",
    )

    fun todayIst(clockMs: Long = System.currentTimeMillis()): StockDayKey {
        val cal = Calendar.getInstance(IST_TIME_ZONE).apply {
            timeInMillis = clockMs
        }
        return StockDayKey(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH),
        )
    }

    fun formatRangeLabel(start: StockDayKey, end: StockDayKey): String =
        "${start.formatShort()} - ${end.formatShort()}"

    fun relativeDayBadge(dateKey: StockDayKey, today: StockDayKey): String? = when (dateKey) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> null
    }

    fun parseSyncedAtMs(iso: String): Long {
        val trimmed = iso.trim()
        if (trimmed.isEmpty()) return 0L
        // Normalize trailing 'Z' and colon offsets like '+00:00' -> '+0000' for API 24 SimpleDateFormat
        val normalized = trimmed
            .replace(Regex("([+-]\\d{2}):(\\d{2})$"), "$1$2")
            .let { if (it.endsWith("Z")) it.dropLast(1) + "+0000" else it }

        for (pattern in ISO_PATTERNS) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }.parse(normalized)?.time
            }.getOrNull()
            if (parsed != null && parsed > 0L) return parsed
        }
        return 0L
    }

    fun formatUpdatedIst(syncedAtIso: String): String {
        val epochMs = parseSyncedAtMs(syncedAtIso)
        if (epochMs <= 0L) return ""
        val formatted = SimpleDateFormat("d MMM, h:mm a", Locale.US).apply {
            timeZone = IST_TIME_ZONE
        }.format(java.util.Date(epochMs))
        return "Updated $formatted IST"
    }

    fun monogramInitials(company: String, ticker: String): String {
        val cleanCompany = company
            .replace(Regex("\\b(limited|ltd|india|industries|pvt|private|corp|corporation|co)\\.?\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("[^A-Za-z0-9\\s]"), " ")
            .trim()
        val words = cleanCompany.split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            words.size >= 2 -> "${words[0].first()}${words[1].first()}".uppercase(Locale.US)
            words.size == 1 && words[0].length >= 2 -> words[0].take(2).uppercase(Locale.US)
            ticker.trim().length >= 2 -> ticker.trim().take(2).uppercase(Locale.US)
            words.size == 1 -> words[0].take(1).uppercase(Locale.US)
            ticker.trim().isNotEmpty() -> ticker.trim().take(1).uppercase(Locale.US)
            else -> "SE"
        }
    }
}
