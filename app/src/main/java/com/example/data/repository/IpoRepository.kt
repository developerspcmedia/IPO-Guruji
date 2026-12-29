package com.example.data.repository

import com.example.data.local.IpoDao
import com.example.data.local.IpoSeedData
import com.example.data.model.IpoEntity
import com.example.data.model.IpoOverrideMerger
import com.example.data.model.IpoStatus
import com.example.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

data class CatalogSyncSummary(
    val syncedAtTime: String,
    val updatedExistingCount: Int,
    val discoveredLiveCount: Int,
    val activeSources: List<String>,
    val isLiveFromNetwork: Boolean,
    val previousIpos: List<IpoEntity> = emptyList(),
    val updatedIpos: List<IpoEntity> = emptyList(),
    val excludedUnconfirmedCount: Int = 0,
    val verifiedProviderCount: Int = activeSources
        .mapNotNull { IpoFilingVerifier.providerFamily(it).takeIf { f -> f.isNotBlank() } }
        .distinct()
        .size,
    val subscriptionSourceStatuses: List<SubscriptionSourceStatus> = emptyList(),
    val dataBundleLastSuccessAtMs: Long = 0L,
    val skippedByRefreshGuard: Boolean = false,
)

data class SubscriptionRefreshResult(
    val updated: Boolean,
    val syncedAtLabel: String,
    val sourceLabel: String,
    val statusMessage: String,
    val matchedQuotesCount: Int = 0,
    val hasLiveSourceData: Boolean = false,
    val sourceStatuses: List<SubscriptionSourceStatus> = emptyList(),
)

