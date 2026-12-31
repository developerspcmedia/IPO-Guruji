package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.EconomicCalendarResponse
import com.example.data.model.EconomicEventItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Fetches live macro Economic Calendar releases from the cached IPO Guruji WordPress
 * REST endpoint with a 6-hour SharedPreferences cache for instant load and low server load.
 */
class EconomicCalendarRepository(
    context: Context? = null,
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val endpointUrl: String = ECONOMIC_CALENDAR_ENDPOINT,
    private val cacheTtlMs: Long = DEFAULT_CACHE_TTL_MS,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private val prefs: SharedPreferences? = context?.applicationContext
        ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val mutex = Mutex()

    @Volatile private var cachedResponse: EconomicCalendarResponse? = null
    @Volatile private var cachedAtMs: Long = 0L
    @Volatile private var hydratedFromDisk: Boolean = false

    fun getCachedResponse(): EconomicCalendarResponse? {
        if (!hydratedFromDisk) {
            hydrateFromDisk()
        }
        return cachedResponse
    }

    fun isCacheFresh(nowMs: Long = clockMs()): Boolean {
        val current = getCachedResponse() ?: return false
        return current.events.isNotEmpty() && (nowMs - cachedAtMs) in 0 until cacheTtlMs
    }

    suspend fun fetchEconomicCalendar(forceRefresh: Boolean = false): Result<EconomicCalendarResponse> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                if (!hydratedFromDisk) hydrateFromDisk()
                val now = clockMs()
                val current = cachedResponse
                if (!forceRefresh && current != null && (now - cachedAtMs) in 0 until cacheTtlMs) {
                    return@withContext Result.success(current)
                }

                try {
                    val bodyText = executeGetJson(endpointUrl)
                    val parsed = parseEconomicCalendarJson(bodyText)
                    val savedAt = clockMs()
                    cachedResponse = parsed
                    cachedAtMs = savedAt
                    persistToDisk(bodyText, savedAt)
                    Result.success(parsed)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Result.failure(t)
                }
            }
        }

    private fun executeGetJson(url: String): String {
        val request = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Economic calendar server responded with HTTP ${response.code}")
            }
            val bodyText = response.body?.string()?.trim().orEmpty()
            if (bodyText.isEmpty()) {
                throw IOException("Economic calendar response body was empty")
            }
            return bodyText
        }
    }

    private fun hydrateFromDisk() {
        hydratedFromDisk = true
        val raw = prefs?.getString(KEY_JSON, null)?.takeIf { it.isNotBlank() } ?: return
        val ts = prefs?.getLong(KEY_TS, 0L) ?: 0L
        runCatching { parseEconomicCalendarJson(raw) }.onSuccess { parsed ->
            cachedResponse = parsed
            cachedAtMs = ts
        }
    }

    private fun persistToDisk(rawJson: String, timestampMs: Long) {
        prefs?.edit()
            ?.putString(KEY_JSON, rawJson)
            ?.putLong(KEY_TS, timestampMs)
            ?.apply()
    }

    companion object {
        const val ECONOMIC_CALENDAR_ENDPOINT = "https://ipoguruji.org/wp-json/ipo-guruji/v1/economic-calendar"
        const val DEFAULT_CACHE_TTL_MS = 6L * 60L * 60L * 1000L

        private const val PREFS_NAME = "ipo_guruji_economic_calendar_cache"
        private const val KEY_JSON = "economic_calendar_json"
        private const val KEY_TS = "economic_calendar_ts"

        val json: Json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            isLenient = true
        }

        fun parseEconomicCalendarJson(rawJson: String): EconomicCalendarResponse {
            val raw = json.decodeFromString(EconomicCalendarResponse.serializer(), rawJson)
            val cleaned = raw.events
                .filter { it.title.isNotBlank() && it.date.isNotBlank() }
                .sortedWith(compareBy<EconomicEventItem>({ it.date }, { it.sortTs }, { it.title.lowercase() }))
            return raw.copy(events = cleaned)
        }

        private fun defaultHttpClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .callTimeout(15, TimeUnit.SECONDS)
                .build()
    }
}
