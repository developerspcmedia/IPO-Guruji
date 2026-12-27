package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.text.Html
import android.util.Base64
import android.util.Xml
import com.example.data.local.IpoSeedData
import com.example.data.model.BoardType
import com.example.data.model.IpoDateUtils
import com.example.data.model.IpoEntity
import com.example.data.model.IpoNewsArticle
import com.example.data.model.IpoNewsCatalog
import com.example.data.model.IpoNewsOrdering
import com.example.data.model.NewsCategory
import com.example.data.model.NewsSourceLogoResolver
import com.example.data.model.isOfficialIpoGuruji
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class NewsRefreshResult(
    val articles: List<IpoNewsArticle>,
    val liveSourceCount: Int,
    val activeSourceNames: List<String>,
    val syncedAtLabel: String,
    val fromCache: Boolean = false,
)

class IpoNewsRepository(
    private val enableNetworkFetch: Boolean = true,
    context: Context? = null,
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val officialNewsUrl: String = OFFICIAL_NEWS_ENDPOINT,
    private val cacheTtlMs: Long = DEFAULT_CACHE_TTL_MS,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private val prefs: SharedPreferences? = context?.applicationContext
        ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val refreshMutex = Mutex()

    @Volatile private var cachedOfficialArticles: List<IpoNewsArticle> = emptyList()
    @Volatile private var cachedOfficialAtMs: Long = 0L
    @Volatile private var cachedMergedArticles: List<IpoNewsArticle> = emptyList()
    @Volatile private var cachedMergedSources: List<String> = emptyList()
    @Volatile private var cachedMergedAtMs: Long = 0L
    @Volatile private var hydratedFromDisk: Boolean = false

    private val feedSources = listOf(
        FeedSource(
            name = "Google News India IPO",
            url = "https://news.google.com/rss/search?q=India+IPO+OR+DRHP+OR+SME+IPO+SEBI&hl=en-IN&gl=IN&ceid=IN:en",
            requireIpoKeyword = false,
            isUsFeed = false,
        ),
        FeedSource(
            name = "Economic Times IPO",
            url = "https://economictimes.indiatimes.com/markets/ipos/fpos/rssfeeds/14655708.cms",
            requireIpoKeyword = false,
            isUsFeed = false,
        ),
        FeedSource(
            name = "LiveMint Markets",
            url = "https://www.livemint.com/rss/markets",
            requireIpoKeyword = true,
            isUsFeed = false,
        ),
        FeedSource(
            name = "Google News USA IPOs",
            url = "https://news.google.com/rss/search?q=(NASDAQ+OR+NYSE+OR+%22Wall+Street%22)+IPO+upcoming+OR+priced+OR+%22S-1%22&hl=en-US&gl=US&ceid=US:en",
            requireIpoKeyword = true,
            isUsFeed = true,
        ),
        FeedSource(
            name = "US Markets IPO Desk",
            url = "https://news.google.com/rss/search?q=US+IPO+filing+S-1+OR+F-1+site:reuters.com+OR+site:cnbc.com+OR+site:marketwatch.com+OR+site:nasdaq.com+OR+site:barrons.com&hl=en-US&gl=US&ceid=US:en",
            requireIpoKeyword = true,
            isUsFeed = true,
        ),
        FeedSource(
            name = "GlobeNewswire US IPOs",
            url = "https://www.globenewswire.com/RssFeed/subjectcode/20-Initial%20Public%20Offerings/feedTitle/GlobeNewswire%20-%20Initial%20Public%20Offerings",
            requireIpoKeyword = true,
            isUsFeed = true,
        ),
        FeedSource(
            name = "Business Standard Markets",
            url = "https://www.business-standard.com/rss/markets-106.rss",
            requireIpoKeyword = true,
            isUsFeed = false,
        ),
        FeedSource(
            name = "Financial Express Markets",
            url = "https://www.financialexpress.com/market/feed/",
            requireIpoKeyword = true,
            isUsFeed = false,
        ),
    )

    fun getCachedOfficialArticles(): List<IpoNewsArticle> {
        ensureHydratedFromDisk()
        return cachedOfficialArticles
    }

    fun getCachedMergedArticles(): List<IpoNewsArticle> {
        ensureHydratedFromDisk()
        return when {
            cachedMergedArticles.isNotEmpty() -> cachedMergedArticles
            cachedOfficialArticles.isNotEmpty() -> mergeAndSortFeedArticles(
                liveArticles = emptyList(),
                curatedFallback = IpoNewsCatalog.getLatestNews(),
                nowEpochMs = clockMs(),
                officialArticles = cachedOfficialArticles,
            )
            else -> emptyList()
        }
    }

    fun getCachedSourcesSummary(): List<String> {
        ensureHydratedFromDisk()
        return cachedMergedSources
    }

    fun isOfficialCacheFresh(nowMs: Long = clockMs()): Boolean {
        ensureHydratedFromDisk()
        return cachedOfficialArticles.isNotEmpty() && (nowMs - cachedOfficialAtMs) in 0 until cacheTtlMs
    }

    fun isFeedCacheFresh(nowMs: Long = clockMs()): Boolean {
        ensureHydratedFromDisk()
        return cachedMergedArticles.isNotEmpty() && (nowMs - cachedMergedAtMs) in 0 until cacheTtlMs
    }

    suspend fun prefetchOfficialAndFeed(
        catalog: List<IpoEntity> = IpoSeedData.createInitialCatalog(),
    ) = withContext(Dispatchers.IO) {
        if (!enableNetworkFetch || isFeedCacheFresh()) return@withContext
        try {
            fetchLatestNews(catalog = catalog, forceRefresh = false)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Background prefetch is best-effort.
        }
    }

    suspend fun fetchLatestNews(
        catalog: List<IpoEntity> = IpoSeedData.createInitialCatalog(),
        forceRefresh: Boolean = false,
    ): NewsRefreshResult = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            ensureHydratedFromDisk()
            val now = clockMs()
            val syncTime = SimpleDateFormat("hh:mm a", Locale.US).format(Date(now))
            val curated = IpoNewsCatalog.getLatestNews()

            if (!enableNetworkFetch) {
                val official = cachedOfficialArticles
                val sortedCurated = mergeAndSortFeedArticles(
                    liveArticles = emptyList(),
                    curatedFallback = curated,
                    nowEpochMs = now,
                    officialArticles = official,
                )
                val sources = if (official.isNotEmpty()) {
                    listOf("IPO Guruji", "ET IPO", "LiveMint", "Nasdaq", "SEC EDGAR")
                } else {
                    listOf("ET IPO", "LiveMint", "Nasdaq", "SEC EDGAR")
                }
                return@withContext NewsRefreshResult(
                    articles = deduplicateArticleThumbnails(sortedCurated),
                    liveSourceCount = official.size,
                    activeSourceNames = sources,
                    syncedAtLabel = "Synced $syncTime",
                    fromCache = official.isNotEmpty(),
                )
            }

            if (!forceRefresh && isFeedCacheFresh(now)) {
                val refreshedLabel = cachedMergedArticles.map { item ->
                    if (item.publishedAtEpochMs > 0L) {
                        item.copy(publishedAgo = formatRelativePubDate(item.publishedAtEpochMs, now))
                    } else {
                        item
                    }
                }
                return@withContext NewsRefreshResult(
                    articles = refreshedLabel,
                    liveSourceCount = cachedOfficialArticles.size + refreshedLabel.count { !it.isOfficialIpoGuruji },
                    activeSourceNames = cachedMergedSources.ifEmpty {
                        listOf("IPO Guruji", "ET IPO", "LiveMint", "Nasdaq")
                    },
                    syncedAtLabel = "Cached $syncTime",
                    fromCache = true,
                )
            }

            val needOfficialFetch = forceRefresh || !isOfficialCacheFresh(now)
            val (fetchedOfficial, liveResults) = withTimeoutOrNull(9_000L) {
                coroutineScope {
                    val officialDeferred = async {
                        if (needOfficialFetch) {
                            runCatching { fetchOfficialNews(now) }.getOrNull()
                        } else {
                            null
                        }
                    }
                    val rssDeferreds = feedSources.map { feed ->
                        async {
                            runCatching {
                                fetchAndParseFeed(feed, catalog)
                            }.getOrDefault(emptyList())
                        }
                    }
                    val officialOutcome = officialDeferred.await()
                    val rssOutcome = rssDeferreds.awaitAll()
                    officialOutcome to rssOutcome
                }
            } ?: (null to emptyList())

            val officialArticles = if (fetchedOfficial != null && fetchedOfficial.first.isNotEmpty()) {
                val savedAt = clockMs()
                cachedOfficialArticles = fetchedOfficial.first
                cachedOfficialAtMs = savedAt
                persistOfficialJson(fetchedOfficial.second, savedAt)
                fetchedOfficial.first
            } else {
                cachedOfficialArticles.map { item ->
                    if (item.publishedAtEpochMs > 0L) {
                        item.copy(publishedAgo = formatRelativePubDate(item.publishedAtEpochMs, now))
                    } else {
                        item
                    }
                }
            }

            val activeSources = mutableListOf<String>()
            if (officialArticles.isNotEmpty()) {
                activeSources.add("IPO Guruji")
            }
            val allLiveArticles = mutableListOf<IpoNewsArticle>()
            liveResults.forEachIndexed { idx, items ->
                if (items.isNotEmpty()) {
                    activeSources.add(feedSources[idx].name)
                    allLiveArticles.addAll(items)
                }
            }

            val merged = mergeAndSortFeedArticles(
                liveArticles = allLiveArticles,
                curatedFallback = curated,
                nowEpochMs = now,
                officialArticles = officialArticles,
            )
            val initialDeduped = deduplicateArticleThumbnails(merged)
            val enriched = if (allLiveArticles.isNotEmpty()) {
                deduplicateArticleThumbnails(enrichMissingThumbnailsFromOpenGraph(initialDeduped))
            } else {
                initialDeduped
            }
            val sourceNames = if (activeSources.isNotEmpty()) {
                activeSources
            } else {
                listOf("ET IPO", "LiveMint", "Nasdaq", "SEC EDGAR")
            }

            if (officialArticles.isNotEmpty() || allLiveArticles.isNotEmpty()) {
                val savedAt = clockMs()
                cachedMergedArticles = enriched
                cachedMergedSources = sourceNames
                cachedMergedAtMs = savedAt
                persistMergedCache(enriched, sourceNames, savedAt)
            }

            NewsRefreshResult(
                articles = enriched,
                liveSourceCount = officialArticles.size + allLiveArticles.size,
                activeSourceNames = sourceNames,
                syncedAtLabel = "Synced $syncTime",
                fromCache = false,
            )
        }
    }

    private fun fetchOfficialNews(nowEpochMs: Long): Pair<List<IpoNewsArticle>, String>? {
        val request = Request.Builder()
            .url(officialNewsUrl)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) IPOGuruji/1.0")
            .header("Accept", "application/json")
            .build()

        val rawJson = httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.string()?.trim().orEmpty()
        }
        if (rawJson.isBlank()) return null
        val parsed = parseOfficialNewsJson(rawJson = rawJson, nowEpochMs = nowEpochMs)
        return if (parsed.isNotEmpty()) parsed to rawJson else null
    }

    internal fun parseOfficialNewsJson(
        rawJson: String,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): List<IpoNewsArticle> {
        val payload = runCatching {
            officialJson.decodeFromString(OfficialNewsResponseDto.serializer(), rawJson)
        }.getOrNull() ?: return emptyList()

        return payload.articles.mapNotNull { dto ->
            val title = IpoDateUtils.decodeHtmlEntities(dto.title).trim()
            if (title.isBlank()) return@mapNotNull null

            val summary = IpoDateUtils.decodeHtmlEntities(dto.summary)
                .ifBlank { dto.fullBody.firstOrNull().orEmpty() }
                .trim()

            // Policy guard: never surface GMP/grey-market headlines
            val guardText = "${title.lowercase(Locale.US)} ${summary.lowercase(Locale.US)}"
            if (containsDisallowedGmpTerms(guardText)) return@mapNotNull null

            val body = dto.fullBody
                .map { IpoDateUtils.decodeHtmlEntities(it).trim() }
                .filter { it.isNotBlank() }
                .ifEmpty { listOfNotNull(summary.takeIf { it.isNotBlank() }) }

            val category = runCatching {
                NewsCategory.valueOf(dto.category.trim().uppercase(Locale.US))
            }.getOrDefault(NewsCategory.UPCOMING)

            val boardType = when (dto.linkedBoardType.trim().uppercase(Locale.US)) {
                "SME" -> BoardType.SME
                else -> BoardType.MAINBOARD
            }

            val epochMs = dto.publishedAtEpochMs.takeIf { it > 0L }
                ?: parsePubDateEpochMs(dto.publishedAt, nowEpochMs)

            val source = IpoDateUtils.decodeHtmlEntities(dto.source).ifBlank { "IPO Guruji" }
            val resolvedSourceLogo = dto.sourceLogoUrl.trim().ifBlank {
                "https://ipoguruji.org/wp-content/themes/ipo-guruji/assets/ipo-guruji-app-icon-128.webp"
            }

            IpoNewsArticle(
                id = dto.id.ifBlank { "wp-${dto.wpPostId.takeIf { it > 0 } ?: title.hashCode()}" },
                title = title,
                summary = summary,
                fullBody = body,
                category = category,
                source = source,
                publishedAgo = formatRelativePubDate(epochMs, nowEpochMs),
                readTimeMinutes = dto.readTimeMinutes.coerceAtLeast(1),
                linkedIpoId = dto.linkedIpoId?.trim()?.takeIf { it.isNotBlank() },
                linkedIpoName = dto.linkedIpoName?.let { IpoDateUtils.decodeHtmlEntities(it).trim() }
                    ?.takeIf { it.isNotBlank() },
                linkedShortCode = dto.linkedShortCode.trim().ifBlank { "IPO" },
                linkedBoardType = boardType,
                logoUrl = dto.logoUrl.trim(),
                imageUrl = sanitizeThumbnailUrl(dto.imageUrl, dto.articleUrl),
                articleUrl = dto.articleUrl.trim(),
                isFeatured = dto.isFeatured,
                publishedAtEpochMs = epochMs,
                sourceLogoUrl = resolvedSourceLogo,
            )
        }
    }

    internal fun mergeAndSortFeedArticles(
        liveArticles: List<IpoNewsArticle>,
        curatedFallback: List<IpoNewsArticle>,
        nowEpochMs: Long = System.currentTimeMillis(),
        officialArticles: List<IpoNewsArticle> = emptyList(),
    ): List<IpoNewsArticle> {
        val seenTitles = HashSet<String>()

        fun normalizeKey(title: String): String =
            title.lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]"), "")
                .take(48)

        if (officialArticles.isNotEmpty()) {
            val sortedOfficial = officialArticles
                .sortedWith(
                    compareByDescending<IpoNewsArticle> { it.isFeatured }
                        .thenByDescending { IpoNewsOrdering.effectiveEpochMs(it, nowEpochMs) },
                )
                .filter { seenTitles.add(normalizeKey(it.title)) }
                .take(20)
                .mapIndexed { idx, item -> item.copy(isFeatured = idx == 0) }

            val secondaryPool = if (liveArticles.isNotEmpty()) liveArticles else curatedFallback
            val sortedSecondary = IpoNewsOrdering.sortNewestFirst(secondaryPool, nowEpochMs)
                .filter { seenTitles.add(normalizeKey(it.title)) }
                .take(25)
                .map { it.copy(isFeatured = false) }

            return IpoNewsOrdering.interleaveOfficialAndExternal(
                articles = sortedOfficial + sortedSecondary,
                nowEpochMs = nowEpochMs,
            )
        }

        if (liveArticles.isNotEmpty()) {
            val sortedLive = IpoNewsOrdering.sortNewestFirst(liveArticles, nowEpochMs)
            return sortedLive
                .filter { seenTitles.add(normalizeKey(it.title)) }
                .take(30)
                .mapIndexed { idx, item -> item.copy(isFeatured = idx == 0) }
        }

        val sortedCurated = IpoNewsOrdering.sortNewestFirst(curatedFallback, nowEpochMs)
        return sortedCurated
            .filter { seenTitles.add(normalizeKey(it.title)) }
            .mapIndexed { idx, item -> item.copy(isFeatured = idx == 0) }
    }

    private fun fetchAndParseFeed(feed: FeedSource, catalog: List<IpoEntity>): List<IpoNewsArticle> {
        val request = Request.Builder()
            .url(feed.url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) IPOGuruji/1.0")
            .header("Accept", "application/rss+xml, application/xml, text/xml")
            .build()

        val body = httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            response.body?.string().orEmpty()
        }
        if (body.isBlank()) return emptyList()

        return parseRssXml(
            xml = body,
            defaultSource = feed.name,
            requireIpoKeyword = feed.requireIpoKeyword,
            catalog = catalog,
            isUsFeed = feed.isUsFeed,
        )
    }

    internal fun parseRssXml(
        xml: String,
        defaultSource: String,
        requireIpoKeyword: Boolean,
        catalog: List<IpoEntity>,
        isUsFeed: Boolean = false,
    ): List<IpoNewsArticle> {
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(StringReader(xml))
        }

        val items = mutableListOf<IpoNewsArticle>()
        var insideItem = false
        var insideItemImage = false
        var rawTitle = ""
        var rawLink = ""
        var rawDescription = ""
        var rawContentEncoded = ""
        var rawPubDate = ""
        var rawSource = ""
        var rawSourceUrl = ""
        var mediaContentUrl = ""
        var mediaContentWidth = -1
        var mediaThumbnailUrl = ""
        var enclosureImageUrl = ""
        var itemImageUrl = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT && items.size < 20) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tagName = parser.name.lowercase(Locale.US)
                    when (tagName) {
                        "item", "entry" -> {
                            insideItem = true
                            insideItemImage = false
                            rawTitle = ""
                            rawLink = ""
                            rawDescription = ""
                            rawContentEncoded = ""
                            rawPubDate = ""
                            rawSource = ""
                            rawSourceUrl = ""
                            mediaContentUrl = ""
                            mediaContentWidth = -1
                            mediaThumbnailUrl = ""
                            enclosureImageUrl = ""
                            itemImageUrl = ""
                        }
                        "title" -> if (insideItem && !insideItemImage) rawTitle = safeNextText(parser)
                        "link" -> if (insideItem && !insideItemImage) {
                            val rel = parser.getAttributeValue(null, "rel").orEmpty().lowercase(Locale.US)
                            val type = parser.getAttributeValue(null, "type").orEmpty().lowercase(Locale.US)
                            val href = parser.getAttributeValue(null, "href").orEmpty().trim()
                            if (rel == "enclosure" && (type.startsWith("image/") || looksLikeImageUrl(href))) {
                                val candidate = sanitizeThumbnailUrl(href, rawLink)
                                if (candidate.isNotBlank() && enclosureImageUrl.isBlank()) {
                                    enclosureImageUrl = candidate
                                }
                            } else if (href.isNotBlank() && rawLink.isBlank() && (rel.isBlank() || rel == "alternate")) {
                                rawLink = href
                            } else if (href.isBlank() && rawLink.isBlank()) {
                                rawLink = safeNextText(parser)
                            }
                        }
                        "description", "summary" -> if (insideItem && !insideItemImage && rawDescription.isBlank()) {
                            rawDescription = safeNextText(parser)
                        }
                        "content:encoded", "encoded", "content" -> if (insideItem && rawContentEncoded.isBlank()) {
                            rawContentEncoded = safeNextText(parser)
                        }
                        "pubdate" -> if (insideItem) rawPubDate = safeNextText(parser)
                        "dc:date", "published", "updated" -> if (insideItem && rawPubDate.isBlank()) {
                            rawPubDate = safeNextText(parser)
                        }
                        "source" -> if (insideItem) {
                            rawSourceUrl = parser.getAttributeValue(null, "url").orEmpty().trim()
                            rawSource = safeNextText(parser)
                        }
                        "media:content" -> if (insideItem) {
                            val candidate = sanitizeThumbnailUrl(parser.getAttributeValue(null, "url").orEmpty(), rawLink)
                            val medium = parser.getAttributeValue(null, "medium").orEmpty().lowercase(Locale.US)
                            val type = parser.getAttributeValue(null, "type").orEmpty().lowercase(Locale.US)
                            val width = parser.getAttributeValue(null, "width")?.toIntOrNull() ?: 0
                            val height = parser.getAttributeValue(null, "height")?.toIntOrNull() ?: 0
                            val isNonImageMedia = medium == "video" || medium == "audio" ||
                                type.startsWith("video/") || type.startsWith("audio/")
                            val isTiny = (width in 1..40) || (height in 1..40)
                            if (candidate.isNotBlank() && !isNonImageMedia && !isTiny &&
                                (mediaContentUrl.isBlank() || width > mediaContentWidth)
                            ) {
                                mediaContentUrl = candidate
                                mediaContentWidth = width
                            }
                        }
                        "media:thumbnail", "thumbnail" -> if (insideItem && mediaThumbnailUrl.isBlank()) {
                            val candidate = sanitizeThumbnailUrl(parser.getAttributeValue(null, "url").orEmpty(), rawLink)
                            val width = parser.getAttributeValue(null, "width")?.toIntOrNull() ?: 0
                            val height = parser.getAttributeValue(null, "height")?.toIntOrNull() ?: 0
                            val isTiny = (width in 1..40) || (height in 1..40)
                            if (candidate.isNotBlank() && !isTiny) {
                                mediaThumbnailUrl = candidate
                            }
                        }
                        "enclosure" -> if (insideItem && enclosureImageUrl.isBlank()) {
                            val type = parser.getAttributeValue(null, "type").orEmpty().lowercase(Locale.US)
                            val rawUrl = parser.getAttributeValue(null, "url").orEmpty()
                            val isImageEnclosure = type.startsWith("image/") ||
                                (type.isBlank() && looksLikeImageUrl(rawUrl))
                            if (isImageEnclosure) {
                                val candidate = sanitizeThumbnailUrl(rawUrl, rawLink)
                                if (candidate.isNotBlank()) {
                                    enclosureImageUrl = candidate
                                }
                            }
                        }
                        "image" -> if (insideItem) {
                            val attrUrl = sanitizeThumbnailUrl(parser.getAttributeValue(null, "url").orEmpty(), rawLink)
                            if (attrUrl.isNotBlank()) {
                                itemImageUrl = attrUrl
                            } else {
                                insideItemImage = true
                            }
                        }
                        "url" -> if (insideItem && insideItemImage && itemImageUrl.isBlank()) {
                            val candidate = sanitizeThumbnailUrl(safeNextText(parser), rawLink)
                            if (candidate.isNotBlank()) {
                                itemImageUrl = candidate
                            }
                        }
                    }
                }

                XmlPullParser.TEXT -> {
                    if (insideItem && insideItemImage && itemImageUrl.isBlank()) {
                        val candidate = sanitizeThumbnailUrl(parser.text.orEmpty(), rawLink)
                        if (candidate.isNotBlank()) {
                            itemImageUrl = candidate
                        }
                    }
                }

                XmlPullParser.END_TAG -> {
                    val tagName = parser.name.lowercase(Locale.US)
                    if (tagName == "image" && insideItemImage) {
                        insideItemImage = false
                    } else if ((tagName == "item" || tagName == "entry") && insideItem) {
                        insideItem = false
                        insideItemImage = false
                        val resolvedArticleLink = resolveGoogleNewsArticleUrl(rawLink.trim()).ifBlank { rawLink.trim() }
                        val resolvedThumbnailUrl = resolveBestRssThumbnail(
                            mediaContentUrl = mediaContentUrl,
                            mediaThumbnailUrl = mediaThumbnailUrl,
                            enclosureImageUrl = enclosureImageUrl,
                            itemImageUrl = itemImageUrl,
                            rawDescriptionHtml = rawDescription,
                            rawContentHtml = rawContentEncoded,
                            baseUrl = resolvedArticleLink,
                        )
                        val cleaned = buildArticle(
                            rawTitle = rawTitle,
                            rawLink = resolvedArticleLink,
                            rawDescription = rawDescription.ifBlank { rawContentEncoded },
                            rawPubDate = rawPubDate,
                            rawSource = rawSource.ifBlank { defaultSource },
                            rawSourceUrl = rawSourceUrl,
                            requireIpoKeyword = requireIpoKeyword,
                            catalog = catalog,
                            index = items.size,
                            isUsFeed = isUsFeed,
                            rssThumbnailUrl = resolvedThumbnailUrl,
                        )
                        if (cleaned != null) {
                            items.add(cleaned)
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return IpoNewsOrdering.sortNewestFirst(items).take(12)
    }

    private fun safeNextText(parser: XmlPullParser): String {
        return runCatching {
            parser.nextText().orEmpty()
        }.getOrDefault("")
    }

    private fun buildArticle(
        rawTitle: String,
        rawLink: String,
        rawDescription: String,
        rawPubDate: String,
        rawSource: String,
        rawSourceUrl: String = "",
        requireIpoKeyword: Boolean,
        catalog: List<IpoEntity>,
        index: Int,
        isUsFeed: Boolean = false,
        rssThumbnailUrl: String = "",
    ): IpoNewsArticle? {
        val decodedTitle = cleanText(rawTitle)
        if (decodedTitle.length < 12) return null

        // Google News titles often end with " - Source Name"
        val titleParts = decodedTitle.split(" - ")
        val finalTitle = if (titleParts.size >= 2 && titleParts.last().length <= 36) {
            titleParts.dropLast(1).joinToString(" - ").trim()
        } else {
            decodedTitle
        }
        val finalSource = if ((rawSource.startsWith("Google News") || rawSource == "US Markets IPO Desk") && titleParts.size >= 2) {
            titleParts.last().trim()
        } else {
            rawSource
        }

        val cleanedDesc = cleanText(rawDescription)
            .removePrefix(finalTitle)
            .trim()
            .ifBlank {
                if (isUsFeed) {
                    "Latest USA IPO & Wall Street primary market update reported by $finalSource."
                } else {
                    "Latest IPO & primary market update reported by $finalSource."
                }
            }

        val combinedLower = "${finalTitle.lowercase(Locale.US)} ${cleanedDesc.lowercase(Locale.US)}"
        if (containsDisallowedGmpTerms(combinedLower)) {
            return null
        }
        val ipoKeywords = listOf(
            "ipo", "initial public offering", "drhp", "rhp", "sebi",
            "allotment", "listing", "sme", "s-1", "f-1", "nasdaq", "nyse", "debut",
        )
        if (requireIpoKeyword && !ipoKeywords.any { combinedLower.contains(it) }) {
            return null
        }

        val hasIndiaSignals = listOf("sebi", "drhp", "bse", "nse", "crore", "₹", "rupee", "india", "mumbai", "dalal street")
            .any { combinedLower.contains(it) }
        val hasUsSignals = listOf("nasdaq", "nyse", "sec ", "form s-1", "s-1", "form f-1", "wall street", "u.s. ipo", "us ipo", "american ipo")
            .any { combinedLower.contains(it) }
        val isUsArticle = (isUsFeed && !hasIndiaSignals) || (hasUsSignals && !hasIndiaSignals)

        val matchedIpo = if (isUsArticle) {
            null
        } else {
            catalog.firstOrNull { ipo ->
                val shortLower = ipo.shortCode.lowercase(Locale.US)
                val firstWord = ipo.companyName.substringBefore(" ").lowercase(Locale.US)
                (shortLower.length >= 4 && combinedLower.contains(shortLower)) ||
                    (firstWord.length >= 4 && combinedLower.contains(firstWord))
            }
        }

        val category = when {
            isUsArticle -> NewsCategory.USA_IPOS
            combinedLower.contains("sme") -> NewsCategory.SME_BUZZ
            combinedLower.contains("sebi") || combinedLower.contains("drhp") || combinedLower.contains("rhp") ->
                NewsCategory.SEBI_FILINGS
            combinedLower.contains("listing") || combinedLower.contains("allotment") ||
                combinedLower.contains("subscription") -> NewsCategory.LISTING_ALLOTMENT
            else -> NewsCategory.UPCOMING
        }

        val nowEpochMs = System.currentTimeMillis()
        val publishedAtEpochMs = parsePubDateEpochMs(rawPubDate, nowEpochMs)
        val cleanArticleUrl = rawLink.trim()
        val sourceLogoUrl = NewsSourceLogoResolver.resolveSourceLogoUrl(
            source = finalSource,
            sourceUrl = rawSourceUrl,
            articleUrl = cleanArticleUrl,
        )

        return IpoNewsArticle(
            id = if (isUsArticle) "live_us_${finalTitle.hashCode()}_$index" else "live_${finalTitle.hashCode()}_$index",
            title = finalTitle,
            summary = cleanedDesc.take(200),
            fullBody = listOf(
                cleanedDesc,
                "Source: $finalSource • Tap 'Open Source Article' below to view full coverage and live market commentary.",
            ),
            category = category,
            source = finalSource,
            publishedAgo = formatRelativePubDate(publishedAtEpochMs, nowEpochMs),
            readTimeMinutes = 2,
            linkedIpoId = matchedIpo?.id,
            linkedIpoName = matchedIpo?.companyName ?: if (isUsArticle) "USA IPOs" else null,
            linkedShortCode = matchedIpo?.shortCode ?: if (isUsArticle) "USA" else "IPO",
            linkedBoardType = matchedIpo?.boardType ?: if (category == NewsCategory.SME_BUZZ) BoardType.SME else BoardType.MAINBOARD,
            logoUrl = matchedIpo?.logoUrl.orEmpty(),
            imageUrl = rssThumbnailUrl,
            articleUrl = cleanArticleUrl,
            publishedAtEpochMs = publishedAtEpochMs,
            sourceLogoUrl = sourceLogoUrl,
        )
    }

    private suspend fun enrichMissingThumbnailsFromOpenGraph(
        articles: List<IpoNewsArticle>,
    ): List<IpoNewsArticle> {
        val candidateIndices = articles.mapIndexedNotNull { idx, article ->
            val url = article.articleUrl.trim()
            val isDirectPublisherUrl = url.startsWith("https://", ignoreCase = true) &&
                !url.contains("news.google.com", ignoreCase = true) &&
                !article.isOfficialIpoGuruji
            if (article.imageUrl.isBlank() && isDirectPublisherUrl) idx else null
        }.take(16)

        if (candidateIndices.isEmpty()) return articles

        val fetchedByIndex = coroutineScope {
            candidateIndices.map { idx ->
                async {
                    val imageUrl = withTimeoutOrNull(3_500L) {
                        runCatching {
                            fetchOpenGraphImageForUrl(articles[idx].articleUrl)
                        }.getOrDefault("")
                    }.orEmpty()
                    idx to imageUrl
                }
            }.awaitAll().toMap()
        }

        if (fetchedByIndex.isEmpty()) return articles

        return articles.mapIndexed { idx, article ->
            val fetched = fetchedByIndex[idx].orEmpty()
            if (article.imageUrl.isBlank() && fetched.isNotBlank()) {
                article.copy(imageUrl = fetched)
            } else {
                article
            }
        }
    }

    private fun fetchOpenGraphImageForUrl(articleUrl: String): String {
        val request = Request.Builder()
            .url(articleUrl)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36")
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return ""
            val resolvedUrl = response.request.url.toString()
            val source = response.body?.source() ?: return ""
            // Read up to 128 KB of the page so <head> meta & JSON-LD tags are never truncated
            source.request(131_072L)
            val headSnippet = source.buffer.clone().readUtf8(minOf(source.buffer.size, 131_072L))
            return extractOpenGraphImageUrl(html = headSnippet, baseUrl = resolvedUrl)
        }
    }

    internal fun extractOpenGraphImageUrl(
        html: String,
        baseUrl: String = "",
    ): String {
        if (html.isBlank()) return ""
        val patterns = listOf(
            OG_IMAGE_CONTENT_AFTER_REGEX,
            OG_IMAGE_CONTENT_BEFORE_REGEX,
            TWITTER_IMAGE_CONTENT_AFTER_REGEX,
            TWITTER_IMAGE_CONTENT_BEFORE_REGEX,
            ITEMPROP_IMAGE_CONTENT_AFTER_REGEX,
            ITEMPROP_IMAGE_CONTENT_BEFORE_REGEX,
            LINK_IMAGE_SRC_HREF_AFTER_REGEX,
            LINK_IMAGE_SRC_HREF_BEFORE_REGEX,
            JSON_LD_IMAGE_URL_REGEX,
            JSON_LD_IMAGE_STRING_REGEX,
        )
        for (regex in patterns) {
            for (match in regex.findAll(html)) {
                val candidate = sanitizeThumbnailUrl(match.groupValues.getOrNull(1).orEmpty(), baseUrl)
                if (candidate.isNotBlank()) return candidate
            }
        }
        return ""
    }

    internal fun resolveGoogleNewsArticleUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (!trimmed.contains("news.google.com/", ignoreCase = true)) return trimmed
        val token = trimmed.substringAfter("/articles/", "")
            .substringBefore('?')
            .substringBefore('#')
            .trim()
        if (!token.startsWith("CBMi")) return trimmed
        val decodedBytes = runCatching {
            Base64.decode(token, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        }.getOrNull() ?: return trimmed
        val decodedText = String(decodedBytes, Charsets.ISO_8859_1)
        val match = EMBEDDED_HTTPS_URL_REGEX.find(decodedText) ?: return trimmed
        val extracted = match.value.trim()
        return if (extracted.length >= 16 && !extracted.contains("news.google.com", ignoreCase = true)) {
            extracted
        } else {
            trimmed
        }
    }

    internal fun deduplicateArticleThumbnails(articles: List<IpoNewsArticle>): List<IpoNewsArticle> {
        val seenImageKeys = HashSet<String>()
        return articles.map { article ->
            val sanitized = sanitizeThumbnailUrl(article.imageUrl, article.articleUrl)
            if (sanitized.isBlank()) {
                article.copy(imageUrl = "")
            } else {
                val key = normalizeThumbnailDedupeKey(sanitized)
                if (seenImageKeys.add(key)) {
                    article.copy(imageUrl = sanitized)
                } else {
                    article.copy(imageUrl = "")
                }
            }
        }
    }

    private fun resolveBestRssThumbnail(
        mediaContentUrl: String,
        mediaThumbnailUrl: String,
        enclosureImageUrl: String,
        itemImageUrl: String,
        rawDescriptionHtml: String,
        rawContentHtml: String,
        baseUrl: String = "",
    ): String {
        val direct = listOf(
            mediaContentUrl,
            mediaThumbnailUrl,
            enclosureImageUrl,
            itemImageUrl,
        ).firstOrNull { it.isNotBlank() }
        if (direct != null) return direct

        val fromContent = extractFirstHtmlImageUrl(rawContentHtml, baseUrl)
        if (fromContent.isNotBlank()) return fromContent

        return extractFirstHtmlImageUrl(rawDescriptionHtml, baseUrl)
    }

    internal fun extractFirstHtmlImageUrl(
        rawHtml: String,
        baseUrl: String = "",
    ): String {
        if (rawHtml.isBlank()) return ""
        val decodedHtml = rawHtml
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&amp;", "&")

        for (attrRegex in HTML_IMG_ATTR_REGEXES) {
            for (match in attrRegex.findAll(decodedHtml)) {
                val rawAttr = match.groupValues.getOrNull(1).orEmpty()
                val rawSrc = if (attrRegex === HTML_IMG_SRCSET_REGEX) {
                    rawAttr.split(',').lastOrNull()?.trim()?.substringBefore(' ').orEmpty()
                } else {
                    rawAttr
                }
                val candidate = sanitizeThumbnailUrl(rawSrc, baseUrl)
                if (candidate.isNotBlank()) {
                    return candidate
                }
            }
        }
        return ""
    }

    internal fun sanitizeThumbnailUrl(
        rawUrl: String,
        baseUrl: String = "",
    ): String {
        var cleaned = rawUrl
            .trim()
            .replace("&amp;", "&")
            .replace("\\/", "/")
            .trim('"', '\'')
        if (cleaned.isBlank() || cleaned.startsWith("data:", ignoreCase = true)) return ""
        if (cleaned.startsWith("//")) {
            cleaned = "https:$cleaned"
        } else if (cleaned.startsWith("http://", ignoreCase = true)) {
            cleaned = "https://${cleaned.removePrefix("http://").removePrefix("HTTP://")}"
        } else if (!cleaned.startsWith("https://", ignoreCase = true) && baseUrl.isNotBlank()) {
            val baseHttpUrl = baseUrl.toHttpUrlOrNull()
            val resolved = baseHttpUrl?.resolve(cleaned)?.toString().orEmpty()
            if (resolved.startsWith("http://", ignoreCase = true)) {
                cleaned = "https://${resolved.removePrefix("http://").removePrefix("HTTP://")}"
            } else {
                cleaned = resolved
            }
        }
        if (!cleaned.startsWith("https://", ignoreCase = true)) return ""
        if (cleaned.length < 12) return ""
        val lower = cleaned.lowercase(Locale.US)
        if (BLOCKED_THUMBNAIL_PATTERNS.any { lower.contains(it) }) return ""
        if (TINY_1X1_REGEX.containsMatchIn(lower)) return ""
        if (lower.endsWith(".ico") || lower.contains(".ico?")) return ""
        return cleaned
    }

    private fun looksLikeImageUrl(rawUrl: String): Boolean {
        val lower = rawUrl.lowercase(Locale.US).substringBefore('?')
        return lower.endsWith(".jpg") ||
            lower.endsWith(".jpeg") ||
            lower.endsWith(".png") ||
            lower.endsWith(".webp") ||
            lower.endsWith(".gif")
    }

    private fun normalizeThumbnailDedupeKey(url: String): String {
        val noFragment = url.substringBefore('#').trim()
        val hostAndPath = noFragment.substringBefore('?').trimEnd('/').lowercase(Locale.US)
        val query = noFragment.substringAfter('?', "")
        if (query.isBlank()) return hostAndPath
        val meaningfulParams = query
            .split('&')
            .filter { param ->
                val key = param.substringBefore('=').lowercase(Locale.US)
                key !in SIZE_ONLY_QUERY_KEYS
            }
            .sorted()
            .joinToString("&")
        return if (meaningfulParams.isBlank()) hostAndPath else "$hostAndPath?$meaningfulParams"
    }

    private fun cleanText(input: String): String {
        val stripped = Html.fromHtml(input, Html.FROM_HTML_MODE_COMPACT).toString()
        return stripped.replace(Regex("\\s+"), " ").trim()
    }

    internal fun parsePubDateEpochMs(
        pubDate: String,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): Long {
        val trimmed = pubDate.trim()
        if (trimmed.isBlank()) return 0L
        val normalized = trimmed.replace(Regex("\\s+"), " ")
        val formats = listOf(
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, d MMM yyyy HH:mm:ss zzz",
            "EEE, d MMM yyyy HH:mm:ss Z",
            "dd MMM yyyy HH:mm:ss zzz",
            "dd MMM yyyy HH:mm:ss Z",
            "d MMM yyyy HH:mm:ss zzz",
            "d MMM yyyy HH:mm:ss Z",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ssZ",
            "yyyy-MM-dd HH:mm:ss",
        )
        for (pattern in formats) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = true
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(normalized)
            }.getOrNull()
            if (parsed != null) {
                return parsed.time.coerceAtMost(nowEpochMs)
            }
        }
        return 0L
    }

    internal fun formatRelativePubDate(
        publishedAtEpochMs: Long,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): String {
        if (publishedAtEpochMs <= 0L) return "Earlier"
        val diffMinutes = (nowEpochMs - publishedAtEpochMs).coerceAtLeast(0L) / 60_000L
        return when {
            diffMinutes < 2 -> "Just now"
            diffMinutes < 60 -> "${diffMinutes}m ago"
            diffMinutes < 1_440 -> "${diffMinutes / 60}h ago"
            else -> "${diffMinutes / 1_440}d ago"
        }
    }

    private fun containsDisallowedGmpTerms(textLower: String): Boolean {
        return DISALLOWED_NEWS_PATTERNS.any { it.containsMatchIn(textLower) }
    }

    private fun ensureHydratedFromDisk() {
        if (hydratedFromDisk) return
        hydratedFromDisk = true
        val sp = prefs ?: return
        val now = clockMs()
        val rawOfficial = sp.getString(KEY_OFFICIAL_JSON, null)?.takeIf { it.isNotBlank() }
        if (rawOfficial != null) {
            val parsed = parseOfficialNewsJson(rawOfficial, now)
            if (parsed.isNotEmpty()) {
                cachedOfficialArticles = parsed
                cachedOfficialAtMs = sp.getLong(KEY_OFFICIAL_TS, 0L)
            }
        }
        val rawMerged = sp.getString(KEY_MERGED_JSON, null)?.takeIf { it.isNotBlank() }
        if (rawMerged != null) {
            runCatching {
                officialJson.decodeFromString(CachedFeedPayloadDto.serializer(), rawMerged)
            }.onSuccess { payload ->
                cachedMergedArticles = payload.articles.map { dto ->
                    val boardType = if (dto.linkedBoardType.equals("SME", ignoreCase = true)) {
                        BoardType.SME
                    } else {
                        BoardType.MAINBOARD
                    }
                    val category = runCatching {
                        NewsCategory.valueOf(dto.category)
                    }.getOrDefault(NewsCategory.UPCOMING)
                    val epochMs = dto.publishedAtEpochMs
                    IpoNewsArticle(
                        id = dto.id,
                        title = dto.title,
                        summary = dto.summary,
                        fullBody = dto.fullBody,
                        category = category,
                        source = dto.source,
                        publishedAgo = if (epochMs > 0L) formatRelativePubDate(epochMs, now) else dto.publishedAgo,
                        readTimeMinutes = dto.readTimeMinutes,
                        linkedIpoId = dto.linkedIpoId,
                        linkedIpoName = dto.linkedIpoName,
                        linkedShortCode = dto.linkedShortCode,
                        linkedBoardType = boardType,
                        logoUrl = dto.logoUrl,
                        imageUrl = dto.imageUrl,
                        articleUrl = dto.articleUrl,
                        isFeatured = dto.isFeatured,
                        publishedAtEpochMs = epochMs,
                        sourceLogoUrl = dto.sourceLogoUrl,
                    )
                }
                cachedMergedSources = payload.activeSourceNames
                cachedMergedAtMs = sp.getLong(KEY_MERGED_TS, 0L)
            }
        }
    }

    private fun persistOfficialJson(rawJson: String, timestampMs: Long) {
        prefs?.edit()
            ?.putString(KEY_OFFICIAL_JSON, rawJson)
            ?.putLong(KEY_OFFICIAL_TS, timestampMs)
            ?.apply()
    }

    private fun persistMergedCache(
        articles: List<IpoNewsArticle>,
        sourceNames: List<String>,
        timestampMs: Long,
    ) {
        val sp = prefs ?: return
        val payload = CachedFeedPayloadDto(
            activeSourceNames = sourceNames,
            articles = articles.map { a ->
                CachedArticleDto(
                    id = a.id,
                    title = a.title,
                    summary = a.summary,
                    fullBody = a.fullBody,
                    category = a.category.name,
                    source = a.source,
                    publishedAgo = a.publishedAgo,
                    readTimeMinutes = a.readTimeMinutes,
                    linkedIpoId = a.linkedIpoId,
                    linkedIpoName = a.linkedIpoName,
                    linkedShortCode = a.linkedShortCode,
                    linkedBoardType = a.linkedBoardType.name,
                    logoUrl = a.logoUrl,
                    imageUrl = a.imageUrl,
                    articleUrl = a.articleUrl,
                    isFeatured = a.isFeatured,
                    publishedAtEpochMs = a.publishedAtEpochMs,
                    sourceLogoUrl = a.sourceLogoUrl,
                )
            },
        )
        runCatching {
            officialJson.encodeToString(CachedFeedPayloadDto.serializer(), payload)
        }.onSuccess { serialized ->
            sp.edit()
                .putString(KEY_MERGED_JSON, serialized)
                .putLong(KEY_MERGED_TS, timestampMs)
                .apply()
        }
    }

    @Serializable
    private data class OfficialNewsResponseDto(
        val builtAt: Long = 0L,
        val syncedAt: String = "",
        val count: Int = 0,
        val articles: List<OfficialNewsArticleDto> = emptyList(),
    )

    @Serializable
    private data class OfficialNewsArticleDto(
        val id: String = "",
        val wpPostId: Int = 0,
        val title: String = "",
        val summary: String = "",
        val fullBody: List<String> = emptyList(),
        val category: String = "UPCOMING",
        val source: String = "IPO Guruji",
        val sourceLogoUrl: String = "",
        val readTimeMinutes: Int = 2,
        val linkedIpoId: String? = null,
        val linkedIpoName: String? = null,
        val linkedShortCode: String = "IPO",
        val linkedBoardType: String = "MAINBOARD",
        val logoUrl: String = "",
        val imageUrl: String = "",
        val articleUrl: String = "",
        val isFeatured: Boolean = false,
        val publishedAt: String = "",
        val publishedAtEpochMs: Long = 0L,
    )

    @Serializable
    private data class CachedFeedPayloadDto(
        val activeSourceNames: List<String> = emptyList(),
        val articles: List<CachedArticleDto> = emptyList(),
    )

    @Serializable
    private data class CachedArticleDto(
        val id: String = "",
        val title: String = "",
        val summary: String = "",
        val fullBody: List<String> = emptyList(),
        val category: String = "UPCOMING",
        val source: String = "",
        val publishedAgo: String = "",
        val readTimeMinutes: Int = 2,
        val linkedIpoId: String? = null,
        val linkedIpoName: String? = null,
        val linkedShortCode: String = "IPO",
        val linkedBoardType: String = "MAINBOARD",
        val logoUrl: String = "",
        val imageUrl: String = "",
        val articleUrl: String = "",
        val isFeatured: Boolean = false,
        val publishedAtEpochMs: Long = 0L,
        val sourceLogoUrl: String = "",
    )

    private data class FeedSource(
        val name: String,
        val url: String,
        val requireIpoKeyword: Boolean,
        val isUsFeed: Boolean = false,
    )

    companion object {
        const val OFFICIAL_NEWS_ENDPOINT = "https://ipoguruji.org/wp-json/ipo-guruji/v1/news"
        const val DEFAULT_CACHE_TTL_MS = 15 * 60 * 1000L

        private const val PREFS_NAME = "ipo_guruji_news_cache"
        private const val KEY_OFFICIAL_JSON = "official_news_json"
        private const val KEY_OFFICIAL_TS = "official_news_ts"
        private const val KEY_MERGED_JSON = "merged_news_json"
        private const val KEY_MERGED_TS = "merged_news_ts"

        val officialJson: Json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            isLenient = true
        }

        private fun defaultHttpClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(7, TimeUnit.SECONDS)
                .callTimeout(10, TimeUnit.SECONDS)
                .build()

        private val DISALLOWED_NEWS_PATTERNS = listOf(
            Regex("\\bgmp\\b", RegexOption.IGNORE_CASE),
            Regex("\\bsmp\\b", RegexOption.IGNORE_CASE),
            Regex("gr[ae]y\\s*-?\\s*market", RegexOption.IGNORE_CASE),
            Regex("expected\\s+listing\\s+(?:gain|price)", RegexOption.IGNORE_CASE),
            Regex("estimated\\s+listing\\s+(?:gain|price)", RegexOption.IGNORE_CASE),
            Regex("kostak", RegexOption.IGNORE_CASE),
        )

        private val HTML_IMG_DATA_SRC_REGEX = Regex(
            """<img\b[^>]*?\b(?:data-src|data-original|data-lazy-src)\s*=\s*["']([^"']+)["']""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )

        private val HTML_IMG_SRC_REGEX = Regex(
            """<img\b[^>]*?\bsrc\s*=\s*["']([^"']+)["']""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )

        private val HTML_IMG_SRCSET_REGEX = Regex(
            """<img\b[^>]*?\bsrcset\s*=\s*["']([^"']+)["']""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )

        private val HTML_IMG_ATTR_REGEXES = listOf(
            HTML_IMG_DATA_SRC_REGEX,
            HTML_IMG_SRC_REGEX,
            HTML_IMG_SRCSET_REGEX,
        )

        private val OG_IMAGE_CONTENT_AFTER_REGEX = Regex(
            """<meta\b[^>]*?(?:property|name)\s*=\s*["']og:image(?::secure_url|:url)?["'][^>]*?\bcontent\s*=\s*["']([^"']+)["']""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )

        private val OG_IMAGE_CONTENT_BEFORE_REGEX = Regex(
            """<meta\b[^>]*?\bcontent\s*=\s*["']([^"']+)["'][^>]*?(?:property|name)\s*=\s*["']og:image(?::secure_url|:url)?["']""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )

        private val TWITTER_IMAGE_CONTENT_AFTER_REGEX = Regex(
            """<meta\b[^>]*?(?:name|property)\s*=\s*["']twitter:image(?::src)?["'][^>]*?\bcontent\s*=\s*["']([^"']+)["']""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )

        private val TWITTER_IMAGE_CONTENT_BEFORE_REGEX = Regex(
            """<meta\b[^>]*?\bcontent\s*=\s*["']([^"']+)["'][^>]*?(?:name|property)\s*=\s*["']twitter:image(?::src)?["']""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )

        private val ITEMPROP_IMAGE_CONTENT_AFTER_REGEX = Regex(
            """<meta\b[^>]*?\bitemprop\s*=\s*["']image["'][^>]*?\bcontent\s*=\s*["']([^"']+)["']""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )

        private val ITEMPROP_IMAGE_CONTENT_BEFORE_REGEX = Regex(
            """<meta\b[^>]*?\bcontent\s*=\s*["']([^"']+)["'][^>]*?\bitemprop\s*=\s*["']image["']""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )

        private val LINK_IMAGE_SRC_HREF_AFTER_REGEX = Regex(
            """<link\b[^>]*?\brel\s*=\s*["']image_src["'][^>]*?\bhref\s*=\s*["']([^"']+)["']""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )

        private val LINK_IMAGE_SRC_HREF_BEFORE_REGEX = Regex(
            """<link\b[^>]*?\bhref\s*=\s*["']([^"']+)["'][^>]*?\brel\s*=\s*["']image_src["']""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )

        private val JSON_LD_IMAGE_URL_REGEX = Regex(
            """"(?:thumbnailUrl|image)"\s*:\s*\{\s*"@type"\s*:\s*"ImageObject"[^}]*?"url"\s*:\s*"([^"]+)"""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )

        private val JSON_LD_IMAGE_STRING_REGEX = Regex(
            """"(?:thumbnailUrl|image)"\s*:\s*"(https?://[^"]+)"""",
            setOf(RegexOption.IGNORE_CASE),
        )

        private val EMBEDDED_HTTPS_URL_REGEX = Regex(
            """https://[A-Za-z0-9._~:/?#\[\]@!$&'()*+,;=%-]+""",
        )

        private val TINY_1X1_REGEX = Regex("""(?:^|[^0-9])1x1(?:[^0-9]|$)""")

        private val BLOCKED_THUMBNAIL_PATTERNS = listOf(
            "s2/favicons",
            "favicon",
            "pixel.",
            "/pixel",
            "spacer.",
            "blank.gif",
            "doubleclick.net",
            "googlesyndication",
            "feedburner.com/~ff",
            "sb.scorecardresearch.com",
            "default-thumb",
            "placeholder",
            "lh3.googleusercontent.com/j6_cofbogxhri9im864nl_ligxvsqp2aupskei7z0cnnfdfgumwuy20nuuhkreqyrpy4beeibuc",
        )

        private val SIZE_ONLY_QUERY_KEYS = setOf(
            "w", "h", "width", "height", "size", "sz", "resize", "quality", "q", "auto", "fit",
        )
    }
}