class IpoRepository(
    private val ipoDao: IpoDao,
    private val liveSubscriptionRepository: LiveSubscriptionRepository = LiveSubscriptionRepository(
        enableNetworkFetch = false,
    ),
    private val adminOverrideRepository: AdminOverrideRepository? = null,
    private val liveIpoCloudRepository: LiveIpoCloudRepository? = null,
    private val preferencesRepository: UserPreferencesRepository? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    @Volatile
    private var lastSuccessfulCloudReadAtMs: Long = 0L

    @Volatile
    private var lastManualRefreshAtMs: Long = 0L

    @Volatile
    private var lastBundleSuccessAtMs: Long = 0L
    private val customIpoLiveSubscriptions =
        MutableStateFlow<Map<String, Pair<LiveSubscriptionQuote, String>>>(emptyMap())

    fun observeAllIpos(): Flow<List<IpoEntity>> {
        val overrideRepo = adminOverrideRepository ?: return ipoDao.observeAllIpos()
        return combine(
            ipoDao.observeAllIpos(),
            overrideRepo.observeCachedOverrides(),
            customIpoLiveSubscriptions,
        ) { baseCatalog, overrides, customSubs ->
            val merged = IpoOverrideMerger.applyOverridesToCatalog(baseCatalog, overrides)
            if (customSubs.isEmpty()) {
                merged
            } else {
                val baseIds = baseCatalog.mapTo(HashSet()) { it.id }
                merged.map { entity ->
                    val liveMatch = if (entity.id !in baseIds) customSubs[entity.id] else null
                    if (liveMatch != null) {
                        liveSubscriptionRepository.applySubscriptionToEntity(
                            entity = entity,
                            quote = liveMatch.first,
                            syncTime = liveMatch.second,
                        )
                    } else {
                        entity
                    }
                }
            }
        }
    }

    fun observeIpoById(id: String): Flow<IpoEntity?> {
        if (adminOverrideRepository == null) return ipoDao.observeIpoById(id)
        return observeAllIpos().map { catalog -> catalog.firstOrNull { it.id == id } }
    }

    fun observeRawCatalogForAdmin(): Flow<List<IpoEntity>> = ipoDao.observeAllIpos()

    fun isSubscriptionCacheStale(
        maxAgeMs: Long = LiveSubscriptionRepository.DEFAULT_STALE_MS,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean = liveSubscriptionRepository.isSnapshotStale(maxAgeMs = maxAgeMs, nowMs = nowMs)

    suspend fun ensureSeeded() {
        syncCatalogOnAppOpen()
    }

    suspend fun syncCatalogOnAppOpen(): String = syncLiveCatalog(forceManual = false).syncedAtTime

    suspend fun syncLiveCatalog(
        forceManual: Boolean = false,
    ): CatalogSyncSummary = withContext(Dispatchers.IO) {
        val nowMs = clockMs()
        val existingRows = ipoDao.getAllSnapshot()
        hydrateRefreshTimestampsFromPreferences()

        val canReadFromCloud = shouldFetchFromCloud(
            forceManual = forceManual,
            nowMs = nowMs,
            hasExistingRoomRows = existingRows.isNotEmpty(),
        )

        if (!canReadFromCloud) {
            val effectiveRows = if (existingRows.isEmpty()) {
                seedRoomIfCompletelyEmpty()
            } else {
                existingRows
            }
            val bundleTs = lastBundleSuccessAtMs
            val label = if (bundleTs > 0L) {
                LiveIpoCloudRepository.formatUpdatedAgoLabel(bundleTs, nowMs)
            } else {
                ""
            }
            return@withContext CatalogSyncSummary(
                syncedAtTime = label,
                updatedExistingCount = 0,
                discoveredLiveCount = 0,
                activeSources = emptyList(),
                isLiveFromNetwork = false,
                previousIpos = existingRows,
                updatedIpos = effectiveRows,
                dataBundleLastSuccessAtMs = bundleTs,
                skippedByRefreshGuard = true,
            )
        }

        if (forceManual) {
            lastManualRefreshAtMs = nowMs
        }

        val cloudRepo = liveIpoCloudRepository
        if (cloudRepo == null) {
            return@withContext applyCloudBundleToDatabase(snapshot = null, nowMs = nowMs)
        }

        val previousBundleSuccessAtMs = lastBundleSuccessAtMs
        val cloudSnapshot = cloudRepo.fetchLiveBundleOnce()

        val overrideRepo = adminOverrideRepository
        if (overrideRepo != null) {
            val cachedOverrides = overrideRepo.getCachedOverridesSnapshot()
            val bundleTimestampAdvanced = cloudSnapshot != null &&
                cloudSnapshot.lastSuccessAtMs > 0L &&
                cloudSnapshot.lastSuccessAtMs > previousBundleSuccessAtMs
            if (cachedOverrides.isEmpty() || bundleTimestampAdvanced || forceManual) {
                overrideRepo.fetchPublishedCloudOverridesOnce()
            }
        }

        applyCloudBundleToDatabase(snapshot = cloudSnapshot, nowMs = nowMs)
    }

    internal suspend fun applyCloudBundleToDatabase(
        snapshot: CloudIpoBundleSnapshot?,
        nowMs: Long = clockMs(),
    ): CatalogSyncSummary {
        val existingRows = ipoDao.getAllSnapshot()
        val isEmptyOrCacheEmpty = snapshot == null ||
            !snapshot.documentExists ||
            snapshot.ipos.isEmpty() ||
            (snapshot.isFromCache && snapshot.ipos.isEmpty())

        if (isEmptyOrCacheEmpty) {
            // Never wipe Room on an empty snapshot or empty fromCache snapshot.
            if (existingRows.isNotEmpty()) {
                val bundleTs = lastBundleSuccessAtMs
                val label = if (bundleTs > 0L) {
                    LiveIpoCloudRepository.formatUpdatedAgoLabel(bundleTs, nowMs)
                } else {
                    ""
                }
                return CatalogSyncSummary(
                    syncedAtTime = label,
                    updatedExistingCount = 0,
                    discoveredLiveCount = 0,
                    activeSources = emptyList(),
                    isLiveFromNetwork = false,
                    previousIpos = existingRows,
                    updatedIpos = existingRows,
                    dataBundleLastSuccessAtMs = bundleTs,
                )
            }
            // Seed data is ONLY the first-launch offline fallback when Room is completely empty.
            val initialSeed = seedRoomIfCompletelyEmpty()
            return CatalogSyncSummary(
                syncedAtTime = "",
                updatedExistingCount = 0,
                discoveredLiveCount = 0,
                activeSources = emptyList(),
                isLiveFromNetwork = false,
                previousIpos = emptyList(),
                updatedIpos = initialSeed,
                dataBundleLastSuccessAtMs = 0L,
            )
        }

        val bundle = snapshot!!
        val effectiveBundleTs = bundle.lastSuccessAtMs.takeIf { it > 0L } ?: nowMs
        val updatedAgoLabel = LiveIpoCloudRepository.formatUpdatedAgoLabel(effectiveBundleTs, nowMs)
        val existingById = existingRows.associateBy { it.id }

        var updatedExistingCount = 0
        var discoveredLiveCount = 0
        val mergedEntities = bundle.ipos.mapIndexed { index, incoming ->
            val saved = existingById[incoming.id] ?: existingRows.firstOrNull { old ->
                IpoFilingVerifier.areSameCompanyNames(
                    nameA = old.companyName,
                    nameB = incoming.companyName,
                    boardA = old.boardType,
                    boardB = incoming.boardType,
                )
            }
            if (saved != null) {
                updatedExistingCount++
            } else {
                discoveredLiveCount++
            }
            val savedRealLogo = saved?.logoUrl
                ?.trim()
                ?.takeIf { it.startsWith("https://") && !it.contains("Bombay_Stock_Exchange", ignoreCase = true) }
                .orEmpty()
            val savedRealBanner = saved?.bannerImageUrl
                ?.trim()
                ?.takeIf {
                    it.startsWith("https://") &&
                        !it.contains("Bombay_Stock_Exchange", ignoreCase = true) &&
                        !it.contains("Bombay-Stock-Exchange", ignoreCase = true)
                }
                .orEmpty()
            incoming.copy(
                isWatchlisted = saved?.isWatchlisted ?: incoming.isWatchlisted,
                userLots = saved?.userLots ?: incoming.userLots,
                dailySubscriptions = incoming.dailySubscriptions.ifEmpty {
                    saved?.dailySubscriptions.orEmpty()
                },
                liveApplicationCounts = saved?.liveApplicationCounts?.takeIf { it.isNotEmpty() }
                    ?: incoming.liveApplicationCounts,
                anchorInvestors = incoming.anchorInvestors.ifEmpty { saved?.anchorInvestors.orEmpty() },
                anchorCount = incoming.anchorCount.takeIf { it > 0 } ?: (saved?.anchorCount ?: 0),
                anchorTotalCr = incoming.anchorTotalCr.takeIf { it > 0.0 } ?: (saved?.anchorTotalCr ?: 0.0),
                listingPrice = incoming.listingPrice.takeIf { it > 0.0 }
                    ?: saved?.listingPrice ?: 0.0,
                logoUrl = incoming.logoUrl.ifBlank { savedRealLogo },
                bannerImageUrl = incoming.bannerImageUrl.ifBlank { savedRealBanner },
                updatedAgoLabel = updatedAgoLabel,
                sortOrder = index + 1,
            )
        }

        val finalCatalog = deduplicateCatalog(mergedEntities)
        val effectiveUpdatedIpos = if (finalCatalog.isNotEmpty()) {
            ipoDao.replaceCatalog(finalCatalog, finalCatalog.map { it.id })
            lastSuccessfulCloudReadAtMs = nowMs
            lastBundleSuccessAtMs = effectiveBundleTs
            preferencesRepository?.recordCloudBundleSync(
                readAtMs = nowMs,
                bundleSuccessAtMs = effectiveBundleTs,
            )
            finalCatalog
        } else {
            existingRows
        }

        val sourceStatuses = buildList {
            bundle.sourcesOk.forEach { src ->
                add(SubscriptionSourceStatus(sourceName = src, ok = true))
            }
            bundle.sourcesFailed.forEach { src ->
                add(SubscriptionSourceStatus(sourceName = src, ok = false, reason = "Unavailable"))
            }
        }
        val activeSources = bundle.sourcesOk.ifEmpty { listOf("Firestore Cloud") }

        return CatalogSyncSummary(
            syncedAtTime = updatedAgoLabel,
            updatedExistingCount = updatedExistingCount,
            discoveredLiveCount = discoveredLiveCount,
            activeSources = activeSources,
            isLiveFromNetwork = !bundle.isFromCache,
            previousIpos = existingRows,
            updatedIpos = effectiveUpdatedIpos,
            excludedUnconfirmedCount = 0,
            verifiedProviderCount = activeSources
                .mapNotNull { IpoFilingVerifier.providerFamily(it).takeIf { f -> f.isNotBlank() } }
                .distinct()
                .size,
            subscriptionSourceStatuses = sourceStatuses,
            dataBundleLastSuccessAtMs = effectiveBundleTs,
        )
    }

    private suspend fun hydrateRefreshTimestampsFromPreferences() {
        val prefs = preferencesRepository ?: return
        if (lastSuccessfulCloudReadAtMs == 0L) {
            lastSuccessfulCloudReadAtMs = runCatching { prefs.getLastCloudReadSuccessMs() }.getOrDefault(0L)
        }
        if (lastBundleSuccessAtMs == 0L) {
            lastBundleSuccessAtMs = runCatching { prefs.getLastBundleSuccessAtMs() }.getOrDefault(0L)
        }
    }

    internal fun shouldFetchFromCloud(
        forceManual: Boolean,
        nowMs: Long,
        hasExistingRoomRows: Boolean,
    ): Boolean {
        if (forceManual) {
            return lastManualRefreshAtMs == 0L || (nowMs - lastManualRefreshAtMs) >= MANUAL_REFRESH_INTERVAL_MS
        }
        if (!hasExistingRoomRows) return true
        if (lastSuccessfulCloudReadAtMs == 0L) return true
        return (nowMs - lastSuccessfulCloudReadAtMs) >= APP_OPEN_REFRESH_INTERVAL_MS
    }

    private suspend fun seedRoomIfCompletelyEmpty(): List<IpoEntity> {
        val initialSeed = deduplicateCatalog(
            IpoSeedData.createInitialCatalog().filter { IpoFilingVerifier.isVerifiedFiledEntity(it) },
        ).filter { IpoFilingVerifier.isDisplayableEntity(it) }
        if (initialSeed.isNotEmpty()) {
            ipoDao.replaceCatalog(initialSeed, initialSeed.map { it.id })
        }
        return initialSeed
    }

    suspend fun refreshLiveSubscriptionsOnly(
        force: Boolean = true,
    ): SubscriptionRefreshResult = withContext(Dispatchers.IO) {
        val summary = syncLiveCatalog(forceManual = force)
        val hasCloudData = summary.activeSources.isNotEmpty()
        val sourceLabel = summary.activeSources
            .take(3)
            .joinToString(" • ")
            .ifBlank { "Firestore Cloud" }
        val statusMessage = when {
            summary.skippedByRefreshGuard -> "Recently synced • Try again in a moment"
            hasCloudData -> summary.syncedAtTime.ifBlank { "Live IPO data synced" }
            else -> "Couldn't refresh live subscription right now"
        }
        SubscriptionRefreshResult(
            updated = hasCloudData,
            syncedAtLabel = if (hasCloudData) summary.syncedAtTime else "",
            sourceLabel = sourceLabel,
            statusMessage = statusMessage,
            matchedQuotesCount = summary.updatedExistingCount + summary.discoveredLiveCount,
            hasLiveSourceData = hasCloudData,
            sourceStatuses = summary.subscriptionSourceStatuses,
        )
    }

    suspend fun refreshLiveSubscriptionForIpo(
        ipoId: String,
        force: Boolean = true,
    ): SubscriptionRefreshResult = withContext(Dispatchers.IO) {
        val summary = syncLiveCatalog(forceManual = force)
        val allExisting = ipoDao.getAllSnapshot()
        val cachedOverrides = adminOverrideRepository?.getCachedOverridesSnapshot().orEmpty()
        val targetFromBase = allExisting.firstOrNull { it.id == ipoId }
        val targetFromOverride = if (targetFromBase == null) {
            cachedOverrides.firstOrNull { it.targetIpoId == ipoId || it.id == ipoId }
                ?.let { IpoOverrideMerger.buildEntityFromOverride(it) }
        } else {
            null
        }
        val target = targetFromBase ?: targetFromOverride
        val hasCloudData = summary.activeSources.isNotEmpty()
        val sourceLabel = summary.activeSources
            .take(3)
            .joinToString(" • ")
            .ifBlank { "Firestore Cloud" }

        val message = when {
            summary.skippedByRefreshGuard && summary.syncedAtTime.isNotBlank() -> summary.syncedAtTime
            summary.skippedByRefreshGuard -> "Recently synced • Try again in a moment"
            hasCloudData && target != null -> summary.syncedAtTime.ifBlank { "Live data synced" }
            target != null && target.status == IpoStatus.UPCOMING ->
                "Bidding opens on ${target.openDate} • Live updates start at 10:00 AM IST"
            hasCloudData -> summary.syncedAtTime.ifBlank { "Live data synced" }
            else -> "Couldn't refresh right now"
        }

        SubscriptionRefreshResult(
            updated = hasCloudData,
            syncedAtLabel = if (hasCloudData || summary.skippedByRefreshGuard) summary.syncedAtTime else "",
            sourceLabel = sourceLabel,
            statusMessage = message,
            matchedQuotesCount = summary.updatedExistingCount + summary.discoveredLiveCount,
            hasLiveSourceData = hasCloudData || (summary.skippedByRefreshGuard && summary.dataBundleLastSuccessAtMs > 0L),
            sourceStatuses = summary.subscriptionSourceStatuses,
        )
    }

    internal suspend fun applySubscriptionSnapshotToDatabase(
        snapshot: LiveSubscriptionSnapshot,
    ): Int {
        if (snapshot.allQuotes.isEmpty()) return 0
        val existing = ipoDao.getAllSnapshot()
        val updatedEntities = mutableListOf<IpoEntity>()
        val existingIds = HashSet<String>(existing.size)
        for (entity in existing) {
            existingIds.add(entity.id)
            val match = liveSubscriptionRepository.findMatchingQuote(entity, snapshot.allQuotes)
            if (match != null) {
                updatedEntities.add(
                    liveSubscriptionRepository.applySubscriptionToEntity(
                        entity = entity,
                        quote = match,
                        syncTime = snapshot.syncedAtTime,
                        nowMs = snapshot.syncedAtMs,
                    ),
                )
            }
        }
        if (updatedEntities.isNotEmpty()) {
            ipoDao.insertAll(updatedEntities)
        }
        val customMatchedCount = applySubscriptionSnapshotToCustomOverrides(snapshot, existingIds)
        return updatedEntities.size + customMatchedCount
    }

    private suspend fun applySubscriptionSnapshotToCustomOverrides(
        snapshot: LiveSubscriptionSnapshot,
        existingBaseIds: Set<String>,
    ): Int {
        if (snapshot.allQuotes.isEmpty()) return 0
        val overrides = adminOverrideRepository?.getCachedOverridesSnapshot().orEmpty()
            .filter { it.published && !it.hidden }
        if (overrides.isEmpty()) return 0

        val matchedForCustom = mutableMapOf<String, Pair<LiveSubscriptionQuote, String>>()
        for (override in overrides) {
            val id = override.targetIpoId.ifBlank { override.id }
            if (id in existingBaseIds) continue
            val synthetic = IpoOverrideMerger.buildEntityFromOverride(override)
            val quote = liveSubscriptionRepository.findMatchingQuote(synthetic, snapshot.allQuotes)
            if (quote != null) {
                matchedForCustom[id] = quote to snapshot.syncedAtTime
            }
        }
        if (matchedForCustom.isNotEmpty()) {
            customIpoLiveSubscriptions.update { it + matchedForCustom }
        }
        return matchedForCustom.size
    }

    private fun deduplicateCatalog(items: List<IpoEntity>): List<IpoEntity> {
        val result = mutableListOf<IpoEntity>()
        val seenIds = HashSet<String>()
        for (item in items) {
            if (item.id in seenIds) continue
            val isDuplicateCompany = result.any { existing ->
                IpoFilingVerifier.areSameCompanyNames(
                    nameA = existing.companyName,
                    nameB = item.companyName,
                    boardA = existing.boardType,
                    boardB = item.boardType,
                )
            }
            if (!isDuplicateCompany) {
                seenIds.add(item.id)
                result.add(item)
            }
        }
        return result
    }

    suspend fun refreshMarketPulse(forceManual: Boolean = false): String =
        syncLiveCatalog(forceManual = forceManual).syncedAtTime

    suspend fun updateUserLots(id: String, lots: Int) {
        ipoDao.updateUserLots(id = id, lots = lots.coerceIn(1, 200))
    }

    companion object {
        const val APP_OPEN_REFRESH_INTERVAL_MS = 10L * 60L * 1000L
        const val MANUAL_REFRESH_INTERVAL_MS = 15L * 1000L
    }
}
