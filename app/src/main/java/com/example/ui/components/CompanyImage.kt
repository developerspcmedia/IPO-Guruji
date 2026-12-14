package com.example.ui.components

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.SubcomposeAsyncImage
import coil.decode.SvgDecoder
import coil.request.ImageRequest
import com.example.data.model.BoardType
import com.example.ui.theme.LocalMarketColors
import okhttp3.OkHttpClient

object IpoImageLoader {
    @Volatile
    private var instance: ImageLoader? = null
    @Volatile
    private var cachedAppContext: Context? = null

    fun get(context: Context): ImageLoader {
        val appContext = context.applicationContext
        val current = instance
        if (current != null && cachedAppContext === appContext) {
            return current
        }
        return synchronized(this) {
            val recheck = instance
            if (recheck != null && cachedAppContext === appContext) {
                recheck
            } else {
                build(appContext).also {
                    instance = it
                    cachedAppContext = appContext
                }
            }
        }
    }

    private fun build(appContext: Context): ImageLoader {
        val okHttpClient = OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val original = chain.request()
                val host = original.url.host.lowercase()
                val userAgent = if (host.contains("wikimedia.org") || host.contains("wikipedia.org")) {
                    "IPOGuruji/1.0 (https://ipoguruji.app; developers.pcmedia@gmail.com)"
                } else {
                    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                }
                val request = original.newBuilder()
                    .header("User-Agent", userAgent)
                    .header("Accept", "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8")
                    .build()
                chain.proceed(request)
            }
            .build()

        return ImageLoader.Builder(appContext)
            .okHttpClient(okHttpClient)
            .components {
                add(SvgDecoder.Factory())
            }
            .crossfade(true)
            .build()
    }
}

@Composable
fun rememberIpoImageLoader(): ImageLoader {
    val context = LocalContext.current
    return remember(context) { IpoImageLoader.get(context) }
}

internal fun isGenericExchangePlaceholderLogo(url: String): Boolean {
    val trimmed = url.trim()
    if (trimmed.isBlank()) return true
    val lower = trimmed.lowercase()
    return lower.contains("bombay_stock_exchange_logo") ||
        lower.contains("bse_logo") ||
        lower.contains("bse-logo")
}

internal fun isGenericExchangePlaceholderBanner(url: String, companyName: String): Boolean {
    val trimmed = url.trim()
    if (trimmed.isBlank()) return true
    val lower = trimmed.lowercase()
    val nameLower = companyName.lowercase()
    if (nameLower.contains("bse") || nameLower.contains("bombay stock exchange")) {
        return false
    }
    return lower.contains("bombay_stock_exchange.jpg") ||
        lower.contains("bombay-stock-exchange.jpg") ||
        lower.contains("bse_-_bombay_stock_exchange")
}

private val COMPANY_BANNER_PALETTES: List<List<Color>> = listOf(
    listOf(Color(0xFF0C1C3C), Color(0xFF173673)),
    listOf(Color(0xFF0B2929), Color(0xFF115E59)),
    listOf(Color(0xFF1E1B4B), Color(0xFF3730A3)),
    listOf(Color(0xFF27173A), Color(0xFF6B21A8)),
    listOf(Color(0xFF0F2942), Color(0xFF0369A1)),
    listOf(Color(0xFF1C261F), Color(0xFF166534)),
    listOf(Color(0xFF2E1A16), Color(0xFF9A3412)),
    listOf(Color(0xFF1F2430), Color(0xFF334155)),
)

private fun companyBannerGradient(seed: String): Brush {
    val key = seed.trim().lowercase().ifBlank { "ipo" }
    val idx = (key.hashCode() and Int.MAX_VALUE) % COMPANY_BANNER_PALETTES.size
    return Brush.linearGradient(colors = COMPANY_BANNER_PALETTES[idx])
}

@Composable
fun CompanyLogo(
    logoUrl: String,
    companyName: String,
    shortCode: String,
    boardType: BoardType,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    width: Dp = size,
    height: Dp = size,
) {
    val marketColors = LocalMarketColors.current
    val context = LocalContext.current
    val imageLoader = rememberIpoImageLoader()
    val effectiveLogoUrl = remember(logoUrl) {
        logoUrl.trim().takeUnless { isGenericExchangePlaceholderLogo(it) }.orEmpty()
    }

    if (effectiveLogoUrl.isBlank()) {
        CompanyMonogram(
            shortCode = shortCode,
            boardType = boardType,
            companyName = companyName,
            modifier = modifier
                .size(width = width, height = height)
                .testTag("company_logo_$shortCode"),
        )
        return
    }

    Surface(
        modifier = modifier
            .size(width = width, height = height)
            .testTag("company_logo_$shortCode"),
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.dp, marketColors.border.copy(alpha = 0.65f)),
    ) {
        SubcomposeAsyncImage(
            model = ImageRequest.Builder(context)
                .data(effectiveLogoUrl)
                .crossfade(true)
                .build(),
            imageLoader = imageLoader,
            contentDescription = "$companyName logo",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            loading = {
                CompanyMonogram(
                    shortCode = shortCode,
                    boardType = boardType,
                    companyName = companyName,
                    modifier = Modifier.fillMaxSize(),
                )
            },
            error = {
                CompanyMonogram(
                    shortCode = shortCode,
                    boardType = boardType,
                    companyName = companyName,
                    modifier = Modifier.fillMaxSize(),
                )
            },
        )
    }
}

@Composable
fun CompanyBannerImage(
    bannerUrl: String,
    contentDescriptionName: String,
    headline: String,
    subheadline: String,
    modifier: Modifier = Modifier,
    height: Dp = 148.dp,
) {
    val context = LocalContext.current
    val imageLoader = rememberIpoImageLoader()
    val effectiveBannerUrl = remember(bannerUrl, contentDescriptionName) {
        bannerUrl.trim()
            .takeUnless { isGenericExchangePlaceholderBanner(it, contentDescriptionName) }
            .orEmpty()
    }
    val fallbackBrush = remember(contentDescriptionName) {
        companyBannerGradient(contentDescriptionName)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(14.dp))
            .background(fallbackBrush)
            .testTag("company_banner_image"),
    ) {
        if (effectiveBannerUrl.isNotBlank()) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(effectiveBannerUrl)
                    .crossfade(true)
                    .build(),
                imageLoader = imageLoader,
                contentDescription = "$contentDescriptionName industry image",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(fallbackBrush),
                    )
                },
                error = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(fallbackBrush),
                    )
                },
            )
        }

        // Bottom readability scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0x66091326),
                            Color(0xDD091326),
                        ),
                    ),
                ),
        )

        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subheadline,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFCBD5E1),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
