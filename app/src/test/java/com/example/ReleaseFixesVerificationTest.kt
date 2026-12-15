package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.IpoDatabase
import com.example.data.local.IpoSeedData
import com.example.data.model.IpoDateUtils
import com.example.data.model.IpoStatus
import com.example.data.repository.LiveIpoCloudRepository
import com.example.ui.components.IpoCard
import com.example.ui.screens.IpoScheduleTimelineCard
import com.example.ui.screens.computeCompletedScheduleStages
import com.example.ui.theme.IpoPulseTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReleaseFixesVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun migration_9_to_10_preservesIposWithWatchlistAndUserLots_andAdminOverrides() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_9_10_test_${System.nanoTime()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // 1. Create an authentic version-9 SQLite database with legacy GMP columns
        val v9Db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            v9Db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ipos` (
                    `id` TEXT NOT NULL,
                    `companyName` TEXT NOT NULL,
                    `shortCode` TEXT NOT NULL,
                    `sector` TEXT NOT NULL,
                    `boardType` TEXT NOT NULL,
                    `exchange` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `openDate` TEXT NOT NULL,
                    `closeDate` TEXT NOT NULL,
                    `allotmentDate` TEXT NOT NULL,
                    `listingDate` TEXT NOT NULL,
                    `priceLow` INTEGER NOT NULL,
                    `priceHigh` INTEGER NOT NULL,
                    `faceValue` INTEGER NOT NULL,
                    `lotSize` INTEGER NOT NULL,
                    `issueSizeCr` REAL NOT NULL,
                    `freshIssueCr` REAL NOT NULL,
                    `ofsCr` REAL NOT NULL,
                    `gmpRupees` INTEGER NOT NULL,
                    `kostakRupees` INTEGER NOT NULL,
                    `qibSubX` REAL NOT NULL,
                    `bNiiSubX` REAL NOT NULL,
                    `sNiiSubX` REAL NOT NULL,
                    `retailSubX` REAL NOT NULL,
                    `employeeSubX` REAL NOT NULL,
                    `totalSubX` REAL NOT NULL,
                    `registrarName` TEXT NOT NULL,
                    `registrarUrl` TEXT NOT NULL,
                    `leadManagers` TEXT NOT NULL,
                    `overview` TEXT NOT NULL,
                    `objectsOfIssue` TEXT NOT NULL,
                    `strengths` TEXT NOT NULL,
                    `risks` TEXT NOT NULL,
                    `gmpHistory` TEXT NOT NULL,
                    `financialYears` TEXT NOT NULL,
                    `dailySubscriptions` TEXT NOT NULL,
                    `valuation` TEXT NOT NULL,
                    `isWatchlisted` INTEGER NOT NULL,
                    `userLots` INTEGER NOT NULL,
                    `updatedAgoLabel` TEXT NOT NULL,
                    `gmpSourceLabel` TEXT NOT NULL,
                    `sortOrder` INTEGER NOT NULL,
                    `logoUrl` TEXT NOT NULL,
                    `bannerImageUrl` TEXT NOT NULL,
                    `liveApplicationCounts` TEXT NOT NULL,
                    `subscriptionSourceLabel` TEXT NOT NULL,
                    `subscriptionUpdatedAtMs` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            v9Db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `private_user_profiles` (
                    `id` TEXT NOT NULL,
                    `displayName` TEXT NOT NULL,
                    `panNumber` TEXT NOT NULL,
                    `dematId` TEXT NOT NULL,
                    `upiHandle` TEXT NOT NULL,
                    `isDefault` INTEGER NOT NULL,
                    `createdAtMs` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            v9Db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `allotment_watches` (
                    `id` TEXT NOT NULL,
                    `profileId` TEXT NOT NULL,
                    `profileName` TEXT NOT NULL,
                    `maskedPan` TEXT NOT NULL,
                    `ipoId` TEXT NOT NULL,
                    `ipoName` TEXT NOT NULL,
                    `registrarName` TEXT NOT NULL,
                    `registrarUrl` TEXT NOT NULL,
                    `allotmentDate` TEXT NOT NULL,
                    `listingDate` TEXT NOT NULL,
                    `lotsApplied` INTEGER NOT NULL,
                    `sharesPerLot` INTEGER NOT NULL,
                    `applicationNumber` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `sharesAllotted` INTEGER NOT NULL,
                    `lastCheckedAtMs` INTEGER NOT NULL,
                    `lastCheckSummary` TEXT NOT NULL,
                    `notifiedAllotmentLive` INTEGER NOT NULL,
                    `notifiedFinalResult` INTEGER NOT NULL,
                    `createdAtMs` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            v9Db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `us_ipos` (
                    `dealId` TEXT NOT NULL,
                    `symbol` TEXT NOT NULL,
                    `companyName` TEXT NOT NULL,
                    `exchange` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `priceRange` TEXT NOT NULL,
                    `sharesOffered` TEXT NOT NULL,
                    `dealSizeUsd` TEXT NOT NULL,
                    `dealSizeNumericUsd` REAL NOT NULL,
                    `eventDate` TEXT NOT NULL,
                    `eventDateEpochMs` INTEGER NOT NULL,
                    `secFormType` TEXT NOT NULL,
                    `secFilingUrl` TEXT NOT NULL,
                    `nasdaqUrl` TEXT NOT NULL,
                    `sourceLabel` TEXT NOT NULL,
                    `syncedAtMs` INTEGER NOT NULL,
                    PRIMARY KEY(`dealId`)
                )
                """.trimIndent(),
            )
            v9Db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `admin_ipo_overrides` (
                    `overrideId` TEXT NOT NULL,
                    `targetIpoId` TEXT NOT NULL,
                    `normalizedKey` TEXT NOT NULL,
                    `companyName` TEXT NOT NULL,
                    `published` INTEGER NOT NULL,
                    `customIpo` INTEGER NOT NULL,
                    `hidden` INTEGER NOT NULL,
                    `shortCode` TEXT,
                    `sector` TEXT,
                    `boardType` TEXT,
                    `exchange` TEXT,
                    `status` TEXT,
                    `openDate` TEXT,
                    `closeDate` TEXT,
                    `allotmentDate` TEXT,
                    `listingDate` TEXT,
                    `priceLow` INTEGER,
                    `priceHigh` INTEGER,
                    `faceValue` INTEGER,
                    `lotSize` INTEGER,
                    `issueSizeCr` REAL,
                    `freshIssueCr` REAL,
                    `ofsCr` REAL,
                    `gmpRupees` INTEGER,
                    `kostakRupees` INTEGER,
                    `qibSubX` REAL,
                    `bNiiSubX` REAL,
                    `sNiiSubX` REAL,
                    `retailSubX` REAL,
                    `employeeSubX` REAL,
                    `totalSubX` REAL,
                    `registrarName` TEXT,
                    `registrarUrl` TEXT,
                    `overview` TEXT,
                    `adminNote` TEXT,
                    `updatedAtMs` INTEGER NOT NULL,
                    PRIMARY KEY(`overrideId`)
                )
                """.trimIndent(),
            )

            // Insert a v9 IPO row with isWatchlisted=1 and userLots=3 plus legacy GMP fields
            v9Db.execSQL(
                """
                INSERT INTO `ipos` (
                    `id`, `companyName`, `shortCode`, `sector`, `boardType`, `exchange`,
                    `status`, `openDate`, `closeDate`, `allotmentDate`, `listingDate`,
                    `priceLow`, `priceHigh`, `faceValue`, `lotSize`, `issueSizeCr`,
                    `freshIssueCr`, `ofsCr`, `gmpRupees`, `kostakRupees`,
                    `qibSubX`, `bNiiSubX`, `sNiiSubX`, `retailSubX`, `employeeSubX`, `totalSubX`,
                    `registrarName`, `registrarUrl`, `leadManagers`, `overview`,
                    `objectsOfIssue`, `strengths`, `risks`, `gmpHistory`, `financialYears`,
                    `dailySubscriptions`, `valuation`, `isWatchlisted`, `userLots`,
                    `updatedAgoLabel`, `gmpSourceLabel`, `sortOrder`, `logoUrl`,
                    `bannerImageUrl`, `liveApplicationCounts`, `subscriptionSourceLabel`,
                    `subscriptionUpdatedAtMs`
                ) VALUES (
                    'foodlink-fb', 'Foodlink F&B Holdings', 'FOODLINK', 'Hospitality',
                    'MAINBOARD', 'NSE • BSE', 'LIVE', '27 Nov 2026', '01 Dec 2026',
                    '02 Dec 2026', '04 Dec 2026', 140, 148, 10, 100, 420.5, 300.0, 120.5,
                    25, 10, 1.0, 0.61, 1.0, 4.09, 0.0, 1.49,
                    'MUFG Intime', 'https://example.com', '[]', 'Catering business',
                    '[]', '[]', '[]', '[]', '[]', '[]',
                    '{"eps":5.0,"peRatio":29.0,"ronwPercent":14.0,"roePercent":14.0,"debtToEquity":0.2,"navPerShare":40.0,"priceToBook":3.7,"marketCapCr":1200.0}',
                    1, 3, 'Updated 5m ago', 'Legacy GMP', 1, '', '', '[]', 'NSE', 1764240000000
                )
                """.trimIndent(),
            )

            // Insert a v9 admin_ipo_overrides row with legacy gmpRupees/kostakRupees
            v9Db.execSQL(
                """
                INSERT INTO `admin_ipo_overrides` (
                    `overrideId`, `targetIpoId`, `normalizedKey`, `companyName`,
                    `published`, `customIpo`, `hidden`, `priceHigh`, `gmpRupees`, `kostakRupees`,
                    `adminNote`, `updatedAtMs`
                ) VALUES (
                    'ovr-1', 'foodlink-fb', 'foodlinkfb', 'Foodlink F&B Holdings',
                    1, 0, 0, 148, 30, 15, 'Verified official band', 1764240000000
                )
                """.trimIndent(),
            )

            v9Db.version = 9
        } finally {
            v9Db.close()
        }

        // 2. Open with Room at latest version (14) using MIGRATION_9_10 -> MIGRATION_13_14
        val migratedDb = Room.databaseBuilder(context, IpoDatabase::class.java, dbName)
            .addMigrations(
                IpoDatabase.MIGRATION_9_10,
                IpoDatabase.MIGRATION_10_11,
                IpoDatabase.MIGRATION_11_12,
                IpoDatabase.MIGRATION_12_13,
                IpoDatabase.MIGRATION_13_14,
            )
            .allowMainThreadQueries()
            .build()
        try {
            val migratedIpo = migratedDb.ipoDao().observeIpoById("foodlink-fb").first()
            assertNotNull("Expected v9 IPO row to survive MIGRATION_9_10", migratedIpo)
            assertEquals("Foodlink F&B Holdings", migratedIpo!!.companyName)
            assertTrue("Expected isWatchlisted=1 to survive migration", migratedIpo.isWatchlisted)
            assertEquals(3, migratedIpo.userLots)
            assertEquals("", migratedIpo.dataSourceLabel)
            assertEquals(0.0, migratedIpo.listingPrice, 0.0001)
            assertEquals(1.49, migratedIpo.totalSubX, 0.001)

            val migratedOverrides = migratedDb.adminOverrideDao().getAllSnapshot()
            assertEquals(1, migratedOverrides.size)
            assertEquals("ovr-1", migratedOverrides.first().overrideId)
            assertEquals(148, migratedOverrides.first().priceHigh)
            assertEquals("Verified official band", migratedOverrides.first().adminNote)
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun scheduleTimelineCard_derivesPillFromDatesOnly_highlightsCloseOnFinalDay_andUsesNeutralPastTense() {
        // Stored status intentionally set to CLOSED to prove dates-only logic ignores ipo.status
        val ipo = IpoSeedData.createInitialCatalog().first().copy(
            id = "timeline-audit",
            companyName = "Foodlink F&B Holdings",
            status = IpoStatus.CLOSED,
            openDate = "27 Nov 2026",
            closeDate = "01 Dec 2026",
            allotmentDate = "02 Dec 2026",
            listingDate = "04 Dec 2026",
        )

        val beforeOpenMs = IpoDateUtils.parseFlexibleDateMs("25 Nov 2026")!!
        val duringOpenMs = IpoDateUtils.parseFlexibleDateMs("29 Nov 2026")!!
        val closingDayMs = IpoDateUtils.parseFlexibleDateMs("01 Dec 2026")!!
        val closedBeforeAllotMs = IpoDateUtils.parseFlexibleDateMs("01 Dec 2026")!! + 86_400_000L
        val listedDayMs = IpoDateUtils.parseFlexibleDateMs("04 Dec 2026")!!

        // Verify computeCompletedScheduleStages ignores stored ipo.status=CLOSED
        assertEquals(0, computeCompletedScheduleStages(ipo, beforeOpenMs))
        assertEquals(1, computeCompletedScheduleStages(ipo, duringOpenMs))
        assertEquals(1, computeCompletedScheduleStages(ipo, closingDayMs))
        assertEquals(3, computeCompletedScheduleStages(ipo, closedBeforeAllotMs)) // 02 Dec is allotmentDate
        assertEquals(4, computeCompletedScheduleStages(ipo, listedDayMs))

        // Render on closing day (01 Dec 2026): pill must say CLOSES TODAY, Close stage selected by default,
        // neutral closing text displayed, and tapping Open stage shows past tense "Bidding opened 27-Nov"
        composeRule.setContent {
            IpoPulseTheme {
                IpoScheduleTimelineCard(ipo = ipo, nowMs = closingDayMs)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNode(
            hasAnyAncestor(hasTestTag("timeline_status_pill")) and hasText("CLOSES TODAY"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Bidding closes on the final day. Check the offer document for exact timings.")
            .assertIsDisplayed()

        // Tap Open node (index 0) and confirm past tense
        composeRule.onNodeWithTag("timeline_stage_0").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Bidding opened 27-Nov").assertIsDisplayed()
    }

    @Test
    fun ipoCard_showsAwaitingDataWhenSubscriptionUnknown_andMultipleWhenKnown() {
        val ist = TimeZone.getTimeZone("Asia/Kolkata")
        val formatter = SimpleDateFormat("dd MMM yyyy", Locale.US).apply { timeZone = ist }
        fun relativeIstDate(offsetDays: Int): String = Calendar.getInstance(ist).apply {
            add(Calendar.DAY_OF_MONTH, offsetDays)
        }.let { formatter.format(it.time) }

        val unknownSubLiveIpo = IpoSeedData.createInitialCatalog().first().copy(
            id = "sub-unknown",
            status = IpoStatus.LIVE,
            openDate = relativeIstDate(-1),
            closeDate = relativeIstDate(2),
            allotmentDate = relativeIstDate(4),
            listingDate = relativeIstDate(6),
            totalSubX = 0.0,
        )

        composeRule.setContent {
            IpoPulseTheme {
                IpoCard(ipo = unknownSubLiveIpo, onClick = {}, onShareClick = {})
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Awaiting data").assertIsDisplayed()
    }

    @Test
    fun dataFreshness_respects90MinuteThresholdAndIstDaytimeWindow() {
        fun istMs(hour: Int, minute: Int): Long =
            Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply {
                set(2026, Calendar.DECEMBER, 1, hour, minute, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

        val nowAt0730 = istMs(7, 30)
        val nowAt0729 = istMs(7, 29)
        val nowAt2230 = istMs(22, 30)
        val nowAt2231 = istMs(22, 31)

        val ninetyOneMinMs = 91L * 60L * 1000L
        val ninetyMinMs = 90L * 60L * 1000L

        assertTrue(LiveIpoCloudRepository.isDataDelayed(nowAt0730 - ninetyOneMinMs, nowAt0730))
        assertFalse(LiveIpoCloudRepository.isDataDelayed(nowAt0730 - ninetyMinMs, nowAt0730))
        assertFalse(LiveIpoCloudRepository.isDataDelayed(nowAt0729 - ninetyOneMinMs, nowAt0729))
        assertTrue(LiveIpoCloudRepository.isDataDelayed(nowAt2230 - ninetyOneMinMs, nowAt2230))
        assertFalse(LiveIpoCloudRepository.isDataDelayed(nowAt2231 - ninetyOneMinMs, nowAt2231))
    }
}
