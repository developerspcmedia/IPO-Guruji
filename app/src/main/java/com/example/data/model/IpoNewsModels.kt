package com.example.data.model

enum class NewsCategory(val label: String) {
    ALL("All News"),
    USA_IPOS("USA IPOs"),
    UPCOMING("Upcoming IPOs"),
    SEBI_FILINGS("DRHP & SEBI"),
    LISTING_ALLOTMENT("Listing & Allotment"),
    SME_BUZZ("SME Buzz"),
}

data class IpoNewsArticle(
    val id: String,
    val title: String,
    val summary: String,
    val fullBody: List<String>,
    val category: NewsCategory,
    val source: String,
    val publishedAgo: String,
    val readTimeMinutes: Int,
    val linkedIpoId: String? = null,
    val linkedIpoName: String? = null,
    val linkedShortCode: String = "IPO",
    val linkedBoardType: BoardType = BoardType.MAINBOARD,
    val logoUrl: String = "",
    val imageUrl: String = "",
    val articleUrl: String = "",
    val isFeatured: Boolean = false,
    val publishedAtEpochMs: Long = 0L,
    val sourceLogoUrl: String = "",
)

val IpoNewsArticle.isOfficialIpoGuruji: Boolean
    get() = source.equals("IPO Guruji", ignoreCase = true) ||
        articleUrl.contains("ipoguruji.org", ignoreCase = true) ||
        id.startsWith("wp-")

object NewsSourceLogoResolver {
    private val KNOWN_PUBLISHER_DOMAINS: List<Pair<String, String>> = listOf(
        "economic times" to "economictimes.indiatimes.com",
        "et ipo" to "economictimes.indiatimes.com",
        "et markets" to "economictimes.indiatimes.com",
        "livemint" to "livemint.com",
        "mint" to "livemint.com",
        "moneycontrol" to "moneycontrol.com",
        "business standard" to "business-standard.com",
        "financial express" to "financialexpress.com",
        "chittorgarh" to "chittorgarh.com",
        "ndtv profit" to "ndtvprofit.com",
        "ndtv" to "ndtv.com",
        "zee business" to "zeebiz.com",
        "business today" to "businesstoday.in",
        "businessline" to "thehindubusinessline.com",
        "the hindu" to "thehindu.com",
        "times of india" to "timesofindia.indiatimes.com",
        "hindustan times" to "hindustantimes.com",
        "cnbc tv18" to "cnbctv18.com",
        "cnbctv18" to "cnbctv18.com",
        "cnbc" to "cnbc.com",
        "reuters" to "reuters.com",
        "marketwatch" to "marketwatch.com",
        "nasdaq" to "nasdaq.com",
        "globenewswire" to "globenewswire.com",
        "bloomberg" to "bloomberg.com",
        "barron" to "barrons.com",
        "yahoo finance" to "finance.yahoo.com",
        "seeking alpha" to "seekingalpha.com",
        "wall street journal" to "wsj.com",
        "wsj" to "wsj.com",
        "financial times" to "ft.com",
        "techcrunch" to "techcrunch.com",
        "inc42" to "inc42.com",
        "yourstory" to "yourstory.com",
        "entrackr" to "entrackr.com",
        "investing.com" to "investing.com",
        "benzinga" to "benzinga.com",
        "business wire" to "businesswire.com",
        "pr newswire" to "prnewswire.com",
        "renaissance capital" to "renaissancecapital.com",
        "forbes" to "forbes.com",
        "fortune" to "fortune.com",
        "sec edgar" to "sec.gov",
        "sebi" to "sebi.gov.in",
        "nse" to "nseindia.com",
        "bse" to "bseindia.com",
        "google news" to "news.google.com",
    )

    fun resolveSourceDomain(
        source: String,
        sourceUrl: String = "",
        articleUrl: String = "",
    ): String {
        extractUsableDomain(sourceUrl)?.let { return it }

        val lowerSource = source.trim().lowercase()
        if (lowerSource.isNotBlank()) {
            KNOWN_PUBLISHER_DOMAINS.firstOrNull { (needle, _) ->
                lowerSource.contains(needle)
            }?.let { return it.second }
        }

        extractUsableDomain(articleUrl)?.let { return it }

        return ""
    }

