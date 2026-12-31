package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.theme.eventsImpactBadgeColors
import com.example.ui.theme.rememberEventsColors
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
    val eventsColors = rememberEventsColors()
    val canRequestAds by ConsentManager.canRequestAds.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("economic_calendar_screen"),
        containerColor = eventsColors.screenBg,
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
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                color = eventsColors.primaryText,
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
                                    color = eventsColors.mutedText,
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
                                    color = eventsColors.mutedText,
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
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = eventsColors.cardBg,
                                border = BorderStroke(1.dp, eventsColors.cardBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CloudOff,
                                        contentDescription = null,
                                        tint = eventsColors.mutedText,
                                        modifier = Modifier.size(40.dp),
                                    )
                                    Text(
                                        text = "Couldn't load Economic Calendar",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = eventsColors.primaryText,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        text = uiState.errorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = eventsColors.mutedText,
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
    val eventsColors = rememberEventsColors()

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
                start = 14.dp,
                end = 14.dp,
                top = 4.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (uiState.errorMessage != null) {
                item(key = "econ_offline_banner") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = eventsColors.negativeBg,
                        border = BorderStroke(1.dp, eventsColors.negativeBorder),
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
                                color = eventsColors.negativeText,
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
                                Text("Retry", color = eventsColors.negativeText)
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
                    placeholder = {
                        Text(
                            text = "Search event, country, sector...",
                            color = eventsColors.mutedText,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = eventsColors.mutedText,
                        )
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
                                    tint = eventsColors.mutedText,
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = eventsColors.cardBg,
                        unfocusedContainerColor = eventsColors.cardBg,
                        focusedBorderColor = eventsColors.accentBlueFg.copy(alpha = 0.7f),
                        unfocusedBorderColor = eventsColors.cardBorder,
                        focusedTextColor = eventsColors.primaryText,
                        unfocusedTextColor = eventsColors.primaryText,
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
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = uiState.todayAndUpcomingOnly,
                            borderColor = eventsColors.cardBorder,
                            selectedBorderColor = eventsColors.accentBlueBorder,
                        ),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = eventsColors.pillBg,
                            labelColor = eventsColors.mutedText,
                            selectedContainerColor = eventsColors.accentBlueBg,
                            selectedLabelColor = eventsColors.accentBlueFg,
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
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = eventsColors.cardBorder,
                                selectedBorderColor = if (isHigh) {
                                    eventsColors.negativeBorder
                                } else {
                                    eventsColors.accentBlueBorder
                                },
                            ),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = eventsColors.pillBg,
                                labelColor = eventsColors.mutedText,
                                selectedContainerColor = if (isHigh) {
                                    eventsColors.negativeBg
                                } else {
                                    eventsColors.accentBlueBg
                                },
                                selectedLabelColor = if (isHigh) {
                                    eventsColors.negativeText
                                } else {
                                    eventsColors.accentBlueFg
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
                                    color = eventsColors.negativeText,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Reset filters",
                                    tint = eventsColors.negativeText,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = false,
                                borderColor = eventsColors.negativeBorder,
                            ),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = eventsColors.negativeBg,
                            ),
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
                    color = eventsColors.mutedText,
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
    val eventsColors = rememberEventsColors()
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
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.1.sp,
            ),
            color = eventsColors.primaryText,
        )
        if (group.relativeBadge != null) {
            val isToday = group.relativeBadge == "Today"
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = if (isToday) eventsColors.accentBlueBg else eventsColors.positiveBg,
                border = BorderStroke(
                    width = 0.8.dp,
                    color = if (isToday) eventsColors.accentBlueBorder else eventsColors.positiveBorder,
                ),
            ) {
                Text(
                    text = group.relativeBadge,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = if (isToday) eventsColors.accentBlueFg else eventsColors.positiveText,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = "${group.events.size}",
            style = MonoNumericStyle.copy(fontSize = 11.sp),
            color = eventsColors.mutedText,
        )
    }
}

/**
 * Full Economic Event card with complete note, Actual/Expected/Previous row, and all impacted sectors.
 */
