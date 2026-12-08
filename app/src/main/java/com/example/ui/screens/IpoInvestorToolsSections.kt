package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.widget.Toast
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.outlined.AccessAlarm
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.IpoDateUtils
import com.example.data.model.IpoEntity
import com.example.ui.components.formatCrores
import com.example.ui.components.formatRupees
import com.example.ui.components.formatSubX
import com.example.ui.components.glassBorderStroke
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MonoNumericStyle
import java.util.Calendar
import java.util.Locale
import kotlin.math.pow

data class CategoryOddsSnapshot(
    val id: String = "",
    val categoryLabel: String,
    val subtitle: String,
    val probabilityPercent: Double,
    val capitalRequired: Int,
    val subscriptionX: Double,
    val hasSubscriptionData: Boolean = subscriptionX > 0.0,
    val isApplicationBased: Boolean = false,
)

data class AllotmentProbabilityResult(
    val singlePanRetailPercent: Double,
    val multiPanRetailPercent: Double,
    val panCount: Int,
    val sHniPercent: Double,
    val bHniPercent: Double,
    val singlePanSHniPercent: Double = sHniPercent,
    val singlePanBHniPercent: Double = bHniPercent,
    val hasRetailData: Boolean = false,
    val hasSHniData: Boolean = false,
    val hasBHniData: Boolean = false,
    val bestStrategyHeadline: String,
    val rows: List<CategoryOddsSnapshot>,
)

object AllotmentProbabilityCalculator {
    private data class ResolvedCategorySub(
        val multipleX: Double,
        val hasData: Boolean,
        val isApplicationBased: Boolean = false,
        val isCombinedNiiEstimate: Boolean = false,
    )

