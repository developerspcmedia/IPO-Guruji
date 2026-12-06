package com.example

import com.example.data.repository.LiveIpoCloudRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DayWiseSubscriptionTest {

    @Test
    fun `parseBundleItem deserializes Firestore dailySubscriptions and falls back to empty when missing`() {
        val withDaily = mapOf(
            "id" to "sample-mainboard",
            "companyName" to "Sample Tech IPO",
            "boardType" to "MAINBOARD",
            "status" to "CLOSED",
            "openDate" to "1 Dec 2026",
            "closeDate" to "3 Dec 2026",
            "allotmentDate" to "4 Dec 2026",
            "listingDate" to "8 Dec 2026",
            "priceLow" to 280,
            "priceHigh" to 300,
            "lotSize" to 50,
            "issueSizeCr" to 1000.0,
            "qibSubX" to 166.19,
            "bNiiSubX" to 597.39,
            "sNiiSubX" to 386.69,
            "retailSubX" to 115.63,
            "totalSubX" to 218.26,
            "dailySubscriptions" to listOf(
                mapOf(
                    "dayLabel" to "Day 1",
                    "dateLabel" to "01-12-26",
                    "timeLabel" to "05:00 PM",
                    "qibX" to 10.52,
                    "niiX" to 11.41,
                    "bNiiX" to 10.07,
                    "sNiiX" to 14.08,
                    "retailX" to 8.42,
                    "totalX" to 9.66,
                ),
                mapOf(
                    "dayLabel" to "Day 2",
                    "dateLabel" to "02-12-26",
                    "timeLabel" to "05:00 PM",
                    "qibX" to 10.61,
                    "niiX" to 60.42,
                    "bNiiX" to 57.58,
                    "sNiiX" to 66.08,
                    "retailX" to 30.69,
                    "totalX" to 31.32,
                ),
            ),
        )

        val snapshotWithDaily = LiveIpoCloudRepository.mapDocumentData(
            data = mapOf(
                "sourcesOk" to listOf("investorgain_subscription"),
                "ipos" to listOf(withDaily),
            ),
            isFromCache = false,
        )
        val parsed = snapshotWithDaily.ipos.single()
        assertEquals(2, parsed.dailySubscriptions.size)
        assertEquals("Day 1", parsed.dailySubscriptions[0].dayLabel)
        assertEquals("01-12-26", parsed.dailySubscriptions[0].dateLabel)
        assertEquals("05:00 PM", parsed.dailySubscriptions[0].timeLabel)
        assertEquals(11.41, parsed.dailySubscriptions[0].niiX, 0.001)
        assertEquals(10.07, parsed.dailySubscriptions[0].bNiiX, 0.001)
        assertEquals(14.08, parsed.dailySubscriptions[0].sNiiX, 0.001)

        val withoutDaily = withDaily.toMutableMap().apply { remove("dailySubscriptions") }
        val snapshotWithoutDaily = LiveIpoCloudRepository.mapDocumentData(
            data = mapOf(
                "sourcesOk" to listOf("investorgain_subscription"),
                "ipos" to listOf(withoutDaily),
            ),
            isFromCache = false,
        )
        assertTrue(snapshotWithoutDaily.ipos.single().dailySubscriptions.isEmpty())
    }
}
