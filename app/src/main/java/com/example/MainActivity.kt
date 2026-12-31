package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ads.AdMobManager
import com.example.ads.ConsentManager
import com.example.ai.configureAppCheck
import com.example.data.preferences.ThemePreference
import com.example.notifications.IpoNotificationManager
import com.example.ui.navigation.AppNavigation
import com.example.ui.screens.AppOpenSplashScreen
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.theme.resolveEffectiveTheme
import com.example.ui.viewmodel.IpoBoardViewModel
import com.example.update.InAppReviewController
import com.example.update.InAppUpdateController
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private lateinit var inAppUpdateController: InAppUpdateController
    private lateinit var inAppReviewController: InAppReviewController
    private var pendingNotificationIpoId by mutableStateOf<String?>(null)
    private var pendingOpenAllotmentAlerts by mutableStateOf(false)
    private var pendingOpenNewsTab by mutableStateOf(false)
    private var pendingNewsArticleId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before any UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        ConsentManager.gatherConsent(this) {
            AdMobManager.initialize(applicationContext)
        }
        IpoNotificationManager.ensureChannels(applicationContext)
        IpoNotificationManager.schedulePeriodicSync(applicationContext)
        inAppUpdateController = InAppUpdateController(this)
        inAppUpdateController.checkForUpdate()
        inAppReviewController = InAppReviewController(this)
        pendingNotificationIpoId = intent?.getStringExtra(IpoNotificationManager.EXTRA_IPO_ID)
        pendingOpenAllotmentAlerts = intent?.getBooleanExtra(
            IpoNotificationManager.EXTRA_OPEN_ALLOTMENT_ALERTS,
            false,
        ) == true
        pendingOpenNewsTab = intent?.getBooleanExtra(
            IpoNotificationManager.EXTRA_OPEN_NEWS_TAB,
            false,
        ) == true
        pendingNewsArticleId = intent?.getStringExtra(IpoNotificationManager.EXTRA_NEWS_ARTICLE_ID)

        val container = (application as IpoApplication).appContainer
        val adminOverrideRepository = container.adminOverrideRepository
        val ipoRepository = container.ipoRepository
        val allotmentRepository = container.allotmentRepository
        val usIpoRepository = container.usIpoRepository
        val marketWrapRepository = container.marketWrapRepository
        val stockEventsRepository = container.stockEventsRepository
        val economicCalendarRepository = container.economicCalendarRepository
        val userProfileRepository = container.userProfileRepository
        val newsRepository = container.newsRepository
        val preferencesRepository = container.preferencesRepository
        if (savedInstanceState == null) {
            lifecycleScope.launch {
                runCatching { preferencesRepository.incrementAppLaunchCount() }
            }
        }

        setContent {
            val boardViewModel: IpoBoardViewModel = viewModel(
                factory = IpoBoardViewModel.Factory(
                    ipoRepository = ipoRepository,
                    preferencesRepository = preferencesRepository,
                    newsRepository = newsRepository,
                    appContext = applicationContext,
                ),
            )
            val uiState by boardViewModel.uiState.collectAsStateWithLifecycle()
            val inAppUpdateState by inAppUpdateController.uiState.collectAsStateWithLifecycle()
            var showOpenPage by rememberSaveable { mutableStateOf(true) }

            val effectiveTheme = resolveEffectiveTheme(uiState.themePreference)
            val isDarkBars = effectiveTheme == ThemePreference.DARK

            LaunchedEffect(isDarkBars) {
                if (isDarkBars) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(
                            AndroidColor.TRANSPARENT,
                            AndroidColor.TRANSPARENT,
                        ),
                        navigationBarStyle = SystemBarStyle.light(
                            AndroidColor.TRANSPARENT,
                            AndroidColor.TRANSPARENT,
                        ),
                    )
                }
            }

            IpoPulseTheme(themePreference = uiState.themePreference) {
                Crossfade(
                    targetState = showOpenPage,
                    animationSpec = tween(durationMillis = 280),
                    label = "open_page_transition",
                ) { showingSplash ->
                    if (showingSplash) {
                        AppOpenSplashScreen(
                            onAdImpression = { boardViewModel.recordAdImpression() },
                            onFinished = { showOpenPage = false },
                        )
                    } else {
                        AppNavigation(
                            boardViewModel = boardViewModel,
                            uiState = uiState,
                            ipoRepository = ipoRepository,
                            adminOverrideRepository = adminOverrideRepository,
                            userProfileRepository = userProfileRepository,
                            allotmentRepository = allotmentRepository,
                            usIpoRepository = usIpoRepository,
                            marketWrapRepository = marketWrapRepository,
                            stockEventsRepository = stockEventsRepository,
                            economicCalendarRepository = economicCalendarRepository,
                            pendingNotificationIpoId = pendingNotificationIpoId,
                            onConsumeNotificationIpoId = { pendingNotificationIpoId = null },
                            pendingOpenAllotmentAlerts = pendingOpenAllotmentAlerts,
                            onConsumeOpenAllotmentAlerts = { pendingOpenAllotmentAlerts = false },
                            pendingOpenNewsTab = pendingOpenNewsTab,
                            pendingNewsArticleId = pendingNewsArticleId,
                            onConsumeOpenNewsTab = {
                                pendingOpenNewsTab = false
                                pendingNewsArticleId = null
                            },
                            inAppUpdateState = inAppUpdateState,
                            onStartAppUpdate = inAppUpdateController::startFlexibleUpdate,
                            onCompleteAppUpdate = inAppUpdateController::completeUpdate,
                            onOpenPlayStoreUpdate = inAppUpdateController::openPlayStoreListing,
                            onDismissAppUpdate = inAppUpdateController::dismissBanner,
                            onRequestInAppReview = { onPromptAttempted ->
                                inAppReviewController.launchReviewIfPossible(onPromptAttempted)
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::inAppUpdateController.isInitialized) {
            inAppUpdateController.checkForUpdate()
        }
    }

    override fun onDestroy() {
        if (::inAppUpdateController.isInitialized) {
            inAppUpdateController.dispose()
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val ipoId = intent.getStringExtra(IpoNotificationManager.EXTRA_IPO_ID)
        if (!ipoId.isNullOrBlank()) {
            pendingNotificationIpoId = ipoId
        }
        if (intent.getBooleanExtra(IpoNotificationManager.EXTRA_OPEN_ALLOTMENT_ALERTS, false)) {
            pendingOpenAllotmentAlerts = true
        }
        if (intent.getBooleanExtra(IpoNotificationManager.EXTRA_OPEN_NEWS_TAB, false)) {
            pendingOpenNewsTab = true
            pendingNewsArticleId = intent.getStringExtra(IpoNotificationManager.EXTRA_NEWS_ARTICLE_ID)
        }
    }
}
