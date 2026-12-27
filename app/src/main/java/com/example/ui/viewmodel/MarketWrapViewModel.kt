package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.MarketQuoteItem
import com.example.data.model.MarketWrapSnapshot
import com.example.data.repository.MarketWrapRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class MarketMoverTab(val label: String) {
    TOP_GAINERS("Top Gainers"),
    TOP_LOSERS("Top Losers"),
    VOLUME_SHOCKERS("Volume Shockers"),
    TOP_BY_VOLUME("Top by Volume"),
    NEAR_52W_HIGH("Near 52W High"),
    NEAR_52W_LOW("Near 52W Low"),
}

enum class MarketUniverseFilter(val label: String) {
    ALL_NSE("All NSE"),
    NIFTY_50("NIFTY 50"),
    NEXT_50("Next 50"),
}

data class MarketWrapUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val snapshot: MarketWrapSnapshot? = null,
    val selectedMoverTab: MarketMoverTab = MarketMoverTab.TOP_GAINERS,
    val selectedUniverse: MarketUniverseFilter = MarketUniverseFilter.ALL_NSE,
    val selectedSector: String? = null,
    val searchQuery: String = "",
    val availableSectors: List<String> = emptyList(),
    val filteredStocks: List<MarketQuoteItem> = emptyList(),
)

class MarketWrapViewModel(
    private val repository: MarketWrapRepository,
    autoLoad: Boolean = true,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        repository.getCachedSnapshot()?.let { cached ->
            buildLoadedState(
                snapshot = cached,
                previous = MarketWrapUiState(isLoading = false),
            )
        } ?: MarketWrapUiState(isLoading = true),
    )
    val uiState: StateFlow<MarketWrapUiState> = _uiState.asStateFlow()

    init {
        if (autoLoad) {
            val hasCached = _uiState.value.snapshot != null
            if (!hasCached || !repository.isIndiaCacheFresh()) {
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
            val result = repository.fetchMarketWrap(forceRefresh = forceRefresh)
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
                                ?: "Unable to fetch Market Wrap right now. Please try again.",
                        )
                    }
                },
            )
        }
    }

    fun refresh() = load(forceRefresh = true)

    fun selectMoverTab(tab: MarketMoverTab) {
        _uiState.update { prev ->
            val updated = prev.copy(selectedMoverTab = tab)
            updated.copy(filteredStocks = computeFilteredStocks(updated))
        }
    }

    fun selectUniverse(universe: MarketUniverseFilter) {
        _uiState.update { prev ->
            val updated = prev.copy(selectedUniverse = universe)
            updated.copy(filteredStocks = computeFilteredStocks(updated))
        }
    }

    fun selectSector(sector: String?) {
        _uiState.update { prev ->
            val next = if (prev.selectedSector == sector) null else sector
            val updated = prev.copy(selectedSector = next)
            updated.copy(filteredStocks = computeFilteredStocks(updated))
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { prev ->
            val updated = prev.copy(searchQuery = query)
            updated.copy(filteredStocks = computeFilteredStocks(updated))
        }
    }

    private fun buildLoadedState(
        snapshot: MarketWrapSnapshot,
        previous: MarketWrapUiState,
    ): MarketWrapUiState {
        val sectors = snapshot.stocks
            .map { it.sector.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()

        val validSector = previous.selectedSector?.takeIf { it in sectors }
        val base = previous.copy(
            isLoading = false,
            isRefreshing = false,
            errorMessage = null,
            snapshot = snapshot,
            selectedSector = validSector,
            availableSectors = sectors,
        )
        return base.copy(filteredStocks = computeFilteredStocks(base))
    }

    class Factory(
        private val repository: MarketWrapRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(MarketWrapViewModel::class.java)) {
                return MarketWrapViewModel(repository = repository) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }

    companion object {
        /**
         * Applies tab sorting, universe filter, sector filter, and search query over
         * the snapshot's stock lists (falling back to full `stocks` when precomputed lists are empty).
         */
        fun computeFilteredStocks(state: MarketWrapUiState): List<MarketQuoteItem> {
            val snapshot = state.snapshot ?: return emptyList()
            val allStocks = snapshot.stocks
            val hasExtraFilter = state.selectedUniverse != MarketUniverseFilter.ALL_NSE ||
                !state.selectedSector.isNullOrBlank() ||
                state.searchQuery.isNotBlank()

            val baseList = when (state.selectedMoverTab) {
                MarketMoverTab.TOP_GAINERS -> {
                    if (!hasExtraFilter && snapshot.topGainers.isNotEmpty()) {
                        snapshot.topGainers
                    } else {
                        allStocks.sortedByDescending { it.dayChangePct }
                    }
                }
                MarketMoverTab.TOP_LOSERS -> {
                    if (!hasExtraFilter && snapshot.topLosers.isNotEmpty()) {
                        snapshot.topLosers
                    } else {
                        allStocks.sortedBy { it.dayChangePct }
                    }
                }
                MarketMoverTab.VOLUME_SHOCKERS -> {
                    allStocks
                        .ifEmpty { snapshot.mostActive }
                        .sortedByDescending { it.volShockRatio }
                }
                MarketMoverTab.TOP_BY_VOLUME -> {
                    allStocks
                        .ifEmpty { snapshot.mostActive }
                        .sortedByDescending { it.volume }
                }
                MarketMoverTab.NEAR_52W_HIGH -> {
                    if (!hasExtraFilter && snapshot.near52WHigh.isNotEmpty()) {
                        snapshot.near52WHigh
                    } else {
                        allStocks
                            .filter { it.w52High > 0.0 || it.dist52WHighPct != 0.0 }
                            .ifEmpty { allStocks }
                            .sortedBy { abs(it.dist52WHighPct) }
                    }
                }
                MarketMoverTab.NEAR_52W_LOW -> {
                    allStocks
                        .filter { it.w52Low > 0.0 || it.dist52WLowPct != 0.0 }
                        .ifEmpty { allStocks }
                        .sortedBy { abs(it.dist52WLowPct) }
                }
            }

            val query = state.searchQuery.trim().lowercase()
            return baseList.filter { item ->
                val matchesUniverse = when (state.selectedUniverse) {
                    MarketUniverseFilter.ALL_NSE -> true
                    MarketUniverseFilter.NIFTY_50 -> item.indexGroup.equals("NIFTY 50", ignoreCase = true)
                    MarketUniverseFilter.NEXT_50 -> {
                        val grp = item.indexGroup.replace(" ", "")
                        grp.equals("NEXT50", ignoreCase = true) || grp.equals("NIFTYNEXT50", ignoreCase = true)
                    }
                }
                val matchesSector = state.selectedSector.isNullOrBlank() ||
                    item.sector.equals(state.selectedSector, ignoreCase = true)
                val matchesQuery = query.isEmpty() ||
                    item.name.lowercase().contains(query) ||
                    item.ticker.lowercase().contains(query) ||
                    item.symbol.lowercase().contains(query) ||
                    item.sector.lowercase().contains(query)
                matchesUniverse && matchesSector && matchesQuery
            }
        }
    }
}
