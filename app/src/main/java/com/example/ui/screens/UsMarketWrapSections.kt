package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.IpoDateUtils
import com.example.data.model.MarketBreadth
import com.example.data.model.MarketQuoteItem
import com.example.data.model.UsIpoFormatters
import com.example.data.model.UsMarketIpoItem
import com.example.ui.components.StockLogoAvatar
import com.example.ui.components.glassPanel
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.viewmodel.UsMarketIpoTab
import com.example.ui.viewmodel.UsMoverTab
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun UsHeroPulseGrid(
    benchmarks: List<MarketQuoteItem>,
    vix: MarketQuoteItem?,
    breadth: MarketBreadth,
    modifier: Modifier = Modifier,
) {
    val sp500 = remember(benchmarks) {
        benchmarks.firstOrNull { it.name.contains("S&P 500", ignoreCase = true) || it.ticker.equals("GSPC", ignoreCase = true) }
    }
    val nasdaq = remember(benchmarks) {
        benchmarks.firstOrNull { it.name.contains("Nasdaq Composite", ignoreCase = true) || it.ticker.equals("IXIC", ignoreCase = true) }
            ?: benchmarks.firstOrNull { it.name.contains("Nasdaq", ignoreCase = true) }
    }
    val dow = remember(benchmarks) {
        benchmarks.firstOrNull { it.name.contains("Dow", ignoreCase = true) || it.ticker.equals("DJI", ignoreCase = true) }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("us_hero_pulse_grid"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            sp500?.let {
                UsHeroIndexTile(item = it, modifier = Modifier.weight(1f))
            } ?: Spacer(modifier = Modifier.weight(1f))

            nasdaq?.let {
                UsHeroIndexTile(item = it, modifier = Modifier.weight(1f))
            } ?: Spacer(modifier = Modifier.weight(1f))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            dow?.let {
                UsHeroIndexTile(item = it, modifier = Modifier.weight(1f))
            } ?: Spacer(modifier = Modifier.weight(1f))

            UsBreadthVixTile(
                breadth = breadth,
                vix = vix,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun UsHeroIndexTile(
    item: MarketQuoteItem,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current
    val isPositive = item.dayChangePct >= 0.0
    val accent = if (isPositive) marketColors.bullish else marketColors.bearish
    val container = if (isPositive) marketColors.bullishContainer else marketColors.bearishContainer

    Column(
        modifier = modifier
            .glassPanel(
                glass = glass,
                shape = RoundedCornerShape(16.dp),
                fillColor = glass.cardFill,
                borderWidth = 0.9.dp,
            )
            .padding(12.dp)
            .testTag("us_hero_card_${item.ticker.ifBlank { item.name }}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = item.name.ifBlank { item.ticker },
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatMarketNumber(item.close, unit = item.unit),
                style = MonoNumericStyle.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(modifier = Modifier.width(4.dp))
            ChangePctPill(
                pct = item.dayChangePct,
                textColor = accent,
                bgColor = container,
            )
        }
        MiniSparklineCanvas(
            values = item.sparkline,
            lineColor = accent,
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp),
        )
    }
}

@Composable
private fun UsBreadthVixTile(
    breadth: MarketBreadth,
    vix: MarketQuoteItem?,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current
    val vixPct = vix?.dayChangePct ?: 0.0
    // For VIX, falling volatility is bullish
    val vixPositive = vixPct <= 0.0
    val vixColor = if (vixPositive) marketColors.bullish else marketColors.bearish
    val vixContainer = if (vixPositive) marketColors.bullishContainer else marketColors.bearishContainer

    Column(
        modifier = modifier
            .glassPanel(
                glass = glass,
                shape = RoundedCornerShape(16.dp),
                fillColor = glass.cardFill,
                borderWidth = 0.9.dp,
            )
            .padding(12.dp)
            .testTag("us_hero_card_breadth_vix"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "Breadth & VIX",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${breadth.advances}↑  ${breadth.declines}↓",
                style = MonoNumericStyle.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = "of ${breadth.computedTotal}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = marketColors.mutedText,
                maxLines = 1,
            )
        }
        if (vix != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "VIX ${formatPlainPrice(vix.close)}",
                    style = MonoNumericStyle.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = marketColors.mutedText,
                    maxLines = 1,
                )
                ChangePctPill(
                    pct = vix.dayChangePct,
                    textColor = vixColor,
                    bgColor = vixContainer,
                )
            }
        }
    }
}

