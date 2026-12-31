package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.FiiDiiRow
import com.example.data.model.MarketBreadth
import com.example.data.model.MarketQuoteItem
import com.example.ui.components.StockLogoAvatar
import com.example.ui.components.glassPanel
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MonoNumericStyle
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun MarketIndexCard(
    item: MarketQuoteItem,
    isVix: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current
    val isPositive = item.dayChangePct >= 0.0
    val accent = if (isVix) {
        if (isPositive) marketColors.bearish else marketColors.bullish
    } else {
        if (isPositive) marketColors.bullish else marketColors.bearish
    }
    val container = if (isVix) {
        if (isPositive) marketColors.bearishContainer else marketColors.bullishContainer
    } else {
        if (isPositive) marketColors.bullishContainer else marketColors.bearishContainer
    }

    Box(
        modifier = modifier
            .width(176.dp)
            .glassPanel(
                glass = glass,
                shape = RoundedCornerShape(16.dp),
                fillColor = glass.cardFill,
                borderWidth = 0.9.dp,
            )
            .padding(12.dp)
            .testTag("market_index_card_${item.ticker.ifBlank { item.name }}"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.name.ifBlank { item.ticker },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isVix) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(marketColors.smeContainer)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = "VOL",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = marketColors.smeBadge,
                            maxLines = 1,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatMarketNumber(item.close, unit = item.unit),
                    style = MonoNumericStyle.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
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
                    .height(30.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MiniPeriodStat(
                    label = "1W",
                    pct = item.weekChangePct,
                    invertColor = isVix,
                )
                MiniPeriodStat(
                    label = "1M",
                    pct = item.monthChangePct,
                    invertColor = isVix,
                )
            }
        }
    }
}

@Composable
internal fun MiniPeriodStat(
    label: String,
    pct: Double,
    invertColor: Boolean = false,
) {
    val marketColors = LocalMarketColors.current
    val positive = if (invertColor) pct < 0.0 else pct >= 0.0
    val valueColor = if (pct == 0.0) marketColors.mutedText else if (positive) marketColors.bullish else marketColors.bearish

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = marketColors.mutedText,
            maxLines = 1,
        )
        Text(
            text = formatSignedPct(pct),
            style = MonoNumericStyle.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = valueColor,
            maxLines = 1,
        )
    }
}

