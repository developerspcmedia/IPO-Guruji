package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import com.example.data.local.IpoSeedData
import com.example.data.model.AllotmentWatchEntity
import com.example.data.model.IpoDateUtils
import com.example.data.model.IpoEntity
import com.example.data.model.IpoStatus
import com.example.data.model.PrivateUserProfileEntity
import com.example.ui.screens.AllotmentAlertsScreen
import com.example.ui.screens.IpoDetailScreen
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.AllotmentAlertsUiState
import com.example.ui.viewmodel.DetailTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AllotmentCheckVisibilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun istTimeMs(dateLabel: String, hour: Int, minute: Int = 0): Long {
        val dayStartMs = IpoDateUtils.parseFlexibleDateMs(dateLabel)!!
        return dayStartMs + (hour * 3_600_000L) + (minute * 60_000L)
    }

    private fun baseIpo(): IpoEntity = IpoSeedData.createInitialCatalog().first().copy(
        id = "test-ipo-allotment",
        companyName = "Apex Precision Systems Ltd",
        registrarName = "KFin Technologies",
        registrarUrl = "https://ipostatus.kfintech.com/",
        openDate = "11 Dec 2026",
        closeDate = "14 Dec 2026",
        allotmentDate = "16 Dec 2026",
        listingDate = "18 Dec 2026",
    )

    private fun renderDetail(ipo: IpoEntity, nowMs: Long) {
        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoDetailScreen(
                    ipo = ipo,
                    selectedTab = DetailTab.ALL,
                    onSelectTab = {},
                    onBack = {},
                    onUpdateLots = {},
                    onAdImpression = {},
                    nowMs = nowMs,
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `UPCOMING IPO hides Check Allotment button and FAB and shows opens-on notice`() {
        val ipo = baseIpo().copy(status = IpoStatus.UPCOMING)
        val nowMs = istTimeMs("10 Dec 2026", hour = 12)

        assertFalse(IpoDateUtils.isAllotmentCheckAvailable(ipo, referenceTimeMs = nowMs))
        assertEquals("16 Dec 2026", IpoDateUtils.preAllotmentDisplayDate(ipo, referenceTimeMs = nowMs))

        renderDetail(ipo, nowMs)

        composeRule.onNodeWithTag("detail_check_allotment_fab").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("registrar_contact_card"))
        composeRule.onNodeWithTag("registrar_contact_card").assertIsDisplayed()
        composeRule.onNodeWithTag("check_allotment_button").assertDoesNotExist()
        composeRule.onNodeWithTag("allotment_opens_on_notice")
            .assertIsDisplayed()
            .assertTextContains("Allotment status opens on 16 Dec 2026.")
    }

    @Test
    fun `OPEN (LIVE) IPO hides Check Allotment button and FAB and shows opens-on notice`() {
        val ipo = baseIpo().copy(status = IpoStatus.LIVE)
        val nowMs = istTimeMs("12 Dec 2026", hour = 14)

        assertFalse(IpoDateUtils.isAllotmentCheckAvailable(ipo, referenceTimeMs = nowMs))
        renderDetail(ipo, nowMs)

        composeRule.onNodeWithTag("detail_check_allotment_fab").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("registrar_contact_card"))
        composeRule.onNodeWithTag("check_allotment_button").assertDoesNotExist()
        composeRule.onNodeWithTag("allotment_opens_on_notice")
            .assertIsDisplayed()
            .assertTextContains("Allotment status opens on 16 Dec 2026.")
    }

    @Test
    fun `CLOSED IPO before allotment date hides Check Allotment button and FAB and shows opens-on notice`() {
        val ipo = baseIpo().copy(status = IpoStatus.CLOSED)
        val nowMs = istTimeMs("15 Dec 2026", hour = 18)

        assertFalse(IpoDateUtils.isAllotmentCheckAvailable(ipo, referenceTimeMs = nowMs))
        renderDetail(ipo, nowMs)

        composeRule.onNodeWithTag("detail_check_allotment_fab").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("registrar_contact_card"))
        composeRule.onNodeWithTag("check_allotment_button").assertDoesNotExist()
        composeRule.onNodeWithTag("allotment_opens_on_notice")
            .assertIsDisplayed()
            .assertTextContains("Allotment status opens on 16 Dec 2026.")
    }

    @Test
    fun `allotment date at 09_59 IST hides Check Allotment button and FAB and shows opens-on notice`() {
        val ipo = baseIpo().copy(status = IpoStatus.CLOSED)
        val at0959Ist = istTimeMs("16 Dec 2026", hour = 9, minute = 59)

        assertFalse(IpoDateUtils.isAllotmentDateArrived("16 Dec 2026", referenceTimeMs = at0959Ist))
        assertFalse(IpoDateUtils.isAllotmentCheckAvailable(ipo, referenceTimeMs = at0959Ist))
        renderDetail(ipo, at0959Ist)

        composeRule.onNodeWithTag("detail_check_allotment_fab").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("registrar_contact_card"))
        composeRule.onNodeWithTag("check_allotment_button").assertDoesNotExist()
        composeRule.onNodeWithTag("allotment_opens_on_notice")
            .assertIsDisplayed()
            .assertTextContains("Allotment status opens on 16 Dec 2026.")
    }

    @Test
    fun `allotment date at 10_00 IST shows both Check Allotment inline button and FAB`() {
        val ipo = baseIpo().copy(status = IpoStatus.CLOSED)
        val at1000Ist = istTimeMs("16 Dec 2026", hour = 10, minute = 0)

        assertTrue(IpoDateUtils.isAllotmentDateArrived("16 Dec 2026", referenceTimeMs = at1000Ist))
        assertTrue(IpoDateUtils.isAllotmentCheckAvailable(ipo, referenceTimeMs = at1000Ist))
        assertNull(IpoDateUtils.preAllotmentDisplayDate(ipo, referenceTimeMs = at1000Ist))
        renderDetail(ipo, at1000Ist)

        composeRule.onNodeWithTag("detail_check_allotment_fab").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("registrar_contact_card"))
        composeRule.onNodeWithTag("check_allotment_button").assertIsDisplayed()
        composeRule.onNodeWithTag("allotment_opens_on_notice").assertDoesNotExist()
    }

    @Test
    fun `LISTED IPO shows no Check Allotment button, no FAB, and no opens-on notice`() {
        val ipo = baseIpo().copy(status = IpoStatus.CLOSED)
        val onListingAt1000Ist = istTimeMs("18 Dec 2026", hour = 10, minute = 0)

        assertTrue(
            IpoDateUtils.isListingDateArrived(
                listingDate = ipo.listingDate,
                closeDate = ipo.closeDate,
                status = ipo.status,
                referenceTimeMs = onListingAt1000Ist,
            ),
        )
        assertFalse(IpoDateUtils.isAllotmentCheckAvailable(ipo, referenceTimeMs = onListingAt1000Ist))
        assertNull(IpoDateUtils.preAllotmentDisplayDate(ipo, referenceTimeMs = onListingAt1000Ist))
        renderDetail(ipo, onListingAt1000Ist)

        composeRule.onNodeWithTag("detail_check_allotment_fab").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("registrar_contact_card"))
        composeRule.onNodeWithTag("check_allotment_button").assertDoesNotExist()
        composeRule.onNodeWithTag("allotment_opens_on_notice").assertDoesNotExist()
    }

    @Test
    fun `missing or TBA allotmentDate shows no button, no FAB, and no opens-on notice`() {
        val blankDateIpo = baseIpo().copy(
            status = IpoStatus.UPCOMING,
            allotmentDate = "",
        )
        val tbaDateIpo = baseIpo().copy(
            status = IpoStatus.UPCOMING,
            allotmentDate = "TBA",
        )
        val nowMs = istTimeMs("10 Dec 2026", hour = 12)

        assertFalse(IpoDateUtils.isAllotmentCheckAvailable(blankDateIpo, referenceTimeMs = nowMs))
        assertNull(IpoDateUtils.preAllotmentDisplayDate(blankDateIpo, referenceTimeMs = nowMs))
        assertFalse(IpoDateUtils.isAllotmentCheckAvailable(tbaDateIpo, referenceTimeMs = nowMs))
        assertNull(IpoDateUtils.preAllotmentDisplayDate(tbaDateIpo, referenceTimeMs = nowMs))

        renderDetail(blankDateIpo, nowMs)

        composeRule.onNodeWithTag("detail_check_allotment_fab").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("registrar_contact_card"))
        composeRule.onNodeWithTag("check_allotment_button").assertDoesNotExist()
        composeRule.onNodeWithTag("allotment_opens_on_notice").assertDoesNotExist()
        assertTrue(
            composeRule.onAllNodesWithText("Allotment status opens on", substring = true)
                .fetchSemanticsNodes()
                .isEmpty(),
        )
    }

    @Test
    fun `non-https registrarUrl hides Check Allotment even at 10_00 IST on allotment date`() {
        val ipo = baseIpo().copy(
            status = IpoStatus.CLOSED,
            registrarUrl = "http://insecure.example.com/status",
        )
        val at1000Ist = istTimeMs("16 Dec 2026", hour = 10, minute = 0)

        assertFalse(IpoDateUtils.isAllotmentCheckAvailable(ipo, referenceTimeMs = at1000Ist))
        renderDetail(ipo, at1000Ist)

        composeRule.onNodeWithTag("detail_check_allotment_fab").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("registrar_contact_card"))
        composeRule.onNodeWithTag("check_allotment_button").assertDoesNotExist()
    }

    @Test
    fun `AllotmentAlertsScreen hides check buttons at 09_59 IST with opens-on notice and nothing when date missing`() {
        val profile = PrivateUserProfileEntity(
            id = "p1",
            displayName = "Self",
            panNumber = "ABCDE1234F",
            isDefault = true,
        )
        val ipoWithDate = baseIpo().copy(
            id = "ipo-with-date",
            status = IpoStatus.CLOSED,
            allotmentDate = "16 Dec 2026",
            listingDate = "18 Dec 2026",
        )
        val ipoNoDate = baseIpo().copy(
            id = "ipo-no-date",
            companyName = "Silent Date Corp",
            status = IpoStatus.UPCOMING,
            allotmentDate = "",
            listingDate = "22 Dec 2026",
        )
        val watchWithDate = AllotmentWatchEntity(
            id = "w1",
            profileId = "p1",
            profileName = "Self",
            maskedPan = "ABCD••••4F",
            ipoId = ipoWithDate.id,
            ipoName = ipoWithDate.companyName,
            registrarName = "KFin Technologies",
            registrarUrl = "https://ipostatus.kfintech.com/",
            allotmentDate = "16 Dec 2026",
            listingDate = "18 Dec 2026",
        )
        val watchNoDate = AllotmentWatchEntity(
            id = "w2",
            profileId = "p1",
            profileName = "Self",
            maskedPan = "ABCD••••4F",
            ipoId = ipoNoDate.id,
            ipoName = ipoNoDate.companyName,
            registrarName = "KFin Technologies",
            registrarUrl = "https://ipostatus.kfintech.com/",
            allotmentDate = "",
            listingDate = "22 Dec 2026",
        )
        val uiState = AllotmentAlertsUiState(
            profiles = listOf(profile),
            allWatches = listOf(watchWithDate, watchNoDate),
            filteredWatches = listOf(watchWithDate, watchNoDate),
        )
        val at0959Ist = istTimeMs("16 Dec 2026", hour = 9, minute = 59)

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                AllotmentAlertsScreen(
                    uiState = uiState,
                    allIpos = listOf(ipoWithDate, ipoNoDate),
                    preselectedIpoId = null,
                    hasNotificationPermission = true,
                    onRequestNotificationPermission = {},
                    onToggleAutoMonitor = {},
                    onSelectProfileFilter = {},
                    onSaveProfile = { _, _, _, _, _, _ -> },
                    onDeleteProfile = {},
                    onTrackIpo = { _, _, _, _, _ -> },
                    onDeleteWatch = {},
                    onCheckSingleWatch = {},
                    onCheckAllNow = {},
                    onConfirmManualResult = { _, _, _ -> },
                    onSendTestNotification = {},
                    onWipeAllPrivateData = {},
                    onBack = {},
                    nowMs = at0959Ist,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("allotment_alerts_list")
            .performScrollToNode(hasTestTag("check_all_allotments_btn"))
        composeRule.onNodeWithTag("check_all_allotments_btn").assertIsNotEnabled()

        composeRule.onNodeWithTag("allotment_alerts_list")
            .performScrollToNode(hasTestTag("allotment_watch_card_w1"))
        composeRule.onNodeWithTag("watch_check_btn_w1").assertDoesNotExist()
        composeRule.onNodeWithTag("watch_portal_btn_w1").assertDoesNotExist()
        composeRule.onNodeWithTag("watch_allotment_opens_on_w1")
            .assertIsDisplayed()
            .assertTextContains("Allotment status opens on 16 Dec 2026.")

        composeRule.onNodeWithTag("allotment_alerts_list")
            .performScrollToNode(hasTestTag("allotment_watch_card_w2"))
        composeRule.onNodeWithTag("watch_check_btn_w2").assertDoesNotExist()
        composeRule.onNodeWithTag("watch_portal_btn_w2").assertDoesNotExist()
        composeRule.onNodeWithTag("watch_allotment_opens_on_w2").assertDoesNotExist()
    }

    @Test
    fun `AllotmentAlertsScreen shows check buttons and enables Check All at 10_00 IST on allotment date`() {
        val profile = PrivateUserProfileEntity(
            id = "p1",
            displayName = "Self",
            panNumber = "ABCDE1234F",
            isDefault = true,
        )
        val ipo = baseIpo().copy(
            id = "ipo-ready",
            status = IpoStatus.CLOSED,
            allotmentDate = "16 Dec 2026",
            listingDate = "18 Dec 2026",
        )
        val watch = AllotmentWatchEntity(
            id = "w1",
            profileId = "p1",
            profileName = "Self",
            maskedPan = "ABCD••••4F",
            ipoId = ipo.id,
            ipoName = ipo.companyName,
            registrarName = "KFin Technologies",
            registrarUrl = "https://ipostatus.kfintech.com/",
            allotmentDate = "16 Dec 2026",
            listingDate = "18 Dec 2026",
        )
        val uiState = AllotmentAlertsUiState(
            profiles = listOf(profile),
            allWatches = listOf(watch),
            filteredWatches = listOf(watch),
        )
        val at1000Ist = istTimeMs("16 Dec 2026", hour = 10, minute = 0)

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                AllotmentAlertsScreen(
                    uiState = uiState,
                    allIpos = listOf(ipo),
                    preselectedIpoId = null,
                    hasNotificationPermission = true,
                    onRequestNotificationPermission = {},
                    onToggleAutoMonitor = {},
                    onSelectProfileFilter = {},
                    onSaveProfile = { _, _, _, _, _, _ -> },
                    onDeleteProfile = {},
                    onTrackIpo = { _, _, _, _, _ -> },
                    onDeleteWatch = {},
                    onCheckSingleWatch = {},
                    onCheckAllNow = {},
                    onConfirmManualResult = { _, _, _ -> },
                    onSendTestNotification = {},
                    onWipeAllPrivateData = {},
                    onBack = {},
                    nowMs = at1000Ist,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("allotment_alerts_list")
            .performScrollToNode(hasTestTag("check_all_allotments_btn"))
        composeRule.onNodeWithTag("check_all_allotments_btn").assertIsEnabled()

        composeRule.onNodeWithTag("allotment_alerts_list")
            .performScrollToNode(hasTestTag("allotment_watch_card_w1"))
        composeRule.onNodeWithTag("watch_check_btn_w1").assertIsDisplayed()
        composeRule.onNodeWithTag("watch_portal_btn_w1").assertIsDisplayed()
        composeRule.onNodeWithTag("watch_allotment_opens_on_w1").assertDoesNotExist()
    }
}
