package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.data.model.StockDayKey
import com.example.data.model.StockEventDateUtils
import com.example.data.model.StockEventItem
import com.example.data.model.StockEventType
import com.example.data.repository.StockEventsRepository
import com.example.ui.screens.StockEventsScreen
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.StockEventsViewModel
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StockEventsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleJson = """
        {
          "syncedAt": "2026-12-29T14:34:50+00:00",
          "events": [
            {
              "id": "evt-div-1",
              "date": "2026-12-29",
              "region": "IN",
              "type": "dividend",
              "badge": "Dividend-Ex date",
              "company": "Can Fin Homes Ltd.",
              "ticker": "CANFINHOME",
              "exchange": "NSE",
              "ltp": "₹747.60",
              "detail": "₹8.50 per share",
              "sub": "Rs.8.5 per share(425%)Interim Dividend",
              "url": "",
              "logoUrl": "https://ipoguruji.org/wp-content/uploads/stock-logos/can-fin-homes.webp"
            },
            {
              "id": "evt-split-2",
              "date": "2026-12-30",
              "region": "IN",
              "type": "split",
              "badge": "Stock Split",
              "company": "Alpha Precision Ltd",
              "ticker": "ALPHAPREC",
              "exchange": "BSE",
              "ltp": "",
              "detail": "Ratio 10:2",
              "sub": "Face value ₹10 to ₹2",
              "url": "https://example.com/notice",
              "logoUrl": ""
            },
            {
              "id": "evt-bonus-3",
              "date": "2027-01-25",
              "region": "IN",
              "type": "bonus",
              "badge": "Bonus Issue",
              "company": "Future Growth Corp",
              "ticker": "FUTGROW",
              "exchange": "NSE",
              "ltp": "₹1,240.00",
              "detail": "Ratio 1:1",
              "sub": "Record date announced",
              "url": "",
              "logoUrl": ""
            },
            {
              "id": "evt-ignored-ipo",
              "date": "2026-12-29",
              "region": "IN",
              "type": "buyback",
              "badge": "Buyback",
              "company": "Ignored Buyback Ltd",
              "ticker": "IGN",
              "exchange": "NSE",
              "ltp": "₹100",
              "detail": "Ignored",
              "sub": "",
              "url": "",
              "logoUrl": ""
            }
          ]
        }
    """.trimIndent()

    @Test
    fun `parseStockEventsJson filters strictly to 5 event types and formats CMP without duplicate rupee`() {
        val parsed = StockEventsRepository.parseStockEventsJson(sampleJson)
        assertEquals(3, parsed.events.size)

        val dividend = parsed.events.first { it.id == "evt-div-1" }
        assertEquals(StockEventType.DIVIDEND, dividend.eventType)
        assertEquals("CMP ₹747.60", dividend.formattedCmp)
        assertEquals("NSE · CANFINHOME · CMP ₹747.60", dividend.metaLine)
        assertFalse(dividend.metaLine.contains("₹₹"))

        val split = parsed.events.first { it.id == "evt-split-2" }
        assertEquals("", split.formattedCmp)
        assertEquals("BSE · ALPHAPREC", split.metaLine)
    }

    @Test
    fun `date utils format IST headers, 15-day range, Today Tomorrow badges, and syncedAt`() {
        val today = StockDayKey(2026, 12, 29)
        val tomorrow = StockDayKey(2026, 12, 30)
        val end = today.plusDays(15)

        assertEquals(StockDayKey(2027, 1, 13), end)
        assertEquals("29 Dec - 13 Jan", StockEventDateUtils.formatRangeLabel(today, end))
        assertEquals("29 Dec, Tue", today.formatDayHeader())
        assertEquals("Today", StockEventDateUtils.relativeDayBadge(today, today))
        assertEquals("Tomorrow", StockEventDateUtils.relativeDayBadge(tomorrow, today))
        assertNull(StockEventDateUtils.relativeDayBadge(end, today))

        // 14:34:50 UTC == 20:04:50 IST (8:04 PM IST)
        val updatedLabel = StockEventDateUtils.formatUpdatedIst("2026-12-29T14:34:50+00:00")
        assertEquals("Updated 29 Dec, 8:04 PM IST", updatedLabel)

        assertEquals("CF", StockEventDateUtils.monogramInitials("Can Fin Homes Ltd.", "CANFINHOME"))
        assertEquals("AL", StockEventDateUtils.monogramInitials("", "ALPHAPREC"))
    }

    @Test
    fun `6-hour SharedPreferences cache skips network when fresh and refreshes on forceRefresh or expiry`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("ipo_guruji_stock_events_cache", 0).edit().clear().commit()

        var nowMs = 1_800_000_000_000L
        val calls = AtomicInteger(0)
        var failNext = false

        val fakeClient = OkHttpClient.Builder()
            .addInterceptor(
                Interceptor { chain ->
                    calls.incrementAndGet()
                    if (failNext) {
                        throw IOException("Offline")
                    }
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(sampleJson.toResponseBody("application/json".toMediaType()))
                        .build()
                },
            )
            .build()

        val repo = StockEventsRepository(
            context = context,
            httpClient = fakeClient,
            clockMs = { nowMs },
        )

        // 1. Initial fetch hits network and caches
        assertTrue(repo.fetchStockEvents(forceRefresh = false).isSuccess)
        assertEquals(1, calls.get())
        assertTrue(repo.isCacheFresh(nowMs))

        // 2. Within 6 hours skips network
        nowMs += 3L * 60L * 60L * 1000L
        assertTrue(repo.fetchStockEvents(forceRefresh = false).isSuccess)
        assertEquals(1, calls.get())

        // 3. Force refresh hits network even when fresh
        assertTrue(repo.fetchStockEvents(forceRefresh = true).isSuccess)
        assertEquals(2, calls.get())

        // 4. After 6 hours, stale cache triggers fetch; offline error preserves cached response
        nowMs += 7L * 60L * 60L * 1000L
        assertFalse(repo.isCacheFresh(nowMs))
        failNext = true
        assertTrue(repo.fetchStockEvents(forceRefresh = false).isFailure)
        assertEquals(3, calls.get())
        assertEquals(3, repo.getCachedResponse()?.events?.size)
    }

    @Test
    fun `buildUiState filters by 15-day window, All Upcoming, search query, and multi-select types`() {
        val parsed = StockEventsRepository.parseStockEventsJson(sampleJson)
        val today = StockDayKey(2026, 12, 29)

        // Default 15-day window includes Dec 29 & Dec 30, excludes Jan 25
        val defaultState = StockEventsViewModel.buildUiState(
            response = parsed,
            todayIst = today,
            windowStart = today,
            showAllUpcoming = false,
            searchQuery = "",
            selectedTypes = emptySet(),
        )
        assertEquals(2, defaultState.totalMatchingEvents)
        assertEquals(1, defaultState.typeCounts[StockEventType.DIVIDEND])
        assertEquals(1, defaultState.typeCounts[StockEventType.SPLIT])
        assertEquals(0, defaultState.typeCounts[StockEventType.BONUS])

        // All Upcoming includes Jan 25 bonus event
        val upcomingState = StockEventsViewModel.buildUiState(
            response = parsed,
            todayIst = today,
            windowStart = today,
            showAllUpcoming = true,
            searchQuery = "",
            selectedTypes = emptySet(),
        )
        assertEquals(3, upcomingState.totalMatchingEvents)
        assertEquals(1, upcomingState.typeCounts[StockEventType.BONUS])

        // Search across ticker filters live and updates counts
        val searchState = StockEventsViewModel.buildUiState(
            response = parsed,
            todayIst = today,
            windowStart = today,
            showAllUpcoming = true,
            searchQuery = "CANFINHOME",
            selectedTypes = emptySet(),
        )
        assertEquals(1, searchState.totalMatchingEvents)
        assertEquals(1, searchState.typeCounts[StockEventType.DIVIDEND])
        assertEquals(0, searchState.typeCounts[StockEventType.SPLIT])

        // Multi-select type filter shows Dividend + Bonus only
        val multiState = StockEventsViewModel.buildUiState(
            response = parsed,
            todayIst = today,
            windowStart = today,
            showAllUpcoming = true,
            searchQuery = "",
            selectedTypes = setOf(StockEventType.DIVIDEND, StockEventType.BONUS),
        )
        assertEquals(2, multiState.totalMatchingEvents)
    }

    @Test
    fun `StockEventsScreen renders date headers, event rows, counts, and empty state actions`() {
        val parsed = StockEventsRepository.parseStockEventsJson(sampleJson)
        val today = StockDayKey(2026, 12, 29)
        val populatedState = StockEventsViewModel.buildUiState(
            response = parsed,
            todayIst = today,
            windowStart = today,
            showAllUpcoming = false,
            searchQuery = "",
            selectedTypes = emptySet(),
        )

        composeRule.setContent {
            IpoPulseTheme {
                StockEventsScreen(
                    uiState = populatedState,
                    onBack = {},
                    onRefresh = {},
                    onStepWindow = {},
                    onToggleAllUpcoming = {},
                    onShowAllUpcoming = {},
                    onSearchQueryChange = {},
                    onToggleType = {},
                    onSelectAllTypes = {},
                    onResetFilters = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Stock Market Events").assertIsDisplayed()
        composeRule.onNodeWithText("Updated 29 Dec, 8:04 PM IST").assertIsDisplayed()
        composeRule.onNodeWithText("29 Dec - 13 Jan").assertIsDisplayed()
        composeRule.onNodeWithText("Dividend (1)").assertIsDisplayed()
        composeRule.onNodeWithText("29 Dec, Tue").assertIsDisplayed()
        composeRule.onNodeWithText("Today").assertIsDisplayed()
        composeRule.onNodeWithText("Can Fin Homes Ltd.").assertIsDisplayed()
        composeRule.onNodeWithText("NSE · CANFINHOME · CMP ₹747.60").assertIsDisplayed()
        composeRule.onNodeWithText("Dividend-Ex date").assertIsDisplayed()
        composeRule.onNodeWithText("₹8.50 per share").assertIsDisplayed()
    }

    @Test
    fun `StockEventsScreen shows Next 15 Days and Show All Upcoming in empty state`() {
        val today = StockDayKey(2026, 12, 29)
        val emptyState = StockEventsViewModel.buildUiState(
            response = null,
            todayIst = today,
            windowStart = today,
            showAllUpcoming = false,
            searchQuery = "",
            selectedTypes = emptySet(),
        )

        composeRule.setContent {
            IpoPulseTheme {
                StockEventsScreen(
                    uiState = emptyState,
                    onBack = {},
                    onRefresh = {},
                    onStepWindow = {},
                    onToggleAllUpcoming = {},
                    onShowAllUpcoming = {},
                    onSearchQueryChange = {},
                    onToggleType = {},
                    onSelectAllTypes = {},
                    onResetFilters = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("stock_events_empty_state").assertIsDisplayed()
        composeRule.onNodeWithText("Next 15 Days").assertIsDisplayed()
        composeRule.onNodeWithText("Show All Upcoming").assertIsDisplayed()
    }
}
