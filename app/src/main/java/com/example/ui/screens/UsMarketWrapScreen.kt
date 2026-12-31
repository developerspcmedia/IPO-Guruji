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
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.ui.components.GlassCircleIconButton
import com.example.ui.components.glassPanel
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.viewmodel.UsMarketIpoTab
import com.example.ui.viewmodel.UsMarketWrapUiState
import com.example.ui.viewmodel.UsMoverTab

/**
 * Unified Dark Glass USA Market Wrap & USA IPOs tab powered by
 * https://ipoguruji.org/wp-json/ipo-guruji/v1/us-market-wrap
 * with Cache-First Stale-While-Revalidate loading.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsMarketWrapScreen(
    uiState: UsMarketWrapUiState,
    onOpenMenu: () -> Unit,
    onRefresh: () -> Unit,
    onSelectMoverTab: (UsMoverTab) -> Unit,
    onSelectIpoTab: (UsMarketIpoTab) -> Unit,
    onAdImpression: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val snapshot = uiState.snapshot
    val canRequestAds by ConsentManager.canRequestAds.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("us_market_wrap_screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .weight(1f),
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                    .testTag("us_wrap_top_bar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassCircleIconButton(
                        onClick = onOpenMenu,
                        icon = Icons.Rounded.Menu,
                        contentDescription = "Open navigation menu",
                        modifier = Modifier.testTag("us_wrap_menu_button"),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "USA Markets & IPOs",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val session = snapshot?.sessionDate?.takeIf { it.isNotBlank() }
                        if (session != null) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = glass.pillFill,
                                border = BorderStroke(0.7.dp, marketColors.border),
                                modifier = Modifier.testTag("us_wrap_session_pill"),
                            ) {
                                Text(
                                    text = "US Session $session",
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
                            .testTag("us_wrap_refresh_button"),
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
                        contentDescription = "Refresh USA Market Wrap",
                        modifier = Modifier.testTag("us_wrap_refresh_button"),
                    )
                }
            }

            when {
                uiState.isLoading && snapshot == null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("us_wrap_loading"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = "Loading USA Market Wrap…",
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
                            .testTag("us_wrap_error"),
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
                                text = "Couldn't load USA Market Wrap",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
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
                                    .testTag("us_wrap_retry_button"),
                            ) {
                                Text("Retry")
                            }
                        }
                    }
                }

                snapshot != null -> {
                    PullToRefreshBox(
                        isRefreshing = uiState.isRefreshing,
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("us_wrap_list"),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 4.dp,
                                bottom = 24.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            if (uiState.errorMessage != null) {
                                item(key = "us_wrap_stale_banner") {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = marketColors.bearishContainer,
                                        border = BorderStroke(0.7.dp, marketColors.bearish.copy(alpha = 0.4f)),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = "Showing cached snapshot • ${uiState.errorMessage}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = marketColors.bearish,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        )
                                    }
                                }
                            }

                            // 1. USA Hero Pulse Cards (2x2 Grid)
                            item(key = "us_hero_pulse") {
                                UsHeroPulseGrid(
                                    benchmarks = snapshot.benchmarks,
                                    vix = snapshot.vix,
                                    breadth = snapshot.breadth,
                                )
                            }

                            // 2. Session Recap & Breadth Bar
                            item(key = "us_session_recap") {
                                UsRecapAndBreadthCard(
                                    highlights = snapshot.highlights,
                                    breadth = snapshot.breadth,
                                )
                            }

                            // 3. USA Rates & Macros Row/Grid
                            if (snapshot.macros.isNotEmpty()) {
                                item(key = "us_rates_macros") {
                                    UsMacrosGridSection(macros = snapshot.macros)
                                }
                            }

                            // 4. USA Top Movers (Tabbed)
                            item(key = "us_movers_header") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "USA Top Movers",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                    UsMoverTabsRow(
                                        selectedTab = uiState.selectedMoverTab,
                                        onSelectTab = onSelectMoverTab,
                                    )
                                }
                            }

                            if (uiState.activeMovers.isEmpty()) {
                                item(key = "us_movers_empty") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .glassPanel(glass = glass, shape = RoundedCornerShape(14.dp), fillColor = glass.cardFill)
                                            .padding(18.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "No movers available for this tab right now.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = marketColors.mutedText,
                                        )
                                    }
                                }
                            } else {
                                items(
                                    items = uiState.activeMovers,
                                    key = { "us_mv_${uiState.selectedMoverTab.name}_${it.stableKey}" },
                                ) { stock ->
                                    UsStockMoverRow(stock = stock)
                                }
                            }

                            // Policy-safe AdMob banner cleanly placed between Movers and Sector ETFs
                            if (canRequestAds) {
                                item(key = "us_wrap_mid_banner_ad") {
                                    AdBannerSlot(
                                        placement = BannerAdPlacement.SECONDARY,
                                        onAdImpression = onAdImpression,
                                        topPaddingWhenLoadedDp = 4,
                                        roundedCardStyle = true,
                                        slotTag = "us_wrap_banner_ad",
                                        containerTag = "us_wrap_banner_ad_container",
                                    )
                                }
                            }

                            // 5. USA Sector ETFs (Ranked performance bars)
                            if (snapshot.sectors.isNotEmpty()) {
                                item(key = "us_sector_etfs") {
                                    UsSectorEtfBarsSection(sectors = snapshot.sectors)
                                }
                            }

                            // 6. USA IPOs (Switcher tabs + INR approx price)
                            item(key = "us_ipos_header") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "USA IPOs",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                    UsMarketIpoTabsRow(
                                        selectedTab = uiState.selectedIpoTab,
                                        pricedCount = snapshot.usIpos.priced.size,
                                        upcomingCount = snapshot.usIpos.upcoming.size,
                                        filedCount = snapshot.usIpos.filed.size,
                                        onSelectTab = onSelectIpoTab,
                                    )
                                }
                            }

                            if (uiState.activeIpos.isEmpty()) {
                                item(key = "us_ipos_empty") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .glassPanel(glass = glass, shape = RoundedCornerShape(14.dp), fillColor = glass.cardFill)
                                            .padding(18.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "No ${uiState.selectedIpoTab.label} USA IPOs reported in this snapshot.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = marketColors.mutedText,
                                        )
                                    }
                                }
                            } else {
                                items(
                                    items = uiState.activeIpos,
                                    key = { "us_ipo_${uiState.selectedIpoTab.name}_${it.stableKey}" },
                                ) { item ->
                                    UsMarketIpoCard(
                                        item = item,
                                        usdInrRate = uiState.usdInrRate,
                                    )
                                }
                            }

                            item(key = "us_wrap_disclaimer") {
                                Text(
                                    text = "Market wrap data cached from ipoguruji.org for informational purposes only.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = marketColors.mutedText,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
