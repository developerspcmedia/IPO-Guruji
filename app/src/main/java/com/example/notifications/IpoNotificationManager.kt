package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.MainActivity
import com.example.R
import com.example.data.model.AllotmentWatchEntity
import com.example.data.model.IpoDateUtils
import com.example.data.model.IpoEntity
import com.example.data.model.IpoNewsArticle
import com.example.data.model.IpoStatus
import com.example.data.model.NewsCategory
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AllotmentCheckEvent
import com.example.ui.components.IpoImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

data class NotificationEvaluationResult(
    val newIposToAlert: List<IpoEntity>,
    val openedInterestedIposToAlert: List<IpoEntity>,
    val updatedKnownIds: Set<String>,
    val updatedOpenedIds: Set<String>,
)

data class NewsNotificationEvaluationResult(
    val newArticlesToAlert: List<IpoNewsArticle>,
    val updatedKnownNewsIds: Set<String>,
    val updatedUnreadNewsIds: Set<String>,
)

data class NewsPushThrottleDecision(
    val shouldPostNotification: Boolean,
    val leadArticle: IpoNewsArticle? = null,
    val additionalArticleCount: Int = 0,
    val updatedLastNotifiedAtMs: Long,
    val updatedDayKey: String,
    val updatedCountToday: Int,
    val suppressedReason: String? = null,
)

data class SmartIpoAlertEvaluationResult(
    val day3RemindersToAlert: List<IpoEntity>,
    val updatedNotifiedDay3Ids: Set<String>,
)

object IpoNotificationManager {
    const val CHANNEL_NEW_IPO = "ipo_new_listings"
    const val CHANNEL_INTERESTED_OPEN = "ipo_subscription_open"
    const val CHANNEL_ALLOTMENT_ALERTS = "ipo_allotment_alerts"
    const val CHANNEL_NEWS_ALERTS = "ipo_news_alerts"
    const val CHANNEL_SMART_ALERTS = "ipo_smart_alerts"
    const val EXTRA_IPO_ID = "extra_ipo_id"
    const val EXTRA_OPEN_ALLOTMENT_ALERTS = "extra_open_allotment_alerts"
    const val EXTRA_OPEN_NEWS_TAB = "extra_open_news_tab"
    const val EXTRA_NEWS_ARTICLE_ID = "extra_news_article_id"
    const val SYNC_JOB_ID = 7041
    const val ALLOTMENT_JOB_ID = 7042

    private const val NEW_IPO_NOTIFICATION_BASE_ID = 10_000
    private const val OPEN_IPO_NOTIFICATION_BASE_ID = 20_000
    private const val ALLOTMENT_NOTIFICATION_BASE_ID = 30_000
    private const val NEWS_NOTIFICATION_BASE_ID = 40_000
    private const val SMART_ALERT_NOTIFICATION_BASE_ID = 50_000
    private const val PERIODIC_INTERVAL_MS = 60L * 60L * 1000L
    private const val ALLOTMENT_CHECK_INTERVAL_MS = 30L * 60L * 1000L
    const val NEWS_ALERT_COOLDOWN_MS = 4L * 60L * 60L * 1000L
    const val MAX_NEWS_ALERTS_PER_DAY = 3
    const val NEWS_QUIET_HOURS_START_HOUR_IST = 22
    const val NEWS_QUIET_HOURS_END_HOUR_IST = 8

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val newIpoChannel = NotificationChannel(
            CHANNEL_NEW_IPO,
            "New IPO Listings",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Alerts when a new Mainboard or SME IPO is added to the tracker."
        }

        val openChannel = NotificationChannel(
            CHANNEL_INTERESTED_OPEN,
            "IPO Subscription Open Alerts",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "High-priority alerts when an upcoming IPO opens for subscription."
        }

        val allotmentChannel = NotificationChannel(
            CHANNEL_ALLOTMENT_ALERTS,
            "Instant IPO Allotment Alerts",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Private instant alerts when an IPO allotment result goes live or shares are allotted."
            enableVibration(true)
        }

