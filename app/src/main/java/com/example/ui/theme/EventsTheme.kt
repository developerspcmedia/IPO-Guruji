package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.example.data.model.EconomicImpact
import com.example.data.model.StockEventType

@Immutable
data class EventsSurfaceColors(
    val isDark: Boolean,
    val isGlass: Boolean,
    val screenBg: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val primaryText: Color,
    val mutedText: Color,
    val actionBtnBg: Color,
    val actionBtnBorder: Color,
    val actionBtnText: Color,
    val pillBg: Color,
    val pillBorder: Color,
    val bottomBarBg: Color,
    val bottomBarDivider: Color,
    val divider: Color,
    val logoBg: Color,
    val logoBorder: Color,
    val accentBlueBg: Color,
    val accentBlueFg: Color,
    val accentBlueBorder: Color,
    val positiveText: Color,
    val positiveBg: Color,
    val positiveBorder: Color,
    val negativeText: Color,
    val negativeBg: Color,
    val negativeBorder: Color,
    val warningText: Color,
    val warningBg: Color,
    val warningBorder: Color,
    val mutedBadgeBg: Color,
    val mutedBadgeFg: Color,
    val mutedBadgeBorder: Color,
    val segmentedTrackBg: Color,
    val segmentedActiveBg: Color,
    val segmentedActiveFg: Color,
    val sheetBg: Color,
)

@Immutable
data class EventsBadgeColors(
    val bg: Color,
    val fg: Color,
    val border: Color,
)

/**
 * Directly binds Events, Stock Events, and Economic Calendar screens to the app's unified
 * Dark (#121212/#1C1C1F neutral charcoal), Light (#F6F8FC/#FFFFFF), and iOS Glass
 * (translucent frosted backdrop + aurora) theme tokens used by HOME / USA / ALLOTMENT / NEWS.
 */
@Composable
fun rememberEventsColors(): EventsSurfaceColors {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current
    val scheme = MaterialTheme.colorScheme

    return remember(glass, marketColors, scheme) {
        EventsSurfaceColors(
            isDark = glass.isDark,
            isGlass = glass.isGlass,
            screenBg = Color.Transparent,
            cardBg = glass.cardFill,
            cardBorder = marketColors.border,
            primaryText = scheme.onSurface,
            mutedText = marketColors.mutedText,
            actionBtnBg = glass.cardFill,
            actionBtnBorder = marketColors.border,
            actionBtnText = scheme.onSurface,
            pillBg = glass.pillFill,
            pillBorder = marketColors.border,
            bottomBarBg = glass.dockFill,
            bottomBarDivider = if (glass.isGlass) {
                glass.specularBorderTop.copy(alpha = 0.9f)
            } else {
                glass.hairline
            },
            divider = glass.hairline,
            logoBg = glass.pillFill,
            logoBorder = marketColors.border,
            accentBlueBg = scheme.primaryContainer,
            accentBlueFg = scheme.primary,
            accentBlueBorder = scheme.primary.copy(alpha = if (glass.isDark) 0.35f else 0.28f),
            positiveText = marketColors.bullish,
            positiveBg = marketColors.bullishContainer,
            positiveBorder = marketColors.bullish.copy(alpha = if (glass.isDark) 0.35f else 0.28f),
            negativeText = marketColors.bearish,
            negativeBg = marketColors.bearishContainer,
            negativeBorder = marketColors.bearish.copy(alpha = if (glass.isDark) 0.35f else 0.28f),
            warningText = marketColors.smeBadge,
            warningBg = marketColors.smeContainer,
            warningBorder = marketColors.smeBadge.copy(alpha = if (glass.isDark) 0.35f else 0.28f),
            mutedBadgeBg = glass.pillFill,
            mutedBadgeFg = marketColors.mutedText,
            mutedBadgeBorder = marketColors.border,
            segmentedTrackBg = glass.cardFill,
            segmentedActiveBg = when {
                glass.isDark -> glass.elevatedFill
                glass.isGlass -> Color(0xCCFFFFFF)
                else -> scheme.primaryContainer
            },
            segmentedActiveFg = when {
                glass.isDark || glass.isGlass -> scheme.onSurface
                else -> scheme.primary
            },
            sheetBg = glass.sheetFill,
        )
    }
}

