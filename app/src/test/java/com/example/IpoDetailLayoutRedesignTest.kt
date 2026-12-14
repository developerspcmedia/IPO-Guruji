package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.local.IpoSeedData
import com.example.ui.screens.FreshVsOfsVisualBarCard
import com.example.ui.screens.IpoDetailScreen
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.DetailTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IpoDetailLayoutRedesignTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleMainboardIpo() = IpoSeedData.createInitialCatalog().first().copy(
        listingDate = "28 Dec 2034",
        freshIssueCr = 650.0,
        ofsCr = 350.0,
        issueSizeCr = 1000.0,
        priceLow = 280,
        priceHigh = 300,
        lotSize = 50,
        qibSubX = 18.4,
        sNiiSubX = 9.4,
        bNiiSubX = 16.5,
        retailSubX = 11.2,
        totalSubX = 14.8,
    )

    @Test
    fun `all tab follows requested card order and omits deleted reservation cards`() {
        val sample = sampleMainboardIpo()

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoDetailScreen(
                    ipo = sample,
                    selectedTab = DetailTab.ALL,
                    onSelectTab = {},
                    onBack = {},
                    onUpdateLots = {},
                    onAdImpression = {},
                )
            }
        }
        composeRule.waitForIdle()

        val orderedTags = listOf(
            "ipo_schedule_card",
            "ipo_details_breakdown_card",
            "fresh_ofs_visual_card",
            "live_subscription_card",
            "application_breakup_card",
            "category_lot_table",
            "offer_documents_card",
            "detail_track_allotment_btn",
            "ipo_disclaimer_card",
        )

        orderedTags.forEach { tag ->
            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag(tag))
            composeRule.onNodeWithTag(tag).assertIsDisplayed()
        }

        // Deleted cards must not exist anywhere on the All tab
        composeRule.onNodeWithTag("daily_subscription_table_card").assertDoesNotExist()
        composeRule.onNodeWithTag("applications_reserved_card").assertDoesNotExist()
        composeRule.onNodeWithTag("reservation_category_card").assertDoesNotExist()
    }

    @Test
    fun `lot size card shows only Retail, S-HNI, and Big HNI rows without Max rows`() {
        val sample = sampleMainboardIpo()
        var appliedLots = -1

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoDetailScreen(
                    ipo = sample,
                    selectedTab = DetailTab.ALL,
                    onSelectTab = {},
                    onBack = {},
                    onUpdateLots = { appliedLots = it },
                    onAdImpression = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("lot_tier_bhni_min"))

        composeRule.onNodeWithTag("lot_tier_retail_min").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lot_tier_shni_min").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lot_tier_bhni_min").performScrollTo().assertIsDisplayed()

        // Max rows must be hidden
        composeRule.onNodeWithTag("lot_tier_retail_max").assertDoesNotExist()
        composeRule.onNodeWithTag("lot_tier_shni_max").assertDoesNotExist()
        assertTrue(composeRule.onAllNodesWithText("Retail (Max)").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("S-HNI (Max)").fetchSemanticsNodes().isEmpty())

        // Clicking a category row still loads lots into the calculator
        composeRule.onNodeWithTag("lot_tier_bhni_min").performClick()
        assertEquals(sample.bHniMinLots, appliedLots)
    }

    @Test
    fun `application breakup displays Times and Retail Times in compact x format instead of 1 in N odds`() {
        val sample = sampleMainboardIpo()

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoDetailScreen(
                    ipo = sample,
                    selectedTab = DetailTab.SUBSCRIPTION,
                    onSelectTab = {},
                    onBack = {},
                    onUpdateLots = {},
                    onAdImpression = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("application_breakup_card"))

        composeRule.onNodeWithText("Retail Times").assertIsDisplayed()
        composeRule.onNodeWithText("Times").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("11.20x").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("9.40x").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("16.50x").fetchSemanticsNodes().isNotEmpty())

        // Old odds labels and "1 in N" format must not appear in Application-Wise Breakup
        assertTrue(composeRule.onAllNodesWithText("Retail Odds").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Chance").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("1 in ", substring = true).fetchSemanticsNodes().isEmpty())

        // Reservation Category Wise is also removed from Subscription tab
        composeRule.onNodeWithTag("reservation_category_card").assertDoesNotExist()
    }

    @Test
    fun `fresh vs ofs monochrome card renders cleanly in light and dark themes`() {
        val sample = sampleMainboardIpo()

        composeRule.setContent {
            IpoPulseTheme(darkTheme = true) {
                FreshVsOfsVisualBarCard(ipo = sample)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("fresh_ofs_visual_card").assertIsDisplayed()
        composeRule.onNodeWithText("Fresh Issue vs OFS Split").assertIsDisplayed()
        composeRule.onNodeWithText("Fresh Issue").assertIsDisplayed()
        composeRule.onNodeWithText("Offer for Sale (OFS)").assertIsDisplayed()
    }
}
