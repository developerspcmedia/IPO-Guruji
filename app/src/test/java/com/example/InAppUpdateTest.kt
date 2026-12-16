package com.example

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ads.ConsentManager
import com.example.data.local.IpoDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.IpoNewsRepository
import com.example.data.repository.IpoRepository
import com.example.ui.components.InAppUpdateBanner
import com.example.ui.navigation.AppNavigation
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.BoardTimelineTab
import com.example.ui.viewmodel.IpoBoardViewModel
import com.example.update.InAppUpdatePhase
import com.example.update.InAppUpdateReducer
import com.example.update.InAppUpdateUiState
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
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
class InAppUpdateTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `reducer transitions cleanly from available to downloading to downloaded to installed`() {
        val initial = InAppUpdateUiState()
        assertFalse(initial.isVisible)

        val available = InAppUpdateReducer.onAppUpdateInfo(
            current = initial,
            updateAvailability = UpdateAvailability.UPDATE_AVAILABLE,
            installStatus = InstallStatus.UNKNOWN,
            isFlexibleAllowed = true,
            availableVersionCode = 9,
        )
        assertEquals(InAppUpdatePhase.AVAILABLE, available.phase)
        assertTrue(available.isVisible)
        assertEquals(9, available.availableVersionCode)

        val requested = InAppUpdateReducer.onUserRequestedDownload(available)
        assertEquals(InAppUpdatePhase.DOWNLOADING, requested.phase)
        assertTrue(requested.isVisible)

        val progress = InAppUpdateReducer.onInstallStatusChanged(
            current = requested,
            installStatus = InstallStatus.DOWNLOADING,
            bytesDownloaded = 45L,
            totalBytesToDownload = 100L,
        )
        assertEquals(InAppUpdatePhase.DOWNLOADING, progress.phase)
        assertEquals(45, progress.progressPercent)

        val downloaded = InAppUpdateReducer.onInstallStatusChanged(
            current = progress,
            installStatus = InstallStatus.DOWNLOADED,
            bytesDownloaded = 100L,
            totalBytesToDownload = 100L,
        )
        assertEquals(InAppUpdatePhase.DOWNLOADED, downloaded.phase)
        assertTrue(downloaded.isVisible)

