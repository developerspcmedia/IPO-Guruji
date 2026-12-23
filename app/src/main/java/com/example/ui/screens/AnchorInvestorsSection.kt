package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AnchorInvestor
import com.example.data.model.IpoEntity
import com.example.ui.components.formatCrores
import com.example.ui.components.glassBorderStroke
import com.example.ui.theme.InterSans
import com.example.ui.theme.LocalGlassStyle
import java.util.Locale

private const val ANCHOR_INITIAL_VISIBLE_COUNT = 10

internal fun formatAnchorPercentage(pct: Double): String {
    val formatted = String.format(Locale.US, "%.2f", pct).trimEnd('0').trimEnd('.')
    return "$formatted%"
}

internal fun formatAnchorAllocationSummary(entry: AnchorInvestor): String {
    val amountText = entry.amountCr?.takeIf { it.isFinite() && it >= 0.0 }?.let { formatCrores(it) }
    val pctText = entry.pctAllocated?.takeIf { it.isFinite() && it >= 0.0 }?.let { formatAnchorPercentage(it) }
    return when {
        amountText != null && pctText != null -> "$amountText · $pctText"
        amountText != null -> amountText
        pctText != null -> pctText
        else -> "—"
    }
}

@Composable
internal fun AnchorInvestorsCard(
    ipo: IpoEntity,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassStyle.current
    val anchors = ipo.anchorInvestors
    val effectiveCount = if (ipo.anchorCount > 0) ipo.anchorCount else anchors.size
    val effectiveTotalCr = if (ipo.anchorTotalCr > 0.0) {
        ipo.anchorTotalCr
    } else {
        anchors.sumOf { (it.amountCr ?: 0.0).coerceAtLeast(0.0) }
    }
    var expanded by remember(ipo.id) { mutableStateOf(false) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("anchor_investors_card"),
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
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)) {
            Text(
                text = stringResource(R.string.anchor_investors_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("anchor_investors_title"),
            )

            if (anchors.isEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.anchor_investors_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("anchor_investors_empty_text"),
                )
            } else {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.anchor_investors_header,
                        effectiveCount,
                        formatCrores(effectiveTotalCr),
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = InterSans,
                        fontFeatureSettings = "tnum",
                    ),
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("anchor_investors_header"),
                )

                Spacer(modifier = Modifier.height(10.dp))

                val visibleRows = if (expanded) {
                    anchors
                } else {
                    anchors.take(ANCHOR_INITIAL_VISIBLE_COUNT)
                }

                visibleRows.forEachIndexed { idx, entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("anchor_investor_row_$idx")
                            .padding(vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = formatAnchorAllocationSummary(entry),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = InterSans,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    if (idx < visibleRows.lastIndex) {
                        HorizontalDivider(
                            color = glass.hairline,
                            thickness = 0.6.dp,
                        )
                    }
                }

                if (effectiveCount > ANCHOR_INITIAL_VISIBLE_COUNT && anchors.size > ANCHOR_INITIAL_VISIBLE_COUNT) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { expanded = !expanded },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("anchor_investors_toggle_btn"),
                    ) {
                        Text(
                            text = if (expanded) {
                                stringResource(R.string.anchor_investors_show_less)
                            } else {
                                stringResource(R.string.anchor_investors_show_all, effectiveCount)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.anchor_investors_footer),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("anchor_investors_footer"),
            )
        }
    }
}
