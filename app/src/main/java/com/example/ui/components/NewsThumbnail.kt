package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.model.IpoNewsArticle
import com.example.data.model.NewsSourceLogoResolver
import com.example.ui.theme.LocalMarketColors
import java.util.Locale

private val CompactThumbnailShape = RoundedCornerShape(14.dp)

@Composable
fun NewsCompactThumbnail(
    article: IpoNewsArticle,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
) {
    val marketColors = LocalMarketColors.current
    val context = LocalContext.current
    val imageLoader = rememberIpoImageLoader()
    val articleImageUrl = remember(article.imageUrl) { article.imageUrl.trim() }
    val sourceLogoUrl = remember(article.sourceLogoUrl, article.source, article.articleUrl) {
        resolveArticleSourceLogoUrl(article)
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CompactThumbnailShape)
            .border(
                width = 0.8.dp,
                color = marketColors.border.copy(alpha = 0.85f),
                shape = CompactThumbnailShape,
            )
            .testTag("news_compact_thumbnail_${article.id}"),
        contentAlignment = Alignment.Center,
    ) {
        if (articleImageUrl.isNotBlank()) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(articleImageUrl)
                    .crossfade(true)
                    .build(),
                imageLoader = imageLoader,
                contentDescription = "${article.source} news image",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("news_thumbnail_image_${article.id}"),
                loading = {
                    NewsSourceLogoTile(
                        sourceLogoUrl = sourceLogoUrl,
                        source = article.source,
                        articleId = article.id,
                        modifier = Modifier.fillMaxSize(),
                    )
                },
                error = {
                    NewsSourceLogoTile(
                        sourceLogoUrl = sourceLogoUrl,
                        source = article.source,
                        articleId = article.id,
                        modifier = Modifier.fillMaxSize(),
                    )
                },
            )
        } else {
            NewsSourceLogoTile(
                sourceLogoUrl = sourceLogoUrl,
                source = article.source,
                articleId = article.id,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Full-bleed magazine/newspaper editorial feature photo used for Cover Story,
 * Editor's Spotlight cards, and the long-form Article Reader sheet.
 * Falls back cleanly to a subtle tonal surface with the publisher's logo if the photo fails.
 */
@Composable
fun NewsEditorialFeaturePhoto(
    article: IpoNewsArticle,
    height: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    imageTag: String = "news_feature_photo_${article.id}",
    showBottomScrim: Boolean = true,
    fallbackLogoTopPadding: Dp = 0.dp,
    fallbackLogoBottomPadding: Dp = 0.dp,
    overlayContent: (@Composable BoxScope.() -> Unit)? = null,
) {
    val context = LocalContext.current
    val imageLoader = rememberIpoImageLoader()
    val articleImageUrl = remember(article.imageUrl) { article.imageUrl.trim() }
    val sourceLogoUrl = remember(article.sourceLogoUrl, article.source, article.articleUrl) {
        resolveArticleSourceLogoUrl(article)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (articleImageUrl.isNotBlank()) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(articleImageUrl)
                    .crossfade(true)
                    .build(),
                imageLoader = imageLoader,
                contentDescription = "${article.title} featured photograph",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(imageTag),
                loading = {
                    EditorialPhotoLoadingPlate(
                        sourceLogoUrl = sourceLogoUrl,
                        source = article.source,
                        articleId = article.id,
                        topPadding = fallbackLogoTopPadding,
                        bottomPadding = fallbackLogoBottomPadding,
                    )
                },
                error = {
                    EditorialPhotoLoadingPlate(
                        sourceLogoUrl = sourceLogoUrl,
                        source = article.source,
                        articleId = article.id,
                        topPadding = fallbackLogoTopPadding,
                        bottomPadding = fallbackLogoBottomPadding,
                    )
                },
            )
        } else {
            EditorialPhotoLoadingPlate(
                sourceLogoUrl = sourceLogoUrl,
                source = article.source,
                articleId = article.id,
                topPadding = fallbackLogoTopPadding,
                bottomPadding = fallbackLogoBottomPadding,
            )
        }

        if (showBottomScrim) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.08f),
                            0.42f to Color.Black.copy(alpha = 0.24f),
                            0.74f to Color.Black.copy(alpha = 0.72f),
                            1.0f to Color.Black.copy(alpha = 0.90f),
                        ),
                    ),
            )
        }

        if (overlayContent != null) {
            overlayContent()
        }
    }
}

@Composable
private fun EditorialPhotoLoadingPlate(
    sourceLogoUrl: String,
    source: String,
    articleId: String,
    topPadding: Dp = 0.dp,
    bottomPadding: Dp = 0.dp,
) {
    val colorScheme = MaterialTheme.colorScheme
    val plateShape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        colorScheme.surfaceVariant,
                        colorScheme.primaryContainer.copy(alpha = 0.65f),
                    ),
                ),
            )
            .padding(top = topPadding, bottom = bottomPadding),
        contentAlignment = Alignment.Center,
    ) {
        NewsSourceLogoTile(
            sourceLogoUrl = sourceLogoUrl,
            source = source,
            articleId = "${articleId}_plate",
            modifier = Modifier
                .size(60.dp)
                .clip(plateShape)
                .border(
                    width = 1.dp,
                    color = colorScheme.outlineVariant.copy(alpha = 0.65f),
                    shape = plateShape,
                ),
        )
    }
}

