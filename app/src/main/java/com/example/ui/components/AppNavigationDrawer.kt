package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.Person
import com.example.BuildConfig
import com.example.R
import com.example.data.firebase.AdminAuthSession
import com.example.data.model.InvestorCategory
import com.example.ui.screens.openExternalUrl
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMarketColors

enum class DrawerMenuItemId {
    USER_PROFILE,
    ADMIN_DASHBOARD,
    HOME,
    MAINBOARD,
    SME,
    USA_IPOS,
    LISTED,
    IPO_CALENDAR,
    ALLOTMENT_ALERTS,
    ALLOTMENT_HUB,
    IPO_NEWS,
    MARKET_WRAP,
    COMPARE_IPOS,
    IPO_LIST_YEARWISE,
    SUBSCRIPTION_YEARWISE,
    FAQS,
    SETTINGS,
    CONTACT_US,
    SHARE_FRIENDS,
    RATE_APP,
    PRIVACY_POLICY,
    TERMS_CONDITIONS,
    EXIT_APP,
}

@Composable
fun AppNavigationDrawerSheet(
    activeItem: DrawerMenuItemId,
    liveIpoCount: Int,
    lastSyncedLabel: String,
    drawerWidth: Dp,
    onSelectItem: (DrawerMenuItemId) -> Unit,
    onQuickSyncCatalog: () -> Unit,
    adminSession: AdminAuthSession = AdminAuthSession(),
    userDisplayName: String = "",
    investorCategory: InvestorCategory = InvestorCategory.RETAIL,
    bookmarkedCount: Int = 0,
    activeOverrideCount: Int = 0,
    isAdminSigningIn: Boolean = false,
    onOpenUserProfile: () -> Unit = { onSelectItem(DrawerMenuItemId.USER_PROFILE) },
    onOpenAdminDashboard: () -> Unit = { onSelectItem(DrawerMenuItemId.ADMIN_DASHBOARD) },
    onAdminGoogleSignIn: () -> Unit = {},
    onAdminSignOut: () -> Unit = {},
    appVersionName: String = BuildConfig.VERSION_NAME,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val badgeOrange = Color(0xFFFF5A26)

    ModalDrawerSheet(
        modifier = modifier
            .width(drawerWidth)
            .fillMaxHeight()
            .testTag("app_navigation_drawer"),
        drawerContainerColor = glass.sheetFill,
        drawerContentColor = MaterialTheme.colorScheme.onSurface,
        drawerTonalElevation = 0.dp,
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 12.dp)
                    .testTag("drawer_scrollable_menu_list"),
            ) {
            Spacer(modifier = Modifier.height(10.dp))

            // Unified Investor Profile Card (Admin Dashboard button is strictly invisible to guests & normal users)
            DrawerUserProfileCard(
                authSession = adminSession,
                resolvedDisplayName = userDisplayName,
                investorCategory = investorCategory,
                bookmarkedCount = bookmarkedCount,
                activeOverrideCount = activeOverrideCount,
                isSigningIn = isAdminSigningIn,
                isProfileSelected = activeItem == DrawerMenuItemId.USER_PROFILE,
                isAdminSelected = activeItem == DrawerMenuItemId.ADMIN_DASHBOARD,
                onOpenUserProfile = onOpenUserProfile,
                onOpenAdminDashboard = onOpenAdminDashboard,
                onGoogleSignIn = onAdminGoogleSignIn,
                onSignOut = onAdminSignOut,
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Primary Menu Items
            DrawerMenuRow(
                icon = Icons.Outlined.Home,
                label = "Home",
                selected = activeItem == DrawerMenuItemId.HOME,
                testTag = "drawer_item_home",
                onClick = { onSelectItem(DrawerMenuItemId.HOME) },
            )
            DrawerMenuRow(
                icon = Icons.Outlined.Business,
                label = "Mainboard IPOs",
                selected = activeItem == DrawerMenuItemId.MAINBOARD,
                testTag = "drawer_item_mainboard",
                onClick = { onSelectItem(DrawerMenuItemId.MAINBOARD) },
            )
            DrawerMenuRow(
                icon = Icons.Outlined.RocketLaunch,
                label = "SME IPOs",
                selected = activeItem == DrawerMenuItemId.SME,
                testTag = "drawer_item_sme",
                onClick = { onSelectItem(DrawerMenuItemId.SME) },
            )
            DrawerMenuRow(
                icon = Icons.Outlined.Public,
                label = "USA IPOs",
                selected = activeItem == DrawerMenuItemId.USA_IPOS,
                badgeText = "NEW",
                badgeColor = badgeOrange,
                testTag = "drawer_item_usa_ipos",
                onClick = { onSelectItem(DrawerMenuItemId.USA_IPOS) },
            )
            DrawerMenuRow(
                icon = Icons.Outlined.CheckCircle,
                label = "Listed IPOs",
                selected = activeItem == DrawerMenuItemId.LISTED,
                testTag = "drawer_item_listed",
                onClick = { onSelectItem(DrawerMenuItemId.LISTED) },
            )
            DrawerMenuRow(
                icon = Icons.Outlined.CalendarMonth,
                label = "IPO Event Calendar",
                selected = activeItem == DrawerMenuItemId.IPO_CALENDAR,
                testTag = "drawer_item_ipo_calendar",
                onClick = { onSelectItem(DrawerMenuItemId.IPO_CALENDAR) },
            )
            DrawerMenuRow(
                icon = Icons.Outlined.NotificationsActive,
                label = "Allotment Alerts",
                selected = activeItem == DrawerMenuItemId.ALLOTMENT_ALERTS,
                badgeText = "NEW",
                badgeColor = badgeOrange,
                testTag = "drawer_item_allotment_alerts",
                onClick = { onSelectItem(DrawerMenuItemId.ALLOTMENT_ALERTS) },
            )
            DrawerMenuRow(
                icon = Icons.Outlined.Description,
                label = "Allotment Hub",
                selected = activeItem == DrawerMenuItemId.ALLOTMENT_HUB,
                testTag = "drawer_item_allotment_hub",
                onClick = { onSelectItem(DrawerMenuItemId.ALLOTMENT_HUB) },
            )
            DrawerMenuRow(
                icon = Icons.Outlined.Newspaper,
                label = "Market News",
                selected = activeItem == DrawerMenuItemId.IPO_NEWS,
                testTag = "drawer_item_news",
                onClick = { onSelectItem(DrawerMenuItemId.IPO_NEWS) },
            )
            DrawerMenuRow(
                icon = Icons.AutoMirrored.Outlined.ShowChart,
                label = "Market Wrap",
                selected = activeItem == DrawerMenuItemId.MARKET_WRAP,
                badgeText = "LIVE",
                badgeColor = marketColors.bullish,
                testTag = "drawer_item_market_wrap",
                onClick = { onSelectItem(DrawerMenuItemId.MARKET_WRAP) },
            )

            // REPORTS Section
            DrawerSectionHeader(title = "REPORTS")

            DrawerMenuRow(
                icon = Icons.Outlined.Balance,
                label = "Compare IPOs",
                selected = activeItem == DrawerMenuItemId.COMPARE_IPOS,
                badgeText = "NEW",
                badgeColor = badgeOrange,
                testTag = "drawer_item_compare_ipos",
                onClick = { onSelectItem(DrawerMenuItemId.COMPARE_IPOS) },
            )
            DrawerMenuRow(
                icon = Icons.AutoMirrored.Outlined.FormatListBulleted,
                label = "IPO List (Year-wise)",
                selected = activeItem == DrawerMenuItemId.IPO_LIST_YEARWISE,
                testTag = "drawer_item_ipo_list_yearwise",
                onClick = { onSelectItem(DrawerMenuItemId.IPO_LIST_YEARWISE) },
            )
            DrawerMenuRow(
                icon = Icons.AutoMirrored.Outlined.TrendingUp,
                label = "Subscription (Year-wise)",
                selected = activeItem == DrawerMenuItemId.SUBSCRIPTION_YEARWISE,
                testTag = "drawer_item_subscription_yearwise",
                onClick = { onSelectItem(DrawerMenuItemId.SUBSCRIPTION_YEARWISE) },
            )

            // OTHER Section
            DrawerSectionHeader(title = "OTHER")

            DrawerMenuRow(
                icon = Icons.AutoMirrored.Outlined.HelpOutline,
                label = "FAQs",
                selected = activeItem == DrawerMenuItemId.FAQS,
                testTag = "drawer_item_faqs",
                onClick = { onSelectItem(DrawerMenuItemId.FAQS) },
            )
            DrawerMenuRow(
                icon = Icons.Outlined.Settings,
                label = "Settings",
                selected = activeItem == DrawerMenuItemId.SETTINGS,
                testTag = "drawer_item_settings",
                onClick = { onSelectItem(DrawerMenuItemId.SETTINGS) },
            )
            DrawerMenuRow(
                icon = Icons.AutoMirrored.Outlined.Chat,
                label = "Contact Us",
                selected = activeItem == DrawerMenuItemId.CONTACT_US,
                testTag = "drawer_item_contact_us",
                onClick = { onSelectItem(DrawerMenuItemId.CONTACT_US) },
            )
            DrawerMenuRow(
                icon = Icons.Outlined.Share,
                label = "Share with Friends",
                selected = false,
                testTag = "drawer_item_share_friends",
                onClick = { onSelectItem(DrawerMenuItemId.SHARE_FRIENDS) },
            )
            DrawerMenuRow(
                icon = Icons.Outlined.StarOutline,
                label = stringResource(R.string.drawer_item_rate_app),
                selected = false,
                testTag = "drawer_item_rate_app",
                onClick = { onSelectItem(DrawerMenuItemId.RATE_APP) },
            )
            DrawerMenuRow(
                icon = Icons.Outlined.VerifiedUser,
                label = "Privacy Policy",
                selected = activeItem == DrawerMenuItemId.PRIVACY_POLICY,
                testTag = "drawer_item_privacy_policy",
                onClick = { onSelectItem(DrawerMenuItemId.PRIVACY_POLICY) },
            )
            DrawerMenuRow(
                icon = Icons.AutoMirrored.Outlined.Article,
                label = "Terms and Conditions",
                selected = activeItem == DrawerMenuItemId.TERMS_CONDITIONS,
                testTag = "drawer_item_terms_conditions",
                onClick = { onSelectItem(DrawerMenuItemId.TERMS_CONDITIONS) },
            )

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp),
                thickness = 0.8.dp,
                color = marketColors.border.copy(alpha = 0.7f),
            )
            Spacer(modifier = Modifier.height(6.dp))

                DrawerMenuRow(
                    icon = Icons.AutoMirrored.Outlined.ExitToApp,
                    label = "Exit App",
                    selected = false,
                    testTag = "drawer_item_exit_app",
                    onClick = { onSelectItem(DrawerMenuItemId.EXIT_APP) },
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 10.dp)
                    .testTag("drawer_fixed_footer"),
            ) {
                DrawerVisitWebsiteButton(
                    onClick = { openExternalUrl(context, OFFICIAL_WEBSITE_URL) },
                )
                Spacer(modifier = Modifier.height(6.dp))
                DrawerSocialRow(
                    onSocialClick = { socialLink ->
                        openDrawerSocialLink(context = context, link = socialLink)
                    },
                )
                DrawerVersionFooter(versionName = appVersionName)
            }
        }
    }
}

