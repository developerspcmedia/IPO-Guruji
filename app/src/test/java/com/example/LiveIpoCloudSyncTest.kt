package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import com.example.data.local.IpoDatabase
import com.example.data.local.IpoSeedData
import com.example.data.model.BoardType
import com.example.data.model.IpoOverrideDocument
import com.example.data.model.IpoOverrideMerger
import com.example.data.model.IpoStatus
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AdminOverrideRepository
import com.example.data.repository.CatalogSyncSummary
import com.example.data.repository.CloudIpoBundleSnapshot
import com.example.data.repository.IpoRepository
import com.example.data.repository.LiveIpoCloudRepository
import com.example.ui.screens.IpoBoardScreen
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.IpoBoardUiState
import com.example.ui.viewmodel.IpoBoardViewModel
import com.google.firebase.Timestamp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Date
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LiveIpoCloudSyncTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `document mapping maps ipo_live_bundle official fields and ignores legacy GMP fields`() {
        val lastSuccessMs = 1_764_225_000_000L // 2025-11-27T06:30:00Z
        val nowMs = lastSuccessMs + 15L * 60L * 1000L // 15 minutes later

        val rawDoc: Map<String, Any?> = mapOf(
            "version" to 1,
            "lastSuccessAt" to Timestamp(Date(lastSuccessMs)),
            "sourcesOk" to listOf("chittorgarh", "investorgain", "nse"),
            "sourcesFailed" to listOf("ipowatch"),
            "ipos" to listOf(
                mapOf(
                    "id" to "orion-semiconductors-mainboard",
                    "companyName" to "Orion Semiconductors Ltd",
                    "normalizedKey" to "orionsemiconductors",
                    "boardType" to "MAINBOARD",
                    "status" to "LIVE",
                    "openDate" to "25 Nov 2026",
                    "closeDate" to "27 Nov 2026",
                    "allotmentDate" to "28 Nov 2026",
                    "listingDate" to "02 Dec 2026",
                    "priceLow" to 240L,
                    "priceHigh" to 255L,
                    "lotSize" to 58L,
                    "issueSizeCr" to 1250.5,
                    // Legacy GMP fields present in older documents must be silently ignored
                    "gmpRupees" to 68L,
                    "gmpPercent" to 26.7,
                    "gmpUpdatedAtMs" to lastSuccessMs,
                    "qibSubX" to 14.2,
                    "bNiiSubX" to 22.8,
                    "sNiiSubX" to 16.4,
                    "retailSubX" to 9.75,
                    "employeeSubX" to 3.1,
                    "totalSubX" to 13.45,
                    "subUpdatedAtMs" to lastSuccessMs,
                    "registrarName" to "KFin Technologies Ltd",
                    "registrarUrl" to "https://ris.kfintech.com/ipostatus/",
                    "sources" to listOf("nse", "chittorgarh", "investorgain"),
                ),
                mapOf(
                    "id" to "nova-precision-sme",
                    "companyName" to "Nova Precision Tools Ltd",
                    "normalizedKey" to "novaprecisiontools",
                    "boardType" to "SME",
                    "status" to "UPCOMING",
                    "openDate" to "04 Dec 2026",
                    "closeDate" to "06 Dec 2026",
                    "allotmentDate" to "",
                    "listingDate" to "11 Dec 2026",
                    "priceLow" to 110,
                    "priceHigh" to 116,
                    "lotSize" to 1200,
                    "issueSizeCr" to 42.0,
                    "qibSubX" to 0.0,
                    "bNiiSubX" to 0.0,
                    "sNiiSubX" to 0.0,
                    "retailSubX" to 0.0,
                    "employeeSubX" to 0.0,
                    "totalSubX" to 0.0,
                    "subUpdatedAtMs" to 0L,
                    "registrarName" to "Bigshare Services",
                    "registrarUrl" to "https://ipo.bigshareonline.com/IPO_Status.html",
                    "sources" to listOf("chittorgarh"),
                ),
            ),
        )

        val snapshot = LiveIpoCloudRepository.mapDocumentData(
            data = rawDoc,
            isFromCache = false,
            nowMs = nowMs,
        )

        assertTrue(snapshot.documentExists)
        assertFalse(snapshot.isFromCache)
        assertEquals(lastSuccessMs, snapshot.lastSuccessAtMs)
        assertEquals(listOf("chittorgarh", "investorgain", "nse"), snapshot.sourcesOk)
        assertEquals(listOf("ipowatch"), snapshot.sourcesFailed)
        assertEquals(2, snapshot.ipos.size)

        val mainboard = snapshot.ipos[0]
        assertEquals("orion-semiconductors-mainboard", mainboard.id)
        assertEquals("Orion Semiconductors Ltd", mainboard.companyName)
        assertEquals(BoardType.MAINBOARD, mainboard.boardType)
        assertEquals(IpoStatus.LIVE, mainboard.status)
        assertEquals("25 Nov 2026", mainboard.openDate)
        assertEquals("27 Nov 2026", mainboard.closeDate)
        assertEquals("28 Nov 2026", mainboard.allotmentDate)
        assertEquals("02 Dec 2026", mainboard.listingDate)
        assertEquals(240, mainboard.priceLow)
        assertEquals(255, mainboard.priceHigh)
        assertEquals(58, mainboard.lotSize)
        assertEquals(1250.5, mainboard.issueSizeCr, 0.001)
        assertEquals(14.2, mainboard.qibSubX, 0.001)
        assertEquals(22.8, mainboard.bNiiSubX, 0.001)
        assertEquals(16.4, mainboard.sNiiSubX, 0.001)
        assertEquals(9.75, mainboard.retailSubX, 0.001)
        assertEquals(3.1, mainboard.employeeSubX, 0.001)
        assertEquals(13.45, mainboard.totalSubX, 0.001)
        assertEquals("KFin Technologies Ltd", mainboard.registrarName)
        assertEquals("https://ris.kfintech.com/ipostatus/", mainboard.registrarUrl)
        assertEquals("Last updated 15 min ago", mainboard.updatedAgoLabel)

        val sme = snapshot.ipos[1]
        assertEquals(BoardType.SME, sme.boardType)
        assertEquals(IpoStatus.UPCOMING, sme.status)
        assertEquals("TBA", sme.allotmentDate)
        assertEquals("Last updated 15 min ago", sme.updatedAgoLabel)
    }

    @Test
    fun `empty snapshot and empty cache snapshot do not wipe Room and userLots and watch state are preserved`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, IpoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.ipoDao()
            val existingRow = IpoSeedData.createInitialCatalog().first().copy(
                id = "orion-semiconductors-mainboard",
                companyName = "Orion Semiconductors Ltd",
                boardType = BoardType.MAINBOARD,
                userLots = 7,
                isWatchlisted = true,
            )
            dao.replaceCatalog(listOf(existingRow), listOf(existingRow.id))

            val repo = IpoRepository(
                ipoDao = dao,
                liveIpoCloudRepository = LiveIpoCloudRepository(db = null),
            )

            // 1. Empty snapshot (not from cache) must NOT wipe Room
            repo.applyCloudBundleToDatabase(
                snapshot = CloudIpoBundleSnapshot(
                    ipos = emptyList(),
                    lastSuccessAtMs = 0L,
                    sourcesOk = emptyList(),
                    sourcesFailed = emptyList(),
                    isFromCache = false,
                    documentExists = true,
                ),
                nowMs = 1_764_225_000_000L,
            )
            assertEquals(1, dao.getAllSnapshot().size)
            assertEquals(7, dao.getAllSnapshot().first().userLots)
            assertTrue(dao.getAllSnapshot().first().isWatchlisted)

            // 2. Empty fromCache snapshot must NOT wipe Room
            repo.applyCloudBundleToDatabase(
                snapshot = CloudIpoBundleSnapshot(
                    ipos = emptyList(),
                    lastSuccessAtMs = 0L,
                    sourcesOk = emptyList(),
                    sourcesFailed = emptyList(),
                    isFromCache = true,
                    documentExists = false,
                ),
                nowMs = 1_764_225_600_000L,
            )
            assertEquals(1, dao.getAllSnapshot().size)

            // 3. Valid cloud snapshot updates fields while preserving userLots and isWatchlisted
            val bundleTime = 1_764_225_000_000L
            val incomingEntity = existingRow.copy(
                priceHigh = 290,
                totalSubX = 18.4,
                userLots = 1, // default from cloud
                isWatchlisted = false, // default from cloud
            )
            repo.applyCloudBundleToDatabase(
                snapshot = CloudIpoBundleSnapshot(
                    ipos = listOf(incomingEntity),
                    lastSuccessAtMs = bundleTime,
                    sourcesOk = listOf("nse", "investorgain"),
                    sourcesFailed = emptyList(),
                    isFromCache = false,
                    documentExists = true,
                ),
                nowMs = bundleTime + 5L * 60L * 1000L,
            )

            val saved = dao.getAllSnapshot().single()
            assertEquals(290, saved.priceHigh)
            assertEquals(18.4, saved.totalSubX, 0.001)
            assertEquals(7, saved.userLots)
            assertTrue(saved.isWatchlisted)
            assertEquals("Last updated 5 min ago", saved.updatedAgoLabel)

            // 4. Admin overrides still win over cloud values
            val override = IpoOverrideDocument(
                id = saved.id,
                targetIpoId = saved.id,
                companyName = saved.companyName,
                priceHigh = 310,
                published = true,
            )
            val merged = IpoOverrideMerger.applyOverridesToCatalog(listOf(saved), listOf(override))
            assertEquals(310, merged.single().priceHigh)
        } finally {
            db.close()
        }
    }

    @Test
    fun `10-minute app-open refresh guard and 15-second manual throttle limit Firestore reads`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, IpoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            var nowMs = 1_764_225_000_000L
            val fetchCount = AtomicInteger(0)

            val sampleEntity = IpoSeedData.createInitialCatalog().first().copy(
                id = "alpha-cloud-mainboard",
                companyName = "Alpha Cloud Tech Ltd",
                boardType = BoardType.MAINBOARD,
            )
            val fakeCloudRepo = LiveIpoCloudRepository(
                db = null,
                clockMs = { nowMs },
                fetchOverride = {
                    val count = fetchCount.incrementAndGet()
                    CloudIpoBundleSnapshot(
                        ipos = listOf(sampleEntity.copy(totalSubX = 2.0 + count)),
                        lastSuccessAtMs = nowMs - 2L * 60L * 1000L,
                        sourcesOk = listOf("chittorgarh"),
                        sourcesFailed = emptyList(),
                        isFromCache = false,
                        documentExists = true,
                    )
                },
            )

            val repo = IpoRepository(
                ipoDao = db.ipoDao(),
                liveIpoCloudRepository = fakeCloudRepo,
                clockMs = { nowMs },
            )

            // First app-open sync fetches from Firestore
            val first = repo.syncLiveCatalog(forceManual = false)
            assertFalse(first.skippedByRefreshGuard)
            assertEquals(1, fetchCount.get())

            // App-open sync 5 minutes later MUST be skipped (within 10-minute guard)
            nowMs += 5L * 60L * 1000L
            val withinGuard = repo.syncLiveCatalog(forceManual = false)
            assertTrue(withinGuard.skippedByRefreshGuard)
            assertEquals(1, fetchCount.get())

            // App-open sync after >10 minutes (at +11 min total) fetches again
            nowMs += 6L * 60L * 1000L
            val afterTenMin = repo.syncLiveCatalog(forceManual = false)
            assertFalse(afterTenMin.skippedByRefreshGuard)
            assertEquals(2, fetchCount.get())

            // Manual refresh works immediately (first manual pull)
            val firstManual = repo.syncLiveCatalog(forceManual = true)
            assertFalse(firstManual.skippedByRefreshGuard)
            assertEquals(3, fetchCount.get())

            // Second manual refresh 10 seconds later MUST be throttled (15-second manual limit)
            nowMs += 10_000L
            val throttledManual = repo.syncLiveCatalog(forceManual = true)
            assertTrue(throttledManual.skippedByRefreshGuard)
            assertEquals(3, fetchCount.get())

            // Manual refresh after >15 seconds succeeds
            nowMs += 6_000L
            val allowedManual = repo.syncLiveCatalog(forceManual = true)
            assertFalse(allowedManual.skippedByRefreshGuard)
            assertEquals(4, fetchCount.get())
        } finally {
            db.close()
        }
    }

    @Test
    fun `syncLiveCatalog skips ipo_overrides fetch when lastSuccessAtMs is unchanged and cache is populated`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, IpoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            var nowMs = 1_764_225_000_000L
            var bundleTimestampMs = 1_764_224_000_000L
            val bundleFetches = AtomicInteger(0)
            val overrideFetches = AtomicInteger(0)

            val sampleEntity = IpoSeedData.createInitialCatalog().first().copy(
                id = "beta-cloud-mainboard",
                companyName = "Beta Cloud Tech Ltd",
                boardType = BoardType.MAINBOARD,
            )
            val sampleOverride = IpoOverrideDocument(
                id = sampleEntity.id,
                targetIpoId = sampleEntity.id,
                companyName = sampleEntity.companyName,
                priceHigh = 320,
                published = true,
            )

            val fakeCloudRepo = LiveIpoCloudRepository(
                db = null,
                clockMs = { nowMs },
                fetchOverride = {
                    bundleFetches.incrementAndGet()
                    CloudIpoBundleSnapshot(
                        ipos = listOf(sampleEntity),
                        lastSuccessAtMs = bundleTimestampMs,
                        sourcesOk = listOf("chittorgarh"),
                        sourcesFailed = emptyList(),
                        isFromCache = false,
                        documentExists = true,
                    )
                },
            )
            val fakeOverrideRepo = AdminOverrideRepository(
                db = null,
                overrideDao = db.adminOverrideDao(),
                fetchCloudOverride = {
                    overrideFetches.incrementAndGet()
                    listOf(sampleOverride)
                },
            )
            val repo = IpoRepository(
                ipoDao = db.ipoDao(),
                adminOverrideRepository = fakeOverrideRepo,
                liveIpoCloudRepository = fakeCloudRepo,
                clockMs = { nowMs },
            )

            // 1. Initial sync with empty override cache fetches both bundle and overrides
            repo.syncLiveCatalog(forceManual = false)
            assertEquals(1, bundleFetches.get())
            assertEquals(1, overrideFetches.get())

            // 2. After 11 minutes, unchanged bundle timestamp + populated cache skips ipo_overrides fetch
            nowMs += 11L * 60L * 1000L
            repo.syncLiveCatalog(forceManual = false)
            assertEquals(2, bundleFetches.get())
            assertEquals(1, overrideFetches.get())

            // 3. When WordPress pushes a newer lastSuccessAtMs, ipo_overrides is fetched again
            nowMs += 11L * 60L * 1000L
            bundleTimestampMs += 60_000L
            repo.syncLiveCatalog(forceManual = false)
            assertEquals(3, bundleFetches.get())
            assertEquals(2, overrideFetches.get())

            // 4. Manual pull-to-refresh always refreshes ipo_overrides even if bundle timestamp is unchanged
            nowMs += 20_000L
            repo.syncLiveCatalog(forceManual = true)
            assertEquals(4, bundleFetches.get())
            assertEquals(3, overrideFetches.get())
        } finally {
            db.close()
        }
    }

    @Test
    fun `parseBundleItem parses rich fallback fields, SME niiSubX, and allows NSE in RHP overview while blocking GMP`() {
        val smeItem = LiveIpoCloudRepository.parseBundleItem(
            item = mapOf(
                "id" to "apex-sme-ipo",
                "companyName" to "Apex Precision SME Ltd",
                "nseSymbol" to "APEXPRE",
                "boardType" to "SME",
                "exchange" to "NSE Emerge",
                "sector" to "Precision Engineering",
                "status" to "LIVE",
                "qibSubX" to 4.2,
                "bNiiSubX" to 0.0,
                "sNiiSubX" to 0.0,
                "niiSubX" to 18.75,
                "retailSubX" to 9.5,
                "totalSubX" to 11.4,
                "leadManagers" to listOf("Hem Securities Ltd"),
                "strengths" to listOf("Strong order book"),
                "risks" to listOf("Client concentration"),
                "valuation" to mapOf(
                    "eps" to 8.5,
                    "peRatio" to 14.2,
                    "ronwPercent" to 21.0,
                    "roePercent" to 19.5,
                    "debtToEquity" to 0.35,
                    "navPerShare" to 42.0,
                    "priceToBook" to 2.9,
                    "marketCapCr" to 185.0,
                ),
                "financialYears" to listOf(
                    mapOf(
                        "fiscalYear" to "FY25",
                        "assetsCr" to 90.0,
                        "revenueCr" to 120.5,
                        "ebitdaCr" to 24.0,
                        "patCr" to 14.2,
                        "netWorthCr" to 55.0,
                        "totalDebtCr" to 18.0,
                    ),
                ),
                "businessOverview" to "Apex Precision manufactures CNC components and seeks listing on NSE and BSE.",
                "objectsOfIssue" to listOf(
                    "Listing on NSE and BSE to enhance corporate visibility",
                    "Expected grey market premium tracking",
                ),
            ),
        )!!

        assertEquals("APEXPRE", smeItem.shortCode)
        assertEquals("NSE Emerge", smeItem.exchange)
        assertEquals("Precision Engineering", smeItem.sector)
        assertEquals(18.75, smeItem.niiCombinedSubX, 0.001)
        assertTrue(smeItem.hasSubscriptionData)
        assertEquals(listOf("Hem Securities Ltd"), smeItem.leadManagers)
        assertEquals(listOf("Strong order book"), smeItem.strengths)
        assertEquals(listOf("Client concentration"), smeItem.risks)
        assertEquals(8.5, smeItem.valuation.eps, 0.001)
        assertEquals(185.0, smeItem.valuation.marketCapCr, 0.001)
        assertEquals(1, smeItem.financialYears.size)
        assertEquals("FY25", smeItem.financialYears[0].fiscalYear)
        assertEquals(120.5, smeItem.financialYears[0].revenueCr, 0.001)
        assertTrue(smeItem.overview.contains("listing on NSE and BSE"))
        assertEquals(listOf("Listing on NSE and BSE to enhance corporate visibility"), smeItem.objectsOfIssue)
        assertEquals("Chittorgarh", LiveIpoCloudRepository.formatSourceDisplayName("chittorgarh"))
        assertTrue(LiveIpoCloudRepository.isDisallowedOverviewText("GMP is running high today"))
        assertTrue(LiveIpoCloudRepository.isDisallowedOverviewText("Tracked via InvestorGain"))
        assertFalse(LiveIpoCloudRepository.isDisallowedOverviewText("Company plans listing on NSE and BSE."))
    }

    @Test
    fun `delayed data notice appears only when lastSuccessAt is older than 90 min during 0730 to 2230 IST`() {
        // 14:00 IST (within 07:30–22:30 IST)
        val daytimeIstNowMs = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Kolkata")).apply {
            set(2026, java.util.Calendar.NOVEMBER, 27, 14, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        // 03:00 IST (outside 07:30–22:30 IST)
        val overnightIstNowMs = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Kolkata")).apply {
            set(2026, java.util.Calendar.NOVEMBER, 27, 3, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val fifteenMinAgo = daytimeIstNowMs - 15L * 60L * 1000L
        val eightyFiveMinAgo = daytimeIstNowMs - 85L * 60L * 1000L
        val twoHoursAgo = daytimeIstNowMs - 2L * 60L * 60L * 1000L
        val overnightFourHoursAgo = overnightIstNowMs - 4L * 60L * 60L * 1000L

        assertEquals("Last updated 15 min ago", LiveIpoCloudRepository.formatUpdatedAgoLabel(fifteenMinAgo, daytimeIstNowMs))
        assertFalse(LiveIpoCloudRepository.isDataDelayed(fifteenMinAgo, daytimeIstNowMs))
        assertFalse(LiveIpoCloudRepository.isDataDelayed(eightyFiveMinAgo, daytimeIstNowMs))
        assertTrue(LiveIpoCloudRepository.isDataDelayed(twoHoursAgo, daytimeIstNowMs))
        assertFalse(LiveIpoCloudRepository.isDataDelayed(overnightFourHoursAgo, overnightIstNowMs))
        assertEquals("Last updated 2 hr ago", LiveIpoCloudRepository.formatUpdatedAgoLabel(twoHoursAgo, daytimeIstNowMs))

        // Verify ViewModel sets delayed flag properly from CatalogSyncSummary
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, IpoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val vmStore = androidx.lifecycle.ViewModelStore()
        try {
            val vm = androidx.lifecycle.ViewModelProvider(
                vmStore,
                object : androidx.lifecycle.ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                        return IpoBoardViewModel(
                            ipoRepository = IpoRepository(ipoDao = db.ipoDao()),
                            preferencesRepository = UserPreferencesRepository(context),
                            clockMs = { daytimeIstNowMs },
                        ) as T
                    }
                },
            )[IpoBoardViewModel::class.java]
            vm.applyCatalogSyncSummary(
                syncSummary = CatalogSyncSummary(
                    syncedAtTime = "Last updated 15 min ago",
                    updatedExistingCount = 3,
                    discoveredLiveCount = 0,
                    activeSources = listOf("chittorgarh"),
                    isLiveFromNetwork = true,
                    dataBundleLastSuccessAtMs = fifteenMinAgo,
                ),
                manualTap = false,
            )
            assertEquals("Last updated 15 min ago", vm.currentLastSyncedLabelForTest())
            assertFalse(vm.currentIsDataDelayedForTest())

            vm.applyCatalogSyncSummary(
                syncSummary = CatalogSyncSummary(
                    syncedAtTime = "Last updated 2 hr ago",
                    updatedExistingCount = 3,
                    discoveredLiveCount = 0,
                    activeSources = listOf("chittorgarh"),
                    isLiveFromNetwork = true,
                    dataBundleLastSuccessAtMs = twoHoursAgo,
                ),
                manualTap = false,
            )
            assertEquals("Last updated 2 hr ago", vm.currentLastSyncedLabelForTest())
            assertTrue(vm.currentIsDataDelayedForTest())
        } finally {
            vmStore.clear()
            db.close()
        }
    }

    @Test
    fun `IpoBoardScreen renders delayed data notice only when isDataDelayed is true`() {
        val sampleIpos = IpoSeedData.createInitialCatalog().take(2)
        val delayedState = androidx.compose.runtime.mutableStateOf(
            IpoBoardUiState(
                allIpos = sampleIpos,
                filteredIpos = sampleIpos,
                lastSyncedLabel = "Data updated 12 min ago",
                isDataDelayed = false,
                isLoading = false,
            ),
        )

        composeRule.setContent {
            IpoPulseTheme {
                IpoBoardScreen(
                    uiState = delayedState.value,
                    onSelectBoardFilter = {},
                    onSelectTimelineTab = {},
                    onSelectStatusFilter = {},
                    onSearchQueryChange = {},
                    onToggleSearch = {},
                    onRefresh = {},
                    onRefreshCatalog = {},
                    onOpenRadar = {},
                    onOpenSettings = {},
                    onIpoClick = {},
                    onAdImpression = {},
                )
            }
        }

        composeRule.onNodeWithText("Data updated 12 min ago").assertIsDisplayed()
        composeRule.onNodeWithTag("delayed_data_notice").assertDoesNotExist()

        composeRule.runOnUiThread {
            delayedState.value = delayedState.value.copy(
                lastSyncedLabel = "Data updated 4 hr ago",
                isDataDelayed = true,
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Data updated 4 hr ago").assertIsDisplayed()
        composeRule.onNodeWithTag("delayed_data_notice").assertIsDisplayed()
        composeRule.onNodeWithText("Data may be delayed").assertIsDisplayed()
    }

    @Test
    fun `cloud IPOs never default to BSE logo and resolve company logos or crisp monogram initials`() {
        val snapshot = LiveIpoCloudRepository.mapDocumentData(
            data = mapOf(
                "lastSuccessAt" to "2026-12-02T05:00:00Z",
                "sourcesOk" to listOf("investorgain"),
                "sourcesFailed" to emptyList<String>(),
                "ipos" to listOf(
                    mapOf(
                        "id" to "matangi-rubber-mainboard",
                        "companyName" to "Matangi Rubber Limited",
                        "boardType" to "MAINBOARD",
                        "status" to "LIVE",
                    ),
                    mapOf(
                        "id" to "phonepe-mainboard",
                        "companyName" to "PhonePe Limited",
                        "boardType" to "MAINBOARD",
                        "status" to "UPCOMING",
                    ),
                    mapOf(
                        "id" to "custom-logo-ipo",
                        "companyName" to "Custom Brand Tech",
                        "boardType" to "SME",
                        "status" to "LIVE",
                        "logoUrl" to "https://example.com/custom-logo.png",
                    ),
                    mapOf(
                        "id" to "legacy-bse-logo-ipo",
                        "companyName" to "Legacy Cached Corp",
                        "boardType" to "MAINBOARD",
                        "status" to "LIVE",
                        "logoUrl" to "https://commons.wikimedia.org/wiki/Special:FilePath/Bombay_Stock_Exchange_logo.svg",
                        "bannerImageUrl" to "https://commons.wikimedia.org/wiki/Special:FilePath/Bombay_Stock_Exchange.jpg?width=900",
                    ),
                ),
            ),
            isFromCache = false,
        )

        val matangi = snapshot.ipos.first { it.id == "matangi-rubber-mainboard" }
        assertEquals("", matangi.logoUrl)
        assertEquals("", matangi.bannerImageUrl)

        val phonePe = snapshot.ipos.first { it.id == "phonepe-mainboard" }
        assertTrue(phonePe.logoUrl.contains("PhonePe_Logo.svg"))

        val custom = snapshot.ipos.first { it.id == "custom-logo-ipo" }
        assertEquals("https://example.com/custom-logo.png", custom.logoUrl)

        val legacyBse = snapshot.ipos.first { it.id == "legacy-bse-logo-ipo" }
        assertEquals("", legacyBse.logoUrl)
        assertEquals("", legacyBse.bannerImageUrl)

        assertTrue(
            com.example.ui.components.isGenericExchangePlaceholderLogo(
                "https://commons.wikimedia.org/wiki/Special:FilePath/Bombay_Stock_Exchange_logo.svg",
            ),
        )
        assertFalse(
            com.example.ui.components.isGenericExchangePlaceholderLogo(
                "https://commons.wikimedia.org/wiki/Special:FilePath/PhonePe_Logo.svg",
            ),
        )
        assertEquals(
            "MR",
            com.example.ui.components.buildCompanyMonogramInitials("Matangi Rubber Limited", "MATANGIRUB"),
        )
        assertEquals(
            "FF",
            com.example.ui.components.buildCompanyMonogramInitials("Foodlink F&B Holdings", "FOODLINKFB"),
        )
        assertEquals(
            "ZE",
            com.example.ui.components.buildCompanyMonogramInitials("Zepto", "ZEPTO"),
        )
    }
}
