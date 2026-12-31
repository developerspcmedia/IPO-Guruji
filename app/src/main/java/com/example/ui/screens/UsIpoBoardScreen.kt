package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ads.NativeAdPlacement
import com.example.ads.NativeAdSlot
import com.example.data.model.MarketQuoteItem
import com.example.data.model.UsIpoEntity
import com.example.data.model.UsIpoFormatters
import com.example.data.model.UsIpoStatus
import com.example.ui.components.GlassCircleIconButton
import com.example.ui.components.glassPanel
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.viewmodel.UsIpoUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsIpoBoardScreen(
    uiState: UsIpoUiState,
    onEnsureLoaded: () -> Unit,
    onSelectStatus: (UsIpoStatus) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleSearch: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onOpenMenu: () -> Unit,
    onUsIpoClick: (String) -> Unit,
    usaNewsAlertsEnabled: Boolean = true,
    onToggleUsaNewsAlerts: (Boolean) -> Unit = {},
    onSendTestUsaNewsAlert: () -> Unit = {},
    onAdImpression: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) {
        onEnsureLoaded()
    }

    var showUsaAlertsDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = uiState.isSearchActive) {
        onToggleSearch(false)
    }

    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current

    val spinTransition = rememberInfiniteTransition(label = "us_sync_spin")
    val spinDegrees by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "us_sync_rotation",
    )

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing && uiState.allUsIpos.isNotEmpty(),
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .testTag("us_ipo_board_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("us_ipo_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Top Header Row
            item(key = "us_top_bar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        GlassCircleIconButton(
                            onClick = onOpenMenu,
                            icon = Icons.Rounded.Menu,
                            contentDescription = "Open navigation menu",
                            modifier = Modifier.testTag("us_board_menu_button"),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "USA IPOs",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = "USD",
                                        style = MonoNumericStyle.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            Text(
                                text = "NASDAQ • NYSE • SEC EDGAR",
                                style = MaterialTheme.typography.labelSmall,
                                color = marketColors.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            GlassCircleIconButton(
                                onClick = { showUsaAlertsDialog = true },
                                icon = if (usaNewsAlertsEnabled) {
                                    Icons.Rounded.NotificationsActive
                                } else {
                                    Icons.Rounded.NotificationsOff
                                },
                                contentDescription = "Configure USA IPO news alerts",
                                active = usaNewsAlertsEnabled,
                                modifier = Modifier.testTag("us_board_news_alert_button"),
                            )
                            if (usaNewsAlertsEnabled) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 6.dp, end = 6.dp)
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(marketColors.bullish),
                                )
                            }
                        }
                        GlassCircleIconButton(
                            onClick = { onToggleSearch(!uiState.isSearchActive) },
                            icon = if (uiState.isSearchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = if (uiState.isSearchActive) "Close USA IPO search" else "Search USA IPOs",
                            active = uiState.isSearchActive,
                            modifier = Modifier.testTag("us_board_search_button"),
                        )
                        GlassCircleIconButton(
                            onClick = onRefresh,
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "Refresh USA IPO feed",
                            active = uiState.isRefreshing,
                            modifier = Modifier
                                .testTag("us_board_refresh_button")
                                .then(if (uiState.isRefreshing) Modifier.rotate(spinDegrees) else Modifier),
                        )
                    }
                }
            }

            // Expandable Search Field
            item(key = "us_search_bar") {
                AnimatedVisibility(visible = uiState.isSearchActive) {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("us_board_search_input"),
                        placeholder = {
                            Text(
                                text = "Search all USA IPOs by ticker, company, or exchange...",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                            )
                        },
                        trailingIcon = {
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onSearchQueryChange("") },
                                    modifier = Modifier.testTag("us_board_search_clear"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear search query",
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = glass.cardFill,
                            unfocusedContainerColor = glass.cardFill,
                        ),
                    )
                }
            }

            // USA Market Pulse Summary Card (tappable KPI tiles switch status tabs)
            item(key = "us_pulse_card") {
                UsMarketPulseCard(
                    selectedStatus = uiState.selectedStatus,
                    isCrossTabSearchActive = uiState.isCrossTabSearchActive,
                    upcomingCount = uiState.upcomingCount,
                    pricedCount = uiState.pricedCount,
                    filedCount = uiState.filedCount,
                    lastSyncedLabel = uiState.lastSyncedLabel,
                    sourcesLabel = uiState.activeSourcesLabel,
                    isRefreshing = uiState.isRefreshing,
                    onSelectStatus = onSelectStatus,
                    onRefresh = onRefresh,
                )
            }

            // Horizontal Swipeable US Market Pulse Strip (Nasdaq, S&P 500, Dow Jones, Gold, USD/INR)
            if (uiState.usMarketPulse.isNotEmpty()) {
                item(key = "us_macro_pulse_strip") {
                    UsMacroPulseStrip(
                        quotes = uiState.usMarketPulse,
                        isUsdInrLive = uiState.isUsdInrLive,
                    )
                }
            }

            // 3-Segment Status Pill Bar (Upcoming / Priced / Filings) or Cross-Tab Search Strip
            item(key = "us_status_tabs") {
                if (uiState.isCrossTabSearchActive) {
                    UsCrossTabSearchStrip(
                        query = uiState.searchQuery.trim(),
                        matchCount = uiState.filteredUsIpos.size,
                        onClearSearch = { onSearchQueryChange("") },
                    )
                } else {
                    UsStatusSegmentedBar(
                        selectedStatus = uiState.selectedStatus,
                        onSelectStatus = onSelectStatus,
                    )
                }
            }

            // Subtle non-blocking retry chip when Nasdaq/SEC fail but pulse/cache remain visible
            if (!uiState.feedWarningMessage.isNullOrBlank()) {
                item(key = "us_feed_warning_chip") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassPanel(
                                glass = glass,
                                shape = RoundedCornerShape(14.dp),
                                fillColor = glass.pillFill,
                            )
                            .clickable(onClick = onRefresh)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("us_board_warning_chip"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = "Feed sync warning",
                            tint = marketColors.smeBadge,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "IPO feed paused • showing cached / pulse data",
                            style = MaterialTheme.typography.labelSmall,
                            color = marketColors.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "Retry",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            // Blocking error recovery banner only when no IPOs and no Market Pulse data exist
            if (!uiState.errorMessage.isNullOrBlank()) {
                item(key = "us_error_banner") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassPanel(
                                glass = glass,
                                shape = RoundedCornerShape(16.dp),
                                fillColor = marketColors.bearishContainer,
                                accentTint = marketColors.bearish,
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("us_board_error_banner"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = "Sync warning",
                            tint = marketColors.bearish,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = onRefresh,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("us_board_retry_button"),
                        ) {
                            Text(text = "Retry", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // Initial Loading State
            if (uiState.isRefreshing && uiState.allUsIpos.isEmpty()) {
                item(key = "us_initial_loading") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassPanel(glass = glass, shape = RoundedCornerShape(22.dp))
                            .padding(horizontal = 24.dp, vertical = 40.dp)
                            .testTag("us_board_loading_state"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(34.dp),
                            strokeWidth = 3.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Fetching live USA IPO calendar...",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Pulling upcoming, priced, and SEC Form S-1/F-1 filings from Nasdaq & EDGAR.",
                            style = MaterialTheme.typography.bodySmall,
                            color = marketColors.mutedText,
                        )
                    }
                }
            } else if (uiState.filteredUsIpos.isEmpty()) {
                item(key = "us_empty_state") {
                    UsEmptyCategoryCard(
                        selectedStatus = uiState.selectedStatus,
                        hasSearchQuery = uiState.searchQuery.isNotBlank(),
                        pricedCount = uiState.pricedCount,
                        filedCount = uiState.filedCount,
                        upcomingCount = uiState.upcomingCount,
                        onClearSearch = { onSearchQueryChange("") },
                        onSelectStatus = onSelectStatus,
                        onRefresh = onRefresh,
                    )
                }
            } else {
                val nativeInsertIndex = if (uiState.filteredUsIpos.size >= 2) 1 else 0
                itemsIndexed(
                    items = uiState.filteredUsIpos,
                    key = { _, item -> item.dealId },
                ) { index, item ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        UsIpoCard(
                            ipo = item,
                            usdInrRate = uiState.usdInrRate,
                            onClick = { onUsIpoClick(item.dealId) },
                        )
                        if (index == nativeInsertIndex) {
                            NativeAdSlot(
                                placement = NativeAdPlacement.SECONDARY,
                                topPaddingDp = 12,
                                onAdImpression = onAdImpression,
                                slotTag = "us_board_native_ad",
                            )
                        }
                    }
                }
            }

            item(key = "us_bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showUsaAlertsDialog) {
        var sentSample by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showUsaAlertsDialog = false },
            title = {
                Text(
                    text = "USA IPO News Alerts",
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Get notified when fresh NASDAQ, NYSE, or SEC S-1/F-1 IPO news headlines arrive in the News tab.",
                        style = MaterialTheme.typography.bodySmall,
                        color = marketColors.mutedText,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (usaNewsAlertsEnabled) "Alerts Active" else "Alerts Paused",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Switch(
                            checked = usaNewsAlertsEnabled,
                            onCheckedChange = onToggleUsaNewsAlerts,
                            modifier = Modifier.testTag("us_board_news_alert_switch"),
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            onSendTestUsaNewsAlert()
                            sentSample = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("us_board_news_alert_test_button"),
                    ) {
                        Text(if (sentSample) "USA Test Alert Sent" else "Send Test USA IPO Alert")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showUsaAlertsDialog = false }) {
                    Text("Done")
                }
            },
        )
    }
}

