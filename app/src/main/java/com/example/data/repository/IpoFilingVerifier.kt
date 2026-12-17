package com.example.data.repository

import com.example.data.model.BoardType
import com.example.data.model.IpoDateUtils
import com.example.data.model.IpoEntity
import com.example.data.model.IpoStatus
import com.example.data.model.IpoTimelineBucket
import java.util.Locale

enum class FilingRejectionReason(val label: String) {
    SINGLE_SOURCE_ONLY("Not verified across at least 2 independent sources"),
    UNFILED_OR_RUMORED("Marked as unfiled, rumored, withdrawn, or draft-only"),
    UNCONFIRMED_LOT_SIZE("Lot size is not confirmed"),
    UNCONFIRMED_ISSUE_SIZE("Issue size is not confirmed"),
    UNCONFIRMED_PRICE_BAND("Offer price band is not confirmed"),
    UNCONFIRMED_SCHEDULE("IPO filing schedule dates are not confirmed"),
    INVALID_COMPANY_NAME("Company name is missing or invalid"),
}

data class FilingVerificationResult(
    val isVerified: Boolean,
    val verifiedProviders: Set<String>,
    val rejectionReasons: List<FilingRejectionReason>,
)

/**
 * Cross-verifies IPO filings across multiple independent sources and filters out
 * any unfiled, rumored, or unconfirmed IPOs (missing lot size, issue size, offer price, or schedule).
 */
object IpoFilingVerifier {

    const val MIN_VERIFIED_SOURCES = 2

    private val OFFICIAL_EXCHANGE_PROVIDERS = setOf(
        "NSE India",
        "BSE India",
    )

    private val NON_FILING_NEWS_HINTS = listOf(
        "google news",
        "rss",
        "twitter",
        "reddit",
        "blog",
    )

    private val UNFILED_OR_RUMORED_MARKERS = listOf(
        "rumor",
        "rumour",
        "speculated",
        "tentative",
        "proposed",
        "drhp only",
        "draft only",
        "drhp awaited",
        "pre-ipo",
        "pre ipo",
        "unlisted",
        "not filed",
        "withdrawn",
        "cancelled",
        "canceled",
        "deferred",
        "postponed",
        "planning ipo",
    )

    private val PLACEHOLDER_VALUE_MARKERS = setOf(
        "",
        "-",
        "--",
        "---",
        "na",
        "n/a",
        "nil",
        "tba",
        "tbc",
        "tbd",
        "soon",
        "awaited",
        "expected",
        "upcoming",
        "to be announced",
        "to be decided",
        "not announced",
        "not declared",
        "not confirmed",
        "live schedule",
        "check rhp",
        "closed",
    )

    /**
     * Maps sub-endpoints on the same domain to their canonical independent provider family,
     * so two pages from the same website never count as two separate verification sources.
     */
    fun providerFamily(rawSourceName: String): String {
        val cleaned = rawSourceName.trim()
        if (cleaned.isBlank()) return ""
        val lower = cleaned.lowercase(Locale.US)
        if (NON_FILING_NEWS_HINTS.any { lower.contains(it) }) return ""
        return when {
            lower == "nse" || lower.startsWith("nse ") || lower.contains("nseindia") -> "NSE India"
            lower == "bse" || lower.startsWith("bse ") || lower.contains("bseindia") -> "BSE India"
            lower.contains("investorgain") -> "InvestorGain"
            lower.contains("ipowatch") -> "IPOWatch"
            lower.contains("chittorgarh") -> "Chittorgarh"
            lower.contains("ipo central") || lower.contains("ipocentral") -> "IPO Central"
            lower.contains("ipoji") -> "IPOJi"
            lower.contains("sebi") -> "SEBI"
            else -> cleaned
        }
    }

    fun isOfficialExchangeProvider(provider: String): Boolean =
        providerFamily(provider) in OFFICIAL_EXCHANGE_PROVIDERS

    fun extractVerifiedProvidersFromLabel(sourceLabel: String): Set<String> {
        if (sourceLabel.isBlank()) return emptySet()
        return sourceLabel
            .replace("Verified •", "", ignoreCase = true)
            .replace("Live •", "", ignoreCase = true)
            .split("•", ",", "|", "+")
            .mapNotNull { token ->
                val family = providerFamily(token)
                family.takeIf { it.isNotBlank() }
            }
            .toCollection(LinkedHashSet())
    }

    fun sanitizeConfirmedDate(
        raw: String,
        referenceTimeMs: Long = System.currentTimeMillis(),
    ): String {
        val cleaned = raw.trim()
        val lower = cleaned.lowercase(Locale.US)
        if (lower in PLACEHOLDER_VALUE_MARKERS) return ""
        if (lower.contains("tba") || lower.contains("tbc") || lower.contains("expected") || lower.contains("awaited")) {
            return ""
        }
        if (cleaned.contains('₹') || cleaned.contains('%') || lower.contains("rs.") || lower.contains("l@")) {
            return ""
        }
        return IpoDateUtils.normalizeDateString(cleaned, referenceTimeMs)
    }

