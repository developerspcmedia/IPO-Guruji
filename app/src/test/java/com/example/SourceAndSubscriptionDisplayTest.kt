package com.example

import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.local.IpoSeedData
import com.example.data.model.BoardType
import com.example.data.model.IpoStatus
import com.example.data.repository.LiveIpoCloudRepository
import com.example.ui.components.IpoCard
import com.example.ui.components.buildBoardShareMessage
import com.example.ui.components.buildIpoShareMessage
import com.example.ui.screens.AllotmentProbabilityCard
import com.example.ui.screens.ApplicationBreakupSection
import com.example.ui.screens.CompanyOverviewCard
import com.example.ui.screens.CompareIposScreen
import com.example.ui.screens.DetailHeroSummaryCard
import com.example.ui.screens.IpoDetailsBreakdownCard
import com.example.ui.screens.LiveSubscriptionCard
import com.example.ui.screens.MarketRadarScreen
import com.example.ui.theme.IpoPulseTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SourceAndSubscriptionDisplayTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun istTimeMs(hourOfDay: Int, minute: Int): Long =
        Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply {
            set(2026, Calendar.DECEMBER, 3, hourOfDay, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun `formatSourceDisplayName drops gmp ids, never returns raw ids, and maps old and new ids to friendly names`() {
        val gmpInvestorGain = LiveIpoCloudRepository.formatSourceDisplayName("investorgain_gmp_html")
        val gmpIpoWatch = LiveIpoCloudRepository.formatSourceDisplayName("ipowatch_gmp")
        assertFalse("investorgain_gmp_html must never contain gmp", gmpInvestorGain.contains("gmp", ignoreCase = true))
        assertFalse("ipowatch_gmp must never contain gmp", gmpIpoWatch.contains("gmp", ignoreCase = true))
        assertEquals("", gmpInvestorGain)
        assertEquals("", gmpIpoWatch)

        // Old IDs
        assertEquals("NSE India", LiveIpoCloudRepository.formatSourceDisplayName("nse"))
        assertEquals("InvestorGain", LiveIpoCloudRepository.formatSourceDisplayName("investorgain"))
        assertEquals("IPOWatch", LiveIpoCloudRepository.formatSourceDisplayName("ipowatch"))
        assertEquals("Chittorgarh", LiveIpoCloudRepository.formatSourceDisplayName("chittorgarh"))

        // New IDs
        assertEquals("NSE India", LiveIpoCloudRepository.formatSourceDisplayName("nse_current"))
        assertEquals("NSE India", LiveIpoCloudRepository.formatSourceDisplayName("nse_bid_details"))
        assertEquals("InvestorGain", LiveIpoCloudRepository.formatSourceDisplayName("investorgain_catalog_html"))
        assertEquals("InvestorGain", LiveIpoCloudRepository.formatSourceDisplayName("investorgain_subscription"))
        assertEquals("IPOWatch", LiveIpoCloudRepository.formatSourceDisplayName("ipowatch_upcoming"))
        assertEquals("IPOWatch", LiveIpoCloudRepository.formatSourceDisplayName("ipowatch_dates"))
        assertEquals("Chittorgarh", LiveIpoCloudRepository.formatSourceDisplayName("chittorgarh_list"))

        // Unknown raw IDs must never be displayed raw
        assertEquals("", LiveIpoCloudRepository.formatSourceDisplayName("unknown_raw_feed_v2"))

        // Dedupe & drop gmp/raw IDs
        val deduped = LiveIpoCloudRepository.formatSourceDisplayNames(
            listOf(
                "investorgain_gmp_html",
                "ipowatch_gmp",
                "investorgain_catalog_html",
                "investorgain",
                "nse_current",
                "nse_bid_details",
                "unknown_raw_feed",
                "chittorgarh_list",
            ),
        )
        assertEquals(listOf("InvestorGain", "NSE India", "Chittorgarh"), deduped)
    }

    @Test
    fun `mapDocumentData formats subscription own source with scope and time, caps catalog sources, and handles old docs`() {
        val tenTenAmIst = istTimeMs(10, 10)
        val rawDoc: Map<String, Any?> = mapOf(
            "version" to 1,
            "lastSuccessAtMs" to tenTenAmIst,
            "sourcesOk" to listOf("investorgain_catalog_html", "nse_current", "chittorgarh_list", "ipowatch_gmp"),
            "ipos" to listOf(
                mapOf(
                    "id" to "combined-ipo",
                    "companyName" to "Foodlink F&B Holdings",
                    "boardType" to "MAINBOARD",
                    "status" to "LIVE",
                    "priceLow" to 140,
                    "priceHigh" to 148,
                    "lotSize" to 100,
                    "qibSubX" to 1.0,
                    "totalSubX" to 1.49,
                    "subscriptionSource" to "investorgain_subscription",
                    "subscriptionScope" to "COMBINED_NSE_BSE",
                    "subUpdatedAtMs" to tenTenAmIst,
                    "sources" to listOf(
                        "investorgain_gmp_html",
                        "ipowatch_gmp",
                        "nse_current",
                        "investorgain_catalog_html",
                        "chittorgarh_list",
                    ),
                ),
                mapOf(
                    "id" to "nse-partial-ipo",
                    "companyName" to "Matangi Rubber",
                    "boardType" to "MAINBOARD",
                    "status" to "LIVE",
                    "totalSubX" to 6.66,
                    "subscriptionSource" to "nse_bid_details",
                    "subscriptionScope" to "NSE_ONLY",
                    "subscriptionUpdatedAtMs" to tenTenAmIst,
                    "sources" to listOf("nse_current", "investorgain_catalog_html"),
                ),
                mapOf(
                    "id" to "nse-complete-ipo",
                    "companyName" to "Apex SME Tech",
                    "boardType" to "SME",
                    "status" to "LIVE",
                    "totalSubX" to 9.33,
                    "subscriptionSource" to "nse_current",
                    "subscriptionScope" to "COMPLETE",
                    "subUpdatedAtMs" to tenTenAmIst,
                    "sources" to listOf("nse_current"),
                ),
                mapOf(
                    "id" to "legacy-no-scope-ipo",
                    "companyName" to "Legacy Old Doc Corp",
                    "boardType" to "MAINBOARD",
                    "status" to "LIVE",
                    "totalSubX" to 4.2,
                    "subUpdatedAtMs" to tenTenAmIst,
                    "sources" to listOf("nse", "chittorgarh", "investorgain"),
                ),
            ),
        )

        val snapshot = LiveIpoCloudRepository.mapDocumentData(rawDoc, isFromCache = false, nowMs = tenTenAmIst)
        val combined = snapshot.ipos.first { it.id == "combined-ipo" }
        val nsePartial = snapshot.ipos.first { it.id == "nse-partial-ipo" }
        val nseComplete = snapshot.ipos.first { it.id == "nse-complete-ipo" }
        val legacy = snapshot.ipos.first { it.id == "legacy-no-scope-ipo" }

        assertEquals("InvestorGain (NSE + BSE combined)", combined.subscriptionSourceLabel)
        assertEquals("Updated • InvestorGain • NSE India", combined.dataSourceLabel)
        assertEquals("", combined.overview)
        assertFalse(combined.overview.contains("tracked via", ignoreCase = true))
        assertFalse(combined.overview.contains("InvestorGain", ignoreCase = true))
        assertFalse(combined.overview.contains("NSE", ignoreCase = true))
        assertFalse(combined.overview.contains("gmp", ignoreCase = true))
        assertFalse(combined.overview.contains("Chittorgarh"))

        assertEquals("NSE only (partial)", nsePartial.subscriptionSourceLabel)
        assertEquals("NSE India (single exchange, final)", nseComplete.subscriptionSourceLabel)
        assertEquals("InvestorGain", legacy.subscriptionSourceLabel)
        assertFalse(combined.subscriptionSourceLabel.contains("as of", ignoreCase = true))
        assertFalse(nseComplete.subscriptionSourceLabel.contains("NSE (complete)", ignoreCase = true))
    }

    @Test
    fun `closed or listed ipo with no subscription hides card subscription row and shows not tracked in subscription tab`() {
        val closedNoSub = IpoSeedData.createInitialCatalog().first().copy(
            id = "closed-untracked",
            companyName = "Closed Untracked Corp",
            status = IpoStatus.CLOSED,
            openDate = "10 Nov 2026",
            closeDate = "12 Nov 2026",
            allotmentDate = "13 Nov 2026",
            listingDate = "17 Nov 2026",
            qibSubX = 0.0,
            bNiiSubX = 0.0,
            sNiiSubX = 0.0,
            retailSubX = 0.0,
            employeeSubX = 0.0,
            totalSubX = 0.0,
            dailySubscriptions = emptyList(),
            subscriptionSourceLabel = "",
            subscriptionUpdatedAtMs = 0L,
        )

        composeRule.setContent {
            IpoPulseTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.verticalScroll(
                        androidx.compose.foundation.rememberScrollState(),
                    ),
                ) {
                    IpoCard(ipo = closedNoSub, isListedTab = true, onClick = {}, onShareClick = {})
                    LiveSubscriptionCard(ipo = closedNoSub)
                }
            }
        }
        composeRule.waitForIdle()

        assertTrue(composeRule.onAllNodesWithText("Total Subscription").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Yet to Open").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("Final subscription was not tracked for this IPO")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `live subscription card shows IST header date-time and bottom source line for combined, complete, nse only, and no source`() {
        val dec3FiveFiftySixPmIst = istTimeMs(17, 56)

        // 1. A J Packaging with COMPLETE + investorgain
        val ajPackagingDoc: Map<String, Any?> = mapOf(
            "version" to 1,
            "sourcesOk" to listOf("investorgain"),
            "ipos" to listOf(
                mapOf(
                    "id" to "aj-packaging-sme",
                    "companyName" to "A J Packaging",
                    "boardType" to "SME",
                    "status" to "CLOSED",
                    "openDate" to "01 Dec 2026",
                    "closeDate" to "03 Dec 2026",
                    "allotmentDate" to "04 Dec 2026",
                    "listingDate" to "08 Dec 2026",
                    "priceLow" to 175,
                    "priceHigh" to 180,
                    "lotSize" to 800,
                    "issueSizeCr" to 38.5,
                    "qibSubX" to 2.1,
                    "bNiiSubX" to 4.5,
                    "sNiiSubX" to 3.2,
                    "retailSubX" to 6.8,
                    "totalSubX" to 5.4,
                    "subscriptionSource" to "investorgain",
                    "subscriptionScope" to "COMPLETE",
                    "subscriptionUpdatedAtMs" to dec3FiveFiftySixPmIst,
                    "sources" to listOf("investorgain"),
                ),
            ),
        )
        val ajPackaging = LiveIpoCloudRepository
            .mapDocumentData(ajPackagingDoc, isFromCache = false, nowMs = dec3FiveFiftySixPmIst)
            .ipos.first()

        assertEquals("InvestorGain (single exchange, final)", ajPackaging.subscriptionSourceLabel)
        assertFalse(ajPackaging.subscriptionSourceLabel.contains("NSE (complete)", ignoreCase = true))

        composeRule.setContent {
            IpoPulseTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.verticalScroll(
                        androidx.compose.foundation.rememberScrollState(),
                    ),
                ) {
                    LiveSubscriptionCard(ipo = ajPackaging)
                }
            }
        }
        composeRule.waitForIdle()

        // Header shows date and time in IST
        composeRule.onNodeWithTag("live_subscription_as_of_date").assertIsDisplayed()
        composeRule.onNodeWithText("Data as of 3 Dec 2026, 5:56 PM IST").assertIsDisplayed()

        // Top "Source:" row is removed
        assertTrue(composeRule.onAllNodesWithText("Source:").fetchSemanticsNodes().isEmpty())

        // Source / Sources lines are removed from Subscription card
        composeRule.onNodeWithTag("live_subscription_source_value").assertDoesNotExist()
        composeRule.onNodeWithTag("live_subscription_sources_status").assertDoesNotExist()
        assertTrue(composeRule.onAllNodesWithText("NSE (complete)", substring = true).fetchSemanticsNodes().isEmpty())

        composeRule.onNodeWithTag("verify_subscription_exchange_btn")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `live subscription card formats COMBINED_NSE_BSE, NSE_ONLY, legacy cached COMPLETE, and hides source line when blank`() {
        val tenTenAmIst = istTimeMs(10, 10)
        val base = IpoSeedData.createInitialCatalog().first().copy(
            status = IpoStatus.LIVE,
            openDate = "01 Dec 2026",
            closeDate = "05 Dec 2026",
            allotmentDate = "08 Dec 2026",
            listingDate = "10 Dec 2026",
            qibSubX = 1.0,
            totalSubX = 1.49,
            subscriptionUpdatedAtMs = tenTenAmIst,
        )

        val combinedIpo = base.copy(
            id = "combined-live",
            subscriptionSourceLabel = LiveIpoCloudRepository.formatSubscriptionSourceLabel(
                subscriptionSource = "investorgain_subscription",
                subscriptionScope = "COMBINED_NSE_BSE",
                subscriptionUpdatedAtMs = tenTenAmIst,
            ),
        )
        val nseOnlyIpo = base.copy(
            id = "nse-only-live",
            subscriptionSourceLabel = LiveIpoCloudRepository.formatSubscriptionSourceLabel(
                subscriptionSource = "nse_bid_details",
                subscriptionScope = "NSE_ONLY",
                subscriptionUpdatedAtMs = tenTenAmIst,
            ),
        )
        val legacyCachedComplete = base.copy(
            id = "legacy-cached-complete",
            subscriptionSourceLabel = "InvestorGain • NSE (complete) • as of 5:56 PM",
        )
        val noSourceIpo = base.copy(
            id = "no-source-live",
            subscriptionSourceLabel = "",
        )

        val activeIpo = androidx.compose.runtime.mutableStateOf(combinedIpo)
        composeRule.setContent {
            IpoPulseTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.verticalScroll(
                        androidx.compose.foundation.rememberScrollState(),
                    ),
                ) {
                    LiveSubscriptionCard(ipo = activeIpo.value)
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Data as of 3 Dec 2026, 10:10 AM IST").assertIsDisplayed()
        composeRule.onNodeWithTag("live_subscription_source_value").assertDoesNotExist()
        composeRule.onNodeWithTag("live_subscription_sources_status").assertDoesNotExist()
        assertEquals(
            "Source: InvestorGain (NSE + BSE combined)",
            com.example.ui.screens.resolveSubscriptionSourceFooter(combinedIpo),
        )

        activeIpo.value = nseOnlyIpo
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_subscription_source_value").assertDoesNotExist()
        assertEquals(
            "Source: NSE only (partial)",
            com.example.ui.screens.resolveSubscriptionSourceFooter(nseOnlyIpo),
        )

        activeIpo.value = legacyCachedComplete
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_subscription_source_value").assertDoesNotExist()
        assertTrue(composeRule.onAllNodesWithText("NSE (complete)", substring = true).fetchSemanticsNodes().isEmpty())
        assertEquals(
            "Source: InvestorGain (single exchange, final)",
            com.example.ui.screens.resolveSubscriptionSourceFooter(legacyCachedComplete),
        )

        activeIpo.value = noSourceIpo
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_subscription_source_value").assertDoesNotExist()
        assertNull(com.example.ui.screens.resolveSubscriptionSourceFooter(noSourceIpo))
    }

    @Test
    fun `application wise breakup and allotment probability cards display required estimate captions`() {
        val ipo = IpoSeedData.createInitialCatalog().first().copy(
            id = "breakup-and-odds-caption-test",
            priceLow = 175,
            priceHigh = 180,
            lotSize = 800,
            issueSizeCr = 38.5,
            retailSubX = 6.8,
            sNiiSubX = 3.2,
            bNiiSubX = 4.5,
            totalSubX = 5.4,
            liveApplicationCounts = emptyList(),
        )

        composeRule.setContent {
            IpoPulseTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.verticalScroll(
                        androidx.compose.foundation.rememberScrollState(),
                    ),
                ) {
                    ApplicationBreakupSection(ipo = ipo)
                    AllotmentProbabilityCard(ipo = ipo)
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("application_breakup_card")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("application_breakup_estimated_caption")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Estimated. Not from exchange data.")
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithTag("allotment_probability_estimate_caption")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Estimate only. Not a prediction of allotment.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `radar card hides subscription row for closed or listed ipo with no subscription data`() {
        val closedNoSub = IpoSeedData.createInitialCatalog().first().copy(
            id = "radar-closed-untracked",
            companyName = "Listed Quiet Corp",
            status = IpoStatus.CLOSED,
            openDate = "01 Nov 2026",
            closeDate = "03 Nov 2026",
            allotmentDate = "04 Nov 2026",
            listingDate = "06 Nov 2026",
            qibSubX = 0.0,
            bNiiSubX = 0.0,
            sNiiSubX = 0.0,
            retailSubX = 0.0,
            employeeSubX = 0.0,
            totalSubX = 0.0,
            dailySubscriptions = emptyList(),
        )

        composeRule.setContent {
            IpoPulseTheme {
                MarketRadarScreen(
                    uiState = com.example.ui.viewmodel.IpoBoardUiState(
                        allIpos = listOf(closedNoSub),
                        radarIpos = listOf(closedNoSub),
                    ),
                    onIpoClick = {},
                    onBack = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("radar_card_radar-closed-untracked").assertIsDisplayed()
        composeRule.onNodeWithTag("radar_subscription_row_radar-closed-untracked").assertDoesNotExist()
        composeRule.onNodeWithTag("radar_total_sub_badge_radar-closed-untracked").assertDoesNotExist()
        composeRule.onNodeWithText("Subscription data abhi available nahi hai").assertIsDisplayed()
    }

    @Test
    fun `priceHigh zero displays Price band TBA across card, detail, compare screen, and share text`() {
        val tbaIpo = IpoSeedData.createInitialCatalog().first().copy(
            id = "price-tba-ipo",
            companyName = "Upcoming Zero Price Ltd",
            status = IpoStatus.UPCOMING,
            openDate = "20 Dec 2026",
            closeDate = "22 Dec 2026",
            allotmentDate = "23 Dec 2026",
            listingDate = "26 Dec 2026",
            priceLow = 0,
            priceHigh = 0,
            lotSize = 0,
            totalSubX = 0.0,
        )
        val pricedIpo = IpoSeedData.createInitialCatalog().first().copy(
            id = "priced-ipo",
            companyName = "Priced Peer Ltd",
            priceLow = 100,
            priceHigh = 110,
            lotSize = 100,
        )

        // Share text
        val singleShare = buildIpoShareMessage(tbaIpo)
        val boardShare = buildBoardShareMessage(listOf(tbaIpo))
        assertTrue(singleShare.contains("Price band TBA"))
        assertTrue(boardShare.contains("Price band TBA"))

        // Card + Detail sections
        composeRule.setContent {
            IpoPulseTheme {
                androidx.compose.foundation.layout.Column {
                    IpoCard(ipo = tbaIpo, onClick = {}, onShareClick = {})
                    DetailHeroSummaryCard(ipo = tbaIpo)
                    IpoDetailsBreakdownCard(ipo = tbaIpo)
                }
            }
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("TBA").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("Price band TBA").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `compare screen displays Price band TBA when priceHigh is zero`() {
        val tbaIpo = IpoSeedData.createInitialCatalog().first().copy(
            id = "cmp-tba",
            companyName = "Compare TBA Corp",
            status = IpoStatus.UPCOMING,
            priceLow = 0,
            priceHigh = 0,
            totalSubX = 0.0,
        )
        val pricedIpo = IpoSeedData.createInitialCatalog().first().copy(
            id = "cmp-priced",
            companyName = "Compare Priced Corp",
            priceLow = 200,
            priceHigh = 210,
            totalSubX = 3.5,
        )

        composeRule.setContent {
            IpoPulseTheme {
                CompareIposScreen(
                    allIpos = listOf(tbaIpo, pricedIpo),
                    initialIpoId = "cmp-tba",
                    onIpoClick = {},
                    onBack = {},
                )
            }
        }
        composeRule.waitForIdle()

        assertTrue(composeRule.onAllNodesWithText("Price band TBA").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `business overview card shows fallback when blank and never displays tracked via, InvestorGain, or NSE`() {
        val fallbackText = "Business details are not available yet. Check the RHP for details."
        val base = IpoSeedData.createInitialCatalog().first().copy(
            id = "overview-fallback-test",
            companyName = "Apex Industrial Corp",
            overview = "",
            objectsOfIssue = emptyList(),
        )
        val legacyPlaceholder = base.copy(
            overview = "Apex Industrial Corp filing, lot size, issue size, and subscription tracked via InvestorGain • NSE India.",
        )
        val validOverview = base.copy(
            overview = "Apex Industrial Corp manufactures precision valves and flow-control assemblies for water utilities across India.",
        )

        val activeIpo = androidx.compose.runtime.mutableStateOf(base)
        composeRule.setContent {
            IpoPulseTheme {
                CompanyOverviewCard(ipo = activeIpo.value)
            }
        }
        composeRule.waitForIdle()

        // 1. Blank overview shows fallback
        composeRule.onNodeWithTag("business_overview_card").assertIsDisplayed()
        composeRule.onNodeWithText(fallbackText).assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("tracked via", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("InvestorGain", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("NSE", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())

        // 2. Legacy cached placeholder text is suppressed and falls back cleanly
        activeIpo.value = legacyPlaceholder
        composeRule.waitForIdle()
        composeRule.onNodeWithText(fallbackText).assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("tracked via", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("InvestorGain", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("NSE", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())

        // 3. Valid RHP business overview displays as-is
        activeIpo.value = validOverview
        composeRule.waitForIdle()
        composeRule.onNodeWithText(validOverview.overview).assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("tracked via", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `mapDocumentData maps prospectus businessOverview and leaves blank when missing`() {
        val nowMs = istTimeMs(11, 30)
        val rawDoc: Map<String, Any?> = mapOf(
            "version" to 1,
            "lastSuccessAtMs" to nowMs,
            "sourcesOk" to listOf("investorgain_catalog_html", "nse_current"),
            "ipos" to listOf(
                mapOf(
                    "id" to "with-rhp-overview",
                    "companyName" to "Encube Ethicals",
                    "boardType" to "MAINBOARD",
                    "status" to "UPCOMING",
                    "priceLow" to 500,
                    "priceHigh" to 525,
                    "lotSize" to 28,
                    "sources" to listOf("investorgain_catalog_html", "nse_current"),
                    "businessOverview" to mapOf(
                        "text" to "Encube Ethicals develops and manufactures topical pharmaceutical formulations for global healthcare partners.",
                        "pageRef" to 142,
                        "source" to "RHP",
                        "documentUrl" to "https://www.sebi.gov.in/filings/encube-rhp.pdf",
                    ),
                    "objectsOfIssue" to listOf(
                        mapOf(
                            "text" to "Capital expenditure for manufacturing facility expansion",
                            "amountCr" to 250.5,
                            "pageRef" to 88,
                        ),
                    ),
                ),
                mapOf(
                    "id" to "without-rhp-overview",
                    "companyName" to "No Overview Yet Ltd",
                    "boardType" to "SME",
                    "status" to "UPCOMING",
                    "priceLow" to 0,
                    "priceHigh" to 0,
                    "lotSize" to 0,
                    "sources" to listOf("investorgain_catalog_html", "nse_current"),
                ),
            ),
        )

        val snapshot = LiveIpoCloudRepository.mapDocumentData(rawDoc, isFromCache = false, nowMs = nowMs)
        val withOverview = snapshot.ipos.first { it.id == "with-rhp-overview" }
        val withoutOverview = snapshot.ipos.first { it.id == "without-rhp-overview" }

        assertEquals(
            "Encube Ethicals develops and manufactures topical pharmaceutical formulations for global healthcare partners.",
            withOverview.overview,
        )
        assertEquals(
            listOf("Capital expenditure for manufacturing facility expansion (₹250.5 Cr)"),
            withOverview.objectsOfIssue,
        )
        assertEquals("", withoutOverview.overview)
        assertFalse(withoutOverview.overview.contains("tracked via", ignoreCase = true))
        assertFalse(withoutOverview.overview.contains("InvestorGain", ignoreCase = true))
        assertFalse(withoutOverview.overview.contains("NSE", ignoreCase = true))
    }
}
