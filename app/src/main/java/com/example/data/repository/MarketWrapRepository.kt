package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.MarketWrapSnapshot
import com.example.data.model.UsMarketWrapSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Fetches live India & USA Daily Market Wrap snapshots from the cached IPO Guruji WordPress
 * REST endpoints using a Cache-First (Stale-While-Revalidate) strategy backed by SharedPreferences
 * and a 15-minute freshness window so screens render in <50ms with silent background refresh.
 */
class MarketWrapRepository(
    context: Context? = null,
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val endpointUrl: String = MARKET_WRAP_ENDPOINT,
    private val usEndpointUrl: String = US_MARKET_WRAP_ENDPOINT,
    private val cacheTtlMs: Long = DEFAULT_CACHE_TTL_MS,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private val prefs: SharedPreferences? = context?.applicationContext
        ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val indiaMutex = Mutex()
    private val usMutex = Mutex()

    @Volatile private var cachedSnapshot: MarketWrapSnapshot? = null
    @Volatile private var cachedAtMs: Long = 0L
    @Volatile private var indiaHydratedFromDisk: Boolean = false

    @Volatile private var cachedUsSnapshot: UsMarketWrapSnapshot? = null
    @Volatile private var cachedUsAtMs: Long = 0L
    @Volatile private var usHydratedFromDisk: Boolean = false

    fun getCachedSnapshot(): MarketWrapSnapshot? {
        if (!indiaHydratedFromDisk) {
            hydrateIndiaFromDisk()
        }
        return cachedSnapshot
    }

    fun getCachedUsSnapshot(): UsMarketWrapSnapshot? {
        if (!usHydratedFromDisk) {
            hydrateUsFromDisk()
        }
        return cachedUsSnapshot
    }

    fun isIndiaCacheFresh(nowMs: Long = clockMs()): Boolean {
        val current = getCachedSnapshot() ?: return false
        return current.sessionDate.isNotBlank() && (nowMs - cachedAtMs) in 0 until cacheTtlMs
    }

    fun isUsCacheFresh(nowMs: Long = clockMs()): Boolean {
        val current = getCachedUsSnapshot() ?: return false
        return current.sessionDate.isNotBlank() && (nowMs - cachedUsAtMs) in 0 until cacheTtlMs
    }

    suspend fun prefetchAll() = withContext(Dispatchers.IO) {
        coroutineScope {
            val indiaJob = async {
                if (!isIndiaCacheFresh()) {
                    fetchMarketWrap(forceRefresh = false)
                }
            }
            val usJob = async {
                if (!isUsCacheFresh()) {
                    fetchUsMarketWrap(forceRefresh = false)
                }
            }
            indiaJob.await()
            usJob.await()
        }
    }

    suspend fun fetchMarketWrap(forceRefresh: Boolean = false): Result<MarketWrapSnapshot> =
        withContext(Dispatchers.IO) {
            indiaMutex.withLock {
                if (!indiaHydratedFromDisk) hydrateIndiaFromDisk()
                val now = clockMs()
                val current = cachedSnapshot
                if (!forceRefresh && current != null && (now - cachedAtMs) in 0 until cacheTtlMs) {
                    return@withContext Result.success(current)
                }

                try {
                    val bodyText = executeGetJson(endpointUrl)
                    val parsed = parseMarketWrapJson(bodyText)
                    val savedAt = clockMs()
                    cachedSnapshot = parsed
                    cachedAtMs = savedAt
                    persistIndiaToDisk(bodyText, savedAt)
                    Result.success(parsed)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Result.failure(t)
                }
            }
        }

    suspend fun fetchUsMarketWrap(forceRefresh: Boolean = false): Result<UsMarketWrapSnapshot> =
        withContext(Dispatchers.IO) {
            usMutex.withLock {
                if (!usHydratedFromDisk) hydrateUsFromDisk()
                val now = clockMs()
                val current = cachedUsSnapshot
                if (!forceRefresh && current != null && (now - cachedUsAtMs) in 0 until cacheTtlMs) {
                    return@withContext Result.success(current)
                }

                try {
                    val bodyText = executeGetJson(usEndpointUrl)
                    val parsed = parseUsMarketWrapJson(bodyText)
                    val savedAt = clockMs()
                    cachedUsSnapshot = parsed
                    cachedUsAtMs = savedAt
                    persistUsToDisk(bodyText, savedAt)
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
                throw IOException("Market Wrap server responded with HTTP ${response.code}")
            }
            val bodyText = response.body?.string()?.trim().orEmpty()
            if (bodyText.isEmpty()) {
                throw IOException("Market Wrap response body was empty")
            }
            return bodyText
        }
    }

    private fun hydrateIndiaFromDisk() {
        indiaHydratedFromDisk = true
        val raw = prefs?.getString(KEY_INDIA_JSON, null)?.takeIf { it.isNotBlank() } ?: return
        val ts = prefs?.getLong(KEY_INDIA_TS, 0L) ?: 0L
        runCatching { parseMarketWrapJson(raw) }.onSuccess { parsed ->
            cachedSnapshot = parsed
            cachedAtMs = ts
        }
    }

    private fun hydrateUsFromDisk() {
        usHydratedFromDisk = true
        val raw = prefs?.getString(KEY_US_JSON, null)?.takeIf { it.isNotBlank() } ?: return
        val ts = prefs?.getLong(KEY_US_TS, 0L) ?: 0L
        runCatching { parseUsMarketWrapJson(raw) }.onSuccess { parsed ->
            cachedUsSnapshot = parsed
            cachedUsAtMs = ts
        }
    }

    private fun persistIndiaToDisk(rawJson: String, timestampMs: Long) {
        prefs?.edit()
            ?.putString(KEY_INDIA_JSON, rawJson)
            ?.putLong(KEY_INDIA_TS, timestampMs)
            ?.apply()
    }

    private fun persistUsToDisk(rawJson: String, timestampMs: Long) {
        prefs?.edit()
            ?.putString(KEY_US_JSON, rawJson)
            ?.putLong(KEY_US_TS, timestampMs)
            ?.apply()
    }

    companion object {
        const val MARKET_WRAP_ENDPOINT = "https://ipoguruji.org/wp-json/ipo-guruji/v1/market-wrap"
        const val US_MARKET_WRAP_ENDPOINT = "https://ipoguruji.org/wp-json/ipo-guruji/v1/us-market-wrap"
        const val DEFAULT_CACHE_TTL_MS = 15 * 60 * 1000L

        private const val PREFS_NAME = "ipo_guruji_market_wrap_cache"
        private const val KEY_INDIA_JSON = "india_wrap_json"
        private const val KEY_INDIA_TS = "india_wrap_ts"
        private const val KEY_US_JSON = "us_wrap_json"
        private const val KEY_US_TS = "us_wrap_ts"

        val json: Json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            isLenient = true
        }

        fun parseMarketWrapJson(rawJson: String): MarketWrapSnapshot =
            json.decodeFromString(MarketWrapSnapshot.serializer(), rawJson)

        fun parseUsMarketWrapJson(rawJson: String): UsMarketWrapSnapshot =
            json.decodeFromString(UsMarketWrapSnapshot.serializer(), rawJson)

        private fun defaultHttpClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .callTimeout(15, TimeUnit.SECONDS)
                .build()
    }
}
