package com.example

import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.data.local.IpoSeedData
import com.example.data.model.DaySubscription
import com.example.data.model.LiveApplicationCount
import com.example.ui.components.formatRupees
import com.example.ui.screens.AllotmentProbabilityCalculator
import com.example.ui.screens.AllotmentProbabilityCard
import com.example.ui.theme.IpoPulseTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AllotmentProbabilityEstimatorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun pendingSubscription_neverShows100Percent_andHandlesTbaCapital() {
        val upcomingTba = IpoSeedData.createInitialCatalog().first().copy(
            id = "upcoming-tba",
            priceLow = 0,
            priceHigh = 0,
            lotSize = 0,
            retailSubX = 0.0,
            sNiiSubX = 0.0,
            bNiiSubX = 0.0,
            totalSubX = 0.0,
            dailySubscriptions = emptyList(),
            liveApplicationCounts = emptyList(),
        )

        val result = AllotmentProbabilityCalculator.calculate(upcomingTba, panCount = 3)
        assertFalse(result.hasRetailData)
        assertFalse(result.hasSHniData)
        assertFalse(result.hasBHniData)
        assertEquals(0.0, result.multiPanRetailPercent, 0.001)
        assertEquals(0.0, result.sHniPercent, 0.001)
        assertEquals(0.0, result.bHniPercent, 0.001)
        assertTrue(result.rows.all { !it.hasSubscriptionData })
        assertTrue(result.bestStrategyHeadline.contains("pending", ignoreCase = true))

        composeRule.setContent {
            IpoPulseTheme {
                AllotmentProbabilityCard(ipo = upcomingTba)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNode(
            hasAnyAncestor(hasTestTag("odds_pct_retail")) and hasText("Pending"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("odds_pct_shni")) and hasText("Pending"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("odds_pct_bhni")) and hasText("Pending"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeRule.onNodeWithText("100%").assertDoesNotExist()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("odds_row_retail")) and hasText("Capital: TBA", substring = true),
            useUnmergedTree = true,
        ).assertIsDisplayed()
    }

    @Test
    fun missingSHni_doesNotBlockBigHniStrategyRecommendation() {
        val sample = IpoSeedData.createInitialCatalog().first().copy(
            id = "bhni-lead",
            priceHigh = 250,
            lotSize = 60,
            retailSubX = 10.0, // 10% single PAN
            sNiiSubX = 0.0, // missing
            bNiiSubX = 4.0, // 25%
            dailySubscriptions = emptyList(),
            liveApplicationCounts = emptyList(),
        )

        val result = AllotmentProbabilityCalculator.calculate(sample, panCount = 1)
        assertTrue(result.hasRetailData)
        assertFalse(result.hasSHniData)
        assertTrue(result.hasBHniData)
        assertEquals(0.0, result.sHniPercent, 0.001)
        assertEquals(25.0, result.bHniPercent, 0.001)
        assertTrue(
            "Expected Big HNI strategy recommendation, got: ${result.bestStrategyHeadline}",
            result.bestStrategyHeadline.contains("Big HNI", ignoreCase = true),
        )
    }

    @Test
    fun liveApplicationCounts_andCombinedNiiFallback_driveAccurateOdds() {
        val withLiveApps = IpoSeedData.createInitialCatalog().first().copy(
            id = "live-app-wise",
            priceHigh = 100,
            lotSize = 150,
            retailSubX = 20.0, // share-wise is 20x
            sNiiSubX = 0.0,
            bNiiSubX = 0.0,
            dailySubscriptions = listOf(
                DaySubscription(
                    dayLabel = "Day 2",
                    qibX = 3.0,
                    niiX = 5.0, // combined NII fallback
                    retailX = 10.0,
                    totalX = 8.0,
                ),
            ),
            liveApplicationCounts = listOf(
                LiveApplicationCount(
                    categoryId = "retail",
                    categoryLabel = "Retail",
                    reservedApplications = 100_000L,
                    appliedApplications = 500_000L, // true app-wise multiple = 5.0x -> 20%
                ),
            ),
        )

        val result = AllotmentProbabilityCalculator.calculate(withLiveApps, panCount = 1)
        assertEquals(20.0, result.singlePanRetailPercent, 0.01)
        val retailRow = result.rows.first { it.id == "retail" }
        assertTrue(retailRow.isApplicationBased)
        assertTrue(retailRow.subtitle.contains("app-wise"))

        // sHNI & bHNI fall back to combined NII (5.0x -> 20%)
        assertTrue(result.hasSHniData)
        assertTrue(result.hasBHniData)
        assertEquals(20.0, result.sHniPercent, 0.01)
        assertEquals(20.0, result.bHniPercent, 0.01)
        assertTrue(result.rows.first { it.id == "shni" }.subtitle.contains("NII est."))
    }

    @Test
    fun panChipsAndLiveIpoUpdates_recomputeOddsAndCapitalDynamically() {
        val base = IpoSeedData.createInitialCatalog().first().copy(
            id = "interactive-odds",
            priceHigh = 250,
            lotSize = 60, // minInvestment = 15,000
            retailSubX = 10.0, // 10% for 1 PAN, 27.1% for 3 PANs, 40.95% for 5 PANs
            sNiiSubX = 20.0,
            bNiiSubX = 25.0,
            dailySubscriptions = emptyList(),
            liveApplicationCounts = emptyList(),
        )
        var ipoState by mutableStateOf(base)

        composeRule.setContent {
            IpoPulseTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.verticalScroll(
                        androidx.compose.foundation.rememberScrollState(),
                    ),
                ) {
                    AllotmentProbabilityCard(ipo = ipoState)
                }
            }
        }
        composeRule.waitForIdle()

        // 1 PAN -> Retail 10%, sHNI 5.0%, bHNI 4.0%
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("odds_pct_retail")) and hasText("10%"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("odds_pct_shni")) and hasText("5.0%"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("odds_pct_bhni")) and hasText("4.0%"),
            useUnmergedTree = true,
        ).assertIsDisplayed()

        // Tap 3 PANs -> Retail 27%, sHNI 14%, bHNI 12% and scaled capitals
        composeRule.onNodeWithTag("odds_pan_row")
            .performScrollToNode(hasTestTag("odds_pan_chip_3"))
        composeRule.onNodeWithTag("odds_pan_chip_3").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("odds_pct_retail")) and hasText("27%"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("odds_row_retail")) and hasText(formatRupees(45_000), substring = true),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("odds_pct_shni")) and hasText("14%"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("odds_row_shni")) and hasText("Small HNI (sHNI • 3 PANs)"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("odds_row_shni")) and hasText(formatRupees(base.minInvestment * base.sHniMinLots * 3), substring = true),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("odds_pct_bhni")) and hasText("12%"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("odds_row_bhni")) and hasText("Big HNI (bHNI • 3 PANs)"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("odds_row_bhni")) and hasText(formatRupees(base.minInvestment * base.bHniMinLots * 3), substring = true),
            useUnmergedTree = true,
        ).assertIsDisplayed()

        // Tap 5 PANs -> Retail 41%, sHNI 23%, bHNI 18%
        composeRule.onNodeWithTag("odds_pan_row")
            .performScrollToNode(hasTestTag("odds_pan_chip_5"))
        composeRule.onNodeWithTag("odds_pan_chip_5").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("odds_pct_retail")) and hasText("41%"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("odds_pct_shni")) and hasText("23%"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("odds_pct_bhni")) and hasText("18%"),
            useUnmergedTree = true,
        ).assertIsDisplayed()

        // Live refresh updates priceHigh/lotSize without changing id or subX -> capital recomputes
        composeRule.runOnUiThread {
            ipoState = ipoState.copy(priceHigh = 400, lotSize = 50) // minInvestment = 20,000 -> 5 PANs = 100,000
        }
        composeRule.waitForIdle()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("odds_row_retail")) and hasText(formatRupees(100_000), substring = true),
            useUnmergedTree = true,
        ).assertIsDisplayed()
    }

    @Test
    fun multiPanScaling_increasesSmallHniAndBigHniOddsAndCapital() {
        val sample = IpoSeedData.createInitialCatalog().first().copy(
            id = "hni-multipan",
            priceHigh = 250,
            lotSize = 60, // minInvestment = 15,000
            retailSubX = 10.0,
            sNiiSubX = 20.0, // 5% single PAN
            bNiiSubX = 4.0, // 25% single PAN
            dailySubscriptions = emptyList(),
            liveApplicationCounts = emptyList(),
        )
        val onePan = AllotmentProbabilityCalculator.calculate(sample, panCount = 1)
        val fourPans = AllotmentProbabilityCalculator.calculate(sample, panCount = 4)

        assertEquals(5.0, onePan.sHniPercent, 0.01)
        assertEquals(25.0, onePan.bHniPercent, 0.01)

        // sHNI: 1 - (1 - 0.05)^4 = 18.549%
        assertEquals(18.55, fourPans.sHniPercent, 0.05)
        assertEquals(5.0, fourPans.singlePanSHniPercent, 0.01)
        // bHNI: 1 - (1 - 0.25)^4 = 68.359%
        assertEquals(68.36, fourPans.bHniPercent, 0.05)
        assertEquals(25.0, fourPans.singlePanBHniPercent, 0.01)

        val sHniRow1 = onePan.rows.first { it.id == "shni" }
        val sHniRow4 = fourPans.rows.first { it.id == "shni" }
        assertEquals(sHniRow1.capitalRequired * 4, sHniRow4.capitalRequired)

        val bHniRow1 = onePan.rows.first { it.id == "bhni" }
        val bHniRow4 = fourPans.rows.first { it.id == "bhni" }
        assertEquals(bHniRow1.capitalRequired * 4, bHniRow4.capitalRequired)
    }
}
