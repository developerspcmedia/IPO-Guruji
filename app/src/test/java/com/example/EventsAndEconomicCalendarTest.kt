package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.model.EconomicCalendarResponse
import com.example.data.model.EconomicEventItem
import com.example.data.model.EconomicImpact
import com.example.data.model.IndiaMarketPhase
import com.example.data.model.IndiaMarketStatus
import com.example.data.model.StockDayKey
import com.example.data.model.StockEventItem
import com.example.data.model.StockEventType
import com.example.data.model.StockEventsResponse
import java.util.Calendar
import java.util.TimeZone
import com.example.data.repository.EconomicCalendarRepository
import com.example.data.repository.StockEventsRepository
import com.example.ui.screens.EconomicCalendarScreen
import com.example.ui.screens.EventsTodayScreen
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.EconomicCalendarFilter
import com.example.ui.viewmodel.EconomicCalendarViewModel
import com.example.ui.viewmodel.EventsTodayViewModel
import kotlinx.coroutines.runBlocking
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
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EventsAndEconomicCalendarTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleEconomicJson = """
        {
          "syncedAt": "2026-12-31T02:00:00+00:00",
          "events": [
            {
              "id": "econ-us-late",
              "date": "2026-12-31",
              "timeIst": "7:00 PM IST",
              "sortTs": 1798723800,
              "country": "US",
              "countryNm": "USA",
              "currency": "USD",
              "title": "Initial Jobless Claims",
              "impact": "high",
              "actual": "210K",
              "expected": "220K",
              "previous": "225K",
              "better": true,
              "period": "Wk Dec 26",
              "impacted": ["NIFTY IT", "USD/INR"],
              "note": "Weekly unemployment claims gauge US labor tightness."
            },
            {
              "id": "econ-jp-early",
              "date": "2026-12-31",
              "timeIst": "5:20 AM IST",
              "sortTs": 1798674600,
              "country": "JP",
              "countryNm": "JP",
              "currency": "JPY",
              "title": "Industrial Production YoY",
              "impact": "medium",
              "actual": "",
              "expected": "1.2%",
              "previous": "1.0%",
              "better": null,
              "period": "Nov",
              "impacted": ["Autos"],
              "note": "Measures factory output trend."
            },
            {
              "id": "econ-in-past",
              "date": "2026-12-29",
              "timeIst": "5:30 PM IST",
              "sortTs": 1798545600,
              "country": "IN",
              "countryNm": "India",
              "currency": "INR",
              "title": "Fiscal Deficit",
              "impact": "high",
              "actual": "₹8.5L Cr",
              "expected": "₹8.2L Cr",
              "previous": "₹7.9L Cr",
              "better": false,
              "period": "Apr-Nov",
              "impacted": ["NIFTY Bank", "G-Sec"],
              "note": "Cumulative government fiscal balance."
            },
            {
              "id": "econ-in-next",
              "date": "2027-01-02",
              "timeIst": "",
              "sortTs": 1798860000,
              "country": "IN",
              "countryNm": "India",
              "currency": "INR",
              "title": "Manufacturing PMI",
              "impact": "low",
              "actual": "",
              "expected": "",
              "previous": "",
              "better": null,
              "period": "",
              "impacted": ["NIFTY"],
              "note": ""
            }
          ]
        }
    """.trimIndent()

    private fun fakeClient(jsonBody: String, counter: AtomicInteger): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(
                Interceptor { chain ->
                    counter.incrementAndGet()
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(jsonBody.toResponseBody("application/json".toMediaType()))
                        .build()
                },
            )
            .build()

    @Test
    fun economicJson_parsesReadableCountryNameFlagsAndSorting() {
        val parsed = EconomicCalendarRepository.parseEconomicCalendarJson(sampleEconomicJson)
        assertEquals(4, parsed.events.size)

        // Sorted by date then sortTs ascending: past IN -> early JP -> late US -> next IN
        assertEquals("econ-in-past", parsed.events[0].id)
        assertEquals("econ-jp-early", parsed.events[1].id)
        assertEquals("econ-us-late", parsed.events[2].id)
        assertEquals("econ-in-next", parsed.events[3].id)

        // Bare "JP" countryNm must resolve to "Japan" (never raw "JP")
        val japan = parsed.events[1]
        assertEquals("Japan", japan.displayCountryName)
        assertEquals("🇯🇵", japan.flagEmoji)
        assertEquals(EconomicImpact.MEDIUM, japan.impactLevel)

        // Better boolean & All Day fallback
        assertEquals(true, parsed.events[2].better)
        assertEquals(false, parsed.events[0].better)
        assertEquals("All Day", parsed.events[3].displayTimeIst)
        assertFalse(parsed.events[3].hasValues)
        assertTrue(parsed.events[2].hasValues)
    }

    @Test
    fun stockEventsRepository_supportsAgmEventType() {
        val json = """
            {
              "syncedAt": "2026-12-31T02:00:00+00:00",
              "events": [
                {
                  "id": "agm-1",
                  "date": "2026-12-31",
                  "region": "IN",
                  "type": "agm",
                  "badge": "AGM",
                  "company": "Zenith Motors Ltd.",
                  "ticker": "ZENITH",
                  "exchange": "NSE",
                  "ltp": "₹420.00",
                  "detail": "Annual Meet",
                  "sub": "FY26 AGM"
                }
              ]
            }
        """.trimIndent()
        val parsed = StockEventsRepository.parseStockEventsJson(json)
        assertEquals(1, parsed.events.size)
        assertEquals(StockEventType.AGM, parsed.events.first().eventType)
    }

    @Test
    fun economicCalendarRepository_reusesSixHourCacheUntilForceRefresh() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val hits = AtomicInteger(0)
        var nowMs = 1_800_000_000_000L
        val repo = EconomicCalendarRepository(
            context = context,
            httpClient = fakeClient(sampleEconomicJson, hits),
            clockMs = { nowMs },
        )

        val first = repo.fetchEconomicCalendar(forceRefresh = false)
        assertTrue(first.isSuccess)
        assertEquals(1, hits.get())

        // Within 6 hours -> served from cache
        nowMs += 3L * 60L * 60L * 1000L
        val second = repo.fetchEconomicCalendar(forceRefresh = false)
        assertTrue(second.isSuccess)
        assertEquals(1, hits.get())

        // Manual refresh bypasses TTL
        val forced = repo.fetchEconomicCalendar(forceRefresh = true)
        assertTrue(forced.isSuccess)
        assertEquals(2, hits.get())
    }

    @Test
    fun eventsTodayViewModel_filtersStrictlyToTodayIst() {
        val today = StockDayKey(2026, 12, 31)
        val stockResp = StockEventsResponse(
            syncedAt = "2026-12-31T02:00:00+00:00",
            events = listOf(
                StockEventItem(id = "s-today", date = "2026-12-31", type = "dividend", company = "TCS Ltd"),
                StockEventItem(id = "s-tmr", date = "2027-01-01", type = "agm", company = "Infosys Ltd"),
            ),
        )
        val econResp = EconomicCalendarRepository.parseEconomicCalendarJson(sampleEconomicJson)

        val state = EventsTodayViewModel.buildUiState(
            todayIst = today,
            stockResponse = stockResp,
            economicResponse = econResp,
        )

        assertEquals("2026-12-31", state.todayIstYmd)
        assertTrue(state.todayDateChip.contains("31 Dec"))
        assertTrue(state.todayDateChip.contains("IST"))
        assertEquals(listOf("s-today"), state.todayStockEvents.map { it.id })
        // Sorted by sortTs ascending
        assertEquals(listOf("econ-jp-early", "econ-us-late"), state.todayEconomicEvents.map { it.id })
    }

    @Test
    fun economicCalendarViewModel_filtersByImpactCountryDateAndSearch() {
        val today = StockDayKey(2026, 12, 31)
        val econResp = EconomicCalendarRepository.parseEconomicCalendarJson(sampleEconomicJson)

        val upcoming = EconomicCalendarViewModel.buildUiState(
            response = econResp,
            todayIst = today,
            searchQuery = "",
            selectedFilter = EconomicCalendarFilter.ALL,
            todayAndUpcomingOnly = true,
        )
        assertEquals(3, upcoming.totalMatchingEvents)

        val allHigh = EconomicCalendarViewModel.buildUiState(
            response = econResp,
            todayIst = today,
            searchQuery = "",
            selectedFilter = EconomicCalendarFilter.HIGH_IMPACT,
            todayAndUpcomingOnly = false,
        )
        assertEquals(2, allHigh.totalMatchingEvents)

        val usaOnly = EconomicCalendarViewModel.buildUiState(
            response = econResp,
            todayIst = today,
            searchQuery = "",
            selectedFilter = EconomicCalendarFilter.USA,
            todayAndUpcomingOnly = false,
        )
        assertEquals(1, usaOnly.totalMatchingEvents)
        assertEquals("Initial Jobless Claims", usaOnly.groupedEvents.first().events.first().title)

        val indiaSearch = EconomicCalendarViewModel.buildUiState(
            response = econResp,
            todayIst = today,
            searchQuery = "NIFTY Bank",
            selectedFilter = EconomicCalendarFilter.INDIA,
            todayAndUpcomingOnly = false,
        )
        assertEquals(1, indiaSearch.totalMatchingEvents)
        assertEquals("Fiscal Deficit", indiaSearch.groupedEvents.first().events.first().title)
    }

    @Test
    fun eventsTodayScreen_rendersBothSectionsAndEmptyStatesAndButtons() {
        val emptyState = EventsTodayViewModel.buildUiState(
            todayIst = StockDayKey(2026, 12, 31),
            stockResponse = StockEventsResponse(),
            economicResponse = EconomicCalendarResponse(),
        )
        composeRule.setContent {
            IpoPulseTheme {
                EventsTodayScreen(
                    uiState = emptyState,
                    onRefresh = {},
                    onOpenFullStockEvents = {},
                    onOpenFullEconomicCalendar = {},
                )
            }
        }

        composeRule.onNodeWithTag("events_menu_drawer_button").assertIsDisplayed()
        composeRule.onNodeWithText("Today's Events").assertIsDisplayed()
        composeRule.onNodeWithTag("events_today_date_chip").assertIsDisplayed()
        composeRule.onNodeWithText("India Stock Market Events Today").assertIsDisplayed()
        composeRule.onNodeWithTag("events_today_stock_empty").assertIsDisplayed()
        composeRule.onNodeWithTag("see_full_stock_events_button").assertIsDisplayed()
        composeRule.onNodeWithText("Economic Calendar Today").assertIsDisplayed()
        composeRule.onNodeWithTag("events_today_list")
            .performScrollToNode(hasTestTag("events_today_econ_empty"))
        composeRule.onNodeWithTag("events_today_econ_empty").assertIsDisplayed()
        composeRule.onNodeWithTag("events_today_list")
            .performScrollToNode(hasTestTag("see_full_economic_calendar_button"))
        composeRule.onNodeWithTag("see_full_economic_calendar_button").assertIsDisplayed()
    }

    @Test
    fun economicCalendarScreen_rendersTodayBadgeValuesAndSectorChips() {
        val econResp = EconomicCalendarRepository.parseEconomicCalendarJson(sampleEconomicJson)
        val uiState = EconomicCalendarViewModel.buildUiState(
            response = econResp,
            todayIst = StockDayKey(2026, 12, 31),
            searchQuery = "",
            selectedFilter = EconomicCalendarFilter.ALL,
            todayAndUpcomingOnly = true,
        )

        composeRule.setContent {
            IpoPulseTheme {
                EconomicCalendarScreen(
                    uiState = uiState,
                    onBack = {},
                    onRefresh = {},
                    onSearchQueryChange = {},
                    onSelectFilter = {},
                    onToggleDateMode = {},
                    onShowAllDates = {},
                    onResetFilters = {},
                )
            }
        }

        composeRule.onNodeWithText("Economic Calendar").assertIsDisplayed()
        composeRule.onNodeWithTag("economic_chip_high").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("economic_chip_india").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("economic_chip_usa").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Today").assertIsDisplayed()
        composeRule.onNodeWithTag("economic_calendar_list")
            .performScrollToNode(hasText("Initial Jobless Claims (Wk Dec 26)"))
        composeRule.onNodeWithText("Initial Jobless Claims (Wk Dec 26)").assertIsDisplayed()
        composeRule.onNodeWithText("NIFTY IT").assertIsDisplayed()
    }

    @Test
    fun eventsTodayScreen_compactCardsSegmentedBarAndDetailSheet() {
        val stockResp = StockEventsResponse(
            syncedAt = "2026-12-31T02:00:00+00:00",
            events = listOf(
                StockEventItem(
                    id = "s-div-1",
                    date = "2026-12-31",
                    type = "dividend",
                    badge = "Dividend-Ex date",
                    company = "Can Fin Homes Ltd.",
                    ticker = "CANFINHOME",
                    exchange = "NSE",
                    ltp = "₹747.60",
                    detail = "₹8.50 per share",
                    sub = "BSE/NSE Schedule",
                ),
            ),
        )
        val econResp = EconomicCalendarResponse(
            syncedAt = "2026-12-31T02:00:00+00:00",
            events = listOf(
                EconomicEventItem(
                    id = "e-macro-1",
                    date = "2026-12-31",
                    timeIst = "7:00 PM IST",
                    sortTs = 1798723800,
                    country = "US",
                    countryNm = "USA",
                    currency = "USD",
                    title = "US Non-Farm Payrolls",
                    impact = "high",
                    actual = "210K",
                    expected = "200K",
                    previous = "190K",
                    better = true,
                    period = "Dec",
                    impacted = listOf("NIFTY", "BANKNIFTY", "NIFTY IT", "USD/INR"),
                    note = "Full detailed macro note paragraph hidden on compact card.",
                ),
            ),
        )
        val state = EventsTodayViewModel.buildUiState(
            todayIst = StockDayKey(2026, 12, 31),
            stockResponse = stockResp,
            economicResponse = econResp,
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = true) {
                EventsTodayScreen(
                    uiState = state,
                    onRefresh = {},
                    onOpenFullStockEvents = {},
                    onOpenFullEconomicCalendar = {},
                )
            }
        }

        // Compact header & segmented jump bar
        composeRule.onNodeWithText("1 Stocks · 1 Macro").assertIsDisplayed()
        composeRule.onNodeWithTag("events_today_segmented_bar").assertIsDisplayed()

        // Compact stock card shortens "per share" to "/sh" and hides noisy "BSE/NSE Schedule"
        composeRule.onNodeWithText("₹8.50/sh").assertIsDisplayed()
        composeRule.onNodeWithText("BSE/NSE Schedule").assertDoesNotExist()

        // Switch segment to Macro only
        composeRule.onNodeWithTag("events_segment_macro").performClick()
        composeRule.onNodeWithText("India Stock Market Events Today").assertDoesNotExist()
        composeRule.onNodeWithText("US Non-Farm Payrolls").assertIsDisplayed()
        // Note hidden on compact card; +2 overflow chip shown for 4 sectors (2 visible + 2)
        composeRule.onNodeWithText("Full detailed macro note paragraph hidden on compact card.").assertDoesNotExist()
        composeRule.onNodeWithText("+2").assertIsDisplayed()

        // Tapping compact economic card opens detail ModalBottomSheet with full note & all sectors
        composeRule.onNodeWithTag("compact_economic_event_card_e-macro-1").performClick()
        composeRule.onNodeWithTag("economic_event_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Full detailed macro note paragraph hidden on compact card.").assertIsDisplayed()
        composeRule.onNodeWithText("USD/INR").assertIsDisplayed()
    }

    @Test
    fun indiaMarketStatus_classifiesIstSessionsAndWeekendsAccurately() {
        fun istEpoch(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
            Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply {
                clear()
                set(year, month - 1, day, hour, minute, 0)
            }.timeInMillis

        // Thursday 2026-12-31
        assertEquals(IndiaMarketPhase.CLOSED, IndiaMarketStatus.current(istEpoch(2026, 12, 31, 8, 13)))
        assertEquals("PREV CLOSE", IndiaMarketStatus.current(istEpoch(2026, 12, 31, 8, 13)).badgeLabel)
        assertEquals(IndiaMarketPhase.PRE_OPEN, IndiaMarketStatus.current(istEpoch(2026, 12, 31, 9, 0)))
        assertEquals(IndiaMarketPhase.PRE_OPEN, IndiaMarketStatus.current(istEpoch(2026, 12, 31, 9, 14)))
        assertEquals(IndiaMarketPhase.LIVE, IndiaMarketStatus.current(istEpoch(2026, 12, 31, 9, 15)))
        assertEquals(IndiaMarketPhase.LIVE, IndiaMarketStatus.current(istEpoch(2026, 12, 31, 15, 30)))
        assertEquals(IndiaMarketPhase.EOD_RECAP, IndiaMarketStatus.current(istEpoch(2026, 12, 31, 15, 31)))
        assertEquals(IndiaMarketPhase.EOD_RECAP, IndiaMarketStatus.current(istEpoch(2026, 12, 31, 22, 0)))

        // Saturday 2027-01-02 & Sunday 2027-01-03 during trading hours -> CLOSED
        assertEquals(IndiaMarketPhase.CLOSED, IndiaMarketStatus.current(istEpoch(2027, 1, 2, 11, 30)))
        assertEquals(IndiaMarketPhase.CLOSED, IndiaMarketStatus.current(istEpoch(2027, 1, 3, 11, 30)))
    }
}
