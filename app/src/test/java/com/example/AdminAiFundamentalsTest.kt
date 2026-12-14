package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.ai.AdminAiFundamentalsDraft
import com.example.ai.AdminAiFundamentalsRequest
import com.example.ai.AdminAiFundamentalsUiState
import com.example.ai.AdminAiSourceKind
import com.example.ai.AdminIpoAiFundamentalsService
import com.example.ai.SebiPdfFetchResult
import com.example.ai.SebiProspectusFetcher
import com.example.data.model.BoardType
import com.example.data.model.CachedAdminOverrideEntity
import com.example.data.model.FinancialYearReport
import com.example.data.model.IpoEntity
import com.example.data.model.IpoOverrideDocument
import com.example.data.model.IpoOverrideMerger
import com.example.data.model.IpoStatus
import com.example.data.model.ValuationMetrics
import com.example.data.repository.AdminOverrideRepository
import com.example.ui.screens.AdminAiFundamentalsPreviewSheet
import com.example.ui.screens.AdminIpoEditorSheet
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.AdminIpoRowItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdminAiFundamentalsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `parseFundamentalsJson extracts all 3 cards cleanly and preserves negative PAT`() {
        val sampleJson = """
            {
              "businessOverview": "  Encube Ethicals is a pharmaceutical CDMO focused on topical formulations.  ",
              "objectsOfIssue": [
                "Repayment of borrowings",
                "Capital expenditure for new facility",
                "General corporate purposes"
              ],
              "valuation": {
                "eps": 24.15,
                "peRatio": 27.2,
                "roePercent": 18.4,
                "ronwPercent": 17.9,
                "debtToEquity": 0.42,
                "navPerShare": 132.5,
                "priceToBook": 4.96,
                "marketCapCr": 4850.0
              },
              "financialYears": [
                {
                  "fiscalYear": "FY24",
                  "assetsCr": 1085.4,
                  "revenueCr": 892.3,
                  "ebitdaCr": 204.6,
                  "patCr": 118.5,
                  "netWorthCr": 548.5,
                  "totalDebtCr": 240.1
                },
                {
                  "fiscalYear": "FY25",
                  "assetsCr": 1290.8,
                  "revenueCr": 1064.7,
                  "ebitdaCr": 256.4,
                  "patCr": -12.4,
                  "netWorthCr": 682.9,
                  "totalDebtCr": 210.0
                }
              ]
            }
        """.trimIndent()

        val draft = AdminIpoAiFundamentalsService.parseFundamentalsJson(sampleJson, "gemini-4-hydrogen")

        assertEquals(
            "Encube Ethicals is a pharmaceutical CDMO focused on topical formulations.",
            draft.overview,
        )
        assertEquals(3, draft.objectsOfIssue.size)
        assertEquals(27.2, draft.valuation.peRatio, 0.001)
        assertEquals(4850.0, draft.valuation.marketCapCr, 0.001)
        assertEquals(2, draft.financialYears.size)
        assertEquals("FY25", draft.financialYears[1].fiscalYear)
        assertEquals(-12.4, draft.financialYears[1].patCr, 0.001)
    }

    @Test
    fun `SebiProspectusFetcher validates SEBI HTTPS hosts strictly`() {
        assertTrue(SebiProspectusFetcher.isValidSebiUrl("https://www.sebi.gov.in/filings/public-issues/dec-2026/encube-ethicals-limited-rhp_12345.html"))
        assertTrue(SebiProspectusFetcher.isValidSebiUrl("https://sebi.gov.in/sebi_data/attachdocs/dec-2026/encube.pdf"))
        assertTrue(SebiProspectusFetcher.isValidSebiPdfUrl("https://www.sebi.gov.in/sebi_data/attachdocs/dec-2026/encube.pdf"))

        assertFalse(SebiProspectusFetcher.isValidSebiPdfUrl("https://www.sebi.gov.in/filings/public-issues/dec-2026/encube.html"))
        assertFalse(SebiProspectusFetcher.isValidSebiUrl("http://www.sebi.gov.in/filings/public-issues/dec-2026/encube.html"))
        assertFalse(SebiProspectusFetcher.isValidSebiUrl("https://evil.sebi.gov.in.attacker.com/encube.pdf"))
        assertFalse(SebiProspectusFetcher.isValidSebiUrl("https://user:pass@www.sebi.gov.in/encube.pdf"))
        assertFalse(SebiProspectusFetcher.isValidSebiUrl("https://www.sebi.gov.in:8443/encube.pdf"))
        assertFalse(SebiProspectusFetcher.isValidSebiUrl("https://www.chittorgarh.com/ipo/encube.pdf"))
    }

    @Test
    fun `SebiProspectusFetcher searches SEBI in strict Prospectus then RHP then DRHP priority and unwraps iframe PDF`() = runBlocking {
        val prospectusListHtml = """
            <html><body>
                <a href="/filings/public-issues/dec-2026/encube-ethicals-addendum_100.html">Encube Ethicals Limited - Addendum to Prospectus</a>
                <a href="/filings/public-issues/dec-2026/other-company-prospectus_101.html">Other Company Limited - Prospectus</a>
            </body></html>
        """.trimIndent()
        val rhpListHtml = """
            <html><body>
                <a href="/filings/public-issues/dec-2026/encube-ethicals-rhp_200.html">Encube Ethicals Limited - RHP</a>
            </body></html>
        """.trimIndent()
        val drhpListHtml = """
            <html><body>
                <a href="/filings/public-issues/oct-2026/encube-ethicals-drhp_300.html">Encube Ethicals Limited - DRHP</a>
            </body></html>
        """.trimIndent()
        val rhpDetailHtml = """
            <html><body>
                <a href="https://www.sebi.gov.in/sebi_data/attachdocs/dec-2026/encube_addendum.pdf">Addendum PDF</a>
                <iframe src="/sebiweb/other/OtherAction.do?doViewer=yes&file=https://www.sebi.gov.in/sebi_data/attachdocs/dec-2026/encube_rhp_final.pdf"></iframe>
            </body></html>
        """.trimIndent()
        val fakePdfBytes = "%PDF-1.7\n1 0 obj\n<< /Type /Catalog >>\nendobj\n".toByteArray()

        val visitedUrls = mutableListOf<String>()
        val fetcher = SebiProspectusFetcher(
            fetchText = { url ->
                visitedUrls += url
                when {
                    url.contains("smid=12") -> SebiProspectusFetcher.TextFetchResult(true, prospectusListHtml, url)
                    url.contains("smid=11") -> SebiProspectusFetcher.TextFetchResult(true, rhpListHtml, url)
                    url.contains("smid=10") -> SebiProspectusFetcher.TextFetchResult(true, drhpListHtml, url)
                    url.endsWith("encube-ethicals-rhp_200.html") -> SebiProspectusFetcher.TextFetchResult(true, rhpDetailHtml, url)
                    else -> SebiProspectusFetcher.TextFetchResult(false, error = "404")
                }
            },
            fetchBytes = { pdfUrl, _ ->
                visitedUrls += pdfUrl
                if (pdfUrl == "https://www.sebi.gov.in/sebi_data/attachdocs/dec-2026/encube_rhp_final.pdf") {
                    SebiProspectusFetcher.BytesFetchResult(true, fakePdfBytes)
                } else {
                    SebiProspectusFetcher.BytesFetchResult(false, error = "Unexpected PDF URL: $pdfUrl")
                }
            },
        )

        val result = fetcher.resolveAndDownloadPdf(companyName = "Encube Ethicals Limited")
        assertTrue(result is SebiPdfFetchResult.Found)
        val found = result as SebiPdfFetchResult.Found
        assertEquals(AdminAiSourceKind.SEBI_RHP_PDF, found.sourceKind)
        assertEquals(
            "https://www.sebi.gov.in/filings/public-issues/dec-2026/encube-ethicals-rhp_200.html",
            found.detailPageUrl,
        )
        assertEquals(
            "https://www.sebi.gov.in/sebi_data/attachdocs/dec-2026/encube_rhp_final.pdf",
            found.pdfUrl,
        )
        // Confirm DRHP list (smid=10) was never queried because RHP (smid=11) matched first
        assertTrue(visitedUrls.any { it.contains("smid=12") })
        assertTrue(visitedUrls.any { it.contains("smid=11") })
        assertFalse(visitedUrls.any { it.contains("smid=10") })
    }

    @Test
    fun `SebiProspectusFetcher returns Unavailable cleanly for missing SME IPO or oversized PDF`() = runBlocking {
        val missingFetcher = SebiProspectusFetcher(
            fetchText = { url -> SebiProspectusFetcher.TextFetchResult(true, "<html><body>No match</body></html>", url) },
            fetchBytes = { _, _ -> SebiProspectusFetcher.BytesFetchResult(false, error = "should not download") },
        )
        val missingResult = missingFetcher.resolveAndDownloadPdf(companyName = "Apex Micro SME Limited")
        assertTrue(missingResult is SebiPdfFetchResult.Unavailable)
        assertTrue((missingResult as SebiPdfFetchResult.Unavailable).reason.contains("SME", ignoreCase = true))

        val oversizedFetcher = SebiProspectusFetcher(
            fetchText = { url -> SebiProspectusFetcher.TextFetchResult(true, "", url) },
            fetchBytes = { _, _ ->
                SebiProspectusFetcher.BytesFetchResult(
                    ok = false,
                    error = "SEBI PDF exceeds 18 MB inline limit",
                    tooLarge = true,
                )
            },
        )
        val oversizedResult = oversizedFetcher.resolveAndDownloadPdf(
            companyName = "Mega Corp Limited",
            explicitSebiUrl = "https://www.sebi.gov.in/sebi_data/attachdocs/dec-2026/mega_rhp.pdf",
        )
        assertTrue(oversizedResult is SebiPdfFetchResult.Unavailable)
        assertTrue((oversizedResult as SebiPdfFetchResult.Unavailable).reason.contains("18 MB"))
    }

    @Test
    fun `override serialization, Room cache roundtrip, and merger apply only the 3 cards while preserving live subscription`() {
        val valuation = ValuationMetrics(
            eps = 19.5,
            peRatio = 31.4,
            ronwPercent = 21.2,
            roePercent = 22.0,
            debtToEquity = 0.35,
            navPerShare = 95.0,
            priceToBook = 6.4,
            marketCapCr = 3200.0,
        )
        val financials = listOf(
            FinancialYearReport("FY24", 620.0, 510.5, 112.0, 68.4, 310.0, 110.2),
            FinancialYearReport("FY25", 790.2, 684.0, 152.3, 94.1, 405.5, 102.0),
        )
        val overrideDoc = IpoOverrideDocument(
            id = "encube-ethicals",
            targetIpoId = "encube-ethicals",
            normalizedKey = "encubeethicals",
            companyName = "Encube Ethicals Limited",
            published = true,
            overview = "Specialty topical CDMO manufacturer.",
            objectsOfIssue = listOf("Debt repayment", "Plant expansion"),
            valuation = valuation,
            financialYears = financials,
        )

        // Rules validation passes
        assertNull(AdminOverrideRepository.validateOverrideAgainstRules(overrideDoc))

        // Create map contains meta.objectsOfIssue, valuation, financialYears
        val createMap = overrideDoc.toCreateMap()
        assertTrue(createMap.containsKey("valuation"))
        assertTrue(createMap.containsKey("financialYears"))
        @Suppress("UNCHECKED_CAST")
        val metaMap = createMap["meta"] as Map<String, Any>
        assertEquals(listOf("Debt repayment", "Plant expansion"), metaMap["objectsOfIssue"])

        // Room cache roundtrip preserves all 3 cards
        val cached = CachedAdminOverrideEntity.fromDocument(overrideDoc)
        val restored = cached.toDocument()
        assertEquals(overrideDoc.objectsOfIssue, restored.objectsOfIssue)
        assertEquals(overrideDoc.valuation, restored.valuation)
        assertEquals(overrideDoc.financialYears, restored.financialYears)

        // Merger overlays the 3 cards onto base IpoEntity without overwriting live subscription or price band
        val baseIpo = sampleBaseIpo()
        val merged = IpoOverrideMerger.overlayEntity(baseIpo, restored)
        assertEquals("Specialty topical CDMO manufacturer.", merged.overview)
        assertEquals(listOf("Debt repayment", "Plant expansion"), merged.objectsOfIssue)
        assertEquals(valuation, merged.valuation)
        assertEquals(financials, merged.financialYears)
        assertEquals(baseIpo.priceHigh, merged.priceHigh)
        assertEquals(baseIpo.totalSubX, merged.totalSubX, 0.001)
    }

    @Test
    fun `validateOverrideAgainstRules rejects invalid 3-card payloads`() {
        val base = IpoOverrideDocument(
            id = "encube-ethicals",
            targetIpoId = "encube-ethicals",
            normalizedKey = "encubeethicals",
            companyName = "Encube Ethicals Limited",
        )
        val negativeMcap = base.copy(
            valuation = ValuationMetrics(10.0, 20.0, 15.0, 15.0, 0.2, 50.0, 3.0, -10.0),
        )
        assertNotNull(AdminOverrideRepository.validateOverrideAgainstRules(negativeMcap))

        val tooManyYears = base.copy(
            financialYears = (1..7).map { i ->
                FinancialYearReport("FY2$i", 100.0, 80.0, 20.0, 10.0, 50.0, 10.0)
            },
        )
        assertNotNull(AdminOverrideRepository.validateOverrideAgainstRules(tooManyYears))

        val tooManyObjects = base.copy(
            objectsOfIssue = (1..11).map { "Objective $it" },
        )
        assertNotNull(AdminOverrideRepository.validateOverrideAgainstRules(tooManyObjects))
    }

    @Test
    fun `AdminAiFundamentalsPreviewSheet renders verified SEBI source banner and saves edited values`() {
        val draft = AdminAiFundamentalsDraft(
            overview = "Topical pharma CDMO serving global markets.",
            objectsOfIssue = listOf("Debt reduction"),
            valuation = ValuationMetrics(
                eps = 24.15,
                peRatio = 27.2,
                ronwPercent = 17.9,
                roePercent = 18.4,
                debtToEquity = 0.42,
                navPerShare = 132.5,
                priceToBook = 4.96,
                marketCapCr = 4850.0,
            ),
            financialYears = listOf(
                FinancialYearReport("FY25", 1290.8, 1064.7, 256.4, 142.3, 682.9, 210.0),
            ),
            modelUsed = "gemini-4-hydrogen",
            sourceKind = AdminAiSourceKind.SEBI_RHP_PDF,
            sourceDocumentUrl = "https://www.sebi.gov.in/filings/public-issues/dec-2026/encube-rhp.html",
            sourceTitle = "Encube Ethicals Limited - RHP",
        )

        var savedDraft: AdminAiFundamentalsDraft? = null

        composeTestRule.setContent {
            IpoPulseTheme {
                AdminAiFundamentalsPreviewSheet(
                    companyName = "Encube Ethicals Limited",
                    baseIpo = sampleBaseIpo(),
                    initialDraft = draft,
                    isSaving = false,
                    isRegenerating = false,
                    onDismiss = {},
                    onRegenerate = {},
                    onApplyToEditor = {},
                    onSaveToFirestore = { savedDraft = it },
                )
            }
        }

        // Verify SEBI source provenance banner and all 3 live preview cards render
        composeTestRule.onNodeWithTag("admin_ai_source_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("Source: SEBI RHP PDF (sebi.gov.in)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_ai_live_preview_pane").assertIsDisplayed()
        composeTestRule.onNodeWithText("Business Overview & Objects").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Topical pharma CDMO serving global markets.").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Key Valuation Ratios").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("27.20x").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Restated Financial Report (₹ in Crores)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("1064.7").performScrollTo().assertIsDisplayed()

        // Switch to Edit Fields tab, modify P/E ratio, and click Save 3 Cards to Firestore
        composeTestRule.onNodeWithTag("admin_ai_tab_edit").performClick()
        composeTestRule.onNodeWithTag("admin_ai_edit_pe").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("admin_ai_edit_pe").performTextInput("29.5")
        composeTestRule.onNodeWithTag("admin_ai_save_firestore_button").performClick()

        assertNotNull(savedDraft)
        assertEquals(29.5, savedDraft!!.valuation.peRatio, 0.001)
        assertEquals("Topical pharma CDMO serving global markets.", savedDraft!!.overview)
        assertEquals(1, savedDraft!!.financialYears.size)
        assertEquals(AdminAiSourceKind.SEBI_RHP_PDF, savedDraft!!.sourceKind)
        assertEquals(
            "https://www.sebi.gov.in/filings/public-issues/dec-2026/encube-rhp.html",
            savedDraft!!.sourceDocumentUrl,
        )
    }

    @Test
    fun `AdminIpoEditorSheet pre-fills prioritized SEBI URL and triggers explicit Gemini fallback from SebiUnavailable banner`() {
        val baseIpoWithSebi = sampleBaseIpo().copy(
            drhpUrl = "https://www.sebi.gov.in/filings/public-issues/oct-2026/encube-drhp.html",
            rhpUrl = "https://www.sebi.gov.in/filings/public-issues/nov-2026/encube-rhp.html",
            prospectusUrl = "https://www.sebi.gov.in/filings/public-issues/dec-2026/encube-prospectus.html",
        )
        val row = AdminIpoRowItem(
            id = baseIpoWithSebi.id,
            effectiveIpo = baseIpoWithSebi,
            baseLiveIpo = baseIpoWithSebi,
            overrideDoc = null,
        )
        var lastRequest: AdminAiFundamentalsRequest? = null

        composeTestRule.setContent {
            IpoPulseTheme {
                AdminIpoEditorSheet(
                    editingRow = row,
                    isSaving = false,
                    onDismiss = {},
                    onSave = {},
                    aiFundamentalsState = AdminAiFundamentalsUiState.SebiUnavailable(
                        companyName = baseIpoWithSebi.companyName,
                        reason = "No matching filing found on SEBI's website for this SME IPO.",
                    ),
                    onFetchAiFundamentals = { lastRequest = it },
                )
            }
        }

        // Auto-detected SEBI URL prioritizes Final Prospectus over RHP and DRHP
        composeTestRule.onNodeWithTag("admin_ai_sebi_url_input")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("encube-prospectus.html", substring = true)

        // Optional RHP Notes UI is removed
        composeTestRule.onNodeWithTag("admin_ai_toggle_notes_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("admin_ai_source_notes_input").assertDoesNotExist()

        // SebiUnavailable card and explicit Gemini Fallback button render and pass allowGeminiFallbackWithoutSebi=true
        composeTestRule.onNodeWithTag("admin_ai_sebi_unavailable_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_ai_fallback_button").performScrollTo().performClick()

        assertNotNull(lastRequest)
        assertTrue(lastRequest!!.allowGeminiFallbackWithoutSebi)
        assertEquals(
            "https://www.sebi.gov.in/filings/public-issues/dec-2026/encube-prospectus.html",
            lastRequest!!.sebiDocumentUrl,
        )
    }

    private fun sampleBaseIpo(): IpoEntity = IpoEntity(
        id = "encube-ethicals",
        companyName = "Encube Ethicals Limited",
        shortCode = "ENCUBE",
        sector = "Pharma",
        boardType = BoardType.MAINBOARD,
        exchange = "NSE, BSE",
        status = IpoStatus.LIVE,
        openDate = "01 Dec 2026",
        closeDate = "03 Dec 2026",
        allotmentDate = "04 Dec 2026",
        listingDate = "08 Dec 2026",
        priceLow = 625,
        priceHigh = 657,
        faceValue = 10,
        lotSize = 22,
        issueSizeCr = 1120.0,
        freshIssueCr = 800.0,
        ofsCr = 320.0,
        qibSubX = 14.2,
        bNiiSubX = 8.4,
        sNiiSubX = 5.1,
        retailSubX = 4.6,
        employeeSubX = 1.2,
        totalSubX = 9.8,
        registrarName = "Link Intime",
        registrarUrl = "https://in.mpms.mufg.com/Initial_Offer/public-issues.html",
        leadManagers = listOf("ICICI Securities"),
        overview = "",
        objectsOfIssue = emptyList(),
        strengths = emptyList(),
        risks = emptyList(),
        financialYears = emptyList(),
        dailySubscriptions = emptyList(),
        valuation = ValuationMetrics(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
    )
}
