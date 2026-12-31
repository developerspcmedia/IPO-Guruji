package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.isSafeHttpsUrl
import com.example.ui.components.GlassCircleIconButton
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.viewmodel.EventsTodayUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventsTodayScreen(
    uiState: EventsTodayUiState,
    onRefresh: () -> Unit,
    onOpenFullStockEvents: () -> Unit,
    onOpenFullEconomicCalendar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val marketColors = LocalMarketColors.current
    val context = LocalContext.current

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("events_today_screen"),
        containerColor = Color.Transparent,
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
                // Header: "Today's Events" + IST date chip + Refresh button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("events_today_header"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Today's Events",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.3).sp,
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.testTag("events_today_date_chip"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarMonth,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = uiState.todayDateChip,
                                    style = MonoNumericStyle.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }

                    if (uiState.isRefreshing) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("events_today_refresh_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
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
                            CircularProgressIndicator()
                            Text(
                                text = "Loading today's events…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = marketColors.mutedText,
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
                                start = 16.dp,
                                end = 16.dp,
                                top = 2.dp,
                                bottom = 24.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (uiState.errorMessage != null) {
                                item(key = "today_error_banner") {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = marketColors.bearishContainer,
                                        border = BorderStroke(0.7.dp, marketColors.bearish.copy(alpha = 0.4f)),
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
                                                color = marketColors.bearish,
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
                                                Text("Retry", color = marketColors.bearish)
                                            }
                                        }
                                    }
                                }
                            }

                            // Section 1: India Stock Market Events Today
                            item(key = "section_stock_header") {
                                EventsTodaySectionHeader(
                                    title = "India Stock Market Events Today",
                                    count = uiState.todayStockEvents.size,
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
                                    StockEventRowCard(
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
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }

                            item(key = "sections_spacer") {
                                Spacer(modifier = Modifier.height(10.dp))
                            }

                            // Section 2: Economic Calendar Today
                            item(key = "section_econ_header") {
                                EventsTodaySectionHeader(
                                    title = "Economic Calendar Today",
                                    count = uiState.todayEconomicEvents.size,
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
                                    EconomicEventCard(event = event)
                                }
                            }

                            item(key = "section_econ_cta") {
                                FullCalendarPillButton(
                                    label = "See Full Economic Calendar",
                                    onClick = onOpenFullEconomicCalendar,
                                    testTag = "see_full_economic_calendar_button",
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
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
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Surface(
            shape = RoundedCornerShape(99.dp),
            color = glass.pillFill,
            border = BorderStroke(0.6.dp, marketColors.border),
        ) {
            Text(
                text = "$count today",
                style = MonoNumericStyle.copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = marketColors.mutedText,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun EventsTodayEmptyCard(
    message: String,
    testTag: String,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = glass.cardFill,
        border = BorderStroke(0.7.dp, marketColors.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.EventNote,
                contentDescription = null,
                tint = marketColors.mutedText,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = marketColors.mutedText,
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
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current

    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(99.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = glass.cardFill,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(0.9.dp, marketColors.border),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag(testTag),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
        )
    }
}
