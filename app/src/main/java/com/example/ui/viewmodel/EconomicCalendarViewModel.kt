package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.EconomicCalendarResponse
import com.example.data.model.EconomicEventItem
import com.example.data.model.EconomicImpact
import com.example.data.model.StockDayKey
import com.example.data.model.StockEventDateUtils
import com.example.data.repository.EconomicCalendarRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class EconomicCalendarFilter(val label: String, val testTagSuffix: String) {
    ALL("All", "all"),
    HIGH_IMPACT("High Impact", "high"),
    INDIA("India", "india"),
    USA("USA", "usa"),
}

data class EconomicDateGroup(
    val dateKey: StockDayKey,
    val isoDate: String,
    val dayHeader: String,
    val relativeBadge: String?,
    val events: List<EconomicEventItem>,
)

data class EconomicCalendarUiState(
    val response: EconomicCalendarResponse? = null,
    val todayIst: StockDayKey = StockEventDateUtils.todayIst(),
    val searchQuery: String = "",
    val selectedFilter: EconomicCalendarFilter = EconomicCalendarFilter.ALL,
    val todayAndUpcomingOnly: Boolean = true,
    val filterCounts: Map<EconomicCalendarFilter, Int> = emptyMap(),
    val groupedEvents: List<EconomicDateGroup> = emptyList(),
    val syncedAtLabel: String = "",
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
) {
    val todayIstYmd: String
        get() = todayIst.toIsoString()

    val hasActiveFilters: Boolean
        get() = selectedFilter != EconomicCalendarFilter.ALL || searchQuery.isNotBlank()

    val totalMatchingEvents: Int
        get() = groupedEvents.sumOf { it.events.size }
}