    fun calculate(ipo: IpoEntity, panCount: Int): AllotmentProbabilityResult {
        val safePans = panCount.coerceIn(1, 5)
        val liveById = ipo.liveApplicationCounts.associateBy { it.categoryId }
        val breakupById = ipo.applicationWiseBreakup.associateBy { it.id }
        val latestDaily = ipo.dailySubscriptions.lastOrNull()
        val combinedNiiFallback = ipo.niiCombinedSubX.takeIf { it > 0.0 } ?: 0.0

        val retailResolved = resolveCategorySubscription(
            liveCount = liveById["retail"],
            estimatedReservedApps = breakupById["retail"]?.reservedApplications ?: 0L,
            directSubX = ipo.retailSubX,
            dailyFallbackSubX = latestDaily?.retailX ?: 0.0,
            combinedNiiFallbackSubX = 0.0,
        )
        val sHniResolved = resolveCategorySubscription(
            liveCount = liveById["shni"],
            estimatedReservedApps = breakupById["shni"]?.reservedApplications ?: 0L,
            directSubX = ipo.sNiiSubX,
            dailyFallbackSubX = latestDaily?.sNiiX ?: 0.0,
            combinedNiiFallbackSubX = if (ipo.sNiiSubX <= 0.0 && ipo.bNiiSubX <= 0.0) combinedNiiFallback else 0.0,
        )
        val bHniResolved = resolveCategorySubscription(
            liveCount = liveById["bhni"],
            estimatedReservedApps = breakupById["bhni"]?.reservedApplications ?: 0L,
            directSubX = ipo.bNiiSubX,
            dailyFallbackSubX = latestDaily?.bNiiX ?: 0.0,
            combinedNiiFallbackSubX = if (ipo.sNiiSubX <= 0.0 && ipo.bNiiSubX <= 0.0) combinedNiiFallback else 0.0,
        )

        val retailSub = retailResolved.multipleX
        val sHniSub = sHniResolved.multipleX
        val bHniSub = bHniResolved.multipleX

        val singleRetailProb = if (retailResolved.hasData) singleChance(retailSub) else 0.0
        val multiRetailProb = multiPanChance(singleRetailProb, safePans, retailResolved.hasData)

        val singleSHniProb = if (sHniResolved.hasData) singleChance(sHniSub) else 0.0
        val multiSHniProb = multiPanChance(singleSHniProb, safePans, sHniResolved.hasData)

        val singleBHniProb = if (bHniResolved.hasData) singleChance(bHniSub) else 0.0
        val multiBHniProb = multiPanChance(singleBHniProb, safePans, bHniResolved.hasData)

        val singleRetailPct = singleRetailProb * 100.0
        val multiRetailPct = multiRetailProb * 100.0
        val singleSHniPct = singleSHniProb * 100.0
        val sHniPct = multiSHniProb * 100.0
        val singleBHniPct = singleBHniProb * 100.0
        val bHniPct = multiBHniProb * 100.0

        val unitMinInvestment = ipo.minInvestment.coerceAtLeast(0).toLong()
        val retailCapital = (unitMinInvestment * safePans).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val sHniCapital = (unitMinInvestment * ipo.sHniMinLots * safePans).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val bHniCapital = (unitMinInvestment * ipo.bHniMinLots * safePans).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

        val panLabel = if (safePans == 1) "1 PAN" else "$safePans PANs"
        val hasAnySubData = retailResolved.hasData || sHniResolved.hasData || bHniResolved.hasData
        val bestStrategy = when {
            !hasAnySubData && unitMinInvestment > 0L ->
                "Live subscription data is pending. Applying across $panLabel requires ${formatRupees(retailCapital)} in Retail (${formatRupees(sHniCapital)} in sHNI, ${formatRupees(bHniCapital)} in bHNI)—allotment odds will update once bidding data arrives."
            !hasAnySubData ->
                "Live subscription data and price band are pending. Allotment odds and capital estimates will populate once bidding opens."
            !retailResolved.hasData -> {
                val leadLabel = if (bHniResolved.hasData && (!sHniResolved.hasData || bHniPct >= sHniPct)) {
                    "Big HNI (${formatOddsPct(bHniPct)} across $panLabel)"
                } else {
                    "Small HNI (${formatOddsPct(sHniPct)} across $panLabel)"
                }
                "Retail subscription is still pending. Based on available NII bids, $leadLabel currently leads on allotment odds."
            }
            retailSub <= 1.0 ->
                "Retail is under-subscribed (${formatSubX(retailSub)}): 1 lot per PAN has near-certain allotment."
            bHniResolved.hasData && bHniPct > multiRetailPct && (!sHniResolved.hasData || bHniPct >= sHniPct) ->
                "Big HNI (${formatOddsPct(bHniPct)} across $panLabel) currently beats Retail (${formatOddsPct(multiRetailPct)}) on allotment odds."
            sHniResolved.hasData && sHniPct > multiRetailPct ->
                "Small HNI (${formatOddsPct(sHniPct)} across $panLabel) offers stronger odds than Retail (${formatOddsPct(multiRetailPct)}) right now."
            safePans > 1 && multiRetailPct > singleRetailPct + 0.5 ->
                "Splitting 1 min bid across $safePans Family PANs lifts Retail odds from ${formatOddsPct(singleRetailPct)} to ${formatOddsPct(multiRetailPct)}."
            else ->
                "Apply 1 minimum bid per unique PAN (applying multiple lots in 1 PAN does not boost lottery odds when oversubscribed)."
        }

        val rows = listOf(
            CategoryOddsSnapshot(
                id = "retail",
                categoryLabel = if (safePans == 1) "Retail (1 PAN)" else "Retail ($safePans PANs • 1 Lot ea)",
                subtitle = formatCategorySubtitle(
                    resolved = retailResolved,
                    pendingFallback = "Live sub pending",
                ),
                probabilityPercent = multiRetailPct,
                capitalRequired = retailCapital,
                subscriptionX = retailSub,
                hasSubscriptionData = retailResolved.hasData,
                isApplicationBased = retailResolved.isApplicationBased,
            ),
            CategoryOddsSnapshot(
                id = "shni",
                categoryLabel = if (safePans == 1) "Small HNI (sHNI • 1 PAN)" else "Small HNI (sHNI • $safePans PANs)",
                subtitle = formatCategorySubtitle(
                    resolved = sHniResolved,
                    pendingFallback = "₹2L–₹10L quota",
                ),
                probabilityPercent = sHniPct,
                capitalRequired = sHniCapital,
                subscriptionX = sHniSub,
                hasSubscriptionData = sHniResolved.hasData,
                isApplicationBased = sHniResolved.isApplicationBased,
            ),
            CategoryOddsSnapshot(
                id = "bhni",
                categoryLabel = if (safePans == 1) "Big HNI (bHNI • 1 PAN)" else "Big HNI (bHNI • $safePans PANs)",
                subtitle = formatCategorySubtitle(
                    resolved = bHniResolved,
                    pendingFallback = "> ₹10L quota",
                ),
                probabilityPercent = bHniPct,
                capitalRequired = bHniCapital,
                subscriptionX = bHniSub,
                hasSubscriptionData = bHniResolved.hasData,
                isApplicationBased = bHniResolved.isApplicationBased,
            ),
        )

        return AllotmentProbabilityResult(
            singlePanRetailPercent = singleRetailPct,
            multiPanRetailPercent = multiRetailPct,
            panCount = safePans,
            sHniPercent = sHniPct,
            bHniPercent = bHniPct,
            singlePanSHniPercent = singleSHniPct,
            singlePanBHniPercent = singleBHniPct,
            hasRetailData = retailResolved.hasData,
            hasSHniData = sHniResolved.hasData,
            hasBHniData = bHniResolved.hasData,
            bestStrategyHeadline = bestStrategy,
            rows = rows,
        )
    }

