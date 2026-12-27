package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.MarketQuoteItem
import com.example.data.model.UsIpoEntity
import com.example.data.model.UsIpoStatus
import com.example.data.repository.MarketWrapRepository
import com.example.data.repository.UsIpoRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UsIpoUiState(
    val allUsIpos: List<UsIpoEntity> = emptyList(),
    val filteredUsIpos: List<UsIpoEntity> = emptyList(),
    val selectedStatus: UsIpoStatus = UsIpoStatus.UPCOMING,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val isRefreshing: Boolean = false,
    val hasLoadedOnce: Boolean = false,
    val lastSyncedLabel: String = "",
    val activeSourcesLabel: String = "Nasdaq • SEC EDGAR",
    val errorMessage: String? = null,
    val feedWarningMessage: String? = null,
    val upcomingCount: Int = 0,
    val pricedCount: Int = 0,
    val filedCount: Int = 0,
    val usMarketPulse: List<MarketQuoteItem> = emptyList(),
    val usdInrRate: Double = UsIpoViewModel.FALLBACK_USD_INR_RATE,
    val isUsdInrLive: Boolean = false,
) {
    val isCrossTabSearchActive: Boolean
        get() = searchQuery.trim().isNotBlank()
}

private data class UsIpoFilterInputs(
    val selectedStatus: UsIpoStatus = UsIpoStatus.UPCOMING,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
)

private data class UsIpoSyncStatus(
    val isRefreshing: Boolean = false,
    val hasLoadedOnce: Boolean = false,
    val lastSyncedLabel: String = "",
    val activeSourcesLabel: String = "Nasdaq • SEC EDGAR",
    val errorMessage: String? = null,
    val usMarketPulse: List<MarketQuoteItem> = emptyList(),
    val usdInrRate: Double = UsIpoViewModel.FALLBACK_USD_INR_RATE,
    val isUsdInrLive: Boolean = false,
)

