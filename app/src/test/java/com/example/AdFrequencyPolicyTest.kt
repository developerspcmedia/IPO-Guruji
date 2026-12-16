package com.example

import com.example.ads.AdMobManager
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdFrequencyPolicyTest {

    @Before
    fun setUp() {
        AdMobManager.resetFullScreenAdStateForTest()
        ShadowLog.clear()
    }

    @After
    fun tearDown() {
        AdMobManager.resetFullScreenAdStateForTest()
    }

    @Test
    fun `interstitial is blocked 60 seconds after an App Open ad and allowed after 180 seconds`() {
        val splashAtMs = 1_000L
        AdMobManager.markSplashCompleted(nowMs = splashAtMs)
        AdMobManager.markFirstBoardShown()

        val appOpenShownAtMs = 200_000L
        AdMobManager.recordAppOpenShown(nowMs = appOpenShownAtMs)

        // 60 seconds after App Open -> blocked by common 180s full-screen gap
        assertFalse(
            AdMobManager.shouldShowInterstitialForOpen(
                detailOpenCount = 2,
                nowMs = appOpenShownAtMs + 60_000L,
            ),
        )
        // 179.999 seconds after App Open -> still blocked
        assertFalse(
            AdMobManager.shouldShowInterstitialForOpen(
                detailOpenCount = 2,
                nowMs = appOpenShownAtMs + 179_999L,
            ),
        )
        // 180 seconds after App Open -> allowed
        assertTrue(
            AdMobManager.shouldShowInterstitialForOpen(
                detailOpenCount = 2,
                nowMs = appOpenShownAtMs + 180_000L,
            ),
        )
    }

    @Test
    fun `App Open is blocked 60 seconds after an interstitial and allowed after 180 seconds`() {
        val interstitialShownAtMs = 300_000L
        AdMobManager.recordInterstitialShown(detailOpenCount = 2, nowMs = interstitialShownAtMs)

        // 60 seconds after Interstitial -> blocked by common 180s full-screen gap
        assertFalse(
            AdMobManager.canShowAppOpenAd(
                nowMs = interstitialShownAtMs + 60_000L,
            ),
        )
        // 179.999 seconds after Interstitial -> still blocked
        assertFalse(
            AdMobManager.canShowAppOpenAd(
                nowMs = interstitialShownAtMs + 179_999L,
            ),
        )
        // 180 seconds after Interstitial -> allowed
        assertTrue(
            AdMobManager.canShowAppOpenAd(
                nowMs = interstitialShownAtMs + 180_000L,
            ),
        )
    }

    @Test
    fun `third interstitial in one session is blocked and logs interstitialSessionCapReached`() {
        val splashAtMs = 1_000L
        AdMobManager.markSplashCompleted(nowMs = splashAtMs)
        AdMobManager.markFirstBoardShown()

        // 1st interstitial on detail open #2
        val firstAtMs = splashAtMs + 150_000L
        assertTrue(
            AdMobManager.shouldShowInterstitialForOpen(
                detailOpenCount = 2,
                nowMs = firstAtMs,
            ),
        )
        AdMobManager.recordInterstitialShown(detailOpenCount = 2, nowMs = firstAtMs)

        // 2nd interstitial on detail open #4 after 180s
        val secondAtMs = firstAtMs + 180_000L
        assertTrue(
            AdMobManager.shouldShowInterstitialForOpen(
                detailOpenCount = 4,
                nowMs = secondAtMs,
            ),
        )
        AdMobManager.recordInterstitialShown(detailOpenCount = 4, nowMs = secondAtMs)

        ShadowLog.clear()

        // 3rd interstitial attempt on detail open #6 even well after 180s -> blocked by session cap
        val thirdAtMs = secondAtMs + 300_000L
        assertFalse(
            AdMobManager.shouldShowInterstitialForOpen(
                detailOpenCount = 6,
                nowMs = thirdAtMs,
            ),
        )

        val logs = ShadowLog.getLogsForTag("AdMobManager")
        assertTrue(
            "Expected interstitialSessionCapReached log entry, got: $logs",
            logs.any { it.msg.contains("interstitialSessionCapReached") },
        )
    }

    @Test
    fun `no interstitial appears within 120 seconds of splash or before first board is shown`() {
        val splashAtMs = 10_000L
        AdMobManager.markSplashCompleted(nowMs = splashAtMs)

        // Even after 120s, blocked while first board screen has not been shown yet
        assertFalse(
            AdMobManager.shouldShowInterstitialForOpen(
                detailOpenCount = 2,
                nowMs = splashAtMs + 180_000L,
            ),
        )

        AdMobManager.markFirstBoardShown()

        // Within 120 seconds of splash -> blocked
        assertFalse(
            AdMobManager.shouldShowInterstitialForOpen(
                detailOpenCount = 2,
                nowMs = splashAtMs + 60_000L,
            ),
        )
        assertFalse(
            AdMobManager.shouldShowInterstitialForOpen(
                detailOpenCount = 2,
                nowMs = splashAtMs + 119_999L,
            ),
        )

        // Exactly 120 seconds after splash with first board shown -> allowed
        assertTrue(
            AdMobManager.shouldShowInterstitialForOpen(
                detailOpenCount = 2,
                nowMs = splashAtMs + 120_000L,
            ),
        )
    }

    @Test
    fun `first detail open never shows an interstitial and subsequent ads follow every 2nd open`() {
        val splashAtMs = 1_000L
        AdMobManager.markSplashCompleted(nowMs = splashAtMs)
        AdMobManager.markFirstBoardShown()

        val afterSplashMs = splashAtMs + 200_000L

        val open1 = AdMobManager.recordSessionDetailOpen()
        assertFalse(
            AdMobManager.shouldShowInterstitialForOpen(
                detailOpenCount = open1,
                nowMs = afterSplashMs,
            ),
        )

        val open2 = AdMobManager.recordSessionDetailOpen()
        assertTrue(
            AdMobManager.shouldShowInterstitialForOpen(
                detailOpenCount = open2,
                nowMs = afterSplashMs,
            ),
        )
        AdMobManager.recordInterstitialShown(detailOpenCount = open2, nowMs = afterSplashMs)

        // Open 3 even after 180s -> skipped because frequency is every 2nd detail open
        val open3 = AdMobManager.recordSessionDetailOpen()
        assertFalse(
            AdMobManager.shouldShowInterstitialForOpen(
                detailOpenCount = open3,
                nowMs = afterSplashMs + 200_000L,
            ),
        )

        // Open 4 after 180s -> eligible
        val open4 = AdMobManager.recordSessionDetailOpen()
        assertTrue(
            AdMobManager.shouldShowInterstitialForOpen(
                detailOpenCount = open4,
                nowMs = afterSplashMs + 200_000L,
            ),
        )
    }

    @Test
    fun `shared full-screen gap check keeps 90s App Open and 45s interstitial minimums`() {
        val t0 = 100_000L

        // App Open 90s minimum still enforced even if common timestamp is 0
        assertFalse(
            AdMobManager.isFullScreenAdGapSatisfied(
                lastFullScreenAdShownMs = 0L,
                lastSpecificAdShownMs = t0,
                minSpecificIntervalMs = AdMobManager.MIN_APP_OPEN_RESUME_INTERVAL_MS,
                nowMs = t0 + 89_999L,
            ),
        )
        assertTrue(
            AdMobManager.isFullScreenAdGapSatisfied(
                lastFullScreenAdShownMs = 0L,
                lastSpecificAdShownMs = t0,
                minSpecificIntervalMs = AdMobManager.MIN_APP_OPEN_RESUME_INTERVAL_MS,
                nowMs = t0 + 90_000L,
            ),
        )

        // Interstitial 45s minimum still enforced even if common timestamp is 0
        assertFalse(
            AdMobManager.isFullScreenAdGapSatisfied(
                lastFullScreenAdShownMs = 0L,
                lastSpecificAdShownMs = t0,
                minSpecificIntervalMs = AdMobManager.MIN_INTERSTITIAL_INTERVAL_MS,
                nowMs = t0 + 44_999L,
            ),
        )
        assertTrue(
            AdMobManager.isFullScreenAdGapSatisfied(
                lastFullScreenAdShownMs = 0L,
                lastSpecificAdShownMs = t0,
                minSpecificIntervalMs = AdMobManager.MIN_INTERSTITIAL_INTERVAL_MS,
                nowMs = t0 + 45_000L,
            ),
        )
    }
}