/**
 * Crisp micro publisher badge (18–22dp) placed inline in magazine bylines next to source name.
 */
@Composable
fun NewsPublisherMiniBadge(
    article: IpoNewsArticle,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    val marketColors = LocalMarketColors.current
    val context = LocalContext.current
    val imageLoader = rememberIpoImageLoader()
    val sourceLogoUrl = remember(article.sourceLogoUrl, article.source, article.articleUrl) {
        resolveArticleSourceLogoUrl(article)
    }
    val monogram = remember(article.source) { buildNewsSourceMonogram(article.source) }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (sourceLogoUrl.isNotBlank()) Color.White else MaterialTheme.colorScheme.surfaceVariant)
            .border(0.6.dp, marketColors.border.copy(alpha = 0.8f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (sourceLogoUrl.isNotBlank()) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(sourceLogoUrl)
                    .crossfade(true)
                    .build(),
                imageLoader = imageLoader,
                contentDescription = "${article.source} icon",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp),
                loading = {
                    MiniMonogramText(monogram)
                },
                error = {
                    MiniMonogramText(monogram)
                },
            )
        } else {
            MiniMonogramText(monogram)
        }
    }
}

@Composable
private fun MiniMonogramText(monogram: String) {
    Text(
        text = monogram.take(2),
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 7.5.sp,
            fontWeight = FontWeight.Bold,
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Clip,
    )
}

@Composable
fun NewsSourceLogoTile(
    sourceLogoUrl: String,
    source: String,
    articleId: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val imageLoader = rememberIpoImageLoader()
    val cleanLogoUrl = remember(sourceLogoUrl) { sourceLogoUrl.trim() }

    if (cleanLogoUrl.isBlank()) {
        NewsSourceMonogramFallback(
            source = source,
            articleId = articleId,
            modifier = modifier,
        )
        return
    }

    Box(
        modifier = modifier
            .background(Color.White)
            .testTag("news_source_logo_tile_$articleId"),
        contentAlignment = Alignment.Center,
    ) {
        SubcomposeAsyncImage(
            model = ImageRequest.Builder(context)
                .data(cleanLogoUrl)
                .crossfade(true)
                .build(),
            imageLoader = imageLoader,
            contentDescription = "$source logo",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp)
                .testTag("news_source_logo_image_$articleId"),
            loading = {
                NewsSourceMonogramFallback(
                    source = source,
                    articleId = articleId,
                    modifier = Modifier.fillMaxSize(),
                )
            },
            error = {
                NewsSourceMonogramFallback(
                    source = source,
                    articleId = articleId,
                    modifier = Modifier.fillMaxSize(),
                )
            },
        )
    }
}

@Composable
private fun NewsSourceMonogramFallback(
    source: String,
    articleId: String,
    modifier: Modifier = Modifier,
) {
    val monogram = remember(source) { buildNewsSourceMonogram(source) }
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .testTag("news_source_monogram_$articleId"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = monogram,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
    }
}

internal fun resolveArticleSourceLogoUrl(article: IpoNewsArticle): String {
    return article.sourceLogoUrl.trim().ifBlank {
        NewsSourceLogoResolver.resolveSourceLogoUrl(
            source = article.source,
            articleUrl = article.articleUrl,
        )
    }
}

internal fun buildNewsSourceMonogram(source: String): String {
    val trimmed = source.trim()
    if (trimmed.isBlank()) return "IPO"
    val lower = trimmed.lowercase(Locale.US)
    return when {
        lower.contains("economic times") || lower == "et ipo" || lower.startsWith("et ") -> "ET"
        lower.contains("livemint") || lower.contains("mint") -> "LM"
        lower.contains("moneycontrol") -> "MC"
        lower.contains("cnbc") -> "CNB"
        lower.contains("reuters") -> "RTR"
        lower.contains("nasdaq") -> "NDQ"
        lower.contains("marketwatch") -> "MW"
        lower.contains("globenewswire") -> "GNW"
        lower.contains("business standard") -> "BS"
        lower.contains("financial express") -> "FE"
        lower.contains("chittorgarh") -> "CHG"
        lower.contains("barron") -> "BAR"
        lower.contains("bloomberg") -> "BBG"
        lower.contains("sec ") || lower == "sec" || lower.contains("edgar") -> "SEC"
        lower.contains("google news") -> "GN"
        else -> {
            val words = trimmed
                .split(Regex("[^A-Za-z0-9]+"))
                .filter { it.isNotBlank() && it.lowercase(Locale.US) !in setOf("the", "of", "and", "in", "on") }
            when {
                words.size >= 2 -> words.take(3).joinToString("") { it.first().uppercaseChar().toString() }
                words.size == 1 -> words.first().take(3).uppercase(Locale.US)
                else -> "IPO"
            }
        }
    }
}
