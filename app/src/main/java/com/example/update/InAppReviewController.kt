package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.example.BuildConfig
import com.example.R
import com.example.data.preferences.InAppReviewPreferencesSnapshot
import com.google.android.play.core.review.ReviewManager
import com.google.android.play.core.review.ReviewManagerFactory

/**
 * Pure, deterministic eligibility policy for Google Play In-App Review prompts.
 * Complies with Google Play guidelines:
 * - Never prompts on first launch or before meaningful engagement.
 * - Enforces a 30-day client cooldown on top of Play Store's internal quota.
 * - Suppresses automatic prompts once the user has manually opened Play Store to rate.
 * - Never interrupts blocking overlays (in-app updates, modals, or splash).
 */
internal object InAppReviewEligibilityPolicy {
    const val MIN_APP_LAUNCHES = 3
    const val MIN_DETAIL_OPENS = 5
    const val COOLDOWN_MS = 30L * 24L * 60L * 60L * 1000L

    fun shouldPromptForReview(
        snapshot: InAppReviewPreferencesSnapshot,
        nowMs: Long,
        isOverlayBlocking: Boolean = false,
    ): Boolean {
        if (isOverlayBlocking) return false
        if (snapshot.hasTappedRateApp) return false
        if (snapshot.appLaunchCount < MIN_APP_LAUNCHES) return false
        if (snapshot.detailOpenCount < MIN_DETAIL_OPENS) return false
        if (snapshot.lastReviewPromptAtMs > 0L) {
            val elapsed = nowMs - snapshot.lastReviewPromptAtMs
            if (elapsed < COOLDOWN_MS) return false
        }
        return true
    }
}

/**
 * Launches the Google Play Store listing directly for the manual "Rate Us on Play Store"
 * sidebar action, using market:// first with a safe HTTPS Play Store web fallback.
 */
object PlayStoreRatingHelper {
    private const val PLAY_STORE_PACKAGE = "com.android.vending"

    fun buildMarketUri(packageName: String = BuildConfig.APPLICATION_ID): Uri =
        Uri.parse("market://details?id=$packageName")

    fun buildWebStoreUri(packageName: String = BuildConfig.APPLICATION_ID): Uri =
        Uri.parse("https://play.google.com/store/apps/details?id=$packageName")

    fun openPlayStoreForRating(
        context: Context,
        packageName: String = BuildConfig.APPLICATION_ID,
    ): Boolean {
        val marketIntent = Intent(Intent.ACTION_VIEW, buildMarketUri(packageName)).apply {
            setPackage(PLAY_STORE_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openedMarket = runCatching {
            context.startActivity(marketIntent)
            true
        }.getOrDefault(false)
        if (openedMarket) return true

        val webIntent = Intent(Intent.ACTION_VIEW, buildWebStoreUri(packageName)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openedWeb = runCatching {
            context.startActivity(webIntent)
            true
        }.getOrDefault(false)

        if (!openedWeb) {
            Toast.makeText(
                context,
                context.getString(R.string.rate_app_play_store_unavailable),
                Toast.LENGTH_SHORT,
            ).show()
        }
        return openedWeb
    }
}

/**
 * Activity-scoped wrapper around Google Play Core [ReviewManager].
 * Fails silently on emulators, sideloaded builds, or quota limits so the user's
 * normal browsing experience is never interrupted.
 */
class InAppReviewController(
    private val activity: ComponentActivity,
    private val reviewManager: ReviewManager = ReviewManagerFactory.create(activity.applicationContext),
) {
    private var hasAttemptedThisSession: Boolean = false

    fun launchReviewIfPossible(onPromptAttempted: () -> Unit = {}) {
        if (hasAttemptedThisSession || activity.isFinishing || activity.isDestroyed) return
        hasAttemptedThisSession = true
        onPromptAttempted()

        runCatching {
            reviewManager.requestReviewFlow().addOnCompleteListener { requestTask ->
                if (!requestTask.isSuccessful) {
                    Log.d(TAG, "Play in-app review request skipped: ${requestTask.exception?.message}")
                    return@addOnCompleteListener
                }
                if (activity.isFinishing || activity.isDestroyed) return@addOnCompleteListener
                val reviewInfo = requestTask.result
                reviewManager.launchReviewFlow(activity, reviewInfo)
                    .addOnCompleteListener {
                        // Per Google Play guidelines, always continue normal app flow regardless of result.
                    }
            }
        }.onFailure { err ->
            Log.d(TAG, "Play in-app review unavailable: ${err.message}")
        }
    }

    private companion object {
        const val TAG = "InAppReviewController"
    }
}
