package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.BoardType
import com.example.data.model.IpoNewsArticle
import com.example.data.model.NewsCategory
import com.example.data.model.isOfficialIpoGuruji
import com.example.data.preferences.NewsReaderFontScale
import com.example.data.preferences.ThemePreference
import com.example.data.repository.IpoNewsRepository
import com.example.ui.screens.IpoNewsScreen
import com.example.ui.screens.NewsArticleReaderScreen
import com.example.ui.theme.IpoPulseTheme
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class IpoGurujiNewsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleOfficialJson(): String = """
        {
          "builtAt": 1798360616,
          "syncedAt": "2026-12-27T08:36:56+00:00",
          "count": 2,
          "articles": [
            {
              "id": "wp-279",
              "wpPostId": 279,
              "title": "Vedant Poly Fabs &amp; SME IPO Review",
              "summary": "Complete IPO analysis with financials and allotment guide.",
              "fullBody": [
                "Paragraph one introduces Vedant Poly Fabs IPO.",
                "Paragraph two covers financial growth and key KPIs.",
                "Paragraph three explains allotment timeline and registrar steps."
              ],
              "category": "SME_BUZZ",
              "source": "IPO Guruji",
              "sourceLogoUrl": "https://ipoguruji.org/wp-content/themes/ipo-guruji/assets/ipo-guruji-app-icon-128.webp",
              "readTimeMinutes": 3,
              "linkedIpoId": "79",
              "linkedIpoName": "Vedant Poly Fabs Limited",
              "linkedShortCode": "VPF",
              "linkedBoardType": "SME",
              "logoUrl": "",
              "imageUrl": "https://i0.wp.com/ipoguruji.org/wp-content/uploads/2026/12/vpf.jpg",
              "articleUrl": "https://ipoguruji.org/vedant-poly-fabs-ipo-review/",
              "isFeatured": true,
              "publishedAtEpochMs": 1798300000000
            },
            {
              "id": "wp-280",
              "wpPostId": 280,
              "title": "How To Check Allotment Status Online",
              "summary": "Step by step KFinTech and Link Intime guide.",
              "fullBody": ["Check via PAN on official registrar portal."],
              "category": "LISTING_ALLOTMENT",
              "source": "IPO Guruji",
              "readTimeMinutes": 2,
              "linkedIpoId": null,
              "linkedIpoName": null,
              "linkedShortCode": "IPO",
              "linkedBoardType": "MAINBOARD",
              "articleUrl": "https://ipoguruji.org/allotment-status-guide/",
              "isFeatured": false,
              "publishedAtEpochMs": 1798290000000
            }
          ]
        }
    """.trimIndent()

    private fun mockClient(json: String, hitCounter: () -> Unit): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val url = chain.request().url.toString()
                if (url.contains("ipoguruji.org/wp-json/ipo-guruji/v1/news")) {
                    hitCounter()
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(json.toResponseBody("application/json".toMediaType()))
                        .build()
                } else {
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(404)
                        .message("Not Found")
                        .body("".toResponseBody("text/plain".toMediaType()))
                        .build()
                }
            })
            .build()

    @Test
    fun `parses official news json with html decoding exact fields and pinning ahead of rss`() {
        val repo = IpoNewsRepository(enableNetworkFetch = false)
        val parsed = repo.parseOfficialNewsJson(sampleOfficialJson(), nowEpochMs = 1798360000000L)
        assertEquals(2, parsed.size)

        val first = parsed.first()
        assertEquals("wp-279", first.id)
        assertEquals("Vedant Poly Fabs & SME IPO Review", first.title)
        assertEquals(NewsCategory.SME_BUZZ, first.category)
        assertEquals("IPO Guruji", first.source)
        assertEquals(BoardType.SME, first.linkedBoardType)
        assertEquals("79", first.linkedIpoId)
        assertEquals(3, first.fullBody.size)
        assertTrue(first.isOfficialIpoGuruji)

        val externalNewer = IpoNewsArticle(
            id = "rss-999",
            title = "External Breaking IPO Story From Minutes Ago",
            summary = "External RSS story",
            fullBody = listOf("RSS body"),
            category = NewsCategory.UPCOMING,
            source = "Economic Times IPO",
            publishedAgo = "1m ago",
            readTimeMinutes = 2,
            publishedAtEpochMs = 1798359900000L,
        )
        val merged = repo.mergeAndSortFeedArticles(
            liveArticles = listOf(externalNewer),
            curatedFallback = emptyList(),
            nowEpochMs = 1798360000000L,
            officialArticles = parsed,
        )
        assertEquals(listOf("wp-279", "wp-280", "rss-999"), merged.map { it.id })
        assertTrue(merged[0].isFeatured)
        assertFalse(merged[2].isFeatured)
    }

    @Test
    fun `caches official news in SharedPreferences for 15 minutes and hydrates immediately`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("ipo_guruji_news_cache", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        var hits = 0
        var nowMs = 1_798_360_000_000L
        val repo1 = IpoNewsRepository(
            enableNetworkFetch = true,
            context = context,
            httpClient = mockClient(sampleOfficialJson()) { hits++ },
            clockMs = { nowMs },
        )

        val firstFetch = repo1.fetchLatestNews(catalog = emptyList(), forceRefresh = false)
        assertEquals(1, hits)
        assertFalse(firstFetch.fromCache)
        assertTrue(firstFetch.articles.first().isOfficialIpoGuruji)
        assertTrue(repo1.isOfficialCacheFresh(nowMs))
        assertTrue(repo1.isFeedCacheFresh(nowMs))

        // Within 15 min: served from cache with 0 network calls
        nowMs += 5 * 60_000L
        val secondFetch = repo1.fetchLatestNews(catalog = emptyList(), forceRefresh = false)
        assertEquals(1, hits)
        assertTrue(secondFetch.fromCache)

        // Fresh repo hydrates instantly from SharedPreferences
        val repo2 = IpoNewsRepository(
            enableNetworkFetch = false,
            context = context,
            clockMs = { nowMs },
        )
        assertEquals(2, repo2.getCachedOfficialArticles().size)
        assertTrue(repo2.getCachedMergedArticles().first().isOfficialIpoGuruji)
        assertFalse(repo2.isOfficialCacheFresh(nowMs + IpoNewsRepository.DEFAULT_CACHE_TTL_MS))
    }

    @Test
    fun `news screen pins official article and filters via IPO Guruji Desk chip`() {
        val official = IpoNewsArticle(
            id = "wp-279",
            title = "Official IPO Guruji Deep Dive Guide",
            summary = "Detailed fundamentals & allotment steps",
            fullBody = listOf("Full guide body"),
            category = NewsCategory.SME_BUZZ,
            source = "IPO Guruji",
            publishedAgo = "2h ago",
            readTimeMinutes = 3,
            articleUrl = "https://ipoguruji.org/deep-dive/",
            isFeatured = true,
            publishedAtEpochMs = 1_798_300_000_000L,
        )
        val rss = IpoNewsArticle(
            id = "rss-1",
            title = "External Breaking Headline Newer",
            summary = "External summary",
            fullBody = listOf("External body"),
            category = NewsCategory.UPCOMING,
            source = "Economic Times IPO",
            publishedAgo = "1m ago",
            readTimeMinutes = 2,
            articleUrl = "https://economictimes.indiatimes.com/story",
            publishedAtEpochMs = 1_798_359_000_000L,
        )

        composeRule.setContent {
            IpoPulseTheme(themePreference = ThemePreference.DARK) {
                IpoNewsScreen(
                    onOpenIpoDetail = {},
                    articles = listOf(rss, official),
                )
            }
        }
        composeRule.waitForIdle()

        // Official article is pinned in featured cover slot even when RSS is newer
        composeRule.onNodeWithTag("featured_news_card").assertIsDisplayed()
        composeRule.onNodeWithText("Official IPO Guruji Deep Dive Guide").assertIsDisplayed()

        // Filter chip "IPO Guruji Desk" hides external RSS articles
        composeRule.onNodeWithTag("news_filter_ipo_guruji_desk").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Official IPO Guruji Deep Dive Guide").assertIsDisplayed()
    }

    @Test
    fun `reader screen uses native reader and Read Full Guide button for official ipoguruji articles`() {
        val official = IpoNewsArticle(
            id = "wp-279",
            title = "Vedant Poly Fabs Full Review",
            summary = "Summary text",
            fullBody = listOf(
                "First detailed paragraph from official blog.",
                "Second detailed paragraph from official blog.",
                "Third detailed paragraph from official blog.",
            ),
            category = NewsCategory.SME_BUZZ,
            source = "IPO Guruji",
            publishedAgo = "1h ago",
            readTimeMinutes = 3,
            articleUrl = "https://ipoguruji.org/vedant-poly-fabs-full-review/",
            isFeatured = true,
        )

        composeRule.setContent {
            IpoPulseTheme(themePreference = ThemePreference.DARK) {
                NewsArticleReaderScreen(
                    article = official,
                    fontScale = NewsReaderFontScale.MEDIUM,
                    onSelectFontScale = {},
                    onBack = {},
                    onOpenIpoDetail = {},
                    enableWebView = true, // must STILL NOT mount embedded WebView for ipoguruji.org
                )
            }
        }
        composeRule.waitForIdle()

        // Native reader renders without WebView toggle or fallback summary warning
        composeRule.onNodeWithTag("news_reader_native_view").assertIsDisplayed()
        composeRule.onNodeWithTag("news_reader_mode_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("news_reader_fallback_notice").assertDoesNotExist()
        composeRule.onNodeWithText("First detailed paragraph from official blog.").assertIsDisplayed()
        composeRule.onNodeWithTag("news_open_source_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Read Full Guide on ipoguruji.org ↗").assertIsDisplayed()
    }

    @Test
    fun `interleaves 2-3 official articles with 1-2 external rss articles in natural order`() {
        val baseTime = 1_798_360_000_000L
        val official = (1..6).map { i ->
            IpoNewsArticle(
                id = "wp-$i",
                title = "Official Guide $i",
                summary = "Summary $i",
                fullBody = listOf("Body $i"),
                category = NewsCategory.UPCOMING,
                source = "IPO Guruji",
                publishedAgo = "${i}h ago",
                readTimeMinutes = 2,
                isFeatured = i == 1,
                publishedAtEpochMs = baseTime - i * 3_600_000L,
            )
        }
        val external = (1..4).map { i ->
            IpoNewsArticle(
                id = "rss-$i",
                title = "External News $i",
                summary = "Summary $i",
                fullBody = listOf("Body $i"),
                category = NewsCategory.UPCOMING,
                source = "Economic Times IPO",
                publishedAgo = "${i}m ago",
                readTimeMinutes = 2,
                publishedAtEpochMs = baseTime - i * 60_000L,
            )
        }

        val repo = IpoNewsRepository(enableNetworkFetch = false)
        val merged = repo.mergeAndSortFeedArticles(
            liveArticles = external,
            curatedFallback = emptyList(),
            nowEpochMs = baseTime,
            officialArticles = official,
        )

        assertEquals(
            listOf(
                "wp-1", "wp-2", "rss-1",
                "wp-3", "wp-4", "wp-5", "rss-2", "rss-3",
                "wp-6", "rss-4",
            ),
            merged.map { it.id },
        )
    }
}
