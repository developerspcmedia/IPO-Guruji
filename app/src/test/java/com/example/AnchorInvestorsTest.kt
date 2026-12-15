package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.local.IpoSeedData
import com.example.data.model.AnchorInvestor
import com.example.data.model.IpoDateUtils
import com.example.data.model.IpoEntity
import com.example.data.model.IpoStatus
import com.example.data.repository.LiveIpoCloudRepository
import com.example.ui.screens.AnchorInvestorsCard
import com.example.ui.screens.IpoDetailScreen
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.DetailTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AnchorInvestorsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val refNowMs: Long =
        IpoDateUtils.parseFlexibleDateMs("14 Dec 2026")!! + (12L * 3_600_000L)

    private fun sampleAnchors(count: Int): List<AnchorInvestor> = (1..count).map { idx ->
        AnchorInvestor(
            name = "Anchor Fund $idx Equity Scheme",
            sharesAllotted = 100_000L * idx,
            amountCr = 12.5,
            pctAllocated = 1.92,
            pctOfIssue = 0.58,
        )
    }

    private fun sampleActiveIpo(
        anchors: List<AnchorInvestor>,
        anchorCount: Int = anchors.size,
        anchorTotalCr: Double = anchors.sumOf { it.amountCr ?: 0.0 },
    ): IpoEntity = IpoSeedData.createInitialCatalog().first().copy(
        status = IpoStatus.LIVE,
        openDate = "14 Dec 2026",
        closeDate = "16 Dec 2026",
        allotmentDate = "17 Dec 2026",
        listingDate = "21 Dec 2026",
        anchorInvestors = anchors,
        anchorCount = anchorCount,
        anchorTotalCr = anchorTotalCr,
    )

    @Test
    fun `parseBundleItem parses anchorInvestors, anchorCount, and anchorTotalCr and supports old Firestore data`() {
        val rawWithAnchors = mapOf(
            "id" to "atomberg-technologies-mainboard",
            "companyName" to "Atomberg Technologies Ltd",
            "boardType" to "MAINBOARD",
            "status" to "LIVE",
            "openDate" to "14 Dec 2026",
            "closeDate" to "16 Dec 2026",
            "allotmentDate" to "17 Dec 2026",
            "listingDate" to "21 Dec 2026",
            "priceLow" to 240,
            "priceHigh" to 255,
            "lotSize" to 58,
            "issueSizeCr" to 1200.0,
            "anchorCount" to 2L,
            "anchorTotalCr" to 81.5,
            "anchorInvestors" to listOf(
                mapOf(
                    "name" to "HDFC Mutual Fund",
                    "sharesAllotted" to 1_800_000L,
                    "amountCr" to 45.5,
                    "pctAllocated" to 55.83,
                    "pctOfIssue" to 16.75,
                ),
                mapOf(
                    "name" to "SBI Large Cap Fund",
                    "sharesAllotted" to 1_400_000L,
                    "amountCr" to 36.0,
                    "pctAllocated" to 44.17,
                    "pctOfIssue" to 13.25,
                ),
            ),
        )

        val parsed = LiveIpoCloudRepository.parseBundleItem(rawWithAnchors)
        assertNotNull(parsed)
        assertEquals(2, parsed!!.anchorCount)
        assertEquals(81.5, parsed.anchorTotalCr, 0.001)
        assertEquals(2, parsed.anchorInvestors.size)
        assertEquals("HDFC Mutual Fund", parsed.anchorInvestors[0].name)
        assertEquals(1_800_000L, parsed.anchorInvestors[0].sharesAllotted)
        assertEquals(45.5, parsed.anchorInvestors[0].amountCr!!, 0.001)
        assertEquals(55.83, parsed.anchorInvestors[0].pctAllocated!!, 0.001)
        assertEquals(16.75, parsed.anchorInvestors[0].pctOfIssue!!, 0.001)

        // Old Firestore document without any anchor fields must still parse cleanly
        val oldItem = rawWithAnchors.toMutableMap().apply {
            remove("anchorInvestors")
            remove("anchorCount")
            remove("anchorTotalCr")
        }
        val parsedOld = LiveIpoCloudRepository.parseBundleItem(oldItem)
        assertNotNull(parsedOld)
        assertTrue(parsedOld!!.anchorInvestors.isEmpty())
        assertEquals(0, parsedOld.anchorCount)
        assertEquals(0.0, parsedOld.anchorTotalCr, 0.001)

        // Partial/nullable fields inside an anchor row must not crash
        val partialAnchorItem = rawWithAnchors.toMutableMap().apply {
            this["anchorInvestors"] = listOf(
                mapOf("name" to "Minimal Anchor Fund"),
            )
            remove("anchorCount")
            remove("anchorTotalCr")
        }
        val parsedPartial = LiveIpoCloudRepository.parseBundleItem(partialAnchorItem)
        assertNotNull(parsedPartial)
        assertEquals(1, parsedPartial!!.anchorInvestors.size)
        assertEquals(1, parsedPartial.anchorCount)
        assertEquals(0.0, parsedPartial.anchorTotalCr, 0.001)
        assertNull(parsedPartial.anchorInvestors.single().sharesAllotted)
        assertNull(parsedPartial.anchorInvestors.single().amountCr)
    }

    @Test
    fun `IPO with 52 anchor rows shows header, first 10 rows, Show all 52 button, expands to 52, and collapses with Show less`() {
        val anchors52 = sampleAnchors(52)
        val ipo = sampleActiveIpo(
            anchors = anchors52,
            anchorCount = 52,
            anchorTotalCr = 650.0,
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoDetailScreen(
                    ipo = ipo,
                    selectedTab = DetailTab.ALL,
                    onSelectTab = {},
                    onBack = {},
                    onUpdateLots = {},
                    onAdImpression = {},
                    nowMs = refNowMs,
                )
            }
        }
        composeRule.waitForIdle()

        // Card appears in DetailTab.ALL below Subscription and above Offer Documents
        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("live_subscription_card"))
        composeRule.onNodeWithTag("live_subscription_card").assertIsDisplayed()

        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("anchor_investors_card"))
        composeRule.onNodeWithTag("anchor_investors_card").assertIsDisplayed()

        composeRule.onNodeWithTag("anchor_investors_title").assertTextEquals("Anchor Investors")
        composeRule.onNodeWithTag("anchor_investors_header")
            .assertIsDisplayed()
            .assertTextEquals("52 investors · ₹650.0 Cr total")

        // First 10 rows exist; 11th row (index 10) does not exist before expanding
        for (i in 0 until 10) {
            composeRule.onNodeWithTag("anchor_investor_row_$i").assertExists()
        }
        composeRule.onNodeWithTag("anchor_investor_row_10").assertDoesNotExist()
        composeRule.onNodeWithTag("anchor_investor_row_51").assertDoesNotExist()

        // Button reads "Show all 52"
        composeRule.onNodeWithTag("anchor_investors_toggle_btn")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Show all 52").assertIsDisplayed()

        // Footer source line is present
        composeRule.onNodeWithTag("anchor_investors_footer")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("Source: InvestorGain. Anchor allocation is shown as reported by the source.")

        // Click "Show all 52" -> expands all 52 rows and changes label to "Show less"
        composeRule.onNodeWithTag("anchor_investors_toggle_btn").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("anchor_investor_row_10").assertExists()
        composeRule.onNodeWithTag("anchor_investor_row_51").assertExists()
        composeRule.onNodeWithText("Show less").assertExists()

        // Click "Show less" -> collapses back to first 10 rows
        composeRule.onNodeWithTag("anchor_investors_toggle_btn").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("anchor_investor_row_9").assertExists()
        composeRule.onNodeWithTag("anchor_investor_row_10").assertDoesNotExist()
        composeRule.onNodeWithText("Show all 52").assertExists()

        // Offer Documents card still appears below Anchor Investors
        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("offer_documents_card"))
        composeRule.onNodeWithTag("offer_documents_card").assertIsDisplayed()
    }

    @Test
    fun `empty anchor list shows bidding-day line, footer, and no 0 investors`() {
        val emptyAnchorIpo = sampleActiveIpo(
            anchors = emptyList(),
            anchorCount = 0,
            anchorTotalCr = 0.0,
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                AnchorInvestorsCard(ipo = emptyAnchorIpo)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("anchor_investors_card").assertIsDisplayed()
        composeRule.onNodeWithText("Anchor Investors").assertIsDisplayed()
        composeRule.onNodeWithTag("anchor_investors_empty_text")
            .assertIsDisplayed()
            .assertTextEquals("Anchor details will appear on bidding day.")
        composeRule.onNodeWithTag("anchor_investors_header").assertDoesNotExist()
        composeRule.onNodeWithTag("anchor_investors_toggle_btn").assertDoesNotExist()
        assertTrue(
            composeRule.onAllNodesWithText("0 investors", substring = true, ignoreCase = true)
                .fetchSemanticsNodes()
                .isEmpty(),
        )
        composeRule.onNodeWithTag("anchor_investors_footer")
            .assertIsDisplayed()
            .assertTextEquals("Source: InvestorGain. Anchor allocation is shown as reported by the source.")
    }

    @Test
    fun `LISTED IPO shows no Anchor Investors section`() {
        val listedIpo = IpoSeedData.createInitialCatalog().first().copy(
            status = IpoStatus.CLOSED,
            openDate = "01 Dec 2026",
            closeDate = "03 Dec 2026",
            allotmentDate = "04 Dec 2026",
            listingDate = "08 Dec 2026",
            anchorInvestors = sampleAnchors(15),
            anchorCount = 15,
            anchorTotalCr = 187.5,
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoDetailScreen(
                    ipo = listedIpo,
                    selectedTab = DetailTab.ALL,
                    onSelectTab = {},
                    onBack = {},
                    onUpdateLots = {},
                    onAdImpression = {},
                    nowMs = refNowMs,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("live_subscription_card"))
        composeRule.onNodeWithTag("live_subscription_card").assertIsDisplayed()

        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("registrar_contact_card"))
        composeRule.onNodeWithTag("registrar_contact_card").assertIsDisplayed()

        composeRule.onNodeWithTag("anchor_investors_card").assertDoesNotExist()
        assertTrue(
            composeRule.onAllNodesWithText("Anchor Investors")
                .fetchSemanticsNodes()
                .isEmpty(),
        )
    }
}
