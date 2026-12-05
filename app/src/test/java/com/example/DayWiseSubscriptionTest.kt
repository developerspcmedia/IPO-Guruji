package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import com.example.data.local.IpoSeedData
import com.example.data.model.DaySubscription
import com.example.data.repository.LiveIpoCloudRepository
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
class DayWiseSubscriptionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `parseBundleItem deserializes Firestore dailySubscriptions and falls back to empty when missing`() {
        val withDaily = mapOf(
            "id" to "sample-mainboard",
            "companyName" to "Sample Tech IPO",
            "boardType" to "MAINBOARD",
            "status" to "CLOSED",
            "openDate" to "1 Dec 2026",
            "closeDate" to "3 Dec 2026",
            "allotmentDate" to "4 Dec 2026",
            "listingDate" to "8 Dec 2026",
            "priceLow" to 280,
            "priceHigh" to 300,
            "lotSize" to 50,
            "issueSizeCr" to 1000.0,
            "qibSubX" to 166.19,
            "bNiiSubX" to 597.39,
            "sNiiSubX" to 386.69,
            "retailSubX" to 115.63,
            "totalSubX" to 218.26,
            "dailySubscriptions" to listOf(
                mapOf(
                    "dayLabel" to "Day 1",
                    "dateLabel" to "01-12-26",
                    "timeLabel" to "05:00 PM",
                    "qibX" to 10.52,
                    "niiX" to 11.41,
                    "bNiiX" to 10.07,
                    "sNiiX" to 14.08,
                    "retailX" to 8.42,
                    "totalX" to 9.66,
                ),
                mapOf(
                    "dayLabel" to "Day 2",
                    "dateLabel" to "02-12-26",
                    "timeLabel" to "05:00 PM",
                    "qibX" to 10.61,
                    "niiX" to 60.42,
                    "bNiiX" to 57.58,
                    "sNiiX" to 66.08,
                    "retailX" to 30.69,
                    "totalX" to 31.32,
                ),
            ),
        )

        val snapshotWithDaily = LiveIpoCloudRepository.mapDocumentData(
            data = mapOf(
                "sourcesOk" to listOf("investorgain_subscription"),
                "ipos" to listOf(withDaily),
            ),
            isFromCache = false,
        )
        val parsed = snapshotWithDaily.ipos.single()
        assertEquals(2, parsed.dailySubscriptions.size)
        assertEquals("Day 1", parsed.dailySubscriptions[0].dayLabel)
        assertEquals("01-12-26", parsed.dailySubscriptions[0].dateLabel)
        assertEquals("05:00 PM", parsed.dailySubscriptions[0].timeLabel)
        assertEquals(11.41, parsed.dailySubscriptions[0].niiX, 0.001)
        assertEquals(10.07, parsed.dailySubscriptions[0].bNiiX, 0.001)
        assertEquals(14.08, parsed.dailySubscriptions[0].sNiiX, 0.001)

        val withoutDaily = withDaily.toMutableMap().apply { remove("dailySubscriptions") }
        val snapshotWithoutDaily = LiveIpoCloudRepository.mapDocumentData(
            data = mapOf(
                "sourcesOk" to listOf("investorgain_subscription"),
                "ipos" to listOf(withoutDaily),
            ),
            isFromCache = false,
        )
        assertTrue(snapshotWithoutDaily.ipos.single().dailySubscriptions.isEmpty())
    }

    @Test
    fun `daily subscription card renders 5-column stacked NII table without extra button or duplicate footer`() {
        val sample = IpoSeedData.createInitialCatalog().first().copy(
            dailySubscriptions = listOf(
                DaySubscription(
                    dayLabel = "Day 1",
                    dateLabel = "01-12-26",
                    timeLabel = "05:00 PM",
                    qibX = 10.52,
                    niiX = 11.41,
                    bNiiX = 10.07,
                    sNiiX = 14.08,
                    retailX = 8.42,
                    totalX = 9.66,
                ),
                DaySubscription(
                    dayLabel = "Day 2",
                    dateLabel = "02-12-26",
                    timeLabel = "05:00 PM",
                    qibX = 10.61,
                    niiX = 60.42,
                    bNiiX = 57.58,
                    sNiiX = 66.08,
                    retailX = 30.69,
                    totalX = 31.32,
                ),
                DaySubscription(
                    dayLabel = "Day 3",
                    dateLabel = "03-12-26",
                    timeLabel = "05:00 PM",
                    qibX = 166.19,
                    niiX = 527.15,
                    bNiiX = 597.39,
                    sNiiX = 386.69,
                    retailX = 115.63,
                    totalX = 218.26,
                ),
            ),
        )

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
            .performScrollToNode(hasTestTag("daily_subscription_table_card"))
        composeRule.onNodeWithTag("daily_subscription_table_card").assertIsDisplayed()

        // Clean header with day count and EOD subtitle; no extra View Details button
        composeRule.onNodeWithText("Day-Wise Subscription").assertIsDisplayed()
        composeRule.onNodeWithText("3 Days").assertIsDisplayed()
        composeRule.onNodeWithText("Updated at End of the Day").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("View Details").fetchSemanticsNodes().isEmpty())

        // 5-column header with stacked NII / bHNI / sHNI
        composeRule.onNodeWithText("As on").assertIsDisplayed()
        composeRule.onNodeWithTag("daily_sub_header_bnii").assertIsDisplayed()
        composeRule.onNodeWithTag("daily_sub_header_snii").assertIsDisplayed()

        // 3-line stacked Day / Date / Time and stacked NII numbers
        composeRule.onNodeWithTag("daily_sub_row_0").assertIsDisplayed()
        composeRule.onNodeWithTag("daily_sub_row_1").assertExists()
        composeRule.onNodeWithTag("daily_sub_row_2").assertExists()
        composeRule.onNodeWithText("Day 1").assertIsDisplayed()
        composeRule.onNodeWithText("01-12-26").assertIsDisplayed()
        composeRule.onNodeWithText("11.41x").assertIsDisplayed()
        composeRule.onNodeWithText("10.07x").assertIsDisplayed()
        composeRule.onNodeWithText("14.08x").assertIsDisplayed()
        composeRule.onNodeWithText("218.26x").assertExists()

        // Confirm duplicate footer from reference screenshot is NOT included
        assertTrue(
            composeRule.onAllNodesWithText("Anticipated Subscription", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
    }
}
