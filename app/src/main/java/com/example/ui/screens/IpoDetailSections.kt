package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.IpoDateUtils
import com.example.data.model.IpoEntity
import com.example.data.model.IpoFaqItem
import com.example.data.repository.LiveIpoCloudRepository
import com.example.ui.components.CompanyLogo
import com.example.ui.components.StatusPill
import com.example.ui.components.SubscriptionProgressBar
import com.example.ui.components.formatCrores
import com.example.ui.components.formatRupees
import com.example.ui.components.formatLongCount
import com.example.ui.components.formatSubX
import com.example.ui.components.glassBorderStroke
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import com.example.data.model.isSafeHttpsUrl
import com.example.ui.theme.InterSans
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMarketColors
import java.util.Locale

private val SIMPLE_EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

internal fun isSafeContactEmail(raw: String?): Boolean {
    val cleaned = raw?.trim().orEmpty()
    return cleaned.isNotEmpty() && cleaned.length <= 140 && SIMPLE_EMAIL_REGEX.matches(cleaned)
}

internal fun sanitizeDialPhone(raw: String?): String? {
    val cleaned = raw?.trim().orEmpty()
    if (cleaned.isEmpty() || cleaned.length > 60) return null
    val filtered = cleaned.filter { it.isDigit() || it in "+()- " }.trim()
    return filtered.takeIf { f -> f.any { it.isDigit() } }
}

private fun launchSafeEmailIntent(context: Context, email: String) {
    if (!isSafeContactEmail(email)) return
    runCatching {
        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${email.trim()}")))
    }
}

private fun launchSafeDialIntent(context: Context, phone: String) {
    val dial = sanitizeDialPhone(phone) ?: return
    runCatching {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$dial")))
    }
}

private fun launchSafeHttpsIntent(context: Context, url: String) {
    val cleaned = url.trim()
    if (!isSafeHttpsUrl(cleaned)) return
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(cleaned)))
    }
}

@Composable
internal fun DetailSectionCardContainer(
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
        content()
    }
}