@Composable
internal fun EconomicEventCard(
    event: EconomicEventItem,
    modifier: Modifier = Modifier,
) {
    val eventsColors = rememberEventsColors()
    val impactPalette = eventsImpactBadgeColors(impact = event.impactLevel, palette = eventsColors)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = eventsColors.cardBg,
        border = BorderStroke(1.dp, eventsColors.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("economic_event_card_${event.stableKey}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = eventsColors.pillBg,
                    border = BorderStroke(0.6.dp, eventsColors.pillBorder),
                ) {
                    Text(
                        text = event.displayTimeIst,
                        style = MonoNumericStyle.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = eventsColors.primaryText,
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
                    color = eventsColors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = impactPalette.bg,
                    border = BorderStroke(0.6.dp, impactPalette.border),
                ) {
                    Text(
                        text = event.impactLevel.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.4.sp,
                        ),
                        color = impactPalette.fg,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = if (event.period.isNotBlank()) {
                        "${event.title.trim()} (${event.period.trim()})"
                    } else {
                        event.title.trim()
                    },
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = eventsColors.primaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (event.note.isNotBlank()) {
                    Text(
                        text = event.note.trim(),
                        style = MaterialTheme.typography.bodySmall,
                        color = eventsColors.mutedText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (event.hasValues) {
                HorizontalDivider(color = eventsColors.divider, thickness = 0.7.dp)
                val actualColor = when (event.better) {
                    true -> eventsColors.positiveText
                    false -> eventsColors.negativeText
                    null -> eventsColors.primaryText
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EconomicMetricColumn(
                        label = "Actual",
                        value = event.actual.trim().ifBlank { "—" },
                        valueColor = if (event.actual.isBlank()) eventsColors.mutedText else actualColor,
                        labelColor = eventsColors.mutedText,
                        modifier = Modifier.weight(1f),
                        alignStart = true,
                    )
                    EconomicMetricColumn(
                        label = "Expected",
                        value = event.expected.trim().ifBlank { "—" },
                        valueColor = if (event.expected.isBlank()) eventsColors.mutedText else eventsColors.primaryText,
                        labelColor = eventsColors.mutedText,
                        modifier = Modifier.weight(1f),
                    )
                    EconomicMetricColumn(
                        label = "Previous",
                        value = event.previous.trim().ifBlank { "—" },
                        valueColor = eventsColors.mutedText,
                        labelColor = eventsColors.mutedText,
                        modifier = Modifier.weight(1f),
                        alignEnd = true,
                    )
                }
            }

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
                                .background(eventsColors.pillBg)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = sector,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = eventsColors.mutedText,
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

/**
 * Strict 2–3 line compact Economic Event card for Today's Events mobile layout.
 * Hides the verbose note paragraph; tapping opens [EconomicEventDetailSheet].
 */
@Composable
internal fun CompactEconomicEventCard(
    event: EconomicEventItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val eventsColors = rememberEventsColors()
    val impactPalette = eventsImpactBadgeColors(impact = event.impactLevel, palette = eventsColors)
    val shortTime = remember(event.displayTimeIst) {
        event.displayTimeIst
            .replace(Regex("\\s+IST$", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { "All Day" }
    }
    val compactImpactLabel = when (event.impactLevel) {
        EconomicImpact.HIGH -> "HIGH"
        EconomicImpact.MEDIUM -> "MED"
        EconomicImpact.LOW -> "LOW"
    }
    val metricsText = remember(event.actual, event.expected, event.previous) {
        buildList {
            event.actual.trim().takeIf { it.isNotEmpty() }?.let { add("Act: $it") }
            event.expected.trim().takeIf { it.isNotEmpty() }?.let { add("Exp: $it") }
            event.previous.trim().takeIf { it.isNotEmpty() }?.let { add("Prev: $it") }
        }.joinToString(" · ")
    }
    val sectors = remember(event.impacted) {
        event.impacted.map { it.trim() }.filter { it.isNotEmpty() }
    }
    val visibleSectors = sectors.take(2)
    val overflowCount = (sectors.size - 2).coerceAtLeast(0)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = eventsColors.cardBg,
        border = BorderStroke(1.dp, eventsColors.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("compact_economic_event_card_${event.stableKey}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            // Line 1: Time · Flag + Country | HIGH / MED / LOW pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "$shortTime · ${event.flagEmoji} ${event.displayCountryName}",
                    style = MonoNumericStyle.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = eventsColors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = impactPalette.bg,
                    border = BorderStroke(0.5.dp, impactPalette.border),
                ) {
                    Text(
                        text = compactImpactLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.4.sp,
                        ),
                        color = impactPalette.fg,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp),
                    )
                }
            }

            // Line 2: Event title
            Text(
                text = event.title.trim(),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                ),
                color = eventsColors.primaryText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            // Line 3: Compact footer row with non-empty metrics + max 2 sector pills + +N overflow
            if (metricsText.isNotEmpty() || sectors.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (metricsText.isNotEmpty()) {
                        val metricsColor = when {
                            event.actual.isNotBlank() && event.better == true -> eventsColors.positiveText
                            event.actual.isNotBlank() && event.better == false -> eventsColors.negativeText
                            else -> eventsColors.mutedText
                        }
                        Text(
                            text = metricsText,
                            style = MonoNumericStyle.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = metricsColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        visibleSectors.forEach { sector ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(eventsColors.pillBg)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = sector,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = eventsColors.mutedText,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                        if (overflowCount > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(eventsColors.accentBlueBg)
                                    .padding(horizontal = 5.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = "+$overflowCount",
                                    style = MonoNumericStyle.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = eventsColors.accentBlueFg,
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
}

/**
 * Full-detail ModalBottomSheet shown when tapping a compact Economic event card in Today's Events.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun EconomicEventDetailSheet(
    event: EconomicEventItem,
    onDismiss: () -> Unit,
) {
    val eventsColors = rememberEventsColors()
    val impactPalette = eventsImpactBadgeColors(impact = event.impactLevel, palette = eventsColors)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = eventsColors.sheetBg,
        contentColor = eventsColors.primaryText,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = Modifier.testTag("economic_event_detail_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = eventsColors.pillBg,
                    border = BorderStroke(0.6.dp, eventsColors.pillBorder),
                ) {
                    Text(
                        text = event.displayTimeIst,
                        style = MonoNumericStyle.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = eventsColors.primaryText,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Text(
                    text = "${event.flagEmoji} ${event.displayCountryName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = eventsColors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = impactPalette.bg,
                    border = BorderStroke(0.6.dp, impactPalette.border),
                ) {
                    Text(
                        text = event.impactLevel.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = impactPalette.fg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = event.title.trim(),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = eventsColors.primaryText,
                )
                if (event.period.isNotBlank()) {
                    Text(
                        text = "Period: ${event.period.trim()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = eventsColors.accentBlueFg,
                    )
                }
            }

            if (event.hasValues) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = eventsColors.pillBg,
                    border = BorderStroke(1.dp, eventsColors.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val actualColor = when (event.better) {
                        true -> eventsColors.positiveText
                        false -> eventsColors.negativeText
                        null -> eventsColors.primaryText
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        EconomicMetricColumn(
                            label = "Actual",
                            value = event.actual.trim().ifBlank { "—" },
                            valueColor = if (event.actual.isBlank()) eventsColors.mutedText else actualColor,
                            labelColor = eventsColors.mutedText,
                            modifier = Modifier.weight(1f),
                            alignStart = true,
                        )
                        EconomicMetricColumn(
                            label = "Expected",
                            value = event.expected.trim().ifBlank { "—" },
                            valueColor = if (event.expected.isBlank()) eventsColors.mutedText else eventsColors.primaryText,
                            labelColor = eventsColors.mutedText,
                            modifier = Modifier.weight(1f),
                        )
                        EconomicMetricColumn(
                            label = "Previous",
                            value = event.previous.trim().ifBlank { "—" },
                            valueColor = eventsColors.mutedText,
                            labelColor = eventsColors.mutedText,
                            modifier = Modifier.weight(1f),
                            alignEnd = true,
                        )
                    }
                }
            }

            if (event.note.isNotBlank()) {
                Text(
                    text = event.note.trim(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = eventsColors.mutedText,
                )
            }

            val sectors = event.impacted.map { it.trim() }.filter { it.isNotEmpty() }
            if (sectors.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Impacted Sectors",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = eventsColors.primaryText,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        sectors.forEach { sector ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(eventsColors.pillBg)
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = sector,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = eventsColors.primaryText,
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
private fun EconomicMetricColumn(
    label: String,
    value: String,
    valueColor: Color,
    labelColor: Color,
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
            color = labelColor,
            maxLines = 1,
        )
        Text(
            text = value,
            style = MonoNumericStyle.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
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
    val eventsColors = rememberEventsColors()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = eventsColors.cardBg,
        border = BorderStroke(1.dp, eventsColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .testTag("economic_calendar_empty_state"),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.EventBusy,
                contentDescription = null,
                tint = eventsColors.mutedText,
                modifier = Modifier.size(38.dp),
            )
            Text(
                text = if (hasActiveFilters) {
                    "No economic events match your filters"
                } else {
                    "No upcoming economic releases found"
                },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = eventsColors.primaryText,
                textAlign = TextAlign.Center,
            )
            Text(
                text = if (todayAndUpcomingOnly) {
                    "Try viewing all dates including recent releases or clearing your filters."
                } else {
                    "Try clearing your search or switching back to All impact levels."
                },
                style = MaterialTheme.typography.bodySmall,
                color = eventsColors.mutedText,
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
                        border = BorderStroke(1.dp, eventsColors.actionBtnBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("economic_empty_reset_filters"),
                    ) {
                        Text("Reset Filters", color = eventsColors.actionBtnText, maxLines = 1)
                    }
                }
            }
        }
    }
}
