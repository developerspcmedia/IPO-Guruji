package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.StockDayKey
import com.example.data.model.StockEventDateUtils
import com.example.data.model.StockEventItem
import com.example.data.model.StockEventType
import com.example.data.model.StockEventsResponse
import com.example.data.repository.StockEventsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StockEventDateGroup(
    val dateKey: StockDayKey,
    val isoDate: String,
    val dayHeader: String,
    val relativeBadge: String?,
    val events: List<StockEventItem>,
)

data class StockEventsUiState(
    val response: StockEventsResponse? = null,
    val allEvents: List<StockEventItem> = emptyList(),
    val todayIst: StockDayKey = StockEventDateUtils.todayIst(),
    val windowStart: StockDayKey = StockEventDateUtils.todayIst(),
    val windowEnd: StockDayKey = StockEventDateUtils.todayIst().plusDays(StockEventsViewModel.WINDOW_DAYS),
    val showAllUpcoming: Boolean = false,
    val searchQuery: String = "",
    val selectedTypes: Set<StockEventType> = emptySet(),
    val typeCounts: Map<StockEventType, Int> = emptyMap(),
    val groupedEvents: List<StockEventDateGroup> = emptyList(),
    val syncedAtLabel: String = "",
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
) {
    val dateRangeLabel: String
        get() = StockEventDateUtils.formatRangeLabel(windowStart, windowEnd)

    val hasActiveFilters: Boolean
        get() = selectedTypes.isNotEmpty() || searchQuery.isNotBlank()

    val totalMatchingEvents: Int
        get() = groupedEvents.sumOf { it.events.size }
}