internal enum class DrawerSocialLink(
    val contentDescription: String,
    val url: String,
    val testTag: String,
    val preferPlayStoreApp: Boolean = false,
) {
    FACEBOOK(
        contentDescription = "Facebook",
        url = "https://www.facebook.com/ipoguruji.official",
        testTag = "drawer_social_facebook",
    ),
    INSTAGRAM(
        contentDescription = "Instagram",
        url = "https://www.instagram.com/ipoguruji.official",
        testTag = "drawer_social_instagram",
    ),
    TWITTER_X(
        contentDescription = "Twitter/X",
        url = "https://x.com/Devp_pcmedia",
        testTag = "drawer_social_twitter_x",
    ),
    YOUTUBE(
        contentDescription = "YouTube",
        url = "https://www.youtube.com/@DevelopersPCMedia",
        testTag = "drawer_social_youtube",
    ),
    TELEGRAM(
        contentDescription = "Telegram",
        url = "https://t.me/ipoguruji_org",
        testTag = "drawer_social_telegram",
    ),
    LINKEDIN(
        contentDescription = "LinkedIn",
        url = "https://www.linkedin.com/company/developers-pcmedia",
        testTag = "drawer_social_linkedin",
    ),
    WHATSAPP(
        contentDescription = "WhatsApp channel",
        url = "https://whatsapp.com/channel/0029Vb9ydpK59PwQMSexbb0g",
        testTag = "drawer_social_whatsapp",
    ),
    PLAY_STORE(
        contentDescription = "Play Store",
        url = "https://play.google.com/store/apps/dev?id=8510856189020345692",
        testTag = "drawer_social_play_store",
        preferPlayStoreApp = true,
    ),
}

