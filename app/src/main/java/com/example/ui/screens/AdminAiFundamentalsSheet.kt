package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.AdminAiFundamentalsDraft
import com.example.ai.AdminAiSourceKind
import com.example.data.model.BoardType
import com.example.data.model.FinancialYearReport
import com.example.data.model.IpoEntity
import com.example.data.model.IpoStatus
import com.example.data.model.ValuationMetrics
import com.example.ui.theme.LocalMarketColors
import java.util.Locale

private enum class AiPreviewMode {
    PREVIEW,
    EDIT,
}

private data class EditableFinancialYearState(
    val fiscalYear: String,
    val assetsCr: String,
    val revenueCr: String,
    val ebitdaCr: String,
    val patCr: String,
    val netWorthCr: String,
    val totalDebtCr: String,
) {
    fun toModel(): FinancialYearReport = FinancialYearReport(
        fiscalYear = fiscalYear.trim().take(32),
        assetsCr = assetsCr.trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0,
        revenueCr = revenueCr.trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0,
        ebitdaCr = ebitdaCr.trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0,
        patCr = patCr.trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0,
        netWorthCr = netWorthCr.trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0,
        totalDebtCr = totalDebtCr.trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0,
    )

    companion object {
        fun fromModel(row: FinancialYearReport): EditableFinancialYearState = EditableFinancialYearState(
            fiscalYear = row.fiscalYear,
            assetsCr = formatEditableNumber(row.assetsCr),
            revenueCr = formatEditableNumber(row.revenueCr),
            ebitdaCr = formatEditableNumber(row.ebitdaCr),
            patCr = formatEditableNumber(row.patCr),
            netWorthCr = formatEditableNumber(row.netWorthCr),
            totalDebtCr = formatEditableNumber(row.totalDebtCr),
        )
    }
}

private fun formatEditableNumber(value: Double): String {
    if (!value.isFinite() || value == 0.0) return "0"
    val formatted = String.format(Locale.US, "%.2f", value)
    return formatted.trimEnd('0').trimEnd('.')
}

