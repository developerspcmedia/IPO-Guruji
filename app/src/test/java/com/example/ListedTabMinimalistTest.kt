package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.util.UUID
import com.example.data.local.IpoDatabase
import com.example.data.local.IpoSeedData
import com.example.data.model.BoardType
import com.example.data.model.IpoEntity
import com.example.data.model.IpoStatus
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.IpoFilingVerifier
import com.example.data.repository.IpoNewsRepository
import com.example.data.repository.IpoRepository
import com.example.ui.components.LISTED_BSE_URL
import com.example.ui.components.LISTED_NSE_URL
import com.example.ui.screens.IpoBoardScreen
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.BoardTimelineTab
import com.example.ui.viewmodel.IpoBoardUiState
import com.example.ui.viewmodel.IpoBoardViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ListedTabMinimalistTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val istZone: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    private fun istTimeMs(year: Int, month: Int, day: Int, hourOfDay: Int, minute: Int): Long =
        Calendar.getInstance(istZone).apply {
            set(year, month, day, hourOfDay, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun formatIstDate(year: Int, month: Int, day: Int): String {
        val cal = Calendar.getInstance(istZone).apply {
            set(year, month, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return SimpleDateFormat("dd MMM yyyy", Locale.US).apply {
            timeZone = istZone
        }.format(cal.time)
    }

    private fun baseEntity(): IpoEntity = IpoSeedData.createInitialCatalog().first()

    private fun isolatedPrefs(context: Context): UserPreferencesRepository {
        val testStore = PreferenceDataStoreFactory.create(
            produceFile = { File(context.cacheDir, "listed_test_${UUID.randomUUID()}.preferences_pb") },
        )
        return UserPreferencesRepository(context = context, dataStoreOverride = testStore)
    }

    @Test
    fun `foodlink listed with zero lot and issue size is eligible and shown with name board and date only`() {
        val dec04NoonIst = istTimeMs(2026, Calendar.DECEMBER, 4, 12, 0)
        val foodlink = baseEntity().copy(
            id = "foodlink-fb-holdings",
            companyName = "Foodlink F&B Holdings",
            boardType = BoardType.MAINBOARD,
            status = IpoStatus.CLOSED,
            openDate = "",
            closeDate = "",
            allotmentDate = "",
            listingDate = "03 Dec 2026",
            priceLow = 0,
            priceHigh = 0,
            lotSize = 0,
            issueSizeCr = 0.0,
            totalSubX = 0.0,
            listingPrice = 0.0,
        )

        assertTrue(IpoFilingVerifier.isListedTabEligible(foodlink, dec04NoonIst))
        assertTrue(IpoFilingVerifier.isDisplayableEntity(foodlink, dec04NoonIst))

        var clickedIpoId: String? = null
        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoBoardScreen(
                    uiState = IpoBoardUiState(
                        allIpos = listOf(foodlink),
                        filteredIpos = listOf(foodlink),
                        timelineTab = BoardTimelineTab.LISTED,
                        isLoading = false,
                    ),
                    onSelectBoardFilter = {},
                    onSelectStatusFilter = {},
                    onSearchQueryChange = {},
                    onToggleSearch = {},
                    onRefresh = {},
                    onOpenRadar = {},
                    onOpenSettings = {},
                    onIpoClick = { clickedIpoId = it },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("listed_ipo_card_foodlink-fb-holdings").assertIsDisplayed()
        composeRule.onNodeWithTag("listed_ipo_name_foodlink-fb-holdings").assertIsDisplayed()
        composeRule.onNodeWithText("Foodlink F&B Holdings").assertIsDisplayed()
        composeRule.onNodeWithText("MAINBOARD").assertIsDisplayed()
        composeRule.onNodeWithText("Listed on 03 Dec 2026").assertIsDisplayed()

        // Tapping a listed card must do nothing (no detail screen navigation).
        composeRule.onNodeWithTag("listed_ipo_card_foodlink-fb-holdings").performClick()
        composeRule.waitForIdle()
        assertEquals(null, clickedIpoId)
    }

    @Test
    fun `current ipo with zero lot size remains hidden from Current tab while foodlink appears in Listed`() {
        val dec04NoonIst = istTimeMs(2026, Calendar.DECEMBER, 4, 12, 0)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, IpoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val vmStore = ViewModelStore()
        try {
            val currentZeroLot = baseEntity().copy(
                id = "current-zero-lot",
                companyName = "Zero Lot Current Tech",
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
            val currentValid = baseEntity().copy(
                id = "current-valid",
                companyName = "Verified Current Infra",
                boardType = BoardType.MAINBOARD,
                status = IpoStatus.LIVE,
                openDate = "03 Dec 2026",
                closeDate = "05 Dec 2026",
                allotmentDate = "08 Dec 2026",
                listingDate = "10 Dec 2026",
                priceLow = 100,
                priceHigh = 110,
                lotSize = 120,
                issueSizeCr = 250.0,
            )
            val foodlinkListed = baseEntity().copy(
                id = "foodlink-listed",
                companyName = "Foodlink F&B Holdings",
                boardType = BoardType.MAINBOARD,
                status = IpoStatus.CLOSED,
                openDate = "",
                closeDate = "",
                allotmentDate = "",
                listingDate = "03 Dec 2026",
                priceLow = 0,
                priceHigh = 0,
                lotSize = 0,
                issueSizeCr = 0.0,
            )

            assertFalse(IpoFilingVerifier.isDisplayableEntity(currentZeroLot, dec04NoonIst))
            assertTrue(IpoFilingVerifier.isDisplayableEntity(currentValid, dec04NoonIst))

            runBlocking { db.ipoDao().insertAll(listOf(currentZeroLot, currentValid, foodlinkListed)) }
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
                    viewModel.uiState.value.filteredIpos.any { it.id == "current-valid" }
            }
            composeRule.waitForIdle()
            assertEquals(listOf("current-valid"), viewModel.uiState.value.filteredIpos.map { it.id })

            composeRule.onNodeWithTag("timeline_tab_listed").performClick()
            composeRule.waitUntil(timeoutMillis = 10_000) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                viewModel.uiState.value.timelineTab == BoardTimelineTab.LISTED &&
                    viewModel.uiState.value.filteredIpos.any { it.id == "foodlink-listed" }
            }
            composeRule.waitForIdle()
            assertEquals(listOf("foodlink-listed"), viewModel.uiState.value.filteredIpos.map { it.id })
            composeRule.onNodeWithText("Foodlink F&B Holdings").assertIsDisplayed()
        } finally {
            vmStore.clear()
            db.close()
        }
    }

    @Test
    fun `disclaimer card is visible on Listed tab and buttons open NSE and BSE URLs`() {
        val openedUrls = mutableListOf<String>()
        val listedIpo = baseEntity().copy(
            id = "listed-disclaimer-sample",
            companyName = "Shree Siddhivinayak Greentech",
            boardType = BoardType.SME,
            status = IpoStatus.CLOSED,
            listingDate = "02 Dec 2026",
            lotSize = 0,
            issueSizeCr = 0.0,
            priceLow = 0,
            priceHigh = 0,
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoBoardScreen(
                    uiState = IpoBoardUiState(
                        allIpos = listOf(listedIpo),
                        filteredIpos = listOf(listedIpo),
                        timelineTab = BoardTimelineTab.LISTED,
                        isLoading = false,
                    ),
                    onSelectBoardFilter = {},
                    onSelectStatusFilter = {},
                    onSearchQueryChange = {},
                    onToggleSearch = {},
                    onRefresh = {},
                    onOpenRadar = {},
                    onOpenSettings = {},
                    onIpoClick = {},
                    onOpenExternalUrl = { openedUrls.add(it) },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("listed_tab_disclaimer_card").assertIsDisplayed()
        composeRule
            .onNodeWithText("These IPOs have listed. Please check the listing details on NSE or BSE before you act.")
            .assertIsDisplayed()

        composeRule.onNodeWithTag("listed_disclaimer_nse_button").performClick()
        composeRule.onNodeWithTag("listed_disclaimer_bse_button").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf(LISTED_NSE_URL, LISTED_BSE_URL), openedUrls)
    }

    @Test
    fun `listed card hides all price lot issue subscription dates share bookmark and compare UI`() {
        val richListedIpo = baseEntity().copy(
            id = "rich-listed-ipo",
            companyName = "Matangi Rubber Industries",
            boardType = BoardType.SME,
            status = IpoStatus.CLOSED,
            openDate = "25 Nov 2026",
            closeDate = "27 Nov 2026",
            allotmentDate = "28 Nov 2026",
            listingDate = "03 Dec 2026",
            priceLow = 163,
            priceHigh = 172,
            listingPrice = 192.0,
            lotSize = 78,
            issueSizeCr = 450.5,
            totalSubX = 14.25,
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoBoardScreen(
                    uiState = IpoBoardUiState(
                        allIpos = listOf(richListedIpo),
                        filteredIpos = listOf(richListedIpo),
                        timelineTab = BoardTimelineTab.LISTED,
                        isLoading = false,
                    ),
                    onSelectBoardFilter = {},
                    onSelectStatusFilter = {},
                    onSearchQueryChange = {},
                    onToggleSearch = {},
                    onRefresh = {},
                    onOpenRadar = {},
                    onOpenSettings = {},
                    onIpoClick = {},
                )
            }
        }
        composeRule.waitForIdle()

        // Allowed fields ARE shown
        composeRule.onNodeWithText("Matangi Rubber Industries").assertIsDisplayed()
        composeRule.onNodeWithTag("listed_ipo_board_rich-listed-ipo").assertIsDisplayed()
        composeRule.onNodeWithText("Listed on 03 Dec 2026").assertIsDisplayed()

        // Disallowed fields MUST NOT appear anywhere on the Listed tab
        val forbiddenSnippets = listOf(
            "163",
            "172",
            "192",
            "78",
            "450.5",
            "14.25",
            "Price Band",
            "Issue Price",
            "Listing Price",
            "Lot Size",
            "Subscription",
            "GMP",
            "25 Nov 2026",
            "27 Nov 2026",
            "28 Nov 2026",
            "Compare",
        )
        forbiddenSnippets.forEach { snippet ->
            assertEquals(
                "Expected '$snippet' not to appear in Listed tab",
                0,
                composeRule.onAllNodesWithText(snippet, substring = true, ignoreCase = true)
                    .fetchSemanticsNodes().size,
            )
        }
        composeRule.onNodeWithTag("board_compare_ipos_button").assertDoesNotExist()
        composeRule.onNodeWithTag("ipo_card_rich-listed-ipo").assertDoesNotExist()
    }

    @Test
    fun `listed tab sorts newest first and caps at 20 items`() {
        val dec30NoonIst = istTimeMs(2026, Calendar.DECEMBER, 30, 12, 0)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, IpoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val vmStore = ViewModelStore()
        try {
            val twentyFiveListed = (1..25).map { day ->
                baseEntity().copy(
                    id = "listed-day-$day",
                    companyName = "Listed Company $day",
                    boardType = if (day % 2 == 0) BoardType.MAINBOARD else BoardType.SME,
                    status = IpoStatus.CLOSED,
                    openDate = "",
                    closeDate = "",
                    allotmentDate = "",
                    listingDate = formatIstDate(2026, Calendar.DECEMBER, day),
                    priceLow = 0,
                    priceHigh = 0,
                    lotSize = 0,
                    issueSizeCr = 0.0,
                )
            }
            runBlocking { db.ipoDao().insertAll(twentyFiveListed) }
            val viewModel = ViewModelProvider(
                vmStore,
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        return IpoBoardViewModel(
                            ipoRepository = IpoRepository(db.ipoDao()),
                            preferencesRepository = isolatedPrefs(context),
                            newsRepository = IpoNewsRepository(enableNetworkFetch = false),
                            clockMs = { dec30NoonIst },
                        ) as T
                    }
                },
            )[IpoBoardViewModel::class.java]
            viewModel.setTimelineTab(BoardTimelineTab.LISTED)

            composeRule.setContent {
                val uiState = viewModel.uiState.collectAsState().value
                if (!uiState.isLoading) {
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
            }
            composeRule.waitUntil(timeoutMillis = 10_000) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                !viewModel.uiState.value.isLoading &&
                    viewModel.uiState.value.timelineTab == BoardTimelineTab.LISTED &&
                    viewModel.uiState.value.filteredIpos.isNotEmpty()
            }
            composeRule.waitForIdle()

            val listed = viewModel.uiState.value.filteredIpos
            assertEquals(IpoBoardViewModel.MAX_LISTED_TAB_ITEMS, listed.size)
            assertEquals("listed-day-25", listed.first().id)
            assertEquals("listed-day-6", listed.last().id)
            composeRule.onNodeWithText("Listed Company 25").assertIsDisplayed()
            composeRule.onNodeWithText("Listed on 25 Dec 2026").assertIsDisplayed()
        } finally {
            vmStore.clear()
            db.close()
        }
    }

    @Test
    fun `listed tab empty state shows exact empty copy`() {
        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoBoardScreen(
                    uiState = IpoBoardUiState(
                        allIpos = emptyList(),
                        filteredIpos = emptyList(),
                        timelineTab = BoardTimelineTab.LISTED,
                        isLoading = false,
                    ),
                    onSelectBoardFilter = {},
                    onSelectStatusFilter = {},
                    onSearchQueryChange = {},
                    onToggleSearch = {},
                    onRefresh = {},
                    onOpenRadar = {},
                    onOpenSettings = {},
                    onIpoClick = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("listed_empty_state").assertIsDisplayed()
        composeRule.onNodeWithText("No recently listed IPOs.").assertIsDisplayed()
    }
}