        val newsChannel = NotificationChannel(
            CHANNEL_NEWS_ALERTS,
            "IPO News Alerts",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Paced alerts for important Mainboard & SME IPO news, listings, and SEBI filings (max 3/day)."
        }

        val smartAlertsChannel = NotificationChannel(
            CHANNEL_SMART_ALERTS,
            "Day-3 Closing Reminders",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Smart reminders on IPO Day-3 closing at 2:00 PM IST before the UPI bidding cutoff."
            enableVibration(true)
        }

        manager.createNotificationChannel(newIpoChannel)
        manager.createNotificationChannel(openChannel)
        manager.createNotificationChannel(allotmentChannel)
        manager.createNotificationChannel(newsChannel)
        manager.createNotificationChannel(smartAlertsChannel)
    }

    fun evaluateNotificationEvents(
        previousIpos: List<IpoEntity>,
        updatedIpos: List<IpoEntity>,
        knownIpoIds: Set<String>,
        notifiedOpenedIds: Set<String>,
        hasSeededBaseline: Boolean,
        notifyNewIpoEnabled: Boolean,
        notifyOpenIpoEnabled: Boolean,
    ): NotificationEvaluationResult {
        val currentIds = updatedIpos.map { it.id }.toSet()
        val previousById = previousIpos.associateBy { it.id }

        val openedInterested = if (hasSeededBaseline && notifyOpenIpoEnabled) {
            updatedIpos.filter { ipo ->
                val prevStatus = previousById[ipo.id]?.status
                val transitionedToOpen = prevStatus != null && prevStatus != IpoStatus.LIVE
                ipo.status == IpoStatus.LIVE &&
                    ipo.id !in notifiedOpenedIds &&
                    transitionedToOpen
            }
        } else {
            emptyList()
        }

        val openedIds = openedInterested.map { it.id }.toSet()

        val newIpos = if (hasSeededBaseline && notifyNewIpoEnabled) {
            updatedIpos.filter { ipo ->
                ipo.id !in knownIpoIds && ipo.id !in openedIds
            }
        } else {
            emptyList()
        }

        val updatedKnown = if (hasSeededBaseline) knownIpoIds + currentIds else currentIds
        val liveNowIds = updatedIpos
            .filter { it.status == IpoStatus.LIVE }
            .map { it.id }
            .toSet()
        val updatedOpened = (notifiedOpenedIds intersect currentIds) + openedIds + liveNowIds

        return NotificationEvaluationResult(
            newIposToAlert = newIpos,
            openedInterestedIposToAlert = openedInterested,
            updatedKnownIds = updatedKnown,
            updatedOpenedIds = updatedOpened,
        )
    }

    suspend fun processSyncNotifications(
        context: Context,
        preferencesRepository: UserPreferencesRepository,
        previousIpos: List<IpoEntity>,
        updatedIpos: List<IpoEntity>,
    ): NotificationEvaluationResult {
        val snapshot = preferencesRepository.getNotificationSnapshot()
        val result = evaluateNotificationEvents(
            previousIpos = previousIpos,
            updatedIpos = updatedIpos,
            knownIpoIds = snapshot.knownIpoIds,
            notifiedOpenedIds = snapshot.notifiedOpenedIpoIds,
            hasSeededBaseline = snapshot.hasSeededBaseline,
            notifyNewIpoEnabled = snapshot.notifyNewIpoEnabled,
            notifyOpenIpoEnabled = snapshot.notifyOpenIpoEnabled,
        )

        preferencesRepository.updateNotificationTracking(
            knownIpoIds = result.updatedKnownIds,
            notifiedOpenedIpoIds = result.updatedOpenedIds,
        )

        if (hasNotificationPermission(context)) {
            ensureChannels(context)
            result.openedInterestedIposToAlert.take(3).forEach { ipo ->
                postSubscriptionOpenNotification(context, ipo)
            }
            result.newIposToAlert.take(3).forEach { ipo ->
                postNewIpoNotification(context, ipo)
            }
        }

        return result
    }

    fun evaluateNewsNotificationEvents(
        articles: List<IpoNewsArticle>,
        knownNewsIds: Set<String>,
        unreadNewsIds: Set<String>,
        hasNewsBaseline: Boolean,
        notifyNewsAlertsEnabled: Boolean,
        enabledCategories: Set<NewsCategory>,
    ): NewsNotificationEvaluationResult {
        val currentIds = articles.map { it.id }.toSet()
        val effectiveCategories = enabledCategories.filter { it != NewsCategory.ALL }.toSet()

        val newMatchingArticles = if (hasNewsBaseline && notifyNewsAlertsEnabled) {
            articles.filter { article ->
                val isNew = article.id !in knownNewsIds
                val matchesCategory = effectiveCategories.isEmpty() || article.category in effectiveCategories
                isNew && matchesCategory
            }
        } else {
            emptyList()
        }

        val updatedKnown = if (hasNewsBaseline) {
            (currentIds + knownNewsIds)
        } else {
            currentIds
        }

        val updatedUnread = if (hasNewsBaseline) {
            (unreadNewsIds intersect currentIds) + newMatchingArticles.map { it.id }
        } else {
            emptySet()
        }

        return NewsNotificationEvaluationResult(
            newArticlesToAlert = newMatchingArticles,
            updatedKnownNewsIds = updatedKnown,
            updatedUnreadNewsIds = updatedUnread,
        )
    }

    internal fun evaluateNewsPushThrottle(
        matchingArticles: List<IpoNewsArticle>,
        lastNewsNotifiedAtMs: Long,
        newsNotifiedDayKey: String,
        newsNotifiedCountToday: Int,
        nowEpochMs: Long = System.currentTimeMillis(),
        allowSystemNotification: Boolean = true,
    ): NewsPushThrottleDecision {
        val ist = TimeZone.getTimeZone("Asia/Kolkata")
        val nowCal = Calendar.getInstance(ist).apply { timeInMillis = nowEpochMs }
        val todayKey = String.format(
            Locale.US,
            "%04d-%02d-%02d",
            nowCal.get(Calendar.YEAR),
            nowCal.get(Calendar.MONTH) + 1,
            nowCal.get(Calendar.DAY_OF_MONTH),
        )
        val countToday = if (newsNotifiedDayKey == todayKey) newsNotifiedCountToday else 0

        if (!allowSystemNotification || matchingArticles.isEmpty()) {
            return NewsPushThrottleDecision(
                shouldPostNotification = false,
                updatedLastNotifiedAtMs = lastNewsNotifiedAtMs,
                updatedDayKey = if (newsNotifiedDayKey.isBlank()) todayKey else newsNotifiedDayKey,
                updatedCountToday = countToday,
                suppressedReason = if (!allowSystemNotification) "foreground_silent" else "no_new_articles",
            )
        }

        val hourIst = nowCal.get(Calendar.HOUR_OF_DAY)
        if (hourIst < NEWS_QUIET_HOURS_END_HOUR_IST || hourIst >= NEWS_QUIET_HOURS_START_HOUR_IST) {
            return NewsPushThrottleDecision(
                shouldPostNotification = false,
                updatedLastNotifiedAtMs = lastNewsNotifiedAtMs,
                updatedDayKey = todayKey,
                updatedCountToday = countToday,
                suppressedReason = "quiet_hours",
            )
        }

        if (countToday >= MAX_NEWS_ALERTS_PER_DAY) {
            return NewsPushThrottleDecision(
                shouldPostNotification = false,
                updatedLastNotifiedAtMs = lastNewsNotifiedAtMs,
                updatedDayKey = todayKey,
                updatedCountToday = countToday,
                suppressedReason = "daily_cap",
            )
        }

        if (lastNewsNotifiedAtMs > 0L && (nowEpochMs - lastNewsNotifiedAtMs) < NEWS_ALERT_COOLDOWN_MS) {
            return NewsPushThrottleDecision(
                shouldPostNotification = false,
                updatedLastNotifiedAtMs = lastNewsNotifiedAtMs,
                updatedDayKey = todayKey,
                updatedCountToday = countToday,
                suppressedReason = "cooldown",
            )
        }

        return NewsPushThrottleDecision(
            shouldPostNotification = true,
            leadArticle = matchingArticles.first(),
            additionalArticleCount = (matchingArticles.size - 1).coerceAtLeast(0),
            updatedLastNotifiedAtMs = nowEpochMs,
            updatedDayKey = todayKey,
            updatedCountToday = countToday + 1,
            suppressedReason = null,
        )
    }

    suspend fun processNewsSyncNotifications(
        context: Context,
        preferencesRepository: UserPreferencesRepository,
        articles: List<IpoNewsArticle>,
        allowSystemNotification: Boolean = true,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): NewsNotificationEvaluationResult {
        val snapshot = preferencesRepository.getNewsNotificationSnapshot()
        val result = evaluateNewsNotificationEvents(
            articles = articles,
            knownNewsIds = snapshot.knownNewsIds,
            unreadNewsIds = snapshot.unreadNewsIds,
            hasNewsBaseline = snapshot.hasNewsBaseline,
            notifyNewsAlertsEnabled = snapshot.notifyNewsAlertsEnabled,
            enabledCategories = snapshot.enabledCategories,
        )

        val canNotify = allowSystemNotification && hasNotificationPermission(context)
        val throttle = evaluateNewsPushThrottle(
            matchingArticles = result.newArticlesToAlert,
            lastNewsNotifiedAtMs = snapshot.lastNewsNotifiedAtMs,
            newsNotifiedDayKey = snapshot.newsNotifiedDayKey,
            newsNotifiedCountToday = snapshot.newsNotifiedCountToday,
            nowEpochMs = nowEpochMs,
            allowSystemNotification = canNotify,
        )

        if (throttle.shouldPostNotification && throttle.leadArticle != null) {
            ensureChannels(context)
            val thumbnailBitmap = fetchNewsThumbnailBitmap(
                context = context,
                imageUrl = throttle.leadArticle.imageUrl,
            )
            postNewsAlertNotification(
                context = context,
                article = throttle.leadArticle,
                additionalArticleCount = throttle.additionalArticleCount,
                thumbnailBitmap = thumbnailBitmap,
            )
            preferencesRepository.updateNewsNotificationTracking(
                knownNewsIds = result.updatedKnownNewsIds,
                unreadNewsIds = result.updatedUnreadNewsIds,
                lastNewsNotifiedAtMs = throttle.updatedLastNotifiedAtMs,
                newsNotifiedDayKey = throttle.updatedDayKey,
                newsNotifiedCountToday = throttle.updatedCountToday,
            )
        } else {
            preferencesRepository.updateNewsNotificationTracking(
                knownNewsIds = result.updatedKnownNewsIds,
                unreadNewsIds = result.updatedUnreadNewsIds,
            )
        }

        return result
    }

    fun evaluateSmartIpoAlerts(
        ipos: List<IpoEntity>,
        day3ReminderIpoIds: Set<String>,
        notifiedDay3Ids: Set<String>,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): SmartIpoAlertEvaluationResult {
        val ist = TimeZone.getTimeZone("Asia/Kolkata")
        val nowCal = Calendar.getInstance(ist).apply { timeInMillis = nowEpochMs }
        val nowYear = nowCal.get(Calendar.YEAR)
        val nowDayOfYear = nowCal.get(Calendar.DAY_OF_YEAR)
        val nowHour24 = nowCal.get(Calendar.HOUR_OF_DAY)

        val day3ToFire = mutableListOf<IpoEntity>()
        val updatedNotifiedDay3 = notifiedDay3Ids.toMutableSet()

        ipos.forEach { ipo ->
            if (ipo.id in day3ReminderIpoIds && ipo.id !in notifiedDay3Ids && ipo.status == IpoStatus.LIVE) {
                val closeMs = IpoDateUtils.parseFlexibleDateMs(ipo.closeDate)
                if (closeMs != null) {
                    val closeCal = Calendar.getInstance(ist).apply { timeInMillis = closeMs }
                    val isClosingToday = closeCal.get(Calendar.YEAR) == nowYear &&
                        closeCal.get(Calendar.DAY_OF_YEAR) == nowDayOfYear
                    if (isClosingToday && nowHour24 >= 14) {
                        day3ToFire.add(ipo)
                        updatedNotifiedDay3.add(ipo.id)
                    }
                }
            }
        }

        return SmartIpoAlertEvaluationResult(
            day3RemindersToAlert = day3ToFire,
            updatedNotifiedDay3Ids = updatedNotifiedDay3,
        )
    }

    suspend fun processSmartIpoAlerts(
        context: Context,
        preferencesRepository: UserPreferencesRepository,
        ipos: List<IpoEntity>,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): SmartIpoAlertEvaluationResult {
        val snapshot = preferencesRepository.getSmartAlertSnapshot()
        if (snapshot.day3ReminderIpoIds.isEmpty()) {
            return SmartIpoAlertEvaluationResult(
                day3RemindersToAlert = emptyList(),
                updatedNotifiedDay3Ids = snapshot.notifiedDay3ReminderIds,
            )
        }
        val result = evaluateSmartIpoAlerts(
            ipos = ipos,
            day3ReminderIpoIds = snapshot.day3ReminderIpoIds,
            notifiedDay3Ids = snapshot.notifiedDay3ReminderIds,
            nowEpochMs = nowEpochMs,
        )

        if (result.day3RemindersToAlert.isNotEmpty()) {
            preferencesRepository.updateSmartAlertTracking(
                notifiedDay3ReminderIds = result.updatedNotifiedDay3Ids,
            )
            if (hasNotificationPermission(context)) {
                ensureChannels(context)
                result.day3RemindersToAlert.take(3).forEach { ipo ->
                    postDay3ClosingReminderNotification(context, ipo)
                }
            }
        }
        return result
    }

    fun postDay3ClosingReminderNotification(context: Context, ipo: IpoEntity) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val notificationId = SMART_ALERT_NOTIFICATION_BASE_ID + abs(("day3_${ipo.id}").hashCode() % 4_000)
        val qibStr = String.format(Locale.US, "%.2fx", ipo.qibSubX)
        val totalStr = String.format(Locale.US, "%.2fx", ipo.totalSubX)
        val body = "Closes today (${ipo.closeDate}) • QIB: $qibStr • Total: $totalStr. Check Day-3 QIB demand before 4:30 PM UPI cutoff."

        val builder = NotificationCompat.Builder(context, CHANNEL_SMART_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Closing Today (2 PM Check): ${ipo.companyName}")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(createDetailPendingIntent(context, ipo.id, notificationId))

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    fun postNewIpoNotification(context: Context, ipo: IpoEntity) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val notificationId = NEW_IPO_NOTIFICATION_BASE_ID + abs(ipo.id.hashCode() % 9_000)
        val priceText = if (ipo.priceHigh > 0) "Band ₹${ipo.priceLow}–₹${ipo.priceHigh}" else "Price TBA"
        val lotText = if (ipo.lotSize > 0) "Lot ${ipo.lotSize}" else "Lot TBA"
        val body = "${ipo.boardType.displayLabel} IPO • $priceText • $lotText • Opens ${ipo.openDate}"

        val builder = NotificationCompat.Builder(context, CHANNEL_NEW_IPO)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("New IPO Added: ${ipo.companyName}")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(createDetailPendingIntent(context, ipo.id, notificationId))

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    fun postSubscriptionOpenNotification(context: Context, ipo: IpoEntity) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val notificationId = OPEN_IPO_NOTIFICATION_BASE_ID + abs(ipo.id.hashCode() % 9_000)
        val priceText = if (ipo.priceHigh > 0) "₹${ipo.priceLow}–₹${ipo.priceHigh}" else "Price TBA"
        val lotText = if (ipo.lotSize > 0) "Lot ${ipo.lotSize}" else "Lot TBA"
        val body = "Subscription open (${ipo.openDate} – ${ipo.closeDate}) • $priceText • $lotText"

        val builder = NotificationCompat.Builder(context, CHANNEL_INTERESTED_OPEN)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("IPO Open Now: ${ipo.companyName}")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(createDetailPendingIntent(context, ipo.id, notificationId))

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    fun postAllotmentEventNotification(
        context: Context,
        event: AllotmentCheckEvent,
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val watch = event.watch
        when {
            event.shouldNotifyAllotted -> postAllottedNotification(context, watch)
            event.shouldNotifyNotAllotted -> postNotAllottedNotification(context, watch)
            event.shouldNotifyLive -> postAllotmentLiveNotification(context, watch)
        }
    }

    fun postAllottedNotification(context: Context, watch: AllotmentWatchEntity) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val notificationId = ALLOTMENT_NOTIFICATION_BASE_ID + abs(watch.id.hashCode() % 9_000)
        val sharesText = if (watch.sharesAllotted > 0) "${watch.sharesAllotted} shares allotted" else "Shares allotted"
        val body = "${watch.profileName} (${watch.maskedPan}) • $sharesText • Listing ${watch.listingDate}."

        val builder = NotificationCompat.Builder(context, CHANNEL_ALLOTMENT_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("IPO Allotted: ${watch.ipoName}")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(createAllotmentPendingIntent(context, notificationId))

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    fun postAllotmentLiveNotification(context: Context, watch: AllotmentWatchEntity) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val notificationId = ALLOTMENT_NOTIFICATION_BASE_ID + abs(watch.id.hashCode() % 9_000)
        val body = "${watch.profileName} (${watch.maskedPan}) • ${watch.registrarName} allotment is now live. Tap to check immediately."

        val builder = NotificationCompat.Builder(context, CHANNEL_ALLOTMENT_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Allotment Live: ${watch.ipoName}")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(createAllotmentPendingIntent(context, notificationId))

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    fun postNotAllottedNotification(context: Context, watch: AllotmentWatchEntity) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val notificationId = ALLOTMENT_NOTIFICATION_BASE_ID + abs(watch.id.hashCode() % 9_000)
        val body = "${watch.profileName} (${watch.maskedPan}) • Not allotted. Blocked UPI/ASBA funds unblock by T+2."

        val builder = NotificationCompat.Builder(context, CHANNEL_ALLOTMENT_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Allotment Update: ${watch.ipoName}")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(createAllotmentPendingIntent(context, notificationId))

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    fun postSampleAllotmentNotification(
        context: Context,
        profileName: String,
        maskedPan: String,
        ipoName: String,
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val notificationId = ALLOTMENT_NOTIFICATION_BASE_ID + 9_999
        val body = "$profileName ($maskedPan) • Private instant allotment alerts are active on this device."

        val builder = NotificationCompat.Builder(context, CHANNEL_ALLOTMENT_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Allotment Alert Ready: $ipoName")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(createAllotmentPendingIntent(context, notificationId))

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    suspend fun fetchNewsThumbnailBitmap(
        context: Context,
        imageUrl: String,
    ): Bitmap? {
        val cleanUrl = imageUrl.trim()
        if (cleanUrl.isBlank()) return null
        return withTimeoutOrNull(2_500L) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val loader = IpoImageLoader.get(context)
                    val request = ImageRequest.Builder(context)
                        .data(cleanUrl)
                        .size(256, 256)
                        .allowHardware(false)
                        .build()
                    val result = loader.execute(request) as? SuccessResult ?: return@runCatching null
                    val rawBitmap = result.drawable.toBitmap()
                    cropSquareThumbnail(rawBitmap, sizePx = 192)
                }.getOrNull()
            }
        }
    }

    internal fun cropSquareThumbnail(
        source: Bitmap,
        sizePx: Int = 192,
    ): Bitmap? {
        if (source.width <= 0 || source.height <= 0 || sizePx <= 0) return null
        val minSide = minOf(source.width, source.height)
        val left = (source.width - minSide) / 2
        val top = (source.height - minSide) / 2
        val srcRect = Rect(left, top, left + minSide, top + minSide)
        val dstRect = Rect(0, 0, sizePx, sizePx)
        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, srcRect, dstRect, paint)
        return output
    }

    fun postNewsAlertNotification(
        context: Context,
        article: IpoNewsArticle,
        additionalArticleCount: Int = 0,
        thumbnailBitmap: Bitmap? = null,
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val notificationId = NEWS_NOTIFICATION_BASE_ID + abs(article.id.hashCode() % 9_000)
        postNewsStyleNotification(
            context = context,
            article = article,
            notificationId = notificationId,
            priority = NotificationCompat.PRIORITY_DEFAULT,
            thumbnailBitmap = thumbnailBitmap,
        )
    }

    fun postSampleNewsAlertNotification(
        context: Context,
        article: IpoNewsArticle,
        thumbnailBitmap: Bitmap? = null,
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val notificationId = NEWS_NOTIFICATION_BASE_ID + 9_999
        postNewsStyleNotification(
            context = context,
            article = article,
            notificationId = notificationId,
            priority = NotificationCompat.PRIORITY_HIGH,
            thumbnailBitmap = thumbnailBitmap,
        )
    }

    private fun postNewsStyleNotification(
        context: Context,
        article: IpoNewsArticle,
        notificationId: Int,
        priority: Int,
        thumbnailBitmap: Bitmap?,
    ) {
        val cleanTitle = article.title.trim()
        val builder = NotificationCompat.Builder(context, CHANNEL_NEWS_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(cleanTitle)
            .setStyle(NotificationCompat.BigTextStyle().setBigContentTitle(cleanTitle))
            .setPriority(priority)
            .setAutoCancel(true)
            .setContentIntent(createNewsPendingIntent(context, article.id, notificationId))

        if (thumbnailBitmap != null) {
            builder.setLargeIcon(thumbnailBitmap)
        }

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    fun schedulePeriodicSync(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        if (scheduler.getPendingJob(SYNC_JOB_ID) != null) return

        val component = ComponentName(context, IpoSyncJobService::class.java)
        val jobInfo = JobInfo.Builder(SYNC_JOB_ID, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(PERIODIC_INTERVAL_MS)
            .setRequiresBatteryNotLow(true)
            .setPersisted(true)
            .build()

        runCatching { scheduler.schedule(jobInfo) }
    }

    fun scheduleAllotmentMonitor(context: Context, enabled: Boolean) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        if (!enabled) {
            runCatching { scheduler.cancel(ALLOTMENT_JOB_ID) }
            return
        }
        if (scheduler.getPendingJob(ALLOTMENT_JOB_ID) != null) return

        val component = ComponentName(context, AllotmentMonitorJobService::class.java)
        val jobInfo = JobInfo.Builder(ALLOTMENT_JOB_ID, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(ALLOTMENT_CHECK_INTERVAL_MS)
            .setPersisted(true)
            .build()

        runCatching { scheduler.schedule(jobInfo) }
    }

    private fun createDetailPendingIntent(
        context: Context,
        ipoId: String,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_IPO_ID, ipoId)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun createAllotmentPendingIntent(
        context: Context,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_ALLOTMENT_ALERTS, true)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun createNewsPendingIntent(
        context: Context,
        articleId: String?,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_NEWS_TAB, true)
            if (!articleId.isNullOrBlank()) {
                putExtra(EXTRA_NEWS_ARTICLE_ID, articleId)
            }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
