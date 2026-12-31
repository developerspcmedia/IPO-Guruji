package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import com.example.data.model.isSafeDocumentUrl
import com.example.data.model.isSafeHttpsUrl
import com.example.ui.components.FinancialBarChart
import com.example.ui.components.GlassCircleIconButton
import com.example.ui.components.ShareIpoBottomSheet
import com.example.ui.components.formatCompactApps
import com.example.ui.components.formatCount
import com.example.ui.components.formatCrores
import com.example.ui.components.formatRupees
import com.example.ui.components.glassBorderStroke
import com.example.ui.theme.InterSans
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMarketColors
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
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    var showShareSheet by remember { mutableStateOf(false) }
    val detailListState = rememberLazyListState()

    val isListingDateArrived = ipo != null && IpoDateUtils.isListingDateArrived(
        listingDate = ipo.listingDate,
        closeDate = ipo.closeDate,
        status = ipo.status,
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

    val openVerifySubscriptionWeb: () -> Unit = {
        val url = if (ipo?.boardType == BoardType.SME) {
            "https://www.chittorgarh.com/report/sme-ipo-subscription-status-live-bidding-bse-nse/22/"
        } else {
            "https://www.chittorgarh.com/report/ipo-subscription-status-live-bidding-data-bse-nse/21/"
        }
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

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
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (ipo != null && ipo.sector.isNotBlank()) {
                            Text(
                                text = IpoDateUtils.decodeHtmlEntities(ipo.sector),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        border = glassBorderStroke(glass = glass, width = 1.dp, accentTint = null),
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
                                fontWeight = FontWeight.ExtraBold,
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
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "hero_card") {
                    DetailHeroSummaryCard(ipo = ipo, nowMs = nowMs)
                }

                if (isListingDateArrived && ipo.priceHigh > 0) {
                    item(key = "official_listing_summary_top") {
                        OfficialListingSummaryStrip(ipo = ipo)
                    }
                }

                item(key = "ipo_schedule_top") {
                    IpoScheduleTimelineCard(
                        ipo = ipo,
                        nowMs = nowMs,
                        isListed = isListingDateArrived,
                        onOpenAllotmentPortal = openAllotmentPortal,
                    )
                }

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
                        item(key = "live_subscription") {
                            LiveSubscriptionCard(
                                ipo = ipo,
                                isRefreshingSubscription = subscriptionSyncState.isRefreshing,
                                subscriptionStatusMessage = subscriptionSyncState.statusMessage,
                                subscriptionSourceStatuses = subscriptionSyncState.sourceStatusesLabel,
                                isAutoPollingActive = subscriptionSyncState.isAutoPollingActive,
                                onRefreshSubscription = onRefreshSubscription,
                                onVerifySubscriptionOnline = openVerifySubscriptionWeb,
                                bottomContent = { ApplicationBreakupSection(ipo = ipo) },
                            )
                        }
                        item(key = "lots_and_amount") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                LotsAndAmountCard(
                                    ipo = ipo,
                                    onUpdateLots = onUpdateLots,
                                )
                                AdBannerSlot(
                                    placement = BannerAdPlacement.SECONDARY,
                                    onAdImpression = onAdImpression,
                                    topPaddingWhenLoadedDp = 12,
                                    roundedCardStyle = true,
                                    slotTag = "detail_middle_banner_slot",
                                    containerTag = "detail_middle_banner_container",
                                )
                            }
                        }
                        item(key = "allotment_odds") {
                            AllotmentProbabilityCard(ipo = ipo)
                        }
                        if (!isListingDateArrived || hasEnrichedAnchorDetails(ipo)) {
                            item(key = "anchor_investors") {
                                AnchorInvestorsCard(ipo = ipo)
                            }
                        }
                        item(key = "financials_section") {
                            FinancialsSectionCard(ipo = ipo)
                        }
                        item(key = "company_overview") {
                            CompanyOverviewCard(ipo = ipo)
                        }
                        if (hasCompanyOfficeContact(ipo)) {
                            item(key = "company_office_contact") {
                                CompanyOfficeContactCard(ipo = ipo)
                            }
                        }
                        if (ipo.strengths.isNotEmpty() || ipo.risks.isNotEmpty()) {
                            item(key = "know_before_investing") {
                                KnowBeforeInvestingCard(ipo = ipo)
                            }
                        }
                        if (!isListingDateArrived || hasAnySafeOfferDocumentUrl(ipo)) {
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
                        item(key = "detail_tools") {
                            DetailToolsCard(
                                ipo = ipo,
                                isDay3ReminderEnabled = isDay3ReminderEnabled,
                                onToggleDay3Reminder = onToggleDay3Reminder,
                                onTrackAllotment = { onTrackAllotment(ipo.id) },
                                onCompareIpo = { onCompareIpo(ipo.id) },
                            )
                        }
                        if (ipo.reviewVerdict.isNotBlank()) {
                            item(key = "editorial_summary") {
                                EditorialSummaryCard(ipo = ipo)
                            }
                        }
                        item(key = "ipo_faqs") {
                            IpoFaqsCard(ipo = ipo)
                        }
                        item(key = "disclaimer") {
                            IpoDisclaimerCard()
                        }
                    }

                    DetailTab.OVERVIEW -> {
                        item(key = "ipo_details_breakdown") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                IpoDetailsBreakdownCard(ipo = ipo)
                                AdBannerSlot(
                                    placement = BannerAdPlacement.SECONDARY,
                                    onAdImpression = onAdImpression,
                                    topPaddingWhenLoadedDp = 12,
                                    roundedCardStyle = true,
                                    slotTag = "detail_middle_banner_slot",
                                    containerTag = "detail_middle_banner_container",
                                )
                            }
                        }
                        item(key = "company_overview") {
                            CompanyOverviewCard(ipo = ipo)
                        }
                        if (hasCompanyOfficeContact(ipo)) {
                            item(key = "company_office_contact") {
                                CompanyOfficeContactCard(ipo = ipo)
                            }
                        }
                        if (!isListingDateArrived || hasAnySafeOfferDocumentUrl(ipo)) {
                            item(key = "offer_documents") {
                                OfferDocumentsCard(
                                    ipo = ipo,
                                    onOpenUrl = { url ->
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                    },
                                )
                            }
                        }
                        if (ipo.reviewVerdict.isNotBlank()) {
                            item(key = "editorial_summary") {
                                EditorialSummaryCard(ipo = ipo)
                            }
                        }
                        item(key = "ipo_faqs") {
                            IpoFaqsCard(ipo = ipo)
                        }
                        item(key = "disclaimer") {
                            IpoDisclaimerCard()
                        }
                    }

                    DetailTab.SUBSCRIPTION -> {
                        item(key = "live_subscription") {
                            LiveSubscriptionCard(
                                ipo = ipo,
                                isRefreshingSubscription = subscriptionSyncState.isRefreshing,
                                subscriptionStatusMessage = subscriptionSyncState.statusMessage,
                                subscriptionSourceStatuses = subscriptionSyncState.sourceStatusesLabel,
                                isAutoPollingActive = subscriptionSyncState.isAutoPollingActive,
                                onRefreshSubscription = onRefreshSubscription,
                                onVerifySubscriptionOnline = openVerifySubscriptionWeb,
                                bottomContent = { ApplicationBreakupSection(ipo = ipo) },
                            )
                        }
                        item(key = "lots_and_amount") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                LotsAndAmountCard(
                                    ipo = ipo,
                                    onUpdateLots = onUpdateLots,
                                )
                                AdBannerSlot(
                                    placement = BannerAdPlacement.SECONDARY,
                                    onAdImpression = onAdImpression,
                                    topPaddingWhenLoadedDp = 12,
                                    roundedCardStyle = true,
                                    slotTag = "detail_middle_banner_slot",
                                    containerTag = "detail_middle_banner_container",
                                )
                            }
                        }
                        item(key = "allotment_odds") {
                            AllotmentProbabilityCard(ipo = ipo)
                        }
                        if (!isListingDateArrived || hasEnrichedAnchorDetails(ipo)) {
                            item(key = "anchor_investors") {
                                AnchorInvestorsCard(ipo = ipo)
                            }
                        }
                        item(key = "disclaimer") {
                            IpoDisclaimerCard()
                        }
                    }

                    DetailTab.FINANCIALS -> {
                        item(key = "financials_section") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                FinancialsSectionCard(ipo = ipo)
                                AdBannerSlot(
                                    placement = BannerAdPlacement.SECONDARY,
                                    onAdImpression = onAdImpression,
                                    topPaddingWhenLoadedDp = 12,
                                    roundedCardStyle = true,
                                    slotTag = "detail_middle_banner_slot",
                                    containerTag = "detail_middle_banner_container",
                                )
                            }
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
        color = glass.cardFill,
        border = glassBorderStroke(glass = glass, width = 1.dp, accentTint = null),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DetailTab.entries.forEach { tab ->
                val selected = selectedTab == tab
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    modifier = Modifier
                        .weight(if (tab == DetailTab.ALL) 0.72f else if (tab == DetailTab.SUBSCRIPTION) 1.24f else 1.02f)
                        .minimumInteractiveComponentSize()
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
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) {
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
}