class UsIpoViewModel(
    private val repository: UsIpoRepository,
    private val marketWrapRepository: MarketWrapRepository? = null,
) : ViewModel() {

    private val filterInputs = MutableStateFlow(UsIpoFilterInputs())
    private val initialPulse = marketWrapRepository?.getCachedSnapshot()?.let { extractUsPulseData(it.macros) }
    private val syncStatus = MutableStateFlow(
        UsIpoSyncStatus(
            usMarketPulse = initialPulse?.first.orEmpty(),
            usdInrRate = initialPulse?.second ?: FALLBACK_USD_INR_RATE,
            isUsdInrLive = initialPulse?.second != null,
        ),
    )
    private val _secLookupInProgressIds = MutableStateFlow<Set<String>>(emptySet())
    val secLookupInProgressIds: StateFlow<Set<String>> = _secLookupInProgressIds.asStateFlow()

    private var lastRefreshEpochMs: Long = 0L
    private var hasUserManuallySelectedTab: Boolean = false

    val uiState: StateFlow<UsIpoUiState> = combine(
        repository.observeAllUsIpos(),
        filterInputs,
        syncStatus,
    ) { allItems, filters, sync ->
        val upcomingCount = allItems.count { it.status == UsIpoStatus.UPCOMING }
        val pricedCount = allItems.count { it.status == UsIpoStatus.PRICED }
        val filedCount = allItems.count { it.status == UsIpoStatus.FILED }

        // Smart default tab fallback: avoid landing on an empty Upcoming (0) view when Priced/Filed exist.
        val resolvedStatus = resolveSmartDefaultStatus(
            current = filters.selectedStatus,
            hasUserManuallySelected = hasUserManuallySelectedTab,
            hasLoadedOnce = sync.hasLoadedOnce || allItems.isNotEmpty(),
            upcomingCount = upcomingCount,
            pricedCount = pricedCount,
            filedCount = filedCount,
        )

        val query = filters.searchQuery.trim()
        val sorted = if (query.isBlank()) {
            val statusMatched = allItems.filter { it.status == resolvedStatus }
            when (resolvedStatus) {
                UsIpoStatus.UPCOMING -> statusMatched.sortedWith(
                    compareBy<UsIpoEntity> { if (it.eventDateEpochMs > 0L) 0 else 1 }
                        .thenBy { it.eventDateEpochMs }
                        .thenByDescending { it.dealSizeNumericUsd }
                        .thenBy { it.companyName },
                )
                UsIpoStatus.PRICED, UsIpoStatus.FILED -> statusMatched.sortedWith(
                    compareByDescending<UsIpoEntity> { it.eventDateEpochMs }
                        .thenByDescending { it.dealSizeNumericUsd }
                        .thenBy { it.companyName },
                )
            }
        } else {
            val crossTabMatched = allItems.filter { item ->
                item.companyName.contains(query, ignoreCase = true) ||
                    item.symbol.contains(query, ignoreCase = true) ||
                    item.exchange.contains(query, ignoreCase = true) ||
                    item.secFormType.contains(query, ignoreCase = true) ||
                    item.status.label.contains(query, ignoreCase = true) ||
                    item.status.badgeLabel.contains(query, ignoreCase = true)
            }
            crossTabMatched.sortedWith(
                compareBy<UsIpoEntity> { statusSortOrder(it.status) }
                    .thenByDescending { it.dealSizeNumericUsd }
                    .thenByDescending { it.eventDateEpochMs }
                    .thenBy { it.companyName },
            )
        }

        // Keep Nasdaq/SEC errors non-fatal when cached IPOs or US Market Pulse indices are available.
        val hasUsefulFallbackData = allItems.isNotEmpty() || sync.usMarketPulse.isNotEmpty()
        val blockingError = if (!hasUsefulFallbackData) sync.errorMessage else null
        val subtleWarning = if (hasUsefulFallbackData) sync.errorMessage else null

        UsIpoUiState(
            allUsIpos = allItems,
            filteredUsIpos = sorted,
            selectedStatus = resolvedStatus,
            searchQuery = filters.searchQuery,
            isSearchActive = filters.isSearchActive,
            isRefreshing = sync.isRefreshing,
            hasLoadedOnce = sync.hasLoadedOnce || allItems.isNotEmpty(),
            lastSyncedLabel = sync.lastSyncedLabel,
            activeSourcesLabel = sync.activeSourcesLabel,
            errorMessage = blockingError,
            feedWarningMessage = subtleWarning,
            upcomingCount = upcomingCount,
            pricedCount = pricedCount,
            filedCount = filedCount,
            usMarketPulse = sync.usMarketPulse,
            usdInrRate = sync.usdInrRate,
            isUsdInrLive = sync.isUsdInrLive,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UsIpoUiState(
            usMarketPulse = initialPulse?.first.orEmpty(),
            usdInrRate = initialPulse?.second ?: FALLBACK_USD_INR_RATE,
            isUsdInrLive = initialPulse?.second != null,
        ),
    )

    private fun statusSortOrder(status: UsIpoStatus): Int = when (status) {
        UsIpoStatus.UPCOMING -> 0
        UsIpoStatus.PRICED -> 1
        UsIpoStatus.FILED -> 2
    }

    fun ensureLoaded() {
        val now = System.currentTimeMillis()
        val isStale = lastRefreshEpochMs == 0L || (now - lastRefreshEpochMs) > STALE_WINDOW_MS
        if (isStale && !syncStatus.value.isRefreshing) {
            refresh(force = false)
        }
    }

    fun refresh(force: Boolean = true) {
        if (syncStatus.value.isRefreshing) return
        viewModelScope.launch {
            syncStatus.update { it.copy(isRefreshing = true, errorMessage = null) }

            val ipoDeferred = async { repository.refreshUsIpos() }
            val wrapDeferred = marketWrapRepository?.let { repo ->
                async { repo.fetchMarketWrap(forceRefresh = force) }
            }

            val wrapResult = wrapDeferred?.await()
            val pulsePair = wrapResult?.getOrNull()?.let { extractUsPulseData(it.macros) }

            val result = ipoDeferred.await()
            lastRefreshEpochMs = System.currentTimeMillis()
            val sourceSummary = result.activeSources
                .takeIf { it.isNotEmpty() }
                ?.joinToString(" • ")
                ?: "Nasdaq • SEC EDGAR"

            syncStatus.update { prev ->
                prev.copy(
                    isRefreshing = false,
                    hasLoadedOnce = true,
                    lastSyncedLabel = result.syncedAtLabel,
                    activeSourcesLabel = sourceSummary,
                    errorMessage = if (!result.isSuccess) result.errorMessage else null,
                    usMarketPulse = pulsePair?.first?.takeIf { it.isNotEmpty() } ?: prev.usMarketPulse,
                    usdInrRate = pulsePair?.second ?: prev.usdInrRate,
                    isUsdInrLive = if (pulsePair?.second != null) true else prev.isUsdInrLive,
                )
            }
        }
    }

    fun selectStatus(status: UsIpoStatus) {
        hasUserManuallySelectedTab = true
        filterInputs.update {
            it.copy(
                selectedStatus = status,
                searchQuery = "",
                isSearchActive = false,
            )
        }
    }

    fun setSearchQuery(query: String) {
        filterInputs.update { it.copy(searchQuery = query) }
    }

    fun setSearchActive(active: Boolean) {
        filterInputs.update {
            it.copy(
                isSearchActive = active,
                searchQuery = if (active) it.searchQuery else "",
            )
        }
    }

    fun observeDetail(dealId: String): Flow<UsIpoEntity?> = repository.observeUsIpoById(dealId)

    fun ensureSecFilingResolved(dealId: String) {
        if (dealId in _secLookupInProgressIds.value) return
        viewModelScope.launch {
            _secLookupInProgressIds.update { it + dealId }
            try {
                repository.resolveDirectSecFilingIfNeeded(dealId)
            } finally {
                _secLookupInProgressIds.update { it - dealId }
            }
        }
    }

    class Factory(
        private val repository: UsIpoRepository,
        private val marketWrapRepository: MarketWrapRepository? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return UsIpoViewModel(
                repository = repository,
                marketWrapRepository = marketWrapRepository,
            ) as T
        }
    }

    companion object {
        const val FALLBACK_USD_INR_RATE = 92.5
        private const val STALE_WINDOW_MS = 15L * 60L * 1000L

        private val PREFERRED_PULSE_ORDER = listOf(
            "nasdaq",
            "s&p 500",
            "dow jones",
            "gold futures",
            "usd / inr",
            "brent crude",
        )

        /**
         * Returns ordered US Market Pulse macro items (Nasdaq, S&P 500, Dow Jones, Gold, USD/INR, Brent)
         * and the live USD/INR rate (or null if absent/invalid).
         */
        fun extractUsPulseData(macros: List<MarketQuoteItem>): Pair<List<MarketQuoteItem>, Double?> {
            if (macros.isEmpty()) return emptyList<MarketQuoteItem>() to null

            val pulseItems = PREFERRED_PULSE_ORDER.mapNotNull { key ->
                macros.firstOrNull { item ->
                    val nameLower = item.name.lowercase()
                    val symLower = item.symbol.lowercase()
                    when (key) {
                        "usd / inr" -> nameLower.contains("usd") && nameLower.contains("inr") || symLower.contains("inr=x")
                        "gold futures" -> nameLower.contains("gold")
                        "brent crude" -> nameLower.contains("brent") || nameLower.contains("crude")
                        else -> nameLower.contains(key)
                    }
                }
            }.distinctBy { it.stableKey }

            val usdInr = macros.firstOrNull { item ->
                val nameLower = item.name.lowercase()
                (nameLower.contains("usd") && nameLower.contains("inr")) || item.symbol.equals("INR=X", ignoreCase = true)
            }?.close?.takeIf { it > 0.0 }

            return pulseItems to usdInr
        }

        fun resolveSmartDefaultStatus(
            current: UsIpoStatus,
            hasUserManuallySelected: Boolean,
            hasLoadedOnce: Boolean,
            upcomingCount: Int,
            pricedCount: Int,
            filedCount: Int,
        ): UsIpoStatus {
            if (hasUserManuallySelected || !hasLoadedOnce) return current
            if (current == UsIpoStatus.UPCOMING && upcomingCount == 0) {
                return when {
                    pricedCount > 0 -> UsIpoStatus.PRICED
                    filedCount > 0 -> UsIpoStatus.FILED
                    else -> current
                }
            }
            return current
        }
    }
}
