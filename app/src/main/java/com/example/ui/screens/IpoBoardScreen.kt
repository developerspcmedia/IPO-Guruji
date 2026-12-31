package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ads.NativeAdSlot
import com.example.data.model.IpoDateUtils
import com.example.data.model.IpoEntity
import com.example.ui.components.IpoCard
import com.example.ui.components.LISTED_BSE_URL
import com.example.ui.components.LISTED_NSE_URL
import com.example.ui.components.ListedIpoCard
import com.example.ui.components.ListedPriceSourceNote
import com.example.ui.components.ListedTabDisclaimerCard
import com.example.ui.components.formatListedPriceAmount
import com.example.ui.components.ShareIpoBottomSheet
import com.example.ui.components.ShareSummaryBottomSheet
import com.example.ui.components.buildBoardShareMessage
import com.example.ui.components.glassBorderStroke
import com.example.ui.components.glassPanel
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.data.model.IndiaMarketPhase
import com.example.data.model.IndiaMarketStatus
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.viewmodel.BoardFilter
import com.example.ui.viewmodel.BoardSortMode
import com.example.ui.viewmodel.BoardTimelineTab
import com.example.ui.viewmodel.IpoBoardUiState
import com.example.ui.viewmodel.StatusFilter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IpoBoardScreen(
    uiState: IpoBoardUiState,
    onSelectBoardFilter: (BoardFilter) -> Unit,
    onSelectStatusFilter: (StatusFilter) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleSearch: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onOpenRadar: () -> Unit,
    onOpenSettings: () -> Unit,
    onIpoClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSelectTimelineTab: (BoardTimelineTab) -> Unit = {},
    onRefreshCatalog: () -> Unit = onRefresh,
    onAdImpression: () -> Unit = {},
    onOpenMenu: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    onOpenCompare: (String?) -> Unit = {},
    onOpenMarketWrap: () -> Unit = {},
    onOpenStockEvents: () -> Unit = {},
    onSelectBoardSortMode: (BoardSortMode) -> Unit = {},
    onToggleSavedOnly: (Boolean) -> Unit = {},
    onToggleBookmarkIpo: (String) -> Unit = {},
    onToggleCompactCards: (Boolean) -> Unit = {},
    onOpenExternalUrl: ((String) -> Unit)? = null,
    marketStatusClockMs: Long? = null,
) {
    val context = LocalContext.current
    val openUrl: (String) -> Unit = remember(context, onOpenExternalUrl) {
        { url ->
            if (onOpenExternalUrl != null) {
                onOpenExternalUrl(url)
            } else {
                openExternalUrl(context, url)
            }
        }
    }
    val marketColors = LocalMarketColors.current
    val isListedTab = uiState.timelineTab == BoardTimelineTab.LISTED
    var shareTargetIpo by remember { mutableStateOf<IpoEntity?>(null) }
    var showBoardShareSheet by remember { mutableStateOf(false) }
    var currentMarketClockMs by remember(marketStatusClockMs) {
        mutableStateOf(marketStatusClockMs ?: System.currentTimeMillis())
    }
    if (marketStatusClockMs == null) {
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            currentMarketClockMs = System.currentTimeMillis()
        }
        LaunchedEffect(uiState.lastSyncedLabel, uiState.isRefreshingCatalog, uiState.isRefreshing) {
            currentMarketClockMs = System.currentTimeMillis()
        }
    }
    val marketPhase = remember(currentMarketClockMs) {
        IndiaMarketStatus.current(currentMarketClockMs)
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp),
        ) {
            // Sleek Top Header with Hamburger Menu, Single Brand Logo & Essential Actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 6.dp)
                    .testTag("board_top_header"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onOpenMenu,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("menu_drawer_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Menu,
                            contentDescription = "Open navigation menu",
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("opening_brand_logo"),
                        shape = RoundedCornerShape(9.dp),
                        color = Color(0xFF080B12),
                        border = BorderStroke(1.dp, marketColors.border),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_ipo_guruji_logo),
                            contentDescription = "IPO Guruji Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "IPO Guruji",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.3).sp,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("board_header_title"),
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showBoardShareSheet = true },
                        modifier = Modifier
                            .width(42.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("share_board_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "Share live IPOs",
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    IconButton(
                        onClick = onOpenCalendar,
                        modifier = Modifier
                            .width(42.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("calendar_shortcut_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = "IPO Event Calendar",
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    IconButton(
                        onClick = { onToggleSearch(!uiState.isSearchActive) },
                        modifier = Modifier
                            .width(42.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("search_toggle_button"),
                    ) {
                        Icon(
                            imageVector = if (uiState.isSearchActive) Icons.Rounded.Close else Icons.Outlined.Search,
                            contentDescription = if (uiState.isSearchActive) "Close search" else "Search IPOs",
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .width(42.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = "Theme, alerts and settings",
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
            }

            AnimatedVisibility(visible = uiState.isSearchActive) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 8.dp)
                        .testTag("ipo_search_input"),
                    placeholder = { Text("Search company, NSE/BSE SME...") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Outlined.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(imageVector = Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                )
            }

            // Capsule Segmented Switcher: Current | Upcoming | Listed
            TimelineSegmentedToggle(
                selectedTab = uiState.timelineTab,
                onSelectTab = onSelectTimelineTab,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 2.dp, bottom = 8.dp),
            )

            // Unified Full-Width Board Filter Row with live count badges
            BoardSegmentFilterRow(
                selectedFilter = uiState.boardFilter,
                mainboardCount = uiState.mainboardCount,
                smeCount = uiState.smeCount,
                onSelectFilter = onSelectBoardFilter,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 6.dp),
            )

            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("ipo_lazy_column"),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 2.dp,
                        bottom = 20.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (isListedTab) {
                        if (uiState.isLoading && uiState.filteredIpos.isEmpty()) {
                            items(3, key = { "shimmer_$it" }) { idx ->
                                IpoShimmerSkeletonCard(
                                    modifier = if (idx == 0) Modifier.testTag("ipo_shimmer_skeleton") else Modifier,
                                )
                            }
                        } else if (uiState.filteredIpos.isEmpty() && !uiState.isLoading) {
                            item(key = "listed_empty_state") {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp)
                                        .testTag("listed_empty_state"),
                                    shape = MaterialTheme.shapes.large,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, marketColors.border),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 24.dp, vertical = 28.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.listed_tab_empty_state),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = marketColors.mutedText,
                                        )
                                    }
                                }
                            }
                        } else {
                            val hasAnyListingPrice = uiState.filteredIpos.any {
                                formatListedPriceAmount(it.listingPrice) != null
                            }
                            items(
                                items = uiState.filteredIpos,
                                key = { ipo -> ipo.id },
                            ) { ipo ->
                                ListedIpoCard(ipo = ipo)
                            }
                            item(key = "listed_tab_disclaimer") {
                                ListedTabDisclaimerCard(
                                    onOpenNse = { openUrl(LISTED_NSE_URL) },
                                    onOpenBse = { openUrl(LISTED_BSE_URL) },
                                )
                            }
                            if (hasAnyListingPrice) {
                                item(key = "listed_tab_source") {
                                    ListedPriceSourceNote()
                                }
                            }
                        }
                    } else {
                        // Ultra-slim Last Sync Strip + Compare & Live Sub Row directly below
                        item(key = "market_pulse") {
                            MarketPulseBanner(
                                lastSyncedLabel = uiState.lastSyncedLabel,
                                isDataDelayed = uiState.isDataDelayed,
                                isRefreshingCatalog = uiState.isRefreshingCatalog || uiState.isRefreshing,
                                marketPhase = marketPhase,
                                onRefreshCatalog = {
                                    if (marketStatusClockMs == null) {
                                        currentMarketClockMs = System.currentTimeMillis()
                                    }
                                    onRefreshCatalog()
                                },
                                onOpenCompare = { onOpenCompare(null) },
                                onOpenRadar = onOpenRadar,
                                onOpenMarketWrap = onOpenMarketWrap,
                            )
                        }

                        if (uiState.isLoading && uiState.filteredIpos.isEmpty()) {
                            items(3, key = { "shimmer_$it" }) { idx ->
                                IpoShimmerSkeletonCard(
                                    modifier = if (idx == 0) Modifier.testTag("ipo_shimmer_skeleton") else Modifier,
                                )
                            }
                        } else if (uiState.filteredIpos.isEmpty() && !uiState.isLoading) {
                            item(key = "empty_state") {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 12.dp),
                                    shape = MaterialTheme.shapes.large,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, marketColors.border),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(28.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Icon(
                                            imageVector = if (uiState.savedOnlyFilter) {
                                                Icons.Outlined.BookmarkBorder
                                            } else {
                                                Icons.Rounded.SearchOff
                                            },
                                            contentDescription = null,
                                            tint = marketColors.mutedText,
                                            modifier = Modifier.size(40.dp),
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text(
                                            text = if (uiState.savedOnlyFilter) "No Saved IPOs Yet" else "No matching IPOs",
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = if (uiState.savedOnlyFilter) {
                                                "Tap the bookmark icon on any IPO card to build your personal watchlist."
                                            } else {
                                                "Try switching between Current, Upcoming, Listed, or Mainboard / SME tabs."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = marketColors.mutedText,
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        TextButton(
                                            onClick = {
                                                onToggleSavedOnly(false)
                                                onSelectBoardSortMode(BoardSortMode.DEFAULT)
                                                onSelectTimelineTab(BoardTimelineTab.CURRENT)
                                                onSelectBoardFilter(BoardFilter.MAINBOARD)
                                                onSelectStatusFilter(StatusFilter.ALL)
                                                onSearchQueryChange("")
                                            },
                                        ) {
                                            Text("Reset Filters")
                                        }
                                    }
                                }
                            }
                        } else {
                            val nativeAdInsertAfterIndex = if (uiState.filteredIpos.size >= 2) 1 else 0
                            val showCurrentGroupLabels = uiState.timelineTab == BoardTimelineTab.CURRENT &&
                                uiState.boardSortMode == BoardSortMode.DEFAULT
                            val firstAllotmentIndex = if (showCurrentGroupLabels) {
                                uiState.filteredIpos.indexOfFirst {
                                    IpoDateUtils.currentTabGroupRank(it) == IpoDateUtils.CURRENT_RANK_ALLOTMENT
                                }
                            } else {
                                -1
                            }
                            val firstOpenIndex = if (showCurrentGroupLabels) {
                                uiState.filteredIpos.indexOfFirst {
                                    IpoDateUtils.currentTabGroupRank(it) == IpoDateUtils.CURRENT_RANK_BIDDING_OPEN
                                }
                            } else {
                                -1
                            }
                            itemsIndexed(
                                items = uiState.filteredIpos,
                                key = { _, ipo -> ipo.id },
                            ) { index, ipo ->
                                if (index == firstAllotmentIndex) {
                                    CurrentGroupSectionLabel(
                                        text = stringResource(R.string.current_section_allotment_phase),
                                        accentColor = marketColors.ctaGold,
                                        topPaddingDp = 6,
                                        tag = "current_section_allotment_label",
                                    )
                                } else if (index == firstOpenIndex) {
                                    CurrentGroupSectionLabel(
                                        text = stringResource(R.string.current_section_bidding_open),
                                        accentColor = marketColors.liveAccent,
                                        topPaddingDp = if (firstAllotmentIndex >= 0) 10 else 6,
                                        tag = "current_section_open_label",
                                    )
                                }
                                IpoCard(
                                    ipo = ipo,
                                    onClick = { onIpoClick(ipo.id) },
                                    onShareClick = { shareTargetIpo = ipo },
                                    isListedTab = false,
                                    isBookmarked = ipo.id in uiState.bookmarkedIpoIds,
                                    onToggleBookmark = { onToggleBookmarkIpo(ipo.id) },
                                    onCompareClick = { onOpenCompare(ipo.id) },
                                    compactMode = uiState.compactCardsEnabled,
                                )
                                if (index == nativeAdInsertAfterIndex) {
                                    NativeAdSlot(
                                        topPaddingDp = 12,
                                        onAdImpression = onAdImpression,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    shareTargetIpo?.let { target ->
        ShareIpoBottomSheet(
            ipo = target,
            onDismiss = { shareTargetIpo = null },
        )
    }

    if (showBoardShareSheet) {
        val boardSummary = remember(uiState.filteredIpos) {
            buildBoardShareMessage(uiState.filteredIpos)
        }
        ShareSummaryBottomSheet(
            title = "Share Live IPOs",
            subtitle = "Share current IPO dates, price bands, issue sizes, and subscription via social apps.",
            subject = "IPO Guruji • Live IPO Summary",
            shareText = boardSummary,
            onDismiss = { showBoardShareSheet = false },
        )
    }
}

@Composable
private fun CurrentGroupSectionLabel(
    text: String,
    accentColor: Color,
    topPaddingDp: Int,
    tag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topPaddingDp.dp, bottom = 4.dp, start = 4.dp, end = 4.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(accentColor),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 0.8.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        )
    }
}

@Composable
private fun TimelineSegmentedToggle(
    selectedTab: BoardTimelineTab,
    onSelectTab: (BoardTimelineTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val marketColors = LocalMarketColors.current
    Surface(
        modifier = modifier.testTag("timeline_segmented_toggle"),
        shape = RoundedCornerShape(99.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, marketColors.border),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BoardTimelineTab.entries.forEach { tab ->
                val isSelected = selectedTab == tab
                val tag = when (tab) {
                    BoardTimelineTab.CURRENT -> "timeline_tab_current"
                    BoardTimelineTab.UPCOMING -> "timeline_tab_upcoming"
                    BoardTimelineTab.LISTED -> "timeline_tab_listed"
                }
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    border = if (isSelected) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                    } else {
                        null
                    },
                    shadowElevation = if (isSelected) 2.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .clickable { onSelectTab(tab) }
                        .testTag(tag),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                marketColors.mutedText
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarketPulseBanner(
    lastSyncedLabel: String,
    isDataDelayed: Boolean = false,
    isRefreshingCatalog: Boolean,
    marketPhase: IndiaMarketPhase = IndiaMarketPhase.CLOSED,
    onRefreshCatalog: () -> Unit,
    onOpenCompare: () -> Unit,
    onOpenRadar: () -> Unit,
    onOpenMarketWrap: () -> Unit = {},
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val compactSyncText = remember(lastSyncedLabel) {
        lastSyncedLabel
            .removePrefix("Last updated ")
            .removePrefix("Last Updated ")
            .trim()
            .ifBlank { lastSyncedLabel }
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Balanced 2-button quick action row: Compare | Live Sub
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = onOpenCompare,
                shape = RoundedCornerShape(11.dp),
                color = glass.cardFill,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(0.8.dp, marketColors.border),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("board_compare_ipos_button"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Balance,
                        contentDescription = "Open Compare IPOs",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Compare",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            Surface(
                onClick = onOpenRadar,
                shape = RoundedCornerShape(11.dp),
                color = glass.cardFill,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(0.8.dp, marketColors.border),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("open_radar_button"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(marketColors.liveAccent),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Live Sub",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Open Live Subscription Radar",
                        tint = marketColors.mutedText,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        // Quick-access Market Wrap pill with dynamic IST market session status badge
        val wrapBadgeBg = when (marketPhase) {
            IndiaMarketPhase.LIVE -> marketColors.bullishContainer
            IndiaMarketPhase.PRE_OPEN -> marketColors.smeContainer
            IndiaMarketPhase.EOD_RECAP -> MaterialTheme.colorScheme.primaryContainer
            IndiaMarketPhase.CLOSED -> glass.pillFill
        }
        val wrapBadgeFg = when (marketPhase) {
            IndiaMarketPhase.LIVE -> marketColors.bullish
            IndiaMarketPhase.PRE_OPEN -> marketColors.smeBadge
            IndiaMarketPhase.EOD_RECAP -> MaterialTheme.colorScheme.primary
            IndiaMarketPhase.CLOSED -> marketColors.mutedText
        }
        val wrapCardBorder = when (marketPhase) {
            IndiaMarketPhase.LIVE -> wrapBadgeFg.copy(alpha = 0.45f)
            IndiaMarketPhase.PRE_OPEN -> wrapBadgeFg.copy(alpha = 0.40f)
            IndiaMarketPhase.EOD_RECAP -> wrapBadgeFg.copy(alpha = 0.35f)
            IndiaMarketPhase.CLOSED -> marketColors.border
        }

        Surface(
            onClick = onOpenMarketWrap,
            shape = RoundedCornerShape(11.dp),
            color = glass.cardFill,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(0.8.dp, wrapCardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("board_market_wrap_button"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ShowChart,
                        contentDescription = "Open Market Wrap",
                        tint = wrapBadgeFg,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Market Wrap",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(wrapBadgeBg)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .testTag("market_wrap_status_badge"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (marketPhase.showLiveDot) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(wrapBadgeFg),
                            )
                        }
                        Text(
                            text = marketPhase.badgeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.4.sp,
                            ),
                            color = wrapBadgeFg,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    Text(
                        text = "• Indices & FII/DII",
                        style = MaterialTheme.typography.labelSmall,
                        color = marketColors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Open Market Wrap",
                    tint = marketColors.mutedText,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // Ultra-slim Last Sync strip (entire bar taps to refresh so no tall nested button inflates its height)
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = glass.cardFill,
            border = null,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onRefreshCatalog)
                .testTag("market_pulse_banner"),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VerifiedUser,
                            contentDescription = if (isDataDelayed) "Data may be delayed" else "Updated filings",
                            tint = if (isDataDelayed) marketColors.ctaGold else marketColors.bullish,
                            modifier = Modifier
                                .size(12.dp)
                                .testTag(if (isDataDelayed) "delayed_data_notice" else "verified_filings_badge"),
                        )
                        Text(
                            text = "Last Sync",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            fontWeight = FontWeight.SemiBold,
                            color = marketColors.mutedText,
                            maxLines = 1,
                        )
                        Text(
                            text = "• $compactSyncText",
                            style = MonoNumericStyle.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = if (isDataDelayed) {
                                marketColors.ctaGold
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .testTag("last_sync_datetime"),
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = marketColors.bullishContainer,
                        border = BorderStroke(0.8.dp, marketColors.bullish.copy(alpha = 0.4f)),
                        modifier = Modifier.testTag("refresh_catalog_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            if (isRefreshingCatalog) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(11.dp),
                                    strokeWidth = 1.5.dp,
                                    color = marketColors.bullish,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh IPO data",
                                    tint = marketColors.bullish,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                            Text(
                                text = if (isRefreshingCatalog) "Syncing" else "Sync",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                fontWeight = FontWeight.Medium,
                                color = marketColors.bullish,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IpoShimmerSkeletonCard(modifier: Modifier = Modifier) {
    val marketColors = LocalMarketColors.current
    val transition = rememberInfiniteTransition(label = "ipo_card_shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.62f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "shimmer_alpha",
    )
    val placeholderColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, marketColors.border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 64.dp, height = 40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(placeholderColor),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(width = 58.dp, height = 24.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(placeholderColor),
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 64.dp, height = 24.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(placeholderColor),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .height(18.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(placeholderColor),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.46f)
                    .height(13.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(placeholderColor),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(placeholderColor),
                    )
                }
            }
        }
    }
}

@Composable
private fun BoardSegmentFilterRow(
    selectedFilter: BoardFilter,
    mainboardCount: Int,
    smeCount: Int,
    onSelectFilter: (BoardFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassStyle.current
    val effectiveFilter = if (selectedFilter == BoardFilter.SME) BoardFilter.SME else BoardFilter.MAINBOARD
    val options = listOf(
        Triple(BoardFilter.MAINBOARD, "Mainboard" to mainboardCount, "board_filter_mainboard"),
        Triple(BoardFilter.SME, "SME" to smeCount, "board_filter_sme"),
    )
    Row(
        modifier = modifier
            .glassPanel(
                glass = glass,
                shape = RoundedCornerShape(14.dp),
                fillColor = glass.pillFill,
            )
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (filter, labelAndCount, tag) ->
            val (label, count) = labelAndCount
            val selected = effectiveFilter == filter
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    )
                    .clickable { onSelectFilter(filter) }
                    .padding(vertical = 7.dp, horizontal = 6.dp)
                    .testTag(tag),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(
                                if (selected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.14f)
                                },
                            )
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                            .testTag("${tag}_count"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

