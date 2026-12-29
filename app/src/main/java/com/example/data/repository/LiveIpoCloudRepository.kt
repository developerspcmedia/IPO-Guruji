package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.local.IpoSeedData
import com.example.data.model.AnchorInvestor
import com.example.data.model.BoardType
import com.example.data.model.DaySubscription
import com.example.data.model.FinancialYearReport
import com.example.data.model.IpoEntity
import com.example.data.model.IpoFaqItem
import com.example.data.model.IpoStatus
import com.example.data.model.ValuationMetrics
import com.example.data.model.isSafeLogoUrl
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

data class CloudIpoBundleSnapshot(
    val ipos: List<IpoEntity>,
    val lastSuccessAtMs: Long,
    val sourcesOk: List<String>,
    val sourcesFailed: List<String>,
    val isFromCache: Boolean,
    val documentExists: Boolean = true,
)

/**
 * Reads the pre-scraped IPO catalog bundle from Firestore (`ipo_live_bundle/current`) using a
 * one-shot `get()` (never a realtime snapshot listener) against the named Firestore database.
 */
class LiveIpoCloudRepository(
    private val db: FirebaseFirestore?,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val fetchOverride: (suspend () -> CloudIpoBundleSnapshot?)? = null,
) {
    // CRITICAL: Always resolve named database via R.string.firestore_database_id (never default)
    constructor(context: Context) : this(
        db = resolveNamedFirestore(context),
    )

    /**
     * Performs a single one-shot Firestore `get()` on `ipo_live_bundle/current`.
     * Returns null on network/Firestore error or when Firestore is unavailable.
     */
    suspend fun fetchLiveBundleOnce(): CloudIpoBundleSnapshot? {
        fetchOverride?.let { return it() }
        val firestore = db ?: return null
        val docPath = "$COLLECTION_IPO_LIVE_BUNDLE/$DOC_CURRENT"
        return try {
            val snapshot = firestore.collection(COLLECTION_IPO_LIVE_BUNDLE)
                .document(DOC_CURRENT)
                .get()
                .await()
            if (!snapshot.exists()) {
                return CloudIpoBundleSnapshot(
                    ipos = emptyList(),
                    lastSuccessAtMs = 0L,
                    sourcesOk = emptyList(),
                    sourcesFailed = emptyList(),
                    isFromCache = snapshot.metadata.isFromCache,
                    documentExists = false,
                )
            }
            mapDocumentData(
                data = snapshot.data,
                isFromCache = snapshot.metadata.isFromCache,
                nowMs = clockMs(),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            null
        }
    }

    companion object {
        private const val TAG = "LiveIpoCloudRepo"
        const val COLLECTION_IPO_LIVE_BUNDLE = "ipo_live_bundle"
        const val COLLECTION_IPO_LIVE_META = "ipo_live_meta"
        const val DOC_CURRENT = "current"
        const val DELAYED_DATA_THRESHOLD_MS = 90L * 60L * 1000L

        private val knownSeedCatalog: List<IpoEntity> by lazy {
            IpoSeedData.createInitialCatalog()
        }

        private fun isPlaceholderExchangeImageUrl(url: String): Boolean {
            val lower = url.trim().lowercase(Locale.US)
            return lower.contains("bombay_stock_exchange_logo") ||
                lower.contains("bombay_stock_exchange.jpg") ||
                lower.contains("bombay-stock-exchange.jpg") ||
                lower.contains("bse_-_bombay_stock_exchange")
        }

        internal fun resolveCompanyLogoUrl(
            rawLogoUrl: String,
            companyName: String,
            boardType: BoardType,
        ): String {
            val cleaned = rawLogoUrl.trim()
            if (isSafeLogoUrl(cleaned)) {
                return cleaned
            }
            val matchedSeed = knownSeedCatalog.firstOrNull { seed ->
                IpoFilingVerifier.areSameCompanyNames(
                    nameA = seed.companyName,
                    nameB = companyName,
                    boardA = seed.boardType,
                    boardB = boardType,
                )
            }
            val seedLogo = matchedSeed?.logoUrl?.trim().orEmpty()
            return if (isSafeLogoUrl(seedLogo)) {
                seedLogo
            } else {
                ""
            }
        }

        internal fun resolveCompanyBannerUrl(
            rawBannerUrl: String,
            companyName: String,
            boardType: BoardType,
        ): String {
            val cleaned = rawBannerUrl.trim()
            if (cleaned.startsWith("https://") && !isPlaceholderExchangeImageUrl(cleaned)) {
                return cleaned
            }
            val matchedSeed = knownSeedCatalog.firstOrNull { seed ->
                IpoFilingVerifier.areSameCompanyNames(
                    nameA = seed.companyName,
                    nameB = companyName,
                    boardA = seed.boardType,
                    boardB = boardType,
                )
            }
            val seedBanner = matchedSeed?.bannerImageUrl?.trim().orEmpty()
            return if (seedBanner.startsWith("https://") && !isPlaceholderExchangeImageUrl(seedBanner)) {
                seedBanner
            } else {
                ""
            }
        }

        private val ISO_UTC_PATTERNS = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSZ",
            "yyyy-MM-dd'T'HH:mm:ssZ",
            "yyyy-MM-dd HH:mm:ss",
        )

        private fun resolveNamedFirestore(context: Context): FirebaseFirestore? {
            return runCatching {
                val databaseId = context.applicationContext.getString(R.string.firestore_database_id)
                FirebaseFirestore.getInstance(databaseId)
            }.onFailure { error ->
                Log.w(TAG, "Firestore named database unavailable: ${error.message}")
            }.getOrNull()
        }

        /**
         * Manually maps `ipo_live_bundle/current` document data into typed `IpoEntity` items
         * without using Firestore `toObject()` reflection.
         */
        fun mapDocumentData(
            data: Map<String, Any?>?,
            isFromCache: Boolean,
            nowMs: Long = System.currentTimeMillis(),
        ): CloudIpoBundleSnapshot {
            if (data == null) {
                return CloudIpoBundleSnapshot(
                    ipos = emptyList(),
                    lastSuccessAtMs = 0L,
                    sourcesOk = emptyList(),
                    sourcesFailed = emptyList(),
                    isFromCache = isFromCache,
                    documentExists = false,
                )
            }

            val lastSuccessAtMs = parseLastSuccessAtMs(data["lastSuccessAt"])
                .takeIf { it > 0L }
                ?: parseLastSuccessAtMs(data["updatedAt"])

            val sourcesOk = asStringList(data["sourcesOk"])
            val sourcesFailed = asStringList(data["sourcesFailed"])
            val updatedAgoLabel = formatUpdatedAgoLabel(lastSuccessAtMs, nowMs)

            val rawIpos = data["ipos"] as? List<*> ?: emptyList<Any?>()
            val mapped = mutableListOf<IpoEntity>()
            val seenIds = HashSet<String>()

            rawIpos.forEachIndexed { index, rawItem ->
                val map = rawItem as? Map<*, *> ?: return@forEachIndexed
                val entity = parseBundleItem(
                    item = map,
                    index = index,
                    updatedAgoLabel = updatedAgoLabel,
                    fallbackSources = sourcesOk,
                ) ?: return@forEachIndexed
                if (seenIds.add(entity.id)) {
                    mapped.add(entity)
                }
            }

            return CloudIpoBundleSnapshot(
                ipos = mapped,
                lastSuccessAtMs = lastSuccessAtMs,
                sourcesOk = sourcesOk,
                sourcesFailed = sourcesFailed,
                isFromCache = isFromCache,
                documentExists = true,
            )
        }

        fun parseBundleItem(
            item: Map<*, *>,
            index: Int = 0,
            updatedAgoLabel: String = "Last updated recently",
            fallbackSources: List<String> = emptyList(),
        ): IpoEntity? {
            val id = asCleanString(item["id"])
            val companyName = asCleanString(item["companyName"])
            if (id.isBlank() || companyName.isBlank()) return null

            val boardTypeRaw = asCleanString(item["boardType"]).uppercase(Locale.US)
            val boardType = if (boardTypeRaw == "SME") BoardType.SME else BoardType.MAINBOARD

            val status = parseIpoStatus(asCleanString(item["status"]))

            val openDate = asCleanString(item["openDate"]).ifBlank { "TBA" }
            val closeDate = asCleanString(item["closeDate"]).ifBlank { "TBA" }
            val listingDate = asCleanString(item["listingDate"]).ifBlank { "TBA" }
            val allotmentDate = asCleanString(item["allotmentDate"]).ifBlank {
                if (status == IpoStatus.CLOSED) "Completed" else "TBA"
            }

            val priceLow = asSafeInt(item["priceLow"]).coerceAtLeast(0)
            val rawPriceHigh = asSafeInt(item["priceHigh"]).coerceAtLeast(0)
            val priceHigh = if (rawPriceHigh >= priceLow) rawPriceHigh else priceLow
            val lotSize = asSafeInt(item["lotSize"]).coerceAtLeast(0)
            val issueSizeCr = asSafeDouble(item["issueSizeCr"]).coerceAtLeast(0.0)
            val listingPrice = asSafeDouble(item["listingPrice"]).coerceAtLeast(0.0)

            val qibSubX = asSafeDouble(item["qibSubX"]).coerceAtLeast(0.0)
            val bNiiSubX = asSafeDouble(item["bNiiSubX"]).coerceAtLeast(0.0)
            val sNiiSubX = asSafeDouble(item["sNiiSubX"]).coerceAtLeast(0.0)
            val niiSubX = asSafeDouble(item["niiSubX"]).coerceAtLeast(0.0)
            val retailSubX = asSafeDouble(item["retailSubX"]).coerceAtLeast(0.0)
            val employeeSubX = asSafeDouble(item["employeeSubX"]).coerceAtLeast(0.0)
            val totalSubX = asSafeDouble(item["totalSubX"]).coerceAtLeast(0.0)
            val subUpdatedAtMs = asSafeLong(item["subscriptionUpdatedAtMs"]).takeIf { it > 0L }
                ?: asSafeLong(item["subUpdatedAtMs"]).coerceAtLeast(0L)
            val subscriptionSourceRaw = asCleanString(item["subscriptionSource"]).ifBlank {
                asCleanString(item["subTotalSource"])
            }
            val subscriptionScopeRaw = asCleanString(item["subscriptionScope"])

            val registrarName = asCleanString(item["registrarName"])
            val registrarUrl = asCleanString(item["registrarUrl"])

            val itemSources = asStringList(item["sources"]).ifEmpty { fallbackSources }
            val formattedSources = formatCatalogSourceSummary(itemSources)

            val shortCode = asCleanString(item["shortCode"])
                .ifBlank { asCleanString(item["nseSymbol"]) }
                .uppercase(Locale.US)
                .take(16)
                .ifBlank {
                    companyName
                        .replace(Regex("[^A-Za-z0-9]"), "")
                        .uppercase(Locale.US)
                        .take(10)
                        .ifBlank { "IPO" }
                }

            val hasSub = totalSubX > 0.0 || qibSubX > 0.0 || bNiiSubX > 0.0 ||
                sNiiSubX > 0.0 || niiSubX > 0.0 || retailSubX > 0.0 || employeeSubX > 0.0

            val subscriptionSourceLabel = if (hasSub) {
                formatSubscriptionSourceLabel(
                    subscriptionSource = subscriptionSourceRaw,
                    subscriptionScope = subscriptionScopeRaw,
                    subscriptionUpdatedAtMs = subUpdatedAtMs,
                    fallbackSources = itemSources,
                )
            } else {
                ""
            }

            val overview = parseBusinessOverview(item["businessOverview"] ?: item["overview"])
            val objectsOfIssue = parseObjectsOfIssue(item["objectsOfIssue"])
            val parsedLeadManagers = parseLeadManagers(item["leadManagers"] ?: item["brlms"])
            val leadManagers = parsedLeadManagers.ifEmpty { listOf("Not available") }
            val strengths = asStringList(item["strengths"]).map { it.take(300) }.take(15)
            val risks = asStringList(item["risks"]).map { it.take(300) }.take(15)
            val financialYears = parseFinancialYears(item["financialYears"])
            val valuation = parseValuationMetrics(item["valuation"])
            val faqs = parseFaqs(item["faqs"])
            val faceValue = asSafeInt(item["faceValue"]).takeIf { it > 0 } ?: 10
            val hasSplitFresh = item.containsKey("freshIssueCr") && item["freshIssueCr"] != null
            val hasSplitOfs = item.containsKey("ofsCr") && item["ofsCr"] != null
            val parsedFreshCr = if (hasSplitFresh) asSafeDouble(item["freshIssueCr"]).coerceAtLeast(0.0) else issueSizeCr
            val parsedOfsCr = if (hasSplitOfs) asSafeDouble(item["ofsCr"]).coerceAtLeast(0.0) else 0.0
            val anchorInvestors = parseAnchorInvestors(item["anchorInvestors"])
            val anchorCount = if (anchorInvestors.isEmpty()) {
                0
            } else {
                asSafeInt(item["anchorCount"]).takeIf { it > 0 } ?: anchorInvestors.size
            }
            val anchorTotalCr = if (anchorInvestors.isEmpty()) {
                0.0
            } else {
                asSafeDouble(item["anchorTotalCr"]).takeIf { it > 0.0 }
                    ?: anchorInvestors.sumOf { (it.amountCr ?: 0.0).coerceAtLeast(0.0) }
            }

            return IpoEntity(
                id = id,
                companyName = companyName,
                shortCode = shortCode,
                sector = asCleanString(item["sector"]).ifBlank {
                    if (boardType == BoardType.SME) "SME IPO" else "Mainboard IPO"
                },
                boardType = boardType,
                exchange = asCleanString(item["exchange"]).ifBlank {
                    if (boardType == BoardType.SME) "NSE SME / BSE SME" else "NSE • BSE"
                },
                status = status,
                openDate = openDate,
                closeDate = closeDate,
                allotmentDate = allotmentDate,
                listingDate = listingDate,
                priceLow = priceLow,
                priceHigh = priceHigh,
                faceValue = faceValue,
                lotSize = lotSize,
                issueSizeCr = issueSizeCr,
                freshIssueCr = parsedFreshCr,
                ofsCr = parsedOfsCr,
                qibSubX = qibSubX,
                bNiiSubX = bNiiSubX,
                sNiiSubX = sNiiSubX,
                retailSubX = retailSubX,
                employeeSubX = employeeSubX,
                totalSubX = totalSubX,
                registrarName = registrarName,
                registrarUrl = registrarUrl,
                leadManagers = leadManagers,
                overview = overview,
                objectsOfIssue = objectsOfIssue,
                strengths = strengths,
                risks = risks,
                financialYears = financialYears,
                dailySubscriptions = run {
                    val parsedDaily = parseDailySubscriptions(item["dailySubscriptions"])
                    if (bNiiSubX == 0.0 && sNiiSubX == 0.0 && niiSubX > 0.0) {
                        if (parsedDaily.isEmpty()) {
                            listOf(
                                DaySubscription(
                                    dayLabel = "Current",
                                    qibX = qibSubX,
                                    niiX = niiSubX,
                                    retailX = retailSubX,
                                    totalX = totalSubX,
                                ),
                            )
                        } else {
                            val last = parsedDaily.last()
                            if (last.niiX != niiSubX) {
                                parsedDaily.dropLast(1) + last.copy(niiX = niiSubX)
                            } else {
                                parsedDaily
                            }
                        }
                    } else {
                        parsedDaily
                    }
                },
                valuation = valuation,
                isWatchlisted = false,
                userLots = 1,
                updatedAgoLabel = updatedAgoLabel,
                dataSourceLabel = "Updated • $formattedSources",
                sortOrder = index + 1,
                logoUrl = resolveCompanyLogoUrl(
                    rawLogoUrl = asCleanString(item["logoUrl"]),
                    companyName = companyName,
                    boardType = boardType,
                ),
                bannerImageUrl = resolveCompanyBannerUrl(
                    rawBannerUrl = asCleanString(item["bannerImageUrl"]),
                    companyName = companyName,
                    boardType = boardType,
                ),
                liveApplicationCounts = emptyList(),
                subscriptionSourceLabel = subscriptionSourceLabel,
                subscriptionUpdatedAtMs = subUpdatedAtMs,
                listingPrice = listingPrice,
                drhpUrl = asCleanHttpsUrl(item["drhpUrl"]),
                rhpUrl = asCleanHttpsUrl(item["rhpUrl"]),
                prospectusUrl = asCleanHttpsUrl(item["prospectusUrl"]),
                documentsSource = asCleanString(item["documentsSource"]),
                documentsUpdatedAtMs = asSafeLong(item["documentsUpdatedAtMs"]),
                anchorInvestors = anchorInvestors,
                anchorCount = anchorCount,
                anchorTotalCr = anchorTotalCr,
                faqs = faqs,
            )
        }

        fun parseLastSuccessAtMs(raw: Any?): Long {
            return when (raw) {
                is Timestamp -> raw.toDate().time
                is Date -> raw.time
                is Number -> raw.toLong().coerceAtLeast(0L)
                is String -> parseIsoTimestampMs(raw)
                else -> 0L
            }
        }

        private fun parseIsoTimestampMs(raw: String): Long {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return 0L
            trimmed.toLongOrNull()?.let { numeric ->
                if (numeric > 1_000_000_000_000L) return numeric
            }
            // Normalize ISO-8601 colon timezone offset (+05:30 -> +0530) for minSdk 24 SimpleDateFormat
            val normalized = trimmed.replace(Regex("([+-]\\d{2}):(\\d{2})$"), "$1$2")
            for (pattern in ISO_UTC_PATTERNS) {
                val parsed = runCatching {
                    SimpleDateFormat(pattern, Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                        isLenient = false
                    }.parse(normalized)?.time
                }.getOrNull()
                if (parsed != null && parsed > 0L) return parsed
            }
            return 0L
        }

        fun formatUpdatedAgoLabel(
            lastSuccessAtMs: Long,
            nowMs: Long = System.currentTimeMillis(),
        ): String {
            if (lastSuccessAtMs <= 0L) return "Last updated recently"
            val diffMs = (nowMs - lastSuccessAtMs).coerceAtLeast(0L)
            val diffMinutes = diffMs / 60_000L
            return when {
                diffMinutes < 1L -> "Last updated just now"
                diffMinutes < 60L -> "Last updated $diffMinutes min ago"
                diffMinutes < 24L * 60L -> "Last updated ${diffMinutes / 60L} hr ago"
                else -> {
                    val days = diffMinutes / (24L * 60L)
                    if (days == 1L) "Last updated 1 day ago" else "Last updated $days days ago"
                }
            }
        }

        fun isDataDelayed(
            lastSuccessAtMs: Long,
            nowMs: Long = System.currentTimeMillis(),
        ): Boolean {
            if (lastSuccessAtMs <= 0L) return false
            if ((nowMs - lastSuccessAtMs) <= DELAYED_DATA_THRESHOLD_MS) return false
            val istCalendar = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply {
                timeInMillis = nowMs
            }
            val minutesOfDay = istCalendar.get(Calendar.HOUR_OF_DAY) * 60 +
                istCalendar.get(Calendar.MINUTE)
            return minutesOfDay in (7 * 60 + 30)..(22 * 60 + 30)
        }

        private fun parseIpoStatus(raw: String): IpoStatus {
            return when (raw.trim().uppercase(Locale.US)) {
                "LIVE", "OPEN" -> IpoStatus.LIVE
                "PRE_APPLY", "PRE-APPLY", "PREAPPLY" -> IpoStatus.PRE_APPLY
                "UPCOMING" -> IpoStatus.UPCOMING
                "CLOSED", "LISTED" -> IpoStatus.CLOSED
                else -> IpoStatus.UPCOMING
            }
        }

        fun formatSourceDisplayName(raw: String): String {
            val normalized = raw.trim().lowercase(Locale.US)
            if (normalized.isEmpty() || normalized.contains("gmp")) return ""
            return when {
                normalized.startsWith("nse") -> "NSE India"
                normalized.startsWith("investorgain") -> "InvestorGain"
                normalized.startsWith("ipowatch") -> "IPOWatch"
                normalized.startsWith("chittorgarh") -> "Chittorgarh"
                else -> ""
            }
        }

        fun formatSourceDisplayNames(rawSources: Iterable<String>): List<String> {
            return rawSources
                .map { formatSourceDisplayName(it) }
                .filter { it.isNotBlank() }
                .distinct()
        }

        fun formatCatalogSourceSummary(rawSources: Iterable<String>): String {
            val friendly = formatSourceDisplayNames(rawSources)
            if (friendly.isEmpty()) return "Cloud Sync"
            val primary = listOf("InvestorGain", "NSE India").filter { it in friendly }
            val selected = if (primary.isNotEmpty()) primary else friendly.take(2)
            return selected.joinToString(" • ")
        }

        fun formatSubscriptionScopeLabel(
            rawScope: String?,
            sourceDisplay: String = "",
        ): String {
            return when (rawScope?.trim()?.uppercase(Locale.US)) {
                "COMBINED_NSE_BSE", "COMBINED" -> "NSE + BSE combined"
                "NSE_ONLY" -> "NSE only (partial)"
                "COMPLETE" -> if (sourceDisplay.equals("InvestorGain", ignoreCase = true)) {
                    "single exchange, final"
                } else {
                    "single exchange, final"
                }
                else -> ""
            }
        }

        fun formatSubscriptionAsOfDateTime(epochMs: Long): String {
            if (epochMs <= 0L) return ""
            val formatted = SimpleDateFormat("d MMM yyyy, h:mm a", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Asia/Kolkata")
            }.format(Date(epochMs))
            return "Data as of $formatted IST"
        }

        fun formatSubscriptionAsOfTime(epochMs: Long): String {
            if (epochMs <= 0L) return ""
            return SimpleDateFormat("d MMM yyyy, h:mm a", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Asia/Kolkata")
            }.format(Date(epochMs)) + " IST"
        }

        fun formatSubscriptionSourceLabel(
            subscriptionSource: String?,
            subscriptionScope: String?,
            subscriptionUpdatedAtMs: Long = 0L,
            fallbackSources: List<String> = emptyList(),
        ): String {
            val normalizedScope = subscriptionScope?.trim()?.uppercase(Locale.US).orEmpty()
            if (normalizedScope == "NSE_ONLY") {
                return "NSE only (partial)"
            }
            val sourceDisplay = subscriptionSource
                ?.let { formatSourceDisplayName(it) }
                ?.takeIf { it.isNotBlank() }
                ?: formatSourceDisplayNames(fallbackSources).let { names ->
                    when {
                        "InvestorGain" in names -> "InvestorGain"
                        "NSE India" in names -> "NSE India"
                        else -> names.firstOrNull().orEmpty()
                    }
                }
            if (sourceDisplay.isBlank()) return ""

            return when (normalizedScope) {
                "COMBINED_NSE_BSE", "COMBINED" -> "$sourceDisplay (NSE + BSE combined)"
                "COMPLETE" -> "$sourceDisplay (single exchange, final)"
                else -> sourceDisplay
            }
        }

        private fun asCleanString(value: Any?): String = (value as? String)?.trim().orEmpty()

        private fun asStringList(value: Any?): List<String> {
            val list = value as? List<*> ?: return emptyList()
            return list.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
        }

        fun parseDailySubscriptions(raw: Any?): List<DaySubscription> {
            val list = raw as? List<*> ?: return emptyList()
            return list.mapNotNull { entry ->
                val map = entry as? Map<*, *> ?: return@mapNotNull null
                val dayLabel = asCleanString(map["dayLabel"])
                if (dayLabel.isBlank()) return@mapNotNull null
                val qibX = asSafeDouble(map["qibX"]).coerceAtLeast(0.0)
                val bNiiX = asSafeDouble(map["bNiiX"]).coerceAtLeast(0.0)
                val sNiiX = asSafeDouble(map["sNiiX"]).coerceAtLeast(0.0)
                val rawNiiX = asSafeDouble(map["niiX"]).coerceAtLeast(0.0)
                val niiX = if (rawNiiX > 0.0) {
                    rawNiiX
                } else if (bNiiX > 0.0 || sNiiX > 0.0) {
                    ((bNiiX * 2.0) + sNiiX) / 3.0
                } else {
                    0.0
                }
                val retailX = asSafeDouble(map["retailX"]).coerceAtLeast(0.0)
                val totalX = asSafeDouble(map["totalX"]).coerceAtLeast(0.0)
                DaySubscription(
                    dayLabel = dayLabel,
                    qibX = qibX,
                    niiX = niiX,
                    retailX = retailX,
                    totalX = totalX,
                    dateLabel = asCleanString(map["dateLabel"]),
                    bNiiX = bNiiX,
                    sNiiX = sNiiX,
                    timeLabel = asCleanString(map["timeLabel"]),
                )
            }.take(5)
        }

        private fun asSafeInt(value: Any?): Int {
            return when (value) {
                is Int -> value
                is Long -> value.toInt()
                is Double -> if (value.isFinite()) value.roundToInt() else 0
                is Float -> if (value.isFinite()) value.roundToInt() else 0
                is Number -> value.toInt()
                is String -> value.trim().toDoubleOrNull()?.takeIf { it.isFinite() }?.roundToInt() ?: 0
                else -> 0
            }
        }

        private fun asSafeLong(value: Any?): Long {
            return when (value) {
                is Long -> value
                is Int -> value.toLong()
                is Double -> if (value.isFinite()) value.toLong() else 0L
                is Number -> value.toLong()
                is String -> value.trim().toLongOrNull() ?: 0L
                else -> 0L
            }
        }

        fun parseAnchorInvestors(raw: Any?): List<AnchorInvestor> {
            val list = raw as? List<*> ?: return emptyList()
            return list.mapNotNull { entry ->
                val map = entry as? Map<*, *> ?: return@mapNotNull null
                val name = asCleanString(map["name"])
                if (name.isBlank()) return@mapNotNull null
                AnchorInvestor(
                    name = name,
                    sharesAllotted = asNullableLong(map["sharesAllotted"]),
                    amountCr = asNullableDouble(map["amountCr"]),
                    pctAllocated = asNullableDouble(map["pctAllocated"]),
                    pctOfIssue = asNullableDouble(map["pctOfIssue"]),
                )
            }
        }

        private fun asNullableLong(value: Any?): Long? {
            val parsed = when (value) {
                is Long -> value
                is Int -> value.toLong()
                is Double -> if (value.isFinite()) value.toLong() else null
                is Float -> if (value.isFinite()) value.toLong() else null
                is Number -> value.toLong()
                is String -> value.trim().replace(",", "").toDoubleOrNull()
                    ?.takeIf { it.isFinite() }?.toLong()
                else -> null
            }
            return parsed?.takeIf { it >= 0L }
        }

        private fun asNullableDouble(value: Any?): Double? {
            val parsed = when (value) {
                is Double -> value
                is Float -> value.toDouble()
                is Number -> value.toDouble()
                is String -> value.trim().replace(",", "").toDoubleOrNull()
                else -> null
            }
            return parsed?.takeIf { it.isFinite() && it >= 0.0 }
        }

        private fun asSafeDouble(value: Any?): Double {
            val parsed = when (value) {
                is Double -> value
                is Float -> value.toDouble()
                is Number -> value.toDouble()
                is String -> value.trim().toDoubleOrNull() ?: 0.0
                else -> 0.0
            }
            return if (parsed.isFinite()) parsed else 0.0
        }

        private val GMP_TERM_REGEX = Regex("""\bgmp\b|grey\s+market|gray\s+market""", RegexOption.IGNORE_CASE)

        internal fun isDisallowedOverviewText(text: String): Boolean {
            val trimmed = text.trim()
            if (trimmed.isBlank()) return true
            if (trimmed.contains("tracked via", ignoreCase = true)) return true
            if (trimmed.contains("investorgain", ignoreCase = true)) return true
            if (GMP_TERM_REGEX.containsMatchIn(trimmed)) return true
            return false
        }

        private fun parseBusinessOverview(raw: Any?): String {
            val candidate = when (raw) {
                is Map<*, *> -> asCleanString(raw["text"])
                is String -> asCleanString(raw)
                else -> ""
            }
            return if (isDisallowedOverviewText(candidate)) "" else candidate
        }

        private fun asCleanHttpsUrl(value: Any?): String {
            val cleaned = asCleanString(value).take(500)
            return if (cleaned.startsWith("https://", ignoreCase = true)) cleaned else ""
        }

        internal fun parseLeadManagers(raw: Any?): List<String> {
            return when (raw) {
                is List<*> -> raw
                    .mapNotNull { (it as? String)?.trim()?.trim('"', '\'', '“', '”')?.takeIf { s -> s.isNotEmpty() }?.take(120) }
                    .distinct()
                    .take(15)
                is String -> raw
                    .split(Regex("[,\\n]+"))
                    .map { it.trim().trim('"', '\'', '“', '”').take(120) }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(15)
                else -> emptyList()
            }
        }

        internal fun parseFinancialYears(raw: Any?): List<FinancialYearReport> {
            val list = raw as? List<*> ?: return emptyList()
            return list.mapNotNull { entry ->
                val map = entry as? Map<*, *> ?: return@mapNotNull null
                val fy = asCleanString(map["fiscalYear"]).take(32)
                if (fy.isEmpty()) return@mapNotNull null
                FinancialYearReport(
                    fiscalYear = fy,
                    assetsCr = asSafeDouble(map["assetsCr"]),
                    revenueCr = asSafeDouble(map["revenueCr"]),
                    ebitdaCr = asSafeDouble(map["ebitdaCr"]),
                    patCr = asSafeDouble(map["patCr"]),
                    netWorthCr = asSafeDouble(map["netWorthCr"]),
                    totalDebtCr = asSafeDouble(map["totalDebtCr"]),
                )
            }.take(6)
        }

        internal fun parseValuationMetrics(raw: Any?): ValuationMetrics {
            val map = raw as? Map<*, *>
                ?: return ValuationMetrics(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
            return ValuationMetrics(
                eps = asSafeDouble(map["eps"]),
                peRatio = asSafeDouble(map["peRatio"]),
                ronwPercent = asSafeDouble(map["ronwPercent"]),
                roePercent = asSafeDouble(map["roePercent"]),
                debtToEquity = asSafeDouble(map["debtToEquity"]),
                navPerShare = asSafeDouble(map["navPerShare"]),
                priceToBook = asSafeDouble(map["priceToBook"]),
                marketCapCr = asSafeDouble(map["marketCapCr"]).coerceAtLeast(0.0),
            )
        }

        internal fun parseFaqs(raw: Any?): List<IpoFaqItem> {
            val list = raw as? List<*> ?: return emptyList()
            return list.mapNotNull { entry ->
                val map = entry as? Map<*, *> ?: return@mapNotNull null
                val q = asCleanString(map["question"]).take(300)
                val a = asCleanString(map["answer"]).take(1200)
                if (q.isEmpty() || a.isEmpty()) null else IpoFaqItem(question = q, answer = a)
            }.take(15)
        }

        private fun parseObjectsOfIssue(raw: Any?): List<String> {
            val list = raw as? List<*> ?: return emptyList()
            return list.mapNotNull { entry ->
                val formatted = when (entry) {
                    is Map<*, *> -> {
                        val text = asCleanString(entry["text"])
                        if (text.isBlank()) {
                            ""
                        } else {
                            val amountCr = asSafeDouble(entry["amountCr"])
                            if (amountCr > 0.0 && !text.contains("₹") && !text.contains("Cr", ignoreCase = true)) {
                                val amountLabel = if (amountCr % 1.0 == 0.0) {
                                    amountCr.toLong().toString()
                                } else {
                                    String.format(Locale.US, "%.2f", amountCr).trimEnd('0').trimEnd('.')
                                }
                                "$text (₹$amountLabel Cr)"
                            } else {
                                text
                            }
                        }
                    }
                    is String -> asCleanString(entry)
                    else -> ""
                }
                formatted.takeIf { !isDisallowedOverviewText(it) }
            }
        }
    }
}
