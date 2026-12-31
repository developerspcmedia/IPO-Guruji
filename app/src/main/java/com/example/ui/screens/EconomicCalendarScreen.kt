package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ads.AdBannerSlot
import com.example.ads.BannerAdPlacement
import com.example.ads.ConsentManager
import com.example.data.model.EconomicEventItem
import com.example.data.model.EconomicImpact
import com.example.ui.components.GlassCircleIconButton
import com.example.ui.components.glassPanel
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.viewmodel.EconomicCalendarFilter
import com.example.ui.viewmodel.EconomicCalendarUiState
import com.example.ui.viewmodel.EconomicDateGroup

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EconomicCalendarScreen(
    uiState: EconomicCalendarUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectFilter: (EconomicCalendarFilter) -> Unit,
    onToggleDateMode: () -> Unit,
    onShowAllDates: () -> Unit,
    onResetFilters: () -> Unit,
    onAdImpression: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val canRequestAds by ConsentManager.canRequestAds.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("economic_calendar_screen"),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                        .testTag("economic_calendar_top_bar"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassCircleIconButton(
                            onClick = onBack,
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            modifier = Modifier.testTag("economic_calendar_back_button"),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Economic Calendar",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (uiState.syncedAtLabel.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = uiState.syncedAtLabel,
                                    style = MonoNumericStyle.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = marketColors.mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("economic_calendar_synced_at"),
                                )
                            }
                        }
                    }

                    if (uiState.isRefreshing) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("economic_calendar_refresh_button"),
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
                            contentDescription = "Refresh Economic Calendar",
                            modifier = Modifier.testTag("economic_calendar_refresh_button"),
                        )
                    }
                }

                when {
                    uiState.isLoading && uiState.response == null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("economic_calendar_loading"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = "Loading economic calendar…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = marketColors.mutedText,
                                )
                            }
                        }
                    }

                    uiState.response == null && uiState.errorMessage != null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp)
                                .testTag("economic_calendar_error"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .glassPanel(
                                        glass = glass,
                                        shape = RoundedCornerShape(18.dp),
                                        fillColor = glass.cardFill,
                                    )
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CloudOff,
                                    contentDescription = null,
                                    tint = marketColors.mutedText,
                                    modifier = Modifier.size(40.dp),
                                )
                                Text(
                                    text = "Couldn't load Economic Calendar",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = uiState.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = marketColors.mutedText,
                                    textAlign = TextAlign.Center,
                                )
                                Button(
                                    onClick = onRefresh,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("economic_calendar_retry_button"),
                                ) {
                                    Text("Retry")
                                }
                            }
                        }
                    }

                    else -> {
                        EconomicCalendarContentBody(
                            uiState = uiState,
                            canRequestAds = canRequestAds,
                            onRefresh = onRefresh,
                            onSearchQueryChange = onSearchQueryChange,
                            onSelectFilter = onSelectFilter,
                            onToggleDateMode = onToggleDateMode,
                            onShowAllDates = onShowAllDates,
                            onResetFilters = onResetFilters,
                            onAdImpression = onAdImpression,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EconomicCalendarContentBody(
    uiState: EconomicCalendarUiState,
    canRequestAds: Boolean,
    onRefresh: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectFilter: (EconomicCalendarFilter) -> Unit,
    onToggleDateMode: () -> Unit,
    onShowAllDates: () -> Unit,
    onResetFilters: () -> Unit,
    onAdImpression: () -> Unit,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("economic_calendar_list"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (uiState.errorMessage != null) {
                item(key = "econ_offline_banner") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = marketColors.bearishContainer,
                        border = BorderStroke(0.7.dp, marketColors.bearish.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("economic_calendar_offline_banner"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Showing cached calendar • Offline or unreachable",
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
                                    .testTag("economic_calendar_banner_retry"),
                            ) {
                                Text("Retry", color = marketColors.bearish)
                            }
                        }
                    }
                }
            }

            item(key = "econ_search_bar") {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    placeholder = { Text("Search event, country, sector...") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Outlined.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = glass.cardFill,
                        unfocusedContainerColor = glass.cardFill,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("economic_calendar_search_input"),
                )
            }

            item(key = "econ_filter_chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("economic_calendar_filter_chips"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = uiState.todayAndUpcomingOnly,
                        onClick = onToggleDateMode,
                        label = {
                            Text(
                                text = if (uiState.todayAndUpcomingOnly) "Today & Upcoming" else "All Dates",
                                maxLines = 1,
                                softWrap = false,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = glass.pillFill,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("economic_chip_date_window"),
                    )

                    EconomicCalendarFilter.entries.forEach { filter ->
                        val count = uiState.filterCounts[filter] ?: 0
                        val selected = uiState.selectedFilter == filter
                        val isHigh = filter == EconomicCalendarFilter.HIGH_IMPACT
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectFilter(filter) },
                            label = {
                                Text(
                                    text = "${filter.label} ($count)",
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = glass.pillFill,
                                selectedContainerColor = if (isHigh) {
                                    marketColors.bearishContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                selectedLabelColor = if (isHigh) {
                                    marketColors.bearish
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("economic_chip_${filter.testTagSuffix}"),
                        )
                    }

                    if (uiState.hasActiveFilters) {
                        FilterChip(
                            selected = false,
                            onClick = onResetFilters,
                            label = {
                                Text(
                                    text = "Reset",
                                    maxLines = 1,
                                    color = marketColors.bearish,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Reset filters",
                                    tint = marketColors.bearish,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("economic_chip_reset"),
                        )
                    }
                }
            }

            if (uiState.groupedEvents.isEmpty()) {
                item(key = "econ_empty_state") {
                    EconomicCalendarEmptyCard(
                        todayAndUpcomingOnly = uiState.todayAndUpcomingOnly,
                        hasActiveFilters = uiState.hasActiveFilters,
                        onShowAllDates = onShowAllDates,
                        onResetFilters = onResetFilters,
                    )
                }
            } else {
                uiState.groupedEvents.forEachIndexed { groupIndex, group ->
                    item(key = "econ_header_${group.isoDate}") {
                        EconomicDayHeader(
                            group = group,
                            modifier = Modifier.padding(top = if (groupIndex == 0) 4.dp else 10.dp),
                        )
                    }

                    items(
                        items = group.events,
                        key = { event -> "econ_${group.isoDate}_${event.stableKey}" },
                    ) { event ->
                        EconomicEventCard(event = event)
                    }

                    val showInlineAd = canRequestAds &&
                        groupIndex < uiState.groupedEvents.lastIndex &&
                        (groupIndex == 1 || (groupIndex > 1 && (groupIndex - 1) % 4 == 0))
                    if (showInlineAd) {
                        item(key = "econ_ad_after_$groupIndex") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp)
                                    .testTag("economic_calendar_inline_ad_$groupIndex"),
                            ) {
                                AdBannerSlot(
                                    placement = BannerAdPlacement.SECONDARY,
                                    onAdImpression = onAdImpression,
                                    slotTag = "economic_calendar_banner_ad_$groupIndex",
                                    containerTag = "economic_calendar_banner_container_$groupIndex",
                                )
                            }
                        }
                    }
                }
            }

            item(key = "econ_bottom_disclaimer") {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Macro release schedules and consensus figures are provided in IST for informational purposes only.",
                    style = MaterialTheme.typography.labelSmall,
                    color = marketColors.mutedText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                )
                Spacer(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars))
            }
        }
    }
}