@Composable
internal fun UsRecapAndBreadthCard(
    highlights: List<String>,
    breadth: MarketBreadth,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current
    val total = breadth.computedTotal.coerceAtLeast(1)
    val advWeight = (breadth.advances.toFloat() / total).coerceAtLeast(0f)
    val unchWeight = (breadth.unchanged.toFloat() / total).coerceAtLeast(0f)
    val decWeight = (breadth.declines.toFloat() / total).coerceAtLeast(0f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassPanel(
                glass = glass,
                shape = RoundedCornerShape(16.dp),
                fillColor = glass.cardFill,
                borderWidth = 0.9.dp,
            )
            .padding(14.dp)
            .testTag("us_recap_breadth_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Session Recap & Breadth",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )

        // Advance / Decline visual split bar
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(marketColors.border.copy(alpha = 0.45f)),
            ) {
                if (advWeight > 0f) {
                    Box(modifier = Modifier.weight(advWeight).fillMaxHeight().background(marketColors.bullish))
                }
                if (unchWeight > 0f) {
                    Box(modifier = Modifier.weight(unchWeight).fillMaxHeight().background(marketColors.mutedText.copy(alpha = 0.5f)))
                }
                if (decWeight > 0f) {
                    Box(modifier = Modifier.weight(decWeight).fillMaxHeight().background(marketColors.bearish))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Advances ${breadth.advances}",
                    style = MonoNumericStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                    color = marketColors.bullish,
                )
                Text(
                    text = "Declines ${breadth.declines}",
                    style = MonoNumericStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                    color = marketColors.bearish,
                )
            }
        }

        highlights.forEach { bullet ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
                Text(
                    text = IpoDateUtils.decodeHtmlEntities(bullet),
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.5.sp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
internal fun UsMacrosGridSection(
    macros: List<MarketQuoteItem>,
    modifier: Modifier = Modifier,
) {
    if (macros.isEmpty()) return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("us_rates_macros_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "USA Rates & Macros",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
        )
        macros.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                UsMacroCard(item = pair[0], modifier = Modifier.weight(1f))
                if (pair.size > 1) {
                    UsMacroCard(item = pair[1], modifier = Modifier.weight(1f))
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun UsMacroCard(
    item: MarketQuoteItem,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current
    val isYield = item.name.contains("Yield", ignoreCase = true) || item.ticker.equals("TNX", ignoreCase = true)
    val displayValue = if (isYield) {
        "${formatPlainPrice(item.close)}%"
    } else {
        formatMarketNumber(item.close, unit = item.unit)
    }
    val isPositive = item.dayChangePct >= 0.0
    val accent = if (isPositive) marketColors.bullish else marketColors.bearish
    val container = if (isPositive) marketColors.bullishContainer else marketColors.bearishContainer

    Column(
        modifier = modifier
            .glassPanel(
                glass = glass,
                shape = RoundedCornerShape(14.dp),
                fillColor = glass.cardFill,
                borderWidth = 0.8.dp,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = item.name.ifBlank { item.ticker },
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = displayValue,
                style = MonoNumericStyle.copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(modifier = Modifier.width(4.dp))
            ChangePctPill(
                pct = item.dayChangePct,
                textColor = accent,
                bgColor = container,
            )
        }
    }
}

@Composable
internal fun UsMoverTabsRow(
    selectedTab: UsMoverTab,
    onSelectTab: (UsMoverTab) -> Unit,
) {
    val glass = LocalGlassStyle.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("us_mover_tabs_row"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        UsMoverTab.entries.forEach { tab ->
            FilterChip(
                selected = selectedTab == tab,
                onClick = { onSelectTab(tab) },
                label = { Text(text = tab.label, maxLines = 1) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = glass.pillFill,
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("us_mover_tab_${tab.name.lowercase()}"),
            )
        }
    }
}

@Composable
internal fun UsStockMoverRow(
    stock: MarketQuoteItem,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current
    val isDayPos = stock.dayChangePct >= 0.0
    val dayColor = if (isDayPos) marketColors.bullish else marketColors.bearish
    val dayBg = if (isDayPos) marketColors.bullishContainer else marketColors.bearishContainer
    val weekColor = if (stock.weekChangePct >= 0.0) marketColors.bullish else marketColors.bearish

    val decodedName = remember(stock.name, stock.ticker) {
        IpoDateUtils.decodeHtmlEntities(stock.name.ifBlank { stock.ticker })
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .glassPanel(
                glass = glass,
                shape = RoundedCornerShape(14.dp),
                fillColor = glass.cardFill,
                borderWidth = 0.8.dp,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("us_mover_row_${stock.ticker.ifBlank { stock.name }}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StockLogoAvatar(
            name = decodedName,
            ticker = stock.ticker.ifBlank { stock.symbol },
            logoUrl = stock.logoUrl,
        )

        Spacer(modifier = Modifier.width(10.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = decodedName,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stock.ticker.ifBlank { stock.symbol },
                    style = MonoNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                    color = marketColors.mutedText,
                    maxLines = 1,
                )
                if (stock.turnoverUsdLabel.isNotBlank()) {
                    Text(
                        text = "• ${stock.turnoverUsdLabel}",
                        style = MonoNumericStyle.copy(fontSize = 10.5.sp),
                        color = marketColors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "$${formatPlainPrice(stock.close)}",
                    style = MonoNumericStyle.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                ChangePctPill(
                    pct = stock.dayChangePct,
                    textColor = dayColor,
                    bgColor = dayBg,
                )
            }
            Text(
                text = "1W ${formatSignedPct(stock.weekChangePct)}",
                style = MonoNumericStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium),
                color = weekColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun UsSectorEtfBarsSection(
    sectors: List<MarketQuoteItem>,
    modifier: Modifier = Modifier,
) {
    if (sectors.isEmpty()) return
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current
    val ranked = remember(sectors) { sectors.sortedByDescending { it.dayChangePct } }
    val maxAbsPct = remember(ranked) { ranked.maxOfOrNull { abs(it.dayChangePct) }?.coerceAtLeast(0.5) ?: 1.0 }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassPanel(
                glass = glass,
                shape = RoundedCornerShape(16.dp),
                fillColor = glass.cardFill,
                borderWidth = 0.9.dp,
            )
            .padding(14.dp)
            .testTag("us_sector_etfs_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "USA Sector ETFs",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        ranked.forEach { etf ->
            val isPos = etf.dayChangePct >= 0.0
            val barColor = if (isPos) marketColors.bullish else marketColors.bearish
            val fraction = (abs(etf.dayChangePct) / maxAbsPct).toFloat().coerceIn(0.06f, 1f)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = etf.name.ifBlank { etf.ticker },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatSignedPct(etf.dayChangePct),
                        style = MonoNumericStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                        color = barColor,
                        maxLines = 1,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(marketColors.border.copy(alpha = 0.4f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(99.dp))
                            .background(barColor),
                    )
                }
            }
        }
    }
}

@Composable
internal fun UsMarketIpoTabsRow(
    selectedTab: UsMarketIpoTab,
    pricedCount: Int,
    upcomingCount: Int,
    filedCount: Int,
    onSelectTab: (UsMarketIpoTab) -> Unit,
) {
    val glass = LocalGlassStyle.current
    val items = listOf(
        Triple(UsMarketIpoTab.PRICED, pricedCount, "us_wrap_ipo_tab_priced"),
        Triple(UsMarketIpoTab.UPCOMING, upcomingCount, "us_wrap_ipo_tab_upcoming"),
        Triple(UsMarketIpoTab.FILED, filedCount, "us_wrap_ipo_tab_filed"),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("us_wrap_ipo_tabs_row"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { (tab, count, tag) ->
            FilterChip(
                selected = selectedTab == tab,
                onClick = { onSelectTab(tab) },
                label = {
                    Text(
                        text = "${tab.label} ($count)",
                        maxLines = 1,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = glass.pillFill,
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag(tag),
            )
        }
    }
}

@Composable
internal fun UsMarketIpoCard(
    item: UsMarketIpoItem,
    usdInrRate: Double,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current
    val approxInr = remember(item.priceRange, item.currentPrice, usdInrRate) {
        UsIpoFormatters.formatApproxInrPriceRange(item.priceRange, usdInrRate)
            ?: UsIpoFormatters.formatApproxInrPriceRange(item.currentPrice, usdInrRate)
    }
    val hasReturn = item.returnPct != null && item.returnLabel.isNotBlank() && item.returnLabel != "—"
    val retPositive = (item.returnPct ?: 0.0) >= 0.0
    val retColor = if (retPositive) marketColors.bullish else marketColors.bearish
    val retBg = if (retPositive) marketColors.bullishContainer else marketColors.bearishContainer

    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassPanel(
                glass = glass,
                shape = RoundedCornerShape(16.dp),
                fillColor = glass.cardFill,
                borderWidth = 0.85.dp,
            )
            .padding(14.dp)
            .testTag("us_wrap_ipo_card_${item.symbol.ifBlank { item.companyName }}"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = IpoDateUtils.decodeHtmlEntities(item.companyName),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (item.symbol.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = item.symbol,
                                style = MonoNumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (item.exchange.isNotBlank()) {
                        Text(
                            text = item.exchange,
                            style = MaterialTheme.typography.labelSmall,
                            color = marketColors.mutedText,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (hasReturn) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = retBg,
                    border = BorderStroke(0.5.dp, retColor.copy(alpha = 0.25f)),
                ) {
                    Text(
                        text = if (retPositive && !item.returnLabel.startsWith("+")) "+${item.returnLabel}" else item.returnLabel,
                        style = MonoNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                        color = retColor,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
            }
        }

        HorizontalDivider(color = glass.hairline, thickness = 0.6.dp)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Offer Price", style = MaterialTheme.typography.labelSmall, color = marketColors.mutedText)
                Text(
                    text = item.priceRange.ifBlank { "TBD" },
                    style = MonoNumericStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!approxInr.isNullOrBlank()) {
                    Text(
                        text = approxInr,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = marketColors.mutedText,
                    )
                }
            }
            Column(modifier = Modifier.weight(0.9f)) {
                Text("Current", style = MaterialTheme.typography.labelSmall, color = marketColors.mutedText)
                Text(
                    text = item.currentPrice.ifBlank { "—" },
                    style = MonoNumericStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Date", style = MaterialTheme.typography.labelSmall, color = marketColors.mutedText)
                Text(
                    text = item.date.ifBlank { "TBA" },
                    style = MonoNumericStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
