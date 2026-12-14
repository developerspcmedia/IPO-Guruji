package com.example.update

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.example.ui.components.PLAY_STORE_APP_URL
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class InAppUpdatePhase {
    NONE,
    AVAILABLE,
    DOWNLOADING,
    DOWNLOADED,
    INSTALLING,
    FAILED,
}

data class InAppUpdateUiState(
    val phase: InAppUpdatePhase = InAppUpdatePhase.NONE,
    val availableVersionCode: Int? = null,
    val bytesDownloaded: Long = 0L,
    val totalBytesToDownload: Long = 0L,
    val isDismissed: Boolean = false,
) {
    val progressFraction: Float?
        get() = if (totalBytesToDownload > 0L) {
            (bytesDownloaded.toFloat() / totalBytesToDownload.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }

    val progressPercent: Int?
        get() = progressFraction?.let { (it * 100f).toInt().coerceIn(0, 100) }

    val isVisible: Boolean
        get() = when (phase) {
            InAppUpdatePhase.NONE -> false
            InAppUpdatePhase.DOWNLOADING,
            InAppUpdatePhase.DOWNLOADED,
            InAppUpdatePhase.INSTALLING,
            -> true
            InAppUpdatePhase.AVAILABLE,
            InAppUpdatePhase.FAILED,
            -> !isDismissed
        }
}

/**
 * Pure state reducer for Play In-App Updates so all update phases and transitions
 * are deterministic and directly unit-testable without requiring the Play Store daemon.
 */
internal object InAppUpdateReducer {
    fun onAppUpdateInfo(
        current: InAppUpdateUiState,
        updateAvailability: Int,
        installStatus: Int,
        isFlexibleAllowed: Boolean,
        availableVersionCode: Int?,
        bytesDownloaded: Long = 0L,
        totalBytesToDownload: Long = 0L,
    ): InAppUpdateUiState {
        if (installStatus == InstallStatus.DOWNLOADED) {
            return current.copy(
                phase = InAppUpdatePhase.DOWNLOADED,
                availableVersionCode = availableVersionCode ?: current.availableVersionCode,
                bytesDownloaded = totalBytesToDownload.coerceAtLeast(bytesDownloaded),
                totalBytesToDownload = totalBytesToDownload,
                isDismissed = false,
            )
        }
        if (installStatus == InstallStatus.INSTALLING) {
            return current.copy(
                phase = InAppUpdatePhase.INSTALLING,
                availableVersionCode = availableVersionCode ?: current.availableVersionCode,
                isDismissed = false,
            )
        }
        if (installStatus == InstallStatus.DOWNLOADING || installStatus == InstallStatus.PENDING) {
            return current.copy(
                phase = InAppUpdatePhase.DOWNLOADING,
                availableVersionCode = availableVersionCode ?: current.availableVersionCode,
                bytesDownloaded = bytesDownloaded,
                totalBytesToDownload = totalBytesToDownload,
                isDismissed = false,
            )
        }
        if (updateAvailability == UpdateAvailability.UPDATE_AVAILABLE && isFlexibleAllowed) {
            val isNewerVersion = availableVersionCode != null && availableVersionCode != current.availableVersionCode
            return current.copy(
                phase = InAppUpdatePhase.AVAILABLE,
                availableVersionCode = availableVersionCode,
                bytesDownloaded = 0L,
                totalBytesToDownload = 0L,
                isDismissed = if (isNewerVersion) false else current.isDismissed,
            )
        }
        return if (current.phase == InAppUpdatePhase.DOWNLOADING || current.phase == InAppUpdatePhase.INSTALLING) {
            current
        } else {
            InAppUpdateUiState()
        }
    }

    fun onInstallStatusChanged(
        current: InAppUpdateUiState,
        installStatus: Int,
        bytesDownloaded: Long = 0L,
        totalBytesToDownload: Long = 0L,
    ): InAppUpdateUiState {
        return when (installStatus) {
            InstallStatus.PENDING,
            InstallStatus.DOWNLOADING,
            -> current.copy(
                phase = InAppUpdatePhase.DOWNLOADING,
                bytesDownloaded = bytesDownloaded,
                totalBytesToDownload = totalBytesToDownload,
                isDismissed = false,
            )

            InstallStatus.DOWNLOADED -> current.copy(
                phase = InAppUpdatePhase.DOWNLOADED,
                bytesDownloaded = totalBytesToDownload.coerceAtLeast(bytesDownloaded),
                totalBytesToDownload = totalBytesToDownload,
                isDismissed = false,
            )

            InstallStatus.INSTALLING -> current.copy(
                phase = InAppUpdatePhase.INSTALLING,
                isDismissed = false,
            )

            InstallStatus.INSTALLED -> InAppUpdateUiState()

            InstallStatus.CANCELED -> current.copy(
                phase = InAppUpdatePhase.AVAILABLE,
                bytesDownloaded = 0L,
                totalBytesToDownload = 0L,
                isDismissed = false,
            )

            InstallStatus.FAILED -> current.copy(
                phase = InAppUpdatePhase.FAILED,
                bytesDownloaded = 0L,
                totalBytesToDownload = 0L,
                isDismissed = false,
            )

            else -> current
        }
    }

    fun onUserRequestedDownload(current: InAppUpdateUiState): InAppUpdateUiState {
        return current.copy(
            phase = InAppUpdatePhase.DOWNLOADING,
            bytesDownloaded = 0L,
            totalBytesToDownload = 0L,
            isDismissed = false,
        )
    }

    fun onUpdateFlowResult(current: InAppUpdateUiState, resultCode: Int): InAppUpdateUiState {
        return when (resultCode) {
            Activity.RESULT_OK -> current.copy(
                phase = if (current.phase == InAppUpdatePhase.DOWNLOADED) {
                    InAppUpdatePhase.DOWNLOADED
                } else {
                    InAppUpdatePhase.DOWNLOADING
                },
                isDismissed = false,
            )

            Activity.RESULT_CANCELED -> current.copy(
                phase = InAppUpdatePhase.AVAILABLE,
                bytesDownloaded = 0L,
                totalBytesToDownload = 0L,
                isDismissed = false,
            )

            else -> current.copy(
                phase = InAppUpdatePhase.FAILED,
                bytesDownloaded = 0L,
                totalBytesToDownload = 0L,
                isDismissed = false,
            )
        }
    }

    fun onDismiss(current: InAppUpdateUiState): InAppUpdateUiState {
        return current.copy(isDismissed = true)
    }
}

/**
 * Manages Google Play Flexible In-App Updates:
 * 1. Checks Play Store on launch and resume for a newer versionCode.
 * 2. Exposes reactive [uiState] for the in-app Update Bar ("Update Available" -> "Downloading" -> "Install & Restart").
 * 3. Fails silently when the app is sideloaded or Play Store is unavailable so normal users are never interrupted.
 */
class InAppUpdateController(
    private val activity: ComponentActivity,
) {
    private val appUpdateManager: AppUpdateManager =
        AppUpdateManagerFactory.create(activity.applicationContext)

    private var cachedUpdateInfo: AppUpdateInfo? = null

    private val _uiState = MutableStateFlow(InAppUpdateUiState())
    val uiState: StateFlow<InAppUpdateUiState> = _uiState.asStateFlow()

    private val updateFlowLauncher: ActivityResultLauncher<IntentSenderRequest> =
        activity.registerForActivityResult(
            ActivityResultContracts.StartIntentSenderForResult(),
        ) { result ->
            _uiState.update { current ->
                InAppUpdateReducer.onUpdateFlowResult(current, result.resultCode)
            }
        }

    private val installStateListener = InstallStateUpdatedListener { state ->
        _uiState.update { current ->
            InAppUpdateReducer.onInstallStatusChanged(
                current = current,
                installStatus = state.installStatus(),
                bytesDownloaded = state.bytesDownloaded(),
                totalBytesToDownload = state.totalBytesToDownload(),
            )
        }
    }

    init {
        runCatching {
            appUpdateManager.registerListener(installStateListener)
        }.onFailure { err ->
            Log.d(TAG, "Play in-app update listener unavailable: ${err.message}")
        }
    }

    fun checkForUpdate() {
        runCatching {
            appUpdateManager.appUpdateInfo
                .addOnSuccessListener { info ->
                    val isFlexibleAllowed = info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)
                    if (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE && isFlexibleAllowed) {
                        cachedUpdateInfo = info
                    }
                    _uiState.update { current ->
                        InAppUpdateReducer.onAppUpdateInfo(
                            current = current,
                            updateAvailability = info.updateAvailability(),
                            installStatus = info.installStatus(),
                            isFlexibleAllowed = isFlexibleAllowed,
                            availableVersionCode = info.availableVersionCode(),
                            bytesDownloaded = info.bytesDownloaded(),
                            totalBytesToDownload = info.totalBytesToDownload(),
                        )
                    }
                }
                .addOnFailureListener { err ->
                    // Normal on debug / sideloaded builds not installed from Play Store
                    Log.d(TAG, "Play in-app update check skipped: ${err.message}")
                }
        }.onFailure { err ->
            Log.d(TAG, "Play in-app update check unavailable: ${err.message}")
        }
    }

    fun startFlexibleUpdate() {
        val info = cachedUpdateInfo
        if (info == null) {
            // Re-fetch fresh AppUpdateInfo then immediately launch flexible flow if available
            runCatching {
                appUpdateManager.appUpdateInfo
                    .addOnSuccessListener { freshInfo ->
                        cachedUpdateInfo = freshInfo
                        if (freshInfo.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                            freshInfo.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)
                        ) {
                            launchFlexibleFlow(freshInfo)
                        } else {
                            openPlayStoreListing()
                        }
                    }
                    .addOnFailureListener {
                        openPlayStoreListing()
                    }
            }.onFailure {
                openPlayStoreListing()
            }
            return
        }
        launchFlexibleFlow(info)
    }

    private fun launchFlexibleFlow(info: AppUpdateInfo) {
        _uiState.update { InAppUpdateReducer.onUserRequestedDownload(it) }
        val started = runCatching {
            appUpdateManager.startUpdateFlowForResult(
                info,
                updateFlowLauncher,
                AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build(),
            )
        }.getOrDefault(false)

        if (!started) {
            cachedUpdateInfo = null
            _uiState.update {
                it.copy(
                    phase = InAppUpdatePhase.FAILED,
                    isDismissed = false,
                )
            }
        }
    }

    fun completeUpdate() {
        _uiState.update {
            it.copy(
                phase = InAppUpdatePhase.INSTALLING,
                isDismissed = false,
            )
        }
        runCatching {
            appUpdateManager.completeUpdate()
        }.onFailure {
            openPlayStoreListing()
        }
    }

    fun openPlayStoreListing() {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(PLAY_STORE_APP_URL)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(intent)
        }
    }

    fun dismissBanner() {
        _uiState.update { InAppUpdateReducer.onDismiss(it) }
    }

    fun dispose() {
        runCatching {
            appUpdateManager.unregisterListener(installStateListener)
        }
    }

    companion object {
        private const val TAG = "InAppUpdateController"
    }
}