    private fun multiPanChance(singleProb: Double, panCount: Int, hasData: Boolean): Double = when {
        !hasData -> 0.0
        panCount <= 1 -> singleProb
        singleProb >= 1.0 -> 1.0
        else -> 1.0 - (1.0 - singleProb).pow(panCount.toDouble())
    }

    private fun resolveCategorySubscription(
        liveCount: com.example.data.model.LiveApplicationCount?,
        estimatedReservedApps: Long,
        directSubX: Double,
        dailyFallbackSubX: Double,
        combinedNiiFallbackSubX: Double,
    ): ResolvedCategorySub {
        val effectiveReserved = liveCount?.reservedApplications?.takeIf { it > 0L } ?: estimatedReservedApps
        if (liveCount != null && liveCount.appliedApplications > 0L && effectiveReserved > 0L) {
            val appMultiple = liveCount.appliedApplications.toDouble() / effectiveReserved.toDouble()
            if (appMultiple > 0.0) {
                return ResolvedCategorySub(
                    multipleX = appMultiple,
                    hasData = true,
                    isApplicationBased = true,
                )
            }
        }
        val liveSub = liveCount?.subscriptionX?.takeIf { it > 0.0 }
        if (liveSub != null) {
            return ResolvedCategorySub(multipleX = liveSub, hasData = true)
        }
        if (directSubX > 0.0) {
            return ResolvedCategorySub(multipleX = directSubX, hasData = true)
        }
        if (dailyFallbackSubX > 0.0) {
            return ResolvedCategorySub(multipleX = dailyFallbackSubX, hasData = true)
        }
        if (combinedNiiFallbackSubX > 0.0) {
            return ResolvedCategorySub(
                multipleX = combinedNiiFallbackSubX,
                hasData = true,
                isCombinedNiiEstimate = true,
            )
        }
        return ResolvedCategorySub(multipleX = 0.0, hasData = false)
    }

    private fun formatCategorySubtitle(
        resolved: ResolvedCategorySub,
        pendingFallback: String,
    ): String = when {
        !resolved.hasData -> pendingFallback
        resolved.isApplicationBased -> "${formatSubX(resolved.multipleX)} app-wise"
        resolved.isCombinedNiiEstimate -> "${formatSubX(resolved.multipleX)} NII est."
        else -> "${formatSubX(resolved.multipleX)} sub"
    }

    private fun singleChance(subscriptionX: Double): Double {
        if (subscriptionX <= 0.0) return 0.0
        if (subscriptionX <= 1.0) return 1.0
        return (1.0 / subscriptionX).coerceIn(0.0, 1.0)
    }

    fun formatOddsPct(percent: Double): String {
        return when {
            percent <= 0.0 -> "Pending"
            percent >= 99.95 -> "100%"
            percent < 0.1 -> "<0.1%"
            percent < 9.95 -> String.format(Locale.US, "%.1f%%", percent)
            else -> String.format(Locale.US, "%.0f%%", percent)
        }
    }
}

data class FreshVsOfsBreakdown(
    val freshCr: Double,
    val ofsCr: Double,
    val totalCr: Double,
    val freshPercent: Double,
    val ofsPercent: Double,
    val verdictLabel: String,
    val verdictDetail: String,
    val isBullishSignal: Boolean,
)

