package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.AdminAiFetchOutcome
import com.example.ai.AdminAiFundamentalsDraft
import com.example.ai.AdminAiFundamentalsRequest
import com.example.ai.AdminAiFundamentalsUiState
import com.example.ai.AdminIpoAiFundamentalsService
import com.example.data.model.AdminProfileDocument
import com.example.data.model.IpoDateUtils
import com.example.data.model.IpoEntity
import com.example.data.model.IpoOverrideDocument
import com.example.data.model.IpoOverrideMerger
import com.example.data.model.IpoTimelineBucket
import com.example.data.model.ValuationMetrics
import com.example.data.repository.AdminOverrideRepository
import com.example.data.repository.IpoRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AdminTimelineTab(val label: String) {
    CURRENT("Current"),
    UPCOMING("Upcoming"),
    LISTED("Listed"),
    ALL("All"),
}

enum class AdminFilterTab(val label: String) {
    ALL("All"),
    OVERRIDDEN("Overridden"),
    CUSTOM("Custom"),
    HIDDEN("Hidden"),
}

data class AdminIpoRowItem(
    val id: String,
    val effectiveIpo: IpoEntity,
    val baseLiveIpo: IpoEntity?,
    val overrideDoc: IpoOverrideDocument?,
    val timelineBucket: IpoTimelineBucket = IpoDateUtils.classifyTimelineTab(
        openDate = effectiveIpo.openDate,
        closeDate = effectiveIpo.closeDate,
        listingDate = effectiveIpo.listingDate,
        status = effectiveIpo.status,
    ),
    val isAllotmentPhase: Boolean = timelineBucket == IpoTimelineBucket.CURRENT &&
        IpoDateUtils.isInAllotmentPhase(
            closeDate = effectiveIpo.closeDate,
            listingDate = effectiveIpo.listingDate,
            status = effectiveIpo.status,
        ),
) {
    val isOverridden: Boolean get() = overrideDoc != null
    val isCustom: Boolean get() = overrideDoc?.customIpo == true || baseLiveIpo == null
    val isHidden: Boolean get() = overrideDoc?.hidden == true
    val manualFieldCount: Int get() = overrideDoc?.overriddenFieldCount(baseLiveIpo) ?: 0
}

data class AdminDashboardUiState(
    val rows: List<AdminIpoRowItem> = emptyList(),
    val searchQuery: String = "",
    val selectedTimelineTab: AdminTimelineTab = AdminTimelineTab.CURRENT,
    val selectedFilter: AdminFilterTab = AdminFilterTab.ALL,
    val totalCount: Int = 0,
    val currentTabCount: Int = 0,
    val upcomingTabCount: Int = 0,
    val listedTabCount: Int = 0,
    val overriddenCount: Int = 0,
    val customCount: Int = 0,
    val hiddenCount: Int = 0,
    val scopedAllCount: Int = totalCount,
    val scopedOverriddenCount: Int = overriddenCount,
    val scopedCustomCount: Int = customCount,
    val scopedHiddenCount: Int = hiddenCount,
    val adminProfile: AdminProfileDocument? = null,
    val isSaving: Boolean = false,
    val isSyncingCloud: Boolean = false,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
    val aiFundamentalsState: AdminAiFundamentalsUiState = AdminAiFundamentalsUiState.Idle,
)

private data class AdminFilterQuery(
    val searchQuery: String = "",
    val timelineTab: AdminTimelineTab = AdminTimelineTab.CURRENT,
    val statusFilter: AdminFilterTab = AdminFilterTab.ALL,
)

private data class AdminTransientState(
    val adminProfile: AdminProfileDocument? = null,
    val isSaving: Boolean = false,
    val isSyncingCloud: Boolean = false,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
    val aiFundamentalsState: AdminAiFundamentalsUiState = AdminAiFundamentalsUiState.Idle,
)