@Composable
internal fun MiniSparklineCanvas(
    values: List<Double>,
    lineColor: Color,
    modifier: Modifier = Modifier,
) {
    val gridColor = LocalMarketColors.current.border.copy(alpha = 0.45f)
    Canvas(modifier = modifier) {
        if (values.size < 2) {
            drawLine(
                color = gridColor,
                start = Offset(0f, size.height * 0.5f),
                end = Offset(size.width, size.height * 0.5f),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            return@Canvas
        }
        val minVal = values.minOrNull() ?: 0.0
        val maxVal = values.maxOrNull() ?: 0.0
        val span = (maxVal - minVal).takeIf { it > 0.0 } ?: 1.0
        val padY = 2.dp.toPx()
        val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
        val stepX = size.width / (values.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()

        values.forEachIndexed { index, v ->
            val x = index * stepX
            val normalized = ((v - minVal) / span).toFloat()
            val y = size.height - padY - (normalized * usableH)
            if (index == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    lineColor.copy(alpha = 0.24f),
                    Color.Transparent,
                ),
            ),
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(
                width = 1.8.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

@Composable
internal fun FiiDiiBreadthSection(
    fiiDii: List<FiiDiiRow>,
    breadth: MarketBreadth,
    modifier: Modifier = Modifier,
) {
    var showHistory by rememberSaveable { mutableStateOf(false) }
    val latest = fiiDii.firstOrNull()
    val historyRows = remember(fiiDii) { fiiDii.take(5) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isNarrow = maxWidth < 380.dp
            if (isNarrow) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FiiDiiSummaryCard(
                        latest = latest,
                        hasHistory = historyRows.size > 1,
                        historyExpanded = showHistory,
                        onToggleHistory = { showHistory = !showHistory },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MarketBreadthCard(
                        breadth = breadth,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FiiDiiSummaryCard(
                        latest = latest,
                        hasHistory = historyRows.size > 1,
                        historyExpanded = showHistory,
                        onToggleHistory = { showHistory = !showHistory },
                        modifier = Modifier.weight(1.15f),
                    )
                    MarketBreadthCard(
                        breadth = breadth,
                        modifier = Modifier.weight(0.85f),
                    )
                }
            }
        }

        AnimatedVisibility(visible = showHistory && historyRows.isNotEmpty()) {
            FiiDiiHistoryCard(rows = historyRows)
        }
    }
}

@Composable
private fun FiiDiiSummaryCard(
    latest: FiiDiiRow?,
    hasHistory: Boolean,
    historyExpanded: Boolean,
    onToggleHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current

    Column(
        modifier = modifier
            .glassPanel(
                glass = glass,
                shape = RoundedCornerShape(16.dp),
                fillColor = glass.cardFill,
                borderWidth = 0.9.dp,
            )
            .padding(12.dp)
            .testTag("fii_dii_summary_card"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "FII / DII Cash",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            if (latest != null && latest.date.isNotBlank()) {
                Text(
                    text = latest.date.takeLast(5),
                    style = MonoNumericStyle.copy(fontSize = 10.5.sp),
                    color = marketColors.mutedText,
                    maxLines = 1,
                )
            }
        }

        if (latest == null) {
            Text(
                text = "Institutional flow data unavailable",
                style = MaterialTheme.typography.bodySmall,
                color = marketColors.mutedText,
            )
        } else {
            FlowStatRow(label = "FII", valueCr = latest.fiiCashCr)
            FlowStatRow(label = "DII", valueCr = latest.diiCashCr)
            HorizontalDivider(
                thickness = 0.6.dp,
                color = marketColors.border.copy(alpha = 0.7f),
            )
            FlowStatRow(label = "Net", valueCr = latest.netCashCr, emphasize = true)
        }

        if (hasHistory) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onToggleHistory)
                    .padding(top = 2.dp)
                    .testTag("fii_dii_history_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "History (Last 5 Days)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
                Icon(
                    imageVector = if (historyExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (historyExpanded) "Collapse history" else "Expand history",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun FlowStatRow(
    label: String,
    valueCr: Double,
    emphasize: Boolean = false,
) {
    val marketColors = LocalMarketColors.current
    val color = when {
        valueCr > 0.0 -> marketColors.bullish
        valueCr < 0.0 -> marketColors.bearish
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = if (emphasize) {
                MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium)
            } else {
                MaterialTheme.typography.bodySmall
            },
            color = if (emphasize) MaterialTheme.colorScheme.onSurface else marketColors.mutedText,
            maxLines = 1,
        )
        Text(
            text = formatCroreFlow(valueCr),
            style = MonoNumericStyle.copy(
                fontSize = if (emphasize) 12.5.sp else 12.sp,
                fontWeight = if (emphasize) FontWeight.SemiBold else FontWeight.SemiBold,
            ),
            color = color,
            maxLines = 1,
        )
    }
}

@Composable
private fun FiiDiiHistoryCard(rows: List<FiiDiiRow>) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassPanel(
                glass = glass,
                shape = RoundedCornerShape(14.dp),
                fillColor = glass.cardFill,
                borderWidth = 0.8.dp,
            )
            .padding(12.dp)
            .testTag("fii_dii_history_list"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Recent Sessions (₹ Cr)",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
        )
        rows.forEachIndexed { idx, row ->
            if (idx > 0) {
                HorizontalDivider(
                    thickness = 0.6.dp,
                    color = marketColors.border.copy(alpha = 0.55f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.label.ifBlank { row.date },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "FII ${formatCroreFlow(row.fiiCashCr)} • DII ${formatCroreFlow(row.diiCashCr)}",
                        style = MonoNumericStyle.copy(fontSize = 10.5.sp),
                        color = marketColors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                val netColor = if (row.netCashCr >= 0.0) marketColors.bullish else marketColors.bearish
                Text(
                    text = formatCroreFlow(row.netCashCr),
                    style = MonoNumericStyle.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = netColor,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun MarketBreadthCard(
    breadth: MarketBreadth,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current
    val total = breadth.computedTotal.coerceAtLeast(1)
    val advWeight = (breadth.advances.toFloat() / total).coerceAtLeast(0f)
    val decWeight = (breadth.declines.toFloat() / total).coerceAtLeast(0f)
    val unchWeight = (breadth.unchanged.toFloat() / total).coerceAtLeast(0f)

    Column(
        modifier = modifier
            .glassPanel(
                glass = glass,
                shape = RoundedCornerShape(16.dp),
                fillColor = glass.cardFill,
                borderWidth = 0.9.dp,
            )
            .padding(12.dp)
            .testTag("market_breadth_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Market Breadth",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )

        // Split bar for Advances vs Declines vs Unchanged
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(marketColors.border.copy(alpha = 0.45f)),
        ) {
            if (advWeight > 0f) {
                Box(
                    modifier = Modifier
                        .weight(advWeight)
                        .fillMaxHeight()
                        .background(marketColors.bullish),
                )
            }
            if (unchWeight > 0f) {
                Box(
                    modifier = Modifier
                        .weight(unchWeight)
                        .fillMaxHeight()
                        .background(marketColors.mutedText.copy(alpha = 0.5f)),
                )
            }
            if (decWeight > 0f) {
                Box(
                    modifier = Modifier
                        .weight(decWeight)
                        .fillMaxHeight()
                        .background(marketColors.bearish),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BreadthLegendColumn("Adv", breadth.advances, marketColors.bullish)
            BreadthLegendColumn("Dec", breadth.declines, marketColors.bearish)
            BreadthLegendColumn("Unch", breadth.unchanged, marketColors.mutedText)
        }
    }
}

@Composable
private fun BreadthLegendColumn(
    label: String,
    count: Int,
    color: Color,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = count.toString(),
            style = MonoNumericStyle.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = color,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = LocalMarketColors.current.mutedText,
        )
    }
}

@Composable
internal fun ExpandableHighlightsCard(
    highlights: List<String>,
    modifier: Modifier = Modifier,
) {
    if (highlights.isEmpty()) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current
    val visibleItems = if (expanded) highlights else highlights.take(2)
    val canExpand = highlights.size > 2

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
            .testTag("market_highlights_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Daily Highlights",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        visibleItems.forEach { bullet ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
                Text(
                    text = bullet,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (canExpand) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .minimumInteractiveComponentSize()
                    .clickable { expanded = !expanded }
                    .testTag("highlights_expand_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = if (expanded) "Show Less" else "Read Full Summary (${highlights.size})",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse summary" else "Expand full summary",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
internal fun StockMoverRow(
    stock: MarketQuoteItem,
    showShockBadge: Boolean = false,
    show52WDistance: String? = null,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current
    val isPositive = stock.dayChangePct >= 0.0
    val changeColor = if (isPositive) marketColors.bullish else marketColors.bearish
    val changeBg = if (isPositive) marketColors.bullishContainer else marketColors.bearishContainer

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
            .testTag("mover_row_${stock.ticker.ifBlank { stock.name }}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StockLogoAvatar(
            name = stock.name.ifBlank { stock.ticker },
            ticker = stock.ticker.ifBlank { stock.symbol },
            logoUrl = stock.logoUrl,
        )

        Spacer(modifier = Modifier.width(10.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = stock.name.ifBlank { stock.ticker },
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
                    style = MonoNumericStyle.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = marketColors.mutedText,
                    maxLines = 1,
                )
                if (stock.sector.isNotBlank()) {
                    Text(
                        text = "• ${stock.sector}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = marketColors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "₹${formatPlainPrice(stock.close)}",
                    style = MonoNumericStyle.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                ChangePctPill(
                    pct = stock.dayChangePct,
                    textColor = changeColor,
                    bgColor = changeBg,
                )
            }
            val subText = when {
                show52WDistance != null -> show52WDistance
                showShockBadge -> "Vol ${formatVolumeCompact(stock.volume)} • ${String.format(Locale.US, "%.1fx", stock.volShockRatio)}"
                stock.volume > 0L -> "Vol ${formatVolumeCompact(stock.volume)} • ${String.format(Locale.US, "%.1fx", stock.volShockRatio)}"
                else -> "Turnover ₹${String.format(Locale.US, "%.1f", stock.turnoverCr)} Cr"
            }
            Text(
                text = subText,
                style = MonoNumericStyle.copy(fontSize = 10.5.sp),
                color = if (showShockBadge && stock.volShockRatio >= 2.0) marketColors.smeBadge else marketColors.mutedText,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun CompactQuoteTile(
    item: MarketQuoteItem,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current
    val isPositive = item.dayChangePct >= 0.0
    val changeColor = if (isPositive) marketColors.bullish else marketColors.bearish
    val changeBg = if (isPositive) marketColors.bullishContainer else marketColors.bearishContainer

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
                text = formatMarketNumber(item.close, unit = item.unit),
                style = MonoNumericStyle.copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            ChangePctPill(
                pct = item.dayChangePct,
                textColor = changeColor,
                bgColor = changeBg,
            )
        }
        if (item.desc.isNotBlank()) {
            Text(
                text = item.desc,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = marketColors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun ChangePctPill(
    pct: Double,
    textColor: Color,
    bgColor: Color,
) {
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = bgColor,
        border = BorderStroke(0.5.dp, textColor.copy(alpha = 0.25f)),
    ) {
        Text(
            text = formatSignedPct(pct),
            style = MonoNumericStyle.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = textColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

internal fun formatMarketNumber(value: Double, unit: String = ""): String {
    val cleanUnit = unit.trim()
    val formatted = formatPlainPrice(value)
    return if (cleanUnit.isNotEmpty()) "$cleanUnit$formatted" else formatted
}

internal fun formatPlainPrice(value: Double): String {
    val absVal = abs(value)
    return when {
        absVal >= 1000.0 -> String.format(Locale.US, "%,.2f", value)
        absVal >= 10.0 -> String.format(Locale.US, "%.2f", value)
        else -> String.format(Locale.US, "%.2f", value)
    }
}

internal fun formatSignedPct(pct: Double): String {
    val prefix = if (pct > 0.0) "+" else ""
    return "$prefix${String.format(Locale.US, "%.2f", pct)}%"
}

internal fun formatCroreFlow(valueCr: Double): String {
    val prefix = if (valueCr > 0.0) "+" else if (valueCr < 0.0) "-" else ""
    return "${prefix}₹${String.format(Locale.US, "%,.0f", abs(valueCr))} Cr"
}

internal fun formatVolumeCompact(volume: Long): String = when {
    volume >= 10_000_000L -> String.format(Locale.US, "%.2f Cr", volume / 10_000_000.0)
    volume >= 100_000L -> String.format(Locale.US, "%.2f L", volume / 100_000.0)
    volume >= 1_000L -> String.format(Locale.US, "%.1f K", volume / 1_000.0)
    else -> volume.toString()
}
