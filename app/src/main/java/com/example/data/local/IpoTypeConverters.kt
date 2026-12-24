package com.example.data.local

import androidx.room.TypeConverter
import com.example.data.model.AllotmentWatchStatus
import com.example.data.model.AnchorInvestor
import com.example.data.model.BoardType
import com.example.data.model.DaySubscription
import com.example.data.model.FinancialYearReport
import com.example.data.model.IpoFaqItem
import com.example.data.model.IpoStatus
import com.example.data.model.LiveApplicationCount
import com.example.data.model.UsIpoStatus
import com.example.data.model.ValuationMetrics
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class IpoTypeConverters {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @TypeConverter
    fun fromBoardType(value: BoardType): String = value.name

    @TypeConverter
    fun toBoardType(value: String): BoardType = BoardType.valueOf(value)

    @TypeConverter
    fun fromIpoStatus(value: IpoStatus): String = value.name

    @TypeConverter
    fun toIpoStatus(value: String): IpoStatus =
        runCatching { IpoStatus.valueOf(value) }.getOrDefault(IpoStatus.UPCOMING)

    @TypeConverter
    fun fromStringList(list: List<String>): String = json.encodeToString(list)

    @TypeConverter
    fun toStringList(raw: String): List<String> = json.decodeFromString(raw)

    @TypeConverter
    fun fromFinancialYears(list: List<FinancialYearReport>): String = json.encodeToString(list)

    @TypeConverter
    fun toFinancialYears(raw: String): List<FinancialYearReport> = json.decodeFromString(raw)

    @TypeConverter
    fun fromDailySubscriptions(list: List<DaySubscription>): String = json.encodeToString(list)

    @TypeConverter
    fun toDailySubscriptions(raw: String): List<DaySubscription> =
        runCatching { json.decodeFromString<List<DaySubscription>>(raw) }.getOrDefault(emptyList())

    @TypeConverter
    fun fromLiveApplicationCounts(list: List<LiveApplicationCount>): String = json.encodeToString(list)

    @TypeConverter
    fun toLiveApplicationCounts(raw: String): List<LiveApplicationCount> =
        runCatching { json.decodeFromString<List<LiveApplicationCount>>(raw) }.getOrDefault(emptyList())

    @TypeConverter
    fun fromAnchorInvestors(list: List<AnchorInvestor>): String = json.encodeToString(list)

    @TypeConverter
    fun toAnchorInvestors(raw: String): List<AnchorInvestor> =
        runCatching { json.decodeFromString<List<AnchorInvestor>>(raw) }.getOrDefault(emptyList())

    @TypeConverter
    fun fromIpoFaqs(list: List<IpoFaqItem>): String = json.encodeToString(list)

    @TypeConverter
    fun toIpoFaqs(raw: String): List<IpoFaqItem> =
        runCatching { json.decodeFromString<List<IpoFaqItem>>(raw) }.getOrDefault(emptyList())

    @TypeConverter
    fun fromValuation(valuation: ValuationMetrics): String = json.encodeToString(valuation)

    @TypeConverter
    fun toValuation(raw: String): ValuationMetrics = json.decodeFromString(raw)

    @TypeConverter
    fun fromAllotmentWatchStatus(value: AllotmentWatchStatus): String = value.name

    @TypeConverter
    fun toAllotmentWatchStatus(value: String): AllotmentWatchStatus =
        runCatching { AllotmentWatchStatus.valueOf(value) }.getOrDefault(AllotmentWatchStatus.PENDING)

    @TypeConverter
    fun fromUsIpoStatus(value: UsIpoStatus): String = value.name

    @TypeConverter
    fun toUsIpoStatus(value: String): UsIpoStatus =
        runCatching { UsIpoStatus.valueOf(value) }.getOrDefault(UsIpoStatus.UPCOMING)
}
