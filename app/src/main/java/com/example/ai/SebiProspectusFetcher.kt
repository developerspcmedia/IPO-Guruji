package com.example.ai

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val SEBI_TAG = "SebiProspectusFetcher"

enum class AdminAiSourceKind(val label: String) {
    SEBI_PROSPECTUS_PDF("SEBI Final Prospectus PDF"),
    SEBI_RHP_PDF("SEBI RHP PDF"),
    SEBI_DRHP_PDF("SEBI DRHP PDF"),
    GEMINI_FALLBACK("Gemini Fallback (No SEBI PDF)"),
}

sealed interface SebiPdfFetchResult {
    data class Found(
        val pdfBytes: ByteArray,
        val sourceKind: AdminAiSourceKind,
        val detailPageUrl: String,
        val pdfUrl: String,
        val documentTitle: String,
    ) : SebiPdfFetchResult

    data class Unavailable(
        val reason: String,
        val detectedDetailUrl: String = "",
    ) : SebiPdfFetchResult
}

data class SebiListingCandidate(
    val title: String,
    val detailUrl: String,
    val sourceKind: AdminAiSourceKind,
)

/**
 * Fetches official Indian IPO filings directly from SEBI's website (`sebi.gov.in`):
 * - Priority: Final Prospectus (`smid=12`) -> RHP (`smid=11`) -> DRHP (`smid=10`)
 * - Strictly enforces HTTPS on `sebi.gov.in` / `www.sebi.gov.in` across all hops
 * - Extracts the official `.pdf` attachment from SEBI detail pages (including `?file=` viewer iframes)
 * - Enforces an 18 MB inline PDF size ceiling (under Firebase AI Logic's 20 MB multimodal cap) and `%PDF-` header check
 */