@Composable
private fun UsMarketPulseCard(
    selectedStatus: UsIpoStatus,
    isCrossTabSearchActive: Boolean,
    upcomingCount: Int,
    pricedCount: Int,
    filedCount: Int,
    lastSyncedLabel: String,
    sourcesLabel: String,
    isRefreshing: Boolean,
    onSelectStatus: (UsIpoStatus) -> Unit,
    onRefresh: () -> Unit,
) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassPanel(
                glass = glass,
                shape = RoundedCornerShape(22.dp),
                accentTint = MaterialTheme.colorScheme.primary,
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Verified,
                    contentDescription = "Verified public exchange feeds",
                    tint = marketColors.bullish,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = sourcesLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(glass.pillFill)
                    .clickable(onClick = onRefresh)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Sync,
                    contentDescription = "Sync status",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = when {
                        isRefreshing -> "Syncing..."
                        lastSyncedLabel.isNotBlank() -> lastSyncedLabel
                        else -> "Live Feed"
                    },
                    style = MonoNumericStyle.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            UsPulseStatTile(
                label = UsIpoStatus.UPCOMING.label,
                count = upcomingCount,
                accentColor = MaterialTheme.colorScheme.primary,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                selected = !isCrossTabSearchActive && selectedStatus == UsIpoStatus.UPCOMING,
                onClick = { onSelectStatus(UsIpoStatus.UPCOMING) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("us_kpi_tile_upcoming"),
            )
            UsPulseStatTile(
                label = UsIpoStatus.PRICED.label,
                count = pricedCount,
                accentColor = marketColors.bullish,
                containerColor = marketColors.bullishContainer,
                selected = !isCrossTabSearchActive && selectedStatus == UsIpoStatus.PRICED,
                onClick = { onSelectStatus(UsIpoStatus.PRICED) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("us_kpi_tile_priced"),
            )
            UsPulseStatTile(
                label = UsIpoStatus.FILED.label,
                count = filedCount,
                accentColor = marketColors.smeBadge,
                containerColor = marketColors.smeContainer,
                selected = !isCrossTabSearchActive && selectedStatus == UsIpoStatus.FILED,
                onClick = { onSelectStatus(UsIpoStatus.FILED) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("us_kpi_tile_filed"),
            )
        }
    }
}

@Composable
private fun UsPulseStatTile(
    label: String,
    count: Int,
    accentColor: Color,
    containerColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tileShape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(tileShape)
            .background(containerColor)
            .then(
                if (selected) {
                    Modifier.border(
                        width = 1.5.dp,
                        color = accentColor.copy(alpha = 0.85f),
                        shape = tileShape,
                    )
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = count.toString(),
            style = MonoNumericStyle.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = accentColor,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun UsCrossTabSearchStrip(
    query: String,
    matchCount: Int,
    onClearSearch: () -> Unit,
) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current
    val matchLabel = if (matchCount == 1) "1 match" else "$matchCount matches"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glassPanel(
                glass = glass,
                shape = RoundedCornerShape(16.dp),
                fillColor = glass.pillFill,
            )
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("us_cross_tab_search_banner"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$matchLabel across Upcoming, Priced & Filings for \"$query\"",
            style = MaterialTheme.typography.labelMedium,
            color = marketColors.mutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "Clear",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClearSearch)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun UsStatusSegmentedBar(
    selectedStatus: UsIpoStatus,
    onSelectStatus: (UsIpoStatus) -> Unit,
) {
    val glass = LocalGlassStyle.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glassPanel(
                glass = glass,
                shape = RoundedCornerShape(18.dp),
                fillColor = glass.pillFill,
            )
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val entries = listOf(
            UsIpoStatus.UPCOMING to "us_status_tab_upcoming",
            UsIpoStatus.PRICED to "us_status_tab_priced",
            UsIpoStatus.FILED to "us_status_tab_filed",
        )
        entries.forEach { (status, tag) ->
            val selected = selectedStatus == status
            Box(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    )
                    .clickable { onSelectStatus(status) }
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .testTag(tag),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = selected,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                    label = "us_tab_label_${status.name}",
                ) { isSel ->
                    Text(
                        text = status.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSel) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun UsMacroPulseStrip(
    quotes: List<MarketQuoteItem>,
    isUsdInrLive: Boolean,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("us_macro_pulse_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "US Market Pulse",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = if (isUsdInrLive) "Live Global & FX" else "Global Indices",
                style = MaterialTheme.typography.labelSmall,
                color = marketColors.mutedText,
            )
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("us_macro_pulse_row"),
        ) {
            items(
                items = quotes,
                key = { "us_pulse_${it.stableKey}" },
            ) { item ->
                val isPositive = item.dayChangePct >= 0.0
                val accent = if (isPositive) marketColors.bullish else marketColors.bearish
                val container = if (isPositive) marketColors.bullishContainer else marketColors.bearishContainer

                Column(
                    modifier = Modifier
                        .width(172.dp)
                        .glassPanel(
                            glass = glass,
                            shape = RoundedCornerShape(16.dp),
                            fillColor = glass.cardFill,
                            borderWidth = 0.85.dp,
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("us_pulse_card_${item.ticker.ifBlank { item.name }}"),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = item.name.ifBlank { item.ticker },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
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
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        ChangePctPill(
                            pct = item.dayChangePct,
                            textColor = accent,
                            bgColor = container,
                        )
                    }
                    if (item.sparkline.size >= 2) {
                        MiniSparklineCanvas(
                            values = item.sparkline,
                            lineColor = accent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UsIpoCard(
    ipo: UsIpoEntity,
    usdInrRate: Double = 92.5,
    onClick: () -> Unit,
) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current

    val (statusColor, statusBg) = when (ipo.status) {
        UsIpoStatus.UPCOMING -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primaryContainer
        UsIpoStatus.PRICED -> marketColors.bullish to marketColors.bullishContainer
        UsIpoStatus.FILED -> marketColors.smeBadge to marketColors.smeContainer
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassPanel(glass = glass, shape = RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(16.dp)
            .testTag("us_ipo_card_${ipo.dealId}"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header: Ticker or Company Monogram badge + Company Name + Status Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val badgeShape = RoundedCornerShape(12.dp)
            val hasTicker = ipo.hasAssignedTicker
            Box(
                modifier = Modifier
                    .widthIn(min = 48.dp)
                    .clip(badgeShape)
                    .background(
                        if (hasTicker) statusBg else MaterialTheme.colorScheme.surfaceVariant,
                    )
                    .then(
                        if (!hasTicker) {
                            Modifier.border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                shape = badgeShape,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("us_ipo_badge_${ipo.dealId}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = ipo.badgeSymbolText,
                    style = MonoNumericStyle.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = if (hasTicker) statusColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = ipo.companyName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(statusBg)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = ipo.status.badgeLabel.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = statusColor,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(glass.pillFill)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = ipo.exchange,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    if (ipo.secFormType.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = ipo.secFormType,
                                style = MonoNumericStyle.copy(
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Open USA IPO details",
                tint = marketColors.mutedText,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .size(20.dp),
            )
        }

        HorizontalDivider(color = glass.hairline, thickness = 0.8.dp)

        // 3-Column USD Financial Metric Strip (+ subtle INR hint under USD price)
        val approxInrHint = remember(ipo.displayPrice, usdInrRate) {
            UsIpoFormatters.formatApproxInrPriceRange(
                usdPriceRange = ipo.displayPrice,
                usdInrRate = usdInrRate,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            UsMetricColumn(
                label = "Price (USD)",
                value = ipo.displayPrice,
                valueColor = MaterialTheme.colorScheme.onSurface,
                secondaryHint = approxInrHint,
                modifier = Modifier.weight(1.15f),
            )
            UsMetricColumn(
                label = "Deal Size",
                value = ipo.compactDealSize,
                valueColor = if (ipo.dealSizeNumericUsd > 0.0) marketColors.bullish else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(0.95f),
            )
            UsMetricColumn(
                label = ipo.shortDateLabel,
                value = ipo.displayEventDate,
                valueColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(0.9f),
            )
        }

        // Subtle Footer: Shares Offered + Dynamic Filing / Deal Action Hint
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Shares: ${ipo.displayShares}",
                style = MaterialTheme.typography.bodySmall,
                color = marketColors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = ipo.cardFooterActionLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun UsMetricColumn(
    label: String,
    value: String,
    valueColor: Color,
    secondaryHint: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = LocalMarketColors.current.mutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = MonoNumericStyle.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!secondaryHint.isNullOrBlank()) {
            Text(
                text = secondaryHint,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = LocalMarketColors.current.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("us_price_inr_hint"),
            )
        }
    }
}

@Composable
private fun UsEmptyCategoryCard(
    selectedStatus: UsIpoStatus,
    hasSearchQuery: Boolean,
    pricedCount: Int,
    filedCount: Int,
    upcomingCount: Int,
    onClearSearch: () -> Unit,
    onSelectStatus: (UsIpoStatus) -> Unit,
    onRefresh: () -> Unit,
) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassPanel(glass = glass, shape = RoundedCornerShape(22.dp))
            .padding(horizontal = 24.dp, vertical = 32.dp)
            .testTag("us_board_empty_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Public,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp),
            )
        }
        Text(
            text = if (hasSearchQuery) {
                "No matching USA IPOs found"
            } else {
                "No ${selectedStatus.label} USA IPOs right now"
            },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = if (hasSearchQuery) {
                "Try a different ticker symbol, company name, exchange, or SEC form type."
            } else {
                "USA IPO pricing calendars update weekly as underwriters set dates on Nasdaq and NYSE."
            },
            style = MaterialTheme.typography.bodySmall,
            color = marketColors.mutedText,
        )

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasSearchQuery) {
                Button(onClick = onClearSearch) {
                    Text("Clear Search")
                }
            } else {
                if (selectedStatus != UsIpoStatus.PRICED && pricedCount > 0) {
                    Button(onClick = { onSelectStatus(UsIpoStatus.PRICED) }) {
                        Text("View Priced ($pricedCount)")
                    }
                } else if (selectedStatus != UsIpoStatus.FILED && filedCount > 0) {
                    Button(onClick = { onSelectStatus(UsIpoStatus.FILED) }) {
                        Text("View Filings ($filedCount)")
                    }
                } else if (selectedStatus != UsIpoStatus.UPCOMING && upcomingCount > 0) {
                    Button(onClick = { onSelectStatus(UsIpoStatus.UPCOMING) }) {
                        Text("View Upcoming ($upcomingCount)")
                    }
                }
                OutlinedButton(onClick = onRefresh) {
                    Text("Refresh Feed")
                }
            }
        }
    }
}