@Composable
internal fun DetailHeroSummaryCard(
    ipo: IpoEntity,
    nowMs: Long = System.currentTimeMillis(),
) {
    val glass = LocalGlassStyle.current

    val allotmentPhaseLabel = IpoDateUtils.allotmentPhaseLabel(
        closeDate = ipo.closeDate,
        allotmentDate = ipo.allotmentDate,
        listingDate = ipo.listingDate,
        status = ipo.status,
        referenceTimeMs = nowMs,
    )
    val isAllotmentPhase = allotmentPhaseLabel != null
    val isBiddingOpen = IpoDateUtils.isBiddingOpenToday(
        openDate = ipo.openDate,
        closeDate = ipo.closeDate,
        listingDate = ipo.listingDate,
        status = ipo.status,
        referenceTimeMs = nowMs,
    )

    DetailSectionCardContainer(
        modifier = Modifier.testTag("detail_hero_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CompanyLogo(
                    logoUrl = ipo.logoUrl,
                    companyName = ipo.companyName,
                    shortCode = ipo.shortCode,
                    boardType = ipo.boardType,
                    width = 50.dp,
                    height = 38.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = ipo.companyName,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = InterSans,
                            fontWeight = FontWeight.ExtraBold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusPill(
                            status = ipo.status,
                            isAllotmentPhase = isAllotmentPhase,
                            isBiddingOpen = isBiddingOpen,
                            allotmentPhaseLabel = allotmentPhaseLabel,
                        )
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(
                                alpha = if (glass.isDark) 0.55f else 0.7f,
                            ),
                        ) {
                            Text(
                                text = "${ipo.boardType.displayLabel} · ${ipo.exchange}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class TimelineStageInfo(
    val shortDate: String,
    val fullDate: String,
    val label: String,
    val calendarHour: Int,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IpoScheduleTimelineCard(
    ipo: IpoEntity,
    modifier: Modifier = Modifier,
    nowMs: Long = System.currentTimeMillis(),
    isListed: Boolean = IpoDateUtils.isListingDateArrived(
        listingDate = ipo.listingDate,
        closeDate = ipo.closeDate,
        status = ipo.status,
        referenceTimeMs = nowMs,
    ),
    onOpenAllotmentPortal: () -> Unit = {},
) {
    val context = LocalContext.current
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val today = remember(nowMs) { IpoDateUtils.startOfDayMs(nowMs) }
    val closeMs = remember(ipo.closeDate, nowMs) { IpoDateUtils.parseFlexibleDateMs(ipo.closeDate, nowMs) }

    val activeStages = remember(ipo.openDate, ipo.closeDate, ipo.allotmentDate, ipo.listingDate, nowMs) {
        computeCompletedScheduleStages(ipo, nowMs)
    }
    val isCloseDateToday = closeMs != null && today == closeMs
    val highlightedStageIdx = when {
        activeStages >= 4 -> 3
        activeStages == 3 -> 2
        activeStages == 2 -> 1
        activeStages == 1 && isCloseDateToday -> 1
        else -> 0
    }
    var selectedStageIdx by remember(ipo.id, highlightedStageIdx) { mutableIntStateOf(highlightedStageIdx) }

    val stages = remember(ipo.id, ipo.openDate, ipo.closeDate, ipo.allotmentDate, ipo.listingDate) {
        listOf(
            TimelineStageInfo(
                shortDate = stripCurrentYear(ipo.openDate),
                fullDate = ipo.openDate,
                label = "Open",
                calendarHour = 10,
            ),
            TimelineStageInfo(
                shortDate = stripCurrentYear(ipo.closeDate),
                fullDate = ipo.closeDate,
                label = "Close",
                calendarHour = 10,
            ),
            TimelineStageInfo(
                shortDate = stripCurrentYear(ipo.allotmentDate),
                fullDate = ipo.allotmentDate,
                label = "Allotment*",
                calendarHour = 10,
            ),
            TimelineStageInfo(
                shortDate = stripCurrentYear(ipo.listingDate),
                fullDate = ipo.listingDate,
                label = "Listing*",
                calendarHour = 10,
            ),
        )
    }

    val stageStatusPill = when (activeStages) {
        4 -> "LISTED"
        3 -> "ALLOTMENT PHASE"
        2 -> "CLOSED"
        1 -> if (isCloseDateToday) "CLOSES TODAY" else "OPEN NOW"
        else -> "UPCOMING"
    }

    val pulseTransition = rememberInfiniteTransition(label = "timeline_stage_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "stage_halo_alpha",
    )

    val trimmedRegistrarName = ipo.registrarName.trim()
    val canCheckAllotment = !isListed && IpoDateUtils.isAllotmentCheckAvailable(
        ipo = ipo,
        referenceTimeMs = nowMs,
    )
    val preAllotmentDate = if (!isListed && !canCheckAllotment) {
        IpoDateUtils.preAllotmentDisplayDate(
            ipo = ipo,
            referenceTimeMs = nowMs,
        )
    } else {
        null
    }

    DetailSectionCardContainer(
        modifier = modifier.testTag("ipo_schedule_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "IPO Schedule",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = if (activeStages >= 4 || activeStages == 1) {
                            marketColors.bullishContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        },
                        modifier = Modifier.testTag("timeline_status_pill"),
                    ) {
                        Text(
                            text = stageStatusPill,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (activeStages >= 4 || activeStages == 1) {
                                marketColors.bullish
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                IconButton(
                    onClick = {
                        val stage = stages[selectedStageIdx]
                        launchAddIpoEventToCalendar(
                            context = context,
                            title = "${ipo.companyName} IPO ${stage.label.replace("*", "")}",
                            dateText = stage.fullDate,
                            description = "${ipo.companyName} ${stage.label.replace("*", "")} on ${stage.fullDate}",
                            hourOfDay = stage.calendarHour,
                        )
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("timeline_stage_calendar_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.EventAvailable,
                        contentDescription = "Add selected date to calendar",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val completedColor = marketColors.bullish
            val currentColor = MaterialTheme.colorScheme.primary
            val pendingTrackColor = MaterialTheme.colorScheme.surfaceVariant

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("visual_timeline_stepper"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (seg in 0 until 3) {
                        val segDone = activeStages >= 4 || (activeStages > 0 && (seg + 1) <= highlightedStageIdx)
                        val segActive = !segDone && activeStages > 0 && (seg + 1) == highlightedStageIdx + 1
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(
                                    when {
                                        segDone -> completedColor
                                        segActive -> currentColor.copy(alpha = 0.6f)
                                        else -> pendingTrackColor
                                    },
                                ),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    stages.forEachIndexed { idx, stage ->
                        val isCompleted = activeStages >= 4 || (activeStages > 0 && idx < highlightedStageIdx)
                        val isCurrent = !isCompleted && idx == highlightedStageIdx && activeStages > 0
                        val isSelected = idx == selectedStageIdx

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedStageIdx = idx }
                                .padding(vertical = 2.dp)
                                .testTag("timeline_stage_$idx"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier.size(30.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isCurrent || isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .alpha(if (isCurrent) pulseAlpha else 0.25f)
                                            .clip(CircleShape)
                                            .background(if (isCompleted) completedColor else currentColor),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isCompleted -> completedColor
                                                isCurrent -> currentColor
                                                else -> MaterialTheme.colorScheme.surface
                                            },
                                        )
                                        .border(
                                            width = if (isSelected) 2.dp else 1.2.dp,
                                            color = when {
                                                isCompleted -> completedColor
                                                isCurrent || isSelected -> currentColor
                                                else -> glass.hairline
                                            },
                                            shape = CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isCompleted) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "${stage.label} completed",
                                            tint = Color.White,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    } else {
                                        Text(
                                            text = "${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = InterSans,
                                                fontWeight = FontWeight.SemiBold,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = if (isCurrent) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            val hideAllotmentResultAwaited = isListed &&
                                idx == 2 &&
                                stage.shortDate.contains("result awaited", ignoreCase = true)
                            if (!hideAllotmentResultAwaited) {
                                Text(
                                    text = stage.shortDate,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = InterSans,
                                        fontWeight = if (isSelected || isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = if (isCompleted || isCurrent || isSelected) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stage.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        isSelected || isCurrent -> MaterialTheme.colorScheme.primary
                                        isCompleted -> marketColors.bullish
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    fontWeight = if (isSelected || isCompleted || isCurrent) {
                                        FontWeight.SemiBold
                                    } else {
                                        FontWeight.Normal
                                    },
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Merged Registrar footer + single Check Allotment action
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = glass.hairline, thickness = 0.6.dp)
            Spacer(modifier = Modifier.height(10.dp))

            if (trimmedRegistrarName.isBlank()) {
                Text(
                    text = "Registrar not confirmed yet. Check the IPO prospectus.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("registrar_not_confirmed_text"),
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Registrar",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = trimmedRegistrarName,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.End,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            val safeRegistrarEmail = ipo.registrarEmail.trim().takeIf { isSafeContactEmail(it) }
            val safeRegistrarPhone = sanitizeDialPhone(ipo.registrarPhone)
            if (safeRegistrarEmail != null || safeRegistrarPhone != null) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (safeRegistrarEmail != null) {
                        AssistChip(
                            onClick = { launchSafeEmailIntent(context, safeRegistrarEmail) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Email,
                                    contentDescription = "Email registrar",
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = {
                                Text(
                                    text = safeRegistrarEmail,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = glass.cardFill,
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("registrar_email_chip"),
                        )
                    }
                    if (safeRegistrarPhone != null) {
                        AssistChip(
                            onClick = { launchSafeDialIntent(context, safeRegistrarPhone) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Phone,
                                    contentDescription = "Call registrar",
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = {
                                Text(
                                    text = safeRegistrarPhone,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = InterSans,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = glass.cardFill,
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("registrar_phone_chip"),
                        )
                    }
                }
            }

            if (canCheckAllotment) {
                val buttonLabel = if (trimmedRegistrarName.isNotBlank()) {
                    "Check Allotment"
                } else {
                    "Check on Registrar Portal"
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onOpenAllotmentPortal,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("check_allotment_button"),
                ) {
                    Text(
                        text = buttonLabel,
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
            } else if (preAllotmentDate != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.allotment_status_opens_on, preAllotmentDate),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = InterSans,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("allotment_opens_on_notice"),
                )
            }
        }
    }
}

@Composable
internal fun LiveSubscriptionCard(
    ipo: IpoEntity,
    isRefreshingSubscription: Boolean = false,
    subscriptionStatusMessage: String? = null,
    subscriptionSourceStatuses: String? = null,
    isAutoPollingActive: Boolean = false,
    onRefreshSubscription: () -> Unit = {},
    onVerifySubscriptionOnline: () -> Unit = {},
    bottomContent: (@Composable () -> Unit)? = null,
) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    val maxScale = maxOf(
        ipo.qibSubX,
        ipo.niiCombinedSubX,
        ipo.bNiiSubX,
        ipo.sNiiSubX,
        ipo.retailSubX,
        ipo.employeeSubX,
        ipo.totalSubX,
        1.0,
    )

    val isClosedOrListedUntracked = ipo.isClosedOrListed() && !ipo.hasSubscriptionData
    val headerAsOfDateTime = if (ipo.subscriptionUpdatedAtMs > 0L) {
        LiveIpoCloudRepository.formatSubscriptionAsOfDateTime(ipo.subscriptionUpdatedAtMs)
    } else {
        ""
    }
    val isLiveByDate = IpoDateUtils.isBiddingOpenToday(
        openDate = ipo.openDate,
        closeDate = ipo.closeDate,
        listingDate = ipo.listingDate,
        status = ipo.status,
    )

    DetailSectionCardContainer(
        modifier = Modifier.testTag("live_subscription_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "Subscription",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isLiveByDate || isAutoPollingActive) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = marketColors.bullishContainer,
                        ) {
                            Text(
                                text = if (isAutoPollingActive) "AUTO-LIVE" else "LIVE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = marketColors.bullish,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                if (!isClosedOrListedUntracked) {
                    IconButton(
                        onClick = onRefreshSubscription,
                        enabled = !isRefreshingSubscription,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("refresh_live_subscription_button"),
                    ) {
                        if (isRefreshingSubscription) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh live subscription",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            if (isClosedOrListedUntracked) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp)
                        .testTag("subscription_not_tracked_message"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Final subscription was not tracked for this IPO",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                val totalColor = if (ipo.totalSubX >= 1.0) {
                    marketColors.bullish
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (ipo.totalSubX > 0.0) {
                            "${String.format(Locale.US, "%.2f", ipo.totalSubX)}x"
                        } else {
                            "Yet to Open"
                        },
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = InterSans,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = totalColor,
                    )
                    if (ipo.totalSubX > 0.0) {
                        Text(
                            text = "Total",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                }

                if (headerAsOfDateTime.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = headerAsOfDateTime,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = InterSans,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("live_subscription_as_of_date"),
                    )
                }
                if (!subscriptionStatusMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = subscriptionStatusMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("live_subscription_sync_status"),
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                val neutralBar = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SubscriptionProgressBar(
                        label = "QIB",
                        multiplier = ipo.qibSubX,
                        maxScale = maxScale,
                        barColor = if (ipo.qibSubX >= 1.0) marketColors.bullish else neutralBar,
                    )
                    SubscriptionProgressBar(
                        label = "NII (HNI)",
                        multiplier = ipo.niiCombinedSubX,
                        maxScale = maxScale,
                        barColor = if (ipo.niiCombinedSubX >= 1.0) marketColors.bullish else neutralBar,
                    )
                    SubscriptionProgressBar(
                        label = "bNII (> ₹10L)",
                        multiplier = ipo.bNiiSubX,
                        maxScale = maxScale,
                        barColor = if (ipo.bNiiSubX >= 1.0) marketColors.bullish else neutralBar,
                    )
                    SubscriptionProgressBar(
                        label = "sNII (₹2L–₹10L)",
                        multiplier = ipo.sNiiSubX,
                        maxScale = maxScale,
                        barColor = if (ipo.sNiiSubX >= 1.0) marketColors.bullish else neutralBar,
                    )
                    SubscriptionProgressBar(
                        label = "Retail",
                        multiplier = ipo.retailSubX,
                        maxScale = maxScale,
                        barColor = if (ipo.retailSubX >= 1.0) marketColors.bullish else neutralBar,
                    )
                    if (ipo.employeeSubX > 0.0) {
                        SubscriptionProgressBar(
                            label = "Employee",
                            multiplier = ipo.employeeSubX,
                            maxScale = maxScale,
                            barColor = if (ipo.employeeSubX >= 1.0) marketColors.bullish else neutralBar,
                        )
                    }
                }
            }

            if (bottomContent != null) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = glass.hairline, thickness = 0.6.dp)
                bottomContent()
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onVerifySubscriptionOnline,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("verify_subscription_exchange_btn"),
                ) {
                    Text(
                        text = "Verify NSE/BSE",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Verify live subscription on exchange",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun IpoDetailsBreakdownCard(ipo: IpoEntity) {
    val glass = LocalGlassStyle.current
    val totalShares = ipo.totalIssueShares
    val priceBandText = if (ipo.priceHigh > 0) {
        if (ipo.priceLow > 0 && ipo.priceLow != ipo.priceHigh) {
            "₹${ipo.priceLow}–₹${ipo.priceHigh}"
        } else {
            "₹${ipo.priceHigh}"
        }
    } else {
        "TBA"
    }
    val lotSizeText = if (ipo.lotSize > 0) "${ipo.lotSize} shares" else "TBA"
    val breakdown = remember(ipo.id, ipo.freshIssueCr, ipo.ofsCr, ipo.issueSizeCr) {
        FreshVsOfsAnalyzer.analyze(ipo)
    }
    val validLeadManagers = remember(ipo.leadManagers) {
        ipo.leadManagers
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals("Not available", ignoreCase = true) }
    }
    val valueStyle = MaterialTheme.typography.bodyMedium.copy(
        fontFamily = InterSans,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    )

    DetailSectionCardContainer(
        modifier = Modifier.testTag("ipo_details_breakdown_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        ) {
            Text(
                text = "IPO Details",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Price Band",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = priceBandText,
                        style = valueStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Lot Size",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = lotSizeText,
                        style = valueStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = glass.hairline, thickness = 0.6.dp)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Face Value",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "₹${ipo.faceValue} per share",
                        style = valueStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Listing At",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = ipo.exchange,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = glass.hairline, thickness = 0.6.dp)
            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Issue Size",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (totalShares > 0L) {
                    "${formatLongCount(totalShares)} shares (aggregating up to ${formatCrores(ipo.issueSizeCr)})"
                } else {
                    formatCrores(ipo.issueSizeCr)
                },
                style = valueStyle,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (breakdown != null) {
                Spacer(modifier = Modifier.height(8.dp))
                if (breakdown.ofsCr > 0.0) {
                    val freshWeight = (breakdown.freshPercent / 100.0).toFloat().coerceIn(0f, 1f)
                    val ofsWeight = (1f - freshWeight).coerceIn(0f, 1f)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                    ) {
                        if (freshWeight > 0.005f) {
                            Box(
                                modifier = Modifier
                                    .weight(freshWeight)
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                        if (ofsWeight > 0.005f) {
                            Box(
                                modifier = Modifier
                                    .weight(ofsWeight)
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Fresh ${formatCrores(breakdown.freshCr)} (${String.format(Locale.US, "%.0f%%", breakdown.freshPercent)}) · OFS ${formatCrores(breakdown.ofsCr)} (${String.format(Locale.US, "%.0f%%", breakdown.ofsPercent)})",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = InterSans,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "Fresh issue ${formatCrores(breakdown.freshCr)} · OFS nil",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = InterSans,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (validLeadManagers.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = glass.hairline, thickness = 0.6.dp)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Lead Managers",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = validLeadManagers.joinToString(", "),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            val employeeDiscountText = ipo.employeeDiscount.trim().takeIf { it.isNotEmpty() }
            val marketMakerNameText = ipo.marketMakerName.trim().takeIf { it.isNotEmpty() }
            val marketMakerSharesText = ipo.marketMakerShares.trim().takeIf { it.isNotEmpty() }
            val impliedMarketCapCr = ipo.valuation.marketCapCr.takeIf { it.isFinite() && it > 0.0 }

            if (employeeDiscountText != null || impliedMarketCapCr != null) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = glass.hairline, thickness = 0.6.dp)
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (employeeDiscountText != null) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("detail_employee_discount"),
                        ) {
                            Text(
                                text = "Employee Discount",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = employeeDiscountText,
                                style = valueStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    if (impliedMarketCapCr != null) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("detail_implied_market_cap"),
                        ) {
                            Text(
                                text = "Implied Market Cap",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = formatCrores(impliedMarketCapCr),
                                style = valueStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    if (employeeDiscountText == null || impliedMarketCapCr == null) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            if (marketMakerNameText != null || marketMakerSharesText != null) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = glass.hairline, thickness = 0.6.dp)
                Spacer(modifier = Modifier.height(10.dp))
                Column(modifier = Modifier.fillMaxWidth().testTag("detail_market_maker")) {
                    Text(
                        text = "SME Market Maker",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = listOfNotNull(marketMakerNameText, marketMakerSharesText).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
internal fun KnowBeforeInvestingCard(ipo: IpoEntity) {
    val marketColors = LocalMarketColors.current
    val glass = LocalGlassStyle.current
    if (ipo.strengths.isEmpty() && ipo.risks.isEmpty()) return
    var selectedTab by remember { mutableIntStateOf(0) }

    DetailSectionCardContainer(
        modifier = Modifier.testTag("know_before_investing_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        ) {
            Text(
                text = "Know Before Investing",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("Strengths" to 0, "Risks" to 1).forEach { (label, idx) ->
                    val isSelected = selectedTab == idx
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clickable { selectedTab = idx }
                            .testTag("kbi_tab_${label.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(
                                    if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        glass.hairline
                                    },
                                ),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val itemsToShow = if (selectedTab == 0) ipo.strengths else ipo.risks
            val iconTint = if (selectedTab == 0) marketColors.bullish else marketColors.bearish
            val bulletIcon = if (selectedTab == 0) Icons.Outlined.ThumbUp else Icons.Outlined.WarningAmber

            if (itemsToShow.isEmpty()) {
                Text(
                    text = if (selectedTab == 0) {
                        "Key strengths are available after the RHP is parsed. Check the RHP for details."
                    } else {
                        "Key risk factors are available after the RHP is parsed. Check the RHP for details."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsToShow.forEach { point ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = bulletIcon,
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier
                                    .size(16.dp)
                                    .padding(top = 2.dp),
                            )
                            Text(
                                text = IpoDateUtils.decodeHtmlEntities(point),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun isValidHttpsRegistrarUrl(url: String): Boolean =
    IpoDateUtils.isValidHttpsRegistrarUrl(url)

@Composable
internal fun IpoDisclaimerCard() {
    DetailSectionCardContainer(
        modifier = Modifier.testTag("ipo_disclaimer_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Disclaimer",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(id = R.string.ipo_detail_public_data_note),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "All IPO schedules, price bands, lot sizes, and subscription figures are compiled for informational purposes only. Review the official SEBI Red Herring Prospectus (RHP) and consult a qualified financial advisor before making any investment decision.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun stripCurrentYear(raw: String): String {
    return raw.trim().replace(Regex("\\s+20\\d{2}$"), "")
}

internal fun computeCompletedScheduleStages(
    ipo: IpoEntity,
    nowMs: Long = System.currentTimeMillis(),
): Int {
    val today = IpoDateUtils.startOfDayMs(nowMs)
    val openMs = IpoDateUtils.parseFlexibleDateMs(ipo.openDate, nowMs)
    val closeMs = IpoDateUtils.parseFlexibleDateMs(ipo.closeDate, nowMs)
    val allotMs = IpoDateUtils.parseFlexibleDateMs(ipo.allotmentDate, nowMs)
    val listMs = IpoDateUtils.parseFlexibleDateMs(ipo.listingDate, nowMs)

    if (listMs != null && today >= listMs) return 4
    if (allotMs != null && today >= allotMs) return 3
    if (closeMs != null && today > closeMs) return 2
    if (openMs != null && today >= openMs) return 1
    return 0
}

internal fun resolveSubscriptionSourceFooter(ipo: IpoEntity): String? {
    val rawLabel = ipo.subscriptionSourceLabel.trim()
    if (rawLabel.isBlank()) return null

    val withoutSourcePrefix = rawLabel.removePrefix("Source:").trim()
    val segments = withoutSourcePrefix.split("•")
        .map { it.trim() }
        .filter { seg ->
            seg.isNotBlank() &&
                !seg.contains("gmp", ignoreCase = true) &&
                !seg.startsWith("as of ", ignoreCase = true) &&
                !Regex(
                    "^\\d{1,2}\\s+[A-Za-z]{3}(?:\\s+\\d{4})?,?\\s*\\d{1,2}:\\d{2}\\s*(?:AM|PM)(?:\\s*IST)?$",
                    RegexOption.IGNORE_CASE,
                ).matches(seg) &&
                !Regex("^\\d{1,2}:\\d{2}\\s*(?:AM|PM)(?:\\s*IST)?$", RegexOption.IGNORE_CASE).matches(seg)
        }

    if (segments.isEmpty()) return null
    val joined = segments.joinToString(" • ")

    if (joined.contains("NSE only (partial)", ignoreCase = true) ||
        joined.contains("NSE_ONLY", ignoreCase = true)
    ) {
        return "Source: NSE only (partial)"
    }

    if (joined.contains("InvestorGain", ignoreCase = true)) {
        return when {
            joined.contains("NSE + BSE", ignoreCase = true) ||
                joined.contains("NSE+BSE", ignoreCase = true) ||
                joined.contains("COMBINED", ignoreCase = true) ->
                "Source: InvestorGain (NSE + BSE combined)"
            joined.contains("single exchange", ignoreCase = true) ||
                joined.contains("complete", ignoreCase = true) ->
                "Source: InvestorGain (single exchange, final)"
            else -> "Source: InvestorGain"
        }
    }

    if (segments.size == 1 && !joined.contains(" ")) {
        val friendly = LiveIpoCloudRepository.formatSourceDisplayName(joined)
        return if (friendly.isNotBlank()) "Source: $friendly" else null
    }

    return "Source: $joined"
}

internal fun buildDisplayFaqs(ipo: IpoEntity): List<IpoFaqItem> {
    val provided = ipo.faqs
        .mapNotNull { item ->
            val q = item.question.trim()
            val a = item.answer.trim()
            if (q.isEmpty() || a.isEmpty()) null else IpoFaqItem(question = q, answer = a)
        }
        .take(15)
    if (provided.isNotEmpty()) return provided

    val name = ipo.companyName.trim().ifBlank { "this company" }
    val bandText = when {
        ipo.priceHigh > 0 && ipo.priceLow > 0 && ipo.priceLow != ipo.priceHigh ->
            "₹${ipo.priceLow} to ₹${ipo.priceHigh} per share"
        ipo.priceHigh > 0 -> "₹${ipo.priceHigh} per share"
        else -> "to be announced"
    }
    val lotText = if (ipo.lotSize > 0 && ipo.minInvestment > 0) {
        "${ipo.lotSize} shares per lot, requiring a minimum retail investment of ${formatRupees(ipo.minInvestment)} at the upper price band."
    } else if (ipo.lotSize > 0) {
        "${ipo.lotSize} shares per lot. The minimum investment amount will update once the price band is confirmed."
    } else {
        "The lot size and minimum investment amount will be announced in the official prospectus."
    }
    val registrarText = ipo.registrarName.trim().let { reg ->
        if (reg.isNotEmpty()) {
            "$reg is the registrar for the $name IPO. Investors can check allotment status on the registrar portal once finalized."
        } else {
            "The official registrar for the $name IPO has not been confirmed yet. Check the RHP for details."
        }
    }

    return listOf(
        IpoFaqItem(
            question = "When does the $name IPO open and close?",
            answer = "Bidding opens on ${ipo.openDate} and closes on ${ipo.closeDate}.",
        ),
        IpoFaqItem(
            question = "When are the $name IPO allotment and listing dates?",
            answer = "Tentative allotment is scheduled for ${ipo.allotmentDate}, with listing expected on ${ipo.listingDate} on ${ipo.exchange}.",
        ),
        IpoFaqItem(
            question = "What is the price band of the $name IPO?",
            answer = "The price band for the $name IPO is $bandText.",
        ),
        IpoFaqItem(
            question = "What is the lot size and minimum investment?",
            answer = "The market lot size is $lotText",
        ),
        IpoFaqItem(
            question = "Who is the registrar for the $name IPO?",
            answer = registrarText,
        ),
    )
}

@Composable
internal fun IpoFaqsCard(
    ipo: IpoEntity,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassStyle.current
    val faqs = remember(
        ipo.id,
        ipo.faqs,
        ipo.companyName,
        ipo.openDate,
        ipo.closeDate,
        ipo.allotmentDate,
        ipo.listingDate,
        ipo.priceLow,
        ipo.priceHigh,
        ipo.lotSize,
        ipo.registrarName,
        ipo.exchange,
    ) {
        buildDisplayFaqs(ipo)
    }
    if (faqs.isEmpty()) return

    var expandedIndex by remember(ipo.id) { mutableStateOf<Int?>(null) }

    DetailSectionCardContainer(
        modifier = modifier.testTag("ipo_faqs_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        ) {
            Text(
                text = "Frequently Asked Questions",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(6.dp))

            faqs.forEachIndexed { idx, item ->
                val isExpanded = expandedIndex == idx
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable {
                                expandedIndex = if (isExpanded) null else idx
                            }
                            .padding(vertical = 8.dp)
                            .testTag("faq_item_$idx"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = item.question,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                        )
                        Icon(
                            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (isExpanded) "Collapse answer" else "Expand answer",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    AnimatedVisibility(visible = isExpanded) {
                        Text(
                            text = item.answer,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .testTag("faq_answer_$idx"),
                        )
                    }
                    if (idx < faqs.lastIndex) {
                        HorizontalDivider(color = glass.hairline, thickness = 0.5.dp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun EditorialSummaryCard(
    ipo: IpoEntity,
    modifier: Modifier = Modifier,
) {
    val summary = ipo.reviewVerdict.trim()
    if (summary.isEmpty()) return

    DetailSectionCardContainer(
        modifier = modifier.testTag("editorial_summary_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.RateReview,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "IPO Guruji Editorial Summary",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("editorial_summary_text"),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Educational overview only based on public disclosures. Not investment advice.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun CompanyOfficeContactCard(
    ipo: IpoEntity,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val address = ipo.companyAddress.trim().takeIf { it.isNotEmpty() }
    val email = ipo.companyEmail.trim().takeIf { isSafeContactEmail(it) }
    val phone = sanitizeDialPhone(ipo.companyPhone)
    val website = ipo.companyWebsite.trim().takeIf { isSafeHttpsUrl(it) }
    if (address == null && email == null && phone == null && website == null) return

    DetailSectionCardContainer(
        modifier = modifier.testTag("company_office_contact_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Company Registered Office & Investor Desk",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (address != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("company_address_row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = "Registered office address",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp),
                    )
                    Text(
                        text = address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (email != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { launchSafeEmailIntent(context, email) }
                        .padding(vertical = 4.dp)
                        .testTag("company_email_row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Email,
                        contentDescription = "Company email",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = email,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (phone != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { launchSafeDialIntent(context, phone) }
                        .padding(vertical = 4.dp)
                        .testTag("company_phone_row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Phone,
                        contentDescription = "Company phone",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = phone,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = InterSans,
                            fontFeatureSettings = "tnum",
                        ),
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (website != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { launchSafeHttpsIntent(context, website) }
                        .padding(vertical = 4.dp)
                        .testTag("company_website_row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Language,
                        contentDescription = "Company website",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = website.removePrefix("https://").removePrefix("http://").trimEnd('/'),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open company website",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

