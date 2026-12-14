package com.example.ai

import android.util.Log
import com.example.data.model.BoardType
import com.example.data.model.FinancialYearReport
import com.example.data.model.ValuationMetrics
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale

private const val TAG = "AdminIpoAiFundamentals"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TEXT_TIMEOUT_MS = 25_000L
private const val FALLBACK_TEXT_TIMEOUT_MS = 35_000L
private const val PRIMARY_PDF_TIMEOUT_MS = 40_000L
private const val FALLBACK_PDF_TIMEOUT_MS = 45_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AdminAiFundamentalsRequest(
    val companyName: String,
    val boardType: BoardType = BoardType.MAINBOARD,
    val sector: String = "",
    val exchange: String = "",
    val priceLow: Int = 0,
    val priceHigh: Int = 0,
    val issueSizeCr: Double = 0.0,
    val rhpUrl: String = "",
    val drhpUrl: String = "",
    val prospectusUrl: String = "",
    val sebiDocumentUrl: String = "",
    val allowGeminiFallbackWithoutSebi: Boolean = false,
)

data class AdminAiFundamentalsDraft(
    val overview: String,
    val objectsOfIssue: List<String>,
    val valuation: ValuationMetrics,
    val financialYears: List<FinancialYearReport>,
    val modelUsed: String = PRIMARY_MODEL_NAME,
    val sourceKind: AdminAiSourceKind = AdminAiSourceKind.GEMINI_FALLBACK,
    val sourceDocumentUrl: String = "",
    val sourceTitle: String = "",
)

sealed interface AdminAiFetchOutcome {
    data class Success(val draft: AdminAiFundamentalsDraft) : AdminAiFetchOutcome
    data class SebiUnavailable(
        val reason: String,
        val detectedDetailUrl: String = "",
    ) : AdminAiFetchOutcome
}

sealed interface AdminAiFundamentalsUiState {
    data object Idle : AdminAiFundamentalsUiState
    data class Loading(
        val companyName: String,
        val stageMessage: String = "Checking SEBI website…",
    ) : AdminAiFundamentalsUiState
    data class SebiUnavailable(
        val companyName: String,
        val reason: String,
        val detectedDetailUrl: String = "",
    ) : AdminAiFundamentalsUiState
    data class Preview(val draft: AdminAiFundamentalsDraft) : AdminAiFundamentalsUiState
    data class Error(val message: String) : AdminAiFundamentalsUiState
}

/**
 * Admin-only Firebase AI Logic service that extracts ONLY the three requested IPO Detail cards:
 * 1. Business Overview & Issue Objectives
 * 2. Key Valuation Ratios
 * 3. Restated Financial Report (Rs. in Crores)
 *
 * By default resolves and downloads the IPO's official PDF filing directly from SEBI (`sebi.gov.in`)
 * in priority order (Final Prospectus -> RHP -> DRHP) and passes it as inline multimodal PDF input.
 * When SEBI has no filing (e.g. SME IPOs) or the PDF exceeds the 18 MB cap, returns
 * [AdminAiFetchOutcome.SebiUnavailable] so the admin can paste a SEBI URL or explicitly confirm
 * Gemini fallback.
 */
