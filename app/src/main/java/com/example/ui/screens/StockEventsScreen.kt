package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.ads.AdBannerSlot
import com.example.ads.BannerAdPlacement
import com.example.ads.ConsentManager
import com.example.data.model.StockEventDateUtils
import com.example.data.model.StockEventItem
import com.example.data.model.StockEventType
import com.example.data.model.isSafeHttpsUrl
import com.example.ui.components.GlassCircleIconButton
import com.example.ui.components.glassPanel
import com.example.ui.components.rememberIpoImageLoader
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.theme.eventsStockTypeBadgeColors
import com.example.ui.theme.rememberEventsColors
import com.example.ui.viewmodel.StockEventDateGroup
import com.example.ui.viewmodel.StockEventsUiState
import com.example.ui.viewmodel.StockEventsViewModel
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockEventsScreen(
    uiState: StockEventsUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onStepWindow: (Int) -> Unit,
    onToggleAllUpcoming: () -> Unit,
    onShowAllUpcoming: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleType: (StockEventType) -> Unit,
    onSelectAllTypes: () -> Unit,
    onResetFilters: () -> Unit,
    onAdImpression: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val eventsColors = rememberEventsColors()
    val canRequestAds by ConsentManager.canRequestAds.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("stock_events_screen"),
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
                // TopAppBar: Back arrow, title, subtle IST synced timestamp, Refresh action
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                        .testTag("stock_events_top_bar"),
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
                            modifier = Modifier.testTag("stock_events_back_button"),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Stock Market Events",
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
                                    modifier = Modifier.testTag("stock_events_synced_at"),
                                )
                            }
                        }
                    }

                    if (uiState.isRefreshing) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("stock_events_refresh_button"),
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
                            contentDescription = "Refresh Stock Events",
                            modifier = Modifier.testTag("stock_events_refresh_button"),
                        )
                    }
                }

                when {
                    uiState.isLoading && uiState.response == null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("stock_events_loading"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = "Loading stock events…",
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
                                .testTag("stock_events_error"),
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
                                    text = "Couldn't load Stock Events",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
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
                                        .testTag("stock_events_retry_button"),
                                ) {
                                    Text("Retry")
                                }
                            }
                        }
                    }

                    else -> {
                        StockEventsContentBody(
                            uiState = uiState,
                            canRequestAds = canRequestAds,
                            onRefresh = onRefresh,
                            onStepWindow = onStepWindow,
                            onToggleAllUpcoming = onToggleAllUpcoming,
                            onShowAllUpcoming = onShowAllUpcoming,
                            onSearchQueryChange = onSearchQueryChange,
                            onToggleType = onToggleType,
                            onSelectAllTypes = onSelectAllTypes,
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
private fun StockEventsContentBody(
    uiState: StockEventsUiState,
    canRequestAds: Boolean,
    onRefresh: () -> Unit,
    onStepWindow: (Int) -> Unit,
    onToggleAllUpcoming: () -> Unit,
    onShowAllUpcoming: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleType: (StockEventType) -> Unit,
    onSelectAllTypes: () -> Unit,
    onResetFilters: () -> Unit,
    onAdImpression: () -> Unit,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val eventsColors = rememberEventsColors()
    val context = LocalContext.current

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("stock_events_list"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (uiState.errorMessage != null) {
                item(key = "offline_retry_banner") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = marketColors.bearishContainer,
                        border = BorderStroke(0.7.dp, marketColors.bearish.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stock_events_offline_banner"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Showing cached events • Offline or unreachable",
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
                                    .testTag("stock_events_banner_retry"),
                            ) {
                                Text("Retry", color = marketColors.bearish)
                            }
                        }
                    }
                }
            }

            // Compact Search Bar
            item(key = "search_bar") {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    placeholder = { Text("Search company, ticker, detail…") },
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
                        focusedContainerColor = eventsColors.cardBg,
                        unfocusedContainerColor = eventsColors.cardBg,
                        focusedBorderColor = eventsColors.accentBlueFg.copy(alpha = 0.7f),
                        unfocusedBorderColor = eventsColors.cardBorder,
                        focusedTextColor = eventsColors.primaryText,
                        unfocusedTextColor = eventsColors.primaryText,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stock_events_search_input"),
                )
            }

            // Date Range Stepper & All Upcoming Toggle
            item(key = "date_controls") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = eventsColors.cardBg,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (!uiState.showAllUpcoming) {
                                eventsColors.accentBlueBorder
                            } else {
                                eventsColors.cardBorder
                            },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stock_events_date_stepper"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            IconButton(
                                onClick = { onStepWindow(-StockEventsViewModel.WINDOW_DAYS) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("stock_events_prev_range"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = "Previous 15 days",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Text(
                                text = uiState.dateRangeLabel,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = if (!uiState.showAllUpcoming) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    marketColors.mutedText
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("stock_events_date_range_label"),
                            )
                            IconButton(
                                onClick = { onStepWindow(StockEventsViewModel.WINDOW_DAYS) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("stock_events_next_range"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Next 15 days",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }

                    FilterChip(
                        selected = uiState.showAllUpcoming,
                        onClick = onToggleAllUpcoming,
                        label = {
                            Text(
                                text = "All Upcoming",
                                style = MaterialTheme.typography.labelMedium,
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
                            .testTag("stock_events_all_upcoming_chip"),
                    )
                }
            }

            // Filter Chips Row with Live Counts
            item(key = "filter_chips_row") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("stock_events_filter_chips"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = uiState.selectedTypes.isEmpty(),
                        onClick = onSelectAllTypes,
                        label = { Text("All", maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = glass.pillFill,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("stock_event_chip_all"),
                    )

                    StockEventType.entries.forEach { type ->
                        val count = uiState.typeCounts[type] ?: 0
                        val palette = eventsStockTypeBadgeColors(type = type, isDark = eventsColors.isDark)
                        FilterChip(
                            selected = type in uiState.selectedTypes,
                            onClick = { onToggleType(type) },
                            label = {
                                Text(
                                    text = "${type.label} ($count)",
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = eventsColors.pillBg,
                                labelColor = eventsColors.mutedText,
                                selectedContainerColor = palette.bg,
                                selectedLabelColor = palette.fg,
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("stock_event_chip_${type.apiKey}"),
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
                                .testTag("stock_event_chip_reset"),
                        )
                    }
                }
            }

            if (uiState.groupedEvents.isEmpty()) {
                item(key = "empty_state") {
                    StockEventsEmptyCard(
                        showAllUpcoming = uiState.showAllUpcoming,
                        hasActiveFilters = uiState.hasActiveFilters,
                        onNextWindow = { onStepWindow(StockEventsViewModel.WINDOW_DAYS) },
                        onShowAllUpcoming = onShowAllUpcoming,
                        onResetFilters = onResetFilters,
                    )
                }
            } else {
                uiState.groupedEvents.forEachIndexed { groupIndex, group ->
                    item(key = "header_${group.isoDate}") {
                        StockEventDayHeader(
                            group = group,
                            modifier = Modifier.padding(top = if (groupIndex == 0) 4.dp else 10.dp),
                        )
                    }

                    items(
                        items = group.events,
                        key = { event -> "evt_${group.isoDate}_${event.stableKey}" },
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

                    // Policy-safe AdMob Banner between date group sections:
                    // after the 2nd date group (index 1) and after every 4th group thereafter.
                    val showInlineAd = canRequestAds &&
                        groupIndex < uiState.groupedEvents.lastIndex &&
                        (groupIndex == 1 || (groupIndex > 1 && (groupIndex - 1) % 4 == 0))
                    if (showInlineAd) {
                        item(key = "events_ad_after_$groupIndex") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp)
                                    .testTag("stock_events_inline_ad_$groupIndex"),
                            ) {
                                AdBannerSlot(
                                    placement = BannerAdPlacement.SECONDARY,
                                    onAdImpression = onAdImpression,
                                    slotTag = "stock_events_banner_ad_$groupIndex",
                                    containerTag = "stock_events_banner_container_$groupIndex",
                                )
                            }
                        }
                    }
                }
            }

            item(key = "bottom_disclaimer") {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Corporate action dates and figures are sourced from exchange filings for informational purposes only.",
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
private fun StockEventDayHeader(
    group: StockEventDateGroup,
    modifier: Modifier = Modifier,
) {
    val eventsColors = rememberEventsColors()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .testTag("stock_event_day_header_${group.isoDate}"),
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

@Composable
internal fun StockEventRowCard(
    event: StockEventItem,
    onClick: () -> Unit,
) {
    val eventsColors = rememberEventsColors()
    val hasValidUrl = isSafeHttpsUrl(event.url)
    val type = event.eventType ?: StockEventType.RESULTS
    val badgeColors = eventsStockTypeBadgeColors(type = type, isDark = eventsColors.isDark)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = eventsColors.cardBg,
        border = BorderStroke(1.dp, eventsColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(if (hasValidUrl) Modifier.clickable(onClick = onClick) else Modifier)
            .testTag("stock_event_card_${event.stableKey}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StockEventLogoBox(
                    logoUrl = event.logoUrl,
                    company = event.company,
                    ticker = event.ticker,
                    sizeDp = 38,
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = event.company,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = eventsColors.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (event.metaLine.isNotEmpty()) {
                        Text(
                            text = event.metaLine,
                            style = MonoNumericStyle.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = eventsColors.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (event.detail.isNotBlank()) {
                    Text(
                        text = event.detail.trim(),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = eventsColors.primaryText,
                        textAlign = TextAlign.End,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 128.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val badgeText = event.badge.trim().ifBlank { type.label }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeColors.bg,
                    border = BorderStroke(0.6.dp, badgeColors.border),
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = badgeColors.fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp),
                    )
                }

                if (event.sub.isNotBlank()) {
                    Text(
                        text = event.sub.trim(),
                        style = MaterialTheme.typography.labelSmall,
                        color = eventsColors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * Strict 2-line compact stock event card for the Today's Events mobile layout.
 */
@Composable
internal fun CompactStockEventCard(
    event: StockEventItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val eventsColors = rememberEventsColors()
    val hasValidUrl = isSafeHttpsUrl(event.url)
    val type = event.eventType ?: StockEventType.RESULTS
    val badgeColors = eventsStockTypeBadgeColors(type = type, isDark = eventsColors.isDark)
    val shortBadge = compactBadgeLabel(event = event, type = type)
    val metaText = remember(event.exchange, event.ticker, event.ltp) {
        listOf(event.exchange.trim(), event.ticker.trim(), event.ltp.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" · ")
    }
    val conciseDetail = remember(event.detail) {
        event.detail.trim()
            .replace(Regex("\\s*per share\\b", RegexOption.IGNORE_CASE), "/sh")
    }
    val conciseSub = remember(event.sub) {
        val raw = event.sub.trim()
        when {
            raw.isEmpty() -> ""
            raw.contains("schedule", ignoreCase = true) && raw.contains("bse", ignoreCase = true) -> ""
            raw.contains("schedule", ignoreCase = true) && raw.contains("nse", ignoreCase = true) -> ""
            raw.equals("BSE Schedule", ignoreCase = true) -> ""
            raw.equals("NSE Schedule", ignoreCase = true) -> ""
            else -> raw
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = eventsColors.cardBg,
        border = BorderStroke(1.dp, eventsColors.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(if (hasValidUrl) Modifier.clickable(onClick = onClick) else Modifier)
            .testTag("compact_stock_event_card_${event.stableKey}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StockEventLogoBox(
                logoUrl = event.logoUrl,
                company = event.company,
                ticker = event.ticker,
                sizeDp = 34,
            )

            // Center column: strictly 2 lines
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = event.company,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                    ),
                    color = eventsColors.primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = badgeColors.bg,
                        border = BorderStroke(0.5.dp, badgeColors.border),
                    ) {
                        Text(
                            text = shortBadge,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = badgeColors.fg,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp),
                        )
                    }
                    if (metaText.isNotEmpty()) {
                        Text(
                            text = metaText,
                            style = MonoNumericStyle.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = eventsColors.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Right column: end-aligned concise value + optional short sub
            if (conciseDetail.isNotEmpty() || conciseSub.isNotEmpty()) {
                Column(
                    modifier = Modifier.widthIn(max = 108.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (conciseDetail.isNotEmpty()) {
                        Text(
                            text = conciseDetail,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                            ),
                            color = eventsColors.primaryText,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (conciseSub.isNotEmpty()) {
                        Text(
                            text = conciseSub,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = eventsColors.mutedText,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private fun compactBadgeLabel(event: StockEventItem, type: StockEventType): String {
    val raw = event.badge.trim()
    return when {
        raw.isEmpty() -> type.label
        raw.contains("dividend", ignoreCase = true) -> "Dividend"
        raw.contains("result", ignoreCase = true) -> "Results"
        raw.contains("bonus", ignoreCase = true) -> "Bonus"
        raw.contains("split", ignoreCase = true) -> "Split"
        raw.contains("rights", ignoreCase = true) -> "Rights"
        raw.contains("agm", ignoreCase = true) -> "AGM"
        else -> type.label
    }
}

@Composable
private fun StockEventLogoBox(
    logoUrl: String,
    company: String,
    ticker: String,
    sizeDp: Int = 38,
) {
    val context = LocalContext.current
    val imageLoader = rememberIpoImageLoader()
    val eventsColors = rememberEventsColors()
    val cleanUrl = logoUrl.trim()
    val canLoad = isSafeHttpsUrl(cleanUrl)

    Surface(
        shape = RoundedCornerShape(9.dp),
        color = eventsColors.logoBg,
        border = BorderStroke(1.dp, eventsColors.logoBorder),
        modifier = Modifier.size(sizeDp.dp),
    ) {
        if (canLoad) {
            val request = remember(cleanUrl, context) {
                ImageRequest.Builder(context)
                    .data(cleanUrl)
                    .crossfade(true)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                imageLoader = imageLoader,
                contentDescription = "$company logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp),
                loading = {
                    MonogramFallbackBox(company = company, ticker = ticker)
                },
                error = {
                    MonogramFallbackBox(company = company, ticker = ticker)
                },
            )
        } else {
            MonogramFallbackBox(company = company, ticker = ticker)
        }
    }
}

@Composable
private fun MonogramFallbackBox(
    company: String,
    ticker: String,
) {
    val eventsColors = rememberEventsColors()
    val initials = remember(company, ticker) {
        StockEventDateUtils.monogramInitials(company = company, ticker = ticker)
    }
    val tint = remember(company, ticker, eventsColors.isDark) {
        monogramTintColor(seed = company.ifBlank { ticker }, isDark = eventsColors.isDark)
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tint.copy(alpha = if (eventsColors.isDark) 0.18f else 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
            ),
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
private fun StockEventsEmptyCard(
    showAllUpcoming: Boolean,
    hasActiveFilters: Boolean,
    onNextWindow: () -> Unit,
    onShowAllUpcoming: () -> Unit,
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
            .testTag("stock_events_empty_state"),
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
                "No events match your current filters"
            } else {
                "No stock events in this 15-day window"
            },
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "Try moving to the next 15 days or view all upcoming corporate actions.",
            style = MaterialTheme.typography.bodySmall,
            color = marketColors.mutedText,
            textAlign = TextAlign.Center,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!showAllUpcoming) {
                Button(
                    onClick = onNextWindow,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("stock_events_empty_next_15"),
                ) {
                    Text("Next 15 Days", maxLines = 1)
                }
            }
            OutlinedButton(
                onClick = if (hasActiveFilters && showAllUpcoming) onResetFilters else onShowAllUpcoming,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("stock_events_empty_show_all"),
            ) {
                Text(
                    text = if (hasActiveFilters && showAllUpcoming) "Reset Filters" else "Show All Upcoming",
                    maxLines = 1,
                )
            }
        }
    }
}

private val MONOGRAM_DARK_TINTS = listOf(
    Color(0xFF60A5FA),
    Color(0xFFC084FC),
    Color(0xFF4ADE80),
    Color(0xFFFB923C),
    Color(0xFFFBBF24),
    Color(0xFFF472B6),
)

private val MONOGRAM_LIGHT_TINTS = listOf(
    Color(0xFF0369A1),
    Color(0xFF7E22CE),
    Color(0xFF15803D),
    Color(0xFFC2410C),
    Color(0xFFB45309),
    Color(0xFFBE185D),
)

private fun monogramTintColor(seed: String, isDark: Boolean): Color {
    val palette = if (isDark) MONOGRAM_DARK_TINTS else MONOGRAM_LIGHT_TINTS
    val idx = abs(seed.hashCode()) % palette.size
    return palette[idx]
}

internal fun openStockEventUrl(context: Context, url: String) {
    val uri = Uri.parse(url.trim())
    runCatching {
        CustomTabsIntent.Builder()
            .setShowTitle(true)
            .build()
            .launchUrl(context, uri)
    }.onFailure {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        }
    }
}