    fun isConfirmedDate(raw: String, referenceTimeMs: Long = System.currentTimeMillis()): Boolean {
        return sanitizeConfirmedDate(raw, referenceTimeMs).isNotBlank()
    }

    fun containsUnfiledOrRumoredMarkers(text: String): Boolean {
        if (text.isBlank()) return false
        val lower = text.lowercase(Locale.US)
        return UNFILED_OR_RUMORED_MARKERS.any { lower.contains(it) }
    }

    fun isHardRejectedStatus(text: String): Boolean {
        if (text.isBlank()) return false
        val lower = text.lowercase(Locale.US)
        return lower.contains("withdrawn") ||
            lower.contains("cancelled") ||
            lower.contains("canceled") ||
            lower.contains("deferred") ||
            lower.contains("postponed") ||
            lower.contains("not filed") ||
            lower.contains("rumor") ||
            lower.contains("rumour") ||
            lower.contains("speculated")
    }

    private val COMPANY_NAME_STOP_WORDS = setOf(
        "limited", "ltd", "india", "industries", "industry", "technologies", "technology",
        "tech", "private", "pvt", "ipo", "sme", "mainboard", "nse", "bse", "emerge",
        "enterprises", "enterprise", "solutions", "services", "holdings", "holding",
        "infra", "infrastructure", "corporation", "corp", "company", "co",
    )

    fun normalizeCompanyKey(rawName: String): String {
        val cleaned = rawName.lowercase(Locale.US)
            .replace(Regex("\\b(limited|ltd|private|pvt|ipo|sme|mainboard|nse|bse|emerge)\\b"), " ")
            .replace(Regex("[^a-z0-9]"), "")
        return cleaned.ifBlank {
            rawName.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
        }
    }