class EconomicCalendarViewModel(
    private val repository: EconomicCalendarRepository,
    private val clockMs: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val initialToday = StockEventDateUtils.todayIst(clockMs())
    private val initialCached = repository.getCachedResponse()

    private val _uiState = MutableStateFlow(
        buildUiState(
            response = initialCached,
            todayIst = initialToday,
            searchQuery = "",
            selectedFilter = EconomicCalendarFilter.ALL,
            todayAndUpcomingOnly = true,
            isLoading = initialCached == null,
            isRefreshing = false,
            errorMessage = null,
        ),
    )
    val uiState: StateFlow<EconomicCalendarUiState> = _uiState.asStateFlow()

    init {
        if (!repository.isCacheFresh(clockMs())) {
            load(forceRefresh = false)
        }
    }

    fun refresh() {
        load(forceRefresh = true)
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { state ->
            buildUiState(
                response = state.response,
                todayIst = state.todayIst,
                searchQuery = query,
                selectedFilter = state.selectedFilter,
                todayAndUpcomingOnly = state.todayAndUpcomingOnly,
                isLoading = state.isLoading,
                isRefreshing = state.isRefreshing,
                errorMessage = state.errorMessage,
            )
        }
    }

    fun selectFilter(filter: EconomicCalendarFilter) {
        _uiState.update { state ->
            buildUiState(
                response = state.response,
                todayIst = state.todayIst,
                searchQuery = state.searchQuery,
                selectedFilter = filter,
                todayAndUpcomingOnly = state.todayAndUpcomingOnly,
                isLoading = state.isLoading,
                isRefreshing = state.isRefreshing,
                errorMessage = state.errorMessage,
            )
        }
    }

    fun toggleDateMode() {
        _uiState.update { state ->
            buildUiState(
                response = state.response,
                todayIst = state.todayIst,
                searchQuery = state.searchQuery,
                selectedFilter = state.selectedFilter,
                todayAndUpcomingOnly = !state.todayAndUpcomingOnly,
                isLoading = state.isLoading,
                isRefreshing = state.isRefreshing,
                errorMessage = state.errorMessage,
            )
        }
    }

    fun showAllDates() {
        _uiState.update { state ->
            buildUiState(
                response = state.response,
                todayIst = state.todayIst,
                searchQuery = state.searchQuery,
                selectedFilter = state.selectedFilter,
                todayAndUpcomingOnly = false,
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
                searchQuery = "",
                selectedFilter = EconomicCalendarFilter.ALL,
                todayAndUpcomingOnly = state.todayAndUpcomingOnly,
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
            val result = repository.fetchEconomicCalendar(forceRefresh = forceRefresh)
            val today = StockEventDateUtils.todayIst(clockMs())
            result.onSuccess { fresh ->
                _uiState.update { state ->
                    buildUiState(
                        response = fresh,
                        todayIst = today,
                        searchQuery = state.searchQuery,
                        selectedFilter = state.selectedFilter,
                        todayAndUpcomingOnly = state.todayAndUpcomingOnly,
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
        private val repository: EconomicCalendarRepository,
        private val clockMs: () -> Long = System::currentTimeMillis,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return EconomicCalendarViewModel(
                repository = repository,
                clockMs = clockMs,
            ) as T
        }
    }

    companion object {
        fun buildUiState(
            response: EconomicCalendarResponse?,
            todayIst: StockDayKey,
            searchQuery: String,
            selectedFilter: EconomicCalendarFilter,
            todayAndUpcomingOnly: Boolean,
            isLoading: Boolean = false,
            isRefreshing: Boolean = false,
            errorMessage: String? = null,
        ): EconomicCalendarUiState {
            val allEvents = response?.events.orEmpty()
            val query = searchQuery.trim()

            val inDateScope = allEvents.filter { event ->
                val dayKey = StockDayKey.parse(event.date) ?: return@filter false
                if (todayAndUpcomingOnly) {
                    dayKey >= todayIst
                } else {
                    true
                }
            }

            val matchingSearch = if (query.isEmpty()) {
                inDateScope
            } else {
                inDateScope.filter { event ->
                    event.title.contains(query, ignoreCase = true) ||
                        event.displayCountryName.contains(query, ignoreCase = true) ||
                        event.country.contains(query, ignoreCase = true) ||
                        event.currency.contains(query, ignoreCase = true) ||
                        event.note.contains(query, ignoreCase = true) ||
                        event.impacted.any { it.contains(query, ignoreCase = true) }
                }
            }

            val counts = mapOf(
                EconomicCalendarFilter.ALL to matchingSearch.size,
                EconomicCalendarFilter.HIGH_IMPACT to matchingSearch.count { it.impactLevel == EconomicImpact.HIGH },
                EconomicCalendarFilter.INDIA to matchingSearch.count { it.isIndia },
                EconomicCalendarFilter.USA to matchingSearch.count { it.isUsa },
            )

            val filtered = when (selectedFilter) {
                EconomicCalendarFilter.ALL -> matchingSearch
                EconomicCalendarFilter.HIGH_IMPACT -> matchingSearch.filter { it.impactLevel == EconomicImpact.HIGH }
                EconomicCalendarFilter.INDIA -> matchingSearch.filter { it.isIndia }
                EconomicCalendarFilter.USA -> matchingSearch.filter { it.isUsa }
            }

            val grouped = filtered
                .mapNotNull { event ->
                    val key = StockDayKey.parse(event.date) ?: return@mapNotNull null
                    key to event
                }
                .groupBy({ it.first }, { it.second })
                .entries
                .sortedBy { it.key }
                .map { (key, events) ->
                    EconomicDateGroup(
                        dateKey = key,
                        isoDate = key.toIsoString(),
                        dayHeader = key.formatDayHeader(),
                        relativeBadge = StockEventDateUtils.relativeDayBadge(key, todayIst),
                        events = events.sortedWith(
                            compareBy<EconomicEventItem>({ it.sortTs }, { it.title.lowercase() }),
                        ),
                    )
                }

            return EconomicCalendarUiState(
                response = response,
                todayIst = todayIst,
                searchQuery = searchQuery,
                selectedFilter = selectedFilter,
                todayAndUpcomingOnly = todayAndUpcomingOnly,
                filterCounts = counts,
                groupedEvents = grouped,
                syncedAtLabel = StockEventDateUtils.formatUpdatedIst(response?.syncedAt.orEmpty()),
                isLoading = isLoading,
                isRefreshing = isRefreshing,
                errorMessage = errorMessage,
            )
        }
    }
}
