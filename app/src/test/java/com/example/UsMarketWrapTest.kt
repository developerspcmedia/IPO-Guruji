package com.example

import android.content.Context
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
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.MarketBreadth
import com.example.data.model.MarketQuoteItem
import com.example.data.model.UsMarketIpoItem
import com.example.data.model.UsMarketIposBundle
import com.example.data.model.UsMarketWrapSnapshot
import com.example.data.preferences.ThemePreference
import com.example.data.repository.MarketWrapRepository
import com.example.ui.screens.UsMarketWrapScreen
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.UsMarketIpoTab
import com.example.ui.viewmodel.UsMarketWrapUiState
import com.example.ui.viewmodel.UsMarketWrapViewModel
import com.example.ui.viewmodel.UsMoverTab
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class UsMarketWrapTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleUsJson(): String = """
        {
          "sessionDate": "2026-12-24",
          "syncedAt": "2026-12-25T08:15:00+00:00",
          "usdInrRate": 92.93,
          "highlightsHtml": "<p>ignored</p>",
          "vUsa": 2,
          "benchmarks": [
            {
              "symbol": "^GSPC",
              "ticker": "GSPC",
              "name": "S&P 500",
              "close": 5998.74,
              "dayChangePct": 0.42,
              "sparkline": [5920.1, 5940.5, 5955.0, 5962.3, 5970.8, 5985.2, 5998.74]
            },
            {
              "symbol": "^IXIC",
              "ticker": "IXIC",
              "name": "Nasdaq Composite",
              "close": 19764.89,
              "dayChangePct": 0.78,
              "sparkline": [19410.0, 19490.2, 19530.4, 19610.8, 19680.0, 19710.1, 19764.89]
            },
            {
              "symbol": "^DJI",
              "ticker": "DJI",
              "name": "Dow Jones",
              "close": 43297.03,
              "dayChangePct": -0.18,
              "sparkline": [43480.0, 43420.1, 43390.5, 43375.0, 43350.2, 43310.8, 43297.03]
            }
          ],
          "vix": {
            "symbol": "^VIX",
            "ticker": "VIX",
            "name": "CBOE VIX",
            "close": 14.22,
            "dayChangePct": -3.15
          },
          "breadth": {
            "advances": 68,
            "declines": 31,
            "unchanged": 1,
            "total": 100
          },
          "highlights": [
            "Mega-cap tech led Nasdaq higher on easing Treasury yields.",
            "Energy &amp; Materials lagged alongside softer crude."
          ],
          "macros": [
            { "symbol": "^TNX", "ticker": "TNX", "name": "USA 10Y Yield", "close": 5.03, "dayChangePct": -0.62 },
            { "symbol": "DX-Y.NYB", "ticker": "DXY", "name": "USA Dollar (DXY)", "close": 107.85, "dayChangePct": 0.12 },
            { "symbol": "INR=X", "ticker": "INR", "name": "USD / INR", "unit": "₹", "close": 92.93, "dayChangePct": 0.08 }
          ],
          "sectors": [
            { "symbol": "XLK", "ticker": "XLK", "name": "Technology (XLK)", "close": 238.4, "dayChangePct": 1.24 },
            { "symbol": "XLF", "ticker": "XLF", "name": "Financials (XLF)", "close": 49.1, "dayChangePct": -0.35 }
          ],
          "topGainers": [
            { "symbol": "NVDA", "ticker": "NVDA", "name": "NVIDIA Corp", "close": 141.2, "dayChangePct": 3.45, "weekChangePct": 6.12, "turnoverUsdM": 16570.0, "turnoverUsdLabel": "$16.57B" }
          ],
          "mostActive": [
            { "symbol": "AAPL", "ticker": "AAPL", "name": "Apple Inc", "close": 255.8, "dayChangePct": 0.55, "weekChangePct": 1.80, "turnoverUsdM": 9210.0, "turnoverUsdLabel": "$9.21B" }
          ],
          "usIpos": {
            "upcoming": [],
            "priced": [
              {
                "dealId": "101",
                "companyName": "Apex Cloud &amp; AI Corp",
                "symbol": "APXC",
                "exchange": "NASDAQ",
                "priceRange": "$18.00-$20.00",
                "currentPrice": "$24.50",
                "returnPct": 22.5,
                "returnLabel": "22.5%",
                "date": "2026-12-20",
                "status": "priced"
              }
            ],
            "filed": [
              {
                "dealId": "202",
                "companyName": "Nova Robotics Inc",
                "symbol": "NVRT",
                "exchange": "NYSE",
                "priceRange": "$14.00-$16.00",
                "currentPrice": "",
                "returnPct": null,
                "returnLabel": "",
                "date": "2026-12-18",
                "status": "filed"
              }
            ]
          }
        }
    """.trimIndent()

    private fun sampleIndiaJson(): String = """
        {
          "sessionDate": "2026-12-24",
          "syncedAt": "2026-12-25T08:05:00+00:00",
          "benchmarks": [
            { "symbol": "^NSEI", "ticker": "NSEI", "name": "NIFTY 50", "close": 25280.4, "dayChangePct": -0.96 }
          ],
          "breadth": { "advances": 40, "declines": 60, "unchanged": 0, "total": 100 }
        }
    """.trimIndent()

    private fun mockHttpClient(responses: Map<String, String>): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val url = chain.request().url.toString()
                val body = responses[url] ?: "{}"
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(if (responses.containsKey(url)) 200 else 404)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

    @Test
    fun `parses us-market-wrap json ignoring unknown keys and preserving usIpos`() {
        val snapshot = MarketWrapRepository.parseUsMarketWrapJson(sampleUsJson())
        assertEquals("2026-12-24", snapshot.sessionDate)
        assertEquals(92.93, snapshot.usdInrRate, 0.001)
        assertEquals(3, snapshot.benchmarks.size)
        assertEquals("CBOE VIX", snapshot.vix?.name)
        assertEquals("$16.57B", snapshot.topGainers.first().turnoverUsdLabel)
        assertEquals("$9.21B", snapshot.mostActive.first().turnoverUsdLabel)
        assertTrue(snapshot.usIpos.upcoming.isEmpty())
        assertEquals(1, snapshot.usIpos.priced.size)
        assertEquals("APXC", snapshot.usIpos.priced.first().symbol)
        assertEquals(1, snapshot.usIpos.filed.size)
    }

    @Test
    fun `sharedPreferences cache-first persists snapshots with 15-min freshness window`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("ipo_guruji_market_wrap_cache", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        var nowMs = 1_000_000L
        val client = mockHttpClient(
            mapOf(
                MarketWrapRepository.MARKET_WRAP_ENDPOINT to sampleIndiaJson(),
                MarketWrapRepository.US_MARKET_WRAP_ENDPOINT to sampleUsJson(),
            ),
        )
        val repo1 = MarketWrapRepository(
            context = context,
            httpClient = client,
            cacheTtlMs = MarketWrapRepository.DEFAULT_CACHE_TTL_MS,
            clockMs = { nowMs },
        )

        assertFalse(repo1.isIndiaCacheFresh(nowMs))
        assertFalse(repo1.isUsCacheFresh(nowMs))

        repo1.prefetchAll()
        assertTrue(repo1.isIndiaCacheFresh(nowMs))
        assertTrue(repo1.isUsCacheFresh(nowMs))

        // Fresh repository instance hydrates immediately from SharedPreferences (<50ms)
        val repo2 = MarketWrapRepository(
            context = context,
            httpClient = mockHttpClient(emptyMap()),
            cacheTtlMs = MarketWrapRepository.DEFAULT_CACHE_TTL_MS,
            clockMs = { nowMs + 60_000L },
        )
        assertNotNull(repo2.getCachedSnapshot())
        assertNotNull(repo2.getCachedUsSnapshot())
        assertTrue(repo2.isIndiaCacheFresh(nowMs + 60_000L))
        assertTrue(repo2.isUsCacheFresh(nowMs + 60_000L))

        // After 15 minutes + 1ms, cache becomes stale while still returning cached data
        val staleTime = nowMs + MarketWrapRepository.DEFAULT_CACHE_TTL_MS + 1L
        assertFalse(repo2.isIndiaCacheFresh(staleTime))
        assertFalse(repo2.isUsCacheFresh(staleTime))
        assertEquals("2026-12-24", repo2.getCachedUsSnapshot()?.sessionDate)
    }

    @Test
    fun `resolveDefaultIpoTab and resolveUsdInrRate follow fallback rules`() {
        val pricedOnly = UsMarketWrapSnapshot(
            sessionDate = "2026-12-24",
            usdInrRate = 92.93,
            usIpos = UsMarketIposBundle(
                priced = listOf(UsMarketIpoItem(dealId = "1", companyName = "A")),
                filed = listOf(UsMarketIpoItem(dealId = "2", companyName = "B")),
            ),
        )
        assertEquals(UsMarketIpoTab.PRICED, UsMarketWrapViewModel.resolveDefaultIpoTab(pricedOnly))
        assertEquals(92.93, UsMarketWrapViewModel.resolveUsdInrRate(pricedOnly), 0.001)

        val withUpcoming = pricedOnly.copy(
            usIpos = pricedOnly.usIpos.copy(
                upcoming = listOf(UsMarketIpoItem(dealId = "3", companyName = "C")),
            ),
        )
        assertEquals(UsMarketIpoTab.UPCOMING, UsMarketWrapViewModel.resolveDefaultIpoTab(withUpcoming))

        val filedOnly = UsMarketWrapSnapshot(
            sessionDate = "2026-12-24",
            macros = listOf(MarketQuoteItem(symbol = "INR=X", name = "USD / INR", close = 91.5)),
            usIpos = UsMarketIposBundle(
                filed = listOf(UsMarketIpoItem(dealId = "4", companyName = "D")),
            ),
        )
        assertEquals(UsMarketIpoTab.FILED, UsMarketWrapViewModel.resolveDefaultIpoTab(filedOnly))
        assertEquals(91.5, UsMarketWrapViewModel.resolveUsdInrRate(filedOnly), 0.001)

        val emptyRate = UsMarketWrapSnapshot(sessionDate = "2026-12-24")
        assertEquals(
            UsMarketWrapViewModel.FALLBACK_USD_INR_RATE,
            UsMarketWrapViewModel.resolveUsdInrRate(emptyRate),
            0.001,
        )
    }

    @Test
    fun `renders USA Market Wrap sections switches mover and ipo tabs on 360dp phone`() {
        val snapshot = MarketWrapRepository.parseUsMarketWrapJson(sampleUsJson())
        var uiState by mutableStateOf(
            UsMarketWrapUiState(
                isLoading = false,
                snapshot = snapshot,
                selectedMoverTab = UsMoverTab.TOP_GAINERS,
                selectedIpoTab = UsMarketIpoTab.PRICED,
                activeMovers = UsMarketWrapViewModel.resolveMovers(snapshot, UsMoverTab.TOP_GAINERS),
                activeIpos = UsMarketWrapViewModel.resolveIpos(snapshot, UsMarketIpoTab.PRICED),
                usdInrRate = snapshot.usdInrRate,
            ),
        )

        composeRule.setContent {
            IpoPulseTheme(themePreference = ThemePreference.DARK) {
                UsMarketWrapScreen(
                    uiState = uiState,
                    onOpenMenu = {},
                    onRefresh = {},
                    onSelectMoverTab = { tab ->
                        uiState = uiState.copy(
                            selectedMoverTab = tab,
                            activeMovers = UsMarketWrapViewModel.resolveMovers(snapshot, tab),
                        )
                    },
                    onSelectIpoTab = { tab ->
                        uiState = uiState.copy(
                            selectedIpoTab = tab,
                            activeIpos = UsMarketWrapViewModel.resolveIpos(snapshot, tab),
                        )
                    },
                )
            }
        }

        composeRule.waitForIdle()
        // 1. Hero Pulse 2x2 Grid
        composeRule.onNodeWithTag("us_hero_card_GSPC").assertIsDisplayed()
        composeRule.onNodeWithTag("us_hero_card_IXIC").assertIsDisplayed()
        composeRule.onNodeWithTag("us_hero_card_DJI").assertIsDisplayed()
        composeRule.onNodeWithTag("us_hero_card_breadth_vix").assertIsDisplayed()

        // 2. Recap & Breadth Bar + HTML entity decoded
        composeRule.onNodeWithTag("us_wrap_list")
            .performScrollToNode(hasTestTag("us_recap_breadth_card"))
        composeRule.onNodeWithText("Energy & Materials lagged alongside softer crude.").assertIsDisplayed()

        // 3. USA Rates & Macros with % suffix on 10Y Yield
        composeRule.onNodeWithTag("us_wrap_list")
            .performScrollToNode(hasTestTag("us_rates_macros_section"))
        composeRule.onNodeWithText("5.03%").assertIsDisplayed()

        // 4. USA Top Movers tab switch -> $ Most Active
        composeRule.onNodeWithTag("us_wrap_list")
            .performScrollToNode(hasTestTag("us_mover_tabs_row"))
        composeRule.onNodeWithTag("us_mover_tab_most_active").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("us_wrap_list")
            .performScrollToNode(hasTestTag("us_mover_row_AAPL"))
        composeRule.onNodeWithTag("us_mover_row_AAPL").assertIsDisplayed()

        // 5. Sector ETFs
        composeRule.onNodeWithTag("us_wrap_list")
            .performScrollToNode(hasTestTag("us_sector_etfs_section"))
        composeRule.onNodeWithText("Technology (XLK)").assertIsDisplayed()

        // 6. USA IPOs with decoded name & switch to S-1 Filings
        composeRule.onNodeWithTag("us_wrap_list")
            .performScrollToNode(hasTestTag("us_wrap_ipo_card_APXC"))
        composeRule.onNodeWithText("Apex Cloud & AI Corp").assertIsDisplayed()
        composeRule.onNodeWithTag("us_wrap_list")
            .performScrollToNode(hasTestTag("us_wrap_ipo_tabs_row"))
        composeRule.onNodeWithTag("us_wrap_ipo_tab_filed").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("us_wrap_list")
            .performScrollToNode(hasTestTag("us_wrap_ipo_card_NVRT"))
        composeRule.onNodeWithText("Nova Robotics Inc").assertIsDisplayed()
    }
}
