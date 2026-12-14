package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.example.data.firebase.AdminAuthSession
import com.example.data.model.BoardType
import com.example.data.model.CachedAdminOverrideEntity
import com.example.data.model.IpoDateUtils
import com.example.data.model.IpoEntity
import com.example.data.model.IpoOverrideDocument
import com.example.data.model.IpoOverrideMerger
import com.example.data.model.IpoStatus
import com.example.data.model.IpoTimelineBucket
import com.example.data.repository.AdminOverrideRepository
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AdminIpoEditorSheet
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.AdminDashboardUiState
import com.example.ui.viewmodel.AdminDashboardViewModel
import com.example.ui.viewmodel.AdminFilterTab
import com.example.ui.viewmodel.AdminIpoRowItem
import com.example.ui.viewmodel.AdminTimelineTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AdminTimelineFilterTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    // Fixed IST reference time: 10 Dec 2026 at 11:00 AM IST (after 10:00 AM listing bell)
    private val refNowMs: Long = IpoDateUtils.parseFlexibleDateMs("10 Dec 2026")!! + (11L * 3_600_000L)

    @Test
    fun `default AdminDashboardUiState starts on Current tab`() {
        val state = AdminDashboardUiState()
        assertEquals(AdminTimelineTab.CURRENT, state.selectedTimelineTab)
        assertEquals(AdminFilterTab.ALL, state.selectedFilter)
    }

    @Test
    fun `timeline classification and sorting match Home screen order across Current, Upcoming, Listed, and All`() {
        val catalog = listOf(
            // Current - Bidding Open (closes 11 Dec)
            sampleIpo(
                id = "curr-open-later",
                name = "Beta Open IPO",
                status = IpoStatus.LIVE,
                openDate = "09 Dec 2026",
                closeDate = "11 Dec 2026",
                listingDate = "16 Dec 2026",
            ),
            // Current - Bidding Open (closes 10 Dec - sooner!)
            sampleIpo(
                id = "curr-open-today",
                name = "Alpha Open IPO",
                status = IpoStatus.LIVE,
                openDate = "08 Dec 2026",
                closeDate = "10 Dec 2026",
                listingDate = "15 Dec 2026",
            ),
            // Current - Allotment phase (closed 08 Dec, lists 12 Dec -> ranks FIRST in Current)
            sampleIpo(
                id = "curr-allotment",
                name = "Allotment Ready IPO",
                status = IpoStatus.CLOSED,
                openDate = "04 Dec 2026",
                closeDate = "08 Dec 2026",
                listingDate = "12 Dec 2026",
            ),
            // Upcoming - later open date
            sampleIpo(
                id = "up-later",
                name = "Later Upcoming IPO",
                status = IpoStatus.UPCOMING,
                openDate = "22 Dec 2026",
                closeDate = "24 Dec 2026",
                listingDate = "29 Dec 2026",
            ),
            // Upcoming - sooner open date
            sampleIpo(
                id = "up-sooner",
                name = "Sooner Upcoming IPO",
                status = IpoStatus.UPCOMING,
                openDate = "15 Dec 2026",
                closeDate = "17 Dec 2026",
                listingDate = "22 Dec 2026",
            ),
            // Upcoming - TBA dates
            sampleIpo(
                id = "up-tba",
                name = "TBA Upcoming IPO",
                status = IpoStatus.UPCOMING,
                openDate = "TBA",
                closeDate = "TBA",
                listingDate = "TBA",
            ),
            // Listed - older
            sampleIpo(
                id = "listed-older",
                name = "Older Listed IPO",
                status = IpoStatus.CLOSED,
                openDate = "25 Nov 2026",
                closeDate = "27 Nov 2026",
                listingDate = "02 Dec 2026",
                listingPrice = 180.0,
            ),
            // Listed - newer (lists today 10 Dec)
            sampleIpo(
                id = "listed-newer",
                name = "Newer Listed IPO",
                status = IpoStatus.CLOSED,
                openDate = "02 Dec 2026",
                closeDate = "04 Dec 2026",
                listingDate = "10 Dec 2026",
                listingPrice = 240.0,
            ),
        )

        val rows = AdminDashboardViewModel.buildAdminRows(
            rawCatalog = catalog,
            overrides = emptyList(),
            referenceTimeMs = refNowMs,
        )

        // Verify per-row bucket and allotment flag
        val byId = rows.associateBy { it.id }
        assertEquals(IpoTimelineBucket.CURRENT, byId.getValue("curr-allotment").timelineBucket)
        assertTrue(byId.getValue("curr-allotment").isAllotmentPhase)
        assertEquals(IpoTimelineBucket.CURRENT, byId.getValue("curr-open-today").timelineBucket)
        assertFalse(byId.getValue("curr-open-today").isAllotmentPhase)
        assertEquals(IpoTimelineBucket.UPCOMING, byId.getValue("up-tba").timelineBucket)
        assertEquals(IpoTimelineBucket.LISTED, byId.getValue("listed-newer").timelineBucket)

        // Current tab: Allotment first, then soonest closing open IPO
        val currentIds = AdminDashboardViewModel.filterAndSortRows(
            allRows = rows,
            timelineTab = AdminTimelineTab.CURRENT,
            statusFilter = AdminFilterTab.ALL,
            searchQuery = "",
            referenceTimeMs = refNowMs,
        ).map { it.id }
        assertEquals(listOf("curr-allotment", "curr-open-today", "curr-open-later"), currentIds)

        // Upcoming tab: Soonest open date first, TBA last
        val upcomingIds = AdminDashboardViewModel.filterAndSortRows(
            allRows = rows,
            timelineTab = AdminTimelineTab.UPCOMING,
            statusFilter = AdminFilterTab.ALL,
            searchQuery = "",
            referenceTimeMs = refNowMs,
        ).map { it.id }
        assertEquals(listOf("up-sooner", "up-later", "up-tba"), upcomingIds)

        // Listed tab: Most recently listed first
        val listedIds = AdminDashboardViewModel.filterAndSortRows(
            allRows = rows,
            timelineTab = AdminTimelineTab.LISTED,
            statusFilter = AdminFilterTab.ALL,
            searchQuery = "",
            referenceTimeMs = refNowMs,
        ).map { it.id }
        assertEquals(listOf("listed-newer", "listed-older"), listedIds)

        // All tab: Current -> Upcoming -> Listed
        val allIds = AdminDashboardViewModel.filterAndSortRows(
            allRows = rows,
            timelineTab = AdminTimelineTab.ALL,
            statusFilter = AdminFilterTab.ALL,
            searchQuery = "",
            referenceTimeMs = refNowMs,
        ).map { it.id }
        assertEquals(
            listOf(
                "curr-allotment",
                "curr-open-today",
                "curr-open-later",
                "up-sooner",
                "up-later",
                "up-tba",
                "listed-newer",
                "listed-older",
            ),
            allIds,
        )
    }

    @Test
    fun `timeline tabs combine cleanly with Overridden, Custom, and Hidden status filters`() {
        val catalog = listOf(
            sampleIpo(
                id = "curr-overridden",
                name = "Current Edited IPO",
                status = IpoStatus.LIVE,
                openDate = "09 Dec 2026",
                closeDate = "11 Dec 2026",
                listingDate = "16 Dec 2026",
            ),
            sampleIpo(
                id = "listed-hidden",
                name = "Hidden Listed IPO",
                status = IpoStatus.CLOSED,
                openDate = "28 Nov 2026",
                closeDate = "30 Nov 2026",
                listingDate = "05 Dec 2026",
            ),
        )
        val overrides = listOf(
            IpoOverrideDocument(
                id = "curr-overridden",
                targetIpoId = "curr-overridden",
                normalizedKey = "currenteditedipo",
                companyName = "Current Edited IPO",
                priceHigh = 320,
            ),
            IpoOverrideDocument(
                id = "listed-hidden",
                targetIpoId = "listed-hidden",
                normalizedKey = "hiddenlistedipo",
                companyName = "Hidden Listed IPO",
                hidden = true,
            ),
            IpoOverrideDocument(
                id = "custom-upcoming",
                targetIpoId = "custom-upcoming",
                normalizedKey = "customupcomingipo",
                companyName = "Custom Upcoming IPO",
                customIpo = true,
                status = IpoStatus.UPCOMING.name,
                openDate = "18 Dec 2026",
                closeDate = "20 Dec 2026",
            ),
        )

        val rows = AdminDashboardViewModel.buildAdminRows(catalog, overrides, refNowMs)

        val currentOverridden = AdminDashboardViewModel.filterAndSortRows(
            allRows = rows,
            timelineTab = AdminTimelineTab.CURRENT,
            statusFilter = AdminFilterTab.OVERRIDDEN,
            searchQuery = "",
            referenceTimeMs = refNowMs,
        )
        assertEquals(listOf("curr-overridden"), currentOverridden.map { it.id })

        val listedHidden = AdminDashboardViewModel.filterAndSortRows(
            allRows = rows,
            timelineTab = AdminTimelineTab.LISTED,
            statusFilter = AdminFilterTab.HIDDEN,
            searchQuery = "",
            referenceTimeMs = refNowMs,
        )
        assertEquals(listOf("listed-hidden"), listedHidden.map { it.id })

        val upcomingCustom = AdminDashboardViewModel.filterAndSortRows(
            allRows = rows,
            timelineTab = AdminTimelineTab.UPCOMING,
            statusFilter = AdminFilterTab.CUSTOM,
            searchQuery = "",
            referenceTimeMs = refNowMs,
        )
        assertEquals(listOf("custom-upcoming"), upcomingCustom.map { it.id })
    }

    @Test
    fun `AdminDashboardScreen renders two-row filters, tab badges, and handles tab switches and reset`() {
        val currentRow = AdminIpoRowItem(
            id = "curr-1",
            effectiveIpo = sampleIpo(
                id = "curr-1",
                name = "Active Solar IPO",
                status = IpoStatus.CLOSED,
                openDate = "04 Dec 2026",
                closeDate = "08 Dec 2026",
                listingDate = "12 Dec 2026",
            ),
            baseLiveIpo = null,
            overrideDoc = null,
            timelineBucket = IpoTimelineBucket.CURRENT,
            isAllotmentPhase = true,
        )
        val listedRow = AdminIpoRowItem(
            id = "listed-1",
            effectiveIpo = sampleIpo(
                id = "listed-1",
                name = "Encube Ethicals Limited",
                status = IpoStatus.CLOSED,
                openDate = "02 Dec 2026",
                closeDate = "04 Dec 2026",
                listingDate = "10 Dec 2026",
                priceHigh = 657,
                listingPrice = 945.0,
            ),
            baseLiveIpo = null,
            overrideDoc = null,
            timelineBucket = IpoTimelineBucket.LISTED,
            isAllotmentPhase = false,
        )

        var selectedTab: AdminTimelineTab? = null
        var resetClicked = false

        val adminSession = AdminAuthSession(
            isSignedIn = true,
            uid = "admin-uid",
            email = "developers.pcmedia@gmail.com",
            displayName = "Owner",
            isEmailVerified = true,
            isAuthorizedAdmin = true,
        )

        composeTestRule.setContent {
            IpoPulseTheme {
                AdminDashboardScreen(
                    authSession = adminSession,
                    authErrorMessage = null,
                    isSigningIn = false,
                    uiState = AdminDashboardUiState(
                        rows = listOf(currentRow, listedRow),
                        selectedTimelineTab = AdminTimelineTab.ALL,
                        selectedFilter = AdminFilterTab.ALL,
                        totalCount = 2,
                        currentTabCount = 1,
                        upcomingTabCount = 0,
                        listedTabCount = 1,
                        scopedAllCount = 2,
                        scopedOverriddenCount = 0,
                        scopedCustomCount = 0,
                        scopedHiddenCount = 0,
                    ),
                    onGoogleSignInClick = {},
                    onSignOutClick = {},
                    onBack = {},
                    onSearchQueryChange = {},
                    onSelectFilter = {},
                    onSelectTimelineTab = { selectedTab = it },
                    onResetFilters = { resetClicked = true },
                    onRefreshCloudOverrides = {},
                    onSaveOverride = { _, _ -> },
                    onToggleHideIpo = {},
                    onResetToLiveSync = { _, _, _ -> },
                    onClearFeedback = {},
                )
            }
        }

        val list = composeTestRule.onNodeWithTag("admin_ipo_list")

        // Row 1 segmented timeline tabs render and switch cleanly
        list.performScrollToNode(hasTestTag("admin_timeline_segmented_tabs"))
        composeTestRule.onNodeWithTag("admin_timeline_segmented_tabs").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_timeline_tab_current").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_timeline_tab_upcoming").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_timeline_tab_listed").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_timeline_tab_all").assertIsDisplayed()

        // Row 2 secondary admin status chips render
        list.performScrollToNode(hasTestTag("admin_filter_all"))
        composeTestRule.onNodeWithTag("admin_filter_all").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_filter_overridden").assertIsDisplayed()

        // Cards display color-coded timeline badges
        list.performScrollToNode(hasTestTag("admin_ipo_card_curr-1"))
        composeTestRule.onNodeWithTag("admin_card_timeline_badge_curr-1")
            .assertIsDisplayed()
            .assertTextContains("CURRENT")
        composeTestRule.onNodeWithTag("admin_card_allotment_badge_curr-1")
            .assertIsDisplayed()
            .assertTextContains("ALLOTMENT")
        list.performScrollToNode(hasTestTag("admin_ipo_card_listed-1"))
        composeTestRule.onNodeWithTag("admin_card_timeline_badge_listed-1")
            .assertIsDisplayed()
            .assertTextContains("LISTED")

        // Tap Listed tab -> triggers callback
        list.performScrollToNode(hasTestTag("admin_timeline_segmented_tabs"))
        composeTestRule.onNodeWithTag("admin_timeline_tab_listed").performClick()
        assertEquals(AdminTimelineTab.LISTED, selectedTab)
        assertFalse(resetClicked)
    }

    @Test
    fun `AdminDashboardScreen empty state in filtered tab offers one-tap Show All Tabs reset`() {
        var resetClicked = false
        val adminSession = AdminAuthSession(
            isSignedIn = true,
            uid = "admin-uid",
            email = "developers.pcmedia@gmail.com",
            displayName = "Owner",
            isEmailVerified = true,
            isAuthorizedAdmin = true,
        )

        composeTestRule.setContent {
            IpoPulseTheme {
                AdminDashboardScreen(
                    authSession = adminSession,
                    authErrorMessage = null,
                    isSigningIn = false,
                    uiState = AdminDashboardUiState(
                        rows = emptyList(),
                        selectedTimelineTab = AdminTimelineTab.CURRENT,
                        selectedFilter = AdminFilterTab.HIDDEN,
                        totalCount = 12,
                        currentTabCount = 3,
                        upcomingTabCount = 4,
                        listedTabCount = 5,
                        scopedAllCount = 3,
                        scopedHiddenCount = 0,
                    ),
                    onGoogleSignInClick = {},
                    onSignOutClick = {},
                    onBack = {},
                    onSearchQueryChange = {},
                    onSelectFilter = {},
                    onSelectTimelineTab = {},
                    onResetFilters = { resetClicked = true },
                    onRefreshCloudOverrides = {},
                    onSaveOverride = { _, _ -> },
                    onToggleHideIpo = {},
                    onResetToLiveSync = { _, _, _ -> },
                    onClearFeedback = {},
                )
            }
        }

        val list = composeTestRule.onNodeWithTag("admin_ipo_list")
        list.performScrollToNode(hasText("No matching IPOs in Current"))
        composeTestRule.onNodeWithText("No matching IPOs in Current").assertIsDisplayed()
        list.performScrollToNode(hasTestTag("admin_reset_filters_button"))
        composeTestRule.onNodeWithTag("admin_reset_filters_button").performClick()
        assertTrue(resetClicked)
    }

    @Test
    fun `listingPrice override serializes to pricing map, survives Room cache roundtrip, and overlays Listed IPO`() {
        val baseListedIpo = sampleIpo(
            id = "listed-missing-1",
            name = "Apex Listed Corp",
            status = IpoStatus.CLOSED,
            openDate = "01 Dec 2026",
            closeDate = "03 Dec 2026",
            listingDate = "08 Dec 2026",
            priceHigh = 150,
            listingPrice = 0.0,
        )
        val overrideDoc = IpoOverrideDocument(
            id = "listed-missing-1",
            targetIpoId = "listed-missing-1",
            normalizedKey = "apexlistedcorp",
            companyName = "Apex Listed Corp",
            published = true,
            listingPrice = 184.5,
        )

        // Rules validation passes for valid listingPrice and rejects negative value
        assertNull(AdminOverrideRepository.validateOverrideAgainstRules(overrideDoc))
        assertNotNull(AdminOverrideRepository.validateOverrideAgainstRules(overrideDoc.copy(listingPrice = -10.0)))

        // Firestore create map includes pricing.listingPrice
        val createMap = overrideDoc.toCreateMap()
        @Suppress("UNCHECKED_CAST")
        val pricingMap = createMap["pricing"] as Map<String, Any>
        assertEquals(184.5, pricingMap["listingPrice"] as Double, 0.001)

        // Room cache roundtrip preserves listingPrice
        val cached = CachedAdminOverrideEntity.fromDocument(overrideDoc)
        val restored = cached.toDocument()
        assertEquals(184.5, restored.listingPrice!!, 0.001)

        // Merger overlays listingPrice onto base Listed IPO without touching price band or subscription
        val merged = IpoOverrideMerger.overlayEntity(baseListedIpo, restored)
        assertEquals(184.5, merged.listingPrice, 0.001)
        assertEquals(150, merged.priceHigh)
        assertEquals(1, overrideDoc.overriddenFieldCount(baseListedIpo))
    }

    @Test
    fun `AdminDashboard highlights missing listing price on Listed card and AdminIpoEditorSheet saves listingPrice`() {
        val missingListingIpo = sampleIpo(
            id = "listed-missing-2",
            name = "Nova Tech Listed",
            status = IpoStatus.CLOSED,
            openDate = "01 Dec 2026",
            closeDate = "03 Dec 2026",
            listingDate = "08 Dec 2026",
            priceHigh = 150,
            listingPrice = 0.0,
        )
        val missingRow = AdminIpoRowItem(
            id = missingListingIpo.id,
            effectiveIpo = missingListingIpo,
            baseLiveIpo = missingListingIpo,
            overrideDoc = null,
            timelineBucket = IpoTimelineBucket.LISTED,
            isAllotmentPhase = false,
        )

        var savedDoc: IpoOverrideDocument? = null

        composeTestRule.setContent {
            IpoPulseTheme {
                AdminIpoEditorSheet(
                    editingRow = missingRow,
                    isSaving = false,
                    onDismiss = {},
                    onSave = { savedDoc = it },
                )
            }
        }

        // Verify Actual Listing Price field renders with missing hint, accepts decimal price, and shows gain preview
        composeTestRule.onNodeWithTag("admin_field_listing_price")
            .performScrollTo()
            .assertIsDisplayed()
            .performTextInput("187.5")

        composeTestRule.onNodeWithText("+25.0% listing gain vs ₹150 issue price")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule.onNodeWithTag("admin_editor_save_button").performClick()

        assertNotNull(savedDoc)
        assertEquals(187.5, savedDoc!!.listingPrice!!, 0.001)
        // Other untouched pricing fields remain null (diff-only override)
        assertNull(savedDoc!!.priceHigh)
        assertNull(savedDoc!!.lotSize)
    }

    @Test
    fun `AdminDashboardScreen shows Missing indicator for Listed IPO without listingPrice`() {
        val missingListingIpo = sampleIpo(
            id = "listed-missing-ui",
            name = "Delta Infra Listed",
            status = IpoStatus.CLOSED,
            openDate = "01 Dec 2026",
            closeDate = "03 Dec 2026",
            listingDate = "08 Dec 2026",
            priceHigh = 120,
            listingPrice = 0.0,
        )
        val row = AdminIpoRowItem(
            id = missingListingIpo.id,
            effectiveIpo = missingListingIpo,
            baseLiveIpo = missingListingIpo,
            overrideDoc = null,
            timelineBucket = IpoTimelineBucket.LISTED,
            isAllotmentPhase = false,
        )
        val adminSession = AdminAuthSession(
            isSignedIn = true,
            uid = "admin-uid",
            email = "developers.pcmedia@gmail.com",
            displayName = "Owner",
            isEmailVerified = true,
            isAuthorizedAdmin = true,
        )

        composeTestRule.setContent {
            IpoPulseTheme {
                AdminDashboardScreen(
                    authSession = adminSession,
                    authErrorMessage = null,
                    isSigningIn = false,
                    uiState = AdminDashboardUiState(
                        rows = listOf(row),
                        selectedTimelineTab = AdminTimelineTab.LISTED,
                        selectedFilter = AdminFilterTab.ALL,
                        totalCount = 1,
                        listedTabCount = 1,
                        scopedAllCount = 1,
                    ),
                    onGoogleSignInClick = {},
                    onSignOutClick = {},
                    onBack = {},
                    onSearchQueryChange = {},
                    onSelectFilter = {},
                    onSelectTimelineTab = {},
                    onResetFilters = {},
                    onRefreshCloudOverrides = {},
                    onSaveOverride = { _, _ -> },
                    onToggleHideIpo = {},
                    onResetToLiveSync = { _, _, _ -> },
                    onClearFeedback = {},
                )
            }
        }

        val list = composeTestRule.onNodeWithTag("admin_ipo_list")
        list.performScrollToNode(hasTestTag("admin_card_listing_missing_listed-missing-ui"))
        composeTestRule.onNodeWithTag("admin_card_listing_missing_listed-missing-ui").assertIsDisplayed()
        composeTestRule.onNodeWithText("Missing").assertIsDisplayed()
    }

    private fun sampleIpo(
        id: String,
        name: String,
        status: IpoStatus,
        openDate: String,
        closeDate: String,
        listingDate: String,
        priceHigh: Int = 100,
        listingPrice: Double = 0.0,
    ): IpoEntity = IpoEntity(
        id = id,
        companyName = name,
        shortCode = id.uppercase().take(8),
        sector = "Industrials",
        boardType = BoardType.MAINBOARD,
        exchange = "NSE, BSE",
        status = status,
        openDate = openDate,
        closeDate = closeDate,
        allotmentDate = "",
        listingDate = listingDate,
        priceLow = (priceHigh - 10).coerceAtLeast(0),
        priceHigh = priceHigh,
        faceValue = 10,
        lotSize = 100,
        issueSizeCr = 500.0,
        freshIssueCr = 300.0,
        ofsCr = 200.0,
        qibSubX = 0.0,
        bNiiSubX = 0.0,
        sNiiSubX = 0.0,
        retailSubX = 0.0,
        employeeSubX = 0.0,
        totalSubX = 0.0,
        registrarName = "KFin Technologies",
        registrarUrl = "https://kosmic.kfintech.com",
        leadManagers = emptyList(),
        overview = "",
        objectsOfIssue = emptyList(),
        strengths = emptyList(),
        risks = emptyList(),
        financialYears = emptyList(),
        dailySubscriptions = emptyList(),
        valuation = com.example.data.model.ValuationMetrics(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
        listingPrice = listingPrice,
    )
}
