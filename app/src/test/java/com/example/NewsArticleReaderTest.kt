package com.example

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.model.IpoNewsCatalog
import com.example.data.preferences.NewsReaderFontScale
import com.example.ui.screens.NewsArticleReaderScreen
import com.example.ui.screens.extractCleanDomain
import com.example.ui.screens.isAllowedWebScheme
import com.example.ui.screens.parseExtractedReaderJson
import com.example.ui.theme.IpoPulseTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NewsArticleReaderTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `isAllowedWebScheme permits only http and https urls`() {
        assertTrue(isAllowedWebScheme("https://www.livemint.com/market/ipo"))
        assertTrue(isAllowedWebScheme("http://example.com/news"))
        assertFalse(isAllowedWebScheme("file:///etc/passwd"))
        assertFalse(isAllowedWebScheme("javascript:alert(1)"))
        assertFalse(isAllowedWebScheme("content://media/external/images"))
        assertFalse(isAllowedWebScheme(""))
    }

    @Test
    fun `extractCleanDomain strips www m amp prefixes and falls back to source`() {
        assertEquals(
            "livemint.com",
            extractCleanDomain("https://www.livemint.com/market/ipo/story", "LiveMint"),
        )
        assertEquals(
            "moneycontrol.com",
            extractCleanDomain("https://m.moneycontrol.com/news/ipo", "Moneycontrol"),
        )
        assertEquals(
            "Economic Times",
            extractCleanDomain("not-a-valid-url", "Economic Times"),
        )
    }

    @Test
    fun `parseExtractedReaderJson unwraps evaluateJavascript JSON and falls back cleanly`() {
        val sample = IpoNewsCatalog.getLatestNews().first()

        val validJsResult = "\"{\\\"title\\\":\\\"Clean Headline\\\",\\\"byline\\\":\\\"By Desk\\\",\\\"imageUrl\\\":\\\"https://example.com/img.jpg\\\",\\\"paragraphs\\\":[\\\"First meaningful paragraph about the upcoming public offering and pricing.\\\",\\\"Second meaningful paragraph covering institutional allocation and listing dates.\\\"]}\""
        val parsed = parseExtractedReaderJson(validJsResult, sample)
        assertFalse(parsed.isFallbackSummary)
        assertEquals("Clean Headline", parsed.title)
        assertEquals("By Desk", parsed.byline)
        assertEquals(2, parsed.paragraphs.size)

        val fallback = parseExtractedReaderJson("null", sample)
        assertTrue(fallback.isFallbackSummary)
        assertEquals(sample.title, fallback.title)
        assertTrue(fallback.paragraphs.isNotEmpty())
    }

    @Test
    fun `reader screen exposes font size menu and overflow controls cleanly`() {
        val sample = IpoNewsCatalog.getLatestNews().first()
        val fontScaleState = mutableStateOf(NewsReaderFontScale.MEDIUM)
        var backPressed = false

        composeRule.setContent {
            IpoPulseTheme(darkTheme = true) {
                NewsArticleReaderScreen(
                    article = sample,
                    fontScale = fontScaleState.value,
                    onSelectFontScale = { fontScaleState.value = it },
                    onBack = { backPressed = true },
                    onOpenIpoDetail = {},
                    enableWebView = false,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("news_article_reader_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("news_reader_domain").assertIsDisplayed()
        composeRule.onNodeWithTag("news_reader_fallback_notice").performScrollTo().assertIsDisplayed()

        // Font size selector updates selected scale
        composeRule.onNodeWithTag("news_reader_font_size_button").performClick()
        composeRule.onNodeWithTag("news_reader_font_large").assertIsDisplayed().performClick()
        assertEquals(NewsReaderFontScale.LARGE, fontScaleState.value)

        // Overflow menu shows Reload, Share, and Open in Browser
        composeRule.onNodeWithTag("news_reader_more_button").performClick()
        composeRule.onNodeWithTag("news_reader_reload_action").assertIsDisplayed()
        composeRule.onNodeWithTag("news_reader_share_action").assertIsDisplayed()
        composeRule.onNodeWithTag("news_reader_open_browser_action").assertIsDisplayed()

        // Dismiss menu via Reload and verify Back button closes screen
        composeRule.onNodeWithTag("news_reader_reload_action").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("news_reader_back_button").performClick()
        assertTrue(backPressed)
    }
}
