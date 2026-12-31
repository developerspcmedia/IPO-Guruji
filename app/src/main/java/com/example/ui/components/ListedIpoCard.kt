package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.BoardType
import com.example.data.model.IpoDateUtils
import com.example.data.model.IpoEntity
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMarketColors
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.abs

const val LISTED_NSE_URL = "https://www.nseindia.com/market-data/all-upcoming-issues-ipo"
const val LISTED_BSE_URL = "https://www.bseindia.com"

@Composable
fun ListedTabDisclaimerCard(
    onOpenNse: () -> Unit,
    onOpenBse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("listed_tab_disclaimer_card"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (glass.isDark) 0.72f else 0.85f),
        border = BorderStroke(1.dp, marketColors.border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp),
                )
                Text(
                    text = stringResource(R.string.listed_tab_disclaimer_text),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("listed_tab_disclaimer_text"),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = onOpenNse,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("listed_disclaimer_nse_button"),
                ) {
                    Text(
                        text = stringResource(R.string.listed_tab_open_nse),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                }

                OutlinedButton(
                    onClick = onOpenBse,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, marketColors.border),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("listed_disclaimer_bse_button"),
                ) {
                    Text(
                        text = stringResource(R.string.listed_tab_open_bse),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

internal fun formatListedPriceAmount(listingPrice: Double?): String? {
    if (listingPrice == null || !listingPrice.isFinite() || listingPrice <= 0.0) return null
    val formatted = if (listingPrice % 1.0 == 0.0) {
        listingPrice.toLong().toString()
    } else {
        String.format(Locale.US, "%.2f", listingPrice)
            .trimEnd('0')
            .trimEnd('.')
    }
    return formatted.takeIf { it.isNotBlank() && it != "0" && it != "0.0" && it != "0.00" }
}

internal enum class ListingChangeTone {
    POSITIVE,
    NEGATIVE,
    NEUTRAL,
}

internal data class ListingChangeDisplay(
    val bracketText: String,
    val tone: ListingChangeTone,
)

internal fun formatListingPriceChange(
    listingPrice: Double?,
    priceHigh: Int,
): ListingChangeDisplay? {
    if (listingPrice == null || !listingPrice.isFinite() || listingPrice <= 0.0) return null
    if (priceHigh <= 0) return null
    val rawPct = ((listingPrice - priceHigh.toDouble()) / priceHigh.toDouble()) * 100.0
    if (!rawPct.isFinite()) return null
    val rounded = BigDecimal.valueOf(rawPct)
        .setScale(1, RoundingMode.HALF_UP)
        .toDouble()
    if (!rounded.isFinite()) return null
    return when {
        rounded > 0.0 -> ListingChangeDisplay(
            bracketText = String.format(Locale.US, "(+%.1f%%)", rounded),
            tone = ListingChangeTone.POSITIVE,
        )
        rounded < 0.0 -> ListingChangeDisplay(
            bracketText = String.format(Locale.US, "(-%.1f%%)", abs(rounded)),
            tone = ListingChangeTone.NEGATIVE,
        )
        else -> ListingChangeDisplay(
            bracketText = "(0.0%)",
            tone = ListingChangeTone.NEUTRAL,
        )
    }
}

@Composable
fun ListedIpoCard(
    ipo: IpoEntity,
    modifier: Modifier = Modifier,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val formattedListingDate = remember(ipo.listingDate) {
        IpoDateUtils.normalizeDateString(ipo.listingDate)
    }
    val formattedListingPrice = remember(ipo.listingPrice) {
        formatListedPriceAmount(ipo.listingPrice)
    }
    val listingPriceChange = remember(ipo.listingPrice, ipo.priceHigh) {
        formatListingPriceChange(ipo.listingPrice, ipo.priceHigh)
    }
    val boardLabel = when (ipo.boardType) {
        BoardType.MAINBOARD -> stringResource(R.string.listed_board_mainboard)
        BoardType.SME -> stringResource(R.string.listed_board_sme)
    }
    val isSme = ipo.boardType == BoardType.SME

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("listed_ipo_card_${ipo.id}"),
        shape = RoundedCornerShape(16.dp),
        color = glass.cardFill,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = glassBorderStroke(
            glass = glass,
            width = 1.dp,
            accentTint = null,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = ipo.companyName.trim(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("listed_ipo_name_${ipo.id}"),
                )

                Spacer(modifier = Modifier.width(10.dp))

                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = if (isSme) {
                        marketColors.smeContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    border = BorderStroke(
                        width = 0.8.dp,
                        color = if (isSme) {
                            marketColors.smeBadge.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                        },
                    ),
                    modifier = Modifier.testTag("listed_ipo_board_${ipo.id}"),
                ) {
                    Text(
                        text = boardLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSme) {
                            marketColors.smeBadge
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                }
            }

            if (formattedListingDate.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.listed_on_date, formattedListingDate),
                    style = MaterialTheme.typography.bodySmall,
                    color = marketColors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("listed_ipo_date_${ipo.id}"),
                )
            }

            if (formattedListingPrice != null) {
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.listed_price_label, formattedListingPrice),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .alignByBaseline()
                            .testTag("listed_ipo_price_${ipo.id}"),
                    )
                    if (listingPriceChange != null) {
                        val changeColor = when (listingPriceChange.tone) {
                            ListingChangeTone.POSITIVE -> marketColors.bullish
                            ListingChangeTone.NEGATIVE -> marketColors.bearish
                            ListingChangeTone.NEUTRAL -> marketColors.mutedText
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = listingPriceChange.bracketText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = changeColor,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .alignByBaseline()
                                .testTag("listed_ipo_price_change_${ipo.id}"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ListedPriceSourceNote(
    modifier: Modifier = Modifier,
) {
    val marketColors = LocalMarketColors.current
    Text(
        text = stringResource(R.string.listed_price_source_note),
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.sp,
            lineHeight = 13.sp,
        ),
        color = marketColors.mutedText,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .testTag("listed_tab_source_note"),
    )
}
