package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.EconomicEventItem
import com.example.data.model.isSafeHttpsUrl
import com.example.ui.components.GlassCircleIconButton
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.theme.rememberEventsColors
import com.example.ui.viewmodel.EventsTodayUiState

private enum class TodayEventsFilter(val tag: String) {
    ALL("all"),
    STOCKS("stocks"),
    MACRO("macro"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventsTodayScreen(
    uiState: EventsTodayUiState,
    onRefresh: () -> Unit,
    onOpenFullStockEvents: () -> Unit,
    onOpenFullEconomicCalendar: () -> Unit,
    onOpenMenu: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val eventsColors = rememberEventsColors()
    val context = LocalContext.current

    var selectedSegment by rememberSaveable { mutableStateOf(TodayEventsFilter.ALL) }
    var activeEconomicDetail by remember { mutableStateOf<EconomicEventItem?>(null) }

    val compactDateChip = remember(uiState.todayIst) {
        "${uiState.todayIst.formatShort()} · IST"
    }
    val stockCount = uiState.todayStockEvents.size
    val macroCount = uiState.todayEconomicEvents.size
    val showStocks = selectedSegment == TodayEventsFilter.ALL || selectedSegment == TodayEventsFilter.STOCKS
    val showMacro = selectedSegment == TodayEventsFilter.ALL || selectedSegment == TodayEventsFilter.MACRO

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("events_today_screen"),
        containerColor = eventsColors.screenBg,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .weight(1f),
            ) {
                // Compact header row: Menu toggle on left, Title + unclipped IST date/counts, Refresh on right
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 6.dp)
                        .testTag("events_today_header"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    GlassCircleIconButton(
                        onClick = onOpenMenu,
                        icon = Icons.Rounded.Menu,
                        contentDescription = "Open navigation menu",
                        modifier = Modifier.testTag("events_menu_drawer_button"),
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = "Today's Events",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.3).sp,
                                fontSize = 19.sp,
                            ),
                            color = eventsColors.primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = eventsColors.accentBlueBg,
                                border = BorderStroke(0.7.dp, eventsColors.accentBlueBorder),
                                modifier = Modifier.testTag("events_today_date_chip"),
                            ) {
                                Text(
                                    text = compactDateChip,
                                    style = MonoNumericStyle.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = eventsColors.accentBlueFg,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                            Text(
                                text = "$stockCount Stocks · $macroCount Macro",
                                style = MonoNumericStyle.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = eventsColors.mutedText,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("events_today_summary_counts"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    if (uiState.isRefreshing) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("events_today_refresh_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = eventsColors.accentBlueFg,
                            )
                        }
                    } else {
                        GlassCircleIconButton(
                            onClick = onRefresh,
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "Refresh Today's Events",
                            modifier = Modifier.testTag("events_today_refresh_button"),
                        )
                    }
                }

                // Slim segmented jump bar: [ All Today | Stocks (N) | Macro (M) ]
                TodaySegmentedJumpBar(
                    selected = selectedSegment,
                    stockCount = stockCount,
                    macroCount = macroCount,
                    onSelect = { selectedSegment = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                )

                Spacer(modifier = Modifier.height(6.dp))

                if (uiState.isLoading && !uiState.hasStockData && !uiState.hasEconomicData) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("events_today_loading"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(color = eventsColors.accentBlueFg)
                            Text(
                                text = "Loading today's events…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = eventsColors.mutedText,
                            )
                        }
                    }
                } else {
                    PullToRefreshBox(
                        isRefreshing = uiState.isRefreshing,
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("events_today_list"),
                            contentPadding = PaddingValues(
                                start = 14.dp,
                                end = 14.dp,
                                top = 4.dp,
                                bottom = 22.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (uiState.errorMessage != null) {
                                item(key = "today_error_banner") {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = eventsColors.negativeBg,
                                        border = BorderStroke(1.dp, eventsColors.negativeBorder),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("events_today_error_banner"),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = uiState.errorMessage,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = eventsColors.negativeText,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            TextButton(
                                                onClick = onRefresh,
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("events_today_banner_retry"),
                                            ) {
                                                Text("Retry", color = eventsColors.negativeText)
                                            }
                                        }
                                    }
                                }
                            }

                            // Section 1: India Stock Market Events Today
                            if (showStocks) {
                                item(key = "section_stock_header") {
                                    EventsTodaySectionHeader(
                                        title = "India Stock Market Events Today",
                                        count = stockCount,
                                        testTag = "events_today_stock_header",
                                    )
                                }

                                if (uiState.todayStockEvents.isEmpty()) {
                                    item(key = "section_stock_empty") {
                                        EventsTodayEmptyCard(
                                            message = "No corporate stock events scheduled today.",
                                            testTag = "events_today_stock_empty",
                                        )
                                    }
                                } else {
                                    items(
                                        items = uiState.todayStockEvents,
                                        key = { event -> "today_stock_${event.stableKey}" },
                                    ) { event ->
                                        CompactStockEventCard(
                                            event = event,
                                            onClick = {
                                                if (isSafeHttpsUrl(event.url)) {
                                                    openStockEventUrl(context, event.url)
                                                }
                                            },
                                        )
                                    }
                                }

                                item(key = "section_stock_cta") {
                                    FullCalendarPillButton(
                                        label = "See Full Stock Events",
                                        onClick = onOpenFullStockEvents,
                                        testTag = "see_full_stock_events_button",
                                    )
                                }
                            }

                            if (showStocks && showMacro) {
                                item(key = "sections_spacer") {
                                    // 10.dp LazyColumn gap + 8.dp Spacer = 18.dp between sections
                                    Spacer(modifier = Modifier.height(8.dp))
                                }
                            }

                            // Section 2: Economic Calendar Today
                            if (showMacro) {
                                item(key = "section_econ_header") {
                                    EventsTodaySectionHeader(
                                        title = "Economic Calendar Today",
                                        count = macroCount,
                                        testTag = "events_today_econ_header",
                                    )
                                }

                                if (uiState.todayEconomicEvents.isEmpty()) {
                                    item(key = "section_econ_empty") {
                                        EventsTodayEmptyCard(
                                            message = "No macro economic releases scheduled today.",
                                            testTag = "events_today_econ_empty",
                                        )
                                    }
                                } else {
                                    items(
                                        items = uiState.todayEconomicEvents,
                                        key = { event -> "today_econ_${event.stableKey}" },
                                    ) { event ->
                                        CompactEconomicEventCard(
                                            event = event,
                                            onClick = { activeEconomicDetail = event },
                                        )
                                    }
                                }

                                item(key = "section_econ_cta") {
                                    FullCalendarPillButton(
                                        label = "See Full Economic Calendar",
                                        onClick = onOpenFullEconomicCalendar,
                                        testTag = "see_full_economic_calendar_button",
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    activeEconomicDetail?.let { detailEvent ->
        EconomicEventDetailSheet(
            event = detailEvent,
            onDismiss = { activeEconomicDetail = null },
        )
    }
}

@Composable
private fun TodaySegmentedJumpBar(
    selected: TodayEventsFilter,
    stockCount: Int,
    macroCount: Int,
    onSelect: (TodayEventsFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val items = listOf(
        TodayEventsFilter.ALL to "All Today",
        TodayEventsFilter.STOCKS to "Stocks ($stockCount)",
        TodayEventsFilter.MACRO to "Macro ($macroCount)",
    )

    val trackColor = if (glass.isGlass) {
        glass.pillFill
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    }
    val activeFill = when {
        glass.isGlass && glass.isDark -> glass.elevatedFill
        glass.isGlass -> Color(0xE8FFFFFF)
        else -> MaterialTheme.colorScheme.surface
    }

    Surface(
        shape = RoundedCornerShape(99.dp),
        color = trackColor,
        border = BorderStroke(1.dp, marketColors.border),
        modifier = modifier.testTag("events_today_segmented_bar"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { (filter, label) ->
                val isSelected = selected == filter
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = if (isSelected) activeFill else Color.Transparent,
                    border = if (isSelected) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                    } else {
                        null
                    },
                    shadowElevation = if (isSelected) 2.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(40.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .clickable { onSelect(filter) }
                        .testTag("events_segment_${filter.tag}"),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 12.5.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                marketColors.mutedText
                            },
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EventsTodaySectionHeader(
    title: String,
    count: Int,
    testTag: String,
) {
    val eventsColors = rememberEventsColors()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 0.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.5.sp,
            ),
            color = eventsColors.primaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Surface(
            shape = RoundedCornerShape(99.dp),
            color = eventsColors.pillBg,
            border = BorderStroke(0.8.dp, eventsColors.cardBorder),
        ) {
            Text(
                text = "$count today",
                style = MonoNumericStyle.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = eventsColors.mutedText,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp),
            )
        }
    }
}

@Composable
private fun EventsTodayEmptyCard(
    message: String,
    testTag: String,
) {
    val eventsColors = rememberEventsColors()

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = eventsColors.cardBg,
        border = BorderStroke(1.dp, eventsColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.EventNote,
                contentDescription = null,
                tint = eventsColors.mutedText,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = eventsColors.mutedText,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun FullCalendarPillButton(
    label: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val eventsColors = rememberEventsColors()

    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(99.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = eventsColors.actionBtnBg,
            contentColor = eventsColors.actionBtnText,
        ),
        border = BorderStroke(1.dp, eventsColors.actionBtnBorder),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag(testTag),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
            ),
            color = eventsColors.actionBtnText,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            tint = eventsColors.actionBtnText,
            modifier = Modifier.size(15.dp),
        )
    }
}
