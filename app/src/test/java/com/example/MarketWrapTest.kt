package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.data.model.FiiDiiRow
import com.example.data.model.MarketBreadth
import com.example.data.model.MarketQuoteItem
import com.example.data.model.MarketWrapSnapshot
import com.example.data.preferences.ThemePreference
import com.example.data.repository.MarketWrapRepository
import com.example.ui.screens.MarketWrapScreen
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.MarketMoverTab
import com.example.ui.viewmodel.MarketUniverseFilter
import com.example.ui.viewmodel.MarketWrapUiState
import com.example.ui.viewmodel.MarketWrapViewModel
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
class MarketWrapTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleSnapshot(): MarketWrapSnapshot = MarketWrapSnapshot(
        sessionDate = "2026-12-24",
        syncedAt = "2026-12-25T08:05:23+00:00",
        benchmarks = listOf(
            MarketQuoteItem(
                symbol = "^NSEI",
                ticker = "NSEI",
                name = "NIFTY 50",
                group = "benchmark",
                close = 25280.4,
                dayChange = -245.6,
                dayChangePct = -0.96,
                weekChangePct = -1.48,
                monthChangePct = -2.09,
                sparkline = listOf(25666.7, 25562.55, 25465.2, 25280.4),
            ),
            MarketQuoteItem(
                symbol = "^BSESN",
                ticker = "BSESN",
                name = "SENSEX",
                group = "benchmark",
                close = 82141.19,
                dayChange = -824.14,
                dayChangePct = -0.99,
                weekChangePct = -1.73,
                monthChangePct = -2.14,
                sparkline = listOf(83537.32, 83277.82, 82965.33, 82141.19),
            ),
        ),
        vix = MarketQuoteItem(
            symbol = "^INDIAVIX",
            ticker = "INDIAVIX",
            name = "INDIA VIX",
            group = "vix",
            close = 12.66,
            dayChangePct = -3.18,
            weekChangePct = -10.63,
            monthChangePct = -28.38,
            sparkline = listOf(14.58, 13.39, 13.07, 12.66),
        ),
        sectors = listOf(
            MarketQuoteItem(
                symbol = "^NSEBANK",
                ticker = "NSEBANK",
                name = "NIFTY BANK",
                close = 62977.1,
                dayChangePct = -0.02,
            ),
            MarketQuoteItem(
                symbol = "^CNXIT",
                ticker = "CNXIT",
                name = "NIFTY IT",
                close = 41250.5,
                dayChangePct = 1.15,
            ),
        ),
        macros = listOf(
            MarketQuoteItem(
                symbol = "INR=X",
                ticker = "INR",
                name = "USD / INR",
                unit = "₹",
                desc = "Rupee vs US Dollar",
                close = 92.93,
                dayChangePct = 0.09,
            ),
            MarketQuoteItem(
                symbol = "BZ=F",
                ticker = "BZ",
                name = "Brent Crude",
                unit = "$",
                desc = "Global Crude ($/bbl)",
                close = 88.22,
                dayChangePct = -2.68,
            ),
        ),
        fiiDii = listOf(
            FiiDiiRow(
                date = "2026-12-24",
                label = "Thu 24 Dec, 2026",
                fiiCashCr = -1855.15,
                diiCashCr = 2211.20,
                netCashCr = 356.05,
            ),
            FiiDiiRow(
                date = "2026-12-23",
                label = "Wed 23 Dec, 2026",
                fiiCashCr = 14.33,
                diiCashCr = 160.50,
                netCashCr = 174.83,
            ),
        ),
        stocks = listOf(
            MarketQuoteItem(
                symbol = "ALPHA.NS",
                ticker = "ALPHA",
                name = "Alpha Bank",
                sector = "Banking & Finance",
                indexGroup = "NIFTY 50",
                close = 1015.20,
                dayChangePct = 3.20,
                volume = 4_000_000L,
                volShockRatio = 1.8,
                w52High = 1050.0,
                w52Low = 750.0,
                dist52WHighPct = -3.3,
                dist52WLowPct = 35.4,
            ),
            MarketQuoteItem(
                symbol = "BETA.NS",
                ticker = "BETA",
                name = "Beta Motors",
                sector = "Auto",
                indexGroup = "NEXT50",
                close = 520.00,
                dayChangePct = -2.40,
                volume = 9_500_000L,
                volShockRatio = 4.2,
                w52High = 700.0,
                w52Low = 510.0,
                dist52WHighPct = -25.7,
                dist52WLowPct = 1.96,
            ),
            MarketQuoteItem(
                symbol = "GAMMA.NS",
                ticker = "GAMMA",
                name = "Gamma Tech",
                sector = "IT",
                indexGroup = "NIFTY 50",
                close = 2100.00,
                dayChangePct = 1.10,
                volume = 1_200_000L,
                volShockRatio = 2.7,
                w52High = 2120.0,
                w52Low = 1600.0,
                dist52WHighPct = -0.94,
                dist52WLowPct = 31.2,
            ),
        ),
        breadth = MarketBreadth(advances = 18, declines = 30, unchanged = 2, total = 50),
        highlights = listOf(
            "NIFTY 50 closed lower amid broad selling.",
            "DII inflows offset FII selling in cash markets.",
            "Auto stocks saw elevated trading volumes.",
        ),
    )

    @Test
    fun `parses market wrap json safely with extra and null fields`() {
        val raw = """
            {
              "sessionDate": "2026-12-24",
              "syncedAt": "2026-12-25T08:05:23+00:00",
              "highlightsHtml": "<p>Extra ignored HTML field</p>",
              "unknownFutureObject": {"a": 1},
              "vix": null,
              "benchmarks": [
                {"symbol": "^NSEI", "ticker": "NSEI", "name": "NIFTY 50", "close": 25280.4, "dayChangePct": -0.96, "sparkline": [25500, 25280.4]}
              ],
              "breadth": {"advances": 8, "declines": 39, "unchanged": 1, "total": 48},
              "highlights": ["NIFTY closed at 25,280.40"]
            }
        """.trimIndent()

        val parsed = MarketWrapRepository.parseMarketWrapJson(raw)
        assertEquals("2026-12-24", parsed.sessionDate)
        assertNull(parsed.vix)
        assertEquals(1, parsed.benchmarks.size)
        assertEquals(25280.4, parsed.benchmarks[0].close, 0.001)
        assertEquals(48, parsed.breadth.computedTotal)
        assertEquals(1, parsed.highlights.size)
    }

    @Test
    fun `computes mover tabs universe sector and search filters accurately`() {
        val base = MarketWrapUiState(
            isLoading = false,
            snapshot = sampleSnapshot(),
        )

        val gainers = MarketWrapViewModel.computeFilteredStocks(
            base.copy(selectedMoverTab = MarketMoverTab.TOP_GAINERS),
        )
        assertEquals(listOf("ALPHA", "GAMMA", "BETA"), gainers.map { it.ticker })

        val losers = MarketWrapViewModel.computeFilteredStocks(
            base.copy(selectedMoverTab = MarketMoverTab.TOP_LOSERS),
        )
        assertEquals(listOf("BETA", "GAMMA", "ALPHA"), losers.map { it.ticker })

        val shockers = MarketWrapViewModel.computeFilteredStocks(
            base.copy(selectedMoverTab = MarketMoverTab.VOLUME_SHOCKERS),
        )
        assertEquals(listOf("BETA", "GAMMA", "ALPHA"), shockers.map { it.ticker })

        val topVolume = MarketWrapViewModel.computeFilteredStocks(
            base.copy(selectedMoverTab = MarketMoverTab.TOP_BY_VOLUME),
        )
        assertEquals(listOf("BETA", "ALPHA", "GAMMA"), topVolume.map { it.ticker })

        val nearHigh = MarketWrapViewModel.computeFilteredStocks(
            base.copy(selectedMoverTab = MarketMoverTab.NEAR_52W_HIGH),
        )
        assertEquals(listOf("GAMMA", "ALPHA", "BETA"), nearHigh.map { it.ticker })

        val nearLow = MarketWrapViewModel.computeFilteredStocks(
            base.copy(selectedMoverTab = MarketMoverTab.NEAR_52W_LOW),
        )
        assertEquals(listOf("BETA", "GAMMA", "ALPHA"), nearLow.map { it.ticker })

        val next50Only = MarketWrapViewModel.computeFilteredStocks(
            base.copy(selectedUniverse = MarketUniverseFilter.NEXT_50),
        )
        assertEquals(listOf("BETA"), next50Only.map { it.ticker })

        val sectorSearch = MarketWrapViewModel.computeFilteredStocks(
            base.copy(selectedSector = "IT", searchQuery = "gam"),
        )
        assertEquals(listOf("GAMMA"), sectorSearch.map { it.ticker })
    }

    @Test
    fun `renders market wrap sections toggles history highlights and switches mover tabs on 360dp phone`() {
        val snap = sampleSnapshot()
        var uiState by mutableStateOf(
            MarketWrapUiState(
                isLoading = false,
                snapshot = snap,
                availableSectors = listOf("Auto", "Banking & Finance", "IT"),
                filteredStocks = MarketWrapViewModel.computeFilteredStocks(
                    MarketWrapUiState(isLoading = false, snapshot = snap),
                ),
            ),
        )

        composeRule.setContent {
            IpoPulseTheme(themePreference = ThemePreference.DARK) {
                MarketWrapScreen(
                    uiState = uiState,
                    onBack = {},
                    onRefresh = {},
                    onSelectMoverTab = { tab ->
                        val next = uiState.copy(selectedMoverTab = tab)
                        uiState = next.copy(filteredStocks = MarketWrapViewModel.computeFilteredStocks(next))
                    },
                    onSelectUniverse = { universe ->
                        val next = uiState.copy(selectedUniverse = universe)
                        uiState = next.copy(filteredStocks = MarketWrapViewModel.computeFilteredStocks(next))
                    },
                    onSelectSector = { sector ->
                        val next = uiState.copy(selectedSector = sector)
                        uiState = next.copy(filteredStocks = MarketWrapViewModel.computeFilteredStocks(next))
                    },
                    onSearchQueryChange = { q ->
                        val next = uiState.copy(searchQuery = q)
                        uiState = next.copy(filteredStocks = MarketWrapViewModel.computeFilteredStocks(next))
                    },
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("market_wrap_session_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("market_index_card_NSEI").assertIsDisplayed()
        composeRule.onNodeWithTag("market_indices_row")
            .performScrollToNode(hasTestTag("market_index_card_INDIAVIX"))
        composeRule.onNodeWithTag("market_index_card_INDIAVIX").assertIsDisplayed()
        composeRule.onNodeWithTag("fii_dii_summary_card").assertIsDisplayed()
        composeRule.onNodeWithTag("market_breadth_card").assertIsDisplayed()

        // Expand FII/DII 5-day history
        composeRule.onNodeWithTag("fii_dii_history_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fii_dii_history_list").assertIsDisplayed()

        // Expand daily highlights
        composeRule.onNodeWithTag("market_wrap_list")
            .performScrollToNode(hasTestTag("highlights_expand_toggle"))
        composeRule.onNodeWithTag("highlights_expand_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Auto stocks saw elevated trading volumes.").assertIsDisplayed()

        // Switch to Volume Shockers tab
        composeRule.onNodeWithTag("market_wrap_list")
            .performScrollToNode(hasTestTag("mover_tabs_row"))
        composeRule.onNodeWithTag("mover_tab_volume_shockers").performClick()
        composeRule.waitForIdle()
        assertTrue(uiState.filteredStocks.first().ticker == "BETA")

        // Verify sectors & macros render cleanly below movers
        composeRule.onNodeWithTag("market_wrap_list")
            .performScrollToNode(hasTestTag("market_sectors_section"))
        composeRule.onNodeWithTag("market_sectors_section").assertIsDisplayed()

        composeRule.onNodeWithTag("market_wrap_list")
            .performScrollToNode(hasTestTag("market_macros_section"))
        composeRule.onNodeWithText("USD / INR").assertIsDisplayed()
    }

    @Test
    fun `shows retry button on error state`() {
        var retried = false
        composeRule.setContent {
            IpoPulseTheme(themePreference = ThemePreference.DARK) {
                MarketWrapScreen(
                    uiState = MarketWrapUiState(
                        isLoading = false,
                        snapshot = null,
                        errorMessage = "Network timeout",
                    ),
                    onBack = {},
                    onRefresh = { retried = true },
                    onSelectMoverTab = {},
                    onSelectUniverse = {},
                    onSelectSector = {},
                    onSearchQueryChange = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("market_wrap_error").assertIsDisplayed()
        composeRule.onNodeWithTag("market_wrap_retry_button").performClick()
        assertTrue(retried)
    }
}