object FreshVsOfsAnalyzer {
    fun analyze(ipo: IpoEntity): FreshVsOfsBreakdown? {
        val rawFresh = ipo.freshIssueCr.coerceAtLeast(0.0)
        val rawOfs = ipo.ofsCr.coerceAtLeast(0.0)
        val total = when {
            rawFresh + rawOfs > 0.0 -> rawFresh + rawOfs
            ipo.issueSizeCr > 0.0 -> ipo.issueSizeCr
            else -> return null
        }
        val effectiveFresh = if (rawFresh + rawOfs > 0.0) rawFresh else total
        val effectiveOfs = if (rawFresh + rawOfs > 0.0) rawOfs else 0.0
        val freshPct = ((effectiveFresh / total) * 100.0).coerceIn(0.0, 100.0)
        val ofsPct = (100.0 - freshPct).coerceIn(0.0, 100.0)

        val (verdict, detail, bullish) = when {
            freshPct >= 99.5 -> Triple(
                "100% Fresh Capital",
                "Entire IPO proceeds flow directly into company growth, capex, or debt reduction.",
                true,
            )
            freshPct >= 65.0 -> Triple(
                "Growth-Focused",
                "Majority fresh issue strengthens the balance sheet with limited promoter exit.",
                true,
            )
            freshPct >= 35.0 -> Triple(
                "Balanced Mix",
                "Combines fresh growth capital with partial early investor/promoter liquidity.",
                true,
            )
            freshPct > 0.5 -> Triple(
                "OFS-Heavy",
                "Most proceeds go to selling shareholders rather than company operations.",
                false,
            )
            else -> Triple(
                "100% Offer for Sale",
                "Pure secondary exit — company receives zero fresh proceeds from this IPO.",
                false,
            )
        }

        return FreshVsOfsBreakdown(
            freshCr = effectiveFresh,
            ofsCr = effectiveOfs,
            totalCr = total,
            freshPercent = freshPct,
            ofsPercent = ofsPct,
            verdictLabel = verdict,
            verdictDetail = detail,
            isBullishSignal = bullish,
        )
    }
}

fun launchAddIpoEventToCalendar(
    context: Context,
    title: String,
    dateText: String,
    description: String,
    hourOfDay: Int = 10,
    allDay: Boolean = false,
) {
    val parsedMs = IpoDateUtils.parseFlexibleDateMs(dateText)
    val startCal = Calendar.getInstance().apply {
        if (parsedMs != null) {
            timeInMillis = parsedMs
        }
        set(Calendar.HOUR_OF_DAY, hourOfDay)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val endCal = (startCal.clone() as Calendar).apply {
        add(Calendar.HOUR_OF_DAY, 1)
    }

    val intent = Intent(Intent.ACTION_INSERT).apply {
        data = CalendarContract.Events.CONTENT_URI
        putExtra(CalendarContract.Events.TITLE, title)
        putExtra(CalendarContract.Events.DESCRIPTION, description)
        putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, allDay)
        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startCal.timeInMillis)
        putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endCal.timeInMillis)
    }

    val launched = runCatching {
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    if (!launched) {
        Toast.makeText(
            context,
            "No calendar app found on this device.",
            Toast.LENGTH_SHORT,
        ).show()
    }
}

