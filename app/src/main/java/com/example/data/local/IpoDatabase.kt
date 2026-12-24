package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.AllotmentWatchEntity
import com.example.data.model.CachedAdminOverrideEntity
import com.example.data.model.IpoEntity
import com.example.data.model.PrivateUserProfileEntity
import com.example.data.model.UsIpoEntity
import com.example.security.CryptoBox

@Database(
    entities = [
        IpoEntity::class,
        PrivateUserProfileEntity::class,
        AllotmentWatchEntity::class,
        UsIpoEntity::class,
        CachedAdminOverrideEntity::class,
    ],
    version = 16,
    exportSchema = false,
)
@TypeConverters(IpoTypeConverters::class)
abstract class IpoDatabase : RoomDatabase() {
    abstract fun ipoDao(): IpoDao
    abstract fun allotmentDao(): AllotmentDao
    abstract fun usIpoDao(): UsIpoDao
    abstract fun adminOverrideDao(): AdminOverrideDao

    companion object {
        @Volatile
        private var INSTANCE: IpoDatabase? = null

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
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
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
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
            }
        }

        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `ipos` ADD COLUMN `liveApplicationCounts` TEXT NOT NULL DEFAULT '[]'",
                )
                db.execSQL(
                    "ALTER TABLE `ipos` ADD COLUMN `subscriptionSourceLabel` TEXT NOT NULL DEFAULT ''",
                )
            }
        }

        val MIGRATION_7_8: Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val updates = mutableListOf<Array<Any>>()
                db.query(
                    "SELECT `id`, `panNumber`, `dematId`, `upiHandle` FROM `private_user_profiles`",
                ).use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow("id")
                    val panIdx = cursor.getColumnIndexOrThrow("panNumber")
                    val dematIdx = cursor.getColumnIndexOrThrow("dematId")
                    val upiIdx = cursor.getColumnIndexOrThrow("upiHandle")
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(idIdx)
                        val pan = cursor.getString(panIdx).orEmpty()
                        val demat = cursor.getString(dematIdx).orEmpty()
                        val upi = cursor.getString(upiIdx).orEmpty()

                        val encryptedPan = if (pan.isNotEmpty() && !CryptoBox.isEncrypted(pan)) {
                            CryptoBox.encrypt(pan)
                        } else {
                            pan
                        }
                        val encryptedDemat = if (demat.isNotEmpty() && !CryptoBox.isEncrypted(demat)) {
                            CryptoBox.encrypt(demat)
                        } else {
                            demat
                        }
                        val encryptedUpi = if (upi.isNotEmpty() && !CryptoBox.isEncrypted(upi)) {
                            CryptoBox.encrypt(upi)
                        } else {
                            upi
                        }
                        updates.add(arrayOf(encryptedPan, encryptedDemat, encryptedUpi, id))
                    }
                }
                for (bindArgs in updates) {
                    db.execSQL(
                        "UPDATE `private_user_profiles` SET `panNumber` = ?, `dematId` = ?, `upiHandle` = ? WHERE `id` = ?",
                        bindArgs,
                    )
                }
            }
        }

        val MIGRATION_8_9: Migration = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `ipos` ADD COLUMN `subscriptionUpdatedAtMs` INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        val MIGRATION_9_10: Migration = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Migrate ipos without gmpRupees, kostakRupees, gmpHistory, gmpSourceLabel;
                // preserve all surviving columns (including isWatchlisted and userLots) and
                // populate '' for dataSourceLabel and 0.0 for listingPrice.
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ipos_new` (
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
                        `financialYears` TEXT NOT NULL,
                        `dailySubscriptions` TEXT NOT NULL,
                        `valuation` TEXT NOT NULL,
                        `isWatchlisted` INTEGER NOT NULL,
                        `userLots` INTEGER NOT NULL,
                        `updatedAgoLabel` TEXT NOT NULL,
                        `dataSourceLabel` TEXT NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `logoUrl` TEXT NOT NULL,
                        `bannerImageUrl` TEXT NOT NULL,
                        `liveApplicationCounts` TEXT NOT NULL,
                        `subscriptionSourceLabel` TEXT NOT NULL,
                        `subscriptionUpdatedAtMs` INTEGER NOT NULL,
                        `listingPrice` REAL NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO `ipos_new` (
                        `id`, `companyName`, `shortCode`, `sector`, `boardType`, `exchange`,
                        `status`, `openDate`, `closeDate`, `allotmentDate`, `listingDate`,
                        `priceLow`, `priceHigh`, `faceValue`, `lotSize`, `issueSizeCr`,
                        `freshIssueCr`, `ofsCr`, `qibSubX`, `bNiiSubX`, `sNiiSubX`,
                        `retailSubX`, `employeeSubX`, `totalSubX`, `registrarName`,
                        `registrarUrl`, `leadManagers`, `overview`, `objectsOfIssue`,
                        `strengths`, `risks`, `financialYears`, `dailySubscriptions`,
                        `valuation`, `isWatchlisted`, `userLots`, `updatedAgoLabel`,
                        `dataSourceLabel`, `sortOrder`, `logoUrl`, `bannerImageUrl`,
                        `liveApplicationCounts`, `subscriptionSourceLabel`,
                        `subscriptionUpdatedAtMs`, `listingPrice`
                    )
                    SELECT
                        `id`, `companyName`, `shortCode`, `sector`, `boardType`, `exchange`,
                        `status`, `openDate`, `closeDate`, `allotmentDate`, `listingDate`,
                        `priceLow`, `priceHigh`, `faceValue`, `lotSize`, `issueSizeCr`,
                        `freshIssueCr`, `ofsCr`, `qibSubX`, `bNiiSubX`, `sNiiSubX`,
                        `retailSubX`, `employeeSubX`, `totalSubX`, `registrarName`,
                        `registrarUrl`, `leadManagers`, `overview`, `objectsOfIssue`,
                        `strengths`, `risks`, `financialYears`, `dailySubscriptions`,
                        `valuation`, `isWatchlisted`, `userLots`, `updatedAgoLabel`,
                        '', `sortOrder`, `logoUrl`, `bannerImageUrl`,
                        `liveApplicationCounts`, `subscriptionSourceLabel`,
                        `subscriptionUpdatedAtMs`, 0.0
                    FROM `ipos`
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE `ipos`")
                db.execSQL("ALTER TABLE `ipos_new` RENAME TO `ipos`")

                // Migrate admin_ipo_overrides without gmpRupees and kostakRupees
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `admin_ipo_overrides_new` (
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
                db.execSQL(
                    """
                    INSERT INTO `admin_ipo_overrides_new` (
                        `overrideId`, `targetIpoId`, `normalizedKey`, `companyName`,
                        `published`, `customIpo`, `hidden`, `shortCode`, `sector`,
                        `boardType`, `exchange`, `status`, `openDate`, `closeDate`,
                        `allotmentDate`, `listingDate`, `priceLow`, `priceHigh`,
                        `faceValue`, `lotSize`, `issueSizeCr`, `freshIssueCr`, `ofsCr`,
                        `qibSubX`, `bNiiSubX`, `sNiiSubX`, `retailSubX`, `employeeSubX`,
                        `totalSubX`, `registrarName`, `registrarUrl`, `overview`,
                        `adminNote`, `updatedAtMs`
                    )
                    SELECT
                        `overrideId`, `targetIpoId`, `normalizedKey`, `companyName`,
                        `published`, `customIpo`, `hidden`, `shortCode`, `sector`,
                        `boardType`, `exchange`, `status`, `openDate`, `closeDate`,
                        `allotmentDate`, `listingDate`, `priceLow`, `priceHigh`,
                        `faceValue`, `lotSize`, `issueSizeCr`, `freshIssueCr`, `ofsCr`,
                        `qibSubX`, `bNiiSubX`, `sNiiSubX`, `retailSubX`, `employeeSubX`,
                        `totalSubX`, `registrarName`, `registrarUrl`, `overview`,
                        `adminNote`, `updatedAtMs`
                    FROM `admin_ipo_overrides`
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE `admin_ipo_overrides`")
                db.execSQL("ALTER TABLE `admin_ipo_overrides_new` RENAME TO `admin_ipo_overrides`")
            }
        }

        val MIGRATION_10_11: Migration = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ipos_new` (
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
                        `financialYears` TEXT NOT NULL,
                        `dailySubscriptions` TEXT NOT NULL,
                        `valuation` TEXT NOT NULL,
                        `isWatchlisted` INTEGER NOT NULL,
                        `userLots` INTEGER NOT NULL,
                        `updatedAgoLabel` TEXT NOT NULL,
                        `dataSourceLabel` TEXT NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `logoUrl` TEXT NOT NULL,
                        `bannerImageUrl` TEXT NOT NULL,
                        `liveApplicationCounts` TEXT NOT NULL,
                        `subscriptionSourceLabel` TEXT NOT NULL,
                        `subscriptionUpdatedAtMs` INTEGER NOT NULL,
                        `listingPrice` REAL NOT NULL,
                        `drhpUrl` TEXT NOT NULL,
                        `rhpUrl` TEXT NOT NULL,
                        `prospectusUrl` TEXT NOT NULL,
                        `documentsSource` TEXT NOT NULL,
                        `documentsUpdatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO `ipos_new` (
                        `id`, `companyName`, `shortCode`, `sector`, `boardType`, `exchange`,
                        `status`, `openDate`, `closeDate`, `allotmentDate`, `listingDate`,
                        `priceLow`, `priceHigh`, `faceValue`, `lotSize`, `issueSizeCr`,
                        `freshIssueCr`, `ofsCr`, `qibSubX`, `bNiiSubX`, `sNiiSubX`,
                        `retailSubX`, `employeeSubX`, `totalSubX`, `registrarName`,
                        `registrarUrl`, `leadManagers`, `overview`, `objectsOfIssue`,
                        `strengths`, `risks`, `financialYears`, `dailySubscriptions`,
                        `valuation`, `isWatchlisted`, `userLots`, `updatedAgoLabel`,
                        `dataSourceLabel`, `sortOrder`, `logoUrl`, `bannerImageUrl`,
                        `liveApplicationCounts`, `subscriptionSourceLabel`,
                        `subscriptionUpdatedAtMs`, `listingPrice`,
                        `drhpUrl`, `rhpUrl`, `prospectusUrl`, `documentsSource`, `documentsUpdatedAtMs`
                    )
                    SELECT
                        `id`, `companyName`, `shortCode`, `sector`, `boardType`, `exchange`,
                        `status`, `openDate`, `closeDate`, `allotmentDate`, `listingDate`,
                        `priceLow`, `priceHigh`, `faceValue`, `lotSize`, `issueSizeCr`,
                        `freshIssueCr`, `ofsCr`, `qibSubX`, `bNiiSubX`, `sNiiSubX`,
                        `retailSubX`, `employeeSubX`, `totalSubX`, `registrarName`,
                        `registrarUrl`, `leadManagers`, `overview`, `objectsOfIssue`,
                        `strengths`, `risks`, `financialYears`, `dailySubscriptions`,
                        `valuation`, `isWatchlisted`, `userLots`, `updatedAgoLabel`,
                        `dataSourceLabel`, `sortOrder`, `logoUrl`, `bannerImageUrl`,
                        `liveApplicationCounts`, `subscriptionSourceLabel`,
                        `subscriptionUpdatedAtMs`, `listingPrice`,
                        '', '', '', '', 0
                    FROM `ipos`
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE `ipos`")
                db.execSQL("ALTER TABLE `ipos_new` RENAME TO `ipos`")
            }
        }

        val MIGRATION_11_12: Migration = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `objectsOfIssueJson` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `valuationJson` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `financialYearsJson` TEXT")
            }
        }

        val MIGRATION_12_13: Migration = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `listingPrice` REAL")
            }
        }

        val MIGRATION_13_14: Migration = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `ipos` ADD COLUMN `anchorInvestors` TEXT NOT NULL DEFAULT '[]'",
                )
                db.execSQL(
                    "ALTER TABLE `ipos` ADD COLUMN `anchorCount` INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "ALTER TABLE `ipos` ADD COLUMN `anchorTotalCr` REAL NOT NULL DEFAULT 0.0",
                )
            }
        }

        val MIGRATION_14_15: Migration = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `ipos` ADD COLUMN `faqs` TEXT NOT NULL DEFAULT '[]'",
                )
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `logoUrl` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `leadManagersJson` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `strengthsJson` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `risksJson` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `rhpUrl` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `drhpUrl` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `prospectusUrl` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `faqsJson` TEXT")
            }
        }

        val MIGRATION_15_16: Migration = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `ipos` ADD COLUMN `employeeDiscount` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `ipos` ADD COLUMN `marketMakerName` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `ipos` ADD COLUMN `marketMakerShares` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `ipos` ADD COLUMN `anchorBidDate` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `ipos` ADD COLUMN `anchorPortionCr` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `ipos` ADD COLUMN `anchorShares` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `ipos` ADD COLUMN `anchorLockIn30Date` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `ipos` ADD COLUMN `anchorLockIn90Date` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `ipos` ADD COLUMN `anchorPdfUrl` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `ipos` ADD COLUMN `companyAddress` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `ipos` ADD COLUMN `companyEmail` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `ipos` ADD COLUMN `companyPhone` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `ipos` ADD COLUMN `companyWebsite` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `ipos` ADD COLUMN `reviewVerdict` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `ipos` ADD COLUMN `registrarEmail` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `ipos` ADD COLUMN `registrarPhone` TEXT NOT NULL DEFAULT ''")

                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `employeeDiscount` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `marketMakerName` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `marketMakerShares` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `anchorBidDate` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `anchorPortionCr` REAL")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `anchorShares` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `anchorLockIn30Date` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `anchorLockIn90Date` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `anchorPdfUrl` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `companyAddress` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `companyEmail` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `companyPhone` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `companyWebsite` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `reviewVerdict` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `registrarEmail` TEXT")
                db.execSQL("ALTER TABLE `admin_ipo_overrides` ADD COLUMN `registrarPhone` TEXT")
            }
        }

        fun getInstance(context: Context): IpoDatabase {
            return INSTANCE ?: synchronized(this) {
                // private_user_profiles and allotment_watches hold user data and must never be dropped
                // by a fallback migration. Any future schema change must ship an explicit Migration.
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    IpoDatabase::class.java,
                    "ipo_pulse.db",
                )
                    .addMigrations(
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                        MIGRATION_12_13,
                        MIGRATION_13_14,
                        MIGRATION_14_15,
                        MIGRATION_15_16,
                    )
                    .fallbackToDestructiveMigrationFrom(true, 1, 2, 3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