    fun resolveSourceLogoUrl(
        source: String,
        sourceUrl: String = "",
        articleUrl: String = "",
    ): String {
        val domain = resolveSourceDomain(
            source = source,
            sourceUrl = sourceUrl,
            articleUrl = articleUrl,
        )
        if (domain.isBlank()) return ""
        return "https://www.google.com/s2/favicons?domain=$domain&sz=128"
    }

    private fun extractUsableDomain(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return null
        val host = runCatching {
            java.net.URI(trimmed).host?.lowercase()?.trim().orEmpty()
        }.getOrDefault("")
            .removePrefix("www.")
            .removePrefix("m.")
            .removePrefix("amp.")
        if (host.isBlank() || !host.contains('.')) return null
        if (host == "news.google.com" || host == "google.com") return null
        return host
    }
}

object IpoNewsOrdering {
    private val RELATIVE_AGE_REGEX = Regex(
        """^\s*(\d+)\s*(s|sec|secs|second|seconds|m|min|mins|minute|minutes|h|hr|hrs|hour|hours|d|day|days|w|wk|wks|week|weeks|mo|month|months)\b""",
        RegexOption.IGNORE_CASE,
    )

    private const val UNKNOWN_AGE_MINUTES = 365L * 24L * 60L * 10L

    fun parseRelativeAgeMinutes(publishedAgo: String): Long {
        val normalized = publishedAgo.trim().lowercase()
        if (normalized.isBlank()) return UNKNOWN_AGE_MINUTES
        if (normalized == "just now" || normalized == "now" || normalized == "live") return 0L
        if (normalized == "today") return 12L * 60L
        if (normalized == "yesterday") return 24L * 60L

        val match = RELATIVE_AGE_REGEX.find(normalized) ?: return UNKNOWN_AGE_MINUTES
        val value = match.groupValues[1].toLongOrNull() ?: return UNKNOWN_AGE_MINUTES
        val unit = match.groupValues[2].lowercase()
        return when {
            unit.startsWith("s") -> 0L
            unit == "mo" || unit.startsWith("month") -> value * 30L * 24L * 60L
            unit.startsWith("m") -> value
            unit.startsWith("h") -> value * 60L
            unit.startsWith("d") -> value * 24L * 60L
            unit.startsWith("w") -> value * 7L * 24L * 60L
            else -> UNKNOWN_AGE_MINUTES
        }
    }

    fun effectiveEpochMs(
        article: IpoNewsArticle,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): Long {
        if (article.publishedAtEpochMs > 0L) {
            return article.publishedAtEpochMs
        }
        val ageMinutes = parseRelativeAgeMinutes(article.publishedAgo)
        if (ageMinutes >= UNKNOWN_AGE_MINUTES) return 0L
        return (nowEpochMs - ageMinutes * 60_000L).coerceAtLeast(1L)
    }

    fun sortNewestFirst(
        articles: List<IpoNewsArticle>,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): List<IpoNewsArticle> {
        if (articles.size <= 1) return articles
        return articles.sortedByDescending { effectiveEpochMs(it, nowEpochMs) }
    }

    fun sortOfficialFirst(
        articles: List<IpoNewsArticle>,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): List<IpoNewsArticle> {
        if (articles.size <= 1) return articles
        return articles.sortedWith(
            compareByDescending<IpoNewsArticle> { it.isOfficialIpoGuruji }
                .thenByDescending { it.isOfficialIpoGuruji && it.isFeatured }
                .thenByDescending { effectiveEpochMs(it, nowEpochMs) },
        )
    }

