package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.NewsCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class SmartAlertPreferencesSnapshot(
    val day3ReminderIpoIds: Set<String> = emptySet(),
    val notifiedDay3ReminderIds: Set<String> = emptySet(),
)

data class InAppReviewPreferencesSnapshot(
    val appLaunchCount: Int = 0,
    val detailOpenCount: Int = 0,
    val lastReviewPromptAtMs: Long = 0L,
    val hasTappedRateApp: Boolean = false,
)

enum class ThemePreference(
    val label: String,
    val subtitle: String,
) {
    SYSTEM("System", "Match device"),
    LIGHT("Light", "Clean daylight"),
    DARK("Dark Minimal", "Material dark"),
    IOS_GLASS("iOS Glass", "Transparent frost"),
}

enum class NewsReaderFontScale(
    val label: String,
    val shortLabel: String,
    val bodyScaleFactor: Float,
    val webViewTextZoom: Int,
) {
    SMALL("Small", "S", 0.90f, 90),
    MEDIUM("Medium", "M", 1.00f, 100),
    LARGE("Large", "L", 1.15f, 115),
    XL("Extra Large", "XL", 1.30f, 130),
}

data class CloudSyncedPrefsSnapshot(
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val compactCards: Boolean = false,
    val notifyNewIpo: Boolean = true,
    val notifyOpenIpo: Boolean = true,
    val notifyAllotment: Boolean = true,
    val notifyNewsAlerts: Boolean = true,
)

data class NotificationPreferencesSnapshot(
    val notifyNewIpoEnabled: Boolean,
    val notifyOpenIpoEnabled: Boolean,
    val notifyAllotmentEnabled: Boolean = true,
    val hasSeededBaseline: Boolean,
    val knownIpoIds: Set<String>,
    val notifiedOpenedIpoIds: Set<String>,
)

