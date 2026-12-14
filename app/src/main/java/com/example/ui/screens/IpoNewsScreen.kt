package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ads.AdBannerSlot
import com.example.ads.BannerAdPlacement
import com.example.ads.ConsentManager
import com.example.ads.NativeAdPlacement
import com.example.ads.NativeAdSlot
import com.example.data.model.IpoNewsArticle
import com.example.data.model.IpoNewsCatalog
import com.example.data.model.IpoNewsOrdering
import com.example.data.model.NewsCategory
import com.example.data.preferences.NewsNotificationPreferencesSnapshot
import com.example.ui.components.GlassCircleIconButton
import com.example.ui.components.NewsCompactThumbnail
import com.example.ui.components.NewsEditorialFeaturePhoto
import com.example.ui.components.NewsPublisherMiniBadge
import com.example.ui.components.glassBorderStroke
import com.example.ui.theme.InterSans
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.theme.PlusJakartaSans
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun IpoNewsScreen(
    onOpenIpoDetail: (String) -> Unit,
    modifier: Modifier = Modifier,
    articles: List<IpoNewsArticle> = IpoNewsCatalog.getLatestNews(),
    isRefreshing: Boolean = false,
    lastSyncedLabel: String = "Synced today",
    sourcesSummary: String = "ET IPO • LiveMint • Google News",
    onRefresh: () -> Unit = {},
    onOpenMenu: () -> Unit = {},
    notifyNewsAlertsEnabled: Boolean = true,
    newsAlertCategories: Set<NewsCategory> = NewsNotificationPreferencesSnapshot.DEFAULT_NEWS_ALERT_CATEGORIES,
    hasNotificationPermission: Boolean = true,
    highlightedArticleId: String? = null,
    onConsumeHighlightedArticle: () -> Unit = {},
    onToggleNewsAlerts: (Boolean) -> Unit = {},
    onToggleNewsAlertCategory: (NewsCategory) -> Unit = {},
    onToggleUsaNewsAlerts: (Boolean) -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {},
    onSendTestNewsAlert: () -> Unit = {},
    onSendTestUsaNewsAlert: () -> Unit = {},
    onAdImpression: () -> Unit = {},
) {
    val context = LocalContext.current
    val marketColors = LocalMarketColors.current
    val canRequestAds by ConsentManager.canRequestAds.collectAsStateWithLifecycle()
    var selectedCategory by remember { mutableStateOf(NewsCategory.ALL) }
    var activeArticle by remember { mutableStateOf<IpoNewsArticle?>(null) }
    var showNewsAlertsSheet by remember { mutableStateOf(false) }

    LaunchedEffect(highlightedArticleId, articles) {
        val targetId = highlightedArticleId
        if (!targetId.isNullOrBlank()) {
            val matched = articles.firstOrNull { it.id == targetId }
            if (matched != null) {
                activeArticle = matched
            }
            onConsumeHighlightedArticle()
        }
    }

    val filteredArticles = remember(selectedCategory, articles) {
        val matching = if (selectedCategory == NewsCategory.ALL) {
            articles
        } else {
            articles.filter { it.category == selectedCategory }
        }
        IpoNewsOrdering.sortNewestFirst(matching)
    }

    val featuredArticle = filteredArticles.firstOrNull()
    val listArticles = if (featuredArticle != null) {
        filteredArticles.drop(1)
    } else {
        emptyList()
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
            val glass = LocalGlassStyle.current
            val editionDateLabel = remember {
                SimpleDateFormat("EEE, MMM d", Locale.US).format(Date()).uppercase(Locale.US)
            }
            // Modern Newspaper Masthead Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassCircleIconButton(
                    onClick = onOpenMenu,
                    icon = Icons.Rounded.Menu,
                    contentDescription = "Open navigation menu",
                    modifier = Modifier.testTag("news_menu_drawer_button"),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("news_magazine_masthead"),
                ) {
                    Text(
                        text = "IPO CHRONICLE • $editionDateLabel",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.1.sp,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "IPO News",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 25.sp,
                            lineHeight = 30.sp,
                            letterSpacing = (-0.5).sp,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$sourcesSummary • $lastSyncedLabel",
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 0.4.sp,
                        ),
                        color = marketColors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        GlassCircleIconButton(
                            onClick = { showNewsAlertsSheet = true },
                            icon = if (notifyNewsAlertsEnabled) {
                                Icons.Rounded.NotificationsActive
                            } else {
                                Icons.Rounded.NotificationsOff
                            },
                            contentDescription = "Configure IPO News alerts",
                            tint = if (notifyNewsAlertsEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                marketColors.mutedText
                            },
                            modifier = Modifier.testTag("news_alerts_button"),
                        )
                        if (notifyNewsAlertsEnabled) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = (-6).dp, y = 6.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(marketColors.bullish),
                            )
                        }
                    }

                    if (isRefreshing) {
                        IconButton(
                            onClick = {
                                selectedCategory = NewsCategory.ALL
                                onRefresh()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("news_reset_button"),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                        }
                    } else {
                        GlassCircleIconButton(
                            onClick = {
                                selectedCategory = NewsCategory.ALL
                                onRefresh()
                            },
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "Refresh latest IPO news",
                            modifier = Modifier.testTag("news_reset_button"),
                        )
                    }
                }
            }

            // Classic Broadsheet Double-Rule Divider
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                HorizontalDivider(
                    thickness = 1.4.dp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                )
                HorizontalDivider(
                    thickness = 0.6.dp,
                    color = marketColors.border,
                )
            }

            // Magazine Section Strip
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(NewsCategory.entries) { category ->
                    val selected = selectedCategory == category
                    FilterChip(
                        selected = selected,
                        onClick = { selectedCategory = category },
                        modifier = Modifier.testTag("news_filter_${category.name.lowercase()}"),
                        shape = RoundedCornerShape(99.dp),
                        label = {
                            Text(
                                text = category.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = glass.pillFill,
                            selectedContainerColor = MaterialTheme.colorScheme.onBackground,
                            selectedLabelColor = MaterialTheme.colorScheme.background,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = glass.specularBorderBottom,
                            selectedBorderColor = MaterialTheme.colorScheme.onBackground,
                        ),
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("news_lazy_column"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "news_alerts_status_banner") {
                        NewsAlertsStatusBanner(
                            enabled = notifyNewsAlertsEnabled,
                            topicCount = newsAlertCategories.size,
                            needsPermission = !hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                            onClick = { showNewsAlertsSheet = true },
                        )
                    }

                    if (featuredArticle != null) {
                        item(key = "featured_${featuredArticle.id}") {
                            FeaturedNewsCard(
                                article = featuredArticle,
                                onClick = { activeArticle = featuredArticle },
                            )
                        }
                    } else {
                        item(key = "news_empty_category") {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = glass.cardFill,
                                border = glassBorderStroke(glass = glass, width = 1.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("news_empty_state"),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "No recent ${selectedCategory.label} headlines",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Pull to refresh or switch back to All News for the latest updates.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = marketColors.mutedText,
                                    )
                                }
                            }
                        }
                    }

                    if (canRequestAds) {
                        item(key = "news_native_ad_2") {
                            NativeAdSlot(
                                placement = NativeAdPlacement.SECONDARY,
                                onAdImpression = onAdImpression,
                                slotTag = "news_native_ad",
                            )
                        }
                    }

                    if (listArticles.isNotEmpty()) {
                        item(key = "news_dispatch_header") {
                            EditorialSectionHeader(
                                title = if (selectedCategory == NewsCategory.ALL) {
                                    "THE DISPATCH"
                                } else {
                                    selectedCategory.label.uppercase(Locale.US)
                                },
                                countLabel = "${listArticles.size} STORIES",
                            )
                        }
                    }

                    val bannerInsertIndex = if (listArticles.size >= 3) 2 else listArticles.lastIndex
                    itemsIndexed(
                        items = listArticles,
                        key = { _, article -> article.id },
                    ) { index, article ->
                        val useSpotlightFeature = index >= 2 && index % 4 == 2 && article.imageUrl.isNotBlank()
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (useSpotlightFeature) {
                                MagazineSpotlightCard(
                                    article = article,
                                    onClick = { activeArticle = article },
                                    onOpenLinkedIpo = { ipoId -> onOpenIpoDetail(ipoId) },
                                )
                            } else {
                                NewsArticleCard(
                                    article = article,
                                    onClick = { activeArticle = article },
                                    onOpenLinkedIpo = { ipoId -> onOpenIpoDetail(ipoId) },
                                )
                            }
                            if (index == bannerInsertIndex) {
                                AdBannerSlot(
                                    placement = BannerAdPlacement.SECONDARY,
                                    onAdImpression = onAdImpression,
                                    topPaddingWhenLoadedDp = 12,
                                    roundedCardStyle = true,
                                    slotTag = "news_banner_ad_2",
                                    containerTag = "news_banner_ad_2_container",
                                )
                            }
                        }
                    }

                    if (listArticles.isEmpty() && canRequestAds) {
                        item(key = "news_banner_ad_2_fallback") {
                            AdBannerSlot(
                                placement = BannerAdPlacement.SECONDARY,
                                onAdImpression = onAdImpression,
                                roundedCardStyle = true,
                                slotTag = "news_banner_ad_2",
                                containerTag = "news_banner_ad_2_container",
                            )
                        }
                    }
                }
            }
        }
    }

    activeArticle?.let { article ->
        val glass = LocalGlassStyle.current
        ModalBottomSheet(
            onDismissRequest = { activeArticle = null },
            shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
            containerColor = glass.sheetFill,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
                    .testTag("news_article_reader_sheet"),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    NewsCategoryBadge(category = article.category)
                    Text(
                        text = "${article.readTimeMinutes} MIN READ • ${article.publishedAgo.uppercase(Locale.US)}",
                        style = MonoNumericStyle.copy(
                            fontSize = 11.sp,
                            letterSpacing = 0.5.sp,
                        ),
                        color = marketColors.mutedText,
                    )
                }

                Text(
                    text = article.title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        letterSpacing = (-0.35).sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NewsPublisherMiniBadge(article = article, size = 24.dp)
                    Text(
                        text = article.source,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                NewsEditorialFeaturePhoto(
                    article = article,
                    height = if (article.imageUrl.isNotBlank()) 200.dp else 132.dp,
                    shape = RoundedCornerShape(18.dp),
                    imageTag = "news_reader_feature_photo_${article.id}",
                    showBottomScrim = false,
                )

                HorizontalDivider(color = marketColors.border)

                article.fullBody.forEachIndexed { paragraphIndex, paragraph ->
                    if (paragraphIndex == 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                            Text(
                                text = paragraph,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = InterSans,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 16.sp,
                                    lineHeight = 24.5.sp,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        Text(
                            text = paragraph,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                lineHeight = 25.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (article.linkedIpoId != null && article.linkedIpoName != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = {
                            val targetId = article.linkedIpoId
                            activeArticle = null
                            onOpenIpoDetail(targetId)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("news_open_ipo_button"),
                    ) {
                        Text("View ${article.linkedIpoName} Financials")
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                if (article.articleUrl.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(article.articleUrl))
                            runCatching { context.startActivity(intent) }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("news_open_source_button"),
                    ) {
                        Text("Read on ${article.source}")
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }

    if (showNewsAlertsSheet) {
        NewsAlertsBottomSheet(
            enabled = notifyNewsAlertsEnabled,
            selectedCategories = newsAlertCategories,
            hasNotificationPermission = hasNotificationPermission,
            onToggleEnabled = onToggleNewsAlerts,
            onToggleCategory = onToggleNewsAlertCategory,
            onToggleUsaAlerts = onToggleUsaNewsAlerts,
            onRequestPermission = onRequestNotificationPermission,
            onSendTestAlert = onSendTestNewsAlert,
            onSendTestUsaAlert = onSendTestUsaNewsAlert,
            onDismiss = { showNewsAlertsSheet = false },
        )
    }
}

@Composable
private fun NewsAlertsStatusBanner(
    enabled: Boolean,
    topicCount: Int,
    needsPermission: Boolean,
    onClick: () -> Unit,
) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current
    val accent = when {
        needsPermission && enabled -> marketColors.smeBadge
        enabled -> marketColors.bullish
        else -> marketColors.mutedText
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = glass.cardFill,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = glassBorderStroke(glass = glass, width = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("news_alerts_status_banner"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (enabled) {
                            Icons.Outlined.NotificationsActive
                        } else {
                            Icons.Outlined.NotificationsOff
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(17.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            needsPermission && enabled -> "Allow News Notifications"
                            enabled -> "News Alerts Active"
                            else -> "News Alerts Paused"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when {
                            needsPermission && enabled -> "Tap to grant permission for breaking IPO headlines"
                            enabled -> "Watching $topicCount topic${if (topicCount == 1) "" else "s"} for breaking IPO alerts"
                            else -> "Tap to enable instant alerts for breaking IPO news"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = marketColors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Manage",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NewsAlertsBottomSheet(
    enabled: Boolean,
    selectedCategories: Set<NewsCategory>,
    hasNotificationPermission: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleCategory: (NewsCategory) -> Unit,
    onToggleUsaAlerts: (Boolean) -> Unit,
    onRequestPermission: () -> Unit,
    onSendTestAlert: () -> Unit,
    onSendTestUsaAlert: () -> Unit,
    onDismiss: () -> Unit,
) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current
    var testSent by remember { mutableStateOf(false) }
    var usaTestSent by remember { mutableStateOf(false) }
    val usaAlertsActive = enabled && NewsCategory.USA_IPOS in selectedCategories
    val topicOptions = remember {
        NewsCategory.entries.filter { it != NewsCategory.ALL }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        containerColor = glass.sheetFill,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("news_alerts_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column {
                    Text(
                        text = "IPO News Alerts",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Instant on-device alerts for the News tab",
                        style = MaterialTheme.typography.bodySmall,
                        color = marketColors.mutedText,
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = glass.cardFill,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = glassBorderStroke(glass = glass, width = 1.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Breaking IPO News Alerts",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Notify automatically when new verified IPO headlines arrive",
                            style = MaterialTheme.typography.bodySmall,
                            color = marketColors.mutedText,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = enabled,
                        onCheckedChange = onToggleEnabled,
                        modifier = Modifier.testTag("news_alerts_master_switch"),
                    )
                }
            }

            // Dedicated USA IPO Breaking News Alert Card
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = glassBorderStroke(
                    glass = glass,
                    width = 1.dp,
                    accentTint = MaterialTheme.colorScheme.secondary,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "USA IPO News Alerts",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Instant alerts for NASDAQ, NYSE & SEC S-1/F-1 breaking updates",
                                style = MaterialTheme.typography.bodySmall,
                                color = marketColors.mutedText,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = usaAlertsActive,
                            onCheckedChange = onToggleUsaAlerts,
                            modifier = Modifier.testTag("news_alerts_usa_switch"),
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            onSendTestUsaAlert()
                            usaTestSent = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("news_alerts_usa_test_button"),
                    ) {
                        Text(if (usaTestSent) "USA IPO Test Alert Sent" else "Send Test USA IPO Alert")
                    }
                }
            }

            if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Button(
                    onClick = onRequestPermission,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("news_alerts_permission_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Allow Android Notifications")
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "ALERT TOPICS",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = marketColors.mutedText,
                )
                Text(
                    text = "Choose which IPO news categories trigger a notification (at least 1 active). Paced to max 3 alerts/day, spaced 4 hours apart, and paused 10 PM–8 AM IST.",
                    style = MaterialTheme.typography.bodySmall,
                    color = marketColors.mutedText,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    topicOptions.forEach { category ->
                        val isSelected = category in selectedCategories
                        FilterChip(
                            selected = isSelected,
                            enabled = enabled,
                            onClick = { onToggleCategory(category) },
                            label = {
                                Text(
                                    text = category.label,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = glass.pillFill,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.testTag("news_alert_cat_${category.name.lowercase()}"),
                        )
                    }
                }
            }

            HorizontalDivider(color = marketColors.border.copy(alpha = 0.7f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        onSendTestAlert()
                        testSent = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("news_alerts_test_button"),
                ) {
                    Text(if (testSent) "Test Sent" else "Send Test Alert")
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("news_alerts_done_button"),
                ) {
                    Text("Done")
                }
            }
        }
    }
}

@Composable
private fun EditorialSectionHeader(
    title: String,
    countLabel: String,
) {
    val marketColors = LocalMarketColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                ),
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = countLabel,
                style = MonoNumericStyle.copy(
                    fontSize = 10.5.sp,
                    letterSpacing = 0.6.sp,
                ),
                color = marketColors.mutedText,
            )
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.25f),
        )
    }
}

@Composable
private fun FeaturedNewsCard(
    article: IpoNewsArticle,
    onClick: () -> Unit,
) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("featured_news_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = glass.elevatedFill,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = glassBorderStroke(
            glass = glass,
            width = 1.dp,
            accentTint = MaterialTheme.colorScheme.primary,
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (glass.isDark || glass.isGlass) 0.dp else 2.dp,
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            NewsEditorialFeaturePhoto(
                article = article,
                height = 228.dp,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                imageTag = "news_cover_photo_${article.id}",
                showBottomScrim = true,
                fallbackLogoTopPadding = 28.dp,
                fallbackLogoBottomPadding = 92.dp,
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "COVER STORY",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.9.sp,
                                ),
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                        NewsCategoryBadge(category = article.category)
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "${article.readTimeMinutes}m read",
                            style = MonoNumericStyle.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = Color.White,
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = article.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 21.5.sp,
                            lineHeight = 27.sp,
                            letterSpacing = (-0.35).sp,
                        ),
                        color = Color.White,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        NewsPublisherMiniBadge(article = article, size = 20.dp)
                        Text(
                            text = "${article.source} • ${article.publishedAgo}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.90f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = article.summary,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        lineHeight = 21.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )

                HorizontalDivider(color = marketColors.border.copy(alpha = 0.65f), thickness = 0.6.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (article.linkedIpoName != null) {
                            article.linkedIpoName
                        } else {
                            "Primary Market Briefing"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontStyle = FontStyle.Italic,
                        ),
                        color = marketColors.mutedText,
                    )
                    Text(
                        text = "Read Feature →",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun MagazineSpotlightCard(
    article: IpoNewsArticle,
    onClick: () -> Unit,
    onOpenLinkedIpo: (String) -> Unit,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("news_card_${article.id}"),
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
        Column(modifier = Modifier.fillMaxWidth()) {
            NewsEditorialFeaturePhoto(
                article = article,
                height = 176.dp,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                imageTag = "news_spotlight_photo_${article.id}",
                showBottomScrim = true,
                fallbackLogoTopPadding = 24.dp,
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "IN FOCUS",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                            ),
                            color = Color.White,
                        )
                    }
                    NewsCategoryBadge(category = article.category)
                }
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = article.title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 19.sp,
                        lineHeight = 25.sp,
                        letterSpacing = (-0.3).sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = article.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                HorizontalDivider(color = marketColors.border.copy(alpha = 0.7f), thickness = 0.6.dp)

                ArticleBylineFooter(
                    article = article,
                    onOpenLinkedIpo = onOpenLinkedIpo,
                )
            }
        }
    }
}

@Composable
private fun NewsArticleCard(
    article: IpoNewsArticle,
    onClick: () -> Unit,
    onOpenLinkedIpo: (String) -> Unit,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("news_card_${article.id}"),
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
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NewsCategoryBadge(category = article.category)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = marketColors.mutedText,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = article.publishedAgo,
                        style = MonoNumericStyle.copy(
                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                        ),
                        color = marketColors.mutedText,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = article.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.5.sp,
                            lineHeight = 22.5.sp,
                            letterSpacing = (-0.25).sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Text(
                        text = article.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                NewsCompactThumbnail(
                    article = article,
                    size = 86.dp,
                )
            }

            HorizontalDivider(color = marketColors.border.copy(alpha = 0.7f), thickness = 0.6.dp)

            ArticleBylineFooter(
                article = article,
                onOpenLinkedIpo = onOpenLinkedIpo,
            )
        }
    }
}

@Composable
private fun ArticleBylineFooter(
    article: IpoNewsArticle,
    onOpenLinkedIpo: (String) -> Unit,
) {
    val marketColors = LocalMarketColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NewsPublisherMiniBadge(article = article, size = 20.dp)
            Text(
                text = "${article.source} • ${article.readTimeMinutes}m read",
                style = MaterialTheme.typography.labelMedium,
                color = marketColors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (article.linkedIpoId != null && article.linkedIpoName != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onOpenLinkedIpo(article.linkedIpoId) },
            ) {
                Text(
                    text = "${article.linkedIpoName.substringBefore(" ")} IPO →",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun NewsCategoryBadge(category: NewsCategory) {
    val marketColors = LocalMarketColors.current
    val (bg, fg) = when (category) {
        NewsCategory.USA_IPOS -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        NewsCategory.UPCOMING -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
        NewsCategory.LISTING_ALLOTMENT -> marketColors.bullishContainer to marketColors.bullish
        NewsCategory.SME_BUZZ -> marketColors.smeContainer to marketColors.smeBadge
        NewsCategory.SEBI_FILINGS, NewsCategory.ALL -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = category.label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold,
        )
    }
}