    /**
     * Interleaves official IPO Guruji articles with external news feed articles using a natural
     * editorial cadence (2 official -> 1 external -> 3 official -> 2 external, repeating) so the
     * All News feed leads with original analysis while keeping fresh market headlines visible early.
     */
    fun interleaveOfficialAndExternal(
        articles: List<IpoNewsArticle>,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): List<IpoNewsArticle> {
        if (articles.size <= 1) return articles
        val (officialRaw, externalRaw) = articles.partition { it.isOfficialIpoGuruji }
        if (officialRaw.isEmpty()) return sortNewestFirst(externalRaw, nowEpochMs)
        if (externalRaw.isEmpty()) {
            return officialRaw.sortedWith(
                compareByDescending<IpoNewsArticle> { it.isFeatured }
                    .thenByDescending { effectiveEpochMs(it, nowEpochMs) },
            )
        }

        val officialQueue = ArrayDeque(
            officialRaw.sortedWith(
                compareByDescending<IpoNewsArticle> { it.isFeatured }
                    .thenByDescending { effectiveEpochMs(it, nowEpochMs) },
            ),
        )
        val externalQueue = ArrayDeque(sortNewestFirst(externalRaw, nowEpochMs))

        val pattern = listOf(2 to 1, 3 to 2)
        val result = ArrayList<IpoNewsArticle>(articles.size)
        var step = 0
        while (officialQueue.isNotEmpty() || externalQueue.isNotEmpty()) {
            val (officialCount, externalCount) = pattern[step % pattern.size]
            repeat(officialCount) {
                if (officialQueue.isNotEmpty()) result.add(officialQueue.removeFirst())
            }
            repeat(externalCount) {
                if (externalQueue.isNotEmpty()) result.add(externalQueue.removeFirst())
            }
            step++
        }
        return result
    }
}

