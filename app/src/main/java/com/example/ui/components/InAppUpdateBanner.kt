package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.InterSans
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMarketColors
import com.example.update.InAppUpdatePhase
import com.example.update.InAppUpdateUiState

@Composable
fun InAppUpdateBanner(
    state: InAppUpdateUiState,
    onDownloadClick: () -> Unit,
    onInstallClick: () -> Unit,
    onOpenPlayStoreClick: () -> Unit,
    onDismissClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current

    AnimatedVisibility(
        visible = state.isVisible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier,
    ) {
        val accentColor = when (state.phase) {
            InAppUpdatePhase.DOWNLOADED -> marketColors.bullish
            InAppUpdatePhase.FAILED -> marketColors.bearish
            else -> MaterialTheme.colorScheme.primary
        }
        val accentContainer = when (state.phase) {
            InAppUpdatePhase.DOWNLOADED -> marketColors.bullishContainer
            InAppUpdatePhase.FAILED -> marketColors.bearishContainer
            else -> MaterialTheme.colorScheme.primaryContainer
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("in_app_update_banner"),
            shape = RoundedCornerShape(16.dp),
            color = glass.cardFill,
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.40f)),
            shadowElevation = if (glass.isDark || glass.isGlass) 0.dp else 2.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(accentContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = when (state.phase) {
                                InAppUpdatePhase.DOWNLOADED -> Icons.Rounded.CheckCircle
                                InAppUpdatePhase.DOWNLOADING -> Icons.Rounded.Download
                                else -> Icons.Rounded.SystemUpdate
                            },
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        val titleText = when (state.phase) {
                            InAppUpdatePhase.AVAILABLE -> stringResource(R.string.in_app_update_available_title)
                            InAppUpdatePhase.DOWNLOADING -> {
                                val pct = state.progressPercent
                                if (pct != null) {
                                    stringResource(R.string.in_app_update_downloading_percent, pct)
                                } else {
                                    stringResource(R.string.in_app_update_downloading_title)
                                }
                            }
                            InAppUpdatePhase.DOWNLOADED -> stringResource(R.string.in_app_update_ready_title)
                            InAppUpdatePhase.INSTALLING -> stringResource(R.string.in_app_update_installing_title)
                            InAppUpdatePhase.FAILED -> stringResource(R.string.in_app_update_failed_title)
                            InAppUpdatePhase.NONE -> ""
                        }
                        val subtitleText = when (state.phase) {
                            InAppUpdatePhase.AVAILABLE -> stringResource(R.string.in_app_update_available_subtitle)
                            InAppUpdatePhase.DOWNLOADING -> stringResource(R.string.in_app_update_downloading_subtitle)
                            InAppUpdatePhase.DOWNLOADED -> stringResource(R.string.in_app_update_ready_subtitle)
                            InAppUpdatePhase.INSTALLING -> stringResource(R.string.in_app_update_installing_subtitle)
                            InAppUpdatePhase.FAILED -> stringResource(R.string.in_app_update_failed_subtitle)
                            InAppUpdatePhase.NONE -> ""
                        }
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = InterSans,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("in_app_update_title"),
                        )
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = InterSans,
                            ),
                            color = marketColors.mutedText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    when (state.phase) {
                        InAppUpdatePhase.AVAILABLE -> {
                            Button(
                                onClick = onDownloadClick,
                                shape = RoundedCornerShape(99.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("in_app_update_download_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.in_app_update_download_cta),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = InterSans,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    maxLines = 1,
                                )
                            }
                            IconButton(
                                onClick = onDismissClick,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("in_app_update_dismiss_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.in_app_update_dismiss_cd),
                                    tint = marketColors.mutedText,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        InAppUpdatePhase.DOWNLOADED -> {
                            Button(
                                onClick = onInstallClick,
                                shape = RoundedCornerShape(99.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = marketColors.bullish,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("in_app_update_install_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.in_app_update_install_cta),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = InterSans,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }

                        InAppUpdatePhase.FAILED -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                OutlinedButton(
                                    onClick = onOpenPlayStoreClick,
                                    shape = RoundedCornerShape(99.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("in_app_update_play_store_button"),
                                ) {
                                    Text(
                                        text = stringResource(R.string.in_app_update_play_store_cta),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = InterSans,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                                IconButton(
                                    onClick = onDismissClick,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("in_app_update_dismiss_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.in_app_update_dismiss_cd),
                                        tint = marketColors.mutedText,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        InAppUpdatePhase.DOWNLOADING,
                        InAppUpdatePhase.INSTALLING,
                        InAppUpdatePhase.NONE,
                        -> Unit
                    }
                }

                if (state.phase == InAppUpdatePhase.DOWNLOADING || state.phase == InAppUpdatePhase.INSTALLING) {
                    val progress = state.progressFraction
                    if (state.phase == InAppUpdatePhase.DOWNLOADING && progress != null) {
                        LinearProgressIndicator(
                            progress = { progress },
                            color = accentColor,
                            trackColor = accentColor.copy(alpha = 0.18f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .testTag("in_app_update_progress"),
                        )
                    } else {
                        LinearProgressIndicator(
                            color = accentColor,
                            trackColor = accentColor.copy(alpha = 0.18f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .testTag("in_app_update_progress"),
                        )
                    }
                }
            }
        }
    }
}
