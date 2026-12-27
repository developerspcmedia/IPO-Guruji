package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.data.model.MarketQuoteItem
import com.example.data.model.UsIpoEntity
import com.example.data.model.UsIpoFormatters
import com.example.data.model.UsIpoStatus
import com.example.data.preferences.ThemePreference
import com.example.ui.screens.UsIpoBoardScreen
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.UsIpoUiState
import com.example.ui.viewmodel.UsIpoViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class UsMarketPulseUpgradeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `formats approx inr price range safely`() {
        assertEquals(
            "Approx. ₹1,665–₹1,850",
            UsIpoFormatters.formatApproxInrPriceRange("$18.00-$20.00", 92.5),
        )
        assertEquals(
            "Approx. ₹2,220",
            UsIpoFormatters.formatApproxInrPriceRange("$24.00", 92.5),
        )
        assertNull(UsIpoFormatters.formatApproxInrPriceRange("TBD", 92.5))
        assertNull(UsIpoFormatters.formatApproxInrPriceRange("", 92.5))
        assertNull(UsIpoFormatters.formatApproxInrPriceRange("$20", 0.0))
    }

    @Test
    fun `extracts ordered us pulse macros and smart default status`() {
        val macros = listOf(
            MarketQuoteItem(symbol = "BZ=F", ticker = "BZ", name = "Brent Crude", unit = "$", close = 88.22),
            MarketQuoteItem(symbol = "INR=X", ticker = "INR", name = "USD / INR", unit = "₹", close = 92.93),
            MarketQuoteItem(symbol = "^IXIC", ticker = "IXIC", name = "Nasdaq", close = 25187.15),
            MarketQuoteItem(symbol = "^GSPC", ticker = "GSPC", name = "S&P 500", close = 7430.93),
            MarketQuoteItem(symbol = "^DJI", ticker = "DJI", name = "Dow Jones", close = 50539.15),
            MarketQuoteItem(symbol = "GC=F", ticker = "GC", name = "Gold Futures", unit = "$", close = 3646.7),
        )

        val (ordered, rate) = UsIpoViewModel.extractUsPulseData(macros)
        assertEquals(
            listOf("Nasdaq", "S&P 500", "Dow Jones", "Gold Futures", "USD / INR", "Brent Crude"),
            ordered.map { it.name },
        )
        assertEquals(92.93, rate ?: 0.0, 0.001)

        // Smart default status falls back to PRICED when UPCOMING == 0
        assertEquals(
            UsIpoStatus.PRICED,
            UsIpoViewModel.resolveSmartDefaultStatus(
                current = UsIpoStatus.UPCOMING,
                hasUserManuallySelected = false,
                hasLoadedOnce = true,
                upcomingCount = 0,
                pricedCount = 4,
                filedCount = 2,
            ),
        )
        // Falls back to FILED when both UPCOMING and PRICED are 0
        assertEquals(
            UsIpoStatus.FILED,
            UsIpoViewModel.resolveSmartDefaultStatus(
                current = UsIpoStatus.UPCOMING,
                hasUserManuallySelected = false,
                hasLoadedOnce = true,
                upcomingCount = 0,
                pricedCount = 0,
                filedCount = 3,
            ),
        )
        // Honors manual user tab selection
        assertEquals(
            UsIpoStatus.UPCOMING,
            UsIpoViewModel.resolveSmartDefaultStatus(
                current = UsIpoStatus.UPCOMING,
                hasUserManuallySelected = true,
                hasLoadedOnce = true,
                upcomingCount = 0,
                pricedCount = 4,
                filedCount = 2,
            ),
        )
    }

    @Test
    fun `us ipo board renders pulse strip non-fatal warning chip and approx inr price hint`() {
        var retried = false
        val deal = UsIpoEntity(
            dealId = "nasdaq_101",
            symbol = "ACME",
            companyName = "Acme Robotics Corp",
            exchange = "NASDAQ",
            status = UsIpoStatus.PRICED,
            priceRange = "$18.00-$20.00",
            sharesOffered = "5,000,000",
            dealSizeUsd = "$95M",
            dealSizeNumericUsd = 95_000_000.0,
            eventDate = "20 Dec 2026",
            eventDateEpochMs = 1_797_724_800_000L,
            secFormType = "S-1",
            secFilingUrl = "",
            nasdaqUrl = "",
            sourceLabel = "Nasdaq",
            syncedAtMs = 0L,
        )
        val pulse = listOf(
            MarketQuoteItem(symbol = "^IXIC", ticker = "IXIC", name = "Nasdaq", close = 25187.15, dayChangePct = 0.85, sparkline = listOf(24900.0, 25187.15)),
            MarketQuoteItem(symbol = "INR=X", ticker = "INR", name = "USD / INR", unit = "₹", close = 92.93, dayChangePct = 0.09),
        )

        composeRule.setContent {
            IpoPulseTheme(themePreference = ThemePreference.DARK) {
                UsIpoBoardScreen(
                    uiState = UsIpoUiState(
                        allUsIpos = listOf(deal),
                        filteredUsIpos = listOf(deal),
                        selectedStatus = UsIpoStatus.PRICED,
                        pricedCount = 1,
                        hasLoadedOnce = true,
                        usMarketPulse = pulse,
                        usdInrRate = 92.5,
                        isUsdInrLive = true,
                        feedWarningMessage = "HTTP 403",
                    ),
                    onEnsureLoaded = {},
                    onSelectStatus = {},
                    onSearchQueryChange = {},
                    onToggleSearch = {},
                    onRefresh = { retried = true },
                    onOpenMenu = {},
                    onUsIpoClick = {},
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("us_macro_pulse_section").assertIsDisplayed()
        composeRule.onNodeWithText("US Market Pulse").assertIsDisplayed()
        composeRule.onNodeWithTag("us_pulse_card_IXIC").assertIsDisplayed()
        composeRule.onNodeWithTag("us_board_warning_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("us_board_warning_chip").performClick()
        assertTrue(retried)

        composeRule.onNodeWithTag("us_ipo_list")
            .performScrollToNode(hasTestTag("us_ipo_card_nasdaq_101"))
        composeRule.onNodeWithText("Approx. ₹1,665–₹1,850", useUnmergedTree = true).assertIsDisplayed()
    }
}