@Composable
private fun EconomicDayHeader(
    group: EconomicDateGroup,
    modifier: Modifier = Modifier,
) {
    val marketColors = LocalMarketColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .testTag("economic_day_header_${group.isoDate}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = group.dayHeader,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.1.sp,
            ),
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (group.relativeBadge != null) {
            val isToday = group.relativeBadge == "Today"
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = if (isToday) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    marketColors.bullishContainer
                },
                border = BorderStroke(
                    width = 0.6.dp,
                    color = if (isToday) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    } else {
                        marketColors.bullish.copy(alpha = 0.35f)
                    },
                ),
            ) {
                Text(
                    text = group.relativeBadge,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = if (isToday) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        marketColors.bullish
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = "${group.events.size}",
            style = MonoNumericStyle.copy(fontSize = 11.sp),
            color = marketColors.mutedText,
        )
    }
}

@Composable
internal fun EconomicEventCard(
    event: EconomicEventItem,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current
    val impactPalette = impactBadgeColors(impact = event.impactLevel, isDark = glass.isDark)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = glass.cardFill,
        border = BorderStroke(0.75.dp, marketColors.border),
        modifier = modifier
            .fillMaxWidth()
            .testTag("economic_event_card_${event.stableKey}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Top metadata row: Time pill | Flag + Country Name | Impact Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = glass.pillFill,
                    border = BorderStroke(0.5.dp, marketColors.border),
                ) {
                    Text(
                        text = event.displayTimeIst,
                        style = MonoNumericStyle.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp),
                    )
                }

                Text(
                    text = "${event.flagEmoji} ${event.displayCountryName}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = marketColors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = impactPalette.bg,
                    border = BorderStroke(0.5.dp, impactPalette.border),
                ) {
                    Text(
                        text = event.impactLevel.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp,
                        ),
                        color = impactPalette.fg,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp),
                    )
                }
            }

            // Bold title (+ optional period tag)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = if (event.period.isNotBlank()) {
                        "${event.title.trim()} (${event.period.trim()})"
                    } else {
                        event.title.trim()
                    },
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (event.note.isNotBlank()) {
                    Text(
                        text = event.note.trim(),
                        style = MaterialTheme.typography.bodySmall,
                        color = marketColors.mutedText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Values row: Actual / Expected / Previous
            if (event.hasValues) {
                HorizontalDivider(color = marketColors.border.copy(alpha = 0.65f), thickness = 0.6.dp)
                val actualColor = when (event.better) {
                    true -> marketColors.bullish
                    false -> marketColors.bearish
                    null -> MaterialTheme.colorScheme.onSurface
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EconomicMetricColumn(
                        label = "Actual",
                        value = event.actual.trim().ifBlank { "—" },
                        valueColor = if (event.actual.isBlank()) marketColors.mutedText else actualColor,
                        modifier = Modifier.weight(1f),
                        alignStart = true,
                    )
                    EconomicMetricColumn(
                        label = "Expected",
                        value = event.expected.trim().ifBlank { "—" },
                        valueColor = if (event.expected.isBlank()) marketColors.mutedText else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        alignStart = false,
                    )
                    EconomicMetricColumn(
                        label = "Previous",
                        value = event.previous.trim().ifBlank { "—" },
                        valueColor = marketColors.mutedText,
                        modifier = Modifier.weight(1f),
                        alignEnd = true,
                    )
                }
            }

            // Impacted sector chips
            val sectors = event.impacted.map { it.trim() }.filter { it.isNotEmpty() }
            if (sectors.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    sectors.forEach { sector ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(glass.pillFill)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = sector,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EconomicMetricColumn(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
    alignStart: Boolean = false,
    alignEnd: Boolean = false,
) {
    val alignment = when {
        alignStart -> Alignment.Start
        alignEnd -> Alignment.End
        else -> Alignment.CenterHorizontally
    }
    Column(
        modifier = modifier,
        horizontalAlignment = alignment,
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = LocalMarketColors.current.mutedText,
            maxLines = 1,
        )
        Text(
            text = value,
            style = MonoNumericStyle.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EconomicCalendarEmptyCard(
    todayAndUpcomingOnly: Boolean,
    hasActiveFilters: Boolean,
    onShowAllDates: () -> Unit,
    onResetFilters: () -> Unit,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .glassPanel(
                glass = glass,
                shape = RoundedCornerShape(18.dp),
                fillColor = glass.cardFill,
            )
            .padding(24.dp)
            .testTag("economic_calendar_empty_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.EventBusy,
            contentDescription = null,
            tint = marketColors.mutedText,
            modifier = Modifier.size(38.dp),
        )
        Text(
            text = if (hasActiveFilters) {
                "No economic events match your filters"
            } else {
                "No upcoming economic releases found"
            },
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = if (todayAndUpcomingOnly) {
                "Try viewing all dates including recent releases or clearing your filters."
            } else {
                "Try clearing your search or switching back to All impact levels."
            },
            style = MaterialTheme.typography.bodySmall,
            color = marketColors.mutedText,
            textAlign = TextAlign.Center,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (todayAndUpcomingOnly) {
                Button(
                    onClick = onShowAllDates,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("economic_empty_show_all_dates"),
                ) {
                    Text("Show All Dates", maxLines = 1)
                }
            }
            if (hasActiveFilters) {
                OutlinedButton(
                    onClick = onResetFilters,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("economic_empty_reset_filters"),
                ) {
                    Text("Reset Filters", maxLines = 1)
                }
            }
        }
    }
}

private data class ImpactBadgePalette(
    val bg: Color,
    val fg: Color,
    val border: Color,
)

private fun impactBadgeColors(
    impact: EconomicImpact,
    isDark: Boolean,
): ImpactBadgePalette = when (impact) {
    EconomicImpact.HIGH -> if (isDark) {
        ImpactBadgePalette(
            bg = Color(0xFFEF4444).copy(alpha = 0.18f),
            fg = Color(0xFFFCA5A5),
            border = Color(0xFFF87171).copy(alpha = 0.35f),
        )
    } else {
        ImpactBadgePalette(
            bg = Color(0xFFFEE2E2),
            fg = Color(0xFFB91C1C),
            border = Color(0xFFFECACA),
        )
    }

    EconomicImpact.MEDIUM -> if (isDark) {
        ImpactBadgePalette(
            bg = Color(0xFFF59E0B).copy(alpha = 0.18f),
            fg = Color(0xFFFCD34D),
            border = Color(0xFFFBBF24).copy(alpha = 0.35f),
        )
    } else {
        ImpactBadgePalette(
            bg = Color(0xFFFEF3C7),
            fg = Color(0xFFB45309),
            border = Color(0xFFFDE68A),
        )
    }

    EconomicImpact.LOW -> if (isDark) {
        ImpactBadgePalette(
            bg = Color(0xFF64748B).copy(alpha = 0.22f),
            fg = Color(0xFFCBD5E1),
            border = Color(0xFF94A3B8).copy(alpha = 0.3f),
        )
    } else {
        ImpactBadgePalette(
            bg = Color(0xFFF1F5F9),
            fg = Color(0xFF475569),
            border = Color(0xFFCBD5E1),
        )
    }
}
