package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.TextUnit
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
import com.example.data.repository.LiveIpoCloudRepository
import androidx.compose.ui.graphics.Color
import com.example.ui.components.LISTED_BSE_URL
import com.example.ui.components.LISTED_NSE_URL
import com.example.ui.components.ListedIpoCard
import com.example.ui.components.formatListedPriceAmount
import com.example.ui.components.formatListingPriceChange
import com.example.ui.screens.IpoBoardScreen
import com.example.ui.theme.AppTypography
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.BullishEmerald
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.theme.MutedSlate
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

        composeRule.onNodeWithTag("ipo_lazy_column")
            .performScrollToNode(hasTestTag("listed_tab_disclaimer_card"))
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
        composeRule.onNodeWithTag("ipo_lazy_column")
            .performScrollToNode(hasTestTag("listed_ipo_card_rich-listed-ipo"))
        composeRule.onNodeWithText("Matangi Rubber Industries").assertIsDisplayed()
        composeRule.onNodeWithTag("listed_ipo_board_rich-listed-ipo").assertIsDisplayed()
        composeRule.onNodeWithText("Listed on 03 Dec 2026").assertIsDisplayed()
        composeRule.onNodeWithText("Listing price ₹192").assertIsDisplayed()
        composeRule.onNodeWithTag("ipo_lazy_column")
            .performScrollToNode(hasTestTag("listed_tab_source_note"))
        composeRule
            .onNodeWithText("Source: InvestorGain / IPOWatch. Verify on NSE or BSE.")
            .assertIsDisplayed()

        // Disallowed fields MUST NOT appear anywhere on the Listed tab
        val forbiddenSnippets = listOf(
            "163",
            "172",
            "78",
            "450.5",
            "14.25",
            "Price Band",
            "Issue Price",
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
                    boardType = BoardType.MAINBOARD,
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
        composeRule.onNodeWithTag("listed_tab_disclaimer_card").assertDoesNotExist()
        composeRule.onNodeWithTag("listed_tab_source_note").assertDoesNotExist()
        assertEquals(
            0,
            composeRule.onAllNodesWithText("Source: InvestorGain / IPOWatch. Verify on NSE or BSE.")
                .fetchSemanticsNodes().size,
        )
    }

    private fun SemanticsNode.renderedFontSize(): TextUnit {
        val results = mutableListOf<TextLayoutResult>()
        val action = config[SemanticsActions.GetTextLayoutResult].action
        action?.invoke(results)
        assertTrue("Expected text layout result for node", results.isNotEmpty())
        return results.first().layoutInput.style.fontSize
    }

    private fun SemanticsNode.renderedTextColor(): Color {
        val results = mutableListOf<TextLayoutResult>()
        val action = config[SemanticsActions.GetTextLayoutResult].action
        action?.invoke(results)
        assertTrue("Expected text layout result for node", results.isNotEmpty())
        return results.first().layoutInput.style.color
    }

    @Test
    fun `listed IPO card with listingPrice 172 shows price in date font size and contains no source text`() {
        val ipo = baseEntity().copy(
            id = "listed-172",
            companyName = "Swara Precision Systems",
            boardType = BoardType.MAINBOARD,
            status = IpoStatus.CLOSED,
            listingDate = "05 Dec 2026",
            listingPrice = 172.0,
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                ListedIpoCard(ipo = ipo)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("listed_ipo_name_listed-172").assertIsDisplayed()
        composeRule.onNodeWithTag("listed_ipo_date_listed-172").assertIsDisplayed()
        composeRule.onNodeWithText("Listed on 05 Dec 2026").assertIsDisplayed()
        composeRule.onNodeWithTag("listed_ipo_price_listed-172").assertIsDisplayed()
        composeRule.onNodeWithText("Listing price ₹172").assertIsDisplayed()

        // No ListedIpoCard contains the source text
        assertEquals(
            0,
            composeRule.onAllNodesWithText("Source: InvestorGain", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().size,
        )

        val dateFontSize = composeRule.onNodeWithTag("listed_ipo_date_listed-172").fetchSemanticsNode().renderedFontSize()
        val priceFontSize = composeRule.onNodeWithTag("listed_ipo_price_listed-172").fetchSemanticsNode().renderedFontSize()
        assertEquals(dateFontSize, priceFontSize)
    }

    @Test
    fun `disclaimer is at the bottom below last card and single source line appears once below disclaimer`() {
        val firstPriced = baseEntity().copy(
            id = "listed-first",
            companyName = "First Priced Tech",
            boardType = BoardType.MAINBOARD,
            status = IpoStatus.CLOSED,
            listingDate = "06 Dec 2026",
            listingPrice = 172.0,
        )
        val secondPriced = baseEntity().copy(
            id = "listed-second",
            companyName = "Second Priced Infra",
            boardType = BoardType.SME,
            status = IpoStatus.CLOSED,
            listingDate = "05 Dec 2026",
            listingPrice = 245.5,
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoBoardScreen(
                    uiState = IpoBoardUiState(
                        allIpos = listOf(firstPriced, secondPriced),
                        filteredIpos = listOf(firstPriced, secondPriced),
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

        // Both listed cards render above the disclaimer card
        composeRule.onNodeWithTag("ipo_lazy_column")
            .performScrollToNode(hasTestTag("listed_tab_source_note"))

        val secondCardBounds = composeRule
            .onNodeWithTag("listed_ipo_card_listed-second")
            .fetchSemanticsNode()
            .boundsInRoot
        val disclaimerBounds = composeRule
            .onNodeWithTag("listed_tab_disclaimer_card")
            .fetchSemanticsNode()
            .boundsInRoot
        val sourceBounds = composeRule
            .onNodeWithTag("listed_tab_source_note")
            .fetchSemanticsNode()
            .boundsInRoot

        // Disclaimer card is below the last listed IPO card
        assertTrue(
            "Expected disclaimer card (${disclaimerBounds.top}) below last listed card (${secondCardBounds.bottom})",
            disclaimerBounds.top >= secondCardBounds.bottom,
        )
        // Source line is below the disclaimer card
        assertTrue(
            "Expected source line (${sourceBounds.top}) below disclaimer card (${disclaimerBounds.bottom})",
            sourceBounds.top >= disclaimerBounds.bottom,
        )

        // Source text appears exactly once across the entire Listed list
        assertEquals(
            1,
            composeRule.onAllNodesWithText("Source: InvestorGain / IPOWatch. Verify on NSE or BSE.")
                .fetchSemanticsNodes().size,
        )

        // Source text uses extra small style (<= labelSmall)
        val sourceFontSize = composeRule
            .onNodeWithTag("listed_tab_source_note")
            .fetchSemanticsNode()
            .renderedFontSize()
        assertTrue(sourceFontSize.value <= AppTypography.labelSmall.fontSize.value)
    }

    @Test
    fun `when no listed card has a listing price disclaimer is last item and no source line is shown`() {
        val unpricedOne = baseEntity().copy(
            id = "listed-unpriced-1",
            companyName = "Unpriced Alpha Ltd",
            boardType = BoardType.MAINBOARD,
            status = IpoStatus.CLOSED,
            listingDate = "06 Dec 2026",
            listingPrice = 0.0,
        )
        val unpricedTwo = baseEntity().copy(
            id = "listed-unpriced-2",
            companyName = "Unpriced Beta Ltd",
            boardType = BoardType.SME,
            status = IpoStatus.CLOSED,
            listingDate = "05 Dec 2026",
            listingPrice = 0.0,
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoBoardScreen(
                    uiState = IpoBoardUiState(
                        allIpos = listOf(unpricedOne, unpricedTwo),
                        filteredIpos = listOf(unpricedOne, unpricedTwo),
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

        composeRule.onNodeWithTag("ipo_lazy_column")
            .performScrollToNode(hasTestTag("listed_tab_disclaimer_card"))
        composeRule.onNodeWithTag("listed_tab_disclaimer_card").assertIsDisplayed()

        val lastCardBounds = composeRule
            .onNodeWithTag("listed_ipo_card_listed-unpriced-2")
            .fetchSemanticsNode()
            .boundsInRoot
        val disclaimerBounds = composeRule
            .onNodeWithTag("listed_tab_disclaimer_card")
            .fetchSemanticsNode()
            .boundsInRoot
        assertTrue(disclaimerBounds.top >= lastCardBounds.bottom)

        composeRule.onNodeWithTag("listed_tab_source_note").assertDoesNotExist()
        assertEquals(
            0,
            composeRule.onAllNodesWithText("Source: InvestorGain", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().size,
        )
    }

    @Test
    fun `listed IPO with listingPrice null shows neither price nor source line`() {
        assertNull(formatListedPriceAmount(null))

        val snapshot = LiveIpoCloudRepository.mapDocumentData(
            data = mapOf(
                "sourcesOk" to listOf("ipowatch_listed"),
                "ipos" to listOf(
                    mapOf(
                        "id" to "listed-null-price",
                        "companyName" to "Null Price Ventures Ltd",
                        "boardType" to "SME",
                        "status" to "CLOSED",
                        "listingDate" to "04 Dec 2026",
                        "listingPrice" to null,
                    ),
                ),
            ),
            isFromCache = false,
        )
        val ipo = snapshot.ipos.single()

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                ListedIpoCard(ipo = ipo)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Null Price Ventures Ltd").assertIsDisplayed()
        composeRule.onNodeWithText("Listed on 04 Dec 2026").assertIsDisplayed()
        composeRule.onNodeWithTag("listed_ipo_price_listed-null-price").assertDoesNotExist()
        assertEquals(
            0,
            composeRule.onAllNodesWithText("Listing price", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().size,
        )
        assertEquals(
            0,
            composeRule.onAllNodesWithText("Source: InvestorGain", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().size,
        )
        assertEquals(
            0,
            composeRule.onAllNodesWithText("₹0", substring = true)
                .fetchSemanticsNodes().size,
        )
    }

    @Test
    fun `no listed card shows rupee zero for zero negative or invalid listingPrice`() {
        assertNull(formatListedPriceAmount(0.0))
        assertNull(formatListedPriceAmount(-25.0))
        assertNull(formatListedPriceAmount(Double.NaN))
        assertNull(formatListedPriceAmount(0.001))

        val zeroPriceIpo = baseEntity().copy(
            id = "listed-zero",
            companyName = "Zero Price Foods",
            boardType = BoardType.MAINBOARD,
            status = IpoStatus.CLOSED,
            listingDate = "06 Dec 2026",
            listingPrice = 0.0,
        )
        val negativePriceIpo = baseEntity().copy(
            id = "listed-neg",
            companyName = "Negative Price Tech",
            boardType = BoardType.SME,
            status = IpoStatus.CLOSED,
            listingDate = "05 Dec 2026",
            listingPrice = -10.0,
        )
        val positivePriceIpo = baseEntity().copy(
            id = "listed-pos",
            companyName = "Positive Price Bio",
            boardType = BoardType.MAINBOARD,
            status = IpoStatus.CLOSED,
            listingDate = "04 Dec 2026",
            listingPrice = 172.0,
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoBoardScreen(
                    uiState = IpoBoardUiState(
                        allIpos = listOf(zeroPriceIpo, negativePriceIpo, positivePriceIpo),
                        filteredIpos = listOf(zeroPriceIpo, negativePriceIpo, positivePriceIpo),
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

        assertEquals(
            0,
            composeRule.onAllNodesWithText("₹0", substring = true)
                .fetchSemanticsNodes().size,
        )
        composeRule.onNodeWithTag("listed_ipo_price_listed-zero").assertDoesNotExist()
        composeRule.onNodeWithTag("listed_ipo_price_listed-neg").assertDoesNotExist()

        composeRule.onNodeWithTag("ipo_lazy_column")
            .performScrollToNode(hasTestTag("listed_ipo_card_listed-pos"))
        composeRule.onNodeWithTag("listed_ipo_price_listed-pos").assertIsDisplayed()
        composeRule.onNodeWithText("Listing price ₹172").assertIsDisplayed()

        composeRule.onNodeWithTag("ipo_lazy_column")
            .performScrollToNode(hasTestTag("listed_tab_source_note"))
        composeRule.onNodeWithTag("listed_tab_source_note").assertIsDisplayed()
        assertEquals(
            1,
            composeRule.onAllNodesWithText("Source: InvestorGain / IPOWatch. Verify on NSE or BSE.")
                .fetchSemanticsNodes().size,
        )
        assertEquals(
            0,
            composeRule.onAllNodesWithText("₹0", substring = true)
                .fetchSemanticsNodes().size,
        )
    }

    @Test
    fun `listingPrice 77 and priceHigh 65 shows +18_5 percent in green on same line`() {
        val ipo = baseEntity().copy(
            id = "listed-gain",
            companyName = "Gain Tech Ltd",
            boardType = BoardType.MAINBOARD,
            status = IpoStatus.CLOSED,
            listingDate = "06 Dec 2026",
            priceHigh = 65,
            listingPrice = 77.0,
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                ListedIpoCard(ipo = ipo)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("listed_ipo_price_listed-gain").assertIsDisplayed()
        composeRule.onNodeWithText("Listing price ₹77").assertIsDisplayed()
        composeRule.onNodeWithTag("listed_ipo_price_change_listed-gain").assertIsDisplayed()
        composeRule.onNodeWithText("(+18.5%)").assertIsDisplayed()

        val priceNode = composeRule.onNodeWithTag("listed_ipo_price_listed-gain").fetchSemanticsNode()
        val changeNode = composeRule.onNodeWithTag("listed_ipo_price_change_listed-gain").fetchSemanticsNode()
        assertEquals(BullishEmerald, changeNode.renderedTextColor())
        assertTrue(changeNode.renderedFontSize().value <= AppTypography.labelSmall.fontSize.value)
        assertTrue(changeNode.boundsInRoot.left >= priceNode.boundsInRoot.right)
        assertTrue(changeNode.boundsInRoot.top < priceNode.boundsInRoot.bottom)
        assertTrue(changeNode.boundsInRoot.bottom > priceNode.boundsInRoot.top)
    }

    @Test
    fun `listingPrice 134 and priceHigh 136 shows -1_5 percent in red`() {
        val ipo = baseEntity().copy(
            id = "listed-discount",
            companyName = "Discount Infra Ltd",
            boardType = BoardType.MAINBOARD,
            status = IpoStatus.CLOSED,
            listingDate = "06 Dec 2026",
            priceHigh = 136,
            listingPrice = 134.0,
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                ListedIpoCard(ipo = ipo)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Listing price ₹134").assertIsDisplayed()
        composeRule.onNodeWithTag("listed_ipo_price_change_listed-discount").assertIsDisplayed()
        composeRule.onNodeWithText("(-1.5%)").assertIsDisplayed()

        val changeNode = composeRule.onNodeWithTag("listed_ipo_price_change_listed-discount").fetchSemanticsNode()
        assertEquals(BearishCrimson, changeNode.renderedTextColor())
    }

    @Test
    fun `listingPrice 172 and priceHigh 172 shows 0_0 percent in muted colour`() {
        val ipo = baseEntity().copy(
            id = "listed-flat",
            companyName = "Flat Listing Ltd",
            boardType = BoardType.MAINBOARD,
            status = IpoStatus.CLOSED,
            listingDate = "06 Dec 2026",
            priceHigh = 172,
            listingPrice = 172.0,
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                ListedIpoCard(ipo = ipo)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Listing price ₹172").assertIsDisplayed()
        composeRule.onNodeWithTag("listed_ipo_price_change_listed-flat").assertIsDisplayed()
        composeRule.onNodeWithText("(0.0%)").assertIsDisplayed()

        val changeNode = composeRule.onNodeWithTag("listed_ipo_price_change_listed-flat").fetchSemanticsNode()
        assertEquals(MutedSlate, changeNode.renderedTextColor())
    }

    @Test
    fun `priceHigh 0 or non-finite listingPrice shows no bracket and never NaN or Infinity`() {
        assertNull(formatListingPriceChange(77.0, 0))
        assertNull(formatListingPriceChange(77.0, -10))
        assertNull(formatListingPriceChange(Double.NaN, 65))
        assertNull(formatListingPriceChange(Double.POSITIVE_INFINITY, 65))
        assertNull(formatListingPriceChange(0.0, 65))

        val ipo = baseEntity().copy(
            id = "listed-no-high",
            companyName = "No Band Listed Ltd",
            boardType = BoardType.SME,
            status = IpoStatus.CLOSED,
            listingDate = "06 Dec 2026",
            priceHigh = 0,
            listingPrice = 172.0,
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                ListedIpoCard(ipo = ipo)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Listing price ₹172").assertIsDisplayed()
        composeRule.onNodeWithTag("listed_ipo_price_change_listed-no-high").assertDoesNotExist()
        assertEquals(
            0,
            composeRule.onAllNodesWithText("%", substring = true)
                .fetchSemanticsNodes().size,
        )
        assertEquals(
            0,
            composeRule.onAllNodesWithText("NaN", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().size,
        )
        assertEquals(
            0,
            composeRule.onAllNodesWithText("Infinity", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().size,
        )
    }
}