class AdminDashboardViewModel(
    private val ipoRepository: IpoRepository,
    private val adminOverrideRepository: AdminOverrideRepository,
    private val currentUserId: String,
    private val isAuthorizedAdmin: Boolean,
    private val aiFundamentalsService: AdminIpoAiFundamentalsService = AdminIpoAiFundamentalsService(),
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

    private var aiFetchJob: Job? = null
    @Volatile
    private var latestAllRows: List<AdminIpoRowItem> = emptyList()
    private val searchQueryFlow = MutableStateFlow("")
    private val selectedTimelineTabFlow = MutableStateFlow(AdminTimelineTab.CURRENT)
    private val selectedFilterFlow = MutableStateFlow(AdminFilterTab.ALL)
    private val transientStateFlow = MutableStateFlow(AdminTransientState())

    private val filterQueryFlow = combine(
        searchQueryFlow,
        selectedTimelineTabFlow,
        selectedFilterFlow,
    ) { query, timelineTab, filter ->
        AdminFilterQuery(
            searchQuery = query,
            timelineTab = timelineTab,
            statusFilter = filter,
        )
    }

    val uiState: StateFlow<AdminDashboardUiState> = combine(
        ipoRepository.observeRawCatalogForAdmin(),
        adminOverrideRepository.observeCachedOverrides(),
        filterQueryFlow,
        transientStateFlow,
    ) { rawCatalog, overrides, filterQuery, transient ->
        val nowMs = clockMs()
        val allRows = buildAdminRows(
            rawCatalog = rawCatalog,
            overrides = overrides,
            referenceTimeMs = nowMs,
        )
        latestAllRows = allRows

        val timelineScopedRows = filterByTimelineTab(allRows, filterQuery.timelineTab)
        val filteredRows = filterAndSortRows(
            allRows = allRows,
            timelineTab = filterQuery.timelineTab,
            statusFilter = filterQuery.statusFilter,
            searchQuery = filterQuery.searchQuery,
            referenceTimeMs = nowMs,
        )

        AdminDashboardUiState(
            rows = filteredRows,
            searchQuery = filterQuery.searchQuery,
            selectedTimelineTab = filterQuery.timelineTab,
            selectedFilter = filterQuery.statusFilter,
            totalCount = allRows.size,
            currentTabCount = allRows.count { it.timelineBucket == IpoTimelineBucket.CURRENT },
            upcomingTabCount = allRows.count { it.timelineBucket == IpoTimelineBucket.UPCOMING },
            listedTabCount = allRows.count { it.timelineBucket == IpoTimelineBucket.LISTED },
            overriddenCount = allRows.count { it.isOverridden },
            customCount = allRows.count { it.isCustom },
            hiddenCount = allRows.count { it.isHidden },
            scopedAllCount = timelineScopedRows.size,
            scopedOverriddenCount = timelineScopedRows.count { it.isOverridden },
            scopedCustomCount = timelineScopedRows.count { it.isCustom },
            scopedHiddenCount = timelineScopedRows.count { it.isHidden },
            adminProfile = transient.adminProfile,
            isSaving = transient.isSaving,
            isSyncingCloud = transient.isSyncingCloud,
            errorMessage = transient.errorMessage,
            snackbarMessage = transient.snackbarMessage,
            aiFundamentalsState = transient.aiFundamentalsState,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AdminDashboardUiState(),
    )

    init {
        if (isAuthorizedAdmin && currentUserId.isNotBlank()) {
            syncAdminProfile()
            observeCloudOverridesLive()
        }
    }

    private fun observeCloudOverridesLive() {
        viewModelScope.launch {
            adminOverrideRepository.observePublishedCloudOverrides()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    transientStateFlow.update {
                        it.copy(
                            errorMessage = firestoreError?.localizedMessage
                                ?: error.localizedMessage
                                ?: "Unable to sync cloud overrides right now.",
                        )
                    }
                }
                .collect {
                    // Cache is automatically refreshed by observePublishedCloudOverrides().onEach
                }
        }
    }

    private fun syncAdminProfile() {
        viewModelScope.launch {
            val result = adminOverrideRepository.syncAdminProfile()
            result.onSuccess { profile ->
                transientStateFlow.update { it.copy(adminProfile = profile) }
            }.onFailure { err ->
                transientStateFlow.update {
                    it.copy(
                        errorMessage = err.localizedMessage
                            ?: "Signed in, but could not refresh Admin profile record.",
                    )
                }
            }
        }
    }

    fun setSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun setTimelineTab(tab: AdminTimelineTab) {
        selectedTimelineTabFlow.value = tab
    }

    fun setFilter(filter: AdminFilterTab) {
        selectedFilterFlow.value = filter
    }

    fun resetFilters() {
        searchQueryFlow.value = ""
        selectedTimelineTabFlow.value = AdminTimelineTab.ALL
        selectedFilterFlow.value = AdminFilterTab.ALL
    }

    fun refreshCloudOverrides() {
        viewModelScope.launch {
            transientStateFlow.update { it.copy(isSyncingCloud = true, errorMessage = null) }
            try {
                adminOverrideRepository.fetchPublishedCloudOverridesOnce()
                transientStateFlow.update {
                    it.copy(
                        isSyncingCloud = false,
                        snackbarMessage = "Synced latest cloud overrides",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                transientStateFlow.update {
                    it.copy(
                        isSyncingCloud = false,
                        errorMessage = e.localizedMessage ?: "Failed to sync cloud overrides.",
                    )
                }
            }
        }
    }

    fun saveManualOverride(
        overrideDoc: IpoOverrideDocument,
        onSaved: () -> Unit = {},
    ) {
        val cleanDoc = overrideDoc.stripSubscriptionOverrides()
        val matchedBaseLive = (latestAllRows.ifEmpty { uiState.value.rows })
            .firstOrNull { it.id == cleanDoc.id || it.id == cleanDoc.targetIpoId }
            ?.baseLiveIpo
        val editedFields = cleanDoc.overriddenFieldCount(matchedBaseLive)

        viewModelScope.launch {
            transientStateFlow.update { it.copy(isSaving = true, errorMessage = null) }
            val result = adminOverrideRepository.saveOverride(cleanDoc)
            result.onSuccess {
                val message = when {
                    cleanDoc.customIpo ->
                        "Published custom IPO: ${cleanDoc.companyName} • Subscription stays live"
                    editedFields > 0 ->
                        "Saved $editedFields manual ${if (editedFields == 1) "edit" else "edits"} for ${cleanDoc.companyName} • Subscription & rest stay live"
                    else ->
                        "Updated settings for ${cleanDoc.companyName} • Subscription & fields stay live"
                }
                transientStateFlow.update {
                    it.copy(
                        isSaving = false,
                        snackbarMessage = message,
                    )
                }
                onSaved()
            }.onFailure { err ->
                transientStateFlow.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = err.localizedMessage ?: "Failed to publish IPO override.",
                    )
                }
            }
        }
    }

    fun toggleHideIpo(row: AdminIpoRowItem) {
        val nextHidden = !row.isHidden
        viewModelScope.launch {
            transientStateFlow.update { it.copy(isSaving = true, errorMessage = null) }
            val result = adminOverrideRepository.toggleHideIpo(
                ipo = row.effectiveIpo,
                hide = nextHidden,
                existingOverride = row.overrideDoc,
            )
            result.onSuccess {
                transientStateFlow.update {
                    it.copy(
                        isSaving = false,
                        snackbarMessage = if (nextHidden) {
                            "Hidden ${row.effectiveIpo.companyName} from public list"
                        } else {
                            "Restored ${row.effectiveIpo.companyName} to public list"
                        },
                    )
                }
            }.onFailure { err ->
                transientStateFlow.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = err.localizedMessage ?: "Unable to update visibility.",
                    )
                }
            }
        }
    }

    fun resetToLiveSync(
        overrideId: String,
        companyName: String,
        onReset: () -> Unit = {},
    ) {
        viewModelScope.launch {
            transientStateFlow.update { it.copy(isSaving = true, errorMessage = null) }
            val result = adminOverrideRepository.resetOverrideToLiveSync(overrideId)
            result.onSuccess {
                transientStateFlow.update {
                    it.copy(
                        isSaving = false,
                        snackbarMessage = "Reset $companyName back to automatic live sync",
                    )
                }
                onReset()
            }.onFailure { err ->
                transientStateFlow.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = err.localizedMessage ?: "Unable to reset override.",
                    )
                }
            }
        }
    }

    suspend fun fetchAdminNote(overrideId: String): String? {
        if (!isAuthorizedAdmin || currentUserId.isBlank()) return null
        return adminOverrideRepository.fetchAdminNote(overrideId)
    }

    fun fetchAiFundamentals(request: AdminAiFundamentalsRequest) {
        if (!isAuthorizedAdmin || currentUserId.isBlank()) {
            transientStateFlow.update {
                it.copy(
                    aiFundamentalsState = AdminAiFundamentalsUiState.Error(
                        "Only the authorized admin account can fetch IPO card data with Gemini AI.",
                    ),
                )
            }
            return
        }
        val cleanName = request.companyName.trim()
        if (cleanName.length < 2) {
            transientStateFlow.update {
                it.copy(
                    aiFundamentalsState = AdminAiFundamentalsUiState.Error(
                        "Enter a company name (at least 2 characters) before fetching with Gemini AI.",
                    ),
                )
            }
            return
        }
        aiFetchJob?.cancel()
        aiFetchJob = viewModelScope.launch {
            val initialStage = if (request.allowGeminiFallbackWithoutSebi) {
                "Fetching 3 cards with Gemini fallback…"
            } else {
                "Checking SEBI website…"
            }
            transientStateFlow.update {
                it.copy(
                    aiFundamentalsState = AdminAiFundamentalsUiState.Loading(
                        companyName = cleanName,
                        stageMessage = initialStage,
                    ),
                )
            }
            try {
                val outcome = aiFundamentalsService.fetchFundamentals(
                    request = request.copy(companyName = cleanName),
                    onProgress = { stage ->
                        transientStateFlow.update { current ->
                            if (current.aiFundamentalsState is AdminAiFundamentalsUiState.Loading) {
                                current.copy(
                                    aiFundamentalsState = AdminAiFundamentalsUiState.Loading(
                                        companyName = cleanName,
                                        stageMessage = stage,
                                    ),
                                )
                            } else {
                                current
                            }
                        }
                    },
                )
                when (outcome) {
                    is AdminAiFetchOutcome.Success -> {
                        transientStateFlow.update {
                            it.copy(aiFundamentalsState = AdminAiFundamentalsUiState.Preview(outcome.draft))
                        }
                    }

                    is AdminAiFetchOutcome.SebiUnavailable -> {
                        transientStateFlow.update {
                            it.copy(
                                aiFundamentalsState = AdminAiFundamentalsUiState.SebiUnavailable(
                                    companyName = cleanName,
                                    reason = outcome.reason,
                                    detectedDetailUrl = outcome.detectedDetailUrl,
                                ),
                            )
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini AI fundamentals fetch timed out for $cleanName", e)
                transientStateFlow.update {
                    it.copy(
                        aiFundamentalsState = AdminAiFundamentalsUiState.Error(
                            "Gemini analysis timed out. Please retry or try again shortly.",
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini AI fundamentals fetch failed for $cleanName", e)
                transientStateFlow.update {
                    it.copy(
                        aiFundamentalsState = AdminAiFundamentalsUiState.Error(
                            e.localizedMessage ?: "Gemini fetch failed. Please try again.",
                        ),
                    )
                }
            }
        }
    }

    fun dismissAiFundamentals() {
        aiFetchJob?.cancel()
        aiFetchJob = null
        transientStateFlow.update {
            it.copy(aiFundamentalsState = AdminAiFundamentalsUiState.Idle)
        }
    }

    /**
     * Merges ONLY the 3 approved IPO Detail cards (Business Overview & Objects, Key Valuation Ratios,
     * and Financial Report) onto the existing override document and publishes directly to Firestore.
     */
    fun saveAiFundamentalsToFirestore(
        editingRow: AdminIpoRowItem?,
        companyName: String,
        draft: AdminAiFundamentalsDraft,
        onSaved: () -> Unit = {},
    ) {
        if (!isAuthorizedAdmin || currentUserId.isBlank()) {
            transientStateFlow.update {
                it.copy(errorMessage = "Only the authorized admin account can publish to Firestore.")
            }
            return
        }
        val cleanName = companyName.trim().ifBlank { editingRow?.effectiveIpo?.companyName.orEmpty() }.trim()
        if (cleanName.length < 2) {
            transientStateFlow.update {
                it.copy(errorMessage = "Company name must be at least 2 characters before saving.")
            }
            return
        }

        val existing = editingRow?.overrideDoc?.stripSubscriptionOverrides()
        val rawId = existing?.id?.ifBlank { existing.targetIpoId }
            ?: editingRow?.id?.takeIf { it.isNotBlank() }
            ?: "custom_${IpoOverrideMerger.normalizeCompanyKey(cleanName).take(48)}"
        val safeId = IpoOverrideMerger.sanitizeDocumentId(rawId)
        val normalizedKey = existing?.normalizedKey?.takeIf { it.isNotBlank() }
            ?: IpoOverrideMerger.normalizeCompanyKey(cleanName)

        val baseDoc = existing ?: IpoOverrideDocument(
            id = safeId,
            targetIpoId = safeId,
            normalizedKey = normalizedKey,
            companyName = cleanName,
            published = true,
            customIpo = editingRow?.baseLiveIpo == null,
            hidden = false,
        )

        val mergedDoc = baseDoc.copy(
            id = safeId,
            targetIpoId = safeId,
            normalizedKey = normalizedKey,
            companyName = cleanName,
            published = true,
            overview = draft.overview.trim().take(2000).takeIf { it.isNotEmpty() } ?: baseDoc.overview,
            objectsOfIssue = draft.objectsOfIssue.map { it.trim().take(240) }.filter { it.isNotEmpty() }.take(10)
                .takeIf { it.isNotEmpty() },
            valuation = draft.valuation.takeIf { hasAnyValuationMetric(it) },
            financialYears = draft.financialYears.filter { it.fiscalYear.isNotBlank() }.take(6)
                .takeIf { it.isNotEmpty() },
        )

        viewModelScope.launch {
            transientStateFlow.update { it.copy(isSaving = true, errorMessage = null) }
            val result = adminOverrideRepository.saveOverride(
                override = mergedDoc,
                syncAdminNote = false,
            )
            result.onSuccess {
                transientStateFlow.update {
                    it.copy(
                        isSaving = false,
                        aiFundamentalsState = AdminAiFundamentalsUiState.Idle,
                        snackbarMessage = "Saved 3 IPO cards (Overview, Valuation, Financials) for $cleanName to Firestore",
                    )
                }
                onSaved()
            }.onFailure { err ->
                transientStateFlow.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = err.localizedMessage ?: "Failed to save 3 cards to Firestore.",
                    )
                }
            }
        }
    }

    fun clearFeedback() {
        transientStateFlow.update { it.copy(errorMessage = null, snackbarMessage = null) }
    }

    companion object {
        private const val TAG = "AdminDashboardVM"

        internal fun hasAnyValuationMetric(v: ValuationMetrics): Boolean =
            v.eps != 0.0 ||
                v.peRatio != 0.0 ||
                v.ronwPercent != 0.0 ||
                v.roePercent != 0.0 ||
                v.debtToEquity != 0.0 ||
                v.navPerShare != 0.0 ||
                v.priceToBook != 0.0 ||
                v.marketCapCr > 0.0
        internal fun buildAdminRows(
            rawCatalog: List<IpoEntity>,
            overrides: List<IpoOverrideDocument>,
            referenceTimeMs: Long = System.currentTimeMillis(),
        ): List<AdminIpoRowItem> {
            val byTargetId = overrides.associateBy { it.targetIpoId.ifBlank { it.id } }
            val byNormKey = overrides
                .filter { it.normalizedKey.isNotBlank() }
                .associateBy { it.normalizedKey }

            val consumedOverrideKeys = HashSet<String>()
            val rows = mutableListOf<AdminIpoRowItem>()

            fun createRow(
                id: String,
                effective: IpoEntity,
                baseLive: IpoEntity?,
                overrideDoc: IpoOverrideDocument?,
            ): AdminIpoRowItem {
                val bucket = IpoDateUtils.classifyTimelineTab(
                    openDate = effective.openDate,
                    closeDate = effective.closeDate,
                    listingDate = effective.listingDate,
                    status = effective.status,
                    referenceTimeMs = referenceTimeMs,
                )
                val allotmentPhase = bucket == IpoTimelineBucket.CURRENT &&
                    IpoDateUtils.isInAllotmentPhase(
                        closeDate = effective.closeDate,
                        listingDate = effective.listingDate,
                        status = effective.status,
                        referenceTimeMs = referenceTimeMs,
                    )
                return AdminIpoRowItem(
                    id = id,
                    effectiveIpo = effective,
                    baseLiveIpo = baseLive,
                    overrideDoc = overrideDoc,
                    timelineBucket = bucket,
                    isAllotmentPhase = allotmentPhase,
                )
            }

            for (base in rawCatalog) {
                val normKey = IpoOverrideMerger.normalizeCompanyKey(base.companyName)
                val matched = byTargetId[base.id] ?: byNormKey[normKey]
                if (matched != null) {
                    val overrideKey = matched.targetIpoId.ifBlank { matched.id }
                    consumedOverrideKeys.add(overrideKey)
                    rows.add(
                        createRow(
                            id = overrideKey,
                            effective = IpoOverrideMerger.overlayEntity(base, matched),
                            baseLive = base,
                            overrideDoc = matched,
                        ),
                    )
                } else {
                    rows.add(
                        createRow(
                            id = base.id,
                            effective = base,
                            baseLive = base,
                            overrideDoc = null,
                        ),
                    )
                }
            }

            // Include custom IPOs or overrides whose live feed entry is absent
            overrides.forEachIndexed { idx, doc ->
                val key = doc.targetIpoId.ifBlank { doc.id }
                if (key !in consumedOverrideKeys) {
                    rows.add(
                        0,
                        createRow(
                            id = key,
                            effective = IpoOverrideMerger.buildEntityFromOverride(doc, sortOrder = -500 + idx),
                            baseLive = null,
                            overrideDoc = doc,
                        ),
                    )
                }
            }

            return rows
        }

        internal fun filterByTimelineTab(
            allRows: List<AdminIpoRowItem>,
            timelineTab: AdminTimelineTab,
        ): List<AdminIpoRowItem> = when (timelineTab) {
            AdminTimelineTab.CURRENT -> allRows.filter { it.timelineBucket == IpoTimelineBucket.CURRENT }
            AdminTimelineTab.UPCOMING -> allRows.filter { it.timelineBucket == IpoTimelineBucket.UPCOMING }
            AdminTimelineTab.LISTED -> allRows.filter { it.timelineBucket == IpoTimelineBucket.LISTED }
            AdminTimelineTab.ALL -> allRows
        }

        internal fun filterAndSortRows(
            allRows: List<AdminIpoRowItem>,
            timelineTab: AdminTimelineTab,
            statusFilter: AdminFilterTab,
            searchQuery: String,
            referenceTimeMs: Long = System.currentTimeMillis(),
        ): List<AdminIpoRowItem> {
            val q = searchQuery.trim()
            val filtered = filterByTimelineTab(allRows, timelineTab).filter { row ->
                val matchesStatus = when (statusFilter) {
                    AdminFilterTab.ALL -> true
                    AdminFilterTab.OVERRIDDEN -> row.isOverridden
                    AdminFilterTab.CUSTOM -> row.isCustom
                    AdminFilterTab.HIDDEN -> row.isHidden
                }
                val matchesQuery = q.isEmpty() ||
                    row.effectiveIpo.companyName.contains(q, ignoreCase = true) ||
                    row.effectiveIpo.shortCode.contains(q, ignoreCase = true) ||
                    row.effectiveIpo.sector.contains(q, ignoreCase = true) ||
                    row.effectiveIpo.registrarName.contains(q, ignoreCase = true) ||
                    row.timelineBucket.name.contains(q, ignoreCase = true)
                matchesStatus && matchesQuery
            }

            return sortRowsForTimelineTab(
                rows = filtered,
                timelineTab = timelineTab,
                referenceTimeMs = referenceTimeMs,
            )
        }

        internal fun sortRowsForTimelineTab(
            rows: List<AdminIpoRowItem>,
            timelineTab: AdminTimelineTab,
            referenceTimeMs: Long = System.currentTimeMillis(),
        ): List<AdminIpoRowItem> {
            val currentComparator = IpoDateUtils.currentTabComparator(referenceTimeMs)
            val upcomingComparator = compareBy<IpoEntity> { ipo ->
                IpoDateUtils.parseFlexibleDateMs(ipo.openDate, referenceTimeMs) ?: Long.MAX_VALUE
            }.thenBy { it.sortOrder }
                .thenBy { it.companyName.lowercase() }
            val listedComparator = compareByDescending<IpoEntity> { ipo ->
                IpoDateUtils.parseFlexibleDateMs(ipo.listingDate, referenceTimeMs) ?: Long.MIN_VALUE
            }.thenBy { it.companyName.lowercase() }

            return when (timelineTab) {
                AdminTimelineTab.CURRENT -> rows.sortedWith(
                    Comparator { a, b ->
                        val cmp = currentComparator.compare(a.effectiveIpo, b.effectiveIpo)
                        if (cmp != 0) cmp else a.effectiveIpo.companyName.lowercase().compareTo(b.effectiveIpo.companyName.lowercase())
                    },
                )

                AdminTimelineTab.UPCOMING -> rows.sortedWith(
                    Comparator { a, b -> upcomingComparator.compare(a.effectiveIpo, b.effectiveIpo) },
                )

                AdminTimelineTab.LISTED -> rows.sortedWith(
                    Comparator { a, b -> listedComparator.compare(a.effectiveIpo, b.effectiveIpo) },
                )

                AdminTimelineTab.ALL -> rows.sortedWith(
                    Comparator { a, b ->
                        val rankA = timelineBucketRank(a.timelineBucket)
                        val rankB = timelineBucketRank(b.timelineBucket)
                        if (rankA != rankB) return@Comparator rankA.compareTo(rankB)
                        when (a.timelineBucket) {
                            IpoTimelineBucket.CURRENT -> {
                                val cmp = currentComparator.compare(a.effectiveIpo, b.effectiveIpo)
                                if (cmp != 0) cmp else a.effectiveIpo.companyName.lowercase().compareTo(b.effectiveIpo.companyName.lowercase())
                            }
                            IpoTimelineBucket.UPCOMING -> upcomingComparator.compare(a.effectiveIpo, b.effectiveIpo)
                            IpoTimelineBucket.LISTED -> listedComparator.compare(a.effectiveIpo, b.effectiveIpo)
                        }
                    },
                )
            }
        }

        private fun timelineBucketRank(bucket: IpoTimelineBucket): Int = when (bucket) {
            IpoTimelineBucket.CURRENT -> 0
            IpoTimelineBucket.UPCOMING -> 1
            IpoTimelineBucket.LISTED -> 2
        }
    }

    class Factory(
        private val ipoRepository: IpoRepository,
        private val adminOverrideRepository: AdminOverrideRepository,
        private val currentUserId: String,
        private val isAuthorizedAdmin: Boolean,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AdminDashboardViewModel(
                ipoRepository = ipoRepository,
                adminOverrideRepository = adminOverrideRepository,
                currentUserId = currentUserId,
                isAuthorizedAdmin = isAuthorizedAdmin,
            ) as T
        }
    }
}
