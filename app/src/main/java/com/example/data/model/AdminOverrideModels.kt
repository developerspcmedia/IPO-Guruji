package com.example.data.model

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

private val adminOverrideJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

@Keep
@IgnoreExtraProperties
data class IpoOverrideDocument(
    @DocumentId val id: String = "",
    val targetIpoId: String = "",
    val normalizedKey: String = "",
    val companyName: String = "",
    val published: Boolean = true,
    val customIpo: Boolean = false,
    val hidden: Boolean = false,
    val shortCode: String? = null,
    val sector: String? = null,
    val boardType: String? = null,
    val exchange: String? = null,
    val status: String? = null,
    val openDate: String? = null,
    val closeDate: String? = null,
    val allotmentDate: String? = null,
    val listingDate: String? = null,
    val priceLow: Int? = null,
    val priceHigh: Int? = null,
    val faceValue: Int? = null,
    val lotSize: Int? = null,
    val issueSizeCr: Double? = null,
    val freshIssueCr: Double? = null,
    val ofsCr: Double? = null,
    val listingPrice: Double? = null,
    val qibSubX: Double? = null,
    val bNiiSubX: Double? = null,
    val sNiiSubX: Double? = null,
    val retailSubX: Double? = null,
    val employeeSubX: Double? = null,
    val totalSubX: Double? = null,
    val registrarName: String? = null,
    val registrarUrl: String? = null,
    val overview: String? = null,
    val objectsOfIssue: List<String>? = null,
    val logoUrl: String? = null,
    val leadManagers: List<String>? = null,
    val strengths: List<String>? = null,
    val risks: List<String>? = null,
    val rhpUrl: String? = null,
    val drhpUrl: String? = null,
    val prospectusUrl: String? = null,
    val faqs: List<IpoFaqItem>? = null,
    val valuation: ValuationMetrics? = null,
    val financialYears: List<FinancialYearReport>? = null,
    val employeeDiscount: String? = null,
    val marketMakerName: String? = null,
    val marketMakerShares: String? = null,
    val anchorBidDate: String? = null,
    val anchorPortionCr: Double? = null,
    val anchorShares: String? = null,
    val anchorLockIn30Date: String? = null,
    val anchorLockIn90Date: String? = null,
    val anchorPdfUrl: String? = null,
    val companyAddress: String? = null,
    val companyEmail: String? = null,
    val companyPhone: String? = null,
    val companyWebsite: String? = null,
    val reviewVerdict: String? = null,
    val registrarEmail: String? = null,
    val registrarPhone: String? = null,
    val adminNote: String? = null,
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun stripSubscriptionOverrides(): IpoOverrideDocument = copy(
        qibSubX = null,
        bNiiSubX = null,
        sNiiSubX = null,
        retailSubX = null,
        employeeSubX = null,
        totalSubX = null,
    )

    /**
     * Counts non-null manually overridden fields (excluding subscription metrics, which are always live-synced).
     */
    fun overriddenFieldCount(baseLiveIpo: IpoEntity? = null): Int {
        var count = 0
        if (baseLiveIpo != null && companyName.isNotBlank() && companyName.trim() != baseLiveIpo.companyName.trim()) {
            count++
        }
        val optionalFields: List<Any?> = listOf(
            shortCode,
            sector,
            boardType,
            exchange,
            status,
            overview,
            openDate,
            closeDate,
            allotmentDate,
            listingDate,
            priceLow,
            priceHigh,
            faceValue,
            lotSize,
            issueSizeCr,
            freshIssueCr,
            ofsCr,
            listingPrice,
            registrarName,
            registrarUrl,
            objectsOfIssue,
            logoUrl,
            leadManagers,
            strengths,
            risks,
            rhpUrl,
            drhpUrl,
            prospectusUrl,
            faqs,
            valuation,
            financialYears,
            employeeDiscount,
            marketMakerName,
            marketMakerShares,
            anchorBidDate,
            anchorPortionCr,
            anchorShares,
            anchorLockIn30Date,
            anchorLockIn90Date,
            anchorPdfUrl,
            companyAddress,
            companyEmail,
            companyPhone,
            companyWebsite,
            reviewVerdict,
            registrarEmail,
            registrarPhone,
        )
        count += optionalFields.count { it != null }
        return count
    }

    fun hasAnyManualChanges(baseLiveIpo: IpoEntity? = null): Boolean =
        customIpo || hidden || !adminNote.isNullOrBlank() || overriddenFieldCount(baseLiveIpo) > 0

    private fun sanitizedObjectsOfIssue(): List<String>? =
        objectsOfIssue
            ?.map { it.trim().take(240) }
            ?.filter { it.isNotEmpty() }
            ?.take(10)
            ?.takeIf { it.isNotEmpty() }

    private fun sanitizedStringList(raw: List<String>?, maxItems: Int, maxLen: Int): List<String>? =
        raw
            ?.map { it.trim().take(maxLen) }
            ?.filter { it.isNotEmpty() }
            ?.take(maxItems)
            ?.takeIf { it.isNotEmpty() }

    private fun sanitizedHttpsUrl(raw: String?): String? {
        val cleaned = raw?.trim().orEmpty().take(500)
        if (cleaned.isEmpty()) return null
        return if (isSafeHttpsUrl(cleaned)) cleaned else null
    }

    private fun buildFaqsList(): List<Map<String, Any>>? {
        val items = faqs ?: return null
        val cleaned = items
            .mapNotNull { item ->
                val q = item.question.trim().take(300)
                val a = item.answer.trim().take(1200)
                if (q.isEmpty() || a.isEmpty()) return@mapNotNull null
                mapOf<String, Any>(
                    "question" to q,
                    "answer" to a,
                )
            }
            .take(15)
        return cleaned.takeIf { it.isNotEmpty() }
    }

    private fun buildValuationMap(): Map<String, Any>? {
        val v = valuation ?: return null
        fun safeDouble(value: Double): Double = if (value.isFinite()) value else 0.0
        return mapOf(
            "eps" to safeDouble(v.eps),
            "peRatio" to safeDouble(v.peRatio),
            "ronwPercent" to safeDouble(v.ronwPercent),
            "roePercent" to safeDouble(v.roePercent),
            "debtToEquity" to safeDouble(v.debtToEquity),
            "navPerShare" to safeDouble(v.navPerShare),
            "priceToBook" to safeDouble(v.priceToBook),
            "marketCapCr" to safeDouble(v.marketCapCr).coerceAtLeast(0.0),
        )
    }

    private fun buildFinancialYearsList(): List<Map<String, Any>>? {
        val rows = financialYears ?: return null
        fun safeDouble(value: Double): Double = if (value.isFinite()) value else 0.0
        val cleaned = rows
            .mapNotNull { row ->
                val fy = row.fiscalYear.trim().take(32)
                if (fy.isEmpty()) return@mapNotNull null
                mapOf<String, Any>(
                    "fiscalYear" to fy,
                    "assetsCr" to safeDouble(row.assetsCr),
                    "revenueCr" to safeDouble(row.revenueCr),
                    "ebitdaCr" to safeDouble(row.ebitdaCr),
                    "patCr" to safeDouble(row.patCr),
                    "netWorthCr" to safeDouble(row.netWorthCr),
                    "totalDebtCr" to safeDouble(row.totalDebtCr),
                )
            }
            .take(6)
        return cleaned.takeIf { it.isNotEmpty() }
    }

    private fun buildSectionMaps(): Map<String, Map<String, Any>> {
        val meta = mapOf(
            "shortCode" to shortCode,
            "sector" to sector,
            "boardType" to boardType,
            "exchange" to exchange,
            "status" to status,
            "overview" to overview,
            "objectsOfIssue" to sanitizedObjectsOfIssue(),
            "logoUrl" to sanitizedHttpsUrl(logoUrl),
            "leadManagers" to sanitizedStringList(leadManagers, maxItems = 15, maxLen = 120),
            "strengths" to sanitizedStringList(strengths, maxItems = 15, maxLen = 300),
            "risks" to sanitizedStringList(risks, maxItems = 15, maxLen = 300),
            "rhpUrl" to sanitizedHttpsUrl(rhpUrl),
            "drhpUrl" to sanitizedHttpsUrl(drhpUrl),
            "prospectusUrl" to sanitizedHttpsUrl(prospectusUrl),
            "faqs" to buildFaqsList(),
            "employeeDiscount" to employeeDiscount?.trim()?.take(60)?.takeIf { it.isNotEmpty() },
            "marketMakerName" to marketMakerName?.trim()?.take(140)?.takeIf { it.isNotEmpty() },
            "marketMakerShares" to marketMakerShares?.trim()?.take(120)?.takeIf { it.isNotEmpty() },
            "anchorBidDate" to anchorBidDate?.trim()?.take(20)?.takeIf { it.isNotEmpty() },
            "anchorPortionCr" to anchorPortionCr?.takeIf { it.isFinite() && it >= 0.0 },
            "anchorShares" to anchorShares?.trim()?.take(60)?.takeIf { it.isNotEmpty() },
            "anchorLockIn30Date" to anchorLockIn30Date?.trim()?.take(20)?.takeIf { it.isNotEmpty() },
            "anchorLockIn90Date" to anchorLockIn90Date?.trim()?.take(20)?.takeIf { it.isNotEmpty() },
            "anchorPdfUrl" to sanitizedHttpsUrl(anchorPdfUrl),
            "companyAddress" to companyAddress?.trim()?.take(300)?.takeIf { it.isNotEmpty() },
            "companyEmail" to companyEmail?.trim()?.take(140)?.takeIf { it.isNotEmpty() },
            "companyPhone" to companyPhone?.trim()?.take(40)?.takeIf { it.isNotEmpty() },
            "companyWebsite" to sanitizedHttpsUrl(companyWebsite),
            "reviewVerdict" to reviewVerdict?.trim()?.take(1200)?.takeIf { it.isNotEmpty() },
        ).entries.mapNotNull { (k, v) -> if (v != null) k to v else null }.toMap()

        val schedule = mapOf(
            "openDate" to openDate,
            "closeDate" to closeDate,
            "allotmentDate" to allotmentDate,
            "listingDate" to listingDate,
        ).entries.mapNotNull { (k, v) -> if (v != null) k to v else null }.toMap()

        val pricing = mapOf(
            "priceLow" to priceLow,
            "priceHigh" to priceHigh,
            "faceValue" to faceValue,
            "lotSize" to lotSize,
            "issueSizeCr" to issueSizeCr,
            "freshIssueCr" to freshIssueCr,
            "ofsCr" to ofsCr,
            "listingPrice" to listingPrice,
        ).entries.mapNotNull { (k, v) -> if (v != null) k to v else null }.toMap()

        val registrar = mapOf(
            "registrarName" to registrarName,
            "registrarUrl" to registrarUrl,
            "registrarEmail" to registrarEmail?.trim()?.take(140)?.takeIf { it.isNotEmpty() },
            "registrarPhone" to registrarPhone?.trim()?.take(60)?.takeIf { it.isNotEmpty() },
        ).entries.mapNotNull { (k, v) -> if (v != null) k to v else null }.toMap()

        // Subscription metrics are intentionally excluded: subscription always stays in live sync mode.
        val sections = mutableMapOf<String, Map<String, Any>>()
        if (meta.isNotEmpty()) sections["meta"] = meta
        if (schedule.isNotEmpty()) sections["schedule"] = schedule
        if (pricing.isNotEmpty()) sections["pricing"] = pricing
        if (registrar.isNotEmpty()) sections["registrar"] = registrar
        return sections
    }

    /**
     * Exact create payload mirroring firestore.rules `allow create` (excludes `@DocumentId` `id`,
     * groups fields into structured nested maps, strips null optional values, and never writes subscription).
     */
    fun toCreateMap(): Map<String, Any> {
        val payload = mutableMapOf<String, Any>(
            "targetIpoId" to targetIpoId,
            "normalizedKey" to normalizedKey,
            "companyName" to companyName,
            "published" to published,
            "customIpo" to customIpo,
            "hidden" to hidden,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        payload.putAll(buildSectionMaps())
        buildValuationMap()?.let { payload["valuation"] = it }
        buildFinancialYearsList()?.let { payload["financialYears"] = it }
        return payload
    }

    /**
     * Exact partial update payload mirroring firestore.rules `allow update` (preserves immutable
     * `targetIpoId` and `createdAt`, strips legacy `subscription` maps, and deletes any emptied section maps
     * so reset fields never linger in Cloud Firestore).
     */
    fun toUpdateMap(): Map<String, Any> {
        val sections = buildSectionMaps()
        val payload = mutableMapOf<String, Any>(
            "normalizedKey" to normalizedKey,
            "companyName" to companyName,
            "published" to published,
            "customIpo" to customIpo,
            "hidden" to hidden,
            "subscription" to FieldValue.delete(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        for (sectionKey in listOf("meta", "schedule", "pricing", "registrar")) {
            val sectionMap = sections[sectionKey]
            payload[sectionKey] = sectionMap ?: FieldValue.delete()
        }
        payload["valuation"] = buildValuationMap() ?: FieldValue.delete()
        payload["financialYears"] = buildFinancialYearsList() ?: FieldValue.delete()
        return payload
    }

    companion object {
        @Suppress("UNCHECKED_CAST")
        fun fromDocumentSnapshot(doc: com.google.firebase.firestore.DocumentSnapshot): IpoOverrideDocument? {
            val data = doc.data ?: return null
            val meta = data["meta"] as? Map<String, Any?> ?: emptyMap()
            val schedule = data["schedule"] as? Map<String, Any?> ?: emptyMap()
            val pricing = data["pricing"] as? Map<String, Any?> ?: emptyMap()
            val subscription = data["subscription"] as? Map<String, Any?> ?: emptyMap()
            val registrar = data["registrar"] as? Map<String, Any?> ?: emptyMap()
            val valuationMap = data["valuation"] as? Map<String, Any?>
            val financialYearsRaw = data["financialYears"] as? List<*>

            fun mapStr(m: Map<String, Any?>, key: String): String? =
                (m[key] as? String)?.let(IpoDateUtils::decodeHtmlEntities)
            fun mapInt(m: Map<String, Any?>, key: String): Int? = (m[key] as? Number)?.toInt()
            fun mapDouble(m: Map<String, Any?>, key: String): Double? = (m[key] as? Number)?.toDouble()

            fun mapStrFallback(primary: Map<String, Any?>, key: String): String? =
                ((primary[key] as? String) ?: (data[key] as? String))?.let(IpoDateUtils::decodeHtmlEntities)

            fun mapHttpsUrl(primary: Map<String, Any?>, key: String): String? {
                val raw = mapStrFallback(primary, key)?.trim().orEmpty().take(500)
                if (raw.isEmpty()) return null
                return if (isSafeHttpsUrl(raw)) raw else null
            }

            fun parseStringList(raw: Any?, maxItems: Int, maxLen: Int): List<String>? {
                return when (raw) {
                    is List<*> -> raw
                        .mapNotNull {
                            (it as? String)
                                ?.let(IpoDateUtils::decodeHtmlEntities)
                                ?.trim()
                                ?.takeIf { s -> s.isNotEmpty() }
                                ?.take(maxLen)
                        }
                        .take(maxItems)
                        .takeIf { it.isNotEmpty() }
                    is String -> raw
                        .split(Regex("[,\\n]+"))
                        .map {
                            IpoDateUtils.decodeHtmlEntities(it)
                                .trim()
                                .trim('"', '\'', '“', '”')
                                .take(maxLen)
                        }
                        .filter { it.isNotEmpty() }
                        .take(maxItems)
                        .takeIf { it.isNotEmpty() }
                    else -> null
                }
            }

            val parsedObjectsOfIssue: List<String>? = parseStringList(
                raw = meta["objectsOfIssue"] ?: data["objectsOfIssue"],
                maxItems = 10,
                maxLen = 240,
            )
            val parsedLeadManagers: List<String>? = parseStringList(
                raw = meta["leadManagers"] ?: data["leadManagers"],
                maxItems = 15,
                maxLen = 120,
            )
            val parsedStrengths: List<String>? = parseStringList(
                raw = meta["strengths"] ?: data["strengths"],
                maxItems = 15,
                maxLen = 300,
            )
            val parsedRisks: List<String>? = parseStringList(
                raw = meta["risks"] ?: data["risks"],
                maxItems = 15,
                maxLen = 300,
            )
            val parsedFaqs: List<IpoFaqItem>? = ((meta["faqs"] ?: data["faqs"]) as? List<*>)
                ?.mapNotNull { entry ->
                    val m = entry as? Map<*, *> ?: return@mapNotNull null
                    val q = (m["question"] as? String)?.let(IpoDateUtils::decodeHtmlEntities)?.trim()?.take(300).orEmpty()
                    val a = (m["answer"] as? String)?.let(IpoDateUtils::decodeHtmlEntities)?.trim()?.take(1200).orEmpty()
                    if (q.isEmpty() || a.isEmpty()) null else IpoFaqItem(question = q, answer = a)
                }
                ?.take(15)
                ?.takeIf { it.isNotEmpty() }

            val parsedValuation: ValuationMetrics? = valuationMap?.let { v ->
                ValuationMetrics(
                    eps = mapDouble(v, "eps") ?: 0.0,
                    peRatio = mapDouble(v, "peRatio") ?: 0.0,
                    ronwPercent = mapDouble(v, "ronwPercent") ?: 0.0,
                    roePercent = mapDouble(v, "roePercent") ?: 0.0,
                    debtToEquity = mapDouble(v, "debtToEquity") ?: 0.0,
                    navPerShare = mapDouble(v, "navPerShare") ?: 0.0,
                    priceToBook = mapDouble(v, "priceToBook") ?: 0.0,
                    marketCapCr = (mapDouble(v, "marketCapCr") ?: 0.0).coerceAtLeast(0.0),
                )
            }

            val parsedFinancialYears: List<FinancialYearReport>? = financialYearsRaw
                ?.mapNotNull { entry ->
                    val m = entry as? Map<String, Any?> ?: return@mapNotNull null
                    val fy = (m["fiscalYear"] as? String)?.trim()?.take(32) ?: return@mapNotNull null
                    if (fy.isEmpty()) return@mapNotNull null
                    FinancialYearReport(
                        fiscalYear = fy,
                        assetsCr = mapDouble(m, "assetsCr") ?: 0.0,
                        revenueCr = mapDouble(m, "revenueCr") ?: 0.0,
                        ebitdaCr = mapDouble(m, "ebitdaCr") ?: 0.0,
                        patCr = mapDouble(m, "patCr") ?: 0.0,
                        netWorthCr = mapDouble(m, "netWorthCr") ?: 0.0,
                        totalDebtCr = mapDouble(m, "totalDebtCr") ?: 0.0,
                    )
                }
                ?.take(6)
                ?.takeIf { it.isNotEmpty() }

            val targetId = (data["targetIpoId"] as? String).orEmpty().ifBlank { doc.id }
            val name = (data["companyName"] as? String).orEmpty()
            if (name.isBlank()) return null

            return IpoOverrideDocument(
                id = doc.id,
                targetIpoId = targetId,
                normalizedKey = (data["normalizedKey"] as? String).orEmpty()
                    .ifBlank { IpoOverrideMerger.normalizeCompanyKey(name) },
                companyName = name,
                published = data["published"] as? Boolean ?: true,
                customIpo = data["customIpo"] as? Boolean ?: false,
                hidden = data["hidden"] as? Boolean ?: false,
                shortCode = mapStr(meta, "shortCode"),
                sector = mapStr(meta, "sector"),
                boardType = mapStr(meta, "boardType"),
                exchange = mapStr(meta, "exchange"),
                status = mapStr(meta, "status"),
                overview = mapStr(meta, "overview") ?: mapStr(data, "overview"),
                objectsOfIssue = parsedObjectsOfIssue,
                logoUrl = mapHttpsUrl(meta, "logoUrl"),
                leadManagers = parsedLeadManagers,
                strengths = parsedStrengths,
                risks = parsedRisks,
                rhpUrl = mapHttpsUrl(meta, "rhpUrl"),
                drhpUrl = mapHttpsUrl(meta, "drhpUrl"),
                prospectusUrl = mapHttpsUrl(meta, "prospectusUrl"),
                faqs = parsedFaqs,
                valuation = parsedValuation,
                financialYears = parsedFinancialYears,
                employeeDiscount = mapStrFallback(meta, "employeeDiscount")?.trim()?.take(60)?.takeIf { it.isNotEmpty() },
                marketMakerName = mapStrFallback(meta, "marketMakerName")?.trim()?.take(140)?.takeIf { it.isNotEmpty() },
                marketMakerShares = mapStrFallback(meta, "marketMakerShares")?.trim()?.take(120)?.takeIf { it.isNotEmpty() },
                anchorBidDate = mapStrFallback(meta, "anchorBidDate")?.trim()?.take(20)?.takeIf { it.isNotEmpty() },
                anchorPortionCr = (mapDouble(meta, "anchorPortionCr") ?: (data["anchorPortionCr"] as? Number)?.toDouble())
                    ?.takeIf { it.isFinite() && it >= 0.0 },
                anchorShares = mapStrFallback(meta, "anchorShares")?.trim()?.take(60)?.takeIf { it.isNotEmpty() },
                anchorLockIn30Date = mapStrFallback(meta, "anchorLockIn30Date")?.trim()?.take(20)?.takeIf { it.isNotEmpty() },
                anchorLockIn90Date = mapStrFallback(meta, "anchorLockIn90Date")?.trim()?.take(20)?.takeIf { it.isNotEmpty() },
                anchorPdfUrl = mapHttpsUrl(meta, "anchorPdfUrl"),
                companyAddress = mapStrFallback(meta, "companyAddress")?.trim()?.take(300)?.takeIf { it.isNotEmpty() },
                companyEmail = mapStrFallback(meta, "companyEmail")?.trim()?.take(140)?.takeIf { it.isNotEmpty() },
                companyPhone = mapStrFallback(meta, "companyPhone")?.trim()?.take(40)?.takeIf { it.isNotEmpty() },
                companyWebsite = mapHttpsUrl(meta, "companyWebsite"),
                reviewVerdict = mapStrFallback(meta, "reviewVerdict")?.trim()?.take(1200)?.takeIf { it.isNotEmpty() },
                adminNote = null,
                openDate = mapStr(schedule, "openDate"),
                closeDate = mapStr(schedule, "closeDate"),
                allotmentDate = mapStr(schedule, "allotmentDate"),
                listingDate = mapStr(schedule, "listingDate"),
                priceLow = mapInt(pricing, "priceLow"),
                priceHigh = mapInt(pricing, "priceHigh"),
                faceValue = mapInt(pricing, "faceValue"),
                lotSize = mapInt(pricing, "lotSize"),
                issueSizeCr = mapDouble(pricing, "issueSizeCr"),
                freshIssueCr = mapDouble(pricing, "freshIssueCr"),
                ofsCr = mapDouble(pricing, "ofsCr"),
                listingPrice = mapDouble(pricing, "listingPrice"),
                qibSubX = mapDouble(subscription, "qibSubX"),
                bNiiSubX = mapDouble(subscription, "bNiiSubX"),
                sNiiSubX = mapDouble(subscription, "sNiiSubX"),
                retailSubX = mapDouble(subscription, "retailSubX"),
                employeeSubX = mapDouble(subscription, "employeeSubX"),
                totalSubX = mapDouble(subscription, "totalSubX"),
                registrarName = mapStr(registrar, "registrarName"),
                registrarUrl = mapStr(registrar, "registrarUrl"),
                registrarEmail = mapStrFallback(registrar, "registrarEmail")?.trim()?.take(140)?.takeIf { it.isNotEmpty() },
                registrarPhone = mapStrFallback(registrar, "registrarPhone")?.trim()?.take(60)?.takeIf { it.isNotEmpty() },
                createdAt = doc.getTimestamp("createdAt", com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                updatedAt = doc.getTimestamp("updatedAt", com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class AdminProfileDocument(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    val role: String = "admin",
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val lastActiveAt: Timestamp? = null,
)

@Entity(tableName = "admin_ipo_overrides")
data class CachedAdminOverrideEntity(
    @PrimaryKey val overrideId: String,
    val targetIpoId: String,
    val normalizedKey: String,
    val companyName: String,
    val published: Boolean = true,
    val customIpo: Boolean = false,
    val hidden: Boolean = false,
    val shortCode: String? = null,
    val sector: String? = null,
    val boardType: String? = null,
    val exchange: String? = null,
    val status: String? = null,
    val openDate: String? = null,
    val closeDate: String? = null,
    val allotmentDate: String? = null,
    val listingDate: String? = null,
    val priceLow: Int? = null,
    val priceHigh: Int? = null,
    val faceValue: Int? = null,
    val lotSize: Int? = null,
    val issueSizeCr: Double? = null,
    val freshIssueCr: Double? = null,
    val ofsCr: Double? = null,
    val qibSubX: Double? = null,
    val bNiiSubX: Double? = null,
    val sNiiSubX: Double? = null,
    val retailSubX: Double? = null,
    val employeeSubX: Double? = null,
    val totalSubX: Double? = null,
    val registrarName: String? = null,
    val registrarUrl: String? = null,
    val overview: String? = null,
    // Legacy nullable column retained for Room schema compatibility; never stored or read (admin notes live exclusively in /ipo_admin_notes/{overrideId}).
    val adminNote: String? = null,
    val updatedAtMs: Long = 0L,
    val objectsOfIssueJson: String? = null,
    val valuationJson: String? = null,
    val financialYearsJson: String? = null,
    val listingPrice: Double? = null,
    val logoUrl: String? = null,
    val leadManagersJson: String? = null,
    val strengthsJson: String? = null,
    val risksJson: String? = null,
    val rhpUrl: String? = null,
    val drhpUrl: String? = null,
    val prospectusUrl: String? = null,
    val faqsJson: String? = null,
    val employeeDiscount: String? = null,
    val marketMakerName: String? = null,
    val marketMakerShares: String? = null,
    val anchorBidDate: String? = null,
    val anchorPortionCr: Double? = null,
    val anchorShares: String? = null,
    val anchorLockIn30Date: String? = null,
    val anchorLockIn90Date: String? = null,
    val anchorPdfUrl: String? = null,
    val companyAddress: String? = null,
    val companyEmail: String? = null,
    val companyPhone: String? = null,
    val companyWebsite: String? = null,
    val reviewVerdict: String? = null,
    val registrarEmail: String? = null,
    val registrarPhone: String? = null,
) {
    fun toDocument(): IpoOverrideDocument = IpoOverrideDocument(
        id = overrideId,
        targetIpoId = targetIpoId,
        normalizedKey = normalizedKey,
        companyName = companyName,
        published = published,
        customIpo = customIpo,
        hidden = hidden,
        shortCode = shortCode,
        sector = sector,
        boardType = boardType,
        exchange = exchange,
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
        freshIssueCr = freshIssueCr,
        ofsCr = ofsCr,
        listingPrice = listingPrice,
        qibSubX = qibSubX,
        bNiiSubX = bNiiSubX,
        sNiiSubX = sNiiSubX,
        retailSubX = retailSubX,
        employeeSubX = employeeSubX,
        totalSubX = totalSubX,
        registrarName = registrarName,
        registrarUrl = registrarUrl,
        overview = overview,
        objectsOfIssue = objectsOfIssueJson?.let { raw ->
            runCatching { adminOverrideJson.decodeFromString<List<String>>(raw) }.getOrNull()
        }?.takeIf { it.isNotEmpty() },
        logoUrl = logoUrl?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) },
        leadManagers = leadManagersJson?.let { raw ->
            runCatching { adminOverrideJson.decodeFromString<List<String>>(raw) }.getOrNull()
        }?.takeIf { it.isNotEmpty() },
        strengths = strengthsJson?.let { raw ->
            runCatching { adminOverrideJson.decodeFromString<List<String>>(raw) }.getOrNull()
        }?.takeIf { it.isNotEmpty() },
        risks = risksJson?.let { raw ->
            runCatching { adminOverrideJson.decodeFromString<List<String>>(raw) }.getOrNull()
        }?.takeIf { it.isNotEmpty() },
        rhpUrl = rhpUrl?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) },
        drhpUrl = drhpUrl?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) },
        prospectusUrl = prospectusUrl?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) },
        faqs = faqsJson?.let { raw ->
            runCatching { adminOverrideJson.decodeFromString<List<IpoFaqItem>>(raw) }.getOrNull()
        }?.takeIf { it.isNotEmpty() },
        valuation = valuationJson?.let { raw ->
            runCatching { adminOverrideJson.decodeFromString<ValuationMetrics>(raw) }.getOrNull()
        },
        financialYears = financialYearsJson?.let { raw ->
            runCatching { adminOverrideJson.decodeFromString<List<FinancialYearReport>>(raw) }.getOrNull()
        }?.takeIf { it.isNotEmpty() },
        employeeDiscount = employeeDiscount,
        marketMakerName = marketMakerName,
        marketMakerShares = marketMakerShares,
        anchorBidDate = anchorBidDate,
        anchorPortionCr = anchorPortionCr,
        anchorShares = anchorShares,
        anchorLockIn30Date = anchorLockIn30Date,
        anchorLockIn90Date = anchorLockIn90Date,
        anchorPdfUrl = anchorPdfUrl?.trim()?.takeIf { isSafeHttpsUrl(it) },
        companyAddress = companyAddress,
        companyEmail = companyEmail,
        companyPhone = companyPhone,
        companyWebsite = companyWebsite?.trim()?.takeIf { isSafeHttpsUrl(it) },
        reviewVerdict = reviewVerdict,
        registrarEmail = registrarEmail,
        registrarPhone = registrarPhone,
        adminNote = null,
    )

    companion object {
        fun fromDocument(doc: IpoOverrideDocument): CachedAdminOverrideEntity = CachedAdminOverrideEntity(
            overrideId = doc.id.ifBlank { doc.targetIpoId },
            targetIpoId = doc.targetIpoId.ifBlank { doc.id },
            normalizedKey = doc.normalizedKey,
            companyName = doc.companyName,
            published = doc.published,
            customIpo = doc.customIpo,
            hidden = doc.hidden,
            shortCode = doc.shortCode,
            sector = doc.sector,
            boardType = doc.boardType,
            exchange = doc.exchange,
            status = doc.status,
            openDate = doc.openDate,
            closeDate = doc.closeDate,
            allotmentDate = doc.allotmentDate,
            listingDate = doc.listingDate,
            priceLow = doc.priceLow,
            priceHigh = doc.priceHigh,
            faceValue = doc.faceValue,
            lotSize = doc.lotSize,
            issueSizeCr = doc.issueSizeCr,
            freshIssueCr = doc.freshIssueCr,
            ofsCr = doc.ofsCr,
            qibSubX = doc.qibSubX,
            bNiiSubX = doc.bNiiSubX,
            sNiiSubX = doc.sNiiSubX,
            retailSubX = doc.retailSubX,
            employeeSubX = doc.employeeSubX,
            totalSubX = doc.totalSubX,
            registrarName = doc.registrarName,
            registrarUrl = doc.registrarUrl,
            overview = doc.overview,
            adminNote = null,
            updatedAtMs = doc.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
            objectsOfIssueJson = doc.objectsOfIssue?.takeIf { it.isNotEmpty() }?.let {
                adminOverrideJson.encodeToString(it)
            },
            valuationJson = doc.valuation?.let {
                adminOverrideJson.encodeToString(it)
            },
            financialYearsJson = doc.financialYears?.takeIf { it.isNotEmpty() }?.let {
                adminOverrideJson.encodeToString(it)
            },
            listingPrice = doc.listingPrice,
            logoUrl = doc.logoUrl?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) },
            leadManagersJson = doc.leadManagers?.takeIf { it.isNotEmpty() }?.let {
                adminOverrideJson.encodeToString(it)
            },
            strengthsJson = doc.strengths?.takeIf { it.isNotEmpty() }?.let {
                adminOverrideJson.encodeToString(it)
            },
            risksJson = doc.risks?.takeIf { it.isNotEmpty() }?.let {
                adminOverrideJson.encodeToString(it)
            },
            rhpUrl = doc.rhpUrl?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) },
            drhpUrl = doc.drhpUrl?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) },
            prospectusUrl = doc.prospectusUrl?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) },
            faqsJson = doc.faqs?.takeIf { it.isNotEmpty() }?.let {
                adminOverrideJson.encodeToString(it)
            },
            employeeDiscount = doc.employeeDiscount,
            marketMakerName = doc.marketMakerName,
            marketMakerShares = doc.marketMakerShares,
            anchorBidDate = doc.anchorBidDate,
            anchorPortionCr = doc.anchorPortionCr?.takeIf { it.isFinite() && it >= 0.0 },
            anchorShares = doc.anchorShares,
            anchorLockIn30Date = doc.anchorLockIn30Date,
            anchorLockIn90Date = doc.anchorLockIn90Date,
            anchorPdfUrl = doc.anchorPdfUrl?.trim()?.takeIf { isSafeHttpsUrl(it) },
            companyAddress = doc.companyAddress,
            companyEmail = doc.companyEmail,
            companyPhone = doc.companyPhone,
            companyWebsite = doc.companyWebsite?.trim()?.takeIf { isSafeHttpsUrl(it) },
            reviewVerdict = doc.reviewVerdict,
            registrarEmail = doc.registrarEmail,
            registrarPhone = doc.registrarPhone,
        )
    }
}

