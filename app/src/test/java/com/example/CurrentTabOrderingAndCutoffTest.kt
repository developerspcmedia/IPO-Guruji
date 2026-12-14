package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import com.example.data.local.IpoSeedData
import com.example.data.model.BoardType
import com.example.data.model.IpoDateUtils
import com.example.data.model.IpoEntity
import com.example.data.model.IpoStatus
import com.example.data.model.IpoTimelineBucket
import com.example.ui.components.isIpoDateHighlightActive
import com.example.ui.screens.IpoBoardScreen
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.BoardSortMode
import com.example.ui.viewmodel.BoardTimelineTab
import com.example.ui.viewmodel.IpoBoardUiState
import com.example.widget.IpoLiveWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CurrentTabOrderingAndCutoffTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val istZone: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    private fun istTimeMs(year: Int, month: Int, day: Int, hourOfDay: Int, minute: Int): Long =
        Calendar.getInstance(istZone).apply {
            set(year, month, day, hourOfDay, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun formatOffsetIstDate(dayOffsetFromToday: Int): String {
        val cal = Calendar.getInstance(istZone).apply {
            add(Calendar.DAY_OF_MONTH, dayOffsetFromToday)
        }
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale.US).apply {
            timeZone = istZone
        }
        return fmt.format(cal.time)
    }

    private fun makeIpo(
        id: String,
        name: String,
        openDate: String,
        closeDate: String,
        listingDate: String,
        status: IpoStatus,
        sortOrder: Int,
    ): IpoEntity = IpoSeedData.createInitialCatalog().first().copy(
        id = id,
        companyName = name,
        openDate = openDate,
        closeDate = closeDate,
        allotmentDate = closeDate,
        listingDate = listingDate,
        status = status,
        sortOrder = sortOrder,
    )

    @Test
    fun `listing day at 09-30 IST keeps IPO in CURRENT and allotment phase`() {
        val listingDay0930Ist = istTimeMs(2026, Calendar.DECEMBER, 4, 9, 30)
        val ipo = makeIpo(
            id = "listing-day-morning",
            name = "Morning Listing Corp",
            openDate = "27 Nov 2026",
            closeDate = "01 Dec 2026",
            listingDate = "04 Dec 2026",
            status = IpoStatus.CLOSED,
            sortOrder = 1,
        )

        assertFalse(
            IpoDateUtils.isListingDateArrived(
                listingDate = ipo.listingDate,
                closeDate = ipo.closeDate,
                status = ipo.status,
                referenceTimeMs = listingDay0930Ist,
            ),
        )
        assertTrue(
            IpoDateUtils.isInAllotmentPhase(
                closeDate = ipo.closeDate,
                listingDate = ipo.listingDate,
                status = ipo.status,
                referenceTimeMs = listingDay0930Ist,
            ),
        )
        assertEquals(
            IpoTimelineBucket.CURRENT,
            IpoDateUtils.classifyTimelineTab(
                openDate = ipo.openDate,
                closeDate = ipo.closeDate,
                listingDate = ipo.listingDate,
                status = ipo.status,
                referenceTimeMs = listingDay0930Ist,
            ),
        )
        assertEquals(
            IpoDateUtils.CURRENT_RANK_ALLOTMENT,
            IpoDateUtils.currentTabGroupRank(ipo, listingDay0930Ist),
        )
    }

    @Test
    fun `listing day at 10-05 IST moves IPO to LISTED`() {
        val listingDay1005Ist = istTimeMs(2026, Calendar.DECEMBER, 4, 10, 5)
        val ipo = makeIpo(
            id = "listing-day-after-cutoff",
            name = "Listed After Ten Corp",
            openDate = "27 Nov 2026",
            closeDate = "01 Dec 2026",
            listingDate = "04 Dec 2026",
            status = IpoStatus.CLOSED,
            sortOrder = 1,
        )

        assertTrue(
            IpoDateUtils.isListingDateArrived(
                listingDate = ipo.listingDate,
                closeDate = ipo.closeDate,
                status = ipo.status,
                referenceTimeMs = listingDay1005Ist,
            ),
        )
        assertFalse(
            IpoDateUtils.isInAllotmentPhase(
                closeDate = ipo.closeDate,
                listingDate = ipo.listingDate,
                status = ipo.status,
                referenceTimeMs = listingDay1005Ist,
            ),
        )
        assertEquals(
            IpoTimelineBucket.LISTED,
            IpoDateUtils.classifyTimelineTab(
                openDate = ipo.openDate,
                closeDate = ipo.closeDate,
                listingDate = ipo.listingDate,
                status = ipo.status,
                referenceTimeMs = listingDay1005Ist,
            ),
        )
    }

    @Test
    fun `current tab comparator orders 2 allotment-phase IPOs before 3 open IPOs and widget reuses it`() {
        val refMs = istTimeMs(2026, Calendar.DECEMBER, 4, 9, 30)

        // 2 allotment-phase IPOs (nearest listing date first, then close date)
        val allotmentLaterList = makeIpo(
            id = "allot-later-list",
            name = "Allot Later List Ltd",
            openDate = "28 Nov 2026",
            closeDate = "01 Dec 2026",
            listingDate = "07 Dec 2026",
            status = IpoStatus.CLOSED,
            sortOrder = 1,
        )
        val allotmentNearerList = makeIpo(
            id = "allot-nearer-list",
            name = "Allot Nearer List Ltd",
            openDate = "29 Nov 2026",
            closeDate = "02 Dec 2026",
            listingDate = "04 Dec 2026", // listing day at 09:30 IST -> still in allotment!
            status = IpoStatus.CLOSED,
            sortOrder = 9,
        )

        // 3 open IPOs (closing soonest first, then sortOrder)
        val openClosesLater = makeIpo(
            id = "open-closes-later",
            name = "Open Closes Later Ltd",
            openDate = "03 Dec 2026",
            closeDate = "08 Dec 2026",
            listingDate = "11 Dec 2026",
            status = IpoStatus.LIVE,
            sortOrder = 1,
        )
        val openClosesSoonOrder2 = makeIpo(
            id = "open-soon-order-2",
            name = "Open Soon Order Two Ltd",
            openDate = "03 Dec 2026",
            closeDate = "05 Dec 2026",
            listingDate = "09 Dec 2026",
            status = IpoStatus.LIVE,
            sortOrder = 2,
        )
        val openClosesSoonOrder1 = makeIpo(
            id = "open-soon-order-1",
            name = "Open Soon Order One Ltd",
            openDate = "03 Dec 2026",
            closeDate = "05 Dec 2026",
            listingDate = "09 Dec 2026",
            status = IpoStatus.LIVE,
            sortOrder = 1,
        )

        val unsorted = listOf(
            openClosesLater,
            openClosesSoonOrder2,
            allotmentLaterList,
            openClosesSoonOrder1,
            allotmentNearerList,
        )

        val ordered = unsorted.sortedWith(IpoDateUtils.currentTabComparator(refMs))
        assertEquals(
            listOf(
                "allot-nearer-list",
                "allot-later-list",
                "open-soon-order-1",
                "open-soon-order-2",
                "open-closes-later",
            ),
            ordered.map { it.id },
        )

        // Tie-breaker inside allotment group: same listing date -> earlier close date first
        val sameListEarlierClose = allotmentLaterList.copy(
            id = "allot-same-list-earlier-close",
            closeDate = "30 Nov 2026",
            listingDate = "07 Dec 2026",
            sortOrder = 5,
        )
        val allotTieOrdered = listOf(allotmentLaterList, sameListEarlierClose)
            .sortedWith(IpoDateUtils.currentTabComparator(refMs))
        assertEquals(
            listOf("allot-same-list-earlier-close", "allot-later-list"),
            allotTieOrdered.map { it.id },
        )

        // Widget reuses the exact same comparator
        val widgetTop3 = IpoLiveWidgetProvider.selectTopWidgetIpos(unsorted, refMs)
        assertEquals(
            listOf("allot-nearer-list", "allot-later-list", "open-soon-order-1"),
            widgetTop3.map { it.id },
        )
    }

    @Test
    fun `current tab renders both group section labels when both groups are present`() {
        val allotmentIpo = makeIpo(
            id = "ui-allot",
            name = "UI Allotment Corp",
            openDate = formatOffsetIstDate(-5),
            closeDate = formatOffsetIstDate(-2),
            listingDate = formatOffsetIstDate(2),
            status = IpoStatus.CLOSED,
            sortOrder = 1,
        )
        val openIpo = makeIpo(
            id = "ui-open",
            name = "UI Open Corp",
            openDate = formatOffsetIstDate(-1),
            closeDate = formatOffsetIstDate(1),
            listingDate = formatOffsetIstDate(5),
            status = IpoStatus.LIVE,
            sortOrder = 2,
        )
        val ordered = listOf(openIpo, allotmentIpo).sortedWith(IpoDateUtils.currentTabComparator())

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoBoardScreen(
                    uiState = IpoBoardUiState(
                        allIpos = ordered,
                        filteredIpos = ordered,
                        timelineTab = BoardTimelineTab.CURRENT,
                        boardSortMode = BoardSortMode.DEFAULT,
                    ),
                    onSelectBoardFilter = {},
                    onSelectStatusFilter = {},
                    onSearchQueryChange = {},
                    onToggleSearch = {},
                    onRefresh = {},
                    onOpenRadar = {},
                    onOpenSettings = {},
                    onOpenMenu = {},
                    onIpoClick = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("current_section_allotment_label").assertIsDisplayed()
        composeRule.onNodeWithText("Allotment phase • result awaited").assertIsDisplayed()
        composeRule.onNodeWithTag("ipo_lazy_column")
            .performScrollToNode(hasTestTag("current_section_open_label"))
        composeRule.onNodeWithTag("current_section_open_label").assertIsDisplayed()
        composeRule.onNodeWithText("Bidding open").assertIsDisplayed()
    }

    @Test
    fun `current tab hides allotment section label when allotment group is empty`() {
        val openIpo = makeIpo(
            id = "ui-open-only",
            name = "UI Open Only Corp",
            openDate = formatOffsetIstDate(-1),
            closeDate = formatOffsetIstDate(1),
            listingDate = formatOffsetIstDate(5),
            status = IpoStatus.LIVE,
            sortOrder = 1,
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoBoardScreen(
                    uiState = IpoBoardUiState(
                        allIpos = listOf(openIpo),
                        filteredIpos = listOf(openIpo),
                        timelineTab = BoardTimelineTab.CURRENT,
                        boardSortMode = BoardSortMode.DEFAULT,
                    ),
                    onSelectBoardFilter = {},
                    onSelectStatusFilter = {},
                    onSearchQueryChange = {},
                    onToggleSearch = {},
                    onRefresh = {},
                    onOpenRadar = {},
                    onOpenSettings = {},
                    onOpenMenu = {},
                    onIpoClick = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("current_section_allotment_label").assertDoesNotExist()
        composeRule.onNodeWithTag("current_section_open_label").assertIsDisplayed()
    }

    @Test
    fun `start and close date highlight is active only for open phase mainboard and sme ipos`() {
        val refMs = istTimeMs(2026, Calendar.DECEMBER, 10, 12, 0)

        val openMainboard = makeIpo(
            id = "open-mb",
            name = "Open Mainboard IPO",
            openDate = "9 Dec 2026",
            closeDate = "11 Dec 2026",
            listingDate = "16 Dec 2026",
            status = IpoStatus.LIVE,
            sortOrder = 1,
        ).copy(boardType = BoardType.MAINBOARD)

        val openSme = openMainboard.copy(
            id = "open-sme",
            companyName = "Open SME IPO",
            boardType = BoardType.SME,
        )

        val allotmentMainboard = makeIpo(
            id = "allot-mb",
            name = "Allotment Mainboard IPO",
            openDate = "4 Dec 2026",
            closeDate = "8 Dec 2026",
            listingDate = "12 Dec 2026",
            status = IpoStatus.CLOSED,
            sortOrder = 2,
        ).copy(boardType = BoardType.MAINBOARD)

        val allotmentSme = allotmentMainboard.copy(
            id = "allot-sme",
            companyName = "Allotment SME IPO",
            boardType = BoardType.SME,
        )

        val upcomingMainboard = makeIpo(
            id = "upcoming-mb",
            name = "Upcoming Mainboard IPO",
            openDate = "15 Dec 2026",
            closeDate = "17 Dec 2026",
            listingDate = "22 Dec 2026",
            status = IpoStatus.UPCOMING,
            sortOrder = 3,
        ).copy(boardType = BoardType.MAINBOARD)

        val upcomingSmeStaleLive = upcomingMainboard.copy(
            id = "upcoming-sme-stale",
            companyName = "Upcoming SME Stale Live IPO",
            boardType = BoardType.SME,
            status = IpoStatus.LIVE,
        )

        val listedIpo = makeIpo(
            id = "listed-mb",
            name = "Listed Mainboard IPO",
            openDate = "1 Dec 2026",
            closeDate = "3 Dec 2026",
            listingDate = "8 Dec 2026",
            status = IpoStatus.CLOSED,
            sortOrder = 4,
        )

        assertTrue(isIpoDateHighlightActive(openMainboard, referenceTimeMs = refMs))
        assertTrue(isIpoDateHighlightActive(openSme, referenceTimeMs = refMs))
        assertFalse(isIpoDateHighlightActive(allotmentMainboard, referenceTimeMs = refMs))
        assertFalse(isIpoDateHighlightActive(allotmentSme, referenceTimeMs = refMs))
        assertFalse(isIpoDateHighlightActive(upcomingMainboard, referenceTimeMs = refMs))
        assertFalse(isIpoDateHighlightActive(upcomingSmeStaleLive, referenceTimeMs = refMs))
        assertFalse(isIpoDateHighlightActive(listedIpo, isListedTab = true, referenceTimeMs = refMs))
    }
}
