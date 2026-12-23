package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.IpoDatabase
import com.example.data.local.IpoSeedData
import com.example.data.model.BoardType
import com.example.data.model.IpoDateUtils
import com.example.data.model.IpoEntity
import com.example.data.model.IpoStatus
import com.example.data.model.IpoTimelineBucket
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.IpoFilingVerifier
import com.example.data.repository.IpoNewsRepository
import com.example.data.repository.IpoRepository
import com.example.ui.screens.IpoBoardScreen
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.BoardTimelineTab
import com.example.ui.viewmodel.IpoBoardViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AllotmentPhaseVisibilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val istZone: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    private fun istTimeMs(year: Int, month: Int, day: Int, hourOfDay: Int, minute: Int): Long =
        Calendar.getInstance(istZone).apply {
            set(year, month, day, hourOfDay, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun formatOffsetIstDate(offsetDays: Int): String {
        val cal = Calendar.getInstance(istZone).apply {
            add(Calendar.DAY_OF_MONTH, offsetDays)
        }
        return SimpleDateFormat("dd MMM yyyy", Locale.US).apply {
            timeZone = istZone
        }.format(cal.time)
    }

    private fun baseEntity(): IpoEntity = IpoSeedData.createInitialCatalog().first()

    private fun isolatedPrefs(context: Context): UserPreferencesRepository {
        val testStore = PreferenceDataStoreFactory.create(
            produceFile = { File(context.cacheDir, "allotment_vis_${UUID.randomUUID()}.preferences_pb") },
        )
        return UserPreferencesRepository(context = context, dataStoreOverride = testStore)
    }

    @Test
    fun `a CLOSED item with lot 0 and a valid name stays in the Current tabs allotment phase`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, IpoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val vmStore = ViewModelStore()
        try {
            val nowMs = System.currentTimeMillis()
            val zeroLotClosed = baseEntity().copy(
                id = "atomberg-allotment-zero-lot",
                companyName = "Atomberg Technologies Limited",
                boardType = BoardType.MAINBOARD,
                status = IpoStatus.CLOSED,
                openDate = "",
                closeDate = formatOffsetIstDate(-2),
                allotmentDate = formatOffsetIstDate(-1),
                listingDate = formatOffsetIstDate(3),
                priceLow = 0,
                priceHigh = 0,
                lotSize = 0,
                issueSizeCr = 0.0,
            )

            assertTrue(IpoFilingVerifier.isAllotmentPhaseEligible(zeroLotClosed, nowMs))
            assertTrue(IpoFilingVerifier.isDisplayableEntity(zeroLotClosed, nowMs))
            assertEquals(
                IpoDateUtils.CURRENT_RANK_ALLOTMENT,
                IpoDateUtils.currentTabGroupRank(zeroLotClosed, nowMs),
            )
            assertEquals(
                IpoTimelineBucket.CURRENT,
                IpoDateUtils.classifyTimelineTab(
                    openDate = zeroLotClosed.openDate,
                    closeDate = zeroLotClosed.closeDate,
                    listingDate = zeroLotClosed.listingDate,
                    status = zeroLotClosed.status,
                    referenceTimeMs = nowMs,
                ),
            )

            runBlocking { db.ipoDao().insertAll(listOf(zeroLotClosed)) }
            val repo = IpoRepository(db.ipoDao())
            val prefs = isolatedPrefs(context)
            val viewModel = ViewModelProvider(
                vmStore,
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        return IpoBoardViewModel(
                            ipoRepository = repo,
                            preferencesRepository = prefs,
                            newsRepository = IpoNewsRepository(enableNetworkFetch = false),
                            clockMs = { nowMs },
                        ) as T
                    }
                },
            )[IpoBoardViewModel::class.java]

            composeRule.setContent {
                val uiState = viewModel.uiState.collectAsState().value
                IpoPulseTheme(darkTheme = false) {
                    IpoBoardScreen(
                        uiState = uiState,
                        onSelectBoardFilter = viewModel::setBoardFilter,
                        onSelectStatusFilter = viewModel::setStatusFilter,
                        onSearchQueryChange = viewModel::setSearchQuery,
                        onToggleSearch = viewModel::setSearchActive,
                        onRefresh = {},
                        onOpenRadar = {},
                        onOpenSettings = {},
                        onIpoClick = {},
                        onSelectTimelineTab = viewModel::setTimelineTab,
                    )
                }
            }

            composeRule.waitUntil(timeoutMillis = 10_000) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                !viewModel.uiState.value.isLoading &&
                    viewModel.uiState.value.filteredIpos.any { it.id == "atomberg-allotment-zero-lot" }
            }
            composeRule.waitForIdle()

            assertEquals(
                listOf("atomberg-allotment-zero-lot"),
                viewModel.uiState.value.filteredIpos.map { it.id },
            )
            composeRule.onNodeWithTag("current_section_allotment_label").assertIsDisplayed()
            composeRule.onNodeWithText("Allotment phase • result awaited").assertIsDisplayed()
            composeRule.onNodeWithTag("ipo_lazy_column")
                .performScrollToNode(hasText("Atomberg Technologies Limited"))
            composeRule.onNodeWithText("Atomberg Technologies Limited").assertIsDisplayed()
        } finally {
            vmStore.clear()
            db.close()
        }
    }

    @Test
    fun `a CLOSED item with listingDate TBA is not moved to Listed after 3 working days`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, IpoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val vmStore = ViewModelStore()
        try {
            // Close date Tue 01 Dec 2026 -> +3 working days = Fri 04 Dec 2026.
            // On Wed 09 Dec 2026 (6 working days after close), listingDate "TBA" must stay in Current allotment phase.
            val dec09NoonIst = istTimeMs(2026, Calendar.DECEMBER, 9, 12, 0)
            val closedTba = baseEntity().copy(
                id = "closed-tba-after-3wd",
                companyName = "TBA Allotment Motors Limited",
                boardType = BoardType.MAINBOARD,
                status = IpoStatus.CLOSED,
                openDate = "27 Nov 2026",
                closeDate = "01 Dec 2026",
                allotmentDate = "03 Dec 2026",
                listingDate = "TBA",
                priceLow = 0,
                priceHigh = 0,
                lotSize = 0,
                issueSizeCr = 0.0,
            )

            assertFalse(
                IpoDateUtils.isListingDateArrived(
                    listingDate = closedTba.listingDate,
                    closeDate = closedTba.closeDate,
                    status = closedTba.status,
                    referenceTimeMs = dec09NoonIst,
                ),
            )
            assertTrue(
                IpoDateUtils.isInAllotmentPhase(
                    closeDate = closedTba.closeDate,
                    listingDate = closedTba.listingDate,
                    status = closedTba.status,
                    referenceTimeMs = dec09NoonIst,
                ),
            )
            assertEquals(
                IpoTimelineBucket.CURRENT,
                IpoDateUtils.classifyTimelineTab(
                    openDate = closedTba.openDate,
                    closeDate = closedTba.closeDate,
                    listingDate = closedTba.listingDate,
                    status = closedTba.status,
                    referenceTimeMs = dec09NoonIst,
                ),
            )
            assertTrue(IpoFilingVerifier.isDisplayableEntity(closedTba, dec09NoonIst))
            assertFalse(IpoFilingVerifier.isListedTabEligible(closedTba, dec09NoonIst))

            runBlocking { db.ipoDao().insertAll(listOf(closedTba)) }
            val repo = IpoRepository(db.ipoDao())
            val prefs = isolatedPrefs(context)
            val viewModel = ViewModelProvider(
                vmStore,
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        return IpoBoardViewModel(
                            ipoRepository = repo,
                            preferencesRepository = prefs,
                            newsRepository = IpoNewsRepository(enableNetworkFetch = false),
                            clockMs = { dec09NoonIst },
                        ) as T
                    }
                },
            )[IpoBoardViewModel::class.java]

            composeRule.setContent {
                val uiState = viewModel.uiState.collectAsState().value
                IpoPulseTheme(darkTheme = false) {
                    IpoBoardScreen(
                        uiState = uiState,
                        onSelectBoardFilter = viewModel::setBoardFilter,
                        onSelectStatusFilter = viewModel::setStatusFilter,
                        onSearchQueryChange = viewModel::setSearchQuery,
                        onToggleSearch = viewModel::setSearchActive,
                        onRefresh = {},
                        onOpenRadar = {},
                        onOpenSettings = {},
                        onIpoClick = {},
                        onSelectTimelineTab = viewModel::setTimelineTab,
                    )
                }
            }

            composeRule.waitUntil(timeoutMillis = 10_000) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                !viewModel.uiState.value.isLoading &&
                    viewModel.uiState.value.filteredIpos.any { it.id == "closed-tba-after-3wd" }
            }
            composeRule.waitForIdle()

            assertEquals(
                listOf("closed-tba-after-3wd"),
                viewModel.uiState.value.filteredIpos.map { it.id },
            )

            composeRule.onNodeWithTag("timeline_tab_listed").performClick()
            composeRule.waitUntil(timeoutMillis = 10_000) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                viewModel.uiState.value.timelineTab == BoardTimelineTab.LISTED
            }
            composeRule.waitForIdle()

            assertFalse(
                viewModel.uiState.value.filteredIpos.any { it.id == "closed-tba-after-3wd" },
            )
        } finally {
            vmStore.clear()
            db.close()
        }
    }

    @Test
    fun `a LIVE item with lot 0 is still hidden`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, IpoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val vmStore = ViewModelStore()
        try {
            val dec04NoonIst = istTimeMs(2026, Calendar.DECEMBER, 4, 12, 0)
            val liveZeroLot = baseEntity().copy(
                id = "live-zero-lot-hidden",
                companyName = "Live Zero Lot Ventures",
                boardType = BoardType.MAINBOARD,
                status = IpoStatus.LIVE,
                openDate = "03 Dec 2026",
                closeDate = "05 Dec 2026",
                allotmentDate = "08 Dec 2026",
                listingDate = "10 Dec 2026",
                priceLow = 100,
                priceHigh = 110,
                lotSize = 0,
                issueSizeCr = 250.0,
            )
            val liveValid = baseEntity().copy(
                id = "live-valid-shown",
                companyName = "Live Valid Energy",
                boardType = BoardType.MAINBOARD,
                status = IpoStatus.LIVE,
                openDate = "03 Dec 2026",
                closeDate = "05 Dec 2026",
                allotmentDate = "08 Dec 2026",
                listingDate = "10 Dec 2026",
                priceLow = 100,
                priceHigh = 110,
                lotSize = 50,
                issueSizeCr = 250.0,
            )

            assertFalse(IpoFilingVerifier.isAllotmentPhaseEligible(liveZeroLot, dec04NoonIst))
            assertFalse(IpoFilingVerifier.isDisplayableEntity(liveZeroLot, dec04NoonIst))
            assertTrue(IpoFilingVerifier.isDisplayableEntity(liveValid, dec04NoonIst))

            runBlocking { db.ipoDao().insertAll(listOf(liveZeroLot, liveValid)) }
            val repo = IpoRepository(db.ipoDao())
            val prefs = isolatedPrefs(context)
            val viewModel = ViewModelProvider(
                vmStore,
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        return IpoBoardViewModel(
                            ipoRepository = repo,
                            preferencesRepository = prefs,
                            newsRepository = IpoNewsRepository(enableNetworkFetch = false),
                            clockMs = { dec04NoonIst },
                        ) as T
                    }
                },
            )[IpoBoardViewModel::class.java]

            composeRule.setContent {
                val uiState = viewModel.uiState.collectAsState().value
                IpoPulseTheme(darkTheme = false) {
                    IpoBoardScreen(
                        uiState = uiState,
                        onSelectBoardFilter = viewModel::setBoardFilter,
                        onSelectStatusFilter = viewModel::setStatusFilter,
                        onSearchQueryChange = viewModel::setSearchQuery,
                        onToggleSearch = viewModel::setSearchActive,
                        onRefresh = {},
                        onOpenRadar = {},
                        onOpenSettings = {},
                        onIpoClick = {},
                        onSelectTimelineTab = viewModel::setTimelineTab,
                    )
                }
            }

            composeRule.waitUntil(timeoutMillis = 10_000) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                !viewModel.uiState.value.isLoading &&
                    viewModel.uiState.value.filteredIpos.any { it.id == "live-valid-shown" }
            }
            composeRule.waitForIdle()

            assertEquals(
                listOf("live-valid-shown"),
                viewModel.uiState.value.filteredIpos.map { it.id },
            )
            composeRule.onNodeWithText("Live Zero Lot Ventures").assertDoesNotExist()
            composeRule.onNodeWithText("Live Valid Energy").assertIsDisplayed()
        } finally {
            vmStore.clear()
            db.close()
        }
    }

    @Test
    fun `allotmentPhaseLabel transitions cleanly across awaited, out, listing tomorrow, and listing today in IST`() {
        val close = "18 Dec 2026"
        val allot = "21 Dec 2026"
        val list = "23 Dec 2026"

        // Bidding still open (on close date) -> null
        assertNull(
            IpoDateUtils.allotmentPhaseLabel(
                closeDate = close,
                allotmentDate = allot,
                listingDate = list,
                status = IpoStatus.LIVE,
                referenceTimeMs = istTimeMs(2026, Calendar.DECEMBER, 18, 15, 0),
            ),
        )

        // Day after close, before allotment day -> ALLOTMENT AWAITED
        assertEquals(
            "ALLOTMENT AWAITED",
            IpoDateUtils.allotmentPhaseLabel(
                closeDate = close,
                allotmentDate = allot,
                listingDate = list,
                status = IpoStatus.CLOSED,
                referenceTimeMs = istTimeMs(2026, Calendar.DECEMBER, 19, 12, 0),
            ),
        )

        // Allotment day before 10:00 AM IST -> ALLOTMENT AWAITED
        assertEquals(
            "ALLOTMENT AWAITED",
            IpoDateUtils.allotmentPhaseLabel(
                closeDate = close,
                allotmentDate = allot,
                listingDate = list,
                status = IpoStatus.CLOSED,
                referenceTimeMs = istTimeMs(2026, Calendar.DECEMBER, 21, 9, 59),
            ),
        )

        // Allotment day at 10:00 AM IST -> ALLOTMENT OUT
        assertEquals(
            "ALLOTMENT OUT",
            IpoDateUtils.allotmentPhaseLabel(
                closeDate = close,
                allotmentDate = allot,
                listingDate = list,
                status = IpoStatus.CLOSED,
                referenceTimeMs = istTimeMs(2026, Calendar.DECEMBER, 21, 10, 0),
            ),
        )

        // Day before listing -> LISTING TOMORROW
        assertEquals(
            "LISTING TOMORROW",
            IpoDateUtils.allotmentPhaseLabel(
                closeDate = close,
                allotmentDate = allot,
                listingDate = list,
                status = IpoStatus.CLOSED,
                referenceTimeMs = istTimeMs(2026, Calendar.DECEMBER, 22, 9, 0),
            ),
        )

        // Listing day before 10:00 AM IST -> LISTING TODAY
        assertEquals(
            "LISTING TODAY",
            IpoDateUtils.allotmentPhaseLabel(
                closeDate = close,
                allotmentDate = allot,
                listingDate = list,
                status = IpoStatus.CLOSED,
                referenceTimeMs = istTimeMs(2026, Calendar.DECEMBER, 23, 9, 59),
            ),
        )

        // Listing day at 10:00 AM IST -> null (now LISTED)
        assertNull(
            IpoDateUtils.allotmentPhaseLabel(
                closeDate = close,
                allotmentDate = allot,
                listingDate = list,
                status = IpoStatus.CLOSED,
                referenceTimeMs = istTimeMs(2026, Calendar.DECEMBER, 23, 10, 0),
            ),
        )

        // Missing/TBA allotment date falls back to ALLOTMENT AWAITED until listing tomorrow
        assertEquals(
            "ALLOTMENT AWAITED",
            IpoDateUtils.allotmentPhaseLabel(
                closeDate = close,
                allotmentDate = "TBA",
                listingDate = list,
                status = IpoStatus.CLOSED,
                referenceTimeMs = istTimeMs(2026, Calendar.DECEMBER, 21, 12, 0),
            ),
        )
    }

    @Test
    fun `radarIpos includes only Bidding-now and Allotment-phase IPOs sorted by totalSubX descending`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, IpoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val vmStore = ViewModelStore()
        try {
            val fixedNow = istTimeMs(2026, Calendar.DECEMBER, 20, 12, 0)
            val liveHigh = baseEntity().copy(
                id = "radar-live-high",
                companyName = "Live High Sub Ltd",
                boardType = BoardType.MAINBOARD,
                status = IpoStatus.LIVE,
                openDate = "18 Dec 2026",
                closeDate = "22 Dec 2026",
                allotmentDate = "23 Dec 2026",
                listingDate = "26 Dec 2026",
                totalSubX = 12.5,
            )
            val allotmentLow = baseEntity().copy(
                id = "radar-allot-low",
                companyName = "Allotment Low Sub Ltd",
                boardType = BoardType.SME,
                status = IpoStatus.CLOSED,
                openDate = "15 Dec 2026",
                closeDate = "18 Dec 2026",
                allotmentDate = "19 Dec 2026",
                listingDate = "23 Dec 2026",
                totalSubX = 3.2,
            )
            val upcomingIpo = baseEntity().copy(
                id = "radar-upcoming-excluded",
                companyName = "Upcoming Hidden Ltd",
                boardType = BoardType.MAINBOARD,
                status = IpoStatus.UPCOMING,
                openDate = "28 Dec 2026",
                closeDate = "30 Dec 2026",
                allotmentDate = "31 Dec 2026",
                listingDate = "04 Jan 2027",
                totalSubX = 99.0,
            )
            val listedIpo = baseEntity().copy(
                id = "radar-listed-excluded",
                companyName = "Listed Hidden Ltd",
                boardType = BoardType.MAINBOARD,
                status = IpoStatus.CLOSED,
                openDate = "01 Dec 2026",
                closeDate = "03 Dec 2026",
                allotmentDate = "04 Dec 2026",
                listingDate = "08 Dec 2026",
                totalSubX = 50.0,
            )

            runBlocking {
                db.ipoDao().insertAll(listOf(liveHigh, allotmentLow, upcomingIpo, listedIpo))
            }

            val repo = IpoRepository(db.ipoDao())
            val prefs = isolatedPrefs(context)
            val factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return IpoBoardViewModel(
                        ipoRepository = repo,
                        preferencesRepository = prefs,
                        newsRepository = IpoNewsRepository(),
                        appContext = null,
                        clockMs = { fixedNow },
                    ) as T
                }
            }
            val viewModel = ViewModelProvider(vmStore, factory)[IpoBoardViewModel::class.java]
            composeRule.setContent {
                viewModel.uiState.collectAsState()
            }

            composeRule.waitUntil(timeoutMillis = 10_000) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                !viewModel.uiState.value.isLoading && viewModel.uiState.value.radarIpos.isNotEmpty()
            }

            val radarIds = viewModel.uiState.value.radarIpos.map { it.id }
            assertEquals(listOf("radar-live-high", "radar-allot-low"), radarIds)
            assertFalse("Upcoming IPO must not appear in radar", "radar-upcoming-excluded" in radarIds)
            assertFalse("Listed IPO must not appear in radar", "radar-listed-excluded" in radarIds)
        } finally {
            vmStore.clear()
            db.close()
        }
    }
}
