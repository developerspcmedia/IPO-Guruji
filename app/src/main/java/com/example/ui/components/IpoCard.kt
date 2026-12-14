package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import com.example.data.model.BoardType
import com.example.data.model.IpoDateUtils
import com.example.data.model.IpoEntity
import com.example.data.model.IpoStatus
import com.example.ui.theme.InterSans
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMarketColors
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@Composable
fun IpoCard(
    ipo: IpoEntity,
    onClick: () -> Unit,
    onShareClick: () -> Unit,
    modifier: Modifier = Modifier,
    isListedTab: Boolean = false,
    isBookmarked: Boolean = false,
    onToggleBookmark: (() -> Unit)? = null,
    onCompareClick: (() -> Unit)? = null,
    compactMode: Boolean = false,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val isListed = isListedTab || IpoDateUtils.isListingDateArrived(
        listingDate = ipo.listingDate,
        closeDate = ipo.closeDate,
        status = ipo.status,
    )
    val isAllotmentPhase = !isListed && IpoDateUtils.isInAllotmentPhase(
        closeDate = ipo.closeDate,
        listingDate = ipo.listingDate,
        status = ipo.status,
    )
    val isBiddingOpen = !isListed && !isAllotmentPhase && IpoDateUtils.isBiddingOpenToday(
        openDate = ipo.openDate,
        closeDate = ipo.closeDate,
        listingDate = ipo.listingDate,
        status = ipo.status,
    )
    val isClosedPreListing = !isListed && (isAllotmentPhase || (!isBiddingOpen && ipo.status == IpoStatus.CLOSED))
    val isLiveNow = !isListed && !isClosedPreListing && (isBiddingOpen || ipo.status == IpoStatus.LIVE)
    val highlightOpenPhaseDates = isIpoDateHighlightActive(
        ipo = ipo,
        isListedTab = isListedTab,
    )

    val startDateDisplay = formatSingleCardDate(ipo.openDate)
    val closeDateDisplay = formatSingleCardDate(ipo.closeDate)
    val allotmentDateDisplay = formatSingleCardDate(ipo.allotmentDate)
    val listingDateDisplay = formatSingleCardDate(ipo.listingDate)
    val priceBandDisplay = formatOfficialPriceBand(ipo.priceLow, ipo.priceHigh)
    val lotSizeDisplay = if (ipo.lotSize > 0) "${ipo.lotSize} Shares" else "TBA"
    val subscriptionLabel = if (ipo.totalSubX > 0.0) formatSubX(ipo.totalSubX) else "Awaiting data"
    val issueSizeLabel = if (ipo.issueSizeCr > 0.0) formatCrores(ipo.issueSizeCr) else "TBA"
    val issuePriceDisplay = if (ipo.priceHigh > 0) formatRupees(ipo.priceHigh) else "Price band TBA"
    val actualListingDisplay = ipo.listingPrice?.takeIf { it > 0.0 }?.let { formatOfficialRupees(it) } ?: "TBA"

    val primaryMetricLabel: String
    val primaryMetricValue: String
    val primaryMetricTint: Color
    val secondaryMetricLabel: String
    val secondaryMetricValue: String

    when {
        isListed -> {
            primaryMetricLabel = "Issue Price"
            primaryMetricValue = issuePriceDisplay
            primaryMetricTint = MaterialTheme.colorScheme.onSurface
            secondaryMetricLabel = "Listing Price"
            secondaryMetricValue = actualListingDisplay
        }
        isClosedPreListing -> {
            primaryMetricLabel = "Allotment Date"
            primaryMetricValue = allotmentDateDisplay
            primaryMetricTint = MaterialTheme.colorScheme.onSurface
            secondaryMetricLabel = "Listing Date"
            secondaryMetricValue = listingDateDisplay
        }
        isLiveNow -> {
            primaryMetricLabel = "Total Subscription"
            primaryMetricValue = subscriptionLabel
            primaryMetricTint = if (ipo.totalSubX >= 1.0) marketColors.bullish else MaterialTheme.colorScheme.onSurface
            secondaryMetricLabel = "Close Date"
            secondaryMetricValue = closeDateDisplay
        }
        else -> {
            primaryMetricLabel = "Price Band"
            primaryMetricValue = priceBandDisplay
            primaryMetricTint = MaterialTheme.colorScheme.onSurface
            secondaryMetricLabel = "Lot Size"
            secondaryMetricValue = lotSizeDisplay
        }
    }

    val urgencyBadgeLabel = remember(ipo.closeDate, isBiddingOpen) {
        if (isBiddingOpen) computeClosingUrgencyLabel(ipo.closeDate) else null
    }
    val neutralSubtleSurface = MaterialTheme.colorScheme.surfaceVariant.copy(
        alpha = if (glass.isDark) 0.42f else 0.55f,
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ipo_card_${ipo.id}")
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = glass.cardFill,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = glassBorderStroke(
            glass = glass,
            width = 1.dp,
            accentTint = null,
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (glass.isDark || glass.isGlass) 0.dp else 1.dp,
        ),
    ) {
        if (compactMode) {
            CompactIpoCardBody(
                ipo = ipo,
                startDateLabel = startDateDisplay,
                closeDateLabel = closeDateDisplay,
                highlightOpenPhaseDates = highlightOpenPhaseDates,
                primaryMetricLabel = primaryMetricLabel,
                primaryMetricValue = primaryMetricValue,
                primaryMetricTint = primaryMetricTint,
                urgencyBadgeLabel = urgencyBadgeLabel,
                isBookmarked = isBookmarked,
                onToggleBookmark = onToggleBookmark,
            )
            return@Card
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
            ) {
                // Row 1: Logo + Company Name + Board/Status on Left, Quiet Monochrome Actions on Right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CompanyLogo(
                            logoUrl = ipo.logoUrl,
                            companyName = ipo.companyName,
                            shortCode = ipo.shortCode,
                            boardType = ipo.boardType,
                            width = 50.dp,
                            height = 38.dp,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = ipo.companyName,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = InterSans,
                                    fontSize = 16.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.15).sp,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                StatusPill(
                                    status = ipo.status,
                                    isAllotmentPhase = isAllotmentPhase,
                                    isBiddingOpen = isBiddingOpen,
                                )
                                BoardPill(boardType = ipo.boardType, exchange = ipo.exchange)
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (onToggleBookmark != null) {
                            Surface(
                                onClick = onToggleBookmark,
                                shape = CircleShape,
                                color = if (isBookmarked) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    neutralSubtleSurface
                                },
                                border = BorderStroke(0.8.dp, marketColors.border),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("bookmark_btn_${ipo.id}"),
                            ) {
                                Box(
                                    modifier = Modifier.padding(7.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                                        contentDescription = if (isBookmarked) {
                                            "Remove ${ipo.companyName} from saved watchlist"
                                        } else {
                                            "Save ${ipo.companyName} to watchlist"
                                        },
                                        tint = if (isBookmarked) {
                                            MaterialTheme.colorScheme.surface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                        Surface(
                            onClick = onShareClick,
                            shape = CircleShape,
                            color = neutralSubtleSurface,
                            border = BorderStroke(0.8.dp, marketColors.border),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("share_btn_${ipo.id}"),
                        ) {
                            Box(
                                modifier = Modifier.padding(7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = "Share ${ipo.companyName} IPO",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Row 2: Start Date & Close Date (Green/Red ONLY for Open-phase IPOs; simple neutral/whitish for Allotment, Closed & Upcoming)
                val neutralDateDotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                val neutralDateLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
                val neutralDateValueColor = MaterialTheme.colorScheme.onSurface
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DateHighlightBox(
                        label = "Start Date",
                        dateValue = startDateDisplay,
                        accentColor = if (highlightOpenPhaseDates) marketColors.bullish else neutralDateDotColor,
                        containerColor = if (highlightOpenPhaseDates) marketColors.bullishContainer else neutralSubtleSurface,
                        labelColor = if (highlightOpenPhaseDates) marketColors.bullish else neutralDateLabelColor,
                        valueColor = if (highlightOpenPhaseDates) marketColors.bullish else neutralDateValueColor,
                        borderColor = if (highlightOpenPhaseDates) {
                            marketColors.bullish.copy(alpha = 0.34f)
                        } else {
                            marketColors.border
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("start_date_box_${ipo.id}"),
                    )
                    DateHighlightBox(
                        label = urgencyBadgeLabel ?: "Close Date",
                        dateValue = closeDateDisplay,
                        accentColor = if (highlightOpenPhaseDates) marketColors.bearish else neutralDateDotColor,
                        containerColor = if (highlightOpenPhaseDates) marketColors.bearishContainer else neutralSubtleSurface,
                        labelColor = if (highlightOpenPhaseDates) marketColors.bearish else neutralDateLabelColor,
                        valueColor = if (highlightOpenPhaseDates) marketColors.bearish else neutralDateValueColor,
                        borderColor = if (highlightOpenPhaseDates) {
                            marketColors.bearish.copy(alpha = 0.34f)
                        } else {
                            marketColors.border
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("close_date_box_${ipo.id}"),
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Row 3: Official Phase-Specific Metrics (Price Band/Lot, Total Sub/Close, Allotment/Listing, Issue/Listing Price)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = neutralSubtleSurface,
                    border = BorderStroke(0.8.dp, marketColors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1.15f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = primaryMetricLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = InterSans,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = marketColors.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = primaryMetricValue,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = InterSans,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = primaryMetricTint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("card_primary_metric_${ipo.id}"),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .padding(horizontal = 10.dp)
                                .width(1.dp)
                                .height(28.dp)
                                .background(marketColors.border),
                        )

                        Row(
                            modifier = Modifier.weight(1.25f),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            NeutralMetricCell(
                                label = secondaryMetricLabel,
                                value = secondaryMetricValue,
                                valueColor = MaterialTheme.colorScheme.onSurface,
                                horizontalAlignment = Alignment.Start,
                                modifier = Modifier.testTag("card_secondary_metric_${ipo.id}"),
                            )
                            NeutralMetricCell(
                                label = "Issue Size",
                                value = issueSizeLabel,
                                horizontalAlignment = Alignment.End,
                            )
                        }
                    }
                }

                if (isListed && ipo.priceHigh > 0 && ipo.listingPrice != null && ipo.listingPrice > 0.0) {
                    val listingDeltaTint = if (ipo.listingPrice >= ipo.priceHigh.toDouble()) {
                        marketColors.bullish
                    } else {
                        marketColors.bearish
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(neutralSubtleSurface)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .testTag("listed_price_strip_${ipo.id}"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Issue ₹${ipo.priceHigh} → Listed $actualListingDisplay",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = InterSans,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = listingDeltaTint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 0.6.dp, color = glass.hairline)

            // Calm Monochrome Card Footer Strip: Official Summary + Compare + View Details
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant.copy(
                            alpha = if (glass.isDark) 0.30f else 0.42f,
                        ),
                    )
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val footerTitle: String
                val footerValue: String
                when {
                    isListed -> {
                        footerTitle = "Listed On"
                        footerValue = listingDateDisplay
                    }
                    isClosedPreListing -> {
                        footerTitle = "Price Band"
                        footerValue = priceBandDisplay
                    }
                    isLiveNow -> {
                        footerTitle = "Price Band • Lot"
                        footerValue = if (ipo.lotSize > 0) "$priceBandDisplay • ${ipo.lotSize} sh" else priceBandDisplay
                    }
                    else -> {
                        footerTitle = "Min Investment"
                        footerValue = if (ipo.minInvestment > 0) formatRupees(ipo.minInvestment) else "TBA"
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                        .testTag("card_official_footer_${ipo.id}"),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        text = footerTitle,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = InterSans,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = marketColors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = footerValue,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = InterSans,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (onCompareClick != null) {
                        Surface(
                            onClick = onCompareClick,
                            shape = RoundedCornerShape(99.dp),
                            color = glass.cardFill,
                            border = BorderStroke(0.9.dp, marketColors.border),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("compare_btn_${ipo.id}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Balance,
                                    contentDescription = "Compare ${ipo.companyName} IPO",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = "Compare",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = InterSans,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    val isActionHighlight = isBiddingOpen || ipo.status == IpoStatus.LIVE || ipo.status == IpoStatus.PRE_APPLY
                    Surface(
                        onClick = onClick,
                        shape = RoundedCornerShape(99.dp),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("card_cta_${ipo.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = if (isActionHighlight) "View IPO" else "Details",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = InterSans,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = MaterialTheme.colorScheme.surface,
                                maxLines = 1,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DateHighlightBox(
    label: String,
    dateValue: String,
    accentColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier,
    labelColor: Color = accentColor,
    valueColor: Color = accentColor,
    borderColor: Color = accentColor.copy(alpha = 0.34f),
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accentColor),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = InterSans,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp,
                    ),
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = dateValue,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = InterSans,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Returns true ONLY when the IPO is in the active Open bidding phase (neither Listed, nor
 * Allotment/Closed pre-listing, nor scheduled to open in the future). Used so Start/Close dates
 * show Green/Red exclusively for currently Open IPOs and neutral whitish styling otherwise.
 */
internal fun isIpoDateHighlightActive(
    ipo: IpoEntity,
    isListedTab: Boolean = false,
    referenceTimeMs: Long = System.currentTimeMillis(),
): Boolean {
    val isListed = isListedTab || IpoDateUtils.isListingDateArrived(
        listingDate = ipo.listingDate,
        closeDate = ipo.closeDate,
        status = ipo.status,
        referenceTimeMs = referenceTimeMs,
    )
    if (isListed) return false
    val isAllotmentPhase = IpoDateUtils.isInAllotmentPhase(
        closeDate = ipo.closeDate,
        listingDate = ipo.listingDate,
        status = ipo.status,
        referenceTimeMs = referenceTimeMs,
    )
    if (isAllotmentPhase) return false
    val isBiddingOpen = IpoDateUtils.isBiddingOpenToday(
        openDate = ipo.openDate,
        closeDate = ipo.closeDate,
        listingDate = ipo.listingDate,
        status = ipo.status,
        referenceTimeMs = referenceTimeMs,
    )
    if (isBiddingOpen) return true
    if (ipo.status != IpoStatus.LIVE) return false
    val openMs = IpoDateUtils.parseFlexibleDateMs(ipo.openDate, referenceTimeMs)
    val today = IpoDateUtils.startOfDayMs(referenceTimeMs)
    return openMs == null || openMs <= today
}

@Composable
private fun NeutralMetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
) {
    val marketColors = LocalMarketColors.current
    Column(
        modifier = modifier,
        horizontalAlignment = horizontalAlignment,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = InterSans,
                fontWeight = FontWeight.Medium,
            ),
            color = marketColors.mutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = InterSans,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun formatSingleCardDate(rawDate: String): String {
    val trimmed = rawDate.trim()
    if (trimmed.isBlank() ||
        trimmed.equals("TBA", ignoreCase = true) ||
        trimmed.equals("Check RHP", ignoreCase = true)
    ) {
        return "TBA"
    }
    return trimmed
}

internal fun computeClosingUrgencyLabel(
    closeDate: String,
    nowMs: Long = System.currentTimeMillis(),
): String? {
    val closeMs = IpoDateUtils.parseFlexibleDateMs(closeDate) ?: return null
    val todayStart = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply {
        timeInMillis = nowMs
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val dayDiff = ((closeMs - todayStart) / 86_400_000L).toInt()
    return when (dayDiff) {
        0 -> "Closes Today"
        1 -> "Closes Tomorrow"
        else -> null
    }
}

private fun formatOfficialPriceBand(priceLow: Int, priceHigh: Int): String = when {
    priceHigh <= 0 -> "Price band TBA"
    priceLow <= 0 || priceLow == priceHigh -> "₹$priceHigh"
    else -> "₹$priceLow–₹$priceHigh"
}

private fun formatOfficialRupees(amount: Double): String {
    return if (amount % 1.0 == 0.0) {
        "₹${amount.toInt()}"
    } else {
        "₹${String.format(Locale.US, "%.2f", amount)}"
    }
}

@Composable
private fun CompactIpoCardBody(
    ipo: IpoEntity,
    startDateLabel: String,
    closeDateLabel: String,
    highlightOpenPhaseDates: Boolean,
    primaryMetricLabel: String,
    primaryMetricValue: String,
    primaryMetricTint: Color,
    urgencyBadgeLabel: String?,
    isBookmarked: Boolean,
    onToggleBookmark: (() -> Unit)?,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val neutralSubtleSurface = MaterialTheme.colorScheme.surfaceVariant.copy(
        alpha = if (glass.isDark) 0.42f else 0.55f,
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 11.dp)
            .testTag("compact_ipo_card_${ipo.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CompanyLogo(
            logoUrl = ipo.logoUrl,
            companyName = ipo.companyName,
            shortCode = ipo.shortCode,
            boardType = ipo.boardType,
            width = 46.dp,
            height = 36.dp,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = ipo.companyName,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = InterSans,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                BoardPill(boardType = ipo.boardType, exchange = ipo.exchange)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (highlightOpenPhaseDates) marketColors.bullishContainer else neutralSubtleSurface,
                    border = BorderStroke(
                        0.7.dp,
                        if (highlightOpenPhaseDates) marketColors.bullish.copy(alpha = 0.35f) else marketColors.border,
                    ),
                ) {
                    Text(
                        text = startDateLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = InterSans,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = if (highlightOpenPhaseDates) marketColors.bullish else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (highlightOpenPhaseDates) marketColors.bearishContainer else neutralSubtleSurface,
                    border = BorderStroke(
                        0.7.dp,
                        if (highlightOpenPhaseDates) marketColors.bearish.copy(alpha = 0.35f) else marketColors.border,
                    ),
                ) {
                    Text(
                        text = closeDateLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = InterSans,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = if (highlightOpenPhaseDates) marketColors.bearish else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            if (urgencyBadgeLabel != null) {
                Text(
                    text = urgencyBadgeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = InterSans,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = marketColors.bearish,
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = primaryMetricLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = InterSans,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = marketColors.mutedText,
                maxLines = 1,
            )
            Text(
                text = primaryMetricValue,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = InterSans,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = primaryMetricTint,
                maxLines = 1,
            )
            if (onToggleBookmark != null) {
                Surface(
                    onClick = onToggleBookmark,
                    shape = CircleShape,
                    color = if (isBookmarked) MaterialTheme.colorScheme.onSurface else glass.pillFill,
                    modifier = Modifier.testTag("bookmark_btn_${ipo.id}"),
                ) {
                    Box(modifier = Modifier.padding(4.dp)) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = "Toggle bookmark",
                            tint = if (isBookmarked) MaterialTheme.colorScheme.surface else marketColors.mutedText,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

private val COMPANY_MONOGRAM_STOP_WORDS = setOf(
    "ltd", "limited", "pvt", "private", "llp", "inc", "corp", "corporation",
    "company", "co", "india", "ipo", "sme", "the", "and", "of",
)

private val COMPANY_MONOGRAM_GRADIENTS: List<List<Color>> = listOf(
    listOf(Color(0xFF1D4ED8), Color(0xFF3B82F6)), // Cobalt Blue
    listOf(Color(0xFF0F766E), Color(0xFF14B8A6)), // Emerald Teal
    listOf(Color(0xFF4338CA), Color(0xFF6366F1)), // Royal Indigo
    listOf(Color(0xFFB45309), Color(0xFFF59E0B)), // Amber Copper
    listOf(Color(0xFFBE123C), Color(0xFFF43F5E)), // Crimson Berry
    listOf(Color(0xFF0369A1), Color(0xFF0EA5E9)), // Ocean Cyan
    listOf(Color(0xFF6D28D9), Color(0xFF8B5CF6)), // Violet Plum
    listOf(Color(0xFF15803D), Color(0xFF22C55E)), // Forest Green
    listOf(Color(0xFFC2410C), Color(0xFFFB923C)), // Burnt Terracotta
    listOf(Color(0xFF0E7490), Color(0xFF06B6D4)), // Deep Lagoon
    listOf(Color(0xFF7E22CE), Color(0xFFA855F7)), // Amethyst
    listOf(Color(0xFF334155), Color(0xFF64748B)), // Slate Steel
)

internal fun buildCompanyMonogramInitials(companyName: String, shortCode: String): String {
    val words = companyName
        .replace("&", " ")
        .split(Regex("[^A-Za-z0-9]+"))
        .map { it.trim() }
        .filter { it.isNotEmpty() && it.lowercase(Locale.US) !in COMPANY_MONOGRAM_STOP_WORDS }

    return when {
        words.size >= 2 -> "${words[0].first()}${words[1].first()}".uppercase(Locale.US)
        words.size == 1 -> words[0].take(2).uppercase(Locale.US)
        else -> shortCode.replace(Regex("[^A-Za-z0-9]"), "").take(2).uppercase(Locale.US).ifBlank { "IP" }
    }
}

@Composable
fun CompanyMonogram(
    shortCode: String,
    boardType: BoardType,
    modifier: Modifier = Modifier,
    companyName: String = "",
) {
    val seed = remember(companyName, shortCode, boardType) {
        val base = companyName.trim().ifBlank { shortCode.trim() }.lowercase(Locale.US)
        if (base.isBlank()) boardType.name else base
    }
    val gradient = remember(seed) {
        val idx = (seed.hashCode() and Int.MAX_VALUE) % COMPANY_MONOGRAM_GRADIENTS.size
        Brush.linearGradient(colors = COMPANY_MONOGRAM_GRADIENTS[idx])
    }
    val initials = remember(companyName, shortCode) {
        buildCompanyMonogramInitials(companyName = companyName, shortCode = shortCode)
    }

    Box(
        modifier = modifier
            .size(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(gradient),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            style = MaterialTheme.typography.titleSmall.copy(
                letterSpacing = 0.5.sp,
            ),
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun StatusPill(
    status: IpoStatus,
    isAllotmentPhase: Boolean = false,
    isBiddingOpen: Boolean = false,
) {
    val marketColors = LocalMarketColors.current
    if (isAllotmentPhase) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(99.dp))
                .background(marketColors.smeContainer)
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Text(
                text = "ALLOTMENT",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = InterSans,
                    fontWeight = FontWeight.Bold,
                ),
                color = marketColors.smeBadge,
            )
        }
        return
    }
    val effectiveStatus = if (isBiddingOpen) IpoStatus.LIVE else status
    when (effectiveStatus) {
        IpoStatus.LIVE -> {
            val infiniteTransition = rememberInfiniteTransition(label = "live_pulse")
            val pulseAlpha by infiniteTransition.animateFloat(
                initialValue = 1f,
                targetValue = 0.25f,
                animationSpec = infiniteRepeatable(
                    animation = tween(900),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "pulse_alpha",
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(marketColors.bullishContainer)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(5.5.dp)
                        .alpha(pulseAlpha)
                        .clip(CircleShape)
                        .background(marketColors.bullish),
                )
                Text(
                    text = "OPEN",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = InterSans,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = marketColors.bullish,
                )
            }
        }

        IpoStatus.PRE_APPLY -> {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "PRE-APPLY",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = InterSans,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        IpoStatus.UPCOMING -> {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "UPCOMING",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = InterSans,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        IpoStatus.CLOSED -> {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "CLOSED",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = InterSans,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun BoardPill(boardType: BoardType, exchange: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            text = exchange,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = InterSans,
                fontWeight = FontWeight.Medium,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
