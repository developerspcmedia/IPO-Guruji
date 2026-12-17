package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import com.example.data.local.IpoSeedData
import com.example.data.model.IpoDateUtils
import com.example.data.model.IpoEntity
import com.example.data.model.IpoStatus
import com.example.ui.screens.IpoDetailScreen
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.DetailTab
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ListedIpoDetailHideTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val today09DecIstMs: Long =
        IpoDateUtils.parseFlexibleDateMs("09 Dec 2026")!! + (12L * 3_600_000L) // 09 Dec 2026, 12:00 PM IST

    private fun baseIpo(): IpoEntity = IpoSeedData.createInitialCatalog().first().copy(
        companyName = "Sample Precision Tech Ltd",
        registrarName = "KFin Technologies",
        registrarUrl = "https://ipostatus.kfintech.com/",
        drhpUrl = "https://www.sebi.gov.in/sample_drhp.pdf",
        rhpUrl = "https://www.sebi.gov.in/sample_rhp.pdf",
        prospectusUrl = "https://www.sebi.gov.in/sample_prospectus.pdf",
        documentsSource = "SEBI",
    )

    @Test
    fun `listed IPO (listing date 08 Dec, today 09 Dec) hides Offer Documents and Check Allotment, keeps registrar name only`() {
        val listedIpo = baseIpo().copy(
            status = IpoStatus.CLOSED,
            openDate = "01 Dec 2026",
            closeDate = "03 Dec 2026",
            allotmentDate = "04 Dec 2026",
            listingDate = "08 Dec 2026",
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
                    nowMs = today09DecIstMs,
                )
            }
        }
        composeRule.waitForIdle()

        // Floating Check Allotment action must be hidden
        composeRule.onNodeWithTag("detail_check_allotment_fab").assertDoesNotExist()

        // Schedule and Subscription cards remain unchanged and visible
        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("ipo_schedule_card"))
        composeRule.onNodeWithTag("ipo_schedule_card").assertIsDisplayed()

        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("live_subscription_card"))
        composeRule.onNodeWithTag("live_subscription_card").assertIsDisplayed()

        // Scroll past where Offer Documents used to be to Registrar Contact Details
        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("registrar_contact_card"))
        composeRule.onNodeWithTag("registrar_contact_card").assertIsDisplayed()

        // Offer Documents card must not exist
        composeRule.onNodeWithTag("offer_documents_card").assertDoesNotExist()

        // Registrar Contact Details keeps only the registrar name — no allotment date row, website row, or button
        composeRule.onNodeWithText("Name:").assertIsDisplayed()
        composeRule.onNodeWithText("KFin Technologies").assertIsDisplayed()
        composeRule.onNodeWithText("Allotment:").assertDoesNotExist()
        composeRule.onNodeWithText("Website:").assertDoesNotExist()
        composeRule.onNodeWithTag("check_allotment_button").assertDoesNotExist()
        assertTrue(
            composeRule.onAllNodesWithText("Check on KFin Technologies").fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun `listed IPO hides Result awaited label on Allotment timeline step while keeping Schedule card`() {
        val listedWithResultAwaited = baseIpo().copy(
            status = IpoStatus.CLOSED,
            openDate = "01 Dec 2026",
            closeDate = "03 Dec 2026",
            allotmentDate = "Result awaited",
            listingDate = "08 Dec 2026",
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoDetailScreen(
                    ipo = listedWithResultAwaited,
                    selectedTab = DetailTab.ALL,
                    onSelectTab = {},
                    onBack = {},
                    onUpdateLots = {},
                    onAdImpression = {},
                    nowMs = today09DecIstMs,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("ipo_schedule_card"))
        composeRule.onNodeWithTag("ipo_schedule_card").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("Result awaited", substring = true, ignoreCase = true)
                .fetchSemanticsNodes()
                .isEmpty(),
        )
    }

    @Test
    fun `upcoming IPO shows Offer Documents and registrar details, hides Check Allotment, and shows opens-on notice`() {
        val upcomingIpo = baseIpo().copy(
            status = IpoStatus.UPCOMING,
            openDate = "12 Dec 2026",
            closeDate = "15 Dec 2026",
            allotmentDate = "16 Dec 2026",
            listingDate = "18 Dec 2026",
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoDetailScreen(
                    ipo = upcomingIpo,
                    selectedTab = DetailTab.ALL,
                    onSelectTab = {},
                    onBack = {},
                    onUpdateLots = {},
                    onAdImpression = {},
                    nowMs = today09DecIstMs,
                )
            }
        }
        composeRule.waitForIdle()

        // Floating Check Allotment action is hidden before allotment date arrives
        composeRule.onNodeWithTag("detail_check_allotment_fab").assertDoesNotExist()

        // Offer Documents card is displayed
        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("offer_documents_card"))
        composeRule.onNodeWithTag("offer_documents_card").assertIsDisplayed()

        // Registrar Contact Details shows full rows and neutral pre-allotment notice instead of Check Allotment button
        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("registrar_contact_card"))
        composeRule.onNodeWithTag("registrar_contact_card").assertIsDisplayed()
        composeRule.onNodeWithText("Name:").assertIsDisplayed()
        composeRule.onNodeWithText("KFin Technologies").assertIsDisplayed()
        composeRule.onNodeWithText("Allotment:").assertIsDisplayed()
        composeRule.onNodeWithText("Website:").assertDoesNotExist()
        composeRule.onNodeWithTag("check_allotment_button").assertDoesNotExist()
        composeRule.onNodeWithTag("allotment_opens_on_notice")
            .assertIsDisplayed()
            .assertTextContains("Allotment status opens on 16 Dec 2026.")
    }
}
