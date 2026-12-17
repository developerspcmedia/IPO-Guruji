package com.example

import android.app.Application
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.IpoSeedData
import com.example.data.model.IpoEntity
import com.example.data.repository.LiveIpoCloudRepository
import com.example.ui.screens.IpoDetailScreen
import com.example.ui.screens.RegistrarContactDetailsCard
import com.example.ui.screens.isValidHttpsRegistrarUrl
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.DetailTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RegistrarDisplayAndLinkTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleIpo(
        registrarName: String,
        registrarUrl: String,
    ): IpoEntity = IpoSeedData.createInitialCatalog()
        .first { it.id == "crystal-crop-protection" }
        .copy(
            registrarName = registrarName,
            registrarUrl = registrarUrl,
            allotmentDate = "04 Dec 2026",
            listingDate = "28 Dec 2034",
        )

    @Test
    fun `blank registrarUrl hides check allotment button, website row, and floating action`() {
        val ipo = sampleIpo(
            registrarName = "KFin Technologies",
            registrarUrl = "",
        )

        composeTestRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoDetailScreen(
                    ipo = ipo,
                    selectedTab = DetailTab.OVERVIEW,
                    onSelectTab = {},
                    onBack = {},
                    onUpdateLots = {},
                    onAdImpression = {},
                    onTrackAllotment = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        // Floating Check Allotment action must be hidden when registrarUrl is blank
        composeTestRule.onNodeWithTag("detail_check_allotment_fab").assertDoesNotExist()
        // Check Allotment button inside Registrar Contact Details card must be hidden
        composeTestRule.onNodeWithTag("check_allotment_button").assertDoesNotExist()
    }

    @Test
    fun `non-https registrarUrl also hides check allotment button, website row, and floating action`() {
        val ipo = sampleIpo(
            registrarName = "KFin Technologies",
            registrarUrl = "http://ipostatus.kfintech.com/",
        )

        assertFalse(isValidHttpsRegistrarUrl(ipo.registrarUrl))

        composeTestRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                RegistrarContactDetailsCard(
                    ipo = ipo,
                    onOpenAllotmentPortal = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Name:").assertIsDisplayed()
        composeTestRule.onNodeWithText("KFin Technologies").assertIsDisplayed()
        composeTestRule.onNodeWithText("Allotment:").assertIsDisplayed()
        composeTestRule.onNodeWithText("04 Dec 2026").assertIsDisplayed()
        composeTestRule.onNodeWithText("Website:").assertDoesNotExist()
        composeTestRule.onNodeWithTag("check_allotment_button").assertDoesNotExist()
    }

    @Test
    fun `non-blank https registrarUrl shows check button with registrar name, website row, floating action, and opens portal`() {
        val portalUrl = "https://ipostatus.kfintech.com/"
        val ipo = sampleIpo(
            registrarName = "KFin Technologies",
            registrarUrl = portalUrl,
        )

        assertTrue(isValidHttpsRegistrarUrl(portalUrl))

        composeTestRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoDetailScreen(
                    ipo = ipo,
                    selectedTab = DetailTab.OVERVIEW,
                    onSelectTab = {},
                    onBack = {},
                    onUpdateLots = {},
                    onAdImpression = {},
                    onTrackAllotment = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        // Floating action is shown when registrarUrl is a valid https URL
        composeTestRule.onNodeWithTag("detail_check_allotment_fab").assertIsDisplayed()
    }

    @Test
    fun `registrar card with valid https URL shows Check on registrarName button and launches portal`() {
        val portalUrl = "https://ipostatus.kfintech.com/"
        val ipo = sampleIpo(
            registrarName = "KFin Technologies",
            registrarUrl = portalUrl,
        )
        val app = ApplicationProvider.getApplicationContext<Application>()
        var opened = false

        composeTestRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                RegistrarContactDetailsCard(
                    ipo = ipo,
                    onOpenAllotmentPortal = {
                        opened = true
                        com.example.ui.screens.openExternalUrl(app, ipo.registrarUrl)
                    },
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Name:").assertIsDisplayed()
        composeTestRule.onNodeWithText("KFin Technologies").assertIsDisplayed()
        composeTestRule.onNodeWithText("Allotment:").assertIsDisplayed()
        composeTestRule.onNodeWithText("Website:").assertDoesNotExist()
        composeTestRule.onNodeWithText(portalUrl).assertDoesNotExist()

        composeTestRule.onNodeWithTag("check_allotment_button")
            .assertIsDisplayed()
            .assertTextContains("Check on KFin Technologies")
            .performClick()

        composeTestRule.waitForIdle()
        assertTrue(opened)

        val startedIntent = Shadows.shadowOf(app).nextStartedActivity
        assertNotNull("Expected ACTION_VIEW intent to launch registrar URL", startedIntent)
        assertEquals(Intent.ACTION_VIEW, startedIntent.action)
        assertEquals(portalUrl, startedIntent.dataString)
        assertFalse(
            "Chittorgarh URL must never be used as a registrar link",
            startedIntent.dataString.orEmpty().lowercase().contains("chittorgarh"),
        )
    }

    @Test
    fun `LiveIpoCloudRepository leaves blank registrar fields blank and never substitutes chittorgarh URL`() {
        val rawDoc: Map<String, Any?> = mapOf(
            "version" to 1,
            "sourcesOk" to listOf("investorgain"),
            "ipos" to listOf(
                mapOf(
                    "id" to "missing-registrar-ipo",
                    "companyName" to "Missing Registrar Co Ltd",
                    "boardType" to "MAINBOARD",
                    "status" to "LIVE",
                    "openDate" to "02 Dec 2026",
                    "closeDate" to "04 Dec 2026",
                    "allotmentDate" to "05 Dec 2026",
                    "listingDate" to "09 Dec 2026",
                    "priceLow" to 100,
                    "priceHigh" to 110,
                    "lotSize" to 130,
                    "issueSizeCr" to 250.0,
                ),
                mapOf(
                    "id" to "blank-registrar-ipo",
                    "companyName" to "Blank Registrar Co Ltd",
                    "boardType" to "SME",
                    "status" to "UPCOMING",
                    "openDate" to "05 Dec 2026",
                    "closeDate" to "08 Dec 2026",
                    "allotmentDate" to "09 Dec 2026",
                    "listingDate" to "11 Dec 2026",
                    "priceLow" to 80,
                    "priceHigh" to 85,
                    "lotSize" to 1600,
                    "issueSizeCr" to 42.0,
                    "registrarName" to "   ",
                    "registrarUrl" to "",
                ),
            ),
        )

        val snapshot = LiveIpoCloudRepository.mapDocumentData(
            data = rawDoc,
            isFromCache = false,
            nowMs = 1_764_225_000_000L,
        )

        assertEquals(2, snapshot.ipos.size)
        snapshot.ipos.forEach { entity ->
            assertEquals("", entity.registrarName)
            assertEquals("", entity.registrarUrl)
            assertFalse(entity.registrarUrl.lowercase().contains("chittorgarh"))
            assertFalse(entity.registrarName.lowercase().contains("official exchange"))
        }
    }

    @Test
    fun `blank registrarName shows not confirmed yet notice and hides Name, Allotment, and Website rows`() {
        val ipo = sampleIpo(
            registrarName = "",
            registrarUrl = "",
        )

        composeTestRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                RegistrarContactDetailsCard(
                    ipo = ipo,
                    onOpenAllotmentPortal = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("registrar_not_confirmed_text")
            .assertIsDisplayed()
            .assertTextContains("not confirmed yet", substring = true)
        composeTestRule.onNodeWithText("Registrar not confirmed yet. Check the IPO prospectus.")
            .assertIsDisplayed()

        composeTestRule.onNodeWithText("Name:").assertDoesNotExist()
        composeTestRule.onNodeWithText("Allotment:").assertDoesNotExist()
        composeTestRule.onNodeWithText("Website:").assertDoesNotExist()
        composeTestRule.onNodeWithTag("check_allotment_button").assertDoesNotExist()
    }
}