class AdminIpoAiFundamentalsService(
    private val sebiFetcher: SebiProspectusFetcher = SebiProspectusFetcher(),
) {
    private val fundamentalsSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "businessOverview" to Schema.string(
                    description = "Concise, neutral factual summary of the company's business model, products/services, and operations (max 1200 chars). Plain English, no investment advice.",
                ),
                "objectsOfIssue" to Schema.array(
                    items = Schema.string(
                        description = "Single concise objective of the IPO issue (max 200 chars).",
                    ),
                    description = "Up to 6 primary Objects of the Issue from the SEBI filing. Empty array if unknown.",
                ),
                "valuation" to Schema.obj(
                    properties = mapOf(
                        "eps" to Schema.double(description = "Restated basic EPS in INR from Basis for Offer Price / Valuation section (0.0 if unknown)."),
                        "peRatio" to Schema.double(description = "P/E ratio at upper price band (0.0 if unknown or negative earnings)."),
                        "roePercent" to Schema.double(description = "Return on Equity percentage (0.0 if unknown)."),
                        "ronwPercent" to Schema.double(description = "Return on Net Worth (RoNW) percentage (0.0 if unknown)."),
                        "debtToEquity" to Schema.double(description = "Debt to Equity ratio (0.0 if unknown)."),
                        "navPerShare" to Schema.double(description = "Net Asset Value (NAV) per equity share in INR (0.0 if unknown)."),
                        "priceToBook" to Schema.double(description = "Price to Book ratio at upper price band (0.0 if unknown)."),
                        "marketCapCr" to Schema.double(description = "Implied post-issue market capitalization in INR Crores (>= 0, 0.0 if unknown)."),
                    ),
                ),
                "financialYears" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "fiscalYear" to Schema.string(description = "Fiscal period label such as FY23, FY24, FY25, or 9M FY26."),
                            "assetsCr" to Schema.double(description = "Total Assets in INR Crores."),
                            "revenueCr" to Schema.double(description = "Total Income / Revenue in INR Crores."),
                            "ebitdaCr" to Schema.double(description = "EBITDA in INR Crores (0.0 if not disclosed)."),
                            "patCr" to Schema.double(description = "Profit After Tax (PAT) in INR Crores (negative for net loss)."),
                            "netWorthCr" to Schema.double(description = "Net Worth in INR Crores."),
                            "totalDebtCr" to Schema.double(description = "Total Borrowings / Debt in INR Crores."),
                        ),
                    ),
                    description = "Up to 4 chronological restated financial periods in INR Crores (oldest to newest, e.g., FY23, FY24, FY25). Empty array if reliable figures are unavailable.",
                ),
            ),
        )
    }

    private fun buildGenerationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = fundamentalsSchema
        temperature = 0.1f
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val systemPrompt = content {
        text(
            """
            You are a factual Indian IPO prospectus data extractor for the IPO Guruji Admin Dashboard.
            Return ONLY structured JSON for these exact three IPO Detail cards:
            1. Business Overview & Objects of the Issue
            2. Key Valuation Ratios
            3. Restated Financial Report (all monetary figures strictly in INR Crores)

            Strict rules:
            - Do NOT include or reference any other cards (no GMP, no subscription numbers, no strengths/risks, no registrar, no listing gain predictions, no investment advice).
            - Never write boilerplate such as "tracked via InvestorGain" or "NSE India".
            - When an official SEBI Prospectus / RHP / DRHP PDF is attached, extract figures strictly from that attached PDF (Summary of Offer Document, Our Business, Objects of the Offer, Basis for Offer Price, and Restated Financial Information).
            - Convert monetary units accurately into INR Crores (if the SEBI table is in Rs. in Lakhs divide by 100; if in Rs. in Millions divide by 10; if in Rs. in Thousands divide by 10,000).
            - If a metric or fiscal period is genuinely unavailable or uncertain, set that numeric field to 0.0 (or an empty array for unknown financial years / objectives) rather than inventing numbers.
            """.trimIndent(),
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = buildGenerationConfig(level),
            systemInstruction = systemPrompt,
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
        createModel(modelName = PRIMARY_MODEL_NAME, level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = FALLBACK_MODEL_NAME, level = ThinkingLevel.MINIMAL)
    }

    suspend fun fetchFundamentals(
        request: AdminAiFundamentalsRequest,
        onProgress: (String) -> Unit = {},
    ): AdminAiFetchOutcome {
        require(request.companyName.trim().length >= 2) {
            "Enter a company name before fetching with Gemini AI."
        }

        if (!request.allowGeminiFallbackWithoutSebi) {
            val sebiResult = sebiFetcher.resolveAndDownloadPdf(
                companyName = request.companyName,
                explicitSebiUrl = request.sebiDocumentUrl,
                prospectusUrl = request.prospectusUrl,
                rhpUrl = request.rhpUrl,
                drhpUrl = request.drhpUrl,
                onProgress = onProgress,
            )

            return when (sebiResult) {
                is SebiPdfFetchResult.Unavailable -> {
                    AdminAiFetchOutcome.SebiUnavailable(
                        reason = sebiResult.reason,
                        detectedDetailUrl = sebiResult.detectedDetailUrl,
                    )
                }

                is SebiPdfFetchResult.Found -> {
                    onProgress("Analyzing ${sebiResult.sourceKind.label} with Gemini AI…")
                    val promptText = buildPrompt(
                        request = request,
                        attachedSebiKind = sebiResult.sourceKind,
                        resolvedSebiUrl = sebiResult.detailPageUrl,
                    )
                    val multimodalContent = content {
                        inlineData(sebiResult.pdfBytes, "application/pdf")
                        text(promptText)
                    }
                    val (rawJson, usedModel) = runWithFallback(
                        primaryTimeoutMs = PRIMARY_PDF_TIMEOUT_MS,
                        fallbackTimeoutMs = FALLBACK_PDF_TIMEOUT_MS,
                    ) { model, modelName ->
                        collectStreamedText(model, multimodalContent) to modelName
                    }
                    if (rawJson.isBlank()) {
                        throw IllegalStateException("Gemini returned an empty response while reading the SEBI PDF. Please try again.")
                    }
                    AdminAiFetchOutcome.Success(
                        parseFundamentalsJson(
                            rawJson = rawJson,
                            modelUsed = usedModel,
                            sourceKind = sebiResult.sourceKind,
                            sourceDocumentUrl = sebiResult.detailPageUrl.ifBlank { sebiResult.pdfUrl },
                            sourceTitle = sebiResult.documentTitle,
                        ),
                    )
                }
            }
        }

        // Explicit admin-approved Gemini fallback without SEBI PDF
        onProgress("Fetching 3 cards with Gemini fallback…")
        val fallbackPrompt = content {
            text(
                buildPrompt(
                    request = request,
                    attachedSebiKind = null,
                    resolvedSebiUrl = request.sebiDocumentUrl.trim(),
                ),
            )
        }
        val (rawJson, usedModel) = runWithFallback(
            primaryTimeoutMs = PRIMARY_TEXT_TIMEOUT_MS,
            fallbackTimeoutMs = FALLBACK_TEXT_TIMEOUT_MS,
        ) { model, modelName ->
            collectStreamedText(model, fallbackPrompt) to modelName
        }
        if (rawJson.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response. Please try again.")
        }
        return AdminAiFetchOutcome.Success(
            parseFundamentalsJson(
                rawJson = rawJson,
                modelUsed = usedModel,
                sourceKind = AdminAiSourceKind.GEMINI_FALLBACK,
                sourceDocumentUrl = request.sebiDocumentUrl.trim(),
                sourceTitle = request.companyName.trim(),
            ),
        )
    }

    private suspend fun collectStreamedText(
        model: GenerativeModel,
        input: Content,
    ): String {
        val buffer = StringBuilder()
        model.generateContentStream(input).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
            }
        }
        return buffer.toString()
    }

    private suspend fun <T> runWithFallback(
        primaryTimeoutMs: Long,
        fallbackTimeoutMs: Long,
        block: suspend (GenerativeModel, String) -> T,
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) {
                block(primaryModel, PRIMARY_MODEL_NAME)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($PRIMARY_MODEL_NAME) timed out after ${primaryTimeoutMs}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model ($PRIMARY_MODEL_NAME) hit transient error; falling back to $FALLBACK_MODEL_NAME", e)
        }
        return withTimeout(fallbackTimeoutMs) {
            block(fallbackModel, FALLBACK_MODEL_NAME)
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase(Locale.US)
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    companion object {
        internal fun buildPrompt(
            request: AdminAiFundamentalsRequest,
            attachedSebiKind: AdminAiSourceKind? = null,
            resolvedSebiUrl: String = "",
        ): String = buildString {
            if (attachedSebiKind != null) {
                appendLine("An official ${attachedSebiKind.label} downloaded directly from SEBI (sebi.gov.in) is attached.")
                appendLine("Read the attached SEBI PDF carefully and extract ONLY the 3 IPO Detail cards (Business Overview & Objects, Key Valuation Ratios, Restated Financial Report strictly in INR Crores):")
            } else {
                appendLine("Extract ONLY the 3 IPO Detail cards (Business Overview & Objects, Key Valuation Ratios, Restated Financial Report strictly in INR Crores) for this Indian IPO:")
            }
            appendLine("- Company Name: ${request.companyName.trim()}")
            appendLine("- Board: ${request.boardType.displayLabel}")
            if (request.sector.isNotBlank()) appendLine("- Sector: ${request.sector.trim()}")
            if (request.exchange.isNotBlank()) appendLine("- Exchange: ${request.exchange.trim()}")
            if (request.priceHigh > 0) {
                val band = if (request.priceLow > 0 && request.priceLow != request.priceHigh) {
                    "INR ${request.priceLow} - INR ${request.priceHigh}"
                } else {
                    "INR ${request.priceHigh}"
                }
                appendLine("- Offer Price Band: $band")
            }
            if (request.issueSizeCr > 0.0) {
                appendLine(String.format(Locale.US, "- Issue Size: INR %.2f Crores", request.issueSizeCr))
            }
            val effectiveUrl = resolvedSebiUrl.ifBlank {
                SebiProspectusFetcher.pickPrioritizedCandidate(
                    explicitSebiUrl = request.sebiDocumentUrl,
                    prospectusUrl = request.prospectusUrl,
                    rhpUrl = request.rhpUrl,
                    drhpUrl = request.drhpUrl,
                )?.first.orEmpty()
            }
            if (effectiveUrl.isNotBlank()) {
                appendLine("- Official SEBI Document URL: $effectiveUrl")
            }
        }

        internal fun parseFundamentalsJson(
            rawJson: String,
            modelUsed: String = PRIMARY_MODEL_NAME,
            sourceKind: AdminAiSourceKind = AdminAiSourceKind.GEMINI_FALLBACK,
            sourceDocumentUrl: String = "",
            sourceTitle: String = "",
        ): AdminAiFundamentalsDraft {
            val root = JSONObject(rawJson)

            val overview = root.optString("businessOverview", "")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(2000)

            val objectsArr = root.optJSONArray("objectsOfIssue")
            val objectsOfIssue = buildList {
                if (objectsArr != null) {
                    for (i in 0 until objectsArr.length()) {
                        val item = objectsArr.optString(i, "")
                            .replace(Regex("\\s+"), " ")
                            .trim()
                            .take(240)
                        if (item.isNotEmpty()) add(item)
                        if (size >= 10) break
                    }
                }
            }

            val valObj = root.optJSONObject("valuation")
            fun boundedDouble(obj: JSONObject?, key: String, min: Double, max: Double): Double {
                if (obj == null || !obj.has(key) || obj.isNull(key)) return 0.0
                val raw = obj.optDouble(key, 0.0)
                return if (raw.isFinite()) raw.coerceIn(min, max) else 0.0
            }

            val valuation = ValuationMetrics(
                eps = boundedDouble(valObj, "eps", -100_000.0, 100_000.0),
                peRatio = boundedDouble(valObj, "peRatio", -100_000.0, 100_000.0),
                ronwPercent = boundedDouble(valObj, "ronwPercent", -10_000.0, 10_000.0),
                roePercent = boundedDouble(valObj, "roePercent", -10_000.0, 10_000.0),
                debtToEquity = boundedDouble(valObj, "debtToEquity", -1_000.0, 10_000.0),
                navPerShare = boundedDouble(valObj, "navPerShare", -100_000.0, 1_000_000.0),
                priceToBook = boundedDouble(valObj, "priceToBook", -10_000.0, 10_000.0),
                marketCapCr = boundedDouble(valObj, "marketCapCr", 0.0, 100_000_000.0),
            )

            val fyArr = root.optJSONArray("financialYears")
            val financialYears = buildList {
                if (fyArr != null) {
                    for (i in 0 until fyArr.length()) {
                        val rowObj = fyArr.optJSONObject(i) ?: continue
                        val fy = rowObj.optString("fiscalYear", "")
                            .replace(Regex("\\s+"), " ")
                            .trim()
                            .take(32)
                        if (fy.isEmpty()) continue
                        add(
                            FinancialYearReport(
                                fiscalYear = fy,
                                assetsCr = boundedDouble(rowObj, "assetsCr", -100_000_000.0, 100_000_000.0),
                                revenueCr = boundedDouble(rowObj, "revenueCr", -100_000_000.0, 100_000_000.0),
                                ebitdaCr = boundedDouble(rowObj, "ebitdaCr", -100_000_000.0, 100_000_000.0),
                                patCr = boundedDouble(rowObj, "patCr", -100_000_000.0, 100_000_000.0),
                                netWorthCr = boundedDouble(rowObj, "netWorthCr", -100_000_000.0, 100_000_000.0),
                                totalDebtCr = boundedDouble(rowObj, "totalDebtCr", -100_000_000.0, 100_000_000.0),
                            ),
                        )
                        if (size >= 6) break
                    }
                }
            }

            return AdminAiFundamentalsDraft(
                overview = overview,
                objectsOfIssue = objectsOfIssue,
                valuation = valuation,
                financialYears = financialYears,
                modelUsed = modelUsed,
                sourceKind = sourceKind,
                sourceDocumentUrl = sourceDocumentUrl,
                sourceTitle = sourceTitle,
            )
        }
    }
}
