package com.example.data.model

import kotlinx.serialization.Serializable

/**
 * Snapshot returned by https://ipoguruji.org/wp-json/ipo-guruji/v1/market-wrap
 * with safe defaults for every field so missing/null/extra properties never fail parsing.
 */
@Serializable
data class MarketWrapSnapshot(
    val sessionDate: String = "",
    val syncedAt: String = "",
    val benchmarks: List<MarketQuoteItem> = emptyList(),
    val vix: MarketQuoteItem? = null,
    val sectors: List<MarketQuoteItem> = emptyList(),
    val macros: List<MarketQuoteItem> = emptyList(),
    val fiiDii: List<FiiDiiRow> = emptyList(),
    val stocks: List<MarketQuoteItem> = emptyList(),
    val topGainers: List<MarketQuoteItem> = emptyList(),
    val topLosers: List<MarketQuoteItem> = emptyList(),
    val mostActive: List<MarketQuoteItem> = emptyList(),
    val near52WHigh: List<MarketQuoteItem> = emptyList(),
    val breadth: MarketBreadth = MarketBreadth(),
    val highlights: List<String> = emptyList(),
)

/**
 * Snapshot returned by https://ipoguruji.org/wp-json/ipo-guruji/v1/us-market-wrap
 * containing USA indices, VIX, breadth, macros, sector ETFs, movers, and USA IPOs.
 */
@Serializable
data class UsMarketWrapSnapshot(
    val sessionDate: String = "",
    val syncedAt: String = "",
    val usdInrRate: Double = 0.0,
    val benchmarks: List<MarketQuoteItem> = emptyList(),
    val vix: MarketQuoteItem? = null,
    val sectors: List<MarketQuoteItem> = emptyList(),
    val macros: List<MarketQuoteItem> = emptyList(),
    val stocks: List<MarketQuoteItem> = emptyList(),
    val topGainers: List<MarketQuoteItem> = emptyList(),
    val topLosers: List<MarketQuoteItem> = emptyList(),
    val volShockers: List<MarketQuoteItem> = emptyList(),
    val topVolume: List<MarketQuoteItem> = emptyList(),
    val mostActive: List<MarketQuoteItem> = emptyList(),
    val near52WHigh: List<MarketQuoteItem> = emptyList(),
    val near52WLow: List<MarketQuoteItem> = emptyList(),
    val usIpos: UsMarketIposBundle = UsMarketIposBundle(),
    val breadth: MarketBreadth = MarketBreadth(),
    val highlights: List<String> = emptyList(),
)

@Serializable
data class UsMarketIposBundle(
    val upcoming: List<UsMarketIpoItem> = emptyList(),
    val priced: List<UsMarketIpoItem> = emptyList(),
    val filed: List<UsMarketIpoItem> = emptyList(),
)

@Serializable
data class UsMarketIpoItem(
    val dealId: String = "",
    val companyName: String = "",
    val symbol: String = "",
    val exchange: String = "",
    val priceRange: String = "",
    val currentPrice: String = "",
    val returnPct: Double? = null,
    val returnLabel: String = "",
    val shares: String = "",
    val offerAmount: String = "",
    val date: String = "",
    val status: String = "",
    val source: String = "",
) {
    val stableKey: String
        get() = dealId.ifBlank { "${status}_${symbol.ifBlank { companyName }}_$date" }
}

@Serializable
data class MarketQuoteItem(
    val symbol: String = "",
    val ticker: String = "",
    val name: String = "",
    val sector: String = "",
    val indexGroup: String = "",
    val screenerSector: String = "",
    val group: String = "",
    val unit: String = "",
    val desc: String = "",
    val sessionDate: String = "",
    val open: Double = 0.0,
    val high: Double = 0.0,
    val low: Double = 0.0,
    val close: Double = 0.0,
    val prevClose: Double = 0.0,
    val dayChange: Double = 0.0,
    val dayChangePct: Double = 0.0,
    val weekChangePct: Double = 0.0,
    val monthChangePct: Double = 0.0,
    val volume: Long = 0L,
    val avgVolume: Long = 0L,
    val volShockRatio: Double = 0.0,
    val turnoverCr: Double = 0.0,
    val turnoverUsdM: Double = 0.0,
    val turnoverUsdLabel: String = "",
    val w52High: Double = 0.0,
    val w52Low: Double = 0.0,
    val dist52WHighPct: Double = 0.0,
    val dist52WLowPct: Double = 0.0,
    val sparkline: List<Double> = emptyList(),
    val logoUrl: String = "",
) {
    /** Stable key for Lazy layouts even when tickers or symbols repeat across groups. */
    val stableKey: String
        get() = symbol.ifBlank { ticker }.ifBlank { name }
}

@Serializable
data class FiiDiiRow(
    val date: String = "",
    val label: String = "",
    val fiiCashCr: Double = 0.0,
    val diiCashCr: Double = 0.0,
    val netCashCr: Double = 0.0,
    val fiiIdxFutCr: Double = 0.0,
    val fiiIdxOptCr: Double = 0.0,
    val fiiStkFutCr: Double = 0.0,
)

@Serializable
data class MarketBreadth(
    val advances: Int = 0,
    val declines: Int = 0,
    val unchanged: Int = 0,
    val total: Int = 0,
) {
    val computedTotal: Int
        get() = total.takeIf { it > 0 } ?: (advances + declines + unchanged)
}
