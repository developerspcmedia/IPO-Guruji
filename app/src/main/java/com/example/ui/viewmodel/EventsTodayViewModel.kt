package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.EconomicCalendarResponse
import com.example.data.model.EconomicEventItem
import com.example.data.model.StockDayKey
import com.example.data.model.StockEventDateUtils
import com.example.data.model.StockEventItem
import com.example.data.model.StockEventsResponse
import com.example.data.repository.EconomicCalendarRepository
import com.example.data.repository.StockEventsRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EventsTodayUiState(
    val todayIst: StockDayKey = StockEventDateUtils.todayIst(),
    val todayIstYmd: String = StockEventDateUtils.todayIst().toIsoString(),
    val todayDateChip: String = "${StockEventDateUtils.todayIst().formatDayHeader()} · IST",
    val todayStockEvents: List<StockEventItem> = emptyList(),
    val todayEconomicEvents: List<EconomicEventItem> = emptyList(),
    val hasStockData: Boolean = false,
    val hasEconomicData: Boolean = false,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
)

class EventsTodayViewModel(
    private val stockEventsRepository: StockEventsRepository,
    private val economicCalendarRepository: EconomicCalendarRepository,
    private val clockMs: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val initialToday = StockEventDateUtils.todayIst(clockMs())
    private val initialStockCache = stockEventsRepository.getCachedResponse()
    private val initialEconCache = economicCalendarRepository.getCachedResponse()

    private val _uiState = MutableStateFlow(
        buildUiState(
            todayIst = initialToday,
            stockResponse = initialStockCache,
            economicResponse = initialEconCache,
            isLoading = initialStockCache == null && initialEconCache == null,
            isRefreshing = false,
            errorMessage = null,
        ),
    )
    val uiState: StateFlow<EventsTodayUiState> = _uiState.asStateFlow()

    init {
        val now = clockMs()
        if (!stockEventsRepository.isCacheFresh(now) || !economicCalendarRepository.isCacheFresh(now)) {
            loadBoth(forceRefresh = false)
        }
    }

    fun refresh() {
        loadBoth(forceRefresh = true)
    }

    private fun loadBoth(forceRefresh: Boolean) {
        val hasAnyCache = _uiState.value.hasStockData || _uiState.value.hasEconomicData
        _uiState.update {
            it.copy(
                isLoading = !hasAnyCache,
                isRefreshing = hasAnyCache || forceRefresh,
                errorMessage = null,
            )
        }

        viewModelScope.launch {
            val (stockResult, econResult) = coroutineScope {
                val stockDeferred = async {
                    stockEventsRepository.fetchStockEvents(forceRefresh = forceRefresh)
                }
                val econDeferred = async {
                    economicCalendarRepository.fetchEconomicCalendar(forceRefresh = forceRefresh)
                }
                stockDeferred.await() to econDeferred.await()
            }

            val today = StockEventDateUtils.todayIst(clockMs())
            val stockResp = stockResult.getOrNull() ?: stockEventsRepository.getCachedResponse()
            val econResp = econResult.getOrNull() ?: economicCalendarRepository.getCachedResponse()

            val errors = buildList {
                if (stockResult.isFailure) add("Stock events")
                if (econResult.isFailure) add("Economic calendar")
            }
            val errorMsg = when {
                errors.isEmpty() -> null
                errors.size == 2 -> "Couldn't refresh events. Check your internet connection."
                else -> "Couldn't refresh ${errors.first()} right now."
            }

            _uiState.value = buildUiState(
                todayIst = today,
                stockResponse = stockResp,
                economicResponse = econResp,
                isLoading = false,
                isRefreshing = false,
                errorMessage = errorMsg,
            )
        }
    }

    class Factory(
        private val stockEventsRepository: StockEventsRepository,
        private val economicCalendarRepository: EconomicCalendarRepository,
        private val clockMs: () -> Long = System::currentTimeMillis,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return EventsTodayViewModel(
                stockEventsRepository = stockEventsRepository,
                economicCalendarRepository = economicCalendarRepository,
                clockMs = clockMs,
            ) as T
        }
    }

    companion object {
        fun buildUiState(
            todayIst: StockDayKey,
            stockResponse: StockEventsResponse?,
            economicResponse: EconomicCalendarResponse?,
            isLoading: Boolean = false,
            isRefreshing: Boolean = false,
            errorMessage: String? = null,
        ): EventsTodayUiState {
            val todayYmd = todayIst.toIsoString()

            val todayStocks = stockResponse?.events
                .orEmpty()
                .filter { it.date.trim().startsWith(todayYmd) }
                .sortedBy { it.company.lowercase() }

            val todayEcon = economicResponse?.events
                .orEmpty()
                .filter { it.date.trim().startsWith(todayYmd) }
                .sortedWith(compareBy<EconomicEventItem>({ it.sortTs }, { it.title.lowercase() }))

            return EventsTodayUiState(
                todayIst = todayIst,
                todayIstYmd = todayYmd,
                todayDateChip = "${todayIst.formatDayHeader()} · IST",
                todayStockEvents = todayStocks,
                todayEconomicEvents = todayEcon,
                hasStockData = stockResponse != null,
                hasEconomicData = economicResponse != null,
                isLoading = isLoading,
                isRefreshing = isRefreshing,
                errorMessage = errorMessage,
            )
        }
    }
}