class SebiProspectusFetcher(
    private val fetchText: suspend (String) -> TextFetchResult = ::defaultFetchText,
    private val fetchBytes: suspend (String, Int) -> BytesFetchResult = ::defaultFetchBytes,
) {

    data class TextFetchResult(
        val ok: Boolean,
        val body: String = "",
        val finalUrl: String = "",
        val error: String = "",
    )

    data class BytesFetchResult(
        val ok: Boolean,
        val bytes: ByteArray = ByteArray(0),
        val error: String = "",
        val tooLarge: Boolean = false,
    )

    suspend fun resolveAndDownloadPdf(
        companyName: String,
        explicitSebiUrl: String = "",
        prospectusUrl: String = "",
        rhpUrl: String = "",
        drhpUrl: String = "",
        onProgress: (String) -> Unit = {},
    ): SebiPdfFetchResult {
        val cleanCompany = companyName.trim()

        // 1. Check explicit admin-entered URL first, then synced URLs in strict priority:
        //    Final Prospectus -> RHP -> DRHP
        val prioritizedCandidate = pickPrioritizedCandidate(
            explicitSebiUrl = explicitSebiUrl,
            prospectusUrl = prospectusUrl,
            rhpUrl = rhpUrl,
            drhpUrl = drhpUrl,
        )

        var resolvedDetailUrl = prioritizedCandidate?.first.orEmpty()
        var resolvedSourceKind = prioritizedCandidate?.second ?: AdminAiSourceKind.SEBI_RHP_PDF
        var resolvedTitle = cleanCompany

        // If the admin typed a non-empty URL that fails SEBI validation, report cleanly instead of ignoring it
        if (explicitSebiUrl.trim().isNotEmpty() && !isValidSebiUrl(explicitSebiUrl.trim())) {
            return SebiPdfFetchResult.Unavailable(
                reason = "Only official https://www.sebi.gov.in filing URLs are allowed. Clear the URL box to auto-search SEBI, or paste a valid SEBI link.",
            )
        }

        // 2. If no synced or entered SEBI URL exists, search SEBI Public Issues lists in priority order:
        //    Final Prospectus (smid=12) -> RHP (smid=11) -> DRHP (smid=10)
        if (resolvedDetailUrl.isBlank()) {
            onProgress("Searching SEBI website (Prospectus → RHP → DRHP)…")
            val discovered = searchSebiForCompany(cleanCompany)
            if (discovered == null) {
                return SebiPdfFetchResult.Unavailable(
                    reason = "No matching filing found on SEBI's website for \"$cleanCompany\" (common for SME IPOs or very early filings). You can paste a direct SEBI URL above or continue with Gemini fallback.",
                )
            }
            resolvedDetailUrl = discovered.detailUrl
            resolvedSourceKind = discovered.sourceKind
            resolvedTitle = discovered.title
        }

        // 3. Resolve detail page HTML -> official SEBI PDF URL (or use directly if already a SEBI .pdf URL)
        val pdfUrl: String = if (isValidSebiPdfUrl(resolvedDetailUrl)) {
            resolvedDetailUrl
        } else {
            onProgress("Opening SEBI ${shortKindLabel(resolvedSourceKind)} page…")
            val detailResp = fetchText(resolvedDetailUrl)
            if (!detailResp.ok || detailResp.body.isBlank()) {
                return SebiPdfFetchResult.Unavailable(
                    reason = "Could not load SEBI filing page (${detailResp.error.ifBlank { "network error" }}). Retry or continue with Gemini fallback.",
                    detectedDetailUrl = resolvedDetailUrl,
                )
            }
            val effectiveBase = detailResp.finalUrl.ifBlank { resolvedDetailUrl }
            val extractedPdf = findBestSebiPdfUrl(detailResp.body, effectiveBase)
            if (extractedPdf == null) {
                return SebiPdfFetchResult.Unavailable(
                    reason = "SEBI filing page was found, but no downloadable SEBI PDF attachment was detected on the page. Continue with Gemini fallback or paste the direct SEBI PDF URL.",
                    detectedDetailUrl = resolvedDetailUrl,
                )
            }
            extractedPdf
        }

        // 4. Download the official SEBI PDF (with 1 retry on transient network/timeout failure)
        onProgress("Downloading ${resolvedSourceKind.label}…")
        var download = fetchBytes(pdfUrl, MAX_SEBI_INLINE_PDF_BYTES)
        if (!download.ok && !download.tooLarge) {
            Log.w(SEBI_TAG, "SEBI PDF download failed (${download.error}); retrying once after ${RETRY_DELAY_MS}ms")
            delay(RETRY_DELAY_MS)
            onProgress("Retrying ${resolvedSourceKind.label} download…")
            download = fetchBytes(pdfUrl, MAX_SEBI_INLINE_PDF_BYTES)
        }

        if (!download.ok) {
            val message = if (download.tooLarge) {
                "SEBI ${shortKindLabel(resolvedSourceKind)} PDF exceeds the 18 MB inline analysis limit. Try pasting an Abridged Prospectus SEBI PDF link or continue with Gemini fallback."
            } else {
                "SEBI PDF download failed (${download.error.ifBlank { "timeout or network error" }}). Retry or continue with Gemini fallback."
            }
            return SebiPdfFetchResult.Unavailable(
                reason = message,
                detectedDetailUrl = resolvedDetailUrl,
            )
        }

        if (!hasPdfMagicHeader(download.bytes)) {
            return SebiPdfFetchResult.Unavailable(
                reason = "SEBI returned a non-PDF response instead of the prospectus file. Continue with Gemini fallback or paste a direct SEBI PDF link.",
                detectedDetailUrl = resolvedDetailUrl,
            )
        }

        return SebiPdfFetchResult.Found(
            pdfBytes = download.bytes,
            sourceKind = resolvedSourceKind,
            detailPageUrl = resolvedDetailUrl,
            pdfUrl = pdfUrl,
            documentTitle = resolvedTitle,
        )
    }

    private suspend fun searchSebiForCompany(companyName: String): SebiListingCandidate? {
        if (companyName.length < 2) return null
        val listsInPriorityOrder = listOf(
            SEBI_FINAL_LIST_URL to AdminAiSourceKind.SEBI_PROSPECTUS_PDF,
            SEBI_RHP_LIST_URL to AdminAiSourceKind.SEBI_RHP_PDF,
            SEBI_DRAFT_LIST_URL to AdminAiSourceKind.SEBI_DRHP_PDF,
        )
        for ((listUrl, kind) in listsInPriorityOrder) {
            val resp = fetchText(listUrl)
            if (!resp.ok || resp.body.isBlank()) continue
            val entries = extractSebiListingEntries(
                html = resp.body,
                baseUrl = resp.finalUrl.ifBlank { listUrl },
                expectedKind = kind,
            )
            val match = findBestCompanyMatch(companyName, entries)
            if (match != null) {
                return match
            }
        }
        return null
    }

    companion object {
        const val SEBI_FINAL_LIST_URL =
            "https://www.sebi.gov.in/sebiweb/home/HomeAction.do?doListing=yes&sid=3&ssid=15&smid=12"
        const val SEBI_RHP_LIST_URL =
            "https://www.sebi.gov.in/sebiweb/home/HomeAction.do?doListing=yes&sid=3&ssid=15&smid=11"
        const val SEBI_DRAFT_LIST_URL =
            "https://www.sebi.gov.in/sebiweb/home/HomeAction.do?doListing=yes&sid=3&ssid=15&smid=10"

        // Firebase AI Logic inline media ceiling is 20 MB; keep a safe 18 MB cap for SEBI PDFs.
        const val MAX_SEBI_INLINE_PDF_BYTES: Int = 18 * 1024 * 1024
        private const val MAX_SEBI_REDIRECTS = 3
        private const val RETRY_DELAY_MS = 2_000L
        private const val SEBI_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        private val ALLOWED_SEBI_HOSTS = setOf("sebi.gov.in", "www.sebi.gov.in")
        private val REJECTED_TITLE_MODIFIERS = Regex("\\b(?:addendum|corrigendum|notice|price[\\s-]+band|errata)\\b", RegexOption.IGNORE_CASE)
        private val ANCHOR_REGEX = Regex(
            "<a\\b[^>]*\\bhref\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>(.*?)</a>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        private val EMBED_SRC_REGEX = Regex(
            "<(?:iframe|embed|object)\\b[^>]*\\b(?:src|data)\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        private val INLINE_SEBI_PDF_REGEX = Regex(
            "https://(?:www\\.)?sebi\\.gov\\.in/[^\\s\"'<>()]+?\\.pdf(?:\\?[^\\s\"'<>()]*)?",
            RegexOption.IGNORE_CASE,
        )
        private val HTML_TAG_REGEX = Regex("<[^>]+>")
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")

        private val STOP_WORDS = setOf(
            "limited", "ltd", "private", "pvt", "india", "indian", "ipo",
            "the", "and", "of", "for", "co", "company", "corp", "corporation",
            "rhp", "drhp", "prospectus", "draft", "red", "herring", "abridged",
            "final", "sebi", "public", "issue", "offer", "document",
        )

        private val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
        }

        fun pickPrioritizedSebiUrl(
            prospectusUrl: String,
            rhpUrl: String,
            drhpUrl: String,
        ): Pair<String, AdminAiSourceKind>? = pickPrioritizedCandidate(
            explicitSebiUrl = "",
            prospectusUrl = prospectusUrl,
            rhpUrl = rhpUrl,
            drhpUrl = drhpUrl,
        )

        internal fun pickPrioritizedCandidate(
            explicitSebiUrl: String,
            prospectusUrl: String,
            rhpUrl: String,
            drhpUrl: String,
        ): Pair<String, AdminAiSourceKind>? {
            val explicit = explicitSebiUrl.trim()
            if (explicit.isNotEmpty() && isValidSebiUrl(explicit)) {
                return explicit to inferSourceKindFromUrl(explicit)
            }
            val pro = prospectusUrl.trim()
            if (pro.isNotEmpty() && isValidSebiUrl(pro)) {
                return pro to AdminAiSourceKind.SEBI_PROSPECTUS_PDF
            }
            val rhp = rhpUrl.trim()
            if (rhp.isNotEmpty() && isValidSebiUrl(rhp)) {
                return rhp to AdminAiSourceKind.SEBI_RHP_PDF
            }
            val drhp = drhpUrl.trim()
            if (drhp.isNotEmpty() && isValidSebiUrl(drhp)) {
                return drhp to AdminAiSourceKind.SEBI_DRHP_PDF
            }
            return null
        }

        internal fun inferSourceKindFromUrl(url: String): AdminAiSourceKind {
            val lower = url.lowercase(Locale.US)
            return when {
                "drhp" in lower || "draft-red-herring" in lower || "smid=10" in lower ->
                    AdminAiSourceKind.SEBI_DRHP_PDF
                "rhp" in lower || "red-herring" in lower || "smid=11" in lower ->
                    AdminAiSourceKind.SEBI_RHP_PDF
                else -> AdminAiSourceKind.SEBI_PROSPECTUS_PDF
            }
        }

        fun shortKindLabel(kind: AdminAiSourceKind): String = when (kind) {
            AdminAiSourceKind.SEBI_PROSPECTUS_PDF -> "Final Prospectus"
            AdminAiSourceKind.SEBI_RHP_PDF -> "RHP"
            AdminAiSourceKind.SEBI_DRHP_PDF -> "DRHP"
            AdminAiSourceKind.GEMINI_FALLBACK -> "Gemini Fallback"
        }

        /**
         * Validates that a URL is strictly HTTPS on `sebi.gov.in` or `www.sebi.gov.in`
         * with no userinfo and no custom port.
         */
        fun isValidSebiUrl(rawUrl: String?, requirePdf: Boolean = false): Boolean {
            val trimmed = rawUrl?.trim().orEmpty()
            if (trimmed.isEmpty()) return false
            return try {
                val uri = URI(trimmed)
                if (!uri.scheme.equals("https", ignoreCase = true)) return false
                if (!uri.userInfo.isNullOrEmpty()) return false
                if (uri.port != -1) return false
                val host = uri.host?.lowercase(Locale.US) ?: return false
                if (host !in ALLOWED_SEBI_HOSTS) return false
                if (requirePdf) {
                    val path = uri.path?.lowercase(Locale.US).orEmpty()
                    if (!path.endsWith(".pdf")) return false
                }
                true
            } catch (_: Exception) {
                false
            }
        }

        fun isValidSebiPdfUrl(rawUrl: String?): Boolean = isValidSebiUrl(rawUrl, requirePdf = true)

        internal fun extractSebiListingEntries(
            html: String,
            baseUrl: String,
            expectedKind: AdminAiSourceKind,
        ): List<SebiListingCandidate> {
            if (html.isBlank()) return emptyList()
            val results = mutableListOf<SebiListingCandidate>()
            val seenUrls = HashSet<String>()

            for (match in ANCHOR_REGEX.findAll(html)) {
                val rawHref = match.groupValues[1].trim()
                val rawText = decodeBasicEntities(
                    HTML_TAG_REGEX.replace(match.groupValues[2], " "),
                ).replace(WHITESPACE_REGEX, " ").trim()

                if (rawText.length < 3) continue
                if (REJECTED_TITLE_MODIFIERS.containsMatchIn(rawText)) continue

                val resolved = resolveUrl(baseUrl, rawHref) ?: continue
                if (!isValidSebiUrl(resolved, requirePdf = false)) continue
                if (isValidSebiPdfUrl(resolved)) continue
                val lowerUrl = resolved.lowercase(Locale.US)
                if (!lowerUrl.contains("/filings/public-issues/")) continue
                if (!seenUrls.add(resolved)) continue

                val matchesExpected = matchesFilingKind(rawText, expectedKind)
                if (matchesExpected) {
                    results.add(
                        SebiListingCandidate(
                            title = rawText,
                            detailUrl = resolved,
                            sourceKind = expectedKind,
                        ),
                    )
                }
            }
            return results
        }

        internal fun findBestCompanyMatch(
            companyName: String,
            candidates: List<SebiListingCandidate>,
        ): SebiListingCandidate? {
            val queryTokens = normalizeCompanyTokens(companyName)
            if (queryTokens.isEmpty()) return null
            val queryJoined = queryTokens.joinToString("")

            var best: SebiListingCandidate? = null
            var bestScore = 0.0

            for (candidate in candidates) {
                val issuerTitle = stripDocumentSuffix(candidate.title)
                val candTokens = normalizeCompanyTokens(issuerTitle)
                if (candTokens.isEmpty()) continue
                val candJoined = candTokens.joinToString("")

                // Exact canonical match wins immediately
                if (candJoined == queryJoined) {
                    return candidate
                }

                val overlap = queryTokens.count { it in candTokens }
                if (overlap == 0) continue

                val queryCoverage = overlap.toDouble() / queryTokens.size.toDouble()
                val candCoverage = overlap.toDouble() / candTokens.size.toDouble()

                // Guard against weak single-word false matches on multi-word names
                val validMatch = when {
                    queryTokens.size == 1 -> candTokens.size == 1 || (queryTokens[0].length >= 5 && overlap == 1 && candCoverage >= 0.5)
                    queryTokens.size == 2 -> overlap == 2
                    else -> overlap >= 2 && queryCoverage >= 0.65 && candCoverage >= 0.5
                }
                if (!validMatch) continue

                val score = (queryCoverage * 0.6) + (candCoverage * 0.4)
                if (score > bestScore) {
                    bestScore = score
                    best = candidate
                }
            }
            return best
        }

        internal fun findBestSebiPdfUrl(html: String, baseUrl: String): String? {
            if (html.isBlank()) return null
            val scored = linkedMapOf<String, Int>()

            fun consider(rawHref: String?, label: String) {
                val pdfUrl = resolveMaybeSebiPdfUrl(rawHref, baseUrl) ?: return
                val score = scoreSebiPdfCandidate(label, pdfUrl) ?: return
                val existing = scored[pdfUrl]
                if (existing == null || score < existing) {
                    scored[pdfUrl] = score
                }
            }

            for (match in ANCHOR_REGEX.findAll(html)) {
                val href = match.groupValues[1]
                val text = decodeBasicEntities(HTML_TAG_REGEX.replace(match.groupValues[2], " "))
                consider(href, text)
            }

            for (match in EMBED_SRC_REGEX.findAll(html)) {
                consider(match.groupValues[1], "")
            }

            for (match in INLINE_SEBI_PDF_REGEX.findAll(html)) {
                consider(match.value, "")
            }

            return scored.entries
                .sortedWith(compareBy<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .firstOrNull()
                ?.key
        }

        internal fun hasPdfMagicHeader(bytes: ByteArray): Boolean {
            if (bytes.size < 5) return false
            val limit = minOf(bytes.size, 1024)
            val probe = String(bytes, 0, limit, Charsets.ISO_8859_1)
            return probe.contains("%PDF-")
        }

        private fun matchesFilingKind(title: String, kind: AdminAiSourceKind): Boolean {
            val lower = title.lowercase(Locale.US)
            val hasDrhp = Regex("\\bdrhp\\b").containsMatchIn(lower) ||
                Regex("\\bdraft\\s+red\\s+herring\\b").containsMatchIn(lower)
            val hasRhp = Regex("\\brhp\\b").containsMatchIn(lower) ||
                Regex("\\bred\\s+herring\\b").containsMatchIn(lower)
            val hasProspectus = Regex("\\bprospectus\\b").containsMatchIn(lower)

            return when (kind) {
                AdminAiSourceKind.SEBI_DRHP_PDF -> hasDrhp
                AdminAiSourceKind.SEBI_RHP_PDF -> !hasDrhp && hasRhp
                AdminAiSourceKind.SEBI_PROSPECTUS_PDF -> !hasDrhp && !hasRhp && hasProspectus
                AdminAiSourceKind.GEMINI_FALLBACK -> false
            }
        }

        private fun stripDocumentSuffix(rawTitle: String): String {
            val beforeDash = rawTitle.split(Regex("\\s+[-–—]\\s+"), limit = 2).firstOrNull().orEmpty()
            return beforeDash.ifBlank { rawTitle }.trim()
        }

        internal fun normalizeCompanyTokens(raw: String): List<String> {
            return raw.lowercase(Locale.US)
                .replace("&", " and ")
                .split(NON_ALNUM_REGEX)
                .map { it.trim() }
                .filter { it.length >= 2 && it !in STOP_WORDS }
        }

        private fun resolveMaybeSebiPdfUrl(rawHref: String?, baseUrl: String): String? {
            val trimmed = decodeBasicEntities(rawHref.orEmpty()).trim()
            if (trimmed.isEmpty()) return null
            val resolved = resolveUrl(baseUrl, trimmed) ?: return null

            // Check SEBI PDF viewer `?file=https://www.sebi.gov.in/sebi_data/...pdf`
            try {
                val uri = URI(resolved)
                val query = uri.rawQuery.orEmpty()
                if (query.isNotEmpty()) {
                    for (pair in query.split("&")) {
                        val parts = pair.split("=", limit = 2)
                        if (parts.size == 2 && parts[0].equals("file", ignoreCase = true)) {
                            val decodedFile = URLDecoder.decode(parts[1], "UTF-8").trim()
                            val inner = resolveUrl(resolved, decodedFile)
                            if (inner != null && isValidSebiPdfUrl(inner)) {
                                return inner
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Fall through to direct check
            }

            return resolved.takeIf { isValidSebiPdfUrl(it) }
        }

        private fun scoreSebiPdfCandidate(label: String, url: String): Int? {
            val filename = try {
                URLDecoder.decode(url.substringAfterLast('/'), "UTF-8")
            } catch (_: Exception) {
                url.substringAfterLast('/')
            }
            val normalizedFilename = filename.replace('_', ' ').replace('-', ' ')
            val combined = "$label $normalizedFilename".lowercase(Locale.US)
            if (REJECTED_TITLE_MODIFIERS.containsMatchIn(combined)) {
                return null
            }
            return when {
                Regex("\\babridged\\s+prospectus\\b").containsMatchIn(combined) -> 0
                Regex("\\b(?:red\\s+herring\\s+prospectus|prospectus|rhp)\\b").containsMatchIn(combined) -> 1
                else -> 2
            }
        }

        private fun resolveUrl(baseUrl: String, relativeOrAbsolute: String): String? {
            return try {
                URI(baseUrl).resolve(relativeOrAbsolute.replace(" ", "%20")).toString()
            } catch (_: Exception) {
                null
            }
        }

        private fun decodeBasicEntities(text: String): String = text
            .replace("&amp;", "&", ignoreCase = true)
            .replace("&nbsp;", " ", ignoreCase = true)
            .replace("&#39;", "'")
            .replace("&quot;", "\"")

        private suspend fun defaultFetchText(url: String): TextFetchResult = withContext(Dispatchers.IO) {
            if (!isValidSebiUrl(url)) {
                return@withContext TextFetchResult(ok = false, error = "Disallowed SEBI URL")
            }
            var currentUrl = url
            try {
                for (hop in 0..MAX_SEBI_REDIRECTS) {
                    val req = Request.Builder()
                        .url(currentUrl)
                        .header("User-Agent", SEBI_USER_AGENT)
                        .header("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
                        .build()

                    sharedClient.newCall(req).execute().use { resp ->
                        if (resp.code in 300..399) {
                            val loc = resp.header("Location")
                                ?: return@withContext TextFetchResult(ok = false, error = "HTTP ${resp.code}")
                            val next = resolveUrl(currentUrl, loc)
                                ?: return@withContext TextFetchResult(ok = false, error = "Invalid redirect")
                            if (!isValidSebiUrl(next)) {
                                return@withContext TextFetchResult(ok = false, error = "Blocked non-SEBI redirect")
                            }
                            currentUrl = next
                            return@use
                        }
                        if (!resp.isSuccessful) {
                            return@withContext TextFetchResult(ok = false, error = "HTTP ${resp.code}")
                        }
                        val body = resp.body?.string().orEmpty()
                        return@withContext TextFetchResult(
                            ok = true,
                            body = body,
                            finalUrl = currentUrl,
                        )
                    }
                }
                TextFetchResult(ok = false, error = "Too many SEBI redirects")
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                TextFetchResult(ok = false, error = e.localizedMessage ?: "Network error")
            } catch (e: Exception) {
                TextFetchResult(ok = false, error = e.localizedMessage ?: "Request failed")
            }
        }

        private suspend fun defaultFetchBytes(url: String, maxBytes: Int): BytesFetchResult = withContext(Dispatchers.IO) {
            if (!isValidSebiPdfUrl(url)) {
                return@withContext BytesFetchResult(ok = false, error = "Disallowed SEBI PDF URL")
            }
            var currentUrl = url
            try {
                for (hop in 0..MAX_SEBI_REDIRECTS) {
                    val req = Request.Builder()
                        .url(currentUrl)
                        .header("User-Agent", SEBI_USER_AGENT)
                        .header("Accept", "application/pdf,*/*;q=0.8")
                        .build()

                    sharedClient.newCall(req).execute().use { resp ->
                        if (resp.code in 300..399) {
                            val loc = resp.header("Location")
                                ?: return@withContext BytesFetchResult(ok = false, error = "HTTP ${resp.code}")
                            val next = resolveUrl(currentUrl, loc)
                                ?: return@withContext BytesFetchResult(ok = false, error = "Invalid redirect")
                            if (!isValidSebiUrl(next)) {
                                return@withContext BytesFetchResult(ok = false, error = "Blocked non-SEBI redirect")
                            }
                            currentUrl = next
                            return@use
                        }
                        if (!resp.isSuccessful) {
                            return@withContext BytesFetchResult(ok = false, error = "HTTP ${resp.code}")
                        }
                        val contentLength = resp.body?.contentLength() ?: -1L
                        if (contentLength > maxBytes) {
                            return@withContext BytesFetchResult(
                                ok = false,
                                error = "PDF larger than ${maxBytes / (1024 * 1024)} MB",
                                tooLarge = true,
                            )
                        }
                        val stream = resp.body?.byteStream()
                            ?: return@withContext BytesFetchResult(ok = false, error = "Empty PDF body")
                        val buffer = ByteArrayOutputStream()
                        val chunk = ByteArray(16_384)
                        var total = 0
                        while (true) {
                            val read = stream.read(chunk)
                            if (read == -1) break
                            total += read
                            if (total > maxBytes) {
                                return@withContext BytesFetchResult(
                                    ok = false,
                                    error = "PDF larger than ${maxBytes / (1024 * 1024)} MB",
                                    tooLarge = true,
                                )
                            }
                            buffer.write(chunk, 0, read)
                        }
                        return@withContext BytesFetchResult(ok = true, bytes = buffer.toByteArray())
                    }
                }
                BytesFetchResult(ok = false, error = "Too many SEBI redirects")
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                BytesFetchResult(ok = false, error = e.localizedMessage ?: "Network timeout")
            } catch (e: Exception) {
                BytesFetchResult(ok = false, error = e.localizedMessage ?: "Download failed")
            }
        }
    }
}
