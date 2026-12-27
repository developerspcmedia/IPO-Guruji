package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.IpoSeedData
import com.example.data.model.BoardType
import com.example.data.model.IpoDateUtils
import com.example.data.model.IpoEntity
import com.example.data.model.IpoNewsArticle
import com.example.data.model.IpoNewsCatalog
import com.example.data.model.IpoStatus
import com.example.data.model.IpoTimelineBucket
import com.example.data.model.NewsCategory
import com.example.data.preferences.NewsNotificationPreferencesSnapshot
import com.example.data.preferences.ThemePreference
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.CatalogSyncSummary
import com.example.data.repository.IpoFilingVerifier
import com.example.data.repository.IpoNewsRepository
import com.example.data.repository.IpoRepository
import com.example.data.repository.LiveIpoCloudRepository
import com.example.data.repository.LiveSubscriptionRepository
import com.example.notifications.IpoNotificationManager
import com.example.widget.IpoLiveWidgetProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class BoardFilter(val label: String) {
    ALL("All"),
    MAINBOARD("Mainboard"),
    SME("SME"),
}

enum class StatusFilter(val label: String) {
    ALL("All IPOs"),
    LIVE("Open"),
    ALLOTMENT("Allotment"),
    PRE_APPLY("Pre-Apply"),
    UPCOMING("Upcoming"),
    CLOSED("Closed"),
}

enum class BoardTimelineTab(val label: String) {
    CURRENT("Current"),
    UPCOMING("Upcoming"),
    LISTED("Listed"),
}

enum class RadarSortMode(val label: String) {
    SUBSCRIPTION_X("Most Subscribed"),
}

enum class BoardSortMode(val label: String) {
    DEFAULT("Featured"),
    HIGHEST_SUB("Top Subs"),
    CLOSING_SOON("Closing Soon"),
    ISSUE_SIZE("Issue Size"),
}

data class MarketPulseSummary(
    val liveCount: Int = 0,
    val preApplyCount: Int = 0,
    val upcomingCount: Int = 0,
    val closedCount: Int = 0,
    val smeCount: Int = 0,
)

data class IpoBoardUiState(
    val allIpos: List<IpoEntity> = emptyList(),
    val filteredIpos: List<IpoEntity> = emptyList(),
    val radarIpos: List<IpoEntity> = emptyList(),
    val newsArticles: List<IpoNewsArticle> = IpoNewsCatalog.getLatestNews(),
    val boardFilter: BoardFilter = BoardFilter.MAINBOARD,
    val mainboardCount: Int = 0,
    val smeCount: Int = 0,
    val timelineTab: BoardTimelineTab = BoardTimelineTab.CURRENT,
    val statusFilter: StatusFilter = StatusFilter.ALL,
    val boardSortMode: BoardSortMode = BoardSortMode.DEFAULT,
    val savedOnlyFilter: Boolean = false,
    val bookmarkedIpoIds: Set<String> = emptySet(),
    val compactCardsEnabled: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val isRefreshing: Boolean = false,
    val isRefreshingCatalog: Boolean = false,
    val lastSyncedLabel: String = "Syncing...",
    val dataUpdatedAtMs: Long = 0L,
    val isDataDelayed: Boolean = false,
    val liveSourcesLabel: String = "Firestore Cloud • NSE • BSE • Chittorgarh • IPOWatch",
    val syncStatusMessage: String? = null,
    val subscriptionSourcesStatusLine: String? = null,
    val liveNewsSourcesLabel: String = "ET IPO • LiveMint • Google News",
    val marketPulse: MarketPulseSummary = MarketPulseSummary(),
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val adImpressionCount: Int = 0,
    val notifyNewIpoEnabled: Boolean = true,
    val notifyOpenIpoEnabled: Boolean = true,
    val notifyNewsAlertsEnabled: Boolean = true,
    val newsAlertCategories: Set<NewsCategory> = NewsNotificationPreferencesSnapshot.DEFAULT_NEWS_ALERT_CATEGORIES,
    val unreadNewsCount: Int = 0,
    val day3ReminderIpoIds: Set<String> = emptySet(),
    val isLoading: Boolean = true,
)