object IpoNewsCatalog {
    fun getLatestNews(): List<IpoNewsArticle> = IpoNewsOrdering.sortNewestFirst(
        listOf(
        IpoNewsArticle(
            id = "news-phonepe-drhp",
            title = "PhonePe Sets ₹910–₹955 Price Band Ahead of Mega ₹12,500 Cr Mainboard IPO",
            summary = "India's top UPI platform opens Nov 24 with a ₹5,500 Cr fresh issue and a minimum retail lot of 15 shares.",
            fullBody = listOf(
                "PhonePe Ltd has finalized its price band at ₹910 to ₹955 per equity share ahead of its Mainboard IPO opening on November 24, 2026. Retail investors can bid for a minimum lot of 15 shares requiring ₹14,325 at the upper band.",
                "The ₹12,500 Cr offering comprises a ₹5,500 Cr fresh issue and a ₹7,000 Cr Offer for Sale. Proceeds from the fresh issue will expand merchant lending, insurance distribution, and UPI cloud switch resilience.",
                "According to the Red Herring Prospectus, the fintech reported ₹895 Cr PAT in FY26 alongside expanding merchant services revenue.",
            ),
            category = NewsCategory.UPCOMING,
            source = "Economic Times IPO",
            publishedAgo = "1h ago",
            readTimeMinutes = 2,
            linkedIpoId = "phonepe-india",
            linkedIpoName = "PhonePe Ltd",
            linkedShortCode = "PHONEPE",
            linkedBoardType = BoardType.MAINBOARD,
            logoUrl = "https://commons.wikimedia.org/wiki/Special:FilePath/PhonePe_Logo.svg",
            imageUrl = "https://commons.wikimedia.org/wiki/Special:FilePath/National_Stock_Exchange.jpg?width=900",
            articleUrl = "https://economictimes.indiatimes.com/markets/ipos/fpos",
            isFeatured = true,
        ),
        IpoNewsArticle(
            id = "news-watrana-rentals-sme",
            title = "Watrana Rentals SME IPO Opens for ₹120.10 Cr Issue at ₹232–₹245 Band",
            summary = "NSE Emerge fleet & equipment rental player draws strong NII demand ahead of its Nov 23 bidding close.",
            fullBody = listOf(
                "Watrana Rentals Ltd is tapping the NSE Emerge SME platform with a ₹120.10 Cr IPO priced between ₹232 and ₹245 per equity share (lot size 600 shares).",
                "Fresh issue proceeds of ₹74 Cr will expand electric scissor lifts and modular crane fleets, alongside ₹19.5 Cr toward term debt reduction.",
                "The company reported 34.2% EBITDA margins and 86% fleet utilization across 180+ active infrastructure sites in its offer document.",
            ),
            category = NewsCategory.SME_BUZZ,
            source = "Chittorgarh SME",
            publishedAgo = "2h ago",
            readTimeMinutes = 2,
            linkedIpoId = "watrana-rentals-sme",
            linkedIpoName = "Watrana Rentals Ltd",
            linkedShortCode = "WATRANA",
            linkedBoardType = BoardType.SME,
            logoUrl = "https://www.google.com/s2/favicons?domain=watranarentals.com&sz=128",
            imageUrl = "https://commons.wikimedia.org/wiki/Special:FilePath/Warehouse.jpg?width=900",
            articleUrl = "https://www.chittorgarh.com/ipo/ipo_list.asp",
        ),
        IpoNewsArticle(
            id = "news-tata-capital-rbi",
            title = "Tata Capital Files RHP for ₹15,200 Cr Issue Opening Nov 28 at ₹540–₹568",
            summary = "AAA-rated Tata Group NBFC prepares anchor allocation to meet RBI's upper-layer listing mandate.",
            fullBody = listOf(
                "Tata Capital Ltd will open its ₹15,200 Cr public issue on November 28, 2026, comprising ₹8,200 Cr in fresh equity to bolster Tier-I capital and a ₹7,000 Cr OFS.",
                "Management highlighted consistent 24% AUM compounding with Gross NPA contained below 1.6% across retail housing, MSME, and clean-tech lending verticals.",
                "Retail bids start at 26 shares per lot, with allotment scheduled for December 3 and NSE/BSE listing on December 5.",
            ),
            category = NewsCategory.UPCOMING,
            source = "LiveMint Markets",
            publishedAgo = "2h ago",
            readTimeMinutes = 3,
            linkedIpoId = "tata-capital",
            linkedIpoName = "Tata Capital Ltd",
            linkedShortCode = "TATACAP",
            linkedBoardType = BoardType.MAINBOARD,
            logoUrl = "https://commons.wikimedia.org/wiki/Special:FilePath/Tata_logo.svg",
            imageUrl = "https://commons.wikimedia.org/wiki/Special:FilePath/BSE_-_Bombay_Stock_Exchange_Building.jpg?width=900",
            articleUrl = "https://www.livemint.com/market/ipo",
        ),
        IpoNewsArticle(
            id = "news-mahanadi-coalfields-day1",
            title = "Mahanadi Coalfields Subscribed 13.84x on Day 1 as QIBs Bid 18.90x",
            summary = "Coal India's Miniratna subsidiary sees strong institutional bidding at 12.1x P/E on Day 1.",
            fullBody = listOf(
                "Mahanadi Coalfields Ltd's ₹8,981 Cr Mainboard disinvestment issue received strong Day 1 institutional bids, lifting overall subscription to 13.84x.",
                "Qualified Institutional Buyers (QIBs) subscribed 18.90x their quota, drawn by a debt-free balance sheet and 35.9% return on net worth.",
                "The price band is set at ₹129–₹136 per equity share with a minimum retail lot of 110 shares.",
            ),
            category = NewsCategory.LISTING_ALLOTMENT,
            source = "Moneycontrol IPO",
            publishedAgo = "3h ago",
            readTimeMinutes = 2,
            linkedIpoId = "mahanadi-coalfields",
            linkedIpoName = "Mahanadi Coalfields Ltd",
            linkedShortCode = "MCL",
            linkedBoardType = BoardType.MAINBOARD,
            logoUrl = "https://www.google.com/s2/favicons?domain=mahanadicoal.in&sz=128",
            imageUrl = "https://commons.wikimedia.org/wiki/Special:FilePath/Coal_mine_in_Dhanbad,_India.jpg?width=900",
            articleUrl = "https://www.moneycontrol.com/ipo/",
        ),
        IpoNewsArticle(
            id = "news-vedant-poly-fabs-sme",
            title = "Vedant Poly Fabs SME IPO Opens Nov 21 at Attractive 15.1x P/E",
            summary = "The 100% fresh issue of ₹44.2 Cr aims to fund a 6-color flexo & FIBC bulk packaging unit in Surat.",
            fullBody = listOf(
                "Vedant Poly Fabs Ltd is set to tap the NSE Emerge SME platform on November 21 with a ₹92–₹98 price band and a lot size of 1,200 shares.",
                "100% of the ₹44.2 Cr proceeds will go directly into capacity expansion and polypropylene inventory for export FIBC bulk bags.",
                "At 15.12x FY26 earnings and 30.1% RoNW, analysts note a valuation discount compared to listed industrial packaging peers.",
            ),
            category = NewsCategory.SME_BUZZ,
            source = "SME Watch",
            publishedAgo = "4h ago",
            readTimeMinutes = 2,
            linkedIpoId = "vedant-poly-fabs-sme",
            linkedIpoName = "Vedant Poly Fabs Ltd",
            linkedShortCode = "VEDANTPOLY",
            linkedBoardType = BoardType.SME,
            logoUrl = "https://www.google.com/s2/favicons?domain=vedantpolyfab.com&sz=128",
            imageUrl = "https://commons.wikimedia.org/wiki/Special:FilePath/Bombay-Stock-Exchange.jpg?width=900",
            articleUrl = "https://www.nseindia.com/market-data/all-upcoming-issues-ipo",
        ),
        IpoNewsArticle(
            id = "news-zepto-rhp-filing",
            title = "Zepto Files RHP for ₹6,400 Cr Public Issue: 1,050+ Dark Stores & ₹14,280 Cr Revenue",
            summary = "Quick-commerce leader turns adjusted EBITDA positive in FY26 ahead of its Nov 27 Mainboard IPO opening.",
            fullBody = listOf(
                "Kiranakart Technologies (Zepto) has filed its Red Herring Prospectus for a ₹6,400 Cr Mainboard IPO opening November 27 at ₹370–₹390 per share.",
                "Revenue jumped more than 3x from FY24 to ₹14,280 Cr in FY26 as higher-margin electronics, beauty, and private-label categories lifted average order values.",
                "Bidding opens November 27 with a 38-share retail lot and scheduled NSE/BSE listing on December 4.",
            ),
            category = NewsCategory.SEBI_FILINGS,
            source = "SEBI DRHP Tracker",
            publishedAgo = "6h ago",
            readTimeMinutes = 3,
            linkedIpoId = "zepto-kiranakart",
            linkedIpoName = "Zepto (Kiranakart Tech)",
            linkedShortCode = "ZEPTO",
            linkedBoardType = BoardType.MAINBOARD,
            logoUrl = "https://commons.wikimedia.org/wiki/Special:FilePath/Zepto_Logo.svg",
            imageUrl = "https://commons.wikimedia.org/wiki/Special:FilePath/Warehouse_interior_showcasing_organized_shelving_and_packages.jpg?width=900",
            articleUrl = "https://www.sebi.gov.in/sebiweb/home/HomeAction.do?doListing=yes&sid=3&ssid=15&smid=10",
        ),
        IpoNewsArticle(
            id = "news-razorpay-sebi-nod",
            title = "SEBI Clears Razorpay Software ₹4,600 Cr IPO; RazorpayX SaaS Fuels Profit Surge",
            summary = "B2B payments platform prepares Nov 25 launch at ₹685–₹720 after reporting ₹415 Cr FY26 net profit.",
            fullBody = listOf(
                "Market regulator SEBI has issued final observations clearing Razorpay Software Ltd's ₹4,600 Cr Mainboard IPO following its cross-border PA license win.",
                "Razorpay plans to invest ₹1,150 Cr from fresh issue proceeds into RazorpayX corporate neobanking and international settlement rails.",
                "The issue consists of a ₹2,400 Cr fresh equity raise and a ₹2,200 Cr Offer for Sale with a minimum lot of 20 shares.",
            ),
            category = NewsCategory.SEBI_FILINGS,
            source = "Business Standard",
            publishedAgo = "8h ago",
            readTimeMinutes = 2,
            linkedIpoId = "razorpay-software",
            linkedIpoName = "Razorpay Software Ltd",
            linkedShortCode = "RAZORPAY",
            linkedBoardType = BoardType.MAINBOARD,
            logoUrl = "https://commons.wikimedia.org/wiki/Special:FilePath/Razorpay_logo.svg",
            imageUrl = "https://commons.wikimedia.org/wiki/Special:FilePath/Data_Center.jpg?width=900",
            articleUrl = "https://www.business-standard.com/markets/ipo",
        ),
        IpoNewsArticle(
            id = "news-ntpc-green-listing",
            title = "NTPC Green Energy Set for Tomorrow's Debut After ₹10,000 Cr Mega Issue",
            summary = "Allotment finalized via KFinTech ahead of NSE and BSE listing at an issue price of ₹108 per share.",
            fullBody = listOf(
                "NTPC Green Energy Ltd will debut on NSE and BSE tomorrow, November 18, following its ₹10,000 Cr 100% fresh issue IPO.",
                "Retail investors subscribed 3.44x and QIBs bid 3.32x as long-term ESG funds accumulated exposure to NTPC's 16 GW renewable pipeline.",
                "Allotment status is live on KFin Technologies ahead of the official exchange listing at 10:00 AM IST.",
            ),
            category = NewsCategory.LISTING_ALLOTMENT,
            source = "NSE Listing Radar",
            publishedAgo = "14h ago",
            readTimeMinutes = 2,
            linkedIpoId = "ntpc-green-energy",
            linkedIpoName = "NTPC Green Energy Ltd",
            linkedShortCode = "NTPCGREEN",
            linkedBoardType = BoardType.MAINBOARD,
            logoUrl = "https://commons.wikimedia.org/wiki/Special:FilePath/National_Thermal_Power_logo.svg",
            imageUrl = "https://commons.wikimedia.org/wiki/Special:FilePath/Solar_Power_Plant_Maharashtra_I_in_state_of_Maharashtra,_India,_67.2-MWp_DC.jpg?width=900",
            articleUrl = "https://www.bseindia.com/markets/PublicIssues/IPOIssues_new.aspx",
        ),
        IpoNewsArticle(
            id = "news-us-nasdaq-nyse-pipeline",
            title = "Wall Street IPO Calendar Builds Momentum as Tech & Fintech Issuers File SEC S-1s",
            summary = "NASDAQ and NYSE primary markets see renewed institutional roadshows with multi-hundred-million-dollar US offerings lining up.",
            fullBody = listOf(
                "US equity capital markets are seeing a busy wave of Form S-1 and F-1 registration statements on SEC EDGAR as late-stage software, AI infrastructure, and fintech issuers prepare roadshows.",
                "Underwriters on NASDAQ and NYSE are prioritizing profitable growth issuers with clear unit economics and transparent pricing ranges.",
                "Track live upcoming, priced, and newly filed US offerings directly in the USA tab and inspect full SEC S-1 filings in one tap.",
            ),
            category = NewsCategory.USA_IPOS,
            source = "Nasdaq & SEC Desk",
            publishedAgo = "2h ago",
            readTimeMinutes = 2,
            linkedIpoId = null,
            linkedIpoName = "USA IPO Pipeline",
            linkedShortCode = "USA",
            linkedBoardType = BoardType.MAINBOARD,
            logoUrl = "https://www.google.com/s2/favicons?domain=nasdaq.com&sz=128",
            imageUrl = "https://commons.wikimedia.org/wiki/Special:FilePath/New_York_Stock_Exchange_1.jpg?width=900",
            articleUrl = "https://www.nasdaq.com/market-activity/ipos",
        ),
        IpoNewsArticle(
            id = "news-us-sec-s1-filings-brief",
            title = "SEC EDGAR Form S-1 & F-1 Tracker: How US IPO Pricing Ranges and Lockups Work",
            summary = "Key checkpoints for retail and global investors monitoring US IPO roadshows, book-building ranges, and final pricing dates.",
            fullBody = listOf(
                "Unlike Indian IPOs with fixed retail quotas and UPI mandates, US IPOs on NASDAQ and NYSE use institutional book-building led by investment banking syndicates.",
                "Issuers file an initial Form S-1 (or Form F-1 for foreign private issuers) with the SEC, followed by amended S-1/A filings that introduce the proposed USD price range and share count.",
                "Enable USA IPO News Alerts in the News tab to receive instant device notifications whenever breaking US IPO headlines arrive.",
            ),
            category = NewsCategory.USA_IPOS,
            source = "SEC EDGAR Watch",
            publishedAgo = "5h ago",
            readTimeMinutes = 2,
            linkedIpoId = null,
            linkedIpoName = "SEC EDGAR S-1",
            linkedShortCode = "SEC",
            linkedBoardType = BoardType.MAINBOARD,
            logoUrl = "https://www.google.com/s2/favicons?domain=sec.gov&sz=128",
            imageUrl = "https://commons.wikimedia.org/wiki/Special:FilePath/NASDAQ_MarketSite.jpg?width=900",
            articleUrl = "https://www.sec.gov/edgar/search/#/forms=S-1,F-1",
        ),
        ),
    )
}
