package com.example

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.data.model.IpoNewsArticle
import com.example.data.model.NewsCategory
import com.example.data.model.NewsSourceLogoResolver
import com.example.data.preferences.ThemePreference
import com.example.data.repository.IpoNewsRepository
import com.example.ui.components.buildNewsSourceMonogram
import com.example.ui.screens.IpoNewsScreen
import com.example.ui.theme.IpoPulseTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NewsThumbnailsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `parseRssXml extracts original thumbnails from media tags enclosure image and html img`() {
        val repository = IpoNewsRepository(enableNetworkFetch = false)
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/">
              <channel>
                <item>
                  <title>Alpha Tech Mainboard IPO Opens With Strong Institutional Demand</title>
                  <link>https://example.com/alpha-ipo</link>
                  <description>Alpha Tech IPO opens today for subscription on NSE and BSE.</description>
                  <media:content url="https://cdn.example.com/images/alpha-small.jpg" medium="image" width="320" />
                  <media:content url="https://cdn.example.com/images/alpha-large.jpg" medium="image" width="800" />
                </item>
                <item>
                  <title>Beta Logistics Files DRHP With SEBI For Upcoming IPO</title>
                  <link>https://example.com/beta-drhp</link>
                  <description>Beta Logistics submitted draft IPO papers to SEBI.</description>
                  <media:thumbnail url="https://cdn.example.com/images/beta-thumb.webp" width="400" />
                </item>
                <item>
                  <title>Gamma Health SME IPO Allotment Status Declared Today</title>
                  <link>https://example.com/gamma-sme</link>
                  <description>Gamma Health SME IPO allotment finalized for retail applicants.</description>
                  <enclosure url="https://cdn.example.com/images/gamma-enclosure.jpg" type="image/jpeg" />
                </item>
                <item>
                  <title>Delta Robotics Prepares NASDAQ IPO Following Form S-1 Filing</title>
                  <link>https://example.com/delta-us-ipo</link>
                  <description>Delta Robotics plans a NASDAQ listing after filing Form S-1.</description>
                  <image>
                    <url>https://cdn.example.com/images/delta-item-image.png</url>
                  </image>
                </item>
                <item>
                  <title>Epsilon Energy IPO Listing Gains Attract Retail Investors</title>
                  <link>https://example.com/epsilon-listing</link>
                  <description>&lt;img src="https://cdn.example.com/images/epsilon-inline.jpg" /&gt; Epsilon Energy debuts on Dalal Street.</description>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val parsed = repository.parseRssXml(
            xml = xml,
            defaultSource = "Economic Times IPO",
            requireIpoKeyword = true,
            catalog = emptyList(),
            isUsFeed = false,
        )

        assertEquals(5, parsed.size)
        assertEquals("https://cdn.example.com/images/alpha-large.jpg", parsed[0].imageUrl)
        assertEquals("https://cdn.example.com/images/beta-thumb.webp", parsed[1].imageUrl)
        assertEquals("https://cdn.example.com/images/gamma-enclosure.jpg", parsed[2].imageUrl)
        assertEquals("https://cdn.example.com/images/delta-item-image.png", parsed[3].imageUrl)
        assertEquals("https://cdn.example.com/images/epsilon-inline.jpg", parsed[4].imageUrl)
    }

    @Test
    fun `parseRssXml captures publisher sourceLogoUrl from RSS source url attribute and skips favicons as article images`() {
        val repository = IpoNewsRepository(enableNetworkFetch = false)
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/">
              <channel>
                <item>
                  <title>Wall Street Tech Startup Prices NASDAQ IPO Above Range - Reuters</title>
                  <link>https://news.google.com/articles/us-ipo-1</link>
                  <description>&lt;img src="https://www.google.com/s2/favicons?domain=reuters.com" /&gt; Startup prices US IPO on NASDAQ.</description>
                  <source url="https://www.reuters.com">Reuters</source>
                  <media:thumbnail url="https://cdn.example.com/tiny-icon.png" width="16" height="16" />
                </item>
                <item>
                  <title>Cloud AI Corp Files Form S-1 For NYSE IPO - CNBC</title>
                  <link>https://news.google.com/articles/us-ipo-2</link>
                  <description>Cloud AI Corp files S-1 with SEC for upcoming NYSE IPO.</description>
                  <source url="https://www.cnbc.com">CNBC</source>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val parsed = repository.parseRssXml(
            xml = xml,
            defaultSource = "Google News USA IPOs",
            requireIpoKeyword = true,
            catalog = emptyList(),
            isUsFeed = true,
        )

        assertEquals(2, parsed.size)
        assertEquals("", parsed[0].imageUrl)
        assertEquals("", parsed[1].imageUrl)
        assertEquals("https://www.google.com/s2/favicons?domain=reuters.com&sz=128", parsed[0].sourceLogoUrl)
        assertEquals("https://www.google.com/s2/favicons?domain=cnbc.com&sz=128", parsed[1].sourceLogoUrl)
        assertTrue(parsed.none { it.imageUrl.contains("New_York_Stock_Exchange") })
    }

    @Test
    fun `extractOpenGraphImageUrl parses og image and twitter image meta tags and ignores placeholders`() {
        val repository = IpoNewsRepository(enableNetworkFetch = false)

        val ogHtml = """
            <html><head>
              <meta property="og:title" content="IPO Update" />
              <meta property="og:image" content="https://img.etimg.com/thumb/msid-123456/ipo-story.jpg" />
            </head></html>
        """.trimIndent()
        assertEquals(
            "https://img.etimg.com/thumb/msid-123456/ipo-story.jpg",
            repository.extractOpenGraphImageUrl(ogHtml),
        )

        val reversedTwitterHtml = """
            <html><head>
              <meta content="https://images.livemint.com/img/2026/12/ipo-cover.jpg" name="twitter:image" />
            </head></html>
        """.trimIndent()
        assertEquals(
            "https://images.livemint.com/img/2026/12/ipo-cover.jpg",
            repository.extractOpenGraphImageUrl(reversedTwitterHtml),
        )

        val blockedHtml = """
            <html><head>
              <meta property="og:image" content="https://example.com/favicon.ico" />
            </head></html>
        """.trimIndent()
        assertEquals("", repository.extractOpenGraphImageUrl(blockedHtml))
    }

    @Test
    fun `NewsSourceLogoResolver resolves official publisher domains for Indian and US sources`() {
        assertEquals(
            "https://www.google.com/s2/favicons?domain=economictimes.indiatimes.com&sz=128",
            NewsSourceLogoResolver.resolveSourceLogoUrl(source = "Economic Times IPO"),
        )
        assertEquals(
            "https://www.google.com/s2/favicons?domain=livemint.com&sz=128",
            NewsSourceLogoResolver.resolveSourceLogoUrl(source = "LiveMint Markets"),
        )
        assertEquals(
            "https://www.google.com/s2/favicons?domain=moneycontrol.com&sz=128",
            NewsSourceLogoResolver.resolveSourceLogoUrl(
                source = "Moneycontrol",
                articleUrl = "https://news.google.com/rss/articles/CBMi",
            ),
        )
        assertEquals(
            "https://www.google.com/s2/favicons?domain=customfinancialdaily.in&sz=128",
            NewsSourceLogoResolver.resolveSourceLogoUrl(
                source = "Custom Financial Daily",
                articleUrl = "https://www.customfinancialdaily.in/ipo/story-1",
            ),
        )
    }

    @Test
    fun `deduplicateArticleThumbnails keeps first unique image and clears duplicates including size variants`() {
        val repository = IpoNewsRepository(enableNetworkFetch = false)
        val base = IpoNewsArticle(
            id = "a1",
            title = "First IPO Headline",
            summary = "Summary",
            fullBody = listOf("Body"),
            category = NewsCategory.UPCOMING,
            source = "Economic Times IPO",
            publishedAgo = "1h ago",
            readTimeMinutes = 2,
            imageUrl = "https://cdn.example.com/story/photo.jpg?w=300&q=80",
        )
        val duplicateWithDifferentWidth = base.copy(
            id = "a2",
            title = "Second IPO Headline",
            imageUrl = "https://cdn.example.com/story/photo.jpg?w=900&quality=95",
        )
        val uniqueSecond = base.copy(
            id = "a3",
            title = "Third IPO Headline",
            imageUrl = "https://cdn.example.com/story/unique-other.jpg",
        )

        val result = repository.deduplicateArticleThumbnails(
            listOf(base, duplicateWithDifferentWidth, uniqueSecond),
        )

        assertEquals("https://cdn.example.com/story/photo.jpg?w=300&q=80", result[0].imageUrl)
        assertEquals("", result[1].imageUrl)
        assertEquals("https://cdn.example.com/story/unique-other.jpg", result[2].imageUrl)
    }

    @Test
    fun `buildNewsSourceMonogram produces concise publisher initials`() {
        assertEquals("ET", buildNewsSourceMonogram("Economic Times IPO"))
        assertEquals("LM", buildNewsSourceMonogram("LiveMint Markets"))
        assertEquals("RTR", buildNewsSourceMonogram("Reuters"))
        assertEquals("NDQ", buildNewsSourceMonogram("Nasdaq"))
        assertEquals("DM", buildNewsSourceMonogram("Dalal Markets"))
    }

    @Test
    fun `news screen renders magazine masthead cover story photo compact list cards spotlight and reader sheet`() {
        val featured = IpoNewsArticle(
            id = "feat_1",
            title = "Featured Mainboard IPO Headline In Magazine Cover Story",
            summary = "Top story summary text.",
            fullBody = listOf("Lead editorial paragraph.", "Second deeper analysis paragraph."),
            category = NewsCategory.UPCOMING,
            source = "Economic Times IPO",
            publishedAgo = "15m ago",
            readTimeMinutes = 2,
            imageUrl = "https://cdn.example.com/featured-original.jpg",
            isFeatured = true,
        )
        val listWithImage = IpoNewsArticle(
            id = "list_img_1",
            title = "List Article With Fetched RSS Thumbnail",
            summary = "Has its own fetched publisher thumbnail.",
            fullBody = listOf("Full article body with image."),
            category = NewsCategory.SEBI_FILINGS,
            source = "LiveMint Markets",
            publishedAgo = "30m ago",
            readTimeMinutes = 2,
            imageUrl = "https://cdn.example.com/unique-article-photo.jpg",
        )
        val listWithSourceLogo = IpoNewsArticle(
            id = "list_logo_2",
            title = "List Article Without Photo Shows Publisher Source Logo",
            summary = "Clean publisher source logo fallback.",
            fullBody = listOf("Full article body without image."),
            category = NewsCategory.USA_IPOS,
            source = "Reuters",
            publishedAgo = "1h ago",
            readTimeMinutes = 2,
            imageUrl = "",
            sourceLogoUrl = "https://www.google.com/s2/favicons?domain=reuters.com&sz=128",
        )
        val spotlightArticle = IpoNewsArticle(
            id = "spot_img_3",
            title = "Spotlight Editorial Feature Story With Wide Photograph",
            summary = "Highlighted mid-feed editorial story.",
            fullBody = listOf("Spotlight full text."),
            category = NewsCategory.LISTING_ALLOTMENT,
            source = "Moneycontrol",
            publishedAgo = "2h ago",
            readTimeMinutes = 3,
            imageUrl = "https://cdn.example.com/spotlight-photo.jpg",
        )

        composeRule.setContent {
            IpoPulseTheme(themePreference = ThemePreference.DARK) {
                IpoNewsScreen(
                    onOpenIpoDetail = {},
                    articles = listOf(featured, listWithImage, listWithSourceLogo, spotlightArticle),
                )
            }
        }
        composeRule.waitForIdle()

        // Newspaper masthead and Cover Story photo
        composeRule.onNodeWithTag("news_magazine_masthead").assertIsDisplayed()
        composeRule.onNodeWithTag("featured_news_card").assertIsDisplayed()
        composeRule.onNodeWithTag("news_cover_photo_feat_1", useUnmergedTree = true).assertIsDisplayed()

        // List card with fetched article photo renders compact thumbnail container + async image slot
        composeRule.onNodeWithTag("news_lazy_column")
            .performScrollToNode(hasTestTag("news_card_list_img_1"))
        composeRule.onNodeWithTag("news_compact_thumbnail_list_img_1", useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule.onNodeWithTag("news_thumbnail_image_list_img_1", useUnmergedTree = true)
            .assertIsDisplayed()

        // List card without article photo renders publisher Source Logo tile + logo image slot
        composeRule.onNodeWithTag("news_lazy_column")
            .performScrollToNode(hasTestTag("news_card_list_logo_2"))
        composeRule.onNodeWithTag("news_compact_thumbnail_list_logo_2", useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule.onNodeWithTag("news_source_logo_tile_list_logo_2", useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule.onNodeWithTag("news_source_logo_image_list_logo_2", useUnmergedTree = true)
            .assertIsDisplayed()

        // Index 2 with image renders wide Magazine Spotlight feature photo
        composeRule.onNodeWithTag("news_lazy_column")
            .performScrollToNode(hasTestTag("news_card_spot_img_3"))
        composeRule.onNodeWithTag("news_spotlight_photo_spot_img_3", useUnmergedTree = true)
            .assertIsDisplayed()

        // Opening article detail sheet displays editorial reader sheet + feature image
        composeRule.onNodeWithTag("news_lazy_column")
            .performScrollToNode(hasTestTag("news_card_list_img_1"))
        composeRule.onNodeWithTag("news_card_list_img_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("news_article_reader_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("news_reader_feature_photo_list_img_1", useUnmergedTree = true)
            .assertIsDisplayed()
    }

    @Test
    fun `extractFirstHtmlImageUrl and sanitizeThumbnailUrl resolve relative urls lazy attrs srcset and 1x1 boundaries`() {
        val repository = IpoNewsRepository(enableNetworkFetch = false)

        val lazyHtml = """
            <div>
              <img data-src="/wp-content/uploads/2026/12/ipo-banner.jpg" alt="IPO" />
            </div>
        """.trimIndent()
        assertEquals(
            "https://www.business-standard.com/wp-content/uploads/2026/12/ipo-banner.jpg",
            repository.extractFirstHtmlImageUrl(
                rawHtml = lazyHtml,
                baseUrl = "https://www.business-standard.com/markets/ipo-news",
            ),
        )

        val srcsetHtml = """
            <img srcset="https://cdn.example.com/small-300.jpg 300w, https://cdn.example.com/hero-1200.jpg 1200w" />
        """.trimIndent()
        assertEquals(
            "https://cdn.example.com/hero-1200.jpg",
            repository.extractFirstHtmlImageUrl(srcsetHtml),
        )

        // Legitimate dimensions like 21x10 must not be rejected by 1x1 filter, while /1x1.gif must be blocked
        assertEquals(
            "https://cdn.example.com/photo_21x10.jpg",
            repository.sanitizeThumbnailUrl("https://cdn.example.com/photo_21x10.jpg"),
        )
        assertEquals(
            "",
            repository.sanitizeThumbnailUrl("https://cdn.example.com/tracker/1x1.gif"),
        )
    }

    @Test
    fun `extractOpenGraphImageUrl supports itemprop link image_src json ld and relative baseUrl`() {
        val repository = IpoNewsRepository(enableNetworkFetch = false)

        val itempropHtml = """
            <html><head>
              <meta itemprop="image" content="/assets/images/sebi-filing-cover.webp" />
            </head></html>
        """.trimIndent()
        assertEquals(
            "https://www.financialexpress.com/assets/images/sebi-filing-cover.webp",
            repository.extractOpenGraphImageUrl(
                html = itempropHtml,
                baseUrl = "https://www.financialexpress.com/market/ipo-story",
            ),
        )

        val linkImageSrcHtml = """
            <html><head>
              <link rel="image_src" href="https://cdn.example.com/link-image-src.jpg" />
            </head></html>
        """.trimIndent()
        assertEquals(
            "https://cdn.example.com/link-image-src.jpg",
            repository.extractOpenGraphImageUrl(linkImageSrcHtml),
        )

        val jsonLdHtml = """
            <html><head>
              <script type="application/ld+json">
                {"@type":"NewsArticle","image":{"@type":"ImageObject","url":"https://cdn.example.com/jsonld-cover.jpg"}}
              </script>
            </head></html>
        """.trimIndent()
        assertEquals(
            "https://cdn.example.com/jsonld-cover.jpg",
            repository.extractOpenGraphImageUrl(jsonLdHtml),
        )
    }

    @Test
    fun `parseRssXml extracts Atom entry images and resolveGoogleNewsArticleUrl decodes CBMi publisher URLs`() {
        val repository = IpoNewsRepository(enableNetworkFetch = false)

        val atomXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <title>Omega FinTech Files DRHP For Mainboard IPO Listing</title>
                <link rel="alternate" href="https://www.examplepublisher.in/markets/omega-ipo" />
                <link rel="enclosure" type="image/jpeg" href="/images/omega-ipo-hero.jpg" />
                <summary>Omega FinTech plans a mainboard IPO on NSE and BSE.</summary>
              </entry>
            </feed>
        """.trimIndent()

        val parsed = repository.parseRssXml(
            xml = atomXml,
            defaultSource = "Example Publisher",
            requireIpoKeyword = true,
            catalog = emptyList(),
            isUsFeed = false,
        )
        assertEquals(1, parsed.size)
        assertEquals("https://www.examplepublisher.in/markets/omega-ipo", parsed.first().articleUrl)
        assertEquals("https://www.examplepublisher.in/images/omega-ipo-hero.jpg", parsed.first().imageUrl)

        val publisherUrl = "https://www.livemint.com/market/ipo/sample-ipo-listing-story-12345.html"
        val protobufBytes = byteArrayOf(0x08, 0x13, 0x22, publisherUrl.length.toByte()) +
            publisherUrl.toByteArray(Charsets.UTF_8)
        val token = android.util.Base64.encodeToString(
            protobufBytes,
            android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING,
        )
        val googleNewsLink = "https://news.google.com/rss/articles/$token?oc=5"
        assertEquals(publisherUrl, repository.resolveGoogleNewsArticleUrl(googleNewsLink))

        val nonTokenGoogleLink = "https://news.google.com/rss/articles/AU_yqLTestOpaqueToken?oc=5"
        assertEquals(nonTokenGoogleLink, repository.resolveGoogleNewsArticleUrl(nonTokenGoogleLink))
    }

    @Test
    fun `featured cover story shows publisher source logo plate when featured image is unavailable`() {
        val featuredWithoutPhoto = IpoNewsArticle(
            id = "feat_no_img",
            title = "Mainboard IPO Opens Today With Institutional Demand",
            summary = "Fallback source logo should appear cleanly inside cover feature box.",
            fullBody = listOf("Full article body without fetched photo."),
            category = NewsCategory.UPCOMING,
            source = "LiveMint Markets",
            publishedAgo = "10m ago",
            readTimeMinutes = 2,
            imageUrl = "",
            sourceLogoUrl = "https://www.google.com/s2/favicons?domain=livemint.com&sz=128",
            isFeatured = true,
        )

        composeRule.setContent {
            IpoPulseTheme(themePreference = ThemePreference.DARK) {
                IpoNewsScreen(
                    onOpenIpoDetail = {},
                    articles = listOf(featuredWithoutPhoto),
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("featured_news_card").assertIsDisplayed()
        composeRule.onNodeWithTag("news_source_logo_tile_feat_no_img_plate", useUnmergedTree = true)
            .assertIsDisplayed()
    }
}