object IpoOverrideMerger {
    const val ADMIN_SOURCE_PREFIX = "Admin Verified •"

    fun isAdminManagedEntity(entity: IpoEntity): Boolean =
        entity.dataSourceLabel.startsWith(ADMIN_SOURCE_PREFIX, ignoreCase = true) ||
            entity.updatedAgoLabel.contains("Admin", ignoreCase = true)

    fun sanitizeDocumentId(raw: String): String {
        val cleaned = raw.trim()
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_\\-]"), "-")
            .replace(Regex("-{2,}"), "-")
            .trim('-')
            .take(100)
        return cleaned.ifBlank { "ipo_${System.currentTimeMillis()}" }
    }

    fun normalizeCompanyKey(companyName: String): String {
        return companyName.lowercase(Locale.US)
            .replace(Regex("\\b(limited|ltd|india|industries|technologies|tech|private|pvt|ipo|sme|mainboard)\\b"), "")
            .replace(Regex("[^a-z0-9]"), "")
            .ifBlank { companyName.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "") }
            .take(100)
    }

    /**
     * Merges field-level manual Admin overrides on top of the automatic live/cached catalog.
     * - Hidden overrides suppress matching IPOs from the visible catalog.
     * - Only explicitly edited fields override live values; untouched fields stay live-synced.
     * - Subscription metrics (QIB, bNII, sNii, Retail, Employee, Total) ALWAYS stay in live sync mode.
     * - Custom IPO overrides materialize complete [IpoEntity] records directly into the catalog.
     */
    fun applyOverridesToCatalog(
        baseCatalog: List<IpoEntity>,
        overrides: List<IpoOverrideDocument>,
    ): List<IpoEntity> {
        val activeOverrides = overrides.filter { it.published }
        if (activeOverrides.isEmpty()) return baseCatalog

        val byTargetId = activeOverrides.associateBy { it.targetIpoId.ifBlank { it.id } }
        val byNormKey = activeOverrides
            .filter { it.normalizedKey.isNotBlank() }
            .associateBy { it.normalizedKey }

        val consumedOverrideIds = HashSet<String>()
        val merged = mutableListOf<IpoEntity>()

        for (item in baseCatalog) {
            val itemNormKey = normalizeCompanyKey(item.companyName)
            val matched = byTargetId[item.id] ?: byNormKey[itemNormKey]
            if (matched == null) {
                merged.add(item)
            } else {
                val overrideKey = matched.targetIpoId.ifBlank { matched.id }
                consumedOverrideIds.add(overrideKey)
                if (!matched.hidden) {
                    merged.add(overlayEntity(item, matched))
                }
            }
        }

        // Materialize custom IPOs or overrides whose base IPO is no longer in live feeds
        activeOverrides.forEachIndexed { idx, override ->
            val overrideKey = override.targetIpoId.ifBlank { override.id }
            if (overrideKey !in consumedOverrideIds && !override.hidden) {
                merged.add(0, buildEntityFromOverride(override, sortOrder = -500 + idx))
            }
        }

        return merged
    }

    fun overlayEntity(base: IpoEntity, override: IpoOverrideDocument): IpoEntity {
        val resolvedBoard = override.boardType
            ?.let { raw -> enumValues<BoardType>().firstOrNull { it.name == raw } }
            ?: base.boardType
        val resolvedStatus = override.status
            ?.let { raw -> enumValues<IpoStatus>().firstOrNull { it.name == raw } }
            ?: base.status
        val resolvedLow = override.priceLow ?: base.priceLow
        val resolvedHigh = override.priceHigh?.let { if (it == 0) 0 else maxOf(resolvedLow, it) }
            ?: if (base.priceHigh > 0) maxOf(resolvedLow, base.priceHigh) else base.priceHigh

        val hasManualChanges = override.hasAnyManualChanges(base)
        val resolvedDataSource = if (hasManualChanges) {
            if (override.customIpo) "Admin Verified • Custom" else "Admin Verified • Manual"
        } else {
            base.dataSourceLabel
        }
        val resolvedUpdatedLabel = when {
            !hasManualChanges -> base.updatedAgoLabel
            base.updatedAgoLabel.contains("Admin", ignoreCase = true) -> base.updatedAgoLabel
            base.updatedAgoLabel.isBlank() -> "Admin Updated"
            else -> "${base.updatedAgoLabel} • Admin"
        }

        return base.copy(
            companyName = override.companyName.takeIf { it.isNotBlank() } ?: base.companyName,
            shortCode = override.shortCode?.takeIf { it.isNotBlank() } ?: base.shortCode,
            sector = override.sector?.takeIf { it.isNotBlank() } ?: base.sector,
            boardType = resolvedBoard,
            exchange = override.exchange?.takeIf { it.isNotBlank() } ?: base.exchange,
            status = resolvedStatus,
            openDate = override.openDate?.takeIf { it.isNotBlank() } ?: base.openDate,
            closeDate = override.closeDate?.takeIf { it.isNotBlank() } ?: base.closeDate,
            allotmentDate = override.allotmentDate?.takeIf { it.isNotBlank() } ?: base.allotmentDate,
            listingDate = override.listingDate?.takeIf { it.isNotBlank() } ?: base.listingDate,
            priceLow = resolvedLow,
            priceHigh = resolvedHigh,
            faceValue = override.faceValue ?: base.faceValue,
            lotSize = override.lotSize ?: base.lotSize,
            issueSizeCr = override.issueSizeCr ?: base.issueSizeCr,
            freshIssueCr = override.freshIssueCr ?: base.freshIssueCr,
            ofsCr = override.ofsCr ?: base.ofsCr,
            listingPrice = override.listingPrice ?: base.listingPrice,
            // Subscription metrics ALWAYS remain live-synced from base (even if legacy docs contain subscription values)
            qibSubX = base.qibSubX,
            bNiiSubX = base.bNiiSubX,
            sNiiSubX = base.sNiiSubX,
            retailSubX = base.retailSubX,
            employeeSubX = base.employeeSubX,
            totalSubX = base.totalSubX,
            dailySubscriptions = base.dailySubscriptions,
            liveApplicationCounts = base.liveApplicationCounts,
            subscriptionSourceLabel = base.subscriptionSourceLabel,
            subscriptionUpdatedAtMs = base.subscriptionUpdatedAtMs,
            registrarName = override.registrarName?.takeIf { it.isNotBlank() } ?: base.registrarName,
            registrarUrl = override.registrarUrl?.takeIf { it.isNotBlank() } ?: base.registrarUrl,
            logoUrl = override.logoUrl?.takeIf { isSafeLogoUrl(it) }?.trim() ?: base.logoUrl,
            leadManagers = override.leadManagers?.takeIf { it.isNotEmpty() } ?: base.leadManagers,
            overview = override.overview?.takeIf { it.isNotBlank() } ?: base.overview,
            objectsOfIssue = override.objectsOfIssue?.takeIf { it.isNotEmpty() } ?: base.objectsOfIssue,
            strengths = override.strengths?.takeIf { it.isNotEmpty() } ?: base.strengths,
            risks = override.risks?.takeIf { it.isNotEmpty() } ?: base.risks,
            rhpUrl = override.rhpUrl?.takeIf { it.trim().startsWith("https://", ignoreCase = true) }?.trim() ?: base.rhpUrl,
            drhpUrl = override.drhpUrl?.takeIf { it.trim().startsWith("https://", ignoreCase = true) }?.trim() ?: base.drhpUrl,
            prospectusUrl = override.prospectusUrl?.takeIf { it.trim().startsWith("https://", ignoreCase = true) }?.trim() ?: base.prospectusUrl,
            faqs = override.faqs?.takeIf { it.isNotEmpty() } ?: base.faqs,
            valuation = override.valuation ?: base.valuation,
            financialYears = override.financialYears?.takeIf { it.isNotEmpty() } ?: base.financialYears,
            employeeDiscount = override.employeeDiscount?.takeIf { it.isNotBlank() }?.trim() ?: base.employeeDiscount,
            marketMakerName = override.marketMakerName?.takeIf { it.isNotBlank() }?.trim() ?: base.marketMakerName,
            marketMakerShares = override.marketMakerShares?.takeIf { it.isNotBlank() }?.trim() ?: base.marketMakerShares,
            anchorBidDate = override.anchorBidDate?.takeIf { it.isNotBlank() }?.trim() ?: base.anchorBidDate,
            anchorPortionCr = override.anchorPortionCr?.takeIf { it.isFinite() && it > 0.0 } ?: base.anchorPortionCr,
            anchorShares = override.anchorShares?.takeIf { it.isNotBlank() }?.trim() ?: base.anchorShares,
            anchorLockIn30Date = override.anchorLockIn30Date?.takeIf { it.isNotBlank() }?.trim() ?: base.anchorLockIn30Date,
            anchorLockIn90Date = override.anchorLockIn90Date?.takeIf { it.isNotBlank() }?.trim() ?: base.anchorLockIn90Date,
            anchorPdfUrl = override.anchorPdfUrl?.takeIf { isSafeHttpsUrl(it) }?.trim() ?: base.anchorPdfUrl,
            companyAddress = override.companyAddress?.takeIf { it.isNotBlank() }?.trim() ?: base.companyAddress,
            companyEmail = override.companyEmail?.takeIf { it.isNotBlank() }?.trim() ?: base.companyEmail,
            companyPhone = override.companyPhone?.takeIf { it.isNotBlank() }?.trim() ?: base.companyPhone,
            companyWebsite = override.companyWebsite?.takeIf { isSafeHttpsUrl(it) }?.trim() ?: base.companyWebsite,
            reviewVerdict = override.reviewVerdict?.takeIf { it.isNotBlank() }?.trim() ?: base.reviewVerdict,
            registrarEmail = override.registrarEmail?.takeIf { it.isNotBlank() }?.trim() ?: base.registrarEmail,
            registrarPhone = override.registrarPhone?.takeIf { it.isNotBlank() }?.trim() ?: base.registrarPhone,
            updatedAgoLabel = resolvedUpdatedLabel,
            dataSourceLabel = resolvedDataSource,
        )
    }

    fun buildEntityFromOverride(
        override: IpoOverrideDocument,
        sortOrder: Int = -100,
    ): IpoEntity {
        val resolvedBoard = override.boardType
            ?.let { raw -> enumValues<BoardType>().firstOrNull { it.name == raw } }
            ?: BoardType.MAINBOARD
        val resolvedStatus = override.status
            ?.let { raw -> enumValues<IpoStatus>().firstOrNull { it.name == raw } }
            ?: IpoStatus.UPCOMING
        val resolvedLow = override.priceLow ?: 0
        val resolvedHigh = override.priceHigh?.let { if (it == 0) 0 else maxOf(resolvedLow, it) } ?: resolvedLow
        val code = override.shortCode?.takeIf { it.isNotBlank() }
            ?: override.companyName.split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.take(3).uppercase(Locale.US) }
                .ifBlank { "IPO" }

        return IpoEntity(
            id = override.targetIpoId.ifBlank { override.id },
            companyName = override.companyName,
            shortCode = code,
            sector = override.sector?.takeIf { it.isNotBlank() }
                ?: if (resolvedBoard == BoardType.SME) "SME Growth" else "Mainboard Equity",
            boardType = resolvedBoard,
            exchange = override.exchange?.takeIf { it.isNotBlank() }
                ?: if (resolvedBoard == BoardType.SME) "NSE SME" else "NSE, BSE",
            status = resolvedStatus,
            openDate = override.openDate?.takeIf { it.isNotBlank() } ?: "TBA",
            closeDate = override.closeDate?.takeIf { it.isNotBlank() } ?: "TBA",
            allotmentDate = override.allotmentDate?.takeIf { it.isNotBlank() } ?: "TBA",
            listingDate = override.listingDate?.takeIf { it.isNotBlank() } ?: "TBA",
            priceLow = resolvedLow,
            priceHigh = resolvedHigh,
            faceValue = override.faceValue ?: 10,
            lotSize = override.lotSize ?: 0,
            issueSizeCr = override.issueSizeCr ?: 0.0,
            freshIssueCr = override.freshIssueCr ?: (override.issueSizeCr ?: 0.0),
            ofsCr = override.ofsCr ?: 0.0,
            listingPrice = override.listingPrice ?: 0.0,
            // Custom IPOs start with 0.0 subscription and receive live exchange updates automatically when matched
            qibSubX = 0.0,
            bNiiSubX = 0.0,
            sNiiSubX = 0.0,
            retailSubX = 0.0,
            employeeSubX = 0.0,
            totalSubX = 0.0,
            registrarName = override.registrarName?.takeIf { it.isNotBlank() } ?: "Link Intime India Pvt Ltd",
            registrarUrl = override.registrarUrl?.takeIf { it.isNotBlank() }
                ?: "https://in.mpms.mufg.com/Initial_Offer/public-issues.html",
            logoUrl = override.logoUrl?.takeIf { isSafeLogoUrl(it) }?.trim().orEmpty(),
            leadManagers = override.leadManagers?.takeIf { it.isNotEmpty() } ?: emptyList(),
            overview = override.overview?.takeIf { it.isNotBlank() }.orEmpty(),
            objectsOfIssue = override.objectsOfIssue?.takeIf { it.isNotEmpty() } ?: emptyList(),
            strengths = override.strengths?.takeIf { it.isNotEmpty() } ?: emptyList(),
            risks = override.risks?.takeIf { it.isNotEmpty() } ?: emptyList(),
            rhpUrl = override.rhpUrl?.takeIf { it.trim().startsWith("https://", ignoreCase = true) }?.trim().orEmpty(),
            drhpUrl = override.drhpUrl?.takeIf { it.trim().startsWith("https://", ignoreCase = true) }?.trim().orEmpty(),
            prospectusUrl = override.prospectusUrl?.takeIf { it.trim().startsWith("https://", ignoreCase = true) }?.trim().orEmpty(),
            faqs = override.faqs?.takeIf { it.isNotEmpty() } ?: emptyList(),
            financialYears = override.financialYears?.takeIf { it.isNotEmpty() } ?: emptyList(),
            dailySubscriptions = emptyList(),
            valuation = override.valuation ?: ValuationMetrics(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
            employeeDiscount = override.employeeDiscount?.takeIf { it.isNotBlank() }?.trim().orEmpty(),
            marketMakerName = override.marketMakerName?.takeIf { it.isNotBlank() }?.trim().orEmpty(),
            marketMakerShares = override.marketMakerShares?.takeIf { it.isNotBlank() }?.trim().orEmpty(),
            anchorBidDate = override.anchorBidDate?.takeIf { it.isNotBlank() }?.trim().orEmpty(),
            anchorPortionCr = override.anchorPortionCr?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
            anchorShares = override.anchorShares?.takeIf { it.isNotBlank() }?.trim().orEmpty(),
            anchorLockIn30Date = override.anchorLockIn30Date?.takeIf { it.isNotBlank() }?.trim().orEmpty(),
            anchorLockIn90Date = override.anchorLockIn90Date?.takeIf { it.isNotBlank() }?.trim().orEmpty(),
            anchorPdfUrl = override.anchorPdfUrl?.takeIf { isSafeHttpsUrl(it) }?.trim().orEmpty(),
            companyAddress = override.companyAddress?.takeIf { it.isNotBlank() }?.trim().orEmpty(),
            companyEmail = override.companyEmail?.takeIf { it.isNotBlank() }?.trim().orEmpty(),
            companyPhone = override.companyPhone?.takeIf { it.isNotBlank() }?.trim().orEmpty(),
            companyWebsite = override.companyWebsite?.takeIf { isSafeHttpsUrl(it) }?.trim().orEmpty(),
            reviewVerdict = override.reviewVerdict?.takeIf { it.isNotBlank() }?.trim().orEmpty(),
            registrarEmail = override.registrarEmail?.takeIf { it.isNotBlank() }?.trim().orEmpty(),
            registrarPhone = override.registrarPhone?.takeIf { it.isNotBlank() }?.trim().orEmpty(),
            isWatchlisted = false,
            userLots = 1,
            updatedAgoLabel = "Admin Updated",
            dataSourceLabel = if (override.customIpo) "Admin Verified • Custom" else "Admin Verified • Manual",
            sortOrder = sortOrder,
        )
    }
}
