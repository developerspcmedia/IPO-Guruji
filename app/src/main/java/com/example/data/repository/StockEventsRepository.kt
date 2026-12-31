package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.StockEventItem
import com.example.data.model.StockEventsResponse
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
 * Fetches corporate Stock Market Events (Dividends, Bonus, Split, Rights, Results)
 * from the cached WordPress REST endpoint with a 6-hour SharedPreferences cache so
 * reopening the screen is instant and minimizes server load.
 */
class StockEventsRepository(
    context: Context? = null,
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val endpointUrl: String = STOCK_EVENTS_ENDPOINT,
    private val cacheTtlMs: Long = DEFAULT_CACHE_TTL_MS,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private val prefs: SharedPreferences? = context?.applicationContext
        ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val mutex = Mutex()

    @Volatile private var cachedResponse: StockEventsResponse? = null
    @Volatile private var cachedAtMs: Long = 0L
    @Volatile private var hydratedFromDisk: Boolean = false

    fun getCachedResponse(): StockEventsResponse? {
        if (!hydratedFromDisk) {
            hydrateFromDisk()
        }
        return cachedResponse
    }

    fun isCacheFresh(nowMs: Long = clockMs()): Boolean {
        val current = getCachedResponse() ?: return false
        return current.events.isNotEmpty() && (nowMs - cachedAtMs) in 0 until cacheTtlMs
    }

    suspend fun fetchStockEvents(forceRefresh: Boolean = false): Result<StockEventsResponse> =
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
                    val parsed = parseStockEventsJson(bodyText)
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
                throw IOException("Stock events server responded with HTTP ${response.code}")
            }
            val bodyText = response.body?.string()?.trim().orEmpty()
            if (bodyText.isEmpty()) {
                throw IOException("Stock events response body was empty")
            }
            return bodyText
        }
    }

    private fun hydrateFromDisk() {
        hydratedFromDisk = true
        val raw = prefs?.getString(KEY_EVENTS_JSON, null)?.takeIf { it.isNotBlank() } ?: return
        val ts = prefs?.getLong(KEY_EVENTS_TS, 0L) ?: 0L
        runCatching { parseStockEventsJson(raw) }.onSuccess { parsed ->
            cachedResponse = parsed
            cachedAtMs = ts
        }
    }

    private fun persistToDisk(rawJson: String, timestampMs: Long) {
        prefs?.edit()
            ?.putString(KEY_EVENTS_JSON, rawJson)
            ?.putLong(KEY_EVENTS_TS, timestampMs)
            ?.apply()
    }

    companion object {
        const val STOCK_EVENTS_ENDPOINT = "https://ipoguruji.org/wp-json/ipo-guruji/v1/stock-events"
        const val DEFAULT_CACHE_TTL_MS = 6L * 60L * 60L * 1000L

        private const val PREFS_NAME = "ipo_guruji_stock_events_cache"
        private const val KEY_EVENTS_JSON = "stock_events_json"
        private const val KEY_EVENTS_TS = "stock_events_ts"

        val json: Json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            isLenient = true
        }

        fun parseStockEventsJson(rawJson: String): StockEventsResponse {
            val raw = json.decodeFromString(StockEventsResponse.serializer(), rawJson)
            val cleaned = raw.events
                .filter { it.eventType != null && it.company.isNotBlank() && it.date.isNotBlank() }
                .sortedWith(compareBy<StockEventItem>({ it.date }, { it.company.lowercase() }))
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
