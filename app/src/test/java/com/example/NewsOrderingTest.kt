package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import com.example.data.model.IpoNewsArticle
import com.example.data.model.IpoNewsCatalog
import com.example.data.model.IpoNewsOrdering
import com.example.data.model.NewsCategory
import com.example.data.preferences.ThemePreference
import com.example.data.repository.IpoNewsRepository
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
class NewsOrderingTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `parseRssXml sorts out-of-order feed items strictly newest first across RFC822 and ISO8601 dates`() {
        val repository = IpoNewsRepository(enableNetworkFetch = false)
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:dc="http://purl.org/dc/elements/1.1/">
              <channel>
                <item>
                  <title>Oldest Three Day Ago IPO Filing Update</title>
                  <link>https://example.com/oldest</link>
                  <description>Oldest IPO update filed three days ago.</description>
                  <pubDate>Tue, 08 Dec 2026 08:00:00 GMT</pubDate>
                </item>
                <item>
                  <title>Newest Breaking Mainboard IPO Opens Today</title>
                  <link>https://example.com/newest</link>
                  <description>Fresh breaking IPO headline published most recently.</description>
                  <pubDate>Fri, 11 Dec 2026 07:30:00 GMT</pubDate>
                </item>
                <item>
                  <title>Yesterday SME IPO Allotment Status Released</title>
                  <link>https://example.com/yesterday</link>
                  <description>SME IPO allotment finalized yesterday.</description>
                  <dc:date>2026-12-10T09:15:00Z</dc:date>
                </item>
                <item>
                  <title>Few Hours Ago SEBI DRHP Observation Issued</title>
                  <link>https://example.com/hours-ago</link>
                  <description>SEBI clears DRHP for upcoming IPO.</description>
                  <pubDate>Fri, 11 Dec 2026 03:00:00 +0000</pubDate>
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

        assertEquals(
            listOf(
                "Newest Breaking Mainboard IPO Opens Today",
                "Few Hours Ago SEBI DRHP Observation Issued",
                "Yesterday SME IPO Allotment Status Released",
                "Oldest Three Day Ago IPO Filing Update",
            ),
            parsed.map { it.title },
        )
        for (i in 0 until parsed.lastIndex) {
            assertTrue(parsed[i].publishedAtEpochMs >= parsed[i + 1].publishedAtEpochMs)
        }
    }

    @Test
    fun `mergeAndSortFeedArticles orders mixed India and USA live feeds strictly newest first without curated interruption`() {
        val repository = IpoNewsRepository(enableNetworkFetch = false)
        val now = 1_796_980_000_000L
        val hour = 3_600_000L
        val day = 24 * hour

        val liveArticles = listOf(
            sampleArticle(id = "us_old", title = "USA IPO From 3 Days Ago", category = NewsCategory.USA_IPOS, publishedAgo = "3d ago", epochMs = now - 3 * day),
            sampleArticle(id = "in_mid", title = "India IPO From 4 Hours Ago", category = NewsCategory.UPCOMING, publishedAgo = "4h ago", epochMs = now - 4 * hour),
            sampleArticle(id = "us_fresh", title = "USA IPO From 10 Minutes Ago", category = NewsCategory.USA_IPOS, publishedAgo = "10m ago", epochMs = now - 10 * 60_000L),
            sampleArticle(id = "in_yest", title = "India IPO From 1 Day Ago", category = NewsCategory.SEBI_FILINGS, publishedAgo = "1d ago", epochMs = now - day),
        )

        val merged = repository.mergeAndSortFeedArticles(
            liveArticles = liveArticles,
            curatedFallback = IpoNewsCatalog.getLatestNews(),
            nowEpochMs = now,
        )

        assertEquals(
            listOf("us_fresh", "in_mid", "in_yest", "us_old"),
            merged.map { it.id },
        )
        assertTrue(merged.first().isFeatured)
        assertTrue(merged.drop(1).none { it.isFeatured })
    }

    @Test
    fun `offline curated catalog is sorted strictly from newest hours to oldest hours`() {
        val curated = IpoNewsCatalog.getLatestNews()
        val ages = curated.map { IpoNewsOrdering.parseRelativeAgeMinutes(it.publishedAgo) }
        for (i in 0 until ages.lastIndex) {
            assertTrue(
                "Expected ${curated[i].publishedAgo} (${ages[i]}m) <= ${curated[i + 1].publishedAgo} (${ages[i + 1]}m)",
                ages[i] <= ages[i + 1],
            )
        }
    }

    @Test
    fun `news screen puts latest article in featured slot and orders older hours and days below`() {
        val now = 1_796_980_000_000L
        val hour = 3_600_000L
        val day = 24 * hour

        val unsortedInput = listOf(
            sampleArticle(
                id = "old_3d",
                title = "Oldest 3 Days Ago IPO Story",
                publishedAgo = "3d ago",
                epochMs = now - 3 * day,
                isFeatured = true, // intentionally stale isFeatured flag on an old story
            ),
            sampleArticle(
                id = "mid_5h",
                title = "Midday 5 Hours Ago IPO Story",
                publishedAgo = "5h ago",
                epochMs = now - 5 * hour,
            ),
            sampleArticle(
                id = "latest_12m",
                title = "Latest 12 Minutes Ago Breaking IPO Story",
                publishedAgo = "12m ago",
                epochMs = now - 12 * 60_000L,
            ),
        )

        composeRule.setContent {
            IpoPulseTheme(themePreference = ThemePreference.DARK) {
                IpoNewsScreen(
                    onOpenIpoDetail = {},
                    articles = unsortedInput,
                )
            }
        }
        composeRule.waitForIdle()

        // Newest article (12m ago) must be promoted to featured top card
        composeRule.onNodeWithTag("featured_news_card").assertIsDisplayed()
        composeRule.onNode(hasText("Latest 12 Minutes Ago Breaking IPO Story")).assertIsDisplayed()

        // Older 5h ago and 3d ago articles appear below in list order
        composeRule.onNodeWithTag("news_lazy_column")
            .performScrollToNode(hasTestTag("news_card_mid_5h"))
        composeRule.onNodeWithTag("news_card_mid_5h").assertIsDisplayed()

        composeRule.onNodeWithTag("news_lazy_column")
            .performScrollToNode(hasTestTag("news_card_old_3d"))
        composeRule.onNodeWithTag("news_card_old_3d").assertIsDisplayed()
    }

    private fun sampleArticle(
        id: String,
        title: String,
        category: NewsCategory = NewsCategory.UPCOMING,
        publishedAgo: String,
        epochMs: Long,
        isFeatured: Boolean = false,
    ) = IpoNewsArticle(
        id = id,
        title = title,
        summary = "Summary for $title",
        fullBody = listOf("Body for $title"),
        category = category,
        source = "Economic Times IPO",
        publishedAgo = publishedAgo,
        readTimeMinutes = 2,
        isFeatured = isFeatured,
        publishedAtEpochMs = epochMs,
    )
}