@Composable
private fun LotsAndAmountCard(
    ipo: IpoEntity,
    onUpdateLots: (Int) -> Unit,
) {
    val glass = LocalGlassStyle.current
    var showAllCategories by remember(ipo.id) { mutableStateOf(false) }

    val totalShares = ipo.lotSize * ipo.userLots
    val totalCapital = ipo.minInvestment * ipo.userLots

    val chipPresets = remember(ipo.id, ipo.retailMaxLots, ipo.sHniMinLots, ipo.bHniMinLots) {
        listOf(
            Triple("lot_tier_retail_min", "Retail Min", 1),
            Triple("lot_tier_retail_max", "Retail Max", ipo.retailMaxLots),
            Triple("lot_tier_shni_min", "S-HNI Min", ipo.sHniMinLots),
            Triple("lot_tier_bhni_min", "B-HNI Min", ipo.bHniMinLots),
        )
    }
    val numericTitle = MaterialTheme.typography.titleMedium.copy(
        fontFamily = InterSans,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    )

    SectionCard(
        title = "Lots & Amount",
        modifier = Modifier.testTag("lots_and_amount_card"),
    ) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(chipPresets, key = { it.first }) { (tag, label, presetLots) ->
                val selected = ipo.userLots == presetLots
                FilterChip(
                    selected = selected,
                    onClick = { onUpdateLots(presetLots) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag(tag),
                    label = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = glass.hairline,
                        selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Lots · Shares",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${ipo.userLots} Lot${if (ipo.userLots > 1) "s" else ""} · ${formatCount(totalShares)} shares",
                    style = numericTitle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(
                    onClick = { onUpdateLots(ipo.userLots - 1) },
                    enabled = ipo.userLots > 1,
                    shape = RoundedCornerShape(10.dp),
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
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("lot_increment_button"),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Increase lots")
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Column {
            Text(
                text = "Capital Required",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (totalCapital > 0) formatRupees(totalCapital) else "TBA",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = InterSans,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Retail up to ₹2L · S-HNI ₹2L–₹10L · Big HNI above ₹10L",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        val tableTiers = remember(ipo.id, ipo.lotSize, ipo.priceHigh, ipo.boardType) {
            ipo.categoryLotTiers
                .filter { it.id == "retail_min" || it.id == "shni_min" || it.id == "bhni_min" }
                .map { tier ->
                    when (tier.id) {
                        "retail_min" -> tier.copy(categoryLabel = "Retail")
                        "shni_min" -> tier.copy(categoryLabel = "S-HNI")
                        "bhni_min" -> tier.copy(categoryLabel = "Big HNI")
                        else -> tier
                    }
                }
        }

        if (tableTiers.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = glass.hairline, thickness = 0.6.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable { showAllCategories = !showAllCategories }
                    .padding(vertical = 8.dp)
                    .testTag("toggle_all_categories_btn"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "All categories",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Icon(
                    imageVector = if (showAllCategories) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (showAllCategories) "Hide categories" else "Show all categories",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }

            AnimatedVisibility(visible = showAllCategories) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("category_lot_table"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TableHeaderCell("Category", Modifier.weight(1.2f))
                        TableHeaderCell("Lots", Modifier.weight(0.6f), TextAlign.End)
                        TableHeaderCell("Shares", Modifier.weight(0.9f), TextAlign.End)
                        TableHeaderCell("Amount", Modifier.weight(1.1f), TextAlign.End)
                    }
                    HorizontalDivider(color = glass.hairline, thickness = 0.6.dp)
                    tableTiers.forEachIndexed { idx, tier ->
                        val cellStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = InterSans,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onUpdateLots(tier.lots) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = tier.categoryLabel,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1.2f),
                            )
                            Text(
                                text = "${tier.lots}",
                                style = cellStyle,
                                textAlign = TextAlign.End,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(0.6f),
                            )
                            Text(
                                text = formatCount(tier.shares),
                                style = cellStyle,
                                textAlign = TextAlign.End,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(0.9f),
                            )
                            Text(
                                text = formatRupees(tier.totalAmount),
                                style = cellStyle.copy(fontWeight = FontWeight.SemiBold),
                                textAlign = TextAlign.End,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1.1f),
                            )
                        }
                        if (idx < tableTiers.lastIndex) {
                            HorizontalDivider(color = glass.hairline, thickness = 0.5.dp)
                        }
                    }
                }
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
    var overviewExpanded by remember(ipo.id) { mutableStateOf(false) }
    var overviewHasOverflow by remember(ipo.id) { mutableStateOf(false) }
    var objectsExpanded by remember(ipo.id) { mutableStateOf(false) }

    SectionCard(
        title = "Business Overview",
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
            maxLines = if (overviewExpanded) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { layoutResult ->
                if (!overviewExpanded && layoutResult.hasVisualOverflow) {
                    overviewHasOverflow = true
                }
            },
            modifier = Modifier.testTag("business_overview_text"),
        )
        if (overviewHasOverflow || overviewExpanded) {
            TextButton(
                onClick = { overviewExpanded = !overviewExpanded },
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("overview_read_more_btn"),
            ) {
                Text(
                    text = if (overviewExpanded) "Show less" else "Read more",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        if (visibleObjects.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Objects of the Issue",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(6.dp))
            val displayedObjects = if (objectsExpanded) visibleObjects else visibleObjects.take(3)
            displayedObjects.forEachIndexed { idx, obj ->
                Row(
                    modifier = Modifier.padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "${idx + 1}.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = InterSans,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                    Text(
                        text = obj,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            if (visibleObjects.size > 3) {
                TextButton(
                    onClick = { objectsExpanded = !objectsExpanded },
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("objects_show_all_btn"),
                ) {
                    Text(
                        text = if (objectsExpanded) "Show less" else "Show all (${visibleObjects.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ApplicationBreakupSection(ipo: IpoEntity) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val rows = ipo.applicationWiseBreakup
    val hasLiveCounts = ipo.hasLiveApplicationCounts
    var expanded by remember(ipo.id) { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clickable { expanded = !expanded }
                .padding(vertical = 10.dp)
                .testTag("application_breakup_card"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = "Estimated applications",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("application_breakup_title"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = if (hasLiveCounts) {
                        marketColors.bullishContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    },
                    modifier = Modifier.testTag("application_breakup_source_badge"),
                ) {
                    Text(
                        text = if (hasLiveCounts) "Live" else "Estimate",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = if (hasLiveCounts) {
                            marketColors.bullish
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse estimated applications" else "Expand estimated applications",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            ) {
                if (rows.isEmpty()) {
                    Text(
                        text = "Application-wise breakup is available once total issue size and final price band are published.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val totalReserved = rows.sumOf { it.reservedApplications }
                    val totalReceived = ipo.liveTotalApplications.takeIf { it > 0L }
                        ?: rows.sumOf { it.receivedApplications }
                    val valueStyle = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = InterSans,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Reserved Apps",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = if (totalReserved > 0L) formatCompactApps(totalReserved) else "—",
                                style = valueStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Total Applied",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = if (totalReceived > 0L) formatCompactApps(totalReceived) else "Pre-Open",
                                style = valueStyle,
                                color = if (totalReceived > 0L) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TableHeaderCell("Category", Modifier.weight(1.4f))
                        TableHeaderCell("Reserved", Modifier.weight(1f), TextAlign.End)
                        TableHeaderCell("Applied", Modifier.weight(1f), TextAlign.End)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    HorizontalDivider(color = glass.hairline, thickness = 0.6.dp)

                    val cellStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = InterSans,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                    )
                    rows.forEachIndexed { idx, row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("breakup_row_${row.id}")
                                .padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1.4f)) {
                                Text(
                                    text = row.categoryLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = row.quotaLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = if (row.reservedApplications > 0L) formatCompactApps(row.reservedApplications) else "—",
                                style = cellStyle,
                                textAlign = TextAlign.End,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = if (row.receivedApplications > 0L) formatCompactApps(row.receivedApplications) else "—",
                                style = cellStyle,
                                textAlign = TextAlign.End,
                                color = if (row.receivedApplications > 0L) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (idx < rows.lastIndex) {
                            HorizontalDivider(color = glass.hairline, thickness = 0.5.dp)
                        }
                    }

                    if (!hasLiveCounts) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Estimated. Not from exchange data.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("application_breakup_estimated_caption"),
                        )
                    }
                }
            }
        }
    }
}

private fun hasCompanyOfficeContact(ipo: IpoEntity): Boolean =
    ipo.companyAddress.isNotBlank() ||
        isSafeContactEmail(ipo.companyEmail) ||
        sanitizeDialPhone(ipo.companyPhone) != null ||
        isSafeHttpsUrl(ipo.companyWebsite)

private fun hasAnySafeOfferDocumentUrl(ipo: IpoEntity): Boolean =
    isSafeDocumentUrl(ipo.rhpUrl) ||
        isSafeDocumentUrl(ipo.drhpUrl) ||
        isSafeDocumentUrl(ipo.prospectusUrl) ||
        isSafeHttpsUrl(ipo.anchorPdfUrl)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OfferDocumentsCard(
    ipo: IpoEntity,
    onOpenUrl: (String) -> Unit,
) {
    val glass = LocalGlassStyle.current
    val isSme = ipo.boardType == BoardType.SME

    val items = remember(ipo.rhpUrl, ipo.drhpUrl, ipo.prospectusUrl, ipo.anchorPdfUrl) {
        mutableListOf<Triple<String, String, Boolean>>().apply {
            add(Triple("RHP", ipo.rhpUrl, false))
            add(Triple("DRHP", ipo.drhpUrl, false))
            if (ipo.prospectusUrl.isNotBlank()) {
                add(Triple("Final Prospectus", ipo.prospectusUrl, false))
            }
            if (isSafeHttpsUrl(ipo.anchorPdfUrl)) {
                add(Triple("Anchor List PDF", ipo.anchorPdfUrl.trim(), true))
            }
        }
    }

    val fallbackText = if (isSme) "Open NSE IPO page" else "Search on SEBI"
    val fallbackUrl = if (isSme) {
        "https://www.nseindia.in/market-data/all-upcoming-issues-ipo"
    } else {
        "https://www.sebi.gov.in/filings/public-issues.html"
    }
    val fallbackSafe = isSafeDocumentUrl(fallbackUrl)

    Surface(
        shape = MaterialTheme.shapes.large,
        color = glass.cardFill,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = glassBorderStroke(glass = glass, width = 1.dp),
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("offer_documents_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Offer Documents",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = fallbackSafe) { onOpenUrl(fallbackUrl) }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("doc_fallback_btn"),
                ) {
                    Text(
                        text = fallbackText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = fallbackText,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items.forEach { (title, url, allowAnyHttps) ->
                    val safe = if (allowAnyHttps) {
                        isSafeHttpsUrl(url)
                    } else {
                        isSafeDocumentUrl(url)
                    }
                    val rowTag = when (title) {
                        "RHP" -> "doc_row_rhp"
                        "DRHP" -> "doc_row_drhp"
                        "Anchor List PDF" -> "doc_row_anchor_pdf"
                        else -> "doc_row_prospectus"
                    }
                    val actionTag = when (title) {
                        "RHP" -> "doc_open_rhp"
                        "DRHP" -> "doc_open_drhp"
                        "Anchor List PDF" -> "doc_open_anchor_pdf"
                        else -> "doc_open_prospectus"
                    }

                    Box(modifier = Modifier.testTag(rowTag)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (safe) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            } else {
                                glass.pillFill.copy(alpha = 0.45f)
                            },
                            border = BorderStroke(
                                width = 0.8.dp,
                                color = if (safe) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                } else {
                                    glass.hairline
                                },
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .then(
                                    if (safe) {
                                        Modifier.clickable { onOpenUrl(url) }
                                    } else {
                                        Modifier
                                    },
                                )
                                .testTag(actionTag),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (safe) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (safe) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (safe) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = "Open $title",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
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
    Text(
        text = stringResource(R.string.financial_details_unavailable),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
internal fun FinancialsSectionCard(ipo: IpoEntity) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val v = ipo.valuation
    val years = ipo.financialYears
    val hasRatios = hasAvailableValuationMetrics(v)
    val hasYears = hasAvailableFinancialYears(years)
    var selectedMode by remember(ipo.id) { mutableIntStateOf(0) } // 0 = Table (default), 1 = Chart

    SectionCard(
        title = "Financials",
        modifier = Modifier.testTag("financials_section_card"),
    ) {
        Column(modifier = Modifier.testTag("valuation_ratios_card")) {
            if (!hasRatios) {
                FinancialDetailsUnavailableLine(
                    modifier = Modifier.testTag("valuation_ratios_empty_text"),
                )
            } else {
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
                val valueStyle = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = InterSans,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                )
                items.chunked(2).forEachIndexed { rowIdx, pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        pair.forEach { (label, value) ->
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = value,
                                    style = valueStyle,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                    if (rowIdx < items.chunked(2).lastIndex) {
                        HorizontalDivider(color = glass.hairline, thickness = 0.5.dp)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = glass.hairline, thickness = 0.6.dp)
        Spacer(modifier = Modifier.height(12.dp))

        // Segmented Table | Chart toggle (default = Table)
        Surface(
            shape = RoundedCornerShape(99.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf("Table" to 0, "Chart" to 1).forEach { (label, mode) ->
                    val selected = selectedMode == mode
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .height(36.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .clickable { selectedMode = mode }
                            .testTag("financials_toggle_${label.lowercase()}"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (selectedMode == 0) {
            Column(modifier = Modifier.testTag("financial_statement_card")) {
                if (!hasYears) {
                    FinancialDetailsUnavailableLine(
                        modifier = Modifier.testTag("financial_statement_empty_text"),
                    )
                } else {
                    Text(
                        text = "Restated Report (₹ Cr)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TableHeaderCell("Particulars", Modifier.weight(1.4f))
                        years.forEach { yr ->
                            TableHeaderCell(yr.fiscalYear, Modifier.weight(1f), TextAlign.End)
                        }
                    }
                    HorizontalDivider(color = glass.hairline, thickness = 0.6.dp)

                    val rows = listOf(
                        "Assets" to years.map { it.assetsCr },
                        "Revenue" to years.map { it.revenueCr },
                        "EBITDA" to years.map { it.ebitdaCr },
                        "Profit After Tax" to years.map { it.patCr },
                        "Net Worth" to years.map { it.netWorthCr },
                        "Total Borrowing" to years.map { it.totalDebtCr },
                    )
                    val numStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = InterSans,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                    )

                    rows.forEachIndexed { idx, (label, values) ->
                        val emphasize = label == "Profit After Tax" || label == "Revenue"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (emphasize) FontWeight.SemiBold else FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1.4f),
                            )
                            values.forEach { value ->
                                Text(
                                    text = String.format(Locale.US, "%.1f", value),
                                    style = numStyle.copy(
                                        fontWeight = if (emphasize) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    textAlign = TextAlign.End,
                                    color = if (value < 0) marketColors.bearish else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        if (idx < rows.lastIndex) {
                            HorizontalDivider(color = glass.hairline, thickness = 0.5.dp)
                        }
                    }
                }
            }
        } else {
            Column(modifier = Modifier.testTag("financial_chart_card")) {
                if (!hasYears) {
                    FinancialDetailsUnavailableLine(
                        modifier = Modifier.testTag("financial_chart_empty_text"),
                    )
                } else {
                    Text(
                        text = "3-Year Performance (₹ Cr)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FinancialBarChart(years = years)
                }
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
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = glass.cardFill,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = glassBorderStroke(glass = glass, width = 1.dp, accentTint = null),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (glass.isDark || glass.isGlass) 0.dp else 1.dp,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(10.dp))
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
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = align,
        modifier = modifier,
    )
}