private const val PLAY_STORE_PACKAGE_NAME = "com.android.vending"
private const val OFFICIAL_WEBSITE_URL = "https://ipoguruji.org/"

@Composable
private fun DrawerVisitWebsiteButton(
    onClick: () -> Unit,
) {
    val marketColors = LocalMarketColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.8.dp, marketColors.border.copy(alpha = 0.85f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("drawer_visit_website_button"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Public,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Visit Website",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = null,
                tint = marketColors.mutedText,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

internal fun openDrawerSocialLink(
    context: Context,
    link: DrawerSocialLink,
) {
    if (link.preferPlayStoreApp) {
        val playAppIntent = Intent(Intent.ACTION_VIEW, Uri.parse(link.url)).apply {
            setPackage(PLAY_STORE_PACKAGE_NAME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openedPlayApp = runCatching {
            context.startActivity(playAppIntent)
            true
        }.getOrDefault(false)
        if (openedPlayApp) return
    }
    openExternalUrl(context, link.url)
}

@Composable
private fun DrawerSocialRow(
    onSocialClick: (DrawerSocialLink) -> Unit,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val ringColor = if (glass.isDark) Color(0xFF0B0E16) else Color(0xFF1A202E)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.8.dp, marketColors.border.copy(alpha = 0.85f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .testTag("drawer_social_row"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            DrawerSocialLink.entries.chunked(4).forEach { rowLinks ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    rowLinks.forEach { link ->
                        DrawerSocialIconButton(
                            link = link,
                            ringColor = ringColor,
                            onClick = { onSocialClick(link) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerSocialIconButton(
    link: DrawerSocialLink,
    ringColor: Color,
    onClick: () -> Unit,
) {
    val badgeBrush = when (link) {
        DrawerSocialLink.FACEBOOK -> Brush.linearGradient(
            colors = listOf(Color(0xFF1877F2), Color(0xFF0E5FD8)),
        )
        DrawerSocialLink.INSTAGRAM -> Brush.linearGradient(
            colors = listOf(Color(0xFFF58529), Color(0xFFE1306C), Color(0xFF833AB4)),
        )
        DrawerSocialLink.TWITTER_X -> Brush.linearGradient(
            colors = listOf(Color(0xFF27272A), Color(0xFF09090B)),
        )
        DrawerSocialLink.YOUTUBE -> Brush.linearGradient(
            colors = listOf(Color(0xFFFF0033), Color(0xFFCC0029)),
        )
        DrawerSocialLink.TELEGRAM -> Brush.linearGradient(
            colors = listOf(Color(0xFF38BDF8), Color(0xFF0284C7)),
        )
        DrawerSocialLink.LINKEDIN -> Brush.linearGradient(
            colors = listOf(Color(0xFF0A66C2), Color(0xFF004182)),
        )
        DrawerSocialLink.WHATSAPP -> Brush.linearGradient(
            colors = listOf(Color(0xFF25D366), Color(0xFF128C7E)),
        )
        DrawerSocialLink.PLAY_STORE -> Brush.linearGradient(
            colors = listOf(Color(0xFF00C853), Color(0xFF00B0FF)),
        )
    }

    val isDark = LocalGlassStyle.current.isDark
    val effectiveRingColor = if (link == DrawerSocialLink.TWITTER_X && isDark) {
        Color(0xFF3F3F46)
    } else {
        ringColor
    }

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clip(CircleShape)
            .semantics(mergeDescendants = true) {
                contentDescription = link.contentDescription
                role = Role.Button
            }
            .clickable(onClick = onClick)
            .testTag(link.testTag),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .border(width = 1.dp, color = effectiveRingColor, shape = CircleShape)
                .padding(1.5.dp)
                .clip(CircleShape)
                .background(badgeBrush),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(13.dp)) {
                when (link) {
                    DrawerSocialLink.FACEBOOK -> drawFacebookGlyph()
                    DrawerSocialLink.INSTAGRAM -> drawInstagramGlyph()
                    DrawerSocialLink.TWITTER_X -> drawTwitterXGlyph()
                    DrawerSocialLink.YOUTUBE -> drawYouTubeGlyph()
                    DrawerSocialLink.TELEGRAM -> drawTelegramGlyph()
                    DrawerSocialLink.LINKEDIN -> drawLinkedInGlyph()
                    DrawerSocialLink.WHATSAPP -> drawWhatsAppGlyph()
                    DrawerSocialLink.PLAY_STORE -> drawPlayStoreGlyph()
                }
            }
        }
    }
}

private fun DrawScope.drawFacebookGlyph() {
    val w = size.width
    val h = size.height
    val path = Path().apply {
        moveTo(w * 0.58f, h * 0.94f)
        lineTo(w * 0.58f, h * 0.55f)
        lineTo(w * 0.72f, h * 0.55f)
        lineTo(w * 0.75f, h * 0.39f)
        lineTo(w * 0.58f, h * 0.39f)
        lineTo(w * 0.58f, h * 0.30f)
        cubicTo(w * 0.58f, h * 0.24f, w * 0.61f, h * 0.21f, w * 0.68f, h * 0.21f)
        lineTo(w * 0.76f, h * 0.21f)
        lineTo(w * 0.76f, h * 0.07f)
        cubicTo(w * 0.73f, h * 0.06f, w * 0.67f, h * 0.05f, w * 0.61f, h * 0.05f)
        cubicTo(w * 0.46f, h * 0.05f, w * 0.38f, h * 0.14f, w * 0.38f, h * 0.28f)
        lineTo(w * 0.38f, h * 0.39f)
        lineTo(w * 0.24f, h * 0.39f)
        lineTo(w * 0.24f, h * 0.55f)
        lineTo(w * 0.38f, h * 0.55f)
        lineTo(w * 0.38f, h * 0.94f)
        close()
    }
    drawPath(path = path, color = Color.White)
}

private fun DrawScope.drawInstagramGlyph() {
    val w = size.width
    val h = size.height
    val strokeWidth = w * 0.095f
    val inset = w * 0.12f
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(inset, inset),
        size = Size(w - inset * 2f, h - inset * 2f),
        cornerRadius = CornerRadius(w * 0.24f, h * 0.24f),
        style = Stroke(width = strokeWidth),
    )
    drawCircle(
        color = Color.White,
        radius = w * 0.19f,
        center = Offset(w * 0.5f, h * 0.5f),
        style = Stroke(width = strokeWidth),
    )
    drawCircle(
        color = Color.White,
        radius = w * 0.055f,
        center = Offset(w * 0.71f, h * 0.29f),
    )
}

private fun DrawScope.drawPlayStoreGlyph() {
    val w = size.width
    val h = size.height
    val triangle = Path().apply {
        moveTo(w * 0.22f, h * 0.14f)
        lineTo(w * 0.84f, h * 0.50f)
        lineTo(w * 0.22f, h * 0.86f)
        close()
    }
    drawPath(
        path = triangle,
        color = Color.White,
    )
    // Subtle Play prism diagonal facet lines
    val facetStroke = w * 0.045f
    drawLine(
        color = Color(0xFF009688).copy(alpha = 0.45f),
        start = Offset(w * 0.23f, h * 0.16f),
        end = Offset(w * 0.63f, h * 0.62f),
        strokeWidth = facetStroke,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = Color(0xFF0288D1).copy(alpha = 0.45f),
        start = Offset(w * 0.23f, h * 0.84f),
        end = Offset(w * 0.63f, h * 0.38f),
        strokeWidth = facetStroke,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawWhatsAppGlyph() {
    val w = size.width
    val h = size.height
    val stroke = w * 0.09f
    // Outer speech bubble circle with bottom-left notch
    drawArc(
        color = Color.White,
        startAngle = 145f,
        sweepAngle = 315f,
        useCenter = false,
        topLeft = Offset(w * 0.12f, h * 0.10f),
        size = Size(w * 0.78f, h * 0.78f),
        style = Stroke(width = stroke, cap = StrokeCap.Round),
    )
    // Bottom-left speech tail
    val tail = Path().apply {
        moveTo(w * 0.21f, h * 0.73f)
        lineTo(w * 0.13f, h * 0.90f)
        lineTo(w * 0.31f, h * 0.83f)
    }
    drawPath(
        path = tail,
        color = Color.White,
        style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    // Inner phone receiver curve
    val handset = Path().apply {
        moveTo(w * 0.39f, h * 0.35f)
        cubicTo(w * 0.36f, h * 0.46f, w * 0.50f, h * 0.62f, w * 0.64f, h * 0.61f)
    }
    drawPath(
        path = handset,
        color = Color.White,
        style = Stroke(width = w * 0.11f, cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawTwitterXGlyph() {
    val w = size.width
    val h = size.height
    // Bold main diagonal ribbon (top-left to bottom-right)
    val band = Path().apply {
        moveTo(w * 0.18f, h * 0.14f)
        lineTo(w * 0.34f, h * 0.14f)
        lineTo(w * 0.82f, h * 0.86f)
        lineTo(w * 0.66f, h * 0.86f)
        close()
    }
    drawPath(path = band, color = Color.White)
    // Crossing diagonal stroke (top-right to bottom-left)
    drawLine(
        color = Color.White,
        start = Offset(w * 0.79f, h * 0.16f),
        end = Offset(w * 0.21f, h * 0.84f),
        strokeWidth = w * 0.11f,
        cap = StrokeCap.Square,
    )
}

private fun DrawScope.drawYouTubeGlyph() {
    val w = size.width
    val h = size.height
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(w * 0.08f, h * 0.20f),
        size = Size(w * 0.84f, h * 0.60f),
        cornerRadius = CornerRadius(w * 0.18f, h * 0.18f),
    )
    val playTriangle = Path().apply {
        moveTo(w * 0.42f, h * 0.35f)
        lineTo(w * 0.66f, h * 0.50f)
        lineTo(w * 0.42f, h * 0.65f)
        close()
    }
    drawPath(path = playTriangle, color = Color(0xFFDD002C))
}

private fun DrawScope.drawTelegramGlyph() {
    val w = size.width
    val h = size.height
    val plane = Path().apply {
        moveTo(w * 0.88f, h * 0.18f)
        lineTo(w * 0.10f, h * 0.49f)
        lineTo(w * 0.38f, h * 0.60f)
        lineTo(w * 0.46f, h * 0.84f)
        lineTo(w * 0.59f, h * 0.69f)
        lineTo(w * 0.76f, h * 0.82f)
        close()
    }
    drawPath(path = plane, color = Color.White)
    // Inner paper fold crease
    drawLine(
        color = Color(0xFF0284C7).copy(alpha = 0.7f),
        start = Offset(w * 0.38f, h * 0.60f),
        end = Offset(w * 0.81f, h * 0.24f),
        strokeWidth = w * 0.055f,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawLinkedInGlyph() {
    val w = size.width
    val h = size.height
    // 'i' dot
    drawCircle(
        color = Color.White,
        radius = w * 0.09f,
        center = Offset(w * 0.25f, h * 0.23f),
    )
    // 'i' stem
    drawLine(
        color = Color.White,
        start = Offset(w * 0.25f, h * 0.40f),
        end = Offset(w * 0.25f, h * 0.81f),
        strokeWidth = w * 0.14f,
        cap = StrokeCap.Butt,
    )
    // 'n' left stem
    drawLine(
        color = Color.White,
        start = Offset(w * 0.48f, h * 0.40f),
        end = Offset(w * 0.48f, h * 0.81f),
        strokeWidth = w * 0.14f,
        cap = StrokeCap.Butt,
    )
    // 'n' rounded shoulder arch + right stem
    val nArch = Path().apply {
        moveTo(w * 0.48f, h * 0.54f)
        cubicTo(w * 0.52f, h * 0.41f, w * 0.79f, h * 0.39f, w * 0.79f, h * 0.58f)
        lineTo(w * 0.79f, h * 0.81f)
    }
    drawPath(
        path = nArch,
        color = Color.White,
        style = Stroke(width = w * 0.14f, cap = StrokeCap.Butt, join = StrokeJoin.Round),
    )
}

@Composable
private fun DrawerVersionFooter(versionName: String) {
    val cleanVersion = versionName.trim()
    if (cleanVersion.isEmpty()) return
    val marketColors = LocalMarketColors.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp, start = 20.dp, end = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.drawer_app_version, cleanVersion),
            style = MaterialTheme.typography.labelMedium.copy(
                fontFeatureSettings = "tnum",
                letterSpacing = 0.3.sp,
            ),
            color = marketColors.mutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("drawer_app_version_footer"),
        )
    }
}

@Composable
private fun DrawerUserProfileCard(
    authSession: AdminAuthSession,
    resolvedDisplayName: String,
    investorCategory: InvestorCategory,
    bookmarkedCount: Int,
    activeOverrideCount: Int,
    isSigningIn: Boolean,
    isProfileSelected: Boolean,
    isAdminSelected: Boolean,
    onOpenUserProfile: () -> Unit,
    onOpenAdminDashboard: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onSignOut: () -> Unit,
) {
    val marketColors = LocalMarketColors.current
    val isSelected = isProfileSelected || (authSession.isAuthorizedAdmin && isAdminSelected)
    val borderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        authSession.isAuthorizedAdmin -> marketColors.bullish.copy(alpha = 0.5f)
        else -> marketColors.border.copy(alpha = 0.75f)
    }
    val effectiveName = resolvedDisplayName.ifBlank { authSession.displayName }.ifBlank { "Investor" }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (isSelected) 1.2.dp else 0.8.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .testTag("drawer_user_profile_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            if (authSession.isAuthorizedAdmin) {
                                marketColors.bullishContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (authSession.isAuthorizedAdmin) {
                            Icons.Rounded.AdminPanelSettings
                        } else {
                            Icons.Rounded.Person
                        },
                        contentDescription = "Investor Profile",
                        tint = if (authSession.isAuthorizedAdmin) {
                            marketColors.bullish
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(20.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = if (authSession.isSignedIn) effectiveName else "Investor Profile",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (authSession.isAuthorizedAdmin) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = marketColors.bullishContainer,
                                modifier = Modifier.testTag("drawer_admin_verified_badge"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = marketColors.bullish,
                                        modifier = Modifier.size(10.dp),
                                    )
                                    Text(
                                        text = "ADMIN",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = marketColors.bullish,
                                    )
                                }
                            }
                        } else if (authSession.isSignedIn) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = marketColors.smeContainer,
                                modifier = Modifier.testTag("drawer_user_category_badge"),
                            ) {
                                Text(
                                    text = investorCategory.badgeLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = marketColors.smeBadge,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }

                    Text(
                        text = when {
                            authSession.isAuthorizedAdmin -> {
                                if (activeOverrideCount > 0) {
                                    "${authSession.email} • $activeOverrideCount overrides"
                                } else {
                                    authSession.email
                                }
                            }
                            authSession.isSignedIn -> {
                                if (bookmarkedCount > 0) {
                                    "${authSession.email} • $bookmarkedCount saved"
                                } else {
                                    authSession.email
                                }
                            }
                            else -> "Sign in to sync watchlist & alerts"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = marketColors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (authSession.isSignedIn) {
                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("drawer_user_sign_out_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = "Sign out",
                            tint = marketColors.mutedText,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (authSession.isAuthorizedAdmin) {
                // Owner admin sees both personal Profile and exclusive Admin Dashboard
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenAdminDashboard,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("drawer_open_admin_dashboard_button"),
                    ) {
                        Text(
                            text = "Admin Dashboard",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenUserProfile,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .testTag("drawer_open_user_profile_button"),
                    ) {
                        Text(
                            text = "My Profile",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            } else if (authSession.isSignedIn) {
                // Regular signed-in user sees ONLY their Investor Profile — zero Admin controls
                Button(
                    onClick = onOpenUserProfile,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("drawer_open_user_profile_button"),
                ) {
                    Text(
                        text = "Open Profile",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else {
                // Signed-out guest sees friendly Sign in + View Profile — zero Admin controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onGoogleSignIn,
                        enabled = !isSigningIn,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("drawer_google_sign_in_button"),
                    ) {
                        if (isSigningIn) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Text(
                                text = "Sign in",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenUserProfile,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("drawer_open_user_profile_button"),
                    ) {
                        Text(
                            text = "Profile",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerSectionHeader(title: String) {
    val marketColors = LocalMarketColors.current
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium.copy(
            letterSpacing = 0.9.sp,
            fontWeight = FontWeight.SemiBold,
        ),
        color = marketColors.mutedText,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
    )
}

@Composable
private fun DrawerMenuRow(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    badgeText: String? = null,
    badgeColor: Color = MaterialTheme.colorScheme.primary,
) {
    val rowBg = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
        Color.Transparent
    }
    val iconTint = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val textColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(rowBg)
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 15.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!badgeText.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(badgeColor)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                    ),
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }
    }
}
