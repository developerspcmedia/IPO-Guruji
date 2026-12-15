package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import com.example.data.local.IpoSeedData
import com.example.data.model.FinancialYearReport
import com.example.data.model.IpoEntity
import com.example.data.model.ValuationMetrics
import com.example.ui.screens.FinancialChartCard
import com.example.ui.screens.FinancialStatementTableCard
import com.example.ui.screens.IpoDetailScreen
import com.example.ui.screens.ValuationRatiosCard
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.DetailTab
import org.junit.Assert.assertFalse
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
    fun `missing financial and valuation data shows only neutral line and no placeholders or numbers on all three cards`() {
        val emptyIpo = ipoWithoutFinancials()

        composeTestRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                Column {
                    ValuationRatiosCard(ipo = emptyIpo)
                    FinancialChartCard(ipo = emptyIpo)
                    FinancialStatementTableCard(ipo = emptyIpo)
                }
            }
        }
        composeTestRule.waitForIdle()

        // Neutral line appears on all three cards
        composeTestRule.onNodeWithTag("valuation_ratios_empty_text")
            .assertIsDisplayed()
            .assertTextEquals(expectedNeutralLine)
        composeTestRule.onNodeWithTag("financial_chart_empty_text")
            .assertIsDisplayed()
            .assertTextEquals(expectedNeutralLine)
        composeTestRule.onNodeWithTag("financial_statement_empty_text")
            .assertIsDisplayed()
            .assertTextEquals(expectedNeutralLine)

        // None of the removed placeholder sentences appear anywhere
        removedPlaceholders.forEach { oldSentence ->
            assertTrue(
                "Removed placeholder must not appear: $oldSentence",
                composeTestRule.onAllNodesWithText(oldSentence, substring = true, ignoreCase = true)
                    .fetchSemanticsNodes()
                    .isEmpty(),
            )
        }

        // Body text of each empty card contains no digits/numbers
        listOf(
            "valuation_ratios_empty_text",
            "financial_chart_empty_text",
            "financial_statement_empty_text",
        ).forEach { tag ->
            val texts = composeTestRule.onNodeWithTag(tag)
                .fetchSemanticsNode()
                .config[SemanticsProperties.Text]
                .joinToString(" ") { it.text }
            assertFalse("Expected no digits in $tag body: $texts", texts.any { it.isDigit() })
        }

        // No metric labels or zero-formatted numbers render inside empty cards
        listOf("EPS (Post-Issue)", "P/E Ratio", "Particulars", "0.0", "0.00", "₹0").forEach { forbidden ->
            assertTrue(
                "Forbidden empty-card content must not appear: $forbidden",
                composeTestRule.onAllNodesWithText(forbidden, substring = true)
                    .fetchSemanticsNodes()
                    .isEmpty(),
            )
        }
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
                Column {
                    FinancialChartCard(ipo = zeroRowsIpo)
                    FinancialStatementTableCard(ipo = zeroRowsIpo)
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("financial_chart_empty_text")
            .assertIsDisplayed()
            .assertTextEquals(expectedNeutralLine)
        composeTestRule.onNodeWithTag("financial_statement_empty_text")
            .assertIsDisplayed()
            .assertTextEquals(expectedNeutralLine)
        assertTrue(
            composeTestRule.onAllNodesWithText("0.0", substring = true)
                .fetchSemanticsNodes()
                .isEmpty(),
        )
    }

    @Test
    fun `IpoDetailScreen Financials tab shows neutral line and zero removed placeholders when data is missing`() {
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
            .performScrollToNode(hasTestTag("financial_chart_card"))
        composeTestRule.onNodeWithTag("financial_chart_empty_text")
            .assertIsDisplayed()
            .assertTextEquals(expectedNeutralLine)

        composeTestRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("financial_statement_card"))
        composeTestRule.onNodeWithTag("financial_statement_empty_text")
            .assertIsDisplayed()
            .assertTextEquals(expectedNeutralLine)

        composeTestRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("valuation_ratios_card"))
        composeTestRule.onNodeWithTag("valuation_ratios_empty_text")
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