data class NewsNotificationPreferencesSnapshot(
    val notifyNewsAlertsEnabled: Boolean = true,
    val enabledCategories: Set<NewsCategory> = DEFAULT_NEWS_ALERT_CATEGORIES,
    val hasNewsBaseline: Boolean = false,
    val knownNewsIds: Set<String> = emptySet(),
    val unreadNewsIds: Set<String> = emptySet(),
    val lastNewsNotifiedAtMs: Long = 0L,
    val newsNotifiedDayKey: String = "",
    val newsNotifiedCountToday: Int = 0,
) {
    companion object {
        val DEFAULT_NEWS_ALERT_CATEGORIES: Set<NewsCategory> = setOf(
            NewsCategory.UPCOMING,
            NewsCategory.USA_IPOS,
            NewsCategory.LISTING_ALLOTMENT,
            NewsCategory.SME_BUZZ,
            NewsCategory.SEBI_FILINGS,
        )
    }
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ipo_pulse_prefs")

class UserPreferencesRepository(
    private val context: Context,
    private val dataStoreOverride: DataStore<Preferences>? = null,
) {

    private val store: DataStore<Preferences>
        get() = dataStoreOverride ?: context.dataStore

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AD_IMPRESSIONS = intPreferencesKey("ad_impressions")
        val DETAIL_OPENS = intPreferencesKey("detail_opens")
        val NOTIFY_NEW_IPO = booleanPreferencesKey("notify_new_ipo")
        val NOTIFY_OPEN_IPO = booleanPreferencesKey("notify_open_ipo")
        val NOTIFY_ALLOTMENT = booleanPreferencesKey("notify_allotment")
        val HAS_NOTIFICATION_BASELINE = booleanPreferencesKey("has_notification_baseline")
        val KNOWN_IPO_IDS = stringSetPreferencesKey("known_ipo_ids")
        val NOTIFIED_OPENED_IPO_IDS = stringSetPreferencesKey("notified_opened_ipo_ids")
        val NOTIFY_NEWS_ALERTS = booleanPreferencesKey("notify_news_alerts")
        val NEWS_ALERT_CATEGORIES = stringSetPreferencesKey("news_alert_categories")
        val HAS_NEWS_BASELINE = booleanPreferencesKey("has_news_baseline")
        val KNOWN_NEWS_IDS = stringSetPreferencesKey("known_news_ids")
        val UNREAD_NEWS_IDS = stringSetPreferencesKey("unread_news_ids")
        val LAST_NEWS_NOTIFIED_AT_MS = longPreferencesKey("last_news_notified_at_ms")
        val NEWS_NOTIFIED_DAY_KEY = stringPreferencesKey("news_notified_day_key")
        val NEWS_NOTIFIED_COUNT_TODAY = intPreferencesKey("news_notified_count_today")
        val DAY3_REMINDER_IPO_IDS = stringSetPreferencesKey("day3_reminder_ipo_ids")
        val NOTIFIED_DAY3_REMINDER_IDS = stringSetPreferencesKey("notified_day3_reminder_ids")
        val BOOKMARKED_IPO_IDS = stringSetPreferencesKey("bookmarked_ipo_ids")
        val COMPACT_CARDS_ENABLED = booleanPreferencesKey("compact_cards_enabled")
        val BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("biometric_lock_enabled")
        val LAST_CLOUD_READ_SUCCESS_MS = longPreferencesKey("last_cloud_read_success_ms")
        val LAST_BUNDLE_SUCCESS_AT_MS = longPreferencesKey("last_bundle_success_at_ms")
        val APP_LAUNCH_COUNT = intPreferencesKey("app_launch_count")
        val LAST_REVIEW_PROMPT_AT_MS = longPreferencesKey("last_review_prompt_at_ms")
        val HAS_TAPPED_RATE_APP = booleanPreferencesKey("has_tapped_rate_app")
        val NEWS_READER_FONT_SCALE = stringPreferencesKey("news_reader_font_scale")
    }

    val themePreference: Flow<ThemePreference> = store.data.map { prefs ->
        val stored = prefs[Keys.THEME_MODE] ?: ThemePreference.SYSTEM.name
        runCatching { ThemePreference.valueOf(stored) }.getOrDefault(ThemePreference.SYSTEM)
    }

    val newsReaderFontScale: Flow<NewsReaderFontScale> = store.data.map { prefs ->
        val stored = prefs[Keys.NEWS_READER_FONT_SCALE] ?: NewsReaderFontScale.MEDIUM.name
        runCatching { NewsReaderFontScale.valueOf(stored) }.getOrDefault(NewsReaderFontScale.MEDIUM)
    }

    val adImpressionCount: Flow<Int> = store.data.map { prefs ->
        prefs[Keys.AD_IMPRESSIONS] ?: 0
    }

    val detailOpenCount: Flow<Int> = store.data.map { prefs ->
        prefs[Keys.DETAIL_OPENS] ?: 0
    }

    val notifyNewIpoEnabled: Flow<Boolean> = store.data.map { prefs ->
        prefs[Keys.NOTIFY_NEW_IPO] ?: true
    }

    val notifyOpenIpoEnabled: Flow<Boolean> = store.data.map { prefs ->
        prefs[Keys.NOTIFY_OPEN_IPO] ?: true
    }

    val notifyAllotmentEnabled: Flow<Boolean> = store.data.map { prefs ->
        prefs[Keys.NOTIFY_ALLOTMENT] ?: true
    }

    val notifyNewsAlertsEnabled: Flow<Boolean> = store.data.map { prefs ->
        prefs[Keys.NOTIFY_NEWS_ALERTS] ?: true
    }

    val newsAlertCategories: Flow<Set<NewsCategory>> = store.data.map { prefs ->
        parseNewsCategories(prefs[Keys.NEWS_ALERT_CATEGORIES])
    }

    val unreadNewsIds: Flow<Set<String>> = store.data.map { prefs ->
        prefs[Keys.UNREAD_NEWS_IDS] ?: emptySet()
    }

    val day3ReminderIpoIds: Flow<Set<String>> = store.data.map { prefs ->
        prefs[Keys.DAY3_REMINDER_IPO_IDS] ?: emptySet()
    }

    val bookmarkedIpoIds: Flow<Set<String>> = store.data.map { prefs ->
        prefs[Keys.BOOKMARKED_IPO_IDS] ?: emptySet()
    }

    val compactCardsEnabled: Flow<Boolean> = store.data.map { prefs ->
        prefs[Keys.COMPACT_CARDS_ENABLED] ?: false
    }

    val biometricLockEnabled: Flow<Boolean> = store.data.map { prefs ->
        prefs[Keys.BIOMETRIC_LOCK_ENABLED] ?: false
    }

    val lastCloudReadSuccessMs: Flow<Long> = store.data.map { prefs ->
        prefs[Keys.LAST_CLOUD_READ_SUCCESS_MS] ?: 0L
    }

    val lastBundleSuccessAtMs: Flow<Long> = store.data.map { prefs ->
        prefs[Keys.LAST_BUNDLE_SUCCESS_AT_MS] ?: 0L
    }

    suspend fun getLastCloudReadSuccessMs(): Long {
        val prefs = store.data.first()
        return prefs[Keys.LAST_CLOUD_READ_SUCCESS_MS] ?: 0L
    }

    suspend fun getLastBundleSuccessAtMs(): Long {
        val prefs = store.data.first()
        return prefs[Keys.LAST_BUNDLE_SUCCESS_AT_MS] ?: 0L
    }

    suspend fun recordCloudBundleSync(
        readAtMs: Long,
        bundleSuccessAtMs: Long,
    ) {
        store.edit { prefs ->
            if (readAtMs > 0L) {
                prefs[Keys.LAST_CLOUD_READ_SUCCESS_MS] = readAtMs
            }
            if (bundleSuccessAtMs > 0L) {
                prefs[Keys.LAST_BUNDLE_SUCCESS_AT_MS] = bundleSuccessAtMs
            }
        }
    }

    suspend fun getNotificationSnapshot(): NotificationPreferencesSnapshot {
        val prefs = store.data.first()
        return NotificationPreferencesSnapshot(
            notifyNewIpoEnabled = prefs[Keys.NOTIFY_NEW_IPO] ?: true,
            notifyOpenIpoEnabled = prefs[Keys.NOTIFY_OPEN_IPO] ?: true,
            notifyAllotmentEnabled = prefs[Keys.NOTIFY_ALLOTMENT] ?: true,
            hasSeededBaseline = prefs[Keys.HAS_NOTIFICATION_BASELINE] ?: false,
            knownIpoIds = prefs[Keys.KNOWN_IPO_IDS] ?: emptySet(),
            notifiedOpenedIpoIds = prefs[Keys.NOTIFIED_OPENED_IPO_IDS] ?: emptySet(),
        )
    }

    suspend fun getNewsNotificationSnapshot(): NewsNotificationPreferencesSnapshot {
        val prefs = store.data.first()
        return NewsNotificationPreferencesSnapshot(
            notifyNewsAlertsEnabled = prefs[Keys.NOTIFY_NEWS_ALERTS] ?: true,
            enabledCategories = parseNewsCategories(prefs[Keys.NEWS_ALERT_CATEGORIES]),
            hasNewsBaseline = prefs[Keys.HAS_NEWS_BASELINE] ?: false,
            knownNewsIds = prefs[Keys.KNOWN_NEWS_IDS] ?: emptySet(),
            unreadNewsIds = prefs[Keys.UNREAD_NEWS_IDS] ?: emptySet(),
            lastNewsNotifiedAtMs = prefs[Keys.LAST_NEWS_NOTIFIED_AT_MS] ?: 0L,
            newsNotifiedDayKey = prefs[Keys.NEWS_NOTIFIED_DAY_KEY] ?: "",
            newsNotifiedCountToday = prefs[Keys.NEWS_NOTIFIED_COUNT_TODAY] ?: 0,
        )
    }

    suspend fun getSmartAlertSnapshot(): SmartAlertPreferencesSnapshot {
        val prefs = store.data.first()
        return SmartAlertPreferencesSnapshot(
            day3ReminderIpoIds = prefs[Keys.DAY3_REMINDER_IPO_IDS] ?: emptySet(),
            notifiedDay3ReminderIds = prefs[Keys.NOTIFIED_DAY3_REMINDER_IDS] ?: emptySet(),
        )
    }

    suspend fun setThemePreference(preference: ThemePreference) {
        store.edit { prefs ->
            prefs[Keys.THEME_MODE] = preference.name
        }
    }

    suspend fun setNewsReaderFontScale(scale: NewsReaderFontScale) {
        store.edit { prefs ->
            prefs[Keys.NEWS_READER_FONT_SCALE] = scale.name
        }
    }

    suspend fun setNotifyNewIpoEnabled(enabled: Boolean) {
        store.edit { prefs ->
            prefs[Keys.NOTIFY_NEW_IPO] = enabled
        }
    }

    suspend fun setNotifyOpenIpoEnabled(enabled: Boolean) {
        store.edit { prefs ->
            prefs[Keys.NOTIFY_OPEN_IPO] = enabled
        }
    }

    suspend fun setNotifyAllotmentEnabled(enabled: Boolean) {
        store.edit { prefs ->
            prefs[Keys.NOTIFY_ALLOTMENT] = enabled
        }
    }

    suspend fun setNotifyNewsAlertsEnabled(enabled: Boolean) {
        store.edit { prefs ->
            prefs[Keys.NOTIFY_NEWS_ALERTS] = enabled
        }
    }

    suspend fun setNewsAlertCategories(categories: Set<NewsCategory>) {
        val cleaned = categories.filter { it != NewsCategory.ALL }.toSet()
        val toStore = cleaned.ifEmpty { NewsNotificationPreferencesSnapshot.DEFAULT_NEWS_ALERT_CATEGORIES }
        store.edit { prefs ->
            prefs[Keys.NEWS_ALERT_CATEGORIES] = toStore.map { it.name }.toSet()
        }
    }

    suspend fun setDay3Reminder(ipoId: String, enabled: Boolean) {
        store.edit { prefs ->
            val current = (prefs[Keys.DAY3_REMINDER_IPO_IDS] ?: emptySet()).toMutableSet()
            val notified = (prefs[Keys.NOTIFIED_DAY3_REMINDER_IDS] ?: emptySet()).toMutableSet()
            if (enabled) {
                current.add(ipoId)
            } else {
                current.remove(ipoId)
                notified.remove(ipoId)
            }
            prefs[Keys.DAY3_REMINDER_IPO_IDS] = current
            prefs[Keys.NOTIFIED_DAY3_REMINDER_IDS] = notified
        }
    }

    suspend fun updateSmartAlertTracking(
        notifiedDay3ReminderIds: Set<String>,
    ) {
        store.edit { prefs ->
            prefs[Keys.NOTIFIED_DAY3_REMINDER_IDS] = notifiedDay3ReminderIds
        }
    }

    suspend fun toggleBookmarkIpo(ipoId: String) {
        store.edit { prefs ->
            val current = (prefs[Keys.BOOKMARKED_IPO_IDS] ?: emptySet()).toMutableSet()
            if (!current.add(ipoId)) {
                current.remove(ipoId)
            }
            prefs[Keys.BOOKMARKED_IPO_IDS] = current
        }
    }

    suspend fun setBookmarkedIpoIds(ids: Set<String>) {
        store.edit { prefs ->
            prefs[Keys.BOOKMARKED_IPO_IDS] = ids.take(200).toSet()
        }
    }

    suspend fun getBookmarkedIpoIdsSnapshot(): Set<String> {
        val prefs = store.data.first()
        return prefs[Keys.BOOKMARKED_IPO_IDS] ?: emptySet()
    }

    suspend fun getCurrentThemeAndAlertSnapshot(): CloudSyncedPrefsSnapshot {
        val prefs = store.data.first()
        val storedTheme = prefs[Keys.THEME_MODE] ?: ThemePreference.SYSTEM.name
        val theme = runCatching { ThemePreference.valueOf(storedTheme) }.getOrDefault(ThemePreference.SYSTEM)
        return CloudSyncedPrefsSnapshot(
            themePreference = theme,
            compactCards = prefs[Keys.COMPACT_CARDS_ENABLED] ?: false,
            notifyNewIpo = prefs[Keys.NOTIFY_NEW_IPO] ?: true,
            notifyOpenIpo = prefs[Keys.NOTIFY_OPEN_IPO] ?: true,
            notifyAllotment = prefs[Keys.NOTIFY_ALLOTMENT] ?: true,
            notifyNewsAlerts = prefs[Keys.NOTIFY_NEWS_ALERTS] ?: true,
        )
    }

    suspend fun applyCloudPreferences(snapshot: CloudSyncedPrefsSnapshot) {
        store.edit { prefs ->
            prefs[Keys.THEME_MODE] = snapshot.themePreference.name
            prefs[Keys.COMPACT_CARDS_ENABLED] = snapshot.compactCards
            prefs[Keys.NOTIFY_NEW_IPO] = snapshot.notifyNewIpo
            prefs[Keys.NOTIFY_OPEN_IPO] = snapshot.notifyOpenIpo
            prefs[Keys.NOTIFY_ALLOTMENT] = snapshot.notifyAllotment
            prefs[Keys.NOTIFY_NEWS_ALERTS] = snapshot.notifyNewsAlerts
        }
    }

    suspend fun setCompactCardsEnabled(enabled: Boolean) {
        store.edit { prefs ->
            prefs[Keys.COMPACT_CARDS_ENABLED] = enabled
        }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        store.edit { prefs ->
            prefs[Keys.BIOMETRIC_LOCK_ENABLED] = enabled
        }
    }

    suspend fun updateNotificationTracking(
        knownIpoIds: Set<String>,
        notifiedOpenedIpoIds: Set<String>,
    ) {
        store.edit { prefs ->
            prefs[Keys.HAS_NOTIFICATION_BASELINE] = true
            prefs[Keys.KNOWN_IPO_IDS] = knownIpoIds
            prefs[Keys.NOTIFIED_OPENED_IPO_IDS] = notifiedOpenedIpoIds
        }
    }

    suspend fun updateNewsNotificationTracking(
        knownNewsIds: Set<String>,
        unreadNewsIds: Set<String>,
        lastNewsNotifiedAtMs: Long? = null,
        newsNotifiedDayKey: String? = null,
        newsNotifiedCountToday: Int? = null,
    ) {
        store.edit { prefs ->
            prefs[Keys.HAS_NEWS_BASELINE] = true
            prefs[Keys.KNOWN_NEWS_IDS] = knownNewsIds.take(300).toSet()
            prefs[Keys.UNREAD_NEWS_IDS] = unreadNewsIds.take(50).toSet()
            if (lastNewsNotifiedAtMs != null) {
                prefs[Keys.LAST_NEWS_NOTIFIED_AT_MS] = lastNewsNotifiedAtMs
            }
            if (newsNotifiedDayKey != null) {
                prefs[Keys.NEWS_NOTIFIED_DAY_KEY] = newsNotifiedDayKey
            }
            if (newsNotifiedCountToday != null) {
                prefs[Keys.NEWS_NOTIFIED_COUNT_TODAY] = newsNotifiedCountToday
            }
        }
    }

    suspend fun markAllNewsRead() {
        store.edit { prefs ->
            prefs[Keys.UNREAD_NEWS_IDS] = emptySet()
        }
    }

    suspend fun recordAdImpression() {
        store.edit { prefs ->
            prefs[Keys.AD_IMPRESSIONS] = (prefs[Keys.AD_IMPRESSIONS] ?: 0) + 1
        }
    }

    suspend fun incrementDetailOpen(): Int {
        var newCount = 0
        store.edit { prefs ->
            newCount = (prefs[Keys.DETAIL_OPENS] ?: 0) + 1
            prefs[Keys.DETAIL_OPENS] = newCount
        }
        return newCount
    }

    suspend fun incrementAppLaunchCount(): Int {
        var newCount = 0
        store.edit { prefs ->
            newCount = (prefs[Keys.APP_LAUNCH_COUNT] ?: 0) + 1
            prefs[Keys.APP_LAUNCH_COUNT] = newCount
        }
        return newCount
    }

    suspend fun getInAppReviewSnapshot(): InAppReviewPreferencesSnapshot {
        val prefs = store.data.first()
        return InAppReviewPreferencesSnapshot(
            appLaunchCount = prefs[Keys.APP_LAUNCH_COUNT] ?: 0,
            detailOpenCount = prefs[Keys.DETAIL_OPENS] ?: 0,
            lastReviewPromptAtMs = prefs[Keys.LAST_REVIEW_PROMPT_AT_MS] ?: 0L,
            hasTappedRateApp = prefs[Keys.HAS_TAPPED_RATE_APP] ?: false,
        )
    }

    suspend fun recordReviewPromptAttempt(nowMs: Long = System.currentTimeMillis()) {
        store.edit { prefs ->
            prefs[Keys.LAST_REVIEW_PROMPT_AT_MS] = nowMs
        }
    }

    suspend fun recordManualRateAppTap(nowMs: Long = System.currentTimeMillis()) {
        store.edit { prefs ->
            prefs[Keys.HAS_TAPPED_RATE_APP] = true
            prefs[Keys.LAST_REVIEW_PROMPT_AT_MS] = nowMs
        }
    }

    private fun parseNewsCategories(raw: Set<String>?): Set<NewsCategory> {
        if (raw.isNullOrEmpty()) return NewsNotificationPreferencesSnapshot.DEFAULT_NEWS_ALERT_CATEGORIES
        val parsed = raw.mapNotNull { name ->
            runCatching { NewsCategory.valueOf(name) }.getOrNull()
        }.filter { it != NewsCategory.ALL }.toSet()
        return parsed.ifEmpty { NewsNotificationPreferencesSnapshot.DEFAULT_NEWS_ALERT_CATEGORIES }
    }
}