        val installed = InAppUpdateReducer.onInstallStatusChanged(
            current = downloaded,
            installStatus = InstallStatus.INSTALLED,
        )
        assertEquals(InAppUpdatePhase.NONE, installed.phase)
        assertFalse(installed.isVisible)
    }

    @Test
    fun `reducer handles user cancel failure dismiss and resume with downloaded update`() {
        val available = InAppUpdateReducer.onAppUpdateInfo(
            current = InAppUpdateUiState(),
            updateAvailability = UpdateAvailability.UPDATE_AVAILABLE,
            installStatus = InstallStatus.UNKNOWN,
            isFlexibleAllowed = true,
            availableVersionCode = 9,
        )

        val dismissed = InAppUpdateReducer.onDismiss(available)
        assertFalse(dismissed.isVisible)

        // Same version stays dismissed on resume
        val sameVersionResume = InAppUpdateReducer.onAppUpdateInfo(
            current = dismissed,
            updateAvailability = UpdateAvailability.UPDATE_AVAILABLE,
            installStatus = InstallStatus.UNKNOWN,
            isFlexibleAllowed = true,
            availableVersionCode = 9,
        )
        assertFalse(sameVersionResume.isVisible)

        // Newer version re-surfaces the banner
        val newerVersionResume = InAppUpdateReducer.onAppUpdateInfo(
            current = dismissed,
            updateAvailability = UpdateAvailability.UPDATE_AVAILABLE,
            installStatus = InstallStatus.UNKNOWN,
            isFlexibleAllowed = true,
            availableVersionCode = 10,
        )
        assertTrue(newerVersionResume.isVisible)

        // Canceling Play dialog returns to AVAILABLE
        val canceled = InAppUpdateReducer.onUpdateFlowResult(
            current = InAppUpdateReducer.onUserRequestedDownload(newerVersionResume),
            resultCode = Activity.RESULT_CANCELED,
        )
        assertEquals(InAppUpdatePhase.AVAILABLE, canceled.phase)
        assertTrue(canceled.isVisible)

        // Resume with already downloaded update surfaces Install CTA immediately
        val resumedDownloaded = InAppUpdateReducer.onAppUpdateInfo(
            current = InAppUpdateUiState(),
            updateAvailability = UpdateAvailability.UPDATE_NOT_AVAILABLE,
            installStatus = InstallStatus.DOWNLOADED,
            isFlexibleAllowed = false,
            availableVersionCode = 10,
        )
        assertEquals(InAppUpdatePhase.DOWNLOADED, resumedDownloaded.phase)
        assertTrue(resumedDownloaded.isVisible)
    }

    @Test
    fun `in app update banner displays Update Available Download Downloading and Install states`() {
        var state by mutableStateOf(
            InAppUpdateUiState(
                phase = InAppUpdatePhase.AVAILABLE,
                availableVersionCode = 9,
            ),
        )
        var downloadClicks = 0
        var installClicks = 0

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                InAppUpdateBanner(
                    state = state,
                    onDownloadClick = {
                        downloadClicks++
                        state = state.copy(
                            phase = InAppUpdatePhase.DOWNLOADING,
                            bytesDownloaded = 62L,
                            totalBytesToDownload = 100L,
                        )
                    },
                    onInstallClick = { installClicks++ },
                    onOpenPlayStoreClick = {},
                    onDismissClick = { state = state.copy(isDismissed = true) },
                )
            }
        }

        composeRule.onNodeWithTag("in_app_update_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Update Available").assertIsDisplayed()
        composeRule.onNodeWithTag("in_app_update_download_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(1, downloadClicks)
        composeRule.onNodeWithText("Downloading… 62%").assertIsDisplayed()
        composeRule.onNodeWithTag("in_app_update_progress").assertIsDisplayed()

        state = state.copy(phase = InAppUpdatePhase.DOWNLOADED)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Update Ready").assertIsDisplayed()
        composeRule.onNodeWithTag("in_app_update_install_button").assertIsDisplayed().performClick()
        assertEquals(1, installClicks)
    }

    @Test
    fun `update banner sits below board header and list and directly above ad banner across tabs until dismissed`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, IpoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        ConsentManager.setConsentStateForTest(canRequestAds = true)
        try {
            val repo = IpoRepository(ipoDao = db.ipoDao())
            val prefs = UserPreferencesRepository(context)
            val viewModel = IpoBoardViewModel(
                ipoRepository = repo,
                preferencesRepository = prefs,
                newsRepository = IpoNewsRepository(enableNetworkFetch = false),
            )
            var updateState by mutableStateOf(
                InAppUpdateUiState(
                    phase = InAppUpdatePhase.AVAILABLE,
                    availableVersionCode = 11,
                ),
            )

            composeRule.setContent {
                val uiState = viewModel.uiState.collectAsState().value
                IpoPulseTheme(darkTheme = false) {
                    AppNavigation(
                        boardViewModel = viewModel,
                        uiState = uiState,
                        ipoRepository = repo,
                        inAppUpdateState = updateState,
                        onDismissAppUpdate = {
                            updateState = InAppUpdateReducer.onDismiss(updateState)
                        },
                    )
                }
            }
            composeRule.waitForIdle()

            // Verify banner is NOT at the top of the board screen, sits below the header and scrollable list,
            // and sits directly above the AdMob banner and bottom navigation bar.
            val headerBounds = composeRule.onNodeWithTag("menu_drawer_button").getUnclippedBoundsInRoot()
            val listBounds = composeRule.onNodeWithTag("ipo_lazy_column").getUnclippedBoundsInRoot()
            val bannerBounds = composeRule.onNodeWithTag("in_app_update_banner").assertIsDisplayed()
                .getUnclippedBoundsInRoot()
            val adSlotBounds = composeRule.onNodeWithTag("ad_banner_slot").getUnclippedBoundsInRoot()
            val bottomNavBounds = composeRule.onNodeWithTag("bottom_navigation_bar").assertIsDisplayed()
                .getUnclippedBoundsInRoot()

            assertTrue(
                "Update banner must not be at the top of the board screen (header bottom=${headerBounds.bottom}, banner top=${bannerBounds.top})",
                bannerBounds.top > headerBounds.bottom,
            )
            assertTrue(
                "Scrollable IPO list must end above the update banner so last card is never covered (list bottom=${listBounds.bottom}, banner top=${bannerBounds.top})",
                listBounds.bottom <= bannerBounds.top,
            )
            assertTrue(
                "Update banner must sit above the AdMob banner (banner bottom=${bannerBounds.bottom}, ad top=${adSlotBounds.top})",
                bannerBounds.bottom <= adSlotBounds.top,
            )
            assertTrue(
                "AdMob banner must sit above the bottom navigation bar (ad bottom=${adSlotBounds.bottom}, nav top=${bottomNavBounds.top})",
                adSlotBounds.bottom <= bottomNavBounds.top,
            )

            // Banner stays displayed in the same bottom position on Upcoming, Listed, USA, Alerts, and News tabs
            viewModel.setTimelineTab(BoardTimelineTab.UPCOMING)
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("in_app_update_banner").assertIsDisplayed()

            viewModel.setTimelineTab(BoardTimelineTab.LISTED)
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("in_app_update_banner").assertIsDisplayed()

            composeRule.onNodeWithTag("bottom_bar_usa").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("in_app_update_banner").assertIsDisplayed()

            composeRule.onNodeWithTag("bottom_bar_allotment").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("in_app_update_banner").assertIsDisplayed()

            composeRule.onNodeWithTag("bottom_bar_news").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("in_app_update_banner").assertIsDisplayed()

            // Closing the banner hides it for the rest of the session (including across tabs)
            composeRule.onNodeWithTag("in_app_update_dismiss_button").assertIsDisplayed().performClick()
            composeRule.waitForIdle()
            assertTrue(
                "Dismissed banner must be hidden",
                composeRule.onAllNodesWithTag("in_app_update_banner").fetchSemanticsNodes().isEmpty(),
            )

            // Navigating back to India board still keeps it hidden for this session
            composeRule.onNodeWithTag("bottom_bar_india").performClick()
            composeRule.waitForIdle()
            assertTrue(
                "Dismissed banner must stay hidden across tabs for the session",
                composeRule.onAllNodesWithTag("in_app_update_banner").fetchSemanticsNodes().isEmpty(),
            )
        } finally {
            ConsentManager.setConsentStateForTest(canRequestAds = false)
            db.close()
        }
    }

    @Test
    fun `when no update is available nothing is shown above the ad banner`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, IpoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        ConsentManager.setConsentStateForTest(canRequestAds = true)
        try {
            val repo = IpoRepository(ipoDao = db.ipoDao())
            val prefs = UserPreferencesRepository(context)
            val viewModel = IpoBoardViewModel(
                ipoRepository = repo,
                preferencesRepository = prefs,
                newsRepository = IpoNewsRepository(enableNetworkFetch = false),
            )

            composeRule.setContent {
                val uiState = viewModel.uiState.collectAsState().value
                IpoPulseTheme(darkTheme = false) {
                    AppNavigation(
                        boardViewModel = viewModel,
                        uiState = uiState,
                        ipoRepository = repo,
                        inAppUpdateState = InAppUpdateUiState(),
                    )
                }
            }
            composeRule.waitForIdle()

            assertTrue(
                "No update banner should be rendered when no update is available",
                composeRule.onAllNodesWithTag("in_app_update_banner").fetchSemanticsNodes().isEmpty(),
            )
            composeRule.onNodeWithTag("bottom_navigation_bar").assertIsDisplayed()
        } finally {
            ConsentManager.setConsentStateForTest(canRequestAds = false)
            db.close()
        }
    }
}
