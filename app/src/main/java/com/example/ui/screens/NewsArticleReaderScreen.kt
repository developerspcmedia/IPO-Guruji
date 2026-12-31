package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.ads.AdBannerSlot
import com.example.ads.BannerAdPlacement
import com.example.ads.ConsentManager
import com.example.ads.NativeAdPlacement
import com.example.ads.NativeAdSlot
import com.example.data.model.IpoNewsArticle
import com.example.data.model.isOfficialIpoGuruji
import com.example.data.preferences.NewsReaderFontScale
import com.example.ui.components.NewsPublisherMiniBadge
import com.example.ui.components.glassBorderStroke
import com.example.ui.theme.InterSans
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.PlusJakartaSans
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.util.Locale

enum class ReaderViewMode {
    WEB,
    READER,
}

data class ReaderArticleContent(
    val title: String,
    val byline: String = "",
    val imageUrl: String = "",
    val paragraphs: List<String> = emptyList(),
    val isFallbackSummary: Boolean = false,
)

@Composable
fun NewsArticleReaderScreen(
    article: IpoNewsArticle,
    fontScale: NewsReaderFontScale,
    onSelectFontScale: (NewsReaderFontScale) -> Unit,
    onBack: () -> Unit,
    onOpenIpoDetail: (String) -> Unit,
    modifier: Modifier = Modifier,
    enableWebView: Boolean = true,
    onAdImpression: () -> Unit = {},
) {
    val context = LocalContext.current
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current
    val canRequestAds by ConsentManager.canRequestAds.collectAsStateWithLifecycle()

    val isOfficialArticle = remember(article.id, article.source, article.articleUrl) {
        article.isOfficialIpoGuruji
    }
    val initialUrl = remember(article.articleUrl) {
        val trimmed = article.articleUrl.trim()
        if (isAllowedWebScheme(trimmed)) trimmed else ""
    }
    // Policy compliance: never render ipoguruji.org inside an embedded raw WebView
    val hasWebUrl = initialUrl.isNotBlank() && enableWebView && !isOfficialArticle

    var viewMode by remember(article.id, hasWebUrl) {
        mutableStateOf(if (hasWebUrl) ReaderViewMode.WEB else ReaderViewMode.READER)
    }
    var currentUrl by remember(article.id) { mutableStateOf(initialUrl) }
    var loadProgress by remember(article.id) { mutableIntStateOf(0) }
    var isLoading by remember(article.id) { mutableStateOf(hasWebUrl) }
    var canGoBackInWeb by remember(article.id) { mutableStateOf(false) }
    var loadError by remember(article.id) { mutableStateOf<String?>(null) }
    var isExtractingReader by remember(article.id) { mutableStateOf(false) }
    var extractedContent by remember(article.id) {
        mutableStateOf<ReaderArticleContent?>(null)
    }
    var showFontMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val displayDomain = remember(currentUrl, article.source) {
        extractCleanDomain(currentUrl, article.source)
    }

    val effectiveShareUrl = remember(currentUrl, article.articleUrl) {
        currentUrl.ifBlank { article.articleUrl }.trim()
    }

    val runReaderExtraction: () -> Unit = {
        val wv = webViewRef
        if (wv == null || !hasWebUrl || loadError != null) {
            extractedContent = buildFallbackReaderContent(article)
            isExtractingReader = false
        } else {
            isExtractingReader = true
            runCatching {
                wv.evaluateJavascript(READER_EXTRACT_JS) { raw ->
                    extractedContent = parseExtractedReaderJson(
                        rawJsResult = raw.orEmpty(),
                        fallbackArticle = article,
                    )
                    isExtractingReader = false
                }
            }.onFailure {
                extractedContent = buildFallbackReaderContent(article)
                isExtractingReader = false
            }
        }
    }

    val switchToMode: (ReaderViewMode) -> Unit = { target ->
        viewMode = target
        if (target == ReaderViewMode.READER && extractedContent == null) {
            runReaderExtraction()
        }
    }

    val handleBackNavigation: () -> Unit = {
        val wv = webViewRef
        if (viewMode == ReaderViewMode.WEB && wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onBack()
        }
    }

    BackHandler(enabled = true) {
        handleBackNavigation()
    }

    LaunchedEffect(fontScale, webViewRef) {
        webViewRef?.settings?.textZoom = fontScale.webViewTextZoom
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { wv ->
                runCatching {
                    wv.stopLoading()
                    (wv.parent as? ViewGroup)?.removeView(wv)
                    wv.destroy()
                }
            }
            webViewRef = null
        }
    }

    val shareArticle: () -> Unit = {
        val shareText = buildString {
            append(article.title)
            if (effectiveShareUrl.isNotBlank()) {
                append("\n\n")
                append(effectiveShareUrl)
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, article.title)
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share article"))
        }
    }

    val openInExternalBrowser: () -> Unit = {
        if (effectiveShareUrl.isNotBlank() && isAllowedWebScheme(effectiveShareUrl)) {
            openInChromeCustomTab(context = context, url = effectiveShareUrl)
        }
    }

    val reloadArticle: () -> Unit = {
        loadError = null
        extractedContent = null
        val wv = webViewRef
        if (wv != null && hasWebUrl) {
            isLoading = true
            loadProgress = 10
            wv.reload()
        } else {
            extractedContent = buildFallbackReaderContent(article)
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("news_article_reader_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(
                color = glass.sheetFill,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = handleBackNavigation,
                            modifier = Modifier.testTag("news_reader_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            NewsPublisherMiniBadge(article = article, size = 24.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = article.source,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = InterSans,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = displayDomain,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = InterSans,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("news_reader_domain"),
                                )
                            }
                        }

                        if (hasWebUrl) {
                            val isReader = viewMode == ReaderViewMode.READER
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = if (isReader) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .clickable {
                                        switchToMode(
                                            if (isReader) ReaderViewMode.WEB else ReaderViewMode.READER,
                                        )
                                    }
                                    .testTag("news_reader_mode_toggle"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isReader) Icons.Rounded.Language else Icons.Rounded.AutoStories,
                                        contentDescription = if (isReader) "Switch to Web View" else "Switch to Reader Mode",
                                        tint = if (isReader) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = if (isReader) "Web" else "Reader",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = InterSans,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = if (isReader) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                }
                            }
                        }

                        Box {
                            IconButton(
                                onClick = { showFontMenu = true },
                                modifier = Modifier.testTag("news_reader_font_size_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.TextFields,
                                    contentDescription = "Adjust font size",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            DropdownMenu(
                                expanded = showFontMenu,
                                onDismissRequest = { showFontMenu = false },
                            ) {
                                NewsReaderFontScale.entries.forEach { preset ->
                                    val selected = preset == fontScale
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "${preset.label} (${preset.shortLabel})",
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            )
                                        },
                                        trailingIcon = if (selected) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = "Selected",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                        onClick = {
                                            onSelectFontScale(preset)
                                            showFontMenu = false
                                        },
                                        modifier = Modifier.testTag("news_reader_font_${preset.name.lowercase(Locale.US)}"),
                                    )
                                }
                            }
                        }

                        Box {
                            IconButton(
                                onClick = { showMoreMenu = true },
                                modifier = Modifier.testTag("news_reader_more_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "More options",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            DropdownMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Reload") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        reloadArticle()
                                    },
                                    modifier = Modifier.testTag("news_reader_reload_action"),
                                )
                                DropdownMenuItem(
                                    text = { Text("Share") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Share,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        shareArticle()
                                    },
                                    modifier = Modifier.testTag("news_reader_share_action"),
                                )
                                if (effectiveShareUrl.isNotBlank()) {
                                    DropdownMenuItem(
                                        text = { Text("Open in Browser") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        onClick = {
                                            showMoreMenu = false
                                            openInExternalBrowser()
                                        },
                                        modifier = Modifier.testTag("news_reader_open_browser_action"),
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = glass.hairline, thickness = 0.6.dp)

                    AnimatedVisibility(
                        visible = (isLoading && viewMode == ReaderViewMode.WEB) || isExtractingReader,
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(200)),
                    ) {
                        val normalized = (loadProgress / 100f).coerceIn(0.08f, 1f)
                        if (isExtractingReader) {
                            LinearProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = Color.Transparent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .testTag("news_reader_progress_bar"),
                            )
                        } else {
                            LinearProgressIndicator(
                                progress = { normalized },
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = Color.Transparent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .testTag("news_reader_progress_bar"),
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            if (!article.linkedIpoId.isNullOrBlank() && !article.linkedIpoName.isNullOrBlank()) {
                Surface(
                    color = glass.sheetFill,
                    border = BorderStroke(0.6.dp, glass.hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Button(
                            onClick = { onOpenIpoDetail(article.linkedIpoId) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 680.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("news_open_ipo_button"),
                        ) {
                            Text(
                                text = "View ${article.linkedIpoName} Details",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.navigationBarsPadding())
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Keep WebView mounted when available so toggling Web <-> Reader stays instant and preserves scroll/history.
            if (hasWebUrl) {
                val showWeb = viewMode == ReaderViewMode.WEB && loadError == null
                NewsWebViewContainer(
                    initialUrl = initialUrl,
                    fontScale = fontScale,
                    isVisible = showWeb,
                    context = context,
                    onWebViewReady = { webViewRef = it },
                    onProgressChanged = { progress ->
                        loadProgress = progress
                        isLoading = progress in 1..99
                    },
                    onPageStarted = { url ->
                        if (url.isNotBlank()) currentUrl = url
                        isLoading = true
                        loadError = null
                        extractedContent = null
                    },
                    onPageFinished = { wv, url ->
                        if (url.isNotBlank()) currentUrl = url
                        isLoading = false
                        loadProgress = 100
                        canGoBackInWeb = wv.canGoBack()
                        if (viewMode == ReaderViewMode.READER) {
                            runReaderExtraction()
                        }
                    },
                    onLoadError = { message ->
                        isLoading = false
                        loadError = message
                        if (extractedContent == null) {
                            extractedContent = buildFallbackReaderContent(article)
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(if (showWeb) 1f else 0f)
                        .testTag("news_reader_webview"),
                )
            }

            Crossfade(
                targetState = when {
                    viewMode == ReaderViewMode.READER -> "READER"
                    loadError != null -> "ERROR"
                    else -> "WEB"
                },
                animationSpec = tween(200),
                label = "news_reader_mode_crossfade",
            ) { state ->
                when (state) {
                    "READER" -> {
                        val content = extractedContent ?: buildFallbackReaderContent(article)
                        ReaderArticleView(
                            article = article,
                            content = content,
                            fontScale = fontScale,
                            isOfficialArticle = isOfficialArticle,
                            hasWebPage = hasWebUrl,
                            canRequestAds = canRequestAds,
                            onAdImpression = onAdImpression,
                            onSwitchToWeb = { switchToMode(ReaderViewMode.WEB) },
                            onOpenInBrowser = openInExternalBrowser,
                            onReload = reloadArticle,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                        )
                    }

                    "ERROR" -> {
                        ReaderErrorState(
                            message = loadError ?: "Unable to load this article right now.",
                            onRetry = reloadArticle,
                            onOpenReader = { switchToMode(ReaderViewMode.READER) },
                            onOpenInBrowser = openInExternalBrowser,
                            hasExternalUrl = effectiveShareUrl.isNotBlank(),
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                        )
                    }

                    else -> {
                        // WebView is visible underneath inside the Box.
                        Spacer(modifier = Modifier.size(0.dp))
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun NewsWebViewContainer(
    initialUrl: String,
    fontScale: NewsReaderFontScale,
    isVisible: Boolean,
    context: Context,
    onWebViewReady: (WebView) -> Unit,
    onProgressChanged: (Int) -> Unit,
    onPageStarted: (String) -> Unit,
    onPageFinished: (WebView, String) -> Unit,
    onLoadError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            runCatching {
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        allowFileAccess = false
                        allowContentAccess = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        setSupportMultipleWindows(false)
                        javaScriptCanOpenWindowsAutomatically = false
                        loadWithOverviewMode = true
                        useWideViewPort = true
                        builtInZoomControls = true
                        displayZoomControls = false
                        textZoom = fontScale.webViewTextZoom
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            onProgressChanged(newProgress)
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val targetUri = request?.url ?: return false
                            val scheme = targetUri.scheme?.lowercase(Locale.US).orEmpty()
                            if (scheme == "https" || scheme == "http") {
                                return false
                            }
                            if (scheme == "mailto" || scheme == "tel") {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, targetUri))
                                }
                            }
                            return true
                        }

                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            onPageStarted(url.orEmpty())
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (view != null) {
                                onPageFinished(view, url.orEmpty())
                            }
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?,
                        ) {
                            if (request?.isForMainFrame == true) {
                                val desc = error?.description?.toString().orEmpty()
                                onLoadError(
                                    if (desc.isNotBlank()) {
                                        "Couldn't load the full page ($desc)."
                                    } else {
                                        "Couldn't load the full page. Check your connection or switch to Reader Mode."
                                    },
                                )
                            }
                        }

                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: RenderProcessGoneDetail?,
                        ): Boolean {
                            onLoadError("The article view crashed. Tap Retry or read the clean summary.")
                            return true
                        }
                    }
                    onWebViewReady(this)
                    loadUrl(initialUrl)
                }
            }.getOrElse {
                onLoadError("Web preview isn't available on this device. Showing Reader Mode instead.")
                android.view.View(ctx)
            }
        },
        update = { view ->
            if (view is WebView) {
                view.visibility = if (isVisible) android.view.View.VISIBLE else android.view.View.INVISIBLE
                if (view.settings.textZoom != fontScale.webViewTextZoom) {
                    view.settings.textZoom = fontScale.webViewTextZoom
                }
            }
        },
    )
}

@Composable
private fun ReaderArticleView(
    article: IpoNewsArticle,
    content: ReaderArticleContent,
    fontScale: NewsReaderFontScale,
    isOfficialArticle: Boolean,
    hasWebPage: Boolean,
    canRequestAds: Boolean,
    onAdImpression: () -> Unit,
    onSwitchToWeb: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onReload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassStyle.current
    val marketColors = LocalMarketColors.current
    val scale = fontScale.bodyScaleFactor
    val titleSize = (24f * scale).sp
    val titleLineHeight = (31f * scale).sp
    val bodySize = (16f * scale).sp
    val bodyLineHeight = (25.5f * scale).sp

    Box(
        modifier = modifier,
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp)
                .testTag("news_reader_native_view"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isOfficialArticle) {
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = MaterialTheme.colorScheme.primary,
                    ) {
                        Text(
                            text = "IPO GURUJI DESK",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = InterSans,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp,
                            ),
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = article.category.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = InterSans,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Text(
                    text = "${article.readTimeMinutes} min read · ${article.publishedAgo}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = InterSans),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Text(
                text = content.title,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = titleSize,
                    lineHeight = titleLineHeight,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("news_reader_headline"),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NewsPublisherMiniBadge(article = article, size = 22.dp)
                Text(
                    text = if (content.byline.isNotBlank()) {
                        "${article.source} · ${content.byline}"
                    } else {
                        article.source
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = InterSans,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (content.imageUrl.isNotBlank()) {
                AsyncImage(
                    model = content.imageUrl,
                    contentDescription = article.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
            }

            if (content.isFallbackSummary) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = glass.cardFill,
                    border = glassBorderStroke(glass = glass, width = 1.dp, accentTint = null),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("news_reader_fallback_notice"),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Showing article summary",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = InterSans,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Full article text couldn't be extracted automatically (the publisher may require JavaScript or a subscription).",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = InterSans),
                            color = marketColors.mutedText,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (hasWebPage) {
                                TextButton(
                                    onClick = onSwitchToWeb,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Text("View Original Page")
                                }
                            }
                            if (article.articleUrl.isNotBlank()) {
                                TextButton(
                                    onClick = onOpenInBrowser,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Text("Open in Browser")
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = glass.hairline, thickness = 0.6.dp)

            content.paragraphs.forEachIndexed { idx, paragraph ->
                Text(
                    text = paragraph,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = InterSans,
                        fontSize = bodySize,
                        lineHeight = bodyLineHeight,
                        fontWeight = if (idx == 0) FontWeight.Medium else FontWeight.Normal,
                    ),
                    color = if (idx == 0) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
                    },
                )
                if (canRequestAds && idx == 1 && content.paragraphs.size >= 3) {
                    Spacer(modifier = Modifier.height(4.dp))
                    NativeAdSlot(
                        placement = NativeAdPlacement.PRIMARY,
                        onAdImpression = onAdImpression,
                        slotTag = "news_reader_native_ad",
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }

            if (canRequestAds && content.paragraphs.size < 3) {
                NativeAdSlot(
                    placement = NativeAdPlacement.PRIMARY,
                    onAdImpression = onAdImpression,
                    slotTag = "news_reader_native_ad",
                )
            }

            if (canRequestAds) {
                AdBannerSlot(
                    placement = BannerAdPlacement.SECONDARY,
                    onAdImpression = onAdImpression,
                    topPaddingWhenLoadedDp = 6,
                    roundedCardStyle = true,
                    slotTag = "news_reader_banner_ad",
                    containerTag = "news_reader_banner_ad_container",
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = glass.hairline, thickness = 0.6.dp)

            if (isOfficialArticle && article.articleUrl.isNotBlank()) {
                Button(
                    onClick = onOpenInBrowser,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("news_open_source_button"),
                ) {
                    Text(
                        text = "Read Full Guide on ipoguruji.org ↗",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (hasWebPage) {
                        OutlinedButton(
                            onClick = onSwitchToWeb,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Original", maxLines = 1)
                        }
                    }
                    if (article.articleUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = onOpenInBrowser,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("news_open_source_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Browser", maxLines = 1)
                        }
                    }
                    if (!hasWebPage && article.articleUrl.isBlank()) {
                        TextButton(onClick = onReload) {
                            Text("Refresh")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ReaderErrorState(
    message: String,
    hasExternalUrl: Boolean,
    onRetry: () -> Unit,
    onOpenReader: () -> Unit,
    onOpenInBrowser: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassStyle.current
    Box(
        modifier = modifier.padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = glass.cardFill,
            border = glassBorderStroke(glass = glass, width = 1.dp, accentTint = null),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .testTag("news_reader_error_card"),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(36.dp),
                )
                Text(
                    text = "Page unavailable",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = InterSans,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = InterSans),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onRetry,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("news_reader_retry_button"),
                    ) {
                        Text("Retry")
                    }
                    OutlinedButton(
                        onClick = onOpenReader,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize(),
                    ) {
                        Text("Read Summary")
                    }
                    if (hasExternalUrl) {
                        TextButton(
                            onClick = onOpenInBrowser,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize(),
                        ) {
                            Text("Open in Browser")
                        }
                    }
                }
            }
        }
    }
}

internal fun isAllowedWebScheme(rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    if (trimmed.isBlank()) return false
    val scheme = runCatching { URI(trimmed).scheme?.lowercase(Locale.US) }.getOrNull()
    return scheme == "https" || scheme == "http"
}

internal fun extractCleanDomain(rawUrl: String, fallbackSource: String): String {
    val host = runCatching {
        URI(rawUrl.trim()).host?.lowercase(Locale.US)?.trim()
    }.getOrNull()
        ?.removePrefix("www.")
        ?.removePrefix("m.")
        ?.removePrefix("amp.")
        .orEmpty()
    if (host.isNotBlank() && host.contains('.')) return host
    return fallbackSource
}

internal fun openInChromeCustomTab(context: Context, url: String) {
    if (!isAllowedWebScheme(url)) return
    val uri = Uri.parse(url)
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

internal fun buildFallbackReaderContent(article: IpoNewsArticle): ReaderArticleContent {
    val body = article.fullBody
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .ifEmpty {
            listOfNotNull(article.summary.trim().takeIf { it.isNotBlank() })
        }
    return ReaderArticleContent(
        title = article.title,
        imageUrl = article.imageUrl,
        paragraphs = body,
        isFallbackSummary = !article.isOfficialIpoGuruji,
    )
}

internal fun parseExtractedReaderJson(
    rawJsResult: String,
    fallbackArticle: IpoNewsArticle,
): ReaderArticleContent {
    val trimmed = rawJsResult.trim()
    if (trimmed.isBlank() || trimmed == "null") {
        return buildFallbackReaderContent(fallbackArticle)
    }
    return runCatching {
        // evaluateJavascript wraps returned strings in JSON quotes; unwrap once if quoted.
        val jsonText = if (trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            Json.decodeFromString<String>(trimmed)
        } else {
            trimmed
        }
        val obj = Json.parseToJsonElement(jsonText).jsonObject
        val title = obj["title"]?.jsonPrimitive?.content?.trim().orEmpty()
            .ifBlank { fallbackArticle.title }
        val byline = obj["byline"]?.jsonPrimitive?.content?.trim().orEmpty()
        val image = obj["imageUrl"]?.jsonPrimitive?.content?.trim().orEmpty()
            .ifBlank { fallbackArticle.imageUrl }
        val paragraphs = obj["paragraphs"]?.jsonArray
            ?.mapNotNull { el ->
                el.jsonPrimitive.content.trim().takeIf { it.length >= 25 }
            }
            ?.distinct()
            .orEmpty()

        if (paragraphs.size < 2) {
            buildFallbackReaderContent(fallbackArticle).copy(
                title = title,
                byline = byline,
                imageUrl = image,
            )
        } else {
            ReaderArticleContent(
                title = title,
                byline = byline,
                imageUrl = image,
                paragraphs = paragraphs,
                isFallbackSummary = false,
            )
        }
    }.getOrElse {
        buildFallbackReaderContent(fallbackArticle)
    }
}

private const val READER_EXTRACT_JS = """
(function() {
  try {
    var titleEl = document.querySelector('h1') || document.querySelector('meta[property="og:title"]');
    var title = titleEl ? (titleEl.tagName === 'META' ? titleEl.getAttribute('content') : titleEl.innerText) : document.title;
    var bylineEl = document.querySelector('[rel="author"], .byline, [itemprop="author"]');
    var byline = bylineEl ? (bylineEl.innerText || '').trim().slice(0, 80) : '';
    var ogImg = document.querySelector('meta[property="og:image"]');
    var imageUrl = ogImg ? (ogImg.getAttribute('content') || '') : '';
    var root = document.querySelector('article, [itemprop="articleBody"], main') || document.body;
    var nodes = root ? root.querySelectorAll('p') : [];
    var paragraphs = [];
    for (var i = 0; i < nodes.length; i++) {
      var p = nodes[i];
      if (p.closest('nav, header, footer, aside, form, .ad, .ads, .advertisement')) continue;
      var text = (p.innerText || '').replace(/\s+/g, ' ').trim();
      if (text.length >= 40 && paragraphs.indexOf(text) === -1) {
        paragraphs.push(text);
      }
      if (paragraphs.length >= 40) break;
    }
    return JSON.stringify({
      title: (title || '').trim(),
      byline: byline,
      imageUrl: imageUrl,
      paragraphs: paragraphs
    });
  } catch (e) {
    return '';
  }
})();
"""
