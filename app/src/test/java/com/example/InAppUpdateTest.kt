package com.example

import android.app.Activity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.ui.components.InAppUpdateBanner
import com.example.ui.theme.IpoPulseTheme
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
}
