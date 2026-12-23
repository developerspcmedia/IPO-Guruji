package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.data.local.IpoSeedData
import com.example.data.model.FinancialYearReport
import com.example.data.model.IpoEntity
import com.example.data.model.ValuationMetrics
import com.example.data.repository.LiveIpoCloudRepository
import com.example.ui.screens.FinancialsSectionCard
import com.example.ui.screens.IpoDetailScreen
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.DetailTab
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FinancialCardsEmptyStateTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val expectedNeutralLine =
        "Financial details are available after the RHP is parsed. Check the RHP for details."

    private val removedPlaceholders = listOf(
        "will update after price-band & RHP ratio verification",
        "awaiting DRHP breakdown for this live IPO",
        "will populate once the Red Herring Prospectus (RHP) is published on SEBI / exchanges",
        "RHP ratio verification",
        "DRHP breakdown",
        "will populate",
    )

    private fun ipoWithoutFinancials(): IpoEntity = IpoSeedData.createInitialCatalog().first().copy(
        financialYears = emptyList(),
        valuation = ValuationMetrics(
            eps = 0.0,
            peRatio = 0.0,
            ronwPercent = 0.0,
            roePercent = 0.0,
            debtToEquity = 0.0,
            navPerShare = 0.0,
            priceToBook = 0.0,
            marketCapCr = 0.0,
        ),
    )

    @Test
    fun `missing financial and valuation data shows only neutral line on ratios, table, and chart`() {
        val emptyIpo = ipoWithoutFinancials()

        composeTestRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                FinancialsSectionCard(ipo = emptyIpo)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("valuation_ratios_empty_text")
            .assertIsDisplayed()
            .assertTextEquals(expectedNeutralLine)
        composeTestRule.onNodeWithTag("financial_statement_empty_text")
            .assertIsDisplayed()
            .assertTextEquals(expectedNeutralLine)

        composeTestRule.onNodeWithTag("financials_toggle_chart").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("financial_chart_empty_text")
            .assertIsDisplayed()
            .assertTextEquals(expectedNeutralLine)

        removedPlaceholders.forEach { oldSentence ->
            assertTrue(
                "Removed placeholder must not appear: $oldSentence",
                composeTestRule.onAllNodesWithText(oldSentence, substring = true, ignoreCase = true)
                    .fetchSemanticsNodes()
                    .isEmpty(),
            )
        }

        listOf("EPS (Post-Issue)", "P/E Ratio", "Particulars", "0.0", "0.00", "₹0", "0.0x", "0.0%").forEach { forbidden ->
            assertTrue(
                "Forbidden empty-card content must not appear: $forbidden",
                composeTestRule.onAllNodesWithText(forbidden, substring = true)
                    .fetchSemanticsNodes()
                    .isEmpty(),
            )
        }
    }

    @Test
    fun `parsed Firestore bundle item without financial fields renders neutral line with no numbers`() {
        val bundleItem = mapOf<String, Any?>(
            "id" to "sample-live-ipo",
            "companyName" to "Sample Engineering Ltd",
            "boardType" to "MAINBOARD",
            "status" to "LIVE",
            "openDate" to "12 Dec 2026",
            "closeDate" to "15 Dec 2026",
            "allotmentDate" to "16 Dec 2026",
            "listingDate" to "18 Dec 2026",
            "priceLow" to 200,
            "priceHigh" to 210,
            "lotSize" to 70,
            "issueSizeCr" to 450.0,
        )
        val parsed = LiveIpoCloudRepository.parseBundleItem(
            item = bundleItem,
            index = 0,
            updatedAgoLabel = "Just now",
        )
        assertNotNull(parsed)

        composeTestRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                FinancialsSectionCard(ipo = parsed!!)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("valuation_ratios_empty_text")
            .assertIsDisplayed()
            .assertTextEquals(expectedNeutralLine)
        composeTestRule.onNodeWithTag("financial_statement_empty_text")
            .assertIsDisplayed()
            .assertTextEquals(expectedNeutralLine)

        composeTestRule.onNodeWithTag("financials_toggle_chart").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("financial_chart_empty_text")
            .assertIsDisplayed()
            .assertTextEquals(expectedNeutralLine)
    }

    @Test
    fun `all-zero financial year rows also render the neutral line with no numbers`() {
        val zeroRowsIpo = ipoWithoutFinancials().copy(
            financialYears = listOf(
                FinancialYearReport("FY24", 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
                FinancialYearReport("FY25", 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
            ),
        )

        composeTestRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                FinancialsSectionCard(ipo = zeroRowsIpo)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("financial_statement_empty_text")
            .assertIsDisplayed()
            .assertTextEquals(expectedNeutralLine)

        composeTestRule.onNodeWithTag("financials_toggle_chart").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("financial_chart_empty_text")
            .assertIsDisplayed()
            .assertTextEquals(expectedNeutralLine)

        assertTrue(
            composeTestRule.onAllNodesWithText("0.0", substring = true)
                .fetchSemanticsNodes()
                .isEmpty(),
        )
    }

    @Test
    fun `IpoDetailScreen Financials tab defaults to Table and toggles to Chart cleanly`() {
        val emptyIpo = ipoWithoutFinancials()

        composeTestRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoDetailScreen(
                    ipo = emptyIpo,
                    selectedTab = DetailTab.FINANCIALS,
                    onSelectTab = {},
                    onBack = {},
                    onUpdateLots = {},
                    onAdImpression = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("financials_section_card"))
        composeTestRule.onNodeWithTag("valuation_ratios_empty_text")
            .assertIsDisplayed()
            .assertTextEquals(expectedNeutralLine)
        composeTestRule.onNodeWithTag("financial_statement_empty_text")
            .assertIsDisplayed()
            .assertTextEquals(expectedNeutralLine)

        composeTestRule.onNodeWithTag("financials_toggle_chart").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("financial_chart_empty_text")
            .assertIsDisplayed()
            .assertTextEquals(expectedNeutralLine)

        removedPlaceholders.forEach { oldSentence ->
            assertTrue(
                "Removed placeholder must not appear on Financials tab: $oldSentence",
                composeTestRule.onAllNodesWithText(oldSentence, substring = true, ignoreCase = true)
                    .fetchSemanticsNodes()
                    .isEmpty(),
            )
        }
    }
}
