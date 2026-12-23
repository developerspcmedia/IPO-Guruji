package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.FinancialYearReport
import com.example.ui.theme.InterSans
import com.example.ui.theme.LocalMarketColors
import kotlin.math.abs
import kotlin.math.max

@Composable
fun FinancialBarChart(
    years: List<FinancialYearReport>,
    modifier: Modifier = Modifier,
) {
    if (years.isEmpty()) return
    val marketColors = LocalMarketColors.current
    val revenueColor = MaterialTheme.colorScheme.primary
    val ebitdaColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val patColor = MaterialTheme.colorScheme.onSurface
    val gridColor = marketColors.border

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendDot(label = "Revenue", color = revenueColor)
            LegendDot(label = "EBITDA", color = ebitdaColor)
            LegendDot(label = "PAT", color = patColor)
        }

        Spacer(modifier = Modifier.height(12.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp),
        ) {
            val maxVal = years.maxOf {
                max(abs(it.revenueCr), max(abs(it.ebitdaCr), abs(it.patCr)))
            }.coerceAtLeast(10.0).toFloat()

            val topPad = 10.dp.toPx()
            val bottomPad = 6.dp.toPx()
            val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

            listOf(0f, 0.5f, 1f).forEach { ratio ->
                val y = topPad + chartHeight * ratio
                drawLine(
                    color = gridColor.copy(alpha = 0.65f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = if (ratio == 1f) null else dashEffect,
                )
            }

            val groupWidth = size.width / years.size
            val barWidth = (groupWidth * 0.20f).coerceAtMost(20.dp.toPx())
            val barGap = barWidth * 0.35f
            val totalGroupBarsWidth = barWidth * 3 + barGap * 2

            years.forEachIndexed { index, report ->
                val groupStartX = index * groupWidth + (groupWidth - totalGroupBarsWidth) / 2f
                val values = listOf(
                    report.revenueCr.toFloat() to revenueColor,
                    report.ebitdaCr.toFloat() to ebitdaColor,
                    report.patCr.toFloat() to patColor,
                )
                values.forEachIndexed { barIndex, (rawValue, defaultColor) ->
                    val magnitude = abs(rawValue)
                    val barColor = if (rawValue < 0f) marketColors.bearish else defaultColor
                    val barHeight = ((magnitude / maxVal) * chartHeight).coerceAtLeast(4.dp.toPx())
                    val x = groupStartX + barIndex * (barWidth + barGap)
                    val y = topPad + chartHeight - barHeight
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(x, y),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            years.forEach { report ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = report.fiscalYear,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = InterSans,
                            fontFeatureSettings = "tnum",
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "PAT ${formatCrores(report.patCr)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = InterSans,
                            fontFeatureSettings = "tnum",
                        ),
                        color = if (report.patCr < 0) marketColors.bearish else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
fun SubscriptionProgressBar(
    label: String,
    multiplier: Double,
    maxScale: Double,
    barColor: Color,
    modifier: Modifier = Modifier,
) {
    val targetProgress = if (maxScale > 0.0) {
        (multiplier / maxScale).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 500),
        label = "sub_bar_$label",
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = if (multiplier > 0.0) formatSubX(multiplier) else "—",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = InterSans,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = if (multiplier >= 1.0) barColor else MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            if (multiplier > 0.0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction = animatedProgress.coerceAtLeast(0.03f))
                        .height(6.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(barColor),
                )
            }
        }
    }
}
