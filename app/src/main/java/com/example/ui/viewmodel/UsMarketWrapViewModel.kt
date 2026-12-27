package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.MarketQuoteItem
import com.example.data.model.UsMarketIpoItem
import com.example.data.model.UsMarketWrapSnapshot
import com.example.data.repository.MarketWrapRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class UsMoverTab(val label: String) {
    TOP_GAINERS("Top Gainers"),
    TOP_LOSERS("Top Losers"),
    VOLUME_SHOCKERS("Volume Shockers"),
    MOST_ACTIVE("$ Most Active"),
    NEAR_52W_HIGH("Near 52W High"),
}

enum class UsMarketIpoTab(val label: String) {
    PRICED("Recently Priced"),
    UPCOMING("Upcoming"),
    FILED("S-1 Filings"),
}

data class UsMarketWrapUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val snapshot: UsMarketWrapSnapshot? = null,
    val selectedMoverTab: UsMoverTab = UsMoverTab.TOP_GAINERS,
    val selectedIpoTab: UsMarketIpoTab = UsMarketIpoTab.PRICED,
    val activeMovers: List<MarketQuoteItem> = emptyList(),
    val activeIpos: List<UsMarketIpoItem> = emptyList(),
    val usdInrRate: Double = UsMarketWrapViewModel.FALLBACK_USD_INR_RATE,
)

class UsMarketWrapViewModel(
    private val repository: MarketWrapRepository,
    autoLoad: Boolean = true,
) : ViewModel() {

    private var hasUserPickedIpoTab: Boolean = false

    private val _uiState = MutableStateFlow(
        repository.getCachedUsSnapshot()?.let { cached ->
            buildLoadedState(
                snapshot = cached,
                previous = UsMarketWrapUiState(isLoading = false),
            )
        } ?: UsMarketWrapUiState(isLoading = true),
    )
    val uiState: StateFlow<UsMarketWrapUiState> = _uiState.asStateFlow()

    init {
        if (autoLoad) {
            val hasCached = _uiState.value.snapshot != null
            if (!hasCached || !repository.isUsCacheFresh()) {
                load(forceRefresh = false)
            }
        }
    }

    fun ensureLoaded() {
        val current = _uiState.value.snapshot
        if (current == null || !repository.isUsCacheFresh()) {
            if (!_uiState.value.isRefreshing) {
                load(forceRefresh = false)
            }
        }
    }

    fun load(forceRefresh: Boolean = false) {
        val hasData = _uiState.value.snapshot != null
        _uiState.update { state ->
            state.copy(
                isLoading = !hasData,
                isRefreshing = hasData && forceRefresh,
                errorMessage = null,
            )
        }

        viewModelScope.launch {
            val result = repository.fetchUsMarketWrap(forceRefresh = forceRefresh)
            result.fold(
                onSuccess = { snapshot ->
                    _uiState.update { prev -> buildLoadedState(snapshot, prev) }
                },
                onFailure = { error ->
                    _uiState.update { prev ->
                        prev.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = error.message
                                ?.takeIf { it.isNotBlank() }
                                ?: "Unable to fetch USA Market Wrap right now.",
                        )
                    }
                },
            )
        }
    }

    fun refresh() = load(forceRefresh = true)

    fun selectMoverTab(tab: UsMoverTab) {
        _uiState.update { prev ->
            prev.copy(
                selectedMoverTab = tab,
                activeMovers = resolveMovers(prev.snapshot, tab),
            )
        }
    }

    fun selectIpoTab(tab: UsMarketIpoTab) {
        hasUserPickedIpoTab = true
        _uiState.update { prev ->
            prev.copy(
                selectedIpoTab = tab,
                activeIpos = resolveIpos(prev.snapshot, tab),
            )
        }
    }

    private fun buildLoadedState(
        snapshot: UsMarketWrapSnapshot,
        previous: UsMarketWrapUiState,
    ): UsMarketWrapUiState {
        val ipoTab = if (hasUserPickedIpoTab) {
            previous.selectedIpoTab
        } else {
            resolveDefaultIpoTab(snapshot)
        }
        val liveUsdInr = resolveUsdInrRate(snapshot)
        return previous.copy(
            isLoading = false,
            isRefreshing = false,
            errorMessage = null,
            snapshot = snapshot,
            selectedIpoTab = ipoTab,
            activeMovers = resolveMovers(snapshot, previous.selectedMoverTab),
            activeIpos = resolveIpos(snapshot, ipoTab),
            usdInrRate = liveUsdInr,
        )
    }

    class Factory(
        private val repository: MarketWrapRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(UsMarketWrapViewModel::class.java)) {
                return UsMarketWrapViewModel(repository = repository) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }

    companion object {
        const val FALLBACK_USD_INR_RATE = 92.5

        fun resolveDefaultIpoTab(snapshot: UsMarketWrapSnapshot): UsMarketIpoTab = when {
            snapshot.usIpos.upcoming.isNotEmpty() -> UsMarketIpoTab.UPCOMING
            snapshot.usIpos.priced.isNotEmpty() -> UsMarketIpoTab.PRICED
            snapshot.usIpos.filed.isNotEmpty() -> UsMarketIpoTab.FILED
            else -> UsMarketIpoTab.PRICED
        }

        fun resolveUsdInrRate(snapshot: UsMarketWrapSnapshot): Double {
            if (snapshot.usdInrRate > 0.0) return snapshot.usdInrRate
            val macroRate = snapshot.macros.firstOrNull { item ->
                val lower = item.name.lowercase()
                (lower.contains("usd") && lower.contains("inr")) || item.symbol.equals("INR=X", ignoreCase = true)
            }?.close
            return macroRate?.takeIf { it > 0.0 } ?: FALLBACK_USD_INR_RATE
        }

        fun resolveMovers(
            snapshot: UsMarketWrapSnapshot?,
            tab: UsMoverTab,
        ): List<MarketQuoteItem> {
            if (snapshot == null) return emptyList()
            return when (tab) {
                UsMoverTab.TOP_GAINERS -> snapshot.topGainers
                UsMoverTab.TOP_LOSERS -> snapshot.topLosers
                UsMoverTab.VOLUME_SHOCKERS -> snapshot.volShockers.ifEmpty {
                    snapshot.stocks.sortedByDescending { it.volShockRatio }
                }
                UsMoverTab.MOST_ACTIVE -> snapshot.mostActive
                UsMoverTab.NEAR_52W_HIGH -> snapshot.near52WHigh
            }
        }

        fun resolveIpos(
            snapshot: UsMarketWrapSnapshot?,
            tab: UsMarketIpoTab,
        ): List<UsMarketIpoItem> {
            if (snapshot == null) return emptyList()
            return when (tab) {
                UsMarketIpoTab.PRICED -> snapshot.usIpos.priced
                UsMarketIpoTab.UPCOMING -> snapshot.usIpos.upcoming
                UsMarketIpoTab.FILED -> snapshot.usIpos.filed
            }
        }
    }
}
