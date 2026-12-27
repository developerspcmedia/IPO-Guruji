package com.example

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import com.example.data.local.IpoSeedData
import com.example.data.model.BoardType
import com.example.data.model.isSafeDocumentUrl
import com.example.data.repository.LiveIpoCloudRepository
import com.example.ui.screens.IpoDetailScreen
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.DetailTab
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
class OfferDocumentsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `isSafeDocumentUrl validates allowed hosts and rejects http, other hosts, user info and ports`() {
        // Allowed hosts with https, no userInfo, no custom port
        assertTrue(isSafeDocumentUrl("https://sebi.gov.in/filings/public-issues.html"))
        assertTrue(isSafeDocumentUrl("https://www.sebi.gov.in/rhp.pdf"))
        assertTrue(isSafeDocumentUrl("https://www.nseindia.com/ipo.pdf"))
        assertTrue(isSafeDocumentUrl("https://www.nseindia.in/ipo.pdf"))
        assertTrue(isSafeDocumentUrl("https://nsearchives.nseindia.com/ipo.pdf"))
        assertTrue(isSafeDocumentUrl("https://bseindia.com/ipo.pdf"))
        assertTrue(isSafeDocumentUrl("https://www.bseindia.com/ipo.pdf"))

        // Rejects http
        assertFalse(isSafeDocumentUrl("http://www.sebi.gov.in/ipo.pdf"))

        // Rejects other hosts
        assertFalse(isSafeDocumentUrl("https://evil.com/ipo.pdf"))
        assertFalse(isSafeDocumentUrl("https://sebi.gov.in.evil.com/ipo.pdf"))

        // Rejects user info
        assertFalse(isSafeDocumentUrl("https://user@www.sebi.gov.in/ipo.pdf"))

        // Rejects custom ports
        assertFalse(isSafeDocumentUrl("https://www.sebi.gov.in:8443/ipo.pdf"))
        assertFalse(isSafeDocumentUrl("https://www.nseindia.com:80/ipo.pdf"))
    }

    @Test
    fun `parseBundleItem correctly handles missing document fields on old data`() {
        val oldItemMap = mapOf(
            "id" to "old-mainboard",
            "companyName" to "Old Company Ltd",
            "boardType" to "MAINBOARD",
            "status" to "CLOSED",
            "openDate" to "1 Jan 2026",
            "closeDate" to "3 Jan 2026",
            "allotmentDate" to "6 Jan 2026",
            "listingDate" to "9 Jan 2026",
            "priceLow" to 100,
            "priceHigh" to 110,
            "lotSize" to 50,
            "issueSizeCr" to 200.0,
        )

        val snapshot = LiveIpoCloudRepository.mapDocumentData(
            data = mapOf(
                "sourcesOk" to listOf("investorgain_subscription"),
                "ipos" to listOf(oldItemMap),
            ),
            isFromCache = false,
        )

        val entity = snapshot.ipos.single()
        assertTrue(entity.drhpUrl.isEmpty())
        assertTrue(entity.rhpUrl.isEmpty())
        assertTrue(entity.prospectusUrl.isEmpty())
        assertTrue(entity.documentsSource.isEmpty())
        assertEquals(0L, entity.documentsUpdatedAtMs)
        assertEquals("Not available", entity.leadManagers.first())
    }

    @Test
    fun `offer documents card shows Open button only for safe URLs and Mainboard fallback button`() {
        val mainboardSample = IpoSeedData.createInitialCatalog().first().copy(
            boardType = BoardType.MAINBOARD,
            listingDate = "28 Dec 2034",
            rhpUrl = "https://www.sebi.gov.in/safe_rhp.pdf",
            drhpUrl = "http://unsafe-http.com/drhp.pdf", // unsafe (http)
            prospectusUrl = "",
            documentsSource = "SEBI",
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoDetailScreen(
                    ipo = mainboardSample,
                    selectedTab = DetailTab.ALL,
                    onSelectTab = {},
                    onBack = {},
                    onUpdateLots = {},
                    onAdImpression = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("offer_documents_card"))
        composeRule.onNodeWithTag("offer_documents_card").assertIsDisplayed()

        // RHP has safe URL -> clickable link pill
        composeRule.onNodeWithTag("doc_open_rhp").assertIsDisplayed().assertHasClickAction()
        // DRHP has unsafe URL -> muted non-clickable pill
        composeRule.onNodeWithTag("doc_open_drhp").assertIsDisplayed().assertHasNoClickAction()

        // Mainboard fallback button
        composeRule.onNodeWithText("Search on SEBI").assertIsDisplayed()
        composeRule.onNodeWithTag("doc_fallback_btn").assertIsDisplayed()
    }

    @Test
    fun `offer documents card shows SME fallback button`() {
        val smeSample = IpoSeedData.createInitialCatalog().first().copy(
            boardType = BoardType.SME,
            listingDate = "28 Dec 2034",
            rhpUrl = "https://www.nseindia.in/safe_rhp.pdf",
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoDetailScreen(
                    ipo = smeSample,
                    selectedTab = DetailTab.ALL,
                    onSelectTab = {},
                    onBack = {},
                    onUpdateLots = {},
                    onAdImpression = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("offer_documents_card"))
        composeRule.onNodeWithText("Open NSE IPO page").assertIsDisplayed()
    }
}