@Composable
fun AdminAiFundamentalsPreviewSheet(
    companyName: String,
    baseIpo: IpoEntity?,
    initialDraft: AdminAiFundamentalsDraft,
    isSaving: Boolean,
    isRegenerating: Boolean,
    onDismiss: () -> Unit,
    onRegenerate: () -> Unit,
    onApplyToEditor: (AdminAiFundamentalsDraft) -> Unit,
    onSaveToFirestore: (AdminAiFundamentalsDraft) -> Unit,
) {
    val marketColors = LocalMarketColors.current
    var mode by remember { mutableStateOf(AiPreviewMode.PREVIEW) }
    var validationError by remember { mutableStateOf<String?>(null) }

    // Editable Card 1: Business Overview & Objects
    var overviewText by remember(initialDraft) { mutableStateOf(initialDraft.overview) }
    val objectivesList = remember(initialDraft) {
        mutableStateListOf<String>().apply { addAll(initialDraft.objectsOfIssue) }
    }

    // Editable Card 2: Key Valuation Ratios
    var epsText by remember(initialDraft) { mutableStateOf(formatEditableNumber(initialDraft.valuation.eps)) }
    var peText by remember(initialDraft) { mutableStateOf(formatEditableNumber(initialDraft.valuation.peRatio)) }
    var roeText by remember(initialDraft) { mutableStateOf(formatEditableNumber(initialDraft.valuation.roePercent)) }
    var ronwText by remember(initialDraft) { mutableStateOf(formatEditableNumber(initialDraft.valuation.ronwPercent)) }
    var debtEquityText by remember(initialDraft) { mutableStateOf(formatEditableNumber(initialDraft.valuation.debtToEquity)) }
    var navText by remember(initialDraft) { mutableStateOf(formatEditableNumber(initialDraft.valuation.navPerShare)) }
    var pbText by remember(initialDraft) { mutableStateOf(formatEditableNumber(initialDraft.valuation.priceToBook)) }
    var mcapText by remember(initialDraft) { mutableStateOf(formatEditableNumber(initialDraft.valuation.marketCapCr)) }

    // Editable Card 3: Financial Report
    val financialYearRows = remember(initialDraft) {
        mutableStateListOf<EditableFinancialYearState>().apply {
            addAll(initialDraft.financialYears.map { EditableFinancialYearState.fromModel(it) })
        }
    }

    fun buildCurrentDraft(): AdminAiFundamentalsDraft {
        val valuation = ValuationMetrics(
            eps = epsText.trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0,
            peRatio = peText.trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0,
            ronwPercent = ronwText.trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0,
            roePercent = roeText.trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0,
            debtToEquity = debtEquityText.trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0,
            navPerShare = navText.trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0,
            priceToBook = pbText.trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0,
            marketCapCr = mcapText.trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0,
        )
        return AdminAiFundamentalsDraft(
            overview = overviewText.trim().take(2000),
            objectsOfIssue = objectivesList.map { it.trim().take(240) }.filter { it.isNotEmpty() }.take(10),
            valuation = valuation,
            financialYears = financialYearRows.map { it.toModel() }.filter { it.fiscalYear.isNotBlank() }.take(6),
            modelUsed = initialDraft.modelUsed,
            sourceKind = initialDraft.sourceKind,
            sourceDocumentUrl = initialDraft.sourceDocumentUrl,
            sourceTitle = initialDraft.sourceTitle,
        )
    }

    fun validateDraft(): String? {
        if (overviewText.trim().length > 2000) {
            return "Business Overview cannot exceed 2000 characters."
        }
        val mcap = mcapText.trim().toDoubleOrNull()
        if (mcapText.isNotBlank() && (mcap == null || !mcap.isFinite() || mcap < 0.0)) {
            return "Implied Market Cap must be a valid non-negative number."
        }
        val numericPairs = listOf(
            "EPS" to epsText,
            "P/E Ratio" to peText,
            "ROE %" to roeText,
            "RoNW %" to ronwText,
            "Debt / Equity" to debtEquityText,
            "NAV / Share" to navText,
            "Price / Book" to pbText,
        )
        for ((label, raw) in numericPairs) {
            if (raw.isNotBlank() && raw.trim().toDoubleOrNull()?.isFinite() != true) {
                return "$label must be a valid number."
            }
        }
        for ((index, row) in financialYearRows.withIndex()) {
            if (row.fiscalYear.trim().isEmpty()) {
                return "Financial Report row #${index + 1} needs a Fiscal Year label (e.g. FY25)."
            }
            val rowNums = listOf(
                "Assets" to row.assetsCr,
                "Revenue" to row.revenueCr,
                "EBITDA" to row.ebitdaCr,
                "PAT" to row.patCr,
                "Net Worth" to row.netWorthCr,
                "Total Borrowing" to row.totalDebtCr,
            )
            for ((metric, raw) in rowNums) {
                if (raw.isNotBlank() && raw.trim().toDoubleOrNull()?.isFinite() != true) {
                    return "${row.fiscalYear.trim()} $metric must be a valid number."
                }
            }
        }
        return null
    }

    val liveDraft = buildCurrentDraft()
    val previewEntity = remember(baseIpo, companyName, liveDraft) {
        buildPreviewIpoEntity(
            companyName = companyName,
            baseIpo = baseIpo,
            draft = liveDraft,
        )
    }

    Dialog(
        onDismissRequest = { if (!isSaving && !isRegenerating) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding()
                .testTag("admin_ai_preview_sheet"),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = onDismiss,
                                enabled = !isSaving && !isRegenerating,
                                modifier = Modifier.testTag("admin_ai_preview_close_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close AI preview",
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "AI 3-Card Preview & Edit",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = "${companyName.ifBlank { "IPO" }} • ${initialDraft.modelUsed}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = marketColors.mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        // Segmented Mode Toggle: Live Preview vs Edit Fields
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PreviewModePill(
                                label = "Live Card Preview",
                                icon = Icons.Rounded.Visibility,
                                selected = mode == AiPreviewMode.PREVIEW,
                                onClick = { mode = AiPreviewMode.PREVIEW },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("admin_ai_tab_preview"),
                            )
                            PreviewModePill(
                                label = "Edit Fields",
                                icon = Icons.Rounded.Edit,
                                selected = mode == AiPreviewMode.EDIT,
                                onClick = { mode = AiPreviewMode.EDIT },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("admin_ai_tab_edit"),
                            )
                        }

                        HorizontalDivider(color = marketColors.border.copy(alpha = 0.7f), thickness = 0.8.dp)
                    }
                }

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Source Provenance & Verification Callout
                    val isSebiVerified = initialDraft.sourceKind != AdminAiSourceKind.GEMINI_FALLBACK &&
                        initialDraft.sourceDocumentUrl.isNotBlank()
                    val isManualDraft = initialDraft.modelUsed.equals("Manual / Existing", ignoreCase = true)
                    val bannerBg = when {
                        isSebiVerified -> marketColors.bullishContainer
                        isManualDraft -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                        else -> marketColors.smeContainer
                    }
                    val bannerBorder = when {
                        isSebiVerified -> marketColors.bullish.copy(alpha = 0.45f)
                        isManualDraft -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)
                        else -> marketColors.smeBadge.copy(alpha = 0.45f)
                    }
                    val bannerTint = when {
                        isSebiVerified -> marketColors.bullish
                        isManualDraft -> MaterialTheme.colorScheme.tertiary
                        else -> marketColors.smeBadge
                    }
                    val bannerTitle = when {
                        isSebiVerified -> "Source: ${initialDraft.sourceKind.label} (sebi.gov.in)"
                        isManualDraft -> "Manual / Existing 3-Card Preview"
                        else -> "Source: ${initialDraft.sourceKind.label}"
                    }
                    val bannerMessage = when {
                        isSebiVerified -> buildString {
                            if (initialDraft.sourceTitle.isNotBlank()) {
                                append(initialDraft.sourceTitle)
                                append(" • ")
                            }
                            append("Only these 3 cards (Business Overview, Key Valuation Ratios, Financial Report) will be written to Firestore. Verify figures before saving.")
                        }
                        isManualDraft -> "Only these 3 cards (Business Overview, Key Valuation Ratios, Financial Report) will be written to Firestore."
                        else -> "No SEBI PDF was attached. Verify all numbers against the official SEBI RHP/DRHP before saving these 3 cards to Firestore."
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = bannerBg,
                        border = BorderStroke(1.dp, bannerBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_ai_source_banner"),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = if (isSebiVerified) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = bannerTint,
                                modifier = Modifier.size(18.dp),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = bannerTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = bannerTint,
                                )
                                Text(
                                    text = bannerMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }

                    validationError?.let { errorMsg ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = marketColors.bearishContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_ai_validation_error"),
                        ) {
                            Text(
                                text = errorMsg,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = marketColors.bearish,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    AnimatedContent(
                        targetState = mode,
                        label = "ai_preview_mode_transition",
                    ) { activeMode ->
                        when (activeMode) {
                            AiPreviewMode.PREVIEW -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_ai_live_preview_pane"),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Text(
                                        text = "EXACT USER VIEW ON IPO DETAILS SCREEN",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp,
                                        color = marketColors.mutedText,
                                    )
                                    // Card 1: Business Overview & Objects
                                    CompanyOverviewCard(ipo = previewEntity)
                                    // Card 2: Key Valuation Ratios
                                    ValuationRatiosCard(ipo = previewEntity)
                                    // Card 3: Restated Financial Report
                                    FinancialStatementTableCard(ipo = previewEntity)
                                }
                            }

                            AiPreviewMode.EDIT -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_ai_edit_fields_pane"),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    // 1. Business Overview & Issue Objectives Editor
                                    AiEditGroupCard(
                                        title = "1. Business Overview & Objects",
                                        trailing = {
                                            if (objectivesList.size < 10) {
                                                TextButton(
                                                    onClick = { objectivesList.add("") },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("admin_ai_add_objective_button"),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Add,
                                                        contentDescription = "Add issue objective",
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Add Objective", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        },
                                    ) {
                                        OutlinedTextField(
                                            value = overviewText,
                                            onValueChange = { overviewText = it.take(2000) },
                                            label = { Text("Business Overview (${overviewText.length}/2000)") },
                                            minLines = 3,
                                            maxLines = 7,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_ai_edit_overview"),
                                        )
                                        if (objectivesList.isNotEmpty()) {
                                            Text(
                                                text = "Issue Objectives (${objectivesList.size}/10)",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = marketColors.mutedText,
                                            )
                                            objectivesList.forEachIndexed { idx, value ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    OutlinedTextField(
                                                        value = value,
                                                        onValueChange = { updated ->
                                                            objectivesList[idx] = updated.take(240)
                                                        },
                                                        label = { Text("Objective ${idx + 1}") },
                                                        singleLine = false,
                                                        maxLines = 2,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .testTag("admin_ai_edit_objective_$idx"),
                                                    )
                                                    IconButton(
                                                        onClick = { objectivesList.removeAt(idx) },
                                                        modifier = Modifier.testTag("admin_ai_delete_objective_$idx"),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.DeleteOutline,
                                                            contentDescription = "Remove objective ${idx + 1}",
                                                            tint = marketColors.bearish,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // 2. Key Valuation Ratios Editor
                                    AiEditGroupCard(title = "2. Key Valuation Ratios") {
                                        DecimalPairRow(
                                            leftLabel = "EPS (₹)",
                                            leftValue = epsText,
                                            onLeftChange = { epsText = it },
                                            leftTag = "admin_ai_edit_eps",
                                            rightLabel = "P/E Ratio (x)",
                                            rightValue = peText,
                                            onRightChange = { peText = it },
                                            rightTag = "admin_ai_edit_pe",
                                        )
                                        DecimalPairRow(
                                            leftLabel = "ROE (%)",
                                            leftValue = roeText,
                                            onLeftChange = { roeText = it },
                                            leftTag = "admin_ai_edit_roe",
                                            rightLabel = "RoNW (%)",
                                            rightValue = ronwText,
                                            onRightChange = { ronwText = it },
                                            rightTag = "admin_ai_edit_ronw",
                                        )
                                        DecimalPairRow(
                                            leftLabel = "Debt / Equity",
                                            leftValue = debtEquityText,
                                            onLeftChange = { debtEquityText = it },
                                            leftTag = "admin_ai_edit_de",
                                            rightLabel = "NAV / Share (₹)",
                                            rightValue = navText,
                                            onRightChange = { navText = it },
                                            rightTag = "admin_ai_edit_nav",
                                        )
                                        DecimalPairRow(
                                            leftLabel = "Price / Book (x)",
                                            leftValue = pbText,
                                            onLeftChange = { pbText = it },
                                            leftTag = "admin_ai_edit_pb",
                                            rightLabel = "Implied M-Cap (₹ Cr)",
                                            rightValue = mcapText,
                                            onRightChange = { mcapText = it },
                                            rightTag = "admin_ai_edit_mcap",
                                        )
                                    }

                                    // 3. Restated Financial Report Editor
                                    AiEditGroupCard(
                                        title = "3. Financial Report (₹ in Crores)",
                                        trailing = {
                                            if (financialYearRows.size < 6) {
                                                TextButton(
                                                    onClick = {
                                                        financialYearRows.add(
                                                            EditableFinancialYearState(
                                                                fiscalYear = "FY${25 + financialYearRows.size}",
                                                                assetsCr = "0",
                                                                revenueCr = "0",
                                                                ebitdaCr = "0",
                                                                patCr = "0",
                                                                netWorthCr = "0",
                                                                totalDebtCr = "0",
                                                            ),
                                                        )
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("admin_ai_add_year_button"),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Add,
                                                        contentDescription = "Add financial year row",
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Add Year", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        },
                                    ) {
                                        if (financialYearRows.isEmpty()) {
                                            Text(
                                                text = "No fiscal years populated yet. Tap \"Add Year\" to enter financial report rows manually.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = marketColors.mutedText,
                                            )
                                        }
                                        financialYearRows.forEachIndexed { idx, row ->
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                                border = BorderStroke(0.8.dp, marketColors.border.copy(alpha = 0.6f)),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    ) {
                                                        OutlinedTextField(
                                                            value = row.fiscalYear,
                                                            onValueChange = { updated ->
                                                                financialYearRows[idx] = row.copy(fiscalYear = updated.take(32))
                                                            },
                                                            label = { Text("Fiscal Year") },
                                                            placeholder = { Text("e.g. FY25") },
                                                            singleLine = true,
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .testTag("admin_ai_edit_fy_label_$idx"),
                                                        )
                                                        IconButton(
                                                            onClick = { financialYearRows.removeAt(idx) },
                                                            modifier = Modifier.testTag("admin_ai_delete_fy_$idx"),
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.DeleteOutline,
                                                                contentDescription = "Delete fiscal year ${row.fiscalYear}",
                                                                tint = marketColors.bearish,
                                                            )
                                                        }
                                                    }
                                                    DecimalPairRow(
                                                        leftLabel = "Assets (Cr)",
                                                        leftValue = row.assetsCr,
                                                        onLeftChange = { financialYearRows[idx] = row.copy(assetsCr = it) },
                                                        leftTag = "admin_ai_edit_fy_assets_$idx",
                                                        rightLabel = "Revenue (Cr)",
                                                        rightValue = row.revenueCr,
                                                        onRightChange = { financialYearRows[idx] = row.copy(revenueCr = it) },
                                                        rightTag = "admin_ai_edit_fy_revenue_$idx",
                                                    )
                                                    DecimalPairRow(
                                                        leftLabel = "EBITDA (Cr)",
                                                        leftValue = row.ebitdaCr,
                                                        onLeftChange = { financialYearRows[idx] = row.copy(ebitdaCr = it) },
                                                        leftTag = "admin_ai_edit_fy_ebitda_$idx",
                                                        rightLabel = "PAT (Cr)",
                                                        rightValue = row.patCr,
                                                        onRightChange = { financialYearRows[idx] = row.copy(patCr = it) },
                                                        rightTag = "admin_ai_edit_fy_pat_$idx",
                                                    )
                                                    DecimalPairRow(
                                                        leftLabel = "Net Worth (Cr)",
                                                        leftValue = row.netWorthCr,
                                                        onLeftChange = { financialYearRows[idx] = row.copy(netWorthCr = it) },
                                                        leftTag = "admin_ai_edit_fy_networth_$idx",
                                                        rightLabel = "Borrowing (Cr)",
                                                        rightValue = row.totalDebtCr,
                                                        onRightChange = { financialYearRows[idx] = row.copy(totalDebtCr = it) },
                                                        rightTag = "admin_ai_edit_fy_debt_$idx",
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Sticky Bottom Actions
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = marketColors.border.copy(alpha = 0.7f), thickness = 0.8.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = onRegenerate,
                                    enabled = !isSaving && !isRegenerating,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("admin_ai_regenerate_button"),
                                ) {
                                    if (isRegenerating) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isRegenerating) "Fetching…" else "Regenerate")
                                }

                                OutlinedButton(
                                    onClick = {
                                        val err = validateDraft()
                                        validationError = err
                                        if (err == null) {
                                            onApplyToEditor(buildCurrentDraft())
                                        }
                                    },
                                    enabled = !isSaving && !isRegenerating,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("admin_ai_apply_draft_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Apply to Editor")
                                }
                            }

                            Button(
                                onClick = {
                                    val err = validateDraft()
                                    validationError = err
                                    if (err == null) {
                                        onSaveToFirestore(buildCurrentDraft())
                                    }
                                },
                                enabled = !isSaving && !isRegenerating,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("admin_ai_save_firestore_button"),
                            ) {
                                if (isSaving) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Saving to Firestore…")
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Publish,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Save 3 Cards to Firestore",
                                        fontWeight = FontWeight.SemiBold,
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

@Composable
private fun PreviewModePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val marketColors = LocalMarketColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        border = BorderStroke(
            width = if (selected) 1.2.dp else 0.8.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else marketColors.border.copy(alpha = 0.6f),
        ),
        modifier = modifier.minimumInteractiveComponentSize(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else marketColors.mutedText,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AiEditGroupCard(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val marketColors = LocalMarketColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.8.dp, marketColors.border.copy(alpha = 0.7f)),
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                trailing?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun DecimalPairRow(
    leftLabel: String,
    leftValue: String,
    onLeftChange: (String) -> Unit,
    leftTag: String,
    rightLabel: String,
    rightValue: String,
    onRightChange: (String) -> Unit,
    rightTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = leftValue,
            onValueChange = onLeftChange,
            label = { Text(leftLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier
                .weight(1f)
                .testTag(leftTag),
        )
        OutlinedTextField(
            value = rightValue,
            onValueChange = onRightChange,
            label = { Text(rightLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier
                .weight(1f)
                .testTag(rightTag),
        )
    }
}

private fun buildPreviewIpoEntity(
    companyName: String,
    baseIpo: IpoEntity?,
    draft: AdminAiFundamentalsDraft,
): IpoEntity {
    val template = baseIpo ?: IpoEntity(
        id = "ai-preview",
        companyName = companyName.ifBlank { "Preview IPO" },
        shortCode = "IPO",
        sector = "Mainboard Equity",
        boardType = BoardType.MAINBOARD,
        exchange = "NSE, BSE",
        status = IpoStatus.UPCOMING,
        openDate = "TBA",
        closeDate = "TBA",
        allotmentDate = "TBA",
        listingDate = "TBA",
        priceLow = 0,
        priceHigh = 0,
        faceValue = 10,
        lotSize = 0,
        issueSizeCr = 0.0,
        freshIssueCr = 0.0,
        ofsCr = 0.0,
        qibSubX = 0.0,
        bNiiSubX = 0.0,
        sNiiSubX = 0.0,
        retailSubX = 0.0,
        employeeSubX = 0.0,
        totalSubX = 0.0,
        registrarName = "",
        registrarUrl = "",
        leadManagers = emptyList(),
        overview = "",
        objectsOfIssue = emptyList(),
        strengths = emptyList(),
        risks = emptyList(),
        financialYears = emptyList(),
        dailySubscriptions = emptyList(),
        valuation = ValuationMetrics(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
    )
    return template.copy(
        companyName = companyName.ifBlank { template.companyName },
        overview = draft.overview,
        objectsOfIssue = draft.objectsOfIssue,
        valuation = draft.valuation,
        financialYears = draft.financialYears,
    )
}