class IpoBoardViewModel(
    private val ipoRepository: IpoRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val newsRepository: IpoNewsRepository = IpoNewsRepository(),
    private val appContext: Context? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

    private val boardFilter = MutableStateFlow(BoardFilter.MAINBOARD)
    private val timelineTab = MutableStateFlow(BoardTimelineTab.CURRENT)
    private val statusFilter = MutableStateFlow(StatusFilter.ALL)
    private val boardSortMode = MutableStateFlow(BoardSortMode.DEFAULT)
    private val savedOnlyFilter = MutableStateFlow(false)
    private val searchQuery = MutableStateFlow("")
    private val isSearchActive = MutableStateFlow(false)
    private val isRefreshing = MutableStateFlow(false)
    private val isRefreshingCatalog = MutableStateFlow(false)
    private val newsArticles = MutableStateFlow(
        newsRepository.getCachedMergedArticles().ifEmpty { IpoNewsCatalog.getLatestNews() },
    )
    private val lastSyncedLabel = MutableStateFlow("Syncing...")
    private val dataUpdatedAtMs = MutableStateFlow(0L)
    private val isDataDelayed = MutableStateFlow(false)
    private val liveSourcesLabel = MutableStateFlow("Firestore Cloud • NSE • BSE • Chittorgarh • IPOWatch")
    private val syncStatusMessage = MutableStateFlow<String?>(null)
    private val subscriptionSourcesStatusLine = MutableStateFlow<String?>(null)
    private val liveNewsSourcesLabel = MutableStateFlow(
        newsRepository.getCachedSourcesSummary()
            .takeIf { it.isNotEmpty() }
            ?.joinToString(" • ")
            ?: "IPO Guruji • ET IPO • LiveMint • Google News",
    )
    private var lastSyncEpochMs: Long = 0L
    private var lastSuccessfulSyncLabel: String? = null
    private var isBoardVisible: Boolean = false
    private var boardPollJob: Job? = null

    init {
        viewModelScope.launch {
            val persistedBundleTs = runCatching {
                preferencesRepository.getLastBundleSuccessAtMs()
            }.getOrDefault(0L)
            if (persistedBundleTs > 0L && dataUpdatedAtMs.value == 0L) {
                applyBundleFreshnessTimestamp(persistedBundleTs, clockMs())
            }
        }
        refreshAllOnOpen()
    }

    private val primaryFilterFlow = combine(
        boardFilter,
        timelineTab,
        statusFilter,
        boardSortMode,
        savedOnlyFilter,
    ) { board, timeline, status, boardSort, savedOnly ->
        PrimaryFilters(board, timeline, status, boardSort, savedOnly)
    }

    private val filterFlow = combine(
        primaryFilterFlow,
        searchQuery,
        isSearchActive,
    ) { primary, query, searchOpen ->
        FilterParams(
            board = primary.board,
            timeline = primary.timeline,
            status = primary.status,
            boardSort = primary.boardSort,
            savedOnly = primary.savedOnly,
            query = query,
            searchOpen = searchOpen,
        )
    }

    private val syncStatusFlow = combine(
        isRefreshing,
        isRefreshingCatalog,
        lastSyncedLabel,
        liveSourcesLabel,
        syncStatusMessage,
    ) { refreshing, refreshingCatalog, syncedLabel, sources, statusMsg ->
        SyncStatus(refreshing, refreshingCatalog, syncedLabel, sources, statusMsg)
    }

    private val freshnessMetaFlow = combine(
        dataUpdatedAtMs,
        isDataDelayed,
    ) { updatedAtMs, delayed ->
        updatedAtMs to delayed
    }

    private val syncMetaFlow = combine(
        syncStatusFlow,
        newsArticles,
        liveNewsSourcesLabel,
        subscriptionSourcesStatusLine,
        freshnessMetaFlow,
    ) { status, articles, sourcesLabel, subSourcesLine, freshness ->
        SyncMeta(
            isRefreshing = status.isRefreshing,
            isRefreshingCatalog = status.isRefreshingCatalog,
            newsArticles = articles,
            lastSyncedLabel = status.lastSyncedLabel,
            dataUpdatedAtMs = freshness.first,
            isDataDelayed = freshness.second,
            liveSourcesLabel = status.liveSourcesLabel,
            syncStatusMessage = status.syncStatusMessage,
            subscriptionSourcesStatusLine = subSourcesLine,
            liveNewsSourcesLabel = sourcesLabel,
        )
    }

    private val newsPrefsFlow = combine(
        preferencesRepository.notifyNewsAlertsEnabled,
        preferencesRepository.newsAlertCategories,
        preferencesRepository.unreadNewsIds,
        preferencesRepository.day3ReminderIpoIds,
    ) { notifyNews, categories, unreadIds, day3Ids ->
        NewsAndSmartAlertsMeta(
            notifyNewsAlertsEnabled = notifyNews,
            newsAlertCategories = categories,
            unreadNewsCount = unreadIds.size,
            day3ReminderIpoIds = day3Ids,
        )
    }

    private val uxPrefsFlow = combine(
        preferencesRepository.bookmarkedIpoIds,
        preferencesRepository.compactCardsEnabled,
        preferencesRepository.biometricLockEnabled,
    ) { bookmarks, compactCards, biometricLock ->
        UxPrefsMeta(
            bookmarkedIpoIds = bookmarks,
            compactCardsEnabled = compactCards,
            biometricLockEnabled = biometricLock,
        )
    }

    private val corePrefsFlow = combine(
        preferencesRepository.themePreference,
        preferencesRepository.adImpressionCount,
        preferencesRepository.notifyNewIpoEnabled,
        preferencesRepository.notifyOpenIpoEnabled,
    ) { themePref, impressions, notifyNew, notifyOpen ->
        CorePrefsMeta(
            themePreference = themePref,
            adImpressionCount = impressions,
            notifyNewIpoEnabled = notifyNew,
            notifyOpenIpoEnabled = notifyOpen,
        )
    }

    private val userPrefsFlow = combine(
        corePrefsFlow,
        newsPrefsFlow,
        uxPrefsFlow,
    ) { core, alertsMeta, ux ->
        UserPrefsMeta(
            themePreference = core.themePreference,
            adImpressionCount = core.adImpressionCount,
            notifyNewIpoEnabled = core.notifyNewIpoEnabled,
            notifyOpenIpoEnabled = core.notifyOpenIpoEnabled,
            notifyNewsAlertsEnabled = alertsMeta.notifyNewsAlertsEnabled,
            newsAlertCategories = alertsMeta.newsAlertCategories,
            unreadNewsCount = alertsMeta.unreadNewsCount,
            day3ReminderIpoIds = alertsMeta.day3ReminderIpoIds,
            bookmarkedIpoIds = ux.bookmarkedIpoIds,
            compactCardsEnabled = ux.compactCardsEnabled,
            biometricLockEnabled = ux.biometricLockEnabled,
        )
    }

    val uiState: StateFlow<IpoBoardUiState> = combine(
        ipoRepository.observeAllIpos(),
        filterFlow,
        syncMetaFlow,
        userPrefsFlow,
    ) { rawIpos, filters, syncMeta, userPrefs ->
        val nowMs = clockMs()
        val ipos = rawIpos.filter { IpoFilingVerifier.isDisplayableEntity(it, nowMs) }
        val query = filters.query.trim().lowercase()
        val currentTabIpos = ipos.filter { ipo ->
            IpoDateUtils.classifyTimelineTab(
                openDate = ipo.openDate,
                closeDate = ipo.closeDate,
                listingDate = ipo.listingDate,
                status = ipo.status,
                referenceTimeMs = nowMs,
            ) == IpoTimelineBucket.CURRENT
        }
        val timelineScopedIpos = when (filters.timeline) {
            BoardTimelineTab.CURRENT -> currentTabIpos
            BoardTimelineTab.UPCOMING -> ipos.filter { ipo ->
                IpoDateUtils.classifyTimelineTab(
                    openDate = ipo.openDate,
                    closeDate = ipo.closeDate,
                    listingDate = ipo.listingDate,
                    status = ipo.status,
                    referenceTimeMs = nowMs,
                ) == IpoTimelineBucket.UPCOMING
            }
            BoardTimelineTab.LISTED -> rawIpos.filter { ipo ->
                IpoFilingVerifier.isListedTabEligible(ipo, nowMs)
            }.sortedWith(
                compareByDescending<IpoEntity> { ipo ->
                    IpoDateUtils.parseFlexibleDateMs(ipo.listingDate, nowMs) ?: Long.MIN_VALUE
                }.thenBy { it.companyName.lowercase() },
            )
        }
        val matchingAcrossBoards = timelineScopedIpos.filter { ipo ->
            val queryMatches = if (query.isEmpty()) {
                true
            } else {
                ipo.companyName.lowercase().contains(query) ||
                    ipo.shortCode.lowercase().contains(query) ||
                    ipo.sector.lowercase().contains(query) ||
                    ipo.exchange.lowercase().contains(query)
            }
            val savedMatches = if (filters.savedOnly && filters.timeline != BoardTimelineTab.LISTED) {
                ipo.id in userPrefs.bookmarkedIpoIds
            } else {
                true
            }
            queryMatches && savedMatches
        }
        val mainboardCount = matchingAcrossBoards.count { it.boardType == BoardType.MAINBOARD }
            .let { if (filters.timeline == BoardTimelineTab.LISTED) minOf(it, MAX_LISTED_TAB_ITEMS) else it }
        val smeCount = matchingAcrossBoards.count { it.boardType == BoardType.SME }
            .let { if (filters.timeline == BoardTimelineTab.LISTED) minOf(it, MAX_LISTED_TAB_ITEMS) else it }
        val filtered = matchingAcrossBoards.filter { ipo ->
            when (filters.board) {
                BoardFilter.ALL -> true
                BoardFilter.MAINBOARD -> ipo.boardType == BoardType.MAINBOARD
                BoardFilter.SME -> ipo.boardType == BoardType.SME
            }
        }.let { list ->
            if (filters.timeline == BoardTimelineTab.LISTED) {
                list.take(MAX_LISTED_TAB_ITEMS)
            } else {
                when (filters.boardSort) {
                    BoardSortMode.DEFAULT -> when (filters.timeline) {
                        BoardTimelineTab.CURRENT -> list.sortedWith(IpoDateUtils.currentTabComparator(nowMs))
                        BoardTimelineTab.UPCOMING -> list.sortedWith(
                            compareBy<IpoEntity> { ipo ->
                                IpoDateUtils.parseFlexibleDateMs(ipo.openDate, nowMs) ?: Long.MAX_VALUE
                            }.thenBy { it.sortOrder }
                                .thenBy { it.companyName.lowercase() },
                        )
                        BoardTimelineTab.LISTED -> list.take(MAX_LISTED_TAB_ITEMS)
                    }
                    BoardSortMode.HIGHEST_SUB -> list.sortedByDescending { it.totalSubX }
                    BoardSortMode.CLOSING_SOON -> list.sortedBy { ipo ->
                        IpoDateUtils.parseFlexibleDateMs(ipo.closeDate, nowMs) ?: Long.MAX_VALUE
                    }
                    BoardSortMode.ISSUE_SIZE -> list.sortedByDescending { it.issueSizeCr }
                }
            }
        }

        val radar = currentTabIpos.sortedByDescending { it.totalSubX }

        IpoBoardUiState(
            allIpos = ipos,
            filteredIpos = filtered,
            radarIpos = radar,
            newsArticles = syncMeta.newsArticles,
            boardFilter = filters.board,
            mainboardCount = mainboardCount,
            smeCount = smeCount,
            timelineTab = filters.timeline,
            statusFilter = filters.status,
            boardSortMode = filters.boardSort,
            savedOnlyFilter = filters.savedOnly,
            bookmarkedIpoIds = userPrefs.bookmarkedIpoIds,
            compactCardsEnabled = userPrefs.compactCardsEnabled,
            biometricLockEnabled = userPrefs.biometricLockEnabled,
            searchQuery = filters.query,
            isSearchActive = filters.searchOpen,
            isRefreshing = syncMeta.isRefreshing,
            isRefreshingCatalog = syncMeta.isRefreshingCatalog,
            lastSyncedLabel = syncMeta.lastSyncedLabel,
            dataUpdatedAtMs = syncMeta.dataUpdatedAtMs,
            isDataDelayed = syncMeta.isDataDelayed,
            liveSourcesLabel = syncMeta.liveSourcesLabel,
            syncStatusMessage = syncMeta.syncStatusMessage,
            subscriptionSourcesStatusLine = syncMeta.subscriptionSourcesStatusLine,
            liveNewsSourcesLabel = syncMeta.liveNewsSourcesLabel,
            marketPulse = MarketPulseSummary(
                liveCount = ipos.count { it.status == IpoStatus.LIVE },
                preApplyCount = ipos.count { it.status == IpoStatus.PRE_APPLY },
                upcomingCount = ipos.count { it.status == IpoStatus.UPCOMING },
                closedCount = ipos.count { it.status == IpoStatus.CLOSED },
                smeCount = ipos.count { it.boardType == BoardType.SME },
            ),
            themePreference = userPrefs.themePreference,
            adImpressionCount = userPrefs.adImpressionCount,
            notifyNewIpoEnabled = userPrefs.notifyNewIpoEnabled,
            notifyOpenIpoEnabled = userPrefs.notifyOpenIpoEnabled,
            notifyNewsAlertsEnabled = userPrefs.notifyNewsAlertsEnabled,
            newsAlertCategories = userPrefs.newsAlertCategories,
            unreadNewsCount = userPrefs.unreadNewsCount,
            day3ReminderIpoIds = userPrefs.day3ReminderIpoIds,
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = IpoBoardUiState(),
    )

    fun refreshAllOnOpen() {
        refreshMarketPulse(isManual = false)
    }

    fun onAppForegrounded() {
        refreshFreshnessIndicators()
        refreshMarketPulse(isManual = false)
    }

    fun onBoardVisible() {
        isBoardVisible = true
        // Continuous polling is disabled to protect Firestore's free read quota.
        boardPollJob?.cancel()
        boardPollJob = null
        refreshFreshnessIndicators()
    }

    fun onBoardHidden() {
        isBoardVisible = false
        boardPollJob?.cancel()
        boardPollJob = null
    }

    internal fun refreshFreshnessIndicators(nowMs: Long = clockMs()) {
        val bundleTs = dataUpdatedAtMs.value
        if (bundleTs > 0L) {
            applyBundleFreshnessTimestamp(bundleTs, nowMs)
        }
    }

    private fun applyBundleFreshnessTimestamp(bundleTs: Long, nowMs: Long) {
        dataUpdatedAtMs.value = bundleTs
        val label = LiveIpoCloudRepository.formatUpdatedAgoLabel(bundleTs, nowMs)
        lastSuccessfulSyncLabel = label
        lastSyncedLabel.value = label
        isDataDelayed.value = LiveIpoCloudRepository.isDataDelayed(bundleTs, nowMs)
    }

    fun setBoardFilter(filter: BoardFilter) {
        boardFilter.value = if (filter == BoardFilter.ALL) BoardFilter.MAINBOARD else filter
    }

    fun setTimelineTab(tab: BoardTimelineTab) {
        timelineTab.value = tab
    }

    fun setStatusFilter(filter: StatusFilter) {
        statusFilter.value = filter
    }

    fun setBoardSortMode(mode: BoardSortMode) {
        boardSortMode.value = mode
    }

    fun setSavedOnlyFilter(savedOnly: Boolean) {
        savedOnlyFilter.value = savedOnly
    }

    fun toggleBookmarkIpo(ipoId: String) {
        viewModelScope.launch {
            preferencesRepository.toggleBookmarkIpo(ipoId)
        }
    }

    fun setCompactCardsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setCompactCardsEnabled(enabled)
        }
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setBiometricLockEnabled(enabled)
        }
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setSearchActive(active: Boolean) {
        isSearchActive.value = active
        if (!active) searchQuery.value = ""
    }

    fun refreshCatalogNow() {
        if (isRefreshingCatalog.value) return
        viewModelScope.launch {
            isRefreshingCatalog.value = true
            try {
                val syncSummary = ipoRepository.syncLiveCatalog(forceManual = true)
                applyCatalogSyncSummary(syncSummary, manualTap = true)
                if (!syncSummary.skippedByRefreshGuard && syncSummary.activeSources.isNotEmpty()) {
                    dispatchSyncNotifications(syncSummary)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                val failureLabel = lastSuccessfulSyncLabel?.let {
                    "Last updated $it (couldn't refresh now)"
                } ?: "Couldn't refresh now"
                lastSyncedLabel.value = failureLabel
                syncStatusMessage.value = failureLabel
            } finally {
                isRefreshingCatalog.value = false
            }
        }
    }

    fun refreshMarketPulse(isManual: Boolean = false) {
        if (isRefreshing.value) return
        viewModelScope.launch {
            isRefreshing.value = true
            isRefreshingCatalog.value = true
            try {
                val (syncSummary, newsResult) = coroutineScope {
                    val catalogDeferred = async { ipoRepository.syncLiveCatalog(forceManual = isManual) }
                    val newsDeferred = async {
                        newsRepository.fetchLatestNews(
                            catalog = IpoSeedData.createInitialCatalog(),
                            forceRefresh = isManual,
                        )
                    }
                    catalogDeferred.await() to newsDeferred.await()
                }

                newsArticles.value = newsResult.articles
                liveNewsSourcesLabel.value = newsResult.activeSourceNames.joinToString(" • ")
                applyCatalogSyncSummary(syncSummary, manualTap = isManual, hasLiveNews = newsResult.liveSourceCount > 0)
                if (!syncSummary.skippedByRefreshGuard && syncSummary.activeSources.isNotEmpty()) {
                    dispatchSyncNotifications(syncSummary)
                }
                dispatchNewsNotifications(newsResult.articles)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                if (isManual) {
                    val failureLabel = lastSuccessfulSyncLabel?.let {
                        "Last updated $it (couldn't refresh now)"
                    } ?: "Couldn't refresh now"
                    lastSyncedLabel.value = failureLabel
                    syncStatusMessage.value = failureLabel
                }
            } finally {
                isRefreshing.value = false
                isRefreshingCatalog.value = false
            }
        }
    }

    private suspend fun dispatchSyncNotifications(summary: CatalogSyncSummary) {
        val ctx = appContext ?: return
        IpoNotificationManager.processSyncNotifications(
            context = ctx,
            preferencesRepository = preferencesRepository,
            previousIpos = summary.previousIpos,
            updatedIpos = summary.updatedIpos,
        )
        IpoNotificationManager.processSmartIpoAlerts(
            context = ctx,
            preferencesRepository = preferencesRepository,
            ipos = summary.updatedIpos,
        )
        IpoLiveWidgetProvider.requestWidgetUpdate(ctx)
    }

    private suspend fun dispatchNewsNotifications(articles: List<IpoNewsArticle>) {
        val ctx = appContext ?: return
        IpoNotificationManager.processNewsSyncNotifications(
            context = ctx,
            preferencesRepository = preferencesRepository,
            articles = articles,
            allowSystemNotification = false,
        )
    }

    internal fun applyCatalogSyncSummary(
        syncSummary: CatalogSyncSummary,
        manualTap: Boolean,
        hasLiveNews: Boolean = false,
    ) {
        val nowMs = clockMs()
        LiveSubscriptionRepository.formatSourceStatuses(syncSummary.subscriptionSourceStatuses)?.let {
            subscriptionSourcesStatusLine.value = it
        }
        val bundleTs = syncSummary.dataBundleLastSuccessAtMs
        if (bundleTs > 0L) {
            applyBundleFreshnessTimestamp(bundleTs, nowMs)
            val freshnessLabel = lastSyncedLabel.value
            if (syncSummary.skippedByRefreshGuard) {
                if (manualTap) {
                    syncStatusMessage.value = "$freshnessLabel • Recently synced"
                }
                return
            }
            if (syncSummary.activeSources.isNotEmpty()) {
                val distinctProviders = syncSummary.activeSources
                    .mapNotNull { IpoFilingVerifier.providerFamily(it).takeIf { f -> f.isNotBlank() } }
                    .distinct()
                val sourcesJoined = distinctProviders.ifEmpty { syncSummary.activeSources }.joinToString(" • ")
                liveSourcesLabel.value = sourcesJoined
                val countTotal = syncSummary.updatedExistingCount + syncSummary.discoveredLiveCount
                syncStatusMessage.value = if (countTotal > 0) {
                    "Synced $countTotal IPOs ($sourcesJoined) • $freshnessLabel"
                } else {
                    "$sourcesJoined • $freshnessLabel"
                }
                lastSyncEpochMs = nowMs
            } else if (manualTap) {
                syncStatusMessage.value = "$freshnessLabel (couldn't refresh now)"
            }
            return
        }

        if (syncSummary.skippedByRefreshGuard) {
            if (manualTap) {
                syncStatusMessage.value = lastSuccessfulSyncLabel?.let { "$it • Recently synced" }
                    ?: "Recently synced"
            }
            return
        }

        if (syncSummary.activeSources.isNotEmpty()) {
            val distinctProviders = syncSummary.activeSources
                .mapNotNull { IpoFilingVerifier.providerFamily(it).takeIf { f -> f.isNotBlank() } }
                .distinct()
            val sourcesJoined = distinctProviders.ifEmpty { syncSummary.activeSources }.joinToString(" • ")
            liveSourcesLabel.value = sourcesJoined
            val countTotal = syncSummary.updatedExistingCount + syncSummary.discoveredLiveCount
            val filteredNote = if (syncSummary.excludedUnconfirmedCount > 0) {
                " • ${syncSummary.excludedUnconfirmedCount} unconfirmed hidden"
            } else {
                ""
            }
            syncStatusMessage.value = if (countTotal > 0) {
                "Verified $countTotal filed IPOs across ${distinctProviders.size.coerceAtLeast(1)} sources$filteredNote • ${syncSummary.syncedAtTime}"
            } else {
                "Cross-verified ($sourcesJoined)$filteredNote • ${syncSummary.syncedAtTime}"
            }
            lastSuccessfulSyncLabel = syncSummary.syncedAtTime
            lastSyncedLabel.value = syncSummary.syncedAtTime
            lastSyncEpochMs = nowMs
        } else {
            val failureLabel = lastSuccessfulSyncLabel?.let {
                "Last updated $it (couldn't refresh now)"
            } ?: "Couldn't refresh now"
            lastSyncedLabel.value = failureLabel
            if (manualTap) {
                syncStatusMessage.value = failureLabel
            }
        }
    }

    internal fun currentLastSyncedLabelForTest(): String = lastSyncedLabel.value

    internal fun currentIsDataDelayedForTest(): Boolean = isDataDelayed.value

    fun setThemePreference(preference: ThemePreference) {
        viewModelScope.launch {
            preferencesRepository.setThemePreference(preference)
        }
    }

    fun setNotifyNewIpoEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotifyNewIpoEnabled(enabled)
        }
    }

    fun setNotifyOpenIpoEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotifyOpenIpoEnabled(enabled)
        }
    }

    fun setNotifyNewsAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotifyNewsAlertsEnabled(enabled)
        }
    }

    fun toggleNewsAlertCategory(category: NewsCategory) {
        if (category == NewsCategory.ALL) return
        viewModelScope.launch {
            val current = uiState.value.newsAlertCategories.toMutableSet()
            if (category in current) {
                if (current.size > 1) {
                    current.remove(category)
                }
            } else {
                current.add(category)
            }
            preferencesRepository.setNewsAlertCategories(current)
        }
    }

    fun markNewsAsRead() {
        viewModelScope.launch {
            preferencesRepository.markAllNewsRead()
        }
    }

    fun setDay3Reminder(ipoId: String, enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDay3Reminder(ipoId, enabled)
            if (enabled) {
                val ctx = appContext ?: return@launch
                IpoNotificationManager.processSmartIpoAlerts(
                    context = ctx,
                    preferencesRepository = preferencesRepository,
                    ipos = uiState.value.allIpos,
                )
            }
        }
    }

    fun sendSampleAlertNotification() {
        val ctx = appContext ?: return
        val ipos = uiState.value.allIpos
        val candidate = ipos.firstOrNull { it.status == IpoStatus.LIVE }
            ?: ipos.firstOrNull()
            ?: return
        IpoNotificationManager.postSubscriptionOpenNotification(ctx, candidate)
    }

    fun setUsaNewsAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val current = uiState.value.newsAlertCategories.toMutableSet()
            if (enabled) {
                current.add(NewsCategory.USA_IPOS)
                preferencesRepository.setNotifyNewsAlertsEnabled(true)
                preferencesRepository.setNewsAlertCategories(current)
            } else {
                if (current.size > 1) {
                    current.remove(NewsCategory.USA_IPOS)
                    preferencesRepository.setNewsAlertCategories(current)
                } else {
                    preferencesRepository.setNotifyNewsAlertsEnabled(false)
                }
            }
        }
    }

    fun sendSampleNewsNotification() {
        val ctx = appContext ?: return
        val articles = uiState.value.newsArticles
        val enabledCats = uiState.value.newsAlertCategories
        val candidate = articles.firstOrNull { it.category in enabledCats }
            ?: articles.firstOrNull()
            ?: return
        viewModelScope.launch {
            val thumbnailBitmap = IpoNotificationManager.fetchNewsThumbnailBitmap(ctx, candidate.imageUrl)
            IpoNotificationManager.postSampleNewsAlertNotification(
                context = ctx,
                article = candidate,
                thumbnailBitmap = thumbnailBitmap,
            )
        }
    }

    fun sendSampleUsaNewsNotification() {
        val ctx = appContext ?: return
        val articles = uiState.value.newsArticles
        val candidate = articles.firstOrNull { it.category == NewsCategory.USA_IPOS }
            ?: IpoNewsCatalog.getLatestNews().firstOrNull { it.category == NewsCategory.USA_IPOS }
            ?: return
        viewModelScope.launch {
            val thumbnailBitmap = IpoNotificationManager.fetchNewsThumbnailBitmap(ctx, candidate.imageUrl)
            IpoNotificationManager.postSampleNewsAlertNotification(
                context = ctx,
                article = candidate,
                thumbnailBitmap = thumbnailBitmap,
            )
        }
    }

    fun recordAdImpression() {
        viewModelScope.launch {
            preferencesRepository.recordAdImpression()
        }
    }

    suspend fun recordDetailOpenAndGetCount(): Int = preferencesRepository.incrementDetailOpen()

    private data class PrimaryFilters(
        val board: BoardFilter,
        val timeline: BoardTimelineTab,
        val status: StatusFilter,
        val boardSort: BoardSortMode,
        val savedOnly: Boolean,
    )

    private data class FilterParams(
        val board: BoardFilter,
        val timeline: BoardTimelineTab,
        val status: StatusFilter,
        val boardSort: BoardSortMode,
        val savedOnly: Boolean,
        val query: String,
        val searchOpen: Boolean,
    )

    private data class SyncStatus(
        val isRefreshing: Boolean,
        val isRefreshingCatalog: Boolean,
        val lastSyncedLabel: String,
        val liveSourcesLabel: String,
        val syncStatusMessage: String?,
    )

    override fun onCleared() {
        onBoardHidden()
        super.onCleared()
    }

    private data class SyncMeta(
        val isRefreshing: Boolean,
        val isRefreshingCatalog: Boolean,
        val newsArticles: List<IpoNewsArticle>,
        val lastSyncedLabel: String,
        val dataUpdatedAtMs: Long,
        val isDataDelayed: Boolean,
        val liveSourcesLabel: String,
        val syncStatusMessage: String?,
        val subscriptionSourcesStatusLine: String?,
        val liveNewsSourcesLabel: String,
    )

    private data class NewsAndSmartAlertsMeta(
        val notifyNewsAlertsEnabled: Boolean,
        val newsAlertCategories: Set<NewsCategory>,
        val unreadNewsCount: Int,
        val day3ReminderIpoIds: Set<String>,
    )

    private data class UxPrefsMeta(
        val bookmarkedIpoIds: Set<String>,
        val compactCardsEnabled: Boolean,
        val biometricLockEnabled: Boolean,
    )

    private data class CorePrefsMeta(
        val themePreference: ThemePreference,
        val adImpressionCount: Int,
        val notifyNewIpoEnabled: Boolean,
        val notifyOpenIpoEnabled: Boolean,
    )

    private data class UserPrefsMeta(
        val themePreference: ThemePreference,
        val adImpressionCount: Int,
        val notifyNewIpoEnabled: Boolean,
        val notifyOpenIpoEnabled: Boolean,
        val notifyNewsAlertsEnabled: Boolean,
        val newsAlertCategories: Set<NewsCategory>,
        val unreadNewsCount: Int,
        val day3ReminderIpoIds: Set<String>,
        val bookmarkedIpoIds: Set<String>,
        val compactCardsEnabled: Boolean,
        val biometricLockEnabled: Boolean,
    )

    companion object {
        const val MAX_LISTED_TAB_ITEMS = 20
    }

    class Factory(
        private val ipoRepository: IpoRepository,
        private val preferencesRepository: UserPreferencesRepository,
        private val newsRepository: IpoNewsRepository = IpoNewsRepository(),
        private val appContext: Context? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return IpoBoardViewModel(ipoRepository, preferencesRepository, newsRepository, appContext) as T
        }
    }
}
