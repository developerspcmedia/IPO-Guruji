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
import com.example.ui.screens.IpoDetailScreen
import com.example.ui.screens.IpoDetailsBreakdownCard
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
    fun `all tab follows requested card order and removes duplicate cards`() {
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
            "live_subscription_card",
            "application_breakup_card",
            "lots_and_amount_card",
            "allotment_odds_card",
            "financials_section_card",
            "business_overview_card",
            "offer_documents_card",
            "smart_ipo_alerts_card",
            "ipo_disclaimer_card",
        )

        orderedTags.forEach { tag ->
            composeRule.onNodeWithTag("detail_lazy_column")
                .performScrollToNode(hasTestTag(tag))
            composeRule.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
        }

        // Removed standalone/duplicate cards must not exist
        composeRule.onNodeWithTag("fresh_ofs_visual_card").assertDoesNotExist()
        composeRule.onNodeWithTag("ipo_detail_public_data_note").assertDoesNotExist()
        composeRule.onNodeWithTag("registrar_contact_card").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_check_allotment_fab").assertDoesNotExist()
    }

    @Test
    fun `lots and amount card shows segmented chips and collapsible all categories table`() {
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
            .performScrollToNode(hasTestTag("lots_and_amount_card"))

        composeRule.onNodeWithTag("lot_tier_retail_min").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lot_tier_retail_max").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lot_tier_shni_min").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lot_tier_bhni_min").performScrollTo().assertIsDisplayed()

        // Table is collapsed by default
        composeRule.onNodeWithTag("category_lot_table").assertDoesNotExist()

        // Clicking a category chip updates lots
        composeRule.onNodeWithTag("lot_tier_bhni_min").performClick()
        assertEquals(sample.bHniMinLots, appliedLots)

        // Expanding "All categories" reveals the table
        composeRule.onNodeWithTag("toggle_all_categories_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("category_lot_table").assertIsDisplayed()
    }

    @Test
    fun `estimated applications section starts collapsed and omits duplicate times columns`() {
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

        // Collapsed by default
        composeRule.onNodeWithTag("breakup_row_retail").assertDoesNotExist()

        // Expand section
        composeRule.onNodeWithTag("application_breakup_card").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("breakup_row_retail").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Reserved Apps").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Total Applied").performScrollTo().assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Retail Times").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Times").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `fresh vs ofs split renders cleanly inside ipo details card`() {
        val sample = sampleMainboardIpo()

        composeRule.setContent {
            IpoPulseTheme(darkTheme = true) {
                IpoDetailsBreakdownCard(ipo = sample)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ipo_details_breakdown_card").assertIsDisplayed()
        composeRule.onNodeWithText("Fresh ₹650.0 Cr (65%) · OFS ₹350.0 Cr (35%)").assertIsDisplayed()
    }
}
