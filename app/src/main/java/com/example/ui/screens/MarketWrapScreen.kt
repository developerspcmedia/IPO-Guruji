package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CloudOff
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.ads.NativeAdPlacement
import com.example.ads.NativeAdSlot
import com.example.data.model.MarketQuoteItem
import com.example.data.model.MarketWrapSnapshot
import com.example.ui.components.GlassCircleIconButton
import com.example.ui.components.glassPanel
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.viewmodel.MarketMoverTab
import com.example.ui.viewmodel.MarketUniverseFilter
import com.example.ui.viewmodel.MarketWrapUiState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketWrapScreen(
    uiState: MarketWrapUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectMoverTab: (MarketMoverTab) -> Unit,
    onSelectUniverse: (MarketUniverseFilter) -> Unit,
    onSelectSector: (String?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onAdImpression: () -> Unit = {},
    onOpenStockEvents: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val snapshot = uiState.snapshot
    val canRequestAds by ConsentManager.canRequestAds.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("market_wrap_screen"),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (canRequestAds) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .testTag("market_wrap_banner_ad_container"),
                ) {
                    AdBannerSlot(
                        placement = BannerAdPlacement.SECONDARY,
                        onAdImpression = onAdImpression,
                        slotTag = "market_wrap_banner_ad",
                        containerTag = "market_wrap_banner_ad_box",
                    )
                }
            }
        },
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
            // Top bar with Back arrow, title, session date pill, and Refresh action
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                    .testTag("market_wrap_top_bar"),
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
                        modifier = Modifier.testTag("market_wrap_back_button"),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Market Wrap",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val sessionText = snapshot?.sessionDate?.takeIf { it.isNotBlank() }
                        if (sessionText != null) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = glass.pillFill,
                                border = BorderStroke(0.7.dp, marketColors.border),
                                modifier = Modifier.testTag("market_wrap_session_pill"),
                            ) {
                                Text(
                                    text = "$sessionText IST",
                                    style = MonoNumericStyle.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = marketColors.mutedText,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }

                if (uiState.isRefreshing) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("market_wrap_refresh_button"),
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
                        contentDescription = "Refresh Market Wrap",
                        modifier = Modifier.testTag("market_wrap_refresh_button"),
                    )
                }
            }

            when {
                uiState.isLoading && snapshot == null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("market_wrap_loading"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = "Loading India Market Wrap…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = marketColors.mutedText,
                            )
                        }
                    }
                }

                snapshot == null && uiState.errorMessage != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp)
                            .testTag("market_wrap_error"),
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
                                text = "Couldn't load Market Wrap",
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
                                    .testTag("market_wrap_retry_button"),
                            ) {
                                Text("Retry")
                            }
                        }
                    }
                }

                snapshot != null -> {
                    MarketWrapContentBody(
                        snapshot = snapshot,
                        uiState = uiState,
                        canRequestAds = canRequestAds,
                        onRefresh = onRefresh,
                        onSelectMoverTab = onSelectMoverTab,
                        onSelectUniverse = onSelectUniverse,
                        onSelectSector = onSelectSector,
                        onSearchQueryChange = onSearchQueryChange,
                        onAdImpression = onAdImpression,
                        onOpenStockEvents = onOpenStockEvents,
                    )
                }
            }
        }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MarketWrapContentBody(
    snapshot: MarketWrapSnapshot,
    uiState: MarketWrapUiState,
    canRequestAds: Boolean,
    onRefresh: () -> Unit,
    onSelectMoverTab: (MarketMoverTab) -> Unit,
    onSelectUniverse: (MarketUniverseFilter) -> Unit,
    onSelectSector: (String?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onAdImpression: () -> Unit,
    onOpenStockEvents: () -> Unit,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val indicesList = remember(snapshot.benchmarks, snapshot.vix) {
        buildList {
            addAll(snapshot.benchmarks)
            snapshot.vix?.let { add(it) }
        }
    }

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("market_wrap_list"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (uiState.errorMessage != null) {
                item(key = "stale_error_banner") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = marketColors.bearishContainer,
                        border = BorderStroke(0.7.dp, marketColors.bearish.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Showing last fetched snapshot • ${uiState.errorMessage}",
                            style = MaterialTheme.typography.labelSmall,
                            color = marketColors.bearish,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            // Section 1: Horizontal Indices Strip (Benchmarks + India VIX)
            if (indicesList.isNotEmpty()) {
                item(key = "indices_strip") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("market_indices_row"),
                    ) {
                        items(
                            items = indicesList,
                            key = { "idx_${it.stableKey}" },
                        ) { quote ->
                            val isVix = quote.group.equals("vix", ignoreCase = true) ||
                                quote.name.contains("VIX", ignoreCase = true)
                            MarketIndexCard(item = quote, isVix = isVix)
                        }
                    }
                }
            }

            // Quick-access Stock Events Calendar card
            item(key = "stock_events_entry") {
                Surface(
                    onClick = onOpenStockEvents,
                    shape = RoundedCornerShape(14.dp),
                    color = glass.cardFill,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("stock_events_entry_card"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarMonth,
                                contentDescription = "Open Stock Events Calendar",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = "Stock Events Calendar",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Dividends, Splits, Bonus, Rights & Results",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = marketColors.mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Open Stock Events Calendar",
                            tint = marketColors.mutedText,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Section 2: FII/DII & Market Breadth Cards
            item(key = "fii_dii_breadth") {
                FiiDiiBreadthSection(
                    fiiDii = snapshot.fiiDii,
                    breadth = snapshot.breadth,
                )
            }

            // Section 3: Expandable Market Highlights
            if (snapshot.highlights.isNotEmpty()) {
                item(key = "market_highlights") {
                    ExpandableHighlightsCard(highlights = snapshot.highlights)
                }
            }

            // Policy-safe Native Ad separated by LazyColumn spacing between Highlights and Movers
            if (canRequestAds) {
                item(key = "market_wrap_native_ad") {
                    NativeAdSlot(
                        placement = NativeAdPlacement.PRIMARY,
                        topPaddingDp = 0,
                        onAdImpression = onAdImpression,
                        slotTag = "market_wrap_native_ad_slot",
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }

            // Section 4: Market Movers & Screener header + filters + search
            item(key = "movers_header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Market Movers & Screener",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground,
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("mover_tabs_row"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MarketMoverTab.entries.forEach { tab ->
                            FilterChip(
                                selected = uiState.selectedMoverTab == tab,
                                onClick = { onSelectMoverTab(tab) },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = glass.pillFill,
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("mover_tab_${tab.name.lowercase()}"),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("universe_filter_row"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MarketUniverseFilter.entries.forEach { universe ->
                            FilterChip(
                                selected = uiState.selectedUniverse == universe,
                                onClick = { onSelectUniverse(universe) },
                                label = {
                                    Text(
                                        text = universe.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                    )
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("universe_chip_${universe.name.lowercase()}"),
                            )
                        }
                        uiState.availableSectors.forEach { sector ->
                            FilterChip(
                                selected = uiState.selectedSector == sector,
                                onClick = { onSelectSector(sector) },
                                label = {
                                    Text(
                                        text = sector,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                    )
                                },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            )
                        }
                    }

                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        placeholder = { Text("Search stock, ticker or sector…") },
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
                            .testTag("market_wrap_search_input"),
                    )
                }
            }

            if (uiState.filteredStocks.isEmpty()) {
                item(key = "movers_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassPanel(
                                glass = glass,
                                shape = RoundedCornerShape(14.dp),
                                fillColor = glass.cardFill,
                            )
                            .padding(20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No stocks match the selected filters.",
                            style = MaterialTheme.typography.bodySmall,
                            color = marketColors.mutedText,
                        )
                    }
                }
            } else {
                items(
                    items = uiState.filteredStocks,
                    key = { "stk_${uiState.selectedMoverTab.name}_${it.stableKey}" },
                ) { stock ->
                    val distanceText = when (uiState.selectedMoverTab) {
                        MarketMoverTab.NEAR_52W_HIGH -> "52W High dist ${String.format(Locale.US, "%.2f%%", stock.dist52WHighPct)}"
                        MarketMoverTab.NEAR_52W_LOW -> "52W Low dist ${String.format(Locale.US, "+%.2f%%", stock.dist52WLowPct)}"
                        else -> null
                    }
                    StockMoverRow(
                        stock = stock,
                        showShockBadge = uiState.selectedMoverTab == MarketMoverTab.VOLUME_SHOCKERS,
                        show52WDistance = distanceText,
                    )
                }
            }

            // Section 5: Sectors & Macro Cues
            if (snapshot.sectors.isNotEmpty()) {
                item(key = "sectors_section") {
                    QuotePairGridSection(
                        title = "Sectoral Indices",
                        items = snapshot.sectors,
                        tag = "market_sectors_section",
                    )
                }
            }

            if (snapshot.macros.isNotEmpty()) {
                item(key = "macros_section") {
                    QuotePairGridSection(
                        title = "Global & Macro Cues",
                        items = snapshot.macros,
                        tag = "market_macros_section",
                    )
                }
            }

            item(key = "market_wrap_disclaimer") {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Data sourced from end-of-day exchange summaries for informational purposes only.",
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
private fun QuotePairGridSection(
    title: String,
    items: List<MarketQuoteItem>,
    tag: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
        )
        items.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CompactQuoteTile(
                    item = pair[0],
                    modifier = Modifier.weight(1f),
                )
                if (pair.size > 1) {
                    CompactQuoteTile(
                        item = pair[1],
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
