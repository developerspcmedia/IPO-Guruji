package com.example.data.model

import java.util.Calendar
import java.util.TimeZone

enum class IndiaMarketPhase(
    val badgeLabel: String,
    val showLiveDot: Boolean,
) {
    LIVE(badgeLabel = "LIVE", showLiveDot = true),
    PRE_OPEN(badgeLabel = "PRE-OPEN", showLiveDot = false),
    EOD_RECAP(badgeLabel = "TODAY WRAP", showLiveDot = false),
    CLOSED(badgeLabel = "PREV CLOSE", showLiveDot = false),
}

/**
 * API 24-safe Indian equity market session classifier operating strictly in `Asia/Kolkata` (IST).
 *
 * - Mon–Fri, 09:15..15:30 IST -> [IndiaMarketPhase.LIVE]
 * - Mon–Fri, 09:00..09:14 IST -> [IndiaMarketPhase.PRE_OPEN]
 * - Mon–Fri, 15:31..23:59 IST -> [IndiaMarketPhase.EOD_RECAP]
 * - Before 09:00 IST or Sat–Sun -> [IndiaMarketPhase.CLOSED]
 */
object IndiaMarketStatus {
    private val IST_TIME_ZONE: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    private const val PRE_OPEN_START_MIN = 9 * 60       // 09:00 IST
    private const val MARKET_OPEN_MIN = 9 * 60 + 15     // 09:15 IST
    private const val MARKET_CLOSE_MIN = 15 * 60 + 30   // 15:30 IST

    fun current(epochMs: Long = System.currentTimeMillis()): IndiaMarketPhase {
        val cal = Calendar.getInstance(IST_TIME_ZONE).apply {
            timeInMillis = epochMs
        }
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        if (dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY) {
            return IndiaMarketPhase.CLOSED
        }

        val minutesSinceMidnight = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return when {
            minutesSinceMidnight in MARKET_OPEN_MIN..MARKET_CLOSE_MIN -> IndiaMarketPhase.LIVE
            minutesSinceMidnight in PRE_OPEN_START_MIN until MARKET_OPEN_MIN -> IndiaMarketPhase.PRE_OPEN
            minutesSinceMidnight > MARKET_CLOSE_MIN -> IndiaMarketPhase.EOD_RECAP
            else -> IndiaMarketPhase.CLOSED
        }
    }
}