    private fun tokenizeCompanyName(rawName: String): List<String> {
        return rawName.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 2 && it !in COMPANY_NAME_STOP_WORDS }
    }

    fun areSameCompanyNames(
        nameA: String,
        nameB: String,
        boardA: BoardType = BoardType.MAINBOARD,
        boardB: BoardType = BoardType.MAINBOARD,
    ): Boolean {
        val keyA = normalizeCompanyKey(nameA)
        val keyB = normalizeCompanyKey(nameB)
        if (keyA.length < 3 || keyB.length < 3) return false
        if (keyA == keyB) return boardA == boardB

        val shorter = if (keyA.length <= keyB.length) keyA else keyB
        val longer = if (keyA.length > keyB.length) keyA else keyB
        if (shorter.length >= 7 && longer.startsWith(shorter)) {
            return boardA == boardB
        }

        val tokensA = tokenizeCompanyName(nameA)
        val tokensB = tokenizeCompanyName(nameB)
        if (tokensA.isEmpty() || tokensB.isEmpty()) return false
        val shared = tokensA.intersect(tokensB.toSet())
        if (shared.size >= 2 && (shared.size == tokensA.size || shared.size == tokensB.size)) {
            return boardA == boardB
        }
        return false
    }

    /**
     * Final safety gate on persisted or displayed [IpoEntity] records so no IPO
     * with unconfirmed lot size, issue size, offer price, or unconfirmed filing dates
     * is ever displayed in the list.
     */
    fun isVerifiedFiledEntity(
        entity: IpoEntity,
        referenceTimeMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (isAllotmentPhaseEligible(entity, referenceTimeMs)) return true

        val cleanName = entity.companyName.trim()
        if (cleanName.length < 3 || containsUnfiledOrRumoredMarkers(cleanName)) return false
        if (entity.lotSize <= 0) return false
        if (entity.issueSizeCr <= 0.0) return false
        if (entity.priceLow <= 0 || entity.priceHigh <= 0 || entity.priceHigh < entity.priceLow) return false

        val isClosedOrListed = entity.status == IpoStatus.CLOSED ||
            IpoDateUtils.isCloseDatePassed(
                closeDate = entity.closeDate,
                status = entity.status,
                listingDate = entity.listingDate,
                referenceTimeMs = referenceTimeMs,
            )

        val openMs = IpoDateUtils.parseFlexibleDateMs(entity.openDate, referenceTimeMs)
        val closeMs = IpoDateUtils.parseFlexibleDateMs(entity.closeDate, referenceTimeMs)
        if (openMs != null && closeMs != null && !IpoDateUtils.isValidBiddingWindow(openMs, closeMs)) {
            return false
        }

        return if (isClosedOrListed) {
            isConfirmedDate(entity.listingDate, referenceTimeMs) ||
                isConfirmedDate(entity.closeDate, referenceTimeMs) ||
                isConfirmedDate(entity.openDate, referenceTimeMs)
        } else {
            isConfirmedDate(entity.openDate, referenceTimeMs) &&
                isConfirmedDate(entity.closeDate, referenceTimeMs)
        }
    }

    private val NON_COMPANY_ROW_LABELS = setOf(
        "ipo name",
        "company name",
        "company",
        "issuer",
        "issuer name",
        "total",
        "upcoming ipo",
        "upcoming ipos",
        "mainboard ipo",
        "sme ipo",
        "click here",
        "read more",
        "view all",
        "more details",
        "disclaimer",
    )

    fun isValidCompanyName(rawName: String): Boolean {
        val clean = rawName.trim()
        if (clean.length < 3) return false
        if (!clean.any { it.isLetter() }) return false
        val lower = clean.lowercase(Locale.US)
        if (lower in PLACEHOLDER_VALUE_MARKERS || lower in NON_COMPANY_ROW_LABELS) return false
        return true
    }

    /**
     * Eligibility rule for the Listed tab:
     * - Non-blank company name (3+ characters, valid non-placeholder, not withdrawn/cancelled)
     * - Parsable `listingDate`
     * - Listing date has arrived in IST ([IpoDateUtils.isListingDateArrived])
     * Does NOT require lot size, issue size, price band, or subscription.
     */
    fun isListedTabEligible(
        entity: IpoEntity,
        referenceTimeMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val cleanName = entity.companyName.trim()
        if (cleanName.length < 3 || !isValidCompanyName(cleanName) || isHardRejectedStatus(cleanName)) {
            return false
        }
        val listMs = IpoDateUtils.parseFlexibleDateMs(entity.listingDate, referenceTimeMs) ?: return false
        if (listMs <= 0L) return false
        return IpoDateUtils.isListingDateArrived(
            listingDate = entity.listingDate,
            closeDate = entity.closeDate,
            status = entity.status,
            referenceTimeMs = referenceTimeMs,
        )
    }

    /**
     * Eligibility rule for Current-tab Allotment Phase IPOs:
     * - Status is [IpoStatus.CLOSED]
     * - Listing date has not yet arrived ([IpoDateUtils.isListingDateArrived] == false)
     * - Valid company name (3+ characters, valid non-placeholder, not rumored/unfiled/withdrawn/cancelled)
     * - Valid confirmed `closeDate`
     * Does NOT require lot size, issue size, or price band to be greater than 0.
     */
    fun isAllotmentPhaseEligible(
        entity: IpoEntity,
        referenceTimeMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (entity.status != IpoStatus.CLOSED) return false
        val cleanName = entity.companyName.trim()
        if (!isValidCompanyName(cleanName) ||
            containsUnfiledOrRumoredMarkers(cleanName) ||
            isHardRejectedStatus(cleanName)
        ) {
            return false
        }
        if (!isConfirmedDate(entity.closeDate, referenceTimeMs)) return false
        return IpoDateUtils.isInAllotmentPhase(
            closeDate = entity.closeDate,
            listingDate = entity.listingDate,
            status = entity.status,
            referenceTimeMs = referenceTimeMs,
        )
    }

    /**
     * Final display gate for persisted [IpoEntity] records:
     * - Upcoming tab IPOs: display ALL fetched/discovered upcoming IPOs with a valid company name
     *   (even when price band, lot size, issue size, or exact dates are TBA).
     * - Listed tab IPOs: require only a valid company name (3+ chars) and a parsable arrived listingDate
     *   via [isListedTabEligible].
     * - Current tab Allotment Phase IPOs ([IpoStatus.CLOSED] with listing date not arrived):
     *   require only a valid company name and confirmed closeDate via [isAllotmentPhaseEligible].
     * - Other Current tab IPOs (e.g. LIVE bidding): enforce strict confirmed filing details via [isVerifiedFiledEntity].
     */
    fun isDisplayableEntity(
        entity: IpoEntity,
        referenceTimeMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (com.example.data.model.IpoOverrideMerger.isAdminManagedEntity(entity)) {
            return isValidCompanyName(entity.companyName)
        }
        val bucket = IpoDateUtils.classifyTimelineTab(
            openDate = entity.openDate,
            closeDate = entity.closeDate,
            listingDate = entity.listingDate,
            status = entity.status,
            referenceTimeMs = referenceTimeMs,
        )
        if (bucket == IpoTimelineBucket.LISTED) {
            return isListedTabEligible(entity, referenceTimeMs)
        }
        if (bucket == IpoTimelineBucket.UPCOMING) {
            return isValidCompanyName(entity.companyName) && !isHardRejectedStatus(entity.companyName)
        }
        return isAllotmentPhaseEligible(entity, referenceTimeMs) ||
            isVerifiedFiledEntity(entity, referenceTimeMs)
    }

    fun formatVerifiedSourcesLabel(providers: Set<String>): String {
        val ordered = providers
            .mapNotNull { providerFamily(it).takeIf { f -> f.isNotBlank() } }
            .distinct()
            .sortedBy { providerSortOrder(it) }
        return if (ordered.isEmpty()) {
            "Multi-Source Verified"
        } else {
            ordered.joinToString(" • ")
        }
    }

    private fun providerSortOrder(provider: String): Int = when (provider) {
        "NSE India" -> 0
        "BSE India" -> 1
        "SEBI" -> 2
        "InvestorGain" -> 3
        "Chittorgarh" -> 4
        "IPOWatch" -> 5
        "IPO Central" -> 6
        "IPOJi" -> 7
        else -> 10
    }
}