@Composable
fun FreshVsOfsVisualBarCard(
    ipo: IpoEntity,
    modifier: Modifier = Modifier,
) {
    val breakdown = remember(ipo.id, ipo.freshIssueCr, ipo.ofsCr, ipo.issueSizeCr) {
        FreshVsOfsAnalyzer.analyze(ipo)
    } ?: return

    val marketColors = LocalMarketColors.current
    val freshTone = MaterialTheme.colorScheme.onSurface
    val ofsTone = MaterialTheme.colorScheme.onSurfaceVariant
    val ofsBarTone = ofsTone.copy(alpha = 0.55f)
    val verdictBg = MaterialTheme.colorScheme.surfaceVariant
    val verdictFg = MaterialTheme.colorScheme.onSurface

    InvestorToolCard(
        title = "Fresh Issue vs OFS Split",
        modifier = modifier.testTag("fresh_ofs_visual_card"),
        trailing = {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(verdictBg)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
                Text(
                    text = breakdown.verdictLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = verdictFg,
                )
            }
        },
    ) {
        // Proportional monochrome visual split bar
        val freshWeight = (breakdown.freshPercent / 100.0).toFloat().coerceIn(0f, 1f)
        val ofsWeight = (1f - freshWeight).coerceIn(0f, 1f)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            if (freshWeight > 0.005f) {
                Box(
                    modifier = Modifier
                        .weight(freshWeight)
                        .fillMaxHeight()
                        .background(freshTone),
                )
            }
            if (ofsWeight > 0.005f) {
                Box(
                    modifier = Modifier
                        .weight(ofsWeight)
                        .fillMaxHeight()
                        .background(ofsBarTone),
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(freshTone),
                    )
                    Text(
                        text = "Fresh Issue",
                        style = MaterialTheme.typography.labelMedium,
                        color = marketColors.mutedText,
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${formatCrores(breakdown.freshCr)} (${String.format(Locale.US, "%.0f%%", breakdown.freshPercent)})",
                    style = MonoNumericStyle.copy(
                        fontSize = MaterialTheme.typography.titleSmall.fontSize,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = freshTone,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(ofsBarTone),
                    )
                    Text(
                        text = "Offer for Sale (OFS)",
                        style = MaterialTheme.typography.labelMedium,
                        color = marketColors.mutedText,
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${formatCrores(breakdown.ofsCr)} (${String.format(Locale.US, "%.0f%%", breakdown.ofsPercent)})",
                    style = MonoNumericStyle.copy(
                        fontSize = MaterialTheme.typography.titleSmall.fontSize,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = if (breakdown.ofsCr > 0.0) ofsTone else marketColors.mutedText,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = breakdown.verdictDetail,
            style = MaterialTheme.typography.bodySmall,
            color = marketColors.mutedText,
        )
    }
}

@Composable
fun AllotmentProbabilityCard(
    ipo: IpoEntity,
    modifier: Modifier = Modifier,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    var selectedPans by remember(ipo.id) { mutableIntStateOf(1) }
    val result = remember(
        ipo.id,
        ipo.priceHigh,
        ipo.lotSize,
        ipo.issueSizeCr,
        ipo.boardType,
        ipo.retailSubX,
        ipo.sNiiSubX,
        ipo.bNiiSubX,
        ipo.totalSubX,
        ipo.liveApplicationCounts,
        ipo.dailySubscriptions,
        selectedPans,
    ) {
        AllotmentProbabilityCalculator.calculate(ipo, selectedPans)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        InvestorToolCard(
            title = "Allotment Probability & Multi-PAN Estimator",
            modifier = Modifier.testTag("allotment_odds_card"),
        trailing = {
            Icon(
                imageVector = Icons.Outlined.PieChart,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        },
    ) {
        Text(
            text = "How many Family PAN accounts will you apply from? (1 min bid per PAN across Retail, sHNI & bHNI)",
            style = MaterialTheme.typography.bodySmall,
            color = marketColors.mutedText,
        )
        Spacer(modifier = Modifier.height(8.dp))

        LazyRow(
            modifier = Modifier.testTag("odds_pan_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items((1..5).toList()) { pan ->
                val selected = selectedPans == pan
                FilterChip(
                    selected = selected,
                    onClick = { selectedPans = pan },
                    modifier = Modifier.testTag("odds_pan_chip_$pan"),
                    label = {
                        Text(
                            text = if (pan == 1) "1 PAN" else "$pan PANs",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = marketColors.border,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        result.rows.forEachIndexed { idx, row ->
            val hasData = row.hasSubscriptionData
            val pctColor = when {
                !hasData -> marketColors.mutedText
                row.probabilityPercent >= 50.0 -> marketColors.bullish
                row.probabilityPercent >= 15.0 -> MaterialTheme.colorScheme.primary
                else -> marketColors.smeBadge
            }
            val badgeBg = if (hasData) {
                pctColor.copy(alpha = 0.16f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
            val capitalText = if (row.capitalRequired > 0) {
                formatRupees(row.capitalRequired)
            } else {
                "TBA"
            }
            val targetFill = if (hasData) {
                (row.probabilityPercent / 100.0).toFloat().coerceIn(0.02f, 1f)
            } else {
                0f
            }
            val animatedFill by animateFloatAsState(
                targetValue = targetFill,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "odds_fill_${row.id}",
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("odds_row_${row.id}")
                    .padding(vertical = 6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = row.categoryLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${row.subtitle} • Capital: $capitalText",
                            style = MaterialTheme.typography.labelSmall,
                            color = marketColors.mutedText,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = badgeBg,
                        modifier = Modifier.testTag("odds_pct_${row.id}"),
                    ) {
                        Text(
                            text = if (hasData) {
                                AllotmentProbabilityCalculator.formatOddsPct(row.probabilityPercent)
                            } else {
                                "Pending"
                            },
                            style = MonoNumericStyle.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = pctColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    if (animatedFill > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedFill)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(99.dp))
                                .background(pctColor),
                        )
                    }
                }
            }
            if (idx < result.rows.lastIndex) {
                HorizontalDivider(color = glass.hairline, thickness = 0.6.dp)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Insights,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(16.dp),
                )
                Text(
                    text = result.bestStrategyHeadline,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("odds_strategy_text"),
                )
            }
        }
    }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Estimate only. Not a prediction of allotment.",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Normal,
            color = marketColors.mutedText,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .testTag("allotment_probability_estimate_caption"),
        )
    }
}

@Composable
fun SmartIpoAlertsCard(
    ipo: IpoEntity,
    isDay3ReminderEnabled: Boolean,
    onToggleDay3Reminder: (Boolean) -> Unit,
    onCompareIpo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val isListed = IpoDateUtils.isCloseDatePassed(
        closeDate = ipo.closeDate,
        status = ipo.status,
        listingDate = ipo.listingDate,
    )

    InvestorToolCard(
        title = "Smart Reminders & Tools",
        modifier = modifier.testTag("smart_ipo_alerts_card"),
        trailing = {
            Icon(
                imageVector = Icons.Outlined.AccessAlarm,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        },
    ) {
        if (!isListed) {
            // Day-3 2:00 PM QIB Closing Reminder
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Day-3 Closing Alert (2:00 PM QIB Check)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Reminds you on ${ipo.closeDate} at 2 PM IST with live QIB & Total demand before UPI cutoff.",
                        style = MaterialTheme.typography.bodySmall,
                        color = marketColors.mutedText,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = isDay3ReminderEnabled,
                    onCheckedChange = onToggleDay3Reminder,
                    modifier = Modifier.testTag("day3_reminder_switch"),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = glass.hairline, thickness = 0.7.dp)
            Spacer(modifier = Modifier.height(12.dp))
        }

        // Action Row: One-Tap Add to Phone Calendar + Compare with Another IPO
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilledTonalButton(
                onClick = {
                    val targetDate = if (!isListed) ipo.closeDate else ipo.listingDate
                    val eventTitle = if (!isListed) {
                        "${ipo.companyName} IPO Closes (2 PM QIB Check)"
                    } else {
                        "${ipo.companyName} IPO Listing Day"
                    }
                    val desc = "${ipo.boardType.displayLabel} IPO • Band ₹${ipo.priceLow}–₹${ipo.priceHigh} • Lot ${ipo.lotSize} • Allotment ${ipo.allotmentDate} • Listing ${ipo.listingDate}"
                    launchAddIpoEventToCalendar(
                        context = context,
                        title = eventTitle,
                        dateText = targetDate,
                        description = desc,
                        hourOfDay = if (!isListed) 14 else 10,
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("detail_add_to_calendar_btn"),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.EventAvailable,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Add to Calendar",
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            OutlinedButton(
                onClick = onCompareIpo,
                modifier = Modifier
                    .weight(1f)
                    .testTag("detail_compare_ipo_btn"),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Balance,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Compare IPOs",
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun OfficialListingSummaryStrip(
    ipo: IpoEntity,
    modifier: Modifier = Modifier,
) {
    val isListed = IpoDateUtils.isListingDateArrived(
        listingDate = ipo.listingDate,
        closeDate = ipo.closeDate,
        status = ipo.status,
    )
    if (!isListed || ipo.priceHigh <= 0) return

    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val actualListing = ipo.listingPrice?.takeIf { it > 0.0 }
    val actualListingText = actualListing?.let {
        if (it % 1.0 == 0.0) "₹${it.toInt()}" else "₹${String.format(Locale.US, "%.2f", it)}"
    } ?: "TBA"
    val accent = when {
        actualListing == null -> MaterialTheme.colorScheme.primary
        actualListing >= ipo.priceHigh.toDouble() -> marketColors.bullish
        else -> marketColors.bearish
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = glass.cardFill,
        border = glassBorderStroke(glass = glass, width = 1.dp, accentTint = accent),
        modifier = modifier
            .fillMaxWidth()
            .testTag("official_listing_summary_strip"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(17.dp),
                    )
                    Text(
                        text = "Exchange Listing Summary",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = ipo.listingDate,
                    style = MonoNumericStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                    color = marketColors.mutedText,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Issue Price",
                        style = MaterialTheme.typography.labelSmall,
                        color = marketColors.mutedText,
                    )
                    Text(
                        text = "₹${ipo.priceHigh}",
                        style = MonoNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End,
                ) {
                    Text(
                        text = "Actual Listing Price",
                        style = MaterialTheme.typography.labelSmall,
                        color = marketColors.mutedText,
                    )
                    Text(
                        text = actualListingText,
                        style = MonoNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                        color = accent,
                    )
                }
            }
        }
    }
}

@Composable
private fun InvestorToolCard(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val glass = LocalGlassStyle.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = glass.cardFill,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = glassBorderStroke(glass = glass, width = 1.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (trailing != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    trailing()
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