fun eventsImpactBadgeColors(
    impact: EconomicImpact,
    palette: EventsSurfaceColors,
): EventsBadgeColors = when (impact) {
    EconomicImpact.HIGH -> EventsBadgeColors(
        bg = palette.negativeBg,
        fg = palette.negativeText,
        border = palette.negativeBorder,
    )

    EconomicImpact.MEDIUM -> EventsBadgeColors(
        bg = palette.warningBg,
        fg = palette.warningText,
        border = palette.warningBorder,
    )

    EconomicImpact.LOW -> EventsBadgeColors(
        bg = palette.mutedBadgeBg,
        fg = palette.mutedBadgeFg,
        border = palette.mutedBadgeBorder,
    )
}

fun eventsStockTypeBadgeColors(
    type: StockEventType,
    isDark: Boolean,
): EventsBadgeColors = when (type) {
    StockEventType.DIVIDEND -> if (isDark) {
        EventsBadgeColors(
            bg = Color(0xFF0EA5E9).copy(alpha = 0.16f),
            fg = Color(0xFF7DD3FC),
            border = Color(0xFF38BDF8).copy(alpha = 0.32f),
        )
    } else {
        EventsBadgeColors(
            bg = Color(0x200284C7),
            fg = Color(0xFF0369A1),
            border = Color(0x450284C7),
        )
    }

    StockEventType.SPLIT -> if (isDark) {
        EventsBadgeColors(
            bg = Color(0xFFA855F7).copy(alpha = 0.16f),
            fg = Color(0xFFD8B4FE),
            border = Color(0xFFC084FC).copy(alpha = 0.32f),
        )
    } else {
        EventsBadgeColors(
            bg = Color(0x207E22CE),
            fg = Color(0xFF7E22CE),
            border = Color(0x457E22CE),
        )
    }

    StockEventType.BONUS -> if (isDark) {
        EventsBadgeColors(
            bg = Color(0xFF22C55E).copy(alpha = 0.16f),
            fg = Color(0xFF4ADE80),
            border = Color(0xFF4ADE80).copy(alpha = 0.32f),
        )
    } else {
        EventsBadgeColors(
            bg = Color(0x1F15803D),
            fg = Color(0xFF15803D),
            border = Color(0x4015803D),
        )
    }

    StockEventType.RIGHTS -> if (isDark) {
        EventsBadgeColors(
            bg = Color(0xFFF97316).copy(alpha = 0.16f),
            fg = Color(0xFFFDBA74),
            border = Color(0xFFFB923C).copy(alpha = 0.32f),
        )
    } else {
        EventsBadgeColors(
            bg = Color(0x20C2410C),
            fg = Color(0xFFC2410C),
            border = Color(0x45C2410C),
        )
    }

    StockEventType.RESULTS -> if (isDark) {
        EventsBadgeColors(
            bg = Color(0xFFF59E0B).copy(alpha = 0.16f),
            fg = Color(0xFFFBBF24),
            border = Color(0xFFFBBF24).copy(alpha = 0.32f),
        )
    } else {
        EventsBadgeColors(
            bg = Color(0x22B45309),
            fg = Color(0xFFB45309),
            border = Color(0x45B45309),
        )
    }

    StockEventType.AGM -> if (isDark) {
        EventsBadgeColors(
            bg = Color(0xFFA1A1AA).copy(alpha = 0.18f),
            fg = Color(0xFFE4E4E7),
            border = Color(0xFFA1A1AA).copy(alpha = 0.32f),
        )
    } else {
        EventsBadgeColors(
            bg = Color(0x1F4F46E5),
            fg = Color(0xFF3730A3),
            border = Color(0x404F46E5),
        )
    }
}
