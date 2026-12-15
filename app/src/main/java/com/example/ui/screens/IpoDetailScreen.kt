package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.ads.AdBannerSlot
import com.example.ads.BannerAdPlacement
import com.example.data.model.BoardType
import com.example.data.model.IpoDateUtils
import com.example.data.model.IpoEntity
import com.example.ui.components.FinancialBarChart
import com.example.ui.components.GlassCircleIconButton
import com.example.ui.components.ShareIpoBottomSheet
import com.example.ui.components.formatCompactApps
import com.example.ui.components.formatCount
import com.example.ui.components.formatCrores
import com.example.ui.components.formatRupees
import com.example.ui.components.formatSubX
import com.example.ui.components.glassBorderStroke
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.viewmodel.DetailTab
import com.example.ui.viewmodel.IpoAiUiState
import com.example.ui.viewmodel.SubscriptionSyncUiState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IpoDetailScreen(
    ipo: IpoEntity?,
    selectedTab: DetailTab,
    onSelectTab: (DetailTab) -> Unit,
    onBack: () -> Unit,
    onUpdateLots: (Int) -> Unit,
    onAdImpression: () -> Unit,
    modifier: Modifier = Modifier,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onTrackAllotment: (String) -> Unit = {},
    isDay3ReminderEnabled: Boolean = false,
    onToggleDay3Reminder: (Boolean) -> Unit = {},
    onCompareIpo: (String) -> Unit = {},
    isLoading: Boolean = false,
    subscriptionSyncState: SubscriptionSyncUiState = SubscriptionSyncUiState(),
    onRefreshSubscription: () -> Unit = onRefresh,
    aiState: IpoAiUiState = IpoAiUiState.Idle,
    onAskIpoAi: (String?) -> Unit = {},
    onClearAiResponse: () -> Unit = {},
    nowMs: Long = System.currentTimeMillis(),
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val marketColors = LocalMarketColors.current
    var showShareSheet by remember { mutableStateOf(false) }
    var showCheckAllotmentSheet by remember { mutableStateOf(false) }
    var allotmentFabHeightPx by remember { mutableIntStateOf(0) }
    val detailListState = rememberLazyListState()
    val isAllotmentFabExpanded by remember {
        derivedStateOf {
            detailListState.firstVisibleItemIndex == 0 && detailListState.firstVisibleItemScrollOffset == 0
        }
    }
    val bottomFabClearanceDp = remember(allotmentFabHeightPx, density) {
        val measuredFabDp = if (allotmentFabHeightPx > 0) {
            with(density) { allotmentFabHeightPx.toDp() }
        } else {
            56.dp
        }
        measuredFabDp + 16.dp + 16.dp
    }

    val isListingDateArrived = ipo != null && IpoDateUtils.isListingDateArrived(
        listingDate = ipo.listingDate,
        closeDate = ipo.closeDate,
        status = ipo.status,
        referenceTimeMs = nowMs,
    )
    val showCheckAllotmentAction = ipo != null && IpoDateUtils.isAllotmentCheckAvailable(
        ipo = ipo,
        referenceTimeMs = nowMs,
    )

    val openAllotmentPortal: () -> Unit = {
        ipo?.let { target ->
            val url = target.registrarUrl.trim()
            if (isValidHttpsRegistrarUrl(url)) {
                openExternalUrl(context, url)
            }
        }
    }

    val openVerifyExchangeWeb: () -> Unit = {
        val url = if (ipo?.boardType == BoardType.SME) {
            "https://www.chittorgarh.com/report/sme-ipo-subscription-status-live-bidding-bse-nse/22/"
        } else {
            "https://www.nseindia.com/market-data/all-upcoming-issues-ipo"
        }
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    val openVerifySubscriptionWeb: () -> Unit = {
        val url = if (ipo?.boardType == BoardType.SME) {
            "https://www.chittorgarh.com/report/sme-ipo-subscription-status-live-bidding-bse-nse/22/"
        } else {
            "https://www.chittorgarh.com/report/ipo-subscription-status-live-bidding-data-bse-nse/21/"
        }
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    val glass = LocalGlassStyle.current

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = ipo?.let { "${it.companyName} IPO" } ?: "IPO Report",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (ipo != null) {
                            Text(
                                text = "${ipo.exchange} • ${ipo.sector}",
                                style = MaterialTheme.typography.bodySmall,
                                color = marketColors.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                navigationIcon = {
                    GlassCircleIconButton(
                        onClick = onBack,
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Navigate back",
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .testTag("detail_back_button"),
                    )
                },
                actions = {
                    if (ipo != null) {
                        if (isRefreshing) {
                            IconButton(
                                onClick = onRefresh,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("detail_refresh_button"),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                            }
                        } else {
                            GlassCircleIconButton(
                                onClick = onRefresh,
                                icon = Icons.Rounded.Refresh,
                                contentDescription = "Refresh IPO details",
                                modifier = Modifier.testTag("detail_refresh_button"),
                            )
                        }

                        GlassCircleIconButton(
                            onClick = { showShareSheet = true },
                            icon = Icons.Outlined.Share,
                            contentDescription = "Share IPO summary",
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .testTag("detail_share_button"),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                ),
            )
        },
        floatingActionButton = {
            if (ipo != null && showCheckAllotmentAction) {
                val isAllotmentPhase = IpoDateUtils.isInAllotmentPhase(
                    closeDate = ipo.closeDate,
                    listingDate = ipo.listingDate,
                    status = ipo.status,
                    referenceTimeMs = nowMs,
                )
                ExtendedFloatingActionButton(
                    onClick = { showCheckAllotmentSheet = true },
                    expanded = isAllotmentFabExpanded,
                    icon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.FactCheck,
                            contentDescription = "Check ${ipo.companyName} IPO allotment",
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    text = {
                        Text(
                            text = "Check Allotment",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    containerColor = if (isAllotmentPhase) {
                        marketColors.bullish
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    contentColor = if (isAllotmentPhase) {
                        Color.White
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    shape = RoundedCornerShape(99.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .onSizeChanged { size -> allotmentFabHeightPx = size.height }
                        .testTag("detail_check_allotment_fab"),
                )
            }
        },
        bottomBar = {
            Column(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
                AdBannerSlot(onAdImpression = onAdImpression)
            }
        },
    ) { innerPadding ->
        if (ipo == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.testTag("detail_loading_indicator"))
                } else {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = glass.cardFill,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = glassBorderStroke(glass = glass, width = 1.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 420.dp)
                            .testTag("detail_unavailable_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp),
                            )
                            Text(
                                text = "IPO Report Unavailable",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "This IPO entry may have been updated or removed during the latest verified sync.",
                                style = MaterialTheme.typography.bodySmall,
                                color = marketColors.mutedText,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = onRefresh,
                                    modifier = Modifier.testTag("detail_unavailable_refresh_btn"),
                                ) {
                                    Text("Sync Latest")
                                }
                                OutlinedButton(
                                    onClick = onBack,
                                    modifier = Modifier.testTag("detail_unavailable_back_btn"),
                                ) {
                                    Text("Back to IPOs")
                                }
                            }
                        }
                    }
                }
            }
            return@Scaffold
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                state = detailListState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .testTag("detail_lazy_column"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = if (showCheckAllotmentAction) bottomFabClearanceDp else 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 1. Compact Hero Header (Logo, Board/Status, Offer Date, Offer Price & Lot Size)
                item(key = "hero_card") {
                    DetailHeroSummaryCard(
                        ipo = ipo,
                        isRefreshing = isRefreshing,
                        onRefresh = onRefresh,
                        onShareIpo = { showShareSheet = true },
                        onVerifyOnline = openVerifyExchangeWeb,
                        nowMs = nowMs,
                    )
                }

                // 1a. Required public-data note on the IPO detail screen
                item(key = "public_data_note") {
                    PublicDataNoticeBanner()
                }

                // 1b. Official Issue & Listing Price Summary (shown for Listed IPOs)
                item(key = "official_listing_summary_top") {
                    OfficialListingSummaryStrip(ipo = ipo)
                }

                // 2. IPO Schedule Dates right at the beginning (Open -> Close -> Allotment -> Listing)
                item(key = "ipo_schedule_top") {
                    IpoScheduleTimelineCard(ipo = ipo, nowMs = nowMs)
                }

                // 2. Detail Section Filter Tabs (directly below IPO Schedule)
                item(key = "detail_tabs") {
                    DetailTabSwitcher(
                        selectedTab = selectedTab,
                        onSelectTab = onSelectTab,
                    )
                }

                when (selectedTab) {
                    DetailTab.ALL -> {
                        item(key = "ipo_details_breakdown") {
                            IpoDetailsBreakdownCard(ipo = ipo)
                        }
                        item(key = "fresh_vs_ofs") {
                            FreshVsOfsVisualBarCard(ipo = ipo)
                        }
                        item(key = "live_subscription") {
                            LiveSubscriptionCard(
                                ipo = ipo,
                                isRefreshingSubscription = subscriptionSyncState.isRefreshing,
                                subscriptionStatusMessage = subscriptionSyncState.statusMessage,
                                subscriptionSyncLabel = subscriptionSyncState.lastSyncedLabel,
                                subscriptionSourceStatuses = subscriptionSyncState.sourceStatusesLabel,
                                isAutoPollingActive = subscriptionSyncState.isAutoPollingActive,
                                onRefreshSubscription = onRefreshSubscription,
                                onVerifySubscriptionOnline = openVerifySubscriptionWeb,
                            )
                        }
                        item(key = "app_breakup") {
                            ApplicationBreakupCard(ipo = ipo)
                        }
                        // Retail, S-HNI & Big HNI Lot Size + Auto-hiding Middle Mobile Banner Ad (0dp gap when unfilled)
                        item(key = "category_lot_tiers_and_middle_ad") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                CategoryLotTiersCard(
                                    ipo = ipo,
                                    onApplyLots = onUpdateLots,
                                )
                                AdBannerSlot(
                                    placement = BannerAdPlacement.SECONDARY,
                                    onAdImpression = onAdImpression,
                                    topPaddingWhenLoadedDp = 14,
                                    roundedCardStyle = true,
                                    slotTag = "detail_middle_banner_slot",
                                    containerTag = "detail_middle_banner_container",
                                )
                            }
                        }
                        if (!isListingDateArrived) {
                            item(key = "anchor_investors") {
                                AnchorInvestorsCard(ipo = ipo)
                            }
                            item(key = "offer_documents") {
                                OfferDocumentsCard(
                                    ipo = ipo,
                                    onOpenUrl = { url ->
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                    },
                                )
                            }
                        }
                        if (BuildConfig.AI_SUMMARY_ENABLED) {
                            item(key = "ai_ipo_analyst") {
                                IpoAiInsightCard(
                                    ipo = ipo,
                                    aiState = aiState,
                                    onAskQuestion = onAskIpoAi,
                                    onClearResponse = onClearAiResponse,
                                )
                            }
                        }
                        item(key = "ipo_track_allotment_cta") {
                            InstantAllotmentAlertCard(
                                onClick = { onTrackAllotment(ipo.id) },
                            )
                        }
                        item(key = "smart_ipo_alerts") {
                            SmartIpoAlertsCard(
                                ipo = ipo,
                                isDay3ReminderEnabled = isDay3ReminderEnabled,
                                onToggleDay3Reminder = onToggleDay3Reminder,
                                onCompareIpo = { onCompareIpo(ipo.id) },
                            )
                        }
                        item(key = "allotment_odds") {
                            AllotmentProbabilityCard(ipo = ipo)
                        }
                        item(key = "lot_calculator") {
                            LotCalculatorCard(
                                ipo = ipo,
                                onUpdateLots = onUpdateLots,
                            )
                        }
                        item(key = "val_ratios") {
                            ValuationRatiosCard(ipo = ipo)
                        }
                        item(key = "fin_chart") {
                            FinancialChartCard(ipo = ipo)
                        }
                        item(key = "fin_table") {
                            FinancialStatementTableCard(ipo = ipo)
                        }
                        item(key = "company_overview") {
                            CompanyOverviewCard(ipo = ipo)
                        }
                        item(key = "know_before_investing") {
                            KnowBeforeInvestingCard(ipo = ipo)
                        }
                        item(key = "registrar") {
                            RegistrarContactDetailsCard(
                                ipo = ipo,
                                onOpenAllotmentPortal = openAllotmentPortal,
                                isListed = isListingDateArrived,
                                nowMs = nowMs,
                            )
                        }
                        item(key = "disclaimer") {
                            IpoDisclaimerCard()
                        }
                    }

                    DetailTab.OVERVIEW -> {
                        if (BuildConfig.AI_SUMMARY_ENABLED) {
                            item(key = "ai_ipo_analyst") {
                                IpoAiInsightCard(
                                    ipo = ipo,
                                    aiState = aiState,
                                    onAskQuestion = onAskIpoAi,
                                    onClearResponse = onClearAiResponse,
                                )
                            }
                        }
                        item(key = "ipo_details_breakdown") {
                            IpoDetailsBreakdownCard(ipo = ipo)
                        }
                        item(key = "fresh_vs_ofs") {
                            FreshVsOfsVisualBarCard(ipo = ipo)
                        }
                        item(key = "category_lot_tiers_and_middle_ad") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                CategoryLotTiersCard(
                                    ipo = ipo,
                                    onApplyLots = onUpdateLots,
                                )
                                AdBannerSlot(
                                    placement = BannerAdPlacement.SECONDARY,
                                    onAdImpression = onAdImpression,
                                    topPaddingWhenLoadedDp = 14,
                                    roundedCardStyle = true,
                                    slotTag = "detail_middle_banner_slot",
                                    containerTag = "detail_middle_banner_container",
                                )
                            }
                        }
                        item(key = "ipo_track_allotment_cta") {
                            InstantAllotmentAlertCard(
                                onClick = { onTrackAllotment(ipo.id) },
                            )
                        }
                        item(key = "smart_ipo_alerts") {
                            SmartIpoAlertsCard(
                                ipo = ipo,
                                isDay3ReminderEnabled = isDay3ReminderEnabled,
                                onToggleDay3Reminder = onToggleDay3Reminder,
                                onCompareIpo = { onCompareIpo(ipo.id) },
                            )
                        }
                        item(key = "lot_calculator") {
                            LotCalculatorCard(
                                ipo = ipo,
                                onUpdateLots = onUpdateLots,
                            )
                        }
                        item(key = "company_overview") {
                            CompanyOverviewCard(ipo = ipo)
                        }
                        item(key = "registrar") {
                            RegistrarContactDetailsCard(
                                ipo = ipo,
                                onOpenAllotmentPortal = openAllotmentPortal,
                                isListed = isListingDateArrived,
                                nowMs = nowMs,
                            )
                        }
                        item(key = "disclaimer") {
                            IpoDisclaimerCard()
                        }
                    }

                    DetailTab.SUBSCRIPTION -> {
                        item(key = "live_subscription") {
                            LiveSubscriptionCard(
                                ipo = ipo,
                                initiallyExpandedBars = true,
                                isRefreshingSubscription = subscriptionSyncState.isRefreshing,
                                subscriptionStatusMessage = subscriptionSyncState.statusMessage,
                                subscriptionSyncLabel = subscriptionSyncState.lastSyncedLabel,
                                subscriptionSourceStatuses = subscriptionSyncState.sourceStatusesLabel,
                                isAutoPollingActive = subscriptionSyncState.isAutoPollingActive,
                                onRefreshSubscription = onRefreshSubscription,
                                onVerifySubscriptionOnline = openVerifySubscriptionWeb,
                            )
                        }
                        item(key = "app_breakup_and_middle_ad") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                ApplicationBreakupCard(ipo = ipo)
                                AdBannerSlot(
                                    placement = BannerAdPlacement.SECONDARY,
                                    onAdImpression = onAdImpression,
                                    topPaddingWhenLoadedDp = 14,
                                    roundedCardStyle = true,
                                    slotTag = "detail_middle_banner_slot",
                                    containerTag = "detail_middle_banner_container",
                                )
                            }
                        }
                        item(key = "allotment_odds") {
                            AllotmentProbabilityCard(ipo = ipo)
                        }
                    }

                    DetailTab.FINANCIALS -> {
                        item(key = "fin_chart") {
                            FinancialChartCard(ipo = ipo)
                        }
                        item(key = "fin_table_and_middle_ad") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                FinancialStatementTableCard(ipo = ipo)
                                AdBannerSlot(
                                    placement = BannerAdPlacement.SECONDARY,
                                    onAdImpression = onAdImpression,
                                    topPaddingWhenLoadedDp = 14,
                                    roundedCardStyle = true,
                                    slotTag = "detail_middle_banner_slot",
                                    containerTag = "detail_middle_banner_container",
                                )
                            }
                        }
                        item(key = "val_ratios") {
                            ValuationRatiosCard(ipo = ipo)
                        }
                        item(key = "know_before_investing") {
                            KnowBeforeInvestingCard(ipo = ipo)
                        }
                        item(key = "disclaimer") {
                            IpoDisclaimerCard()
                        }
                    }
                }
            }
        }
    }

    if (showShareSheet && ipo != null) {
        ShareIpoBottomSheet(
            ipo = ipo,
            onDismiss = { showShareSheet = false },
        )
    }

    if (showCheckAllotmentSheet && ipo != null && showCheckAllotmentAction) {
        val isAllotmentPhase = IpoDateUtils.isInAllotmentPhase(
            closeDate = ipo.closeDate,
            listingDate = ipo.listingDate,
            status = ipo.status,
            referenceTimeMs = nowMs,
        )
        val isListed = isListingDateArrived
        val phaseNote = when {
            isAllotmentPhase -> "Allotment Phase • Expected on ${ipo.allotmentDate}"
            isListed -> "Allotment Finalized • Listed on ${ipo.listingDate}"
            else -> "Allotment Date: ${ipo.allotmentDate} • Listing: ${ipo.listingDate}"
        }
        val checkSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCheckAllotmentSheet = false },
            sheetState = checkSheetState,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = glass.sheetFill,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
                    .testTag("detail_check_allotment_sheet"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Check ${ipo.companyName} Allotment",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = phaseNote,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = if (isAllotmentPhase) marketColors.bullish else marketColors.mutedText,
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(0.8.dp, marketColors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "OFFICIAL REGISTRAR",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = marketColors.mutedText,
                        )
                        Text(
                            text = ipo.registrarName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Keep your 10-digit PAN, Application No., or DP/Client ID ready to check status instantly.",
                            style = MaterialTheme.typography.bodySmall,
                            color = marketColors.mutedText,
                        )
                    }
                }

                Button(
                    onClick = {
                        showCheckAllotmentSheet = false
                        openAllotmentPortal()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("detail_check_allotment_registrar_btn"),
                ) {
                    Text(
                        text = "Check Status on Registrar Portal",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }

                OutlinedButton(
                    onClick = {
                        showCheckAllotmentSheet = false
                        onTrackAllotment(ipo.id)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("detail_check_allotment_tracker_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Use Saved PAN & Auto-Alert Tracker",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailTabSwitcher(
    selectedTab: DetailTab,
    onSelectTab: (DetailTab) -> Unit,
) {
    val glass = LocalGlassStyle.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("detail_tab_switcher"),
        shape = RoundedCornerShape(99.dp),
        color = glass.pillFill,
        border = glassBorderStroke(glass = glass, width = 1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DetailTab.entries.forEach { tab ->
                val selected = selectedTab == tab
                val selectedBg = if (glass.isDark) {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } else {
                    glass.elevatedFill
                }
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = if (selected) selectedBg else Color.Transparent,
                    border = if (selected) {
                        if (glass.isDark) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        } else {
                            glassBorderStroke(glass = glass, width = 0.85.dp)
                        }
                    } else {
                        null
                    },
                    shadowElevation = if (selected && !glass.isDark && !glass.isGlass) 2.dp else 0.dp,
                    modifier = Modifier
                        .weight(if (tab == DetailTab.ALL) 0.72f else if (tab == DetailTab.SUBSCRIPTION) 1.24f else 1.02f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .clickable { onSelectTab(tab) }
                        .testTag("detail_tab_${tab.name.lowercase()}"),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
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
}

@Composable
private fun InstantAllotmentAlertCard(
    onClick: () -> Unit,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = glass.cardFill,
        border = glassBorderStroke(
            glass = glass,
            width = 1.dp,
            accentTint = MaterialTheme.colorScheme.primary,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("detail_track_allotment_btn"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Get Instant Allotment Alert",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "PAN profiles are saved only on your device. When you check allotment, your PAN is sent to the IPO registrar's website to fetch the result.",
                    style = MaterialTheme.typography.labelSmall,
                    color = marketColors.mutedText,
                )
            }
            Text(
                text = "Setup →",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun CategoryLotTiersCard(
    ipo: IpoEntity,
    onApplyLots: (Int) -> Unit,
) {
    val marketColors = LocalMarketColors.current
    val tiers = remember(ipo.id, ipo.lotSize, ipo.priceHigh, ipo.boardType) {
        ipo.categoryLotTiers
            .filter { it.id == "retail_min" || it.id == "shni_min" || it.id == "bhni_min" }
            .map { tier ->
                when (tier.id) {
                    "retail_min" -> tier.copy(categoryLabel = "Retail", limitHint = "≤ ₹2 Lakh")
                    "shni_min" -> tier.copy(categoryLabel = "S-HNI", limitHint = "> ₹2 Lakh")
                    "bhni_min" -> tier.copy(categoryLabel = "Big HNI", limitHint = "> ₹10 Lakh")
                    else -> tier
                }
            }
    }
    val isSme = ipo.boardType == BoardType.SME

    SectionCard(title = "Retail, S-HNI & Big HNI Lot Size") {
        Text(
            text = if (ipo.priceHigh > 0) {
                "Application lot size, shares, and total amount at upper cut-off ₹${ipo.priceHigh}. Tap any category to load into the calculator."
            } else {
                "Application lot size, shares, and total amount (Price band TBA). Tap any category to load into the calculator."
            },
            style = MaterialTheme.typography.bodySmall,
            color = marketColors.mutedText,
        )
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ParticipantBucketChip(
                title = "Retail (RII)",
                quota = if (isSme) "35%–50%" else "~35% Quota",
                cap = "Up to ₹2L",
                modifier = Modifier.weight(1f),
            )
            ParticipantBucketChip(
                title = "S-HNI",
                quota = "1/3rd NII",
                cap = "₹2L – ₹10L",
                modifier = Modifier.weight(1f),
            )
            ParticipantBucketChip(
                title = "Big HNI",
                quota = "2/3rd NII",
                cap = "> ₹10 Lakh",
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("category_lot_table"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TableHeaderCell("Category", Modifier.weight(1.45f))
            TableHeaderCell("Lots", Modifier.weight(0.65f), TextAlign.End)
            TableHeaderCell("Shares", Modifier.weight(0.9f), TextAlign.End)
            TableHeaderCell("Amount", Modifier.weight(1.2f), TextAlign.End)
        }
        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(color = marketColors.border)

        tiers.forEachIndexed { idx, tier ->
            val isSelected = ipo.userLots == tier.lots
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            Color.Transparent
                        },
                    )
                    .clickable { onApplyLots(tier.lots) }
                    .testTag("lot_tier_${tier.id}")
                    .padding(horizontal = 4.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1.45f)) {
                    Text(
                        text = tier.categoryLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = tier.limitHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = marketColors.mutedText,
                    )
                }
                Text(
                    text = "${tier.lots}",
                    style = MonoNumericStyle.copy(
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    textAlign = TextAlign.End,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(0.65f),
                )
                Text(
                    text = formatCount(tier.shares),
                    style = MonoNumericStyle.copy(
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        fontWeight = FontWeight.Medium,
                    ),
                    textAlign = TextAlign.End,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(0.9f),
                )
                Text(
                    text = formatRupees(tier.totalAmount),
                    style = MonoNumericStyle.copy(
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        fontWeight = FontWeight.Bold,
                    ),
                    textAlign = TextAlign.End,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1.2f),
                )
            }
            if (idx < tiers.lastIndex) {
                HorizontalDivider(color = marketColors.border.copy(alpha = 0.5f), thickness = 0.6.dp)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(16.dp)
                        .padding(top = 2.dp),
                )
                Text(
                    text = "Retail bids start at 1 lot (${ipo.lotSize} shares, ${formatRupees(ipo.minInvestment)}). S-HNI starts at ${ipo.sHniMinLots} lots (> ₹2L) and Big HNI starts at ${ipo.bHniMinLots} lots (> ₹10L).",
                    style = MaterialTheme.typography.bodySmall,
                    color = marketColors.mutedText,
                )
            }
        }
    }
}

@Composable
private fun ParticipantBucketChip(
    title: String,
    quota: String,
    cap: String,
    modifier: Modifier = Modifier,
) {
    val marketColors = LocalMarketColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = cap,
                style = MonoNumericStyle.copy(
                    fontSize = MaterialTheme.typography.labelSmall.fontSize,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
            Text(
                text = quota,
                style = MaterialTheme.typography.labelSmall,
                color = marketColors.mutedText,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun LotCalculatorCard(
    ipo: IpoEntity,
    onUpdateLots: (Int) -> Unit,
) {
    val marketColors = LocalMarketColors.current
    val totalShares = ipo.lotSize * ipo.userLots
    val totalCapital = ipo.minInvestment * ipo.userLots
    val activeCategory = when {
        totalCapital <= 200_000 -> "Retail (RII)"
        totalCapital <= 1_000_000 -> "Small HNI (S-HNI)"
        else -> "Big HNI (B-HNI)"
    }
    val presets = listOf(
        "Retail Min" to 1,
        "Retail Max" to ipo.retailMaxLots,
        "S-HNI Min" to ipo.sHniMinLots,
        "Big HNI" to ipo.bHniMinLots,
    )

    SectionCard(title = "Lot & Investment Calculator") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Application Lots",
                        style = MaterialTheme.typography.bodySmall,
                        color = marketColors.mutedText,
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = activeCategory,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${ipo.userLots} Lot${if (ipo.userLots > 1) "s" else ""} (${formatCount(totalShares)} shares)",
                    style = MonoNumericStyle.copy(
                        fontSize = MaterialTheme.typography.titleMedium.fontSize,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { onUpdateLots(ipo.userLots - 1) },
                    enabled = ipo.userLots > 1,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("lot_decrement_button"),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease lots")
                }
                OutlinedButton(
                    onClick = { onUpdateLots(ipo.userLots + 1) },
                    enabled = ipo.userLots < 200,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("lot_increment_button"),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Increase lots")
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(presets) { (label, presetLots) ->
                val selected = ipo.userLots == presetLots
                FilterChip(
                    selected = selected,
                    onClick = { onUpdateLots(presetLots) },
                    modifier = Modifier.testTag("lot_preset_${label.lowercase().replace(" ", "_")}"),
                    label = {
                        Text(
                            text = "$label ($presetLots)",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = marketColors.border,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = marketColors.border, thickness = 0.8.dp)
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "Capital Required",
                    style = MaterialTheme.typography.bodySmall,
                    color = marketColors.mutedText,
                )
                Text(
                    text = formatRupees(totalCapital),
                    style = MonoNumericStyle.copy(
                        fontSize = MaterialTheme.typography.titleLarge.fontSize,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Cut-Off Price",
                    style = MaterialTheme.typography.bodySmall,
                    color = marketColors.mutedText,
                )
                Text(
                    text = if (ipo.priceHigh > 0) formatRupees(ipo.priceHigh) else "Price band TBA",
                    style = MonoNumericStyle.copy(
                        fontSize = MaterialTheme.typography.titleLarge.fontSize,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

private val OVERVIEW_NSE_WORD_REGEX = Regex("""\bNSE\b""", RegexOption.IGNORE_CASE)

internal fun resolveBusinessOverviewDisplayText(rawOverview: String): String? {
    val trimmed = rawOverview.trim()
    if (trimmed.isBlank()) return null
    if (trimmed.contains("tracked via", ignoreCase = true)) return null
    if (trimmed.contains("investorgain", ignoreCase = true)) return null
    if (OVERVIEW_NSE_WORD_REGEX.containsMatchIn(trimmed)) return null
    return trimmed
}

@Composable
internal fun CompanyOverviewCard(ipo: IpoEntity) {
    val resolvedOverview = remember(ipo.overview) {
        resolveBusinessOverviewDisplayText(ipo.overview)
    }
    val visibleObjects = remember(ipo.objectsOfIssue) {
        ipo.objectsOfIssue.mapNotNull { resolveBusinessOverviewDisplayText(it) }
    }
    SectionCard(
        title = "Business Overview & Objects",
        modifier = Modifier
            .fillMaxWidth()
            .testTag("business_overview_card"),
    ) {
        val overviewText = resolvedOverview ?: stringResource(R.string.business_overview_unavailable)
        val overviewColor = if (resolvedOverview != null) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
        Text(
            text = overviewText,
            style = MaterialTheme.typography.bodyMedium,
            color = overviewColor,
            modifier = Modifier.testTag("business_overview_text"),
        )
        if (visibleObjects.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "ISSUE OBJECTIVE(S)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            visibleObjects.forEachIndexed { idx, obj ->
                Row(
                    modifier = Modifier.padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "${idx + 1}.",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(text = obj, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
internal fun ApplicationBreakupCard(ipo: IpoEntity) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val rows = ipo.applicationWiseBreakup
    val hasLiveCounts = ipo.hasLiveApplicationCounts

    Column(modifier = Modifier.fillMaxWidth()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("application_breakup_card"),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = glass.cardFill,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            border = glassBorderStroke(glass = glass, width = 1.dp),
            elevation = CardDefaults.cardElevation(
                defaultElevation = if (glass.isDark || glass.isGlass) 0.dp else 1.5.dp,
            ),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Application-Wise Breakup",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("application_breakup_title"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = if (hasLiveCounts) {
                            marketColors.bullishContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.testTag("application_breakup_source_badge"),
                    ) {
                        Text(
                            text = if (hasLiveCounts) "LIVE EXCHANGE" else "ESTIMATED",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Normal,
                            color = if (hasLiveCounts) {
                                marketColors.bullish
                            } else {
                                marketColors.mutedText
                            },
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (hasLiveCounts) {
                        "Live exchange application counts synced from NSE/BSE & exchange trackers across investor categories."
                    } else {
                        "Estimated reserved applications, received bids, and subscription times from SEBI quota rules (live exchange counts pending)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = marketColors.mutedText,
                )
                Spacer(modifier = Modifier.height(12.dp))

                if (rows.isEmpty()) {
                    Text(
                        text = "Application-wise breakup is available once total issue size and final price band are published.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = marketColors.mutedText,
                    )
                } else {
                    val totalReserved = rows.sumOf { it.reservedApplications }
                    val totalReceived = ipo.liveTotalApplications.takeIf { it > 0L }
                        ?: rows.sumOf { it.receivedApplications }
                    val retailRow = rows.firstOrNull { it.id == "retail" }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BreakupMetricBox(
                            label = "Reserved Apps",
                            value = if (totalReserved > 0L) formatCompactApps(totalReserved) else "—",
                            modifier = Modifier.weight(1f),
                        )
                        BreakupMetricBox(
                            label = "Total Applied",
                            value = if (totalReceived > 0L) formatCompactApps(totalReceived) else "Pre-Open",
                            highlighted = totalReceived > 0L,
                            modifier = Modifier.weight(1f),
                        )
                        BreakupMetricBox(
                            label = "Retail Times",
                            value = retailRow?.let { formatSubX(it.subscriptionX) } ?: "—",
                            highlighted = (retailRow?.subscriptionX ?: 0.0) > 0.0,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TableHeaderCell("Category", Modifier.weight(1.25f))
                        TableHeaderCell("Reserved", Modifier.weight(0.95f), TextAlign.End)
                        TableHeaderCell("Applied", Modifier.weight(0.95f), TextAlign.End)
                        TableHeaderCell("Times", Modifier.weight(0.95f), TextAlign.End)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider(color = marketColors.border)

                    rows.forEachIndexed { idx, row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("breakup_row_${row.id}")
                                .padding(vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1.25f)) {
                                Text(
                                    text = row.categoryLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                val subCaption = if (hasLiveCounts && !row.isLiveExchangeCount) {
                                    "${row.quotaLabel} • Est."
                                } else {
                                    row.quotaLabel
                                }
                                Text(
                                    text = subCaption,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = marketColors.mutedText,
                                )
                            }
                            Text(
                                text = if (row.reservedApplications > 0L) formatCompactApps(row.reservedApplications) else "—",
                                style = MonoNumericStyle.copy(
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                    fontWeight = FontWeight.Normal,
                                ),
                                textAlign = TextAlign.End,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(0.95f),
                            )
                            Text(
                                text = if (row.receivedApplications > 0L) formatCompactApps(row.receivedApplications) else "—",
                                style = MonoNumericStyle.copy(
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                    fontWeight = FontWeight.Normal,
                                ),
                                textAlign = TextAlign.End,
                                color = if (row.receivedApplications > 0L) {
                                    if (row.isLiveExchangeCount) marketColors.bullish else MaterialTheme.colorScheme.primary
                                } else {
                                    marketColors.mutedText
                                },
                                modifier = Modifier.weight(0.95f),
                            )
                            Text(
                                text = formatSubX(row.subscriptionX),
                                style = MonoNumericStyle.copy(
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                    fontWeight = FontWeight.Normal,
                                ),
                                textAlign = TextAlign.End,
                                color = if (row.subscriptionX > 0.0) MaterialTheme.colorScheme.onSurface else marketColors.mutedText,
                                modifier = Modifier.weight(0.95f),
                            )
                        }
                        if (idx < rows.lastIndex) {
                            HorizontalDivider(color = marketColors.border.copy(alpha = 0.5f), thickness = 0.6.dp)
                        }
                    }

                    HorizontalDivider(color = marketColors.border)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (hasLiveCounts) "Total Applications" else "Total (RII + NII)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1.25f),
                        )
                        Text(
                            text = if (totalReserved > 0L) formatCompactApps(totalReserved) else "—",
                            style = MonoNumericStyle.copy(
                                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                fontWeight = FontWeight.Normal,
                            ),
                            textAlign = TextAlign.End,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(0.95f),
                        )
                        Text(
                            text = if (totalReceived > 0L) formatCompactApps(totalReceived) else "—",
                            style = MonoNumericStyle.copy(
                                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                fontWeight = FontWeight.Normal,
                            ),
                            textAlign = TextAlign.End,
                            color = if (hasLiveCounts) marketColors.bullish else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(0.95f),
                        )
                        Text(
                            text = formatSubX(ipo.totalSubX),
                            style = MonoNumericStyle.copy(
                                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                fontWeight = FontWeight.Normal,
                            ),
                            textAlign = TextAlign.End,
                            color = marketColors.bullish,
                            modifier = Modifier.weight(0.95f),
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Estimated. Not from exchange data.",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Normal,
            color = marketColors.mutedText,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .testTag("application_breakup_estimated_caption"),
        )
    }
}

@Composable
private fun BreakupMetricBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    val marketColors = LocalMarketColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = marketColors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MonoNumericStyle.copy(
                    fontSize = MaterialTheme.typography.titleSmall.fontSize,
                    fontWeight = FontWeight.Normal,
                ),
                color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun OfferDocumentsCard(
    ipo: IpoEntity,
    onOpenUrl: (String) -> Unit,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val isSme = ipo.boardType == BoardType.SME

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("offer_documents_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = glass.cardFill,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = glassBorderStroke(glass = glass, width = 1.dp),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (glass.isDark || glass.isGlass) 0.dp else 1.5.dp,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Offer Documents",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Official prospectus and filing documents sourced directly from SEBI, NSE, and BSE.",
                style = MaterialTheme.typography.bodySmall,
                color = marketColors.mutedText,
            )
            Spacer(modifier = Modifier.height(12.dp))

            val rows = mutableListOf<Triple<String, String, String>>().apply {
                add(Triple("RHP - Red Herring Prospectus", "Final offer document for this IPO", ipo.rhpUrl))
                add(Triple("DRHP - Draft Red Herring Prospectus", "Draft filed before the IPO", ipo.drhpUrl))
                if (ipo.prospectusUrl.isNotBlank()) {
                    add(Triple("Final Prospectus", "Approved final prospectus", ipo.prospectusUrl))
                }
            }

            val sourceLabel = ipo.documentsSource.ifBlank { "SEBI" }

            rows.forEachIndexed { idx, (title, caption, url) ->
                val safe = com.example.data.model.isSafeDocumentUrl(url)
                val rowTag = when {
                    title.contains("RHP", ignoreCase = true) && !title.contains("DRHP", ignoreCase = true) -> "doc_row_rhp"
                    title.contains("DRHP", ignoreCase = true) -> "doc_row_drhp"
                    else -> "doc_row_prospectus"
                }
                val actionTag = when {
                    title.contains("RHP", ignoreCase = true) && !title.contains("DRHP", ignoreCase = true) -> "doc_open_rhp"
                    title.contains("DRHP", ignoreCase = true) -> "doc_open_drhp"
                    else -> "doc_open_prospectus"
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(rowTag)
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            ) {
                                Text(
                                    text = sourceLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = caption,
                            style = MaterialTheme.typography.bodySmall,
                            color = marketColors.mutedText,
                        )
                    }

                    if (safe) {
                        OutlinedButton(
                            onClick = { onOpenUrl(url) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag(actionTag),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "Open",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    } else {
                        Text(
                            text = "Not found yet",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = marketColors.mutedText,
                            modifier = Modifier.testTag(actionTag),
                        )
                    }
                }

                if (idx < rows.lastIndex) {
                    HorizontalDivider(
                        color = marketColors.border.copy(alpha = 0.5f),
                        thickness = 0.6.dp,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = marketColors.border, thickness = 0.8.dp)
            Spacer(modifier = Modifier.height(12.dp))

            val fallbackText = if (isSme) "Open NSE IPO page" else "Search on SEBI"
            val fallbackUrl = if (isSme) {
                "https://www.nseindia.in/market-data/all-upcoming-issues-ipo"
            } else {
                "https://www.sebi.gov.in/filings/public-issues.html"
            }
            val fallbackSafe = com.example.data.model.isSafeDocumentUrl(fallbackUrl)

            OutlinedButton(
                onClick = { if (fallbackSafe) onOpenUrl(fallbackUrl) },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("doc_fallback_btn"),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    text = fallbackText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Documents open on the official SEBI or exchange website. IPO Guruji does not host or edit them.",
                style = MaterialTheme.typography.labelSmall,
                color = marketColors.mutedText,
            )
        }
    }
}

private fun Double.isNonZeroFinite(): Boolean = isFinite() && this != 0.0

private fun Double.isPositiveFinite(): Boolean = isFinite() && this > 0.0

internal fun hasAvailableFinancialYears(years: List<com.example.data.model.FinancialYearReport>): Boolean =
    years.any { y ->
        y.assetsCr.isNonZeroFinite() ||
            y.revenueCr.isNonZeroFinite() ||
            y.ebitdaCr.isNonZeroFinite() ||
            y.patCr.isNonZeroFinite() ||
            y.netWorthCr.isNonZeroFinite() ||
            y.totalDebtCr.isNonZeroFinite()
    }

internal fun hasAvailableValuationMetrics(v: com.example.data.model.ValuationMetrics): Boolean =
    v.eps.isNonZeroFinite() ||
        v.peRatio.isPositiveFinite() ||
        v.ronwPercent.isNonZeroFinite() ||
        v.roePercent.isNonZeroFinite() ||
        v.debtToEquity.isNonZeroFinite() ||
        v.navPerShare.isPositiveFinite() ||
        v.priceToBook.isPositiveFinite() ||
        v.marketCapCr.isPositiveFinite()

@Composable
internal fun FinancialDetailsUnavailableLine(
    modifier: Modifier = Modifier,
) {
    val marketColors = LocalMarketColors.current
    Text(
        text = stringResource(R.string.financial_details_unavailable),
        style = MaterialTheme.typography.bodyMedium,
        color = marketColors.mutedText,
        modifier = modifier,
    )
}

@Composable
internal fun FinancialChartCard(ipo: IpoEntity) {
    SectionCard(
        title = "3-Year Financial Performance (₹ Cr)",
        modifier = Modifier.testTag("financial_chart_card"),
    ) {
        if (!hasAvailableFinancialYears(ipo.financialYears)) {
            FinancialDetailsUnavailableLine(
                modifier = Modifier.testTag("financial_chart_empty_text"),
            )
        } else {
            FinancialBarChart(years = ipo.financialYears)
        }
    }
}

@Composable
internal fun FinancialStatementTableCard(ipo: IpoEntity) {
    val marketColors = LocalMarketColors.current
    val years = ipo.financialYears
    SectionCard(
        title = "Restated Financial Report (₹ in Crores)",
        modifier = Modifier.testTag("financial_statement_card"),
    ) {
        if (!hasAvailableFinancialYears(years)) {
            FinancialDetailsUnavailableLine(
                modifier = Modifier.testTag("financial_statement_empty_text"),
            )
            return@SectionCard
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TableHeaderCell("Particulars", Modifier.weight(1.4f))
            years.forEach { yr ->
                TableHeaderCell(yr.fiscalYear, Modifier.weight(1f), TextAlign.End)
            }
        }
        Spacer(modifier = Modifier.height(4.dp))

        val rows = listOf(
            "Assets" to years.map { it.assetsCr },
            "Revenue" to years.map { it.revenueCr },
            "EBITDA" to years.map { it.ebitdaCr },
            "Profit After Tax" to years.map { it.patCr },
            "Net Worth" to years.map { it.netWorthCr },
            "Total Borrowing" to years.map { it.totalDebtCr },
        )

        rows.forEachIndexed { idx, (label, values) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (label == "Profit After Tax" || label == "Revenue") {
                        FontWeight.Bold
                    } else {
                        FontWeight.Normal
                    },
                    modifier = Modifier.weight(1.4f),
                )
                values.forEach { value ->
                    Text(
                        text = String.format(Locale.US, "%.1f", value),
                        style = MonoNumericStyle.copy(
                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                            fontWeight = FontWeight.Medium,
                        ),
                        textAlign = TextAlign.End,
                        color = if (value < 0) marketColors.bearish else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (idx < rows.lastIndex) {
                HorizontalDivider(color = marketColors.border.copy(alpha = 0.5f), thickness = 0.6.dp)
            }
        }
    }
}

@Composable
internal fun ValuationRatiosCard(ipo: IpoEntity) {
    val marketColors = LocalMarketColors.current
    val v = ipo.valuation
    if (!hasAvailableValuationMetrics(v)) {
        SectionCard(
            title = "Key Valuation Ratios",
            modifier = Modifier.testTag("valuation_ratios_card"),
        ) {
            FinancialDetailsUnavailableLine(
                modifier = Modifier.testTag("valuation_ratios_empty_text"),
            )
        }
        return
    }
    val items = listOf(
        "EPS (Post-Issue)" to "₹${String.format(Locale.US, "%.2f", v.eps)}",
        "P/E Ratio" to "${String.format(Locale.US, "%.2f", v.peRatio)}x",
        "ROE" to "${String.format(Locale.US, "%.1f", v.roePercent)}%",
        "RoNW" to "${String.format(Locale.US, "%.1f", v.ronwPercent)}%",
        "Debt / Equity" to String.format(Locale.US, "%.2f", v.debtToEquity),
        "NAV / Share" to "₹${String.format(Locale.US, "%.1f", v.navPerShare)}",
        "Price / Book" to "${String.format(Locale.US, "%.2f", v.priceToBook)}x",
        "Implied M-Cap" to formatCrores(v.marketCapCr),
    )

    SectionCard(
        title = "Key Valuation Ratios",
        modifier = Modifier.testTag("valuation_ratios_card"),
    ) {
        items.chunked(2).forEachIndexed { rowIdx, pair ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                pair.forEachIndexed { colIdx, (label, value) ->
                    if (colIdx == 1) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(36.dp)
                                .background(marketColors.border.copy(alpha = 0.7f)),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = marketColors.mutedText,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = value,
                            style = MonoNumericStyle.copy(
                                fontSize = MaterialTheme.typography.titleSmall.fontSize,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            if (rowIdx < items.chunked(2).lastIndex) {
                HorizontalDivider(color = marketColors.border.copy(alpha = 0.5f), thickness = 0.6.dp)
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val glass = LocalGlassStyle.current
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = glass.cardFill,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = glassBorderStroke(glass = glass, width = 1.dp),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (glass.isDark || glass.isGlass) 0.dp else 1.5.dp,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun TableHeaderCell(
    text: String,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.Start,
) {
    val marketColors = LocalMarketColors.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = marketColors.mutedText,
        textAlign = align,
        modifier = modifier,
    )
}