class StockEventsViewModel(
    private val repository: StockEventsRepository,
    private val clockMs: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val initialToday = StockEventDateUtils.todayIst(clockMs())
    private val initialCached = repository.getCachedResponse()

    private val _uiState = MutableStateFlow(
        buildUiState(
            response = initialCached,
            todayIst = initialToday,
            windowStart = initialToday,
            showAllUpcoming = false,
            searchQuery = "",
            selectedTypes = emptySet(),
            isLoading = initialCached == null,
            isRefreshing = false,
            errorMessage = null,
        ),
    )
    val uiState: StateFlow<StockEventsUiState> = _uiState.asStateFlow()

    init {
        if (!repository.isCacheFresh(clockMs())) {
            load(forceRefresh = false)
        }
    }

    fun refresh() {
        load(forceRefresh = true)
    }

    fun stepWindow(deltaDays: Int) {
        _uiState.update { state ->
            buildUiState(
                response = state.response,
                todayIst = state.todayIst,
                windowStart = state.windowStart.plusDays(deltaDays),
                showAllUpcoming = false,
                searchQuery = state.searchQuery,
                selectedTypes = state.selectedTypes,
                isLoading = state.isLoading,
                isRefreshing = state.isRefreshing,
                errorMessage = state.errorMessage,
            )
        }
    }

    fun toggleAllUpcoming() {
        _uiState.update { state ->
            buildUiState(
                response = state.response,
                todayIst = state.todayIst,
                windowStart = state.windowStart,
                showAllUpcoming = !state.showAllUpcoming,
                searchQuery = state.searchQuery,
                selectedTypes = state.selectedTypes,
                isLoading = state.isLoading,
                isRefreshing = state.isRefreshing,
                errorMessage = state.errorMessage,
            )
        }
    }

    fun showAllUpcoming() {
        _uiState.update { state ->
            buildUiState(
                response = state.response,
                todayIst = state.todayIst,
                windowStart = state.windowStart,
                showAllUpcoming = true,
                searchQuery = state.searchQuery,
                selectedTypes = state.selectedTypes,
                isLoading = state.isLoading,
                isRefreshing = state.isRefreshing,
                errorMessage = state.errorMessage,
            )
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { state ->
            buildUiState(
                response = state.response,
                todayIst = state.todayIst,
                windowStart = state.windowStart,
                showAllUpcoming = state.showAllUpcoming,
                searchQuery = query,
                selectedTypes = state.selectedTypes,
                isLoading = state.isLoading,
                isRefreshing = state.isRefreshing,
                errorMessage = state.errorMessage,
            )
        }
    }

    fun toggleType(type: StockEventType) {
        _uiState.update { state ->
            val updated = if (type in state.selectedTypes) {
                state.selectedTypes - type
            } else {
                state.selectedTypes + type
            }
            buildUiState(
                response = state.response,
                todayIst = state.todayIst,
                windowStart = state.windowStart,
                showAllUpcoming = state.showAllUpcoming,
                searchQuery = state.searchQuery,
                selectedTypes = updated,
                isLoading = state.isLoading,
                isRefreshing = state.isRefreshing,
                errorMessage = state.errorMessage,
            )
        }
    }

    fun selectAllTypes() {
        _uiState.update { state ->
            buildUiState(
                response = state.response,
                todayIst = state.todayIst,
                windowStart = state.windowStart,
                showAllUpcoming = state.showAllUpcoming,
                searchQuery = state.searchQuery,
                selectedTypes = emptySet(),
                isLoading = state.isLoading,
                isRefreshing = state.isRefreshing,
                errorMessage = state.errorMessage,
            )
        }
    }

    fun resetFilters() {
        _uiState.update { state ->
            buildUiState(
                response = state.response,
                todayIst = state.todayIst,
                windowStart = state.windowStart,
                showAllUpcoming = state.showAllUpcoming,
                searchQuery = "",
                selectedTypes = emptySet(),
                isLoading = state.isLoading,
                isRefreshing = state.isRefreshing,
                errorMessage = state.errorMessage,
            )
        }
    }

    private fun load(forceRefresh: Boolean) {
        val currentHasData = _uiState.value.response != null
        _uiState.update {
            it.copy(
                isLoading = !currentHasData,
                isRefreshing = currentHasData || forceRefresh,
                errorMessage = null,
            )
        }

        viewModelScope.launch {
            val result = repository.fetchStockEvents(forceRefresh = forceRefresh)
            val today = StockEventDateUtils.todayIst(clockMs())
            result.onSuccess { fresh ->
                _uiState.update { state ->
                    buildUiState(
                        response = fresh,
                        todayIst = today,
                        windowStart = state.windowStart,
                        showAllUpcoming = state.showAllUpcoming,
                        searchQuery = state.searchQuery,
                        selectedTypes = state.selectedTypes,
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = null,
                    )
                }
            }.onFailure { err ->
                _uiState.update { state ->
                    state.copy(
                        todayIst = today,
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = err.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: "Unable to reach server. Check your internet connection.",
                    )
                }
            }
        }
    }

    class Factory(
        private val repository: StockEventsRepository,
        private val clockMs: () -> Long = System::currentTimeMillis,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StockEventsViewModel(
                repository = repository,
                clockMs = clockMs,
            ) as T
        }
    }

    companion object {
        const val WINDOW_DAYS = 15

        fun buildUiState(
            response: StockEventsResponse?,
            todayIst: StockDayKey,
            windowStart: StockDayKey,
            showAllUpcoming: Boolean,
            searchQuery: String,
            selectedTypes: Set<StockEventType>,
            isLoading: Boolean = false,
            isRefreshing: Boolean = false,
            errorMessage: String? = null,
        ): StockEventsUiState {
            val windowEnd = windowStart.plusDays(WINDOW_DAYS)
            val allEvents = response?.events.orEmpty()
            val query = searchQuery.trim()

            // Filter by date range (or all upcoming from today IST onwards)
            val inWindow = allEvents.filter { event ->
                val dayKey = StockDayKey.parse(event.date) ?: return@filter false
                if (showAllUpcoming) {
                    dayKey >= todayIst
                } else {
                    dayKey >= windowStart && dayKey <= windowEnd
                }
            }

            // Filter by search query across company, ticker, detail, badge
            val matchingSearch = if (query.isEmpty()) {
                inWindow
            } else {
                inWindow.filter { event ->
                    event.company.contains(query, ignoreCase = true) ||
                        event.ticker.contains(query, ignoreCase = true) ||
                        event.detail.contains(query, ignoreCase = true) ||
                        event.badge.contains(query, ignoreCase = true)
                }
            }

            // Compute live dynamic counts for the active date window & search query
            val counts = StockEventType.entries.associateWith { type ->
                matchingSearch.count { it.eventType == type }
            }

            // Apply selected type filter chips (empty = All)
            val finalEvents = if (selectedTypes.isEmpty()) {
                matchingSearch
            } else {
                matchingSearch.filter { it.eventType in selectedTypes }
            }

            val grouped = finalEvents
                .mapNotNull { event ->
                    val key = StockDayKey.parse(event.date) ?: return@mapNotNull null
                    key to event
                }
                .groupBy({ it.first }, { it.second })
                .entries
                .sortedBy { it.key }
                .map { (key, events) ->
                    StockEventDateGroup(
                        dateKey = key,
                        isoDate = key.toIsoString(),
                        dayHeader = key.formatDayHeader(),
                        relativeBadge = StockEventDateUtils.relativeDayBadge(key, todayIst),
                        events = events.sortedBy { it.company.lowercase() },
                    )
                }

            return StockEventsUiState(
                response = response,
                allEvents = allEvents,
                todayIst = todayIst,
                windowStart = windowStart,
                windowEnd = windowEnd,
                showAllUpcoming = showAllUpcoming,
                searchQuery = searchQuery,
                selectedTypes = selectedTypes,
                typeCounts = counts,
                groupedEvents = grouped,
                syncedAtLabel = StockEventDateUtils.formatUpdatedIst(response?.syncedAt.orEmpty()),
                isLoading = isLoading,
                isRefreshing = isRefreshing,
                errorMessage = errorMessage,
            )
        }
    }
}
