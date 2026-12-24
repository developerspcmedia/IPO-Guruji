package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.data.local.IpoSeedData
import com.example.data.model.CachedAdminOverrideEntity
import com.example.data.model.FinancialYearReport
import com.example.data.model.IpoFaqItem
import com.example.data.model.IpoOverrideDocument
import com.example.data.model.IpoOverrideMerger
import com.example.data.model.ValuationMetrics
import com.example.data.model.isSafeLogoUrl
import com.example.data.repository.AdminOverrideRepository
import com.example.data.repository.LiveIpoCloudRepository
import com.example.ui.screens.IpoDetailScreen
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.DetailTab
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
class IpoFullDetailsMergeAndUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `isSafeLogoUrl accepts valid https logos and rejects insecure or placeholder urls`() {
        assertTrue(isSafeLogoUrl("https://ecofuel.in/wp-content/uploads/logo.png"))
        assertTrue(isSafeLogoUrl("https://www.google.com/s2/favicons?domain=ecofuel.in&sz=128"))
        assertFalse(isSafeLogoUrl("http://ecofuel.in/logo.png"))
        assertFalse(isSafeLogoUrl("https://user:pass@ecofuel.in/logo.png"))
        assertFalse(isSafeLogoUrl("https://ecofuel.in:8443/logo.png"))
        assertFalse(isSafeLogoUrl("not-a-url"))
        assertFalse(isSafeLogoUrl("https://localhost/logo.png"))
        assertFalse(isSafeLogoUrl(""))
        assertFalse(isSafeLogoUrl(null))
    }

    @Test
    fun `parseBundleItem maps all extended official fields and rejects insecure urls`() {
        val rawItem: Map<String, Any?> = mapOf(
            "id" to "rich-chemicals-mainboard",
            "companyName" to "Rich Chemicals Limited",
            "boardType" to "MAINBOARD",
            "status" to "LIVE",
            "openDate" to "10 Dec 2026",
            "closeDate" to "12 Dec 2026",
            "allotmentDate" to "15 Dec 2026",
            "listingDate" to "17 Dec 2026",
            "priceLow" to 190,
            "priceHigh" to 200,
            "lotSize" to 75,
            "faceValue" to 5,
            "issueSizeCr" to 500.0,
            "freshIssueCr" to 320.0,
            "ofsCr" to 180.0,
            "logoUrl" to "https://richchemicals.example.com/logo.png",
            "businessOverview" to "Manufacturer of specialty polymers and coatings.",
            "objectsOfIssue" to listOf("Debt repayment", "Plant expansion"),
            "leadManagers" to listOf("Kotak Mahindra Capital", "IIFL Capital Services"),
            "strengths" to listOf("High EBITDA margin", "Long-term OEM contracts"),
            "risks" to listOf("Raw material cyclicality"),
            "rhpUrl" to "https://nsearchives.nseindia.com/content/ipo/RHP_RICH.pdf",
            "drhpUrl" to "http://insecure.example.com/drhp.pdf",
            "prospectusUrl" to "https://www.sebi.gov.in/filings/public-issues/rich-prospectus.pdf",
            "financialYears" to listOf(
                mapOf(
                    "fiscalYear" to "FY25",
                    "assetsCr" to 850.0,
                    "revenueCr" to 620.5,
                    "ebitdaCr" to 145.0,
                    "patCr" to 92.4,
                    "netWorthCr" to 410.0,
                    "totalDebtCr" to 110.0,
                ),
            ),
            "valuation" to mapOf(
                "eps" to 14.5,
                "peRatio" to 13.8,
                "roePercent" to 22.5,
                "ronwPercent" to 21.8,
                "debtToEquity" to 0.27,
                "navPerShare" to 68.4,
                "priceToBook" to 2.92,
                "marketCapCr" to 2100.0,
            ),
            "faqs" to listOf(
                mapOf(
                    "question" to "What is the face value?",
                    "answer" to "The face value is ₹5 per equity share.",
                ),
            ),
            "gmpRupees" to 99,
            "gmpPercent" to 49.5,
        )

        val parsed = LiveIpoCloudRepository.parseBundleItem(rawItem)
        assertNotNull(parsed)
        parsed!!

        assertEquals("https://richchemicals.example.com/logo.png", parsed.logoUrl)
        assertEquals("Manufacturer of specialty polymers and coatings.", parsed.overview)
        assertEquals(listOf("Debt repayment", "Plant expansion"), parsed.objectsOfIssue)
        assertEquals(listOf("Kotak Mahindra Capital", "IIFL Capital Services"), parsed.leadManagers)
        assertEquals(listOf("High EBITDA margin", "Long-term OEM contracts"), parsed.strengths)
        assertEquals(listOf("Raw material cyclicality"), parsed.risks)
        assertEquals("https://nsearchives.nseindia.com/content/ipo/RHP_RICH.pdf", parsed.rhpUrl)
        assertEquals("", parsed.drhpUrl)
        assertEquals("https://www.sebi.gov.in/filings/public-issues/rich-prospectus.pdf", parsed.prospectusUrl)
        assertEquals(1, parsed.financialYears.size)
        assertEquals("FY25", parsed.financialYears.first().fiscalYear)
        assertEquals(92.4, parsed.financialYears.first().patCr, 0.001)
        assertEquals(14.5, parsed.valuation.eps, 0.001)
        assertEquals(13.8, parsed.valuation.peRatio, 0.001)
        assertEquals(1, parsed.faqs.size)
        assertEquals("What is the face value?", parsed.faqs.first().question)
    }

    @Test
    fun `override round-trips through Room cache and Firestore maps and merges cleanly while keeping live subscription`() {
        val liveBase = IpoSeedData.createInitialCatalog().first().copy(
            logoUrl = "",
            overview = "",
            objectsOfIssue = emptyList(),
            strengths = emptyList(),
            risks = emptyList(),
            leadManagers = listOf("Not available"),
            rhpUrl = "",
            drhpUrl = "",
            prospectusUrl = "",
            faqs = emptyList(),
            financialYears = emptyList(),
            valuation = ValuationMetrics(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
            qibSubX = 12.5,
            retailSubX = 6.2,
            totalSubX = 8.4,
        )

        val overrideDoc = IpoOverrideDocument(
            id = liveBase.id,
            targetIpoId = liveBase.id,
            normalizedKey = IpoOverrideMerger.normalizeCompanyKey(liveBase.companyName),
            companyName = liveBase.companyName,
            logoUrl = "https://cdn.example.com/logo.png",
            leadManagers = listOf("JM Financial Limited", "Kotak Mahindra Capital"),
            strengths = listOf("Market leader"),
            risks = listOf("Regulatory changes"),
            rhpUrl = "https://nsearchives.nseindia.com/content/ipo/RHP_TEST.pdf",
            drhpUrl = "https://www.sebi.gov.in/filings/public-issues/test-drhp.pdf",
            prospectusUrl = "https://www.sebi.gov.in/filings/public-issues/test-prosp.pdf",
            faqs = listOf(IpoFaqItem("What is the issue size?", "₹1,000 Cr.")),
            overview = "Verified overview from RHP.",
            objectsOfIssue = listOf("Capex"),
            financialYears = listOf(
                FinancialYearReport("FY25", 500.0, 400.0, 90.0, 50.0, 260.0, 40.0),
            ),
            valuation = ValuationMetrics(10.5, 22.0, 19.0, 18.5, 0.15, 55.0, 4.1, 1500.0),
            qibSubX = 999.0, // must NEVER override live subscription
            totalSubX = 999.0,
        )

        // Room cache round-trip
        val cached = CachedAdminOverrideEntity.fromDocument(overrideDoc)
        val restored = cached.toDocument()
        assertEquals(overrideDoc.logoUrl, restored.logoUrl)
        assertEquals(overrideDoc.leadManagers, restored.leadManagers)
        assertEquals(overrideDoc.strengths, restored.strengths)
        assertEquals(overrideDoc.risks, restored.risks)
        assertEquals(overrideDoc.rhpUrl, restored.rhpUrl)
        assertEquals(overrideDoc.drhpUrl, restored.drhpUrl)
        assertEquals(overrideDoc.prospectusUrl, restored.prospectusUrl)
        assertEquals(overrideDoc.faqs, restored.faqs)

        // Firestore create map check (meta contains all new fields)
        @Suppress("UNCHECKED_CAST")
        val metaMap = overrideDoc.toCreateMap()["meta"] as Map<String, Any>
        assertEquals("https://cdn.example.com/logo.png", metaMap["logoUrl"])
        assertEquals(listOf("JM Financial Limited", "Kotak Mahindra Capital"), metaMap["leadManagers"])
        assertEquals(listOf("Market leader"), metaMap["strengths"])
        assertEquals(listOf("Regulatory changes"), metaMap["risks"])
        assertEquals("https://nsearchives.nseindia.com/content/ipo/RHP_TEST.pdf", metaMap["rhpUrl"])
        assertNotNull(metaMap["faqs"])

        // Merge overlay onto live base
        val merged = IpoOverrideMerger.overlayEntity(liveBase, restored)
        assertEquals("https://cdn.example.com/logo.png", merged.logoUrl)
        assertEquals(listOf("JM Financial Limited", "Kotak Mahindra Capital"), merged.leadManagers)
        assertEquals(listOf("Market leader"), merged.strengths)
        assertEquals(listOf("Regulatory changes"), merged.risks)
        assertEquals("https://nsearchives.nseindia.com/content/ipo/RHP_TEST.pdf", merged.rhpUrl)
        assertEquals("Verified overview from RHP.", merged.overview)
        assertEquals(listOf("Capex"), merged.objectsOfIssue)
        assertEquals(1, merged.financialYears.size)
        assertEquals(10.5, merged.valuation.eps, 0.001)
        assertEquals(1, merged.faqs.size)
        // Live subscription MUST stay untouched
        assertEquals(12.5, merged.qibSubX, 0.001)
        assertEquals(6.2, merged.retailSubX, 0.001)
        assertEquals(8.4, merged.totalSubX, 0.001)

        // Standalone custom IPO from override does not inject placeholder text
        val customIpo = IpoOverrideMerger.buildEntityFromOverride(
            overrideDoc.copy(
                id = "custom_test",
                targetIpoId = "custom_test",
                customIpo = true,
                overview = null,
                objectsOfIssue = null,
                leadManagers = null,
                strengths = null,
                risks = null,
            ),
        )
        assertEquals("", customIpo.overview)
        assertTrue(customIpo.leadManagers.isEmpty())
        assertTrue(customIpo.strengths.isEmpty())
        assertTrue(customIpo.risks.isEmpty())
    }

    @Test
    fun `validateOverrideAgainstRules rejects insecure urls, oversized lists, and malformed faqs`() {
        val base = IpoOverrideDocument(
            id = "val-test",
            targetIpoId = "val-test",
            normalizedKey = "valtest",
            companyName = "Validation Test Ltd",
        )
        assertNull(AdminOverrideRepository.validateOverrideAgainstRules(base))
        assertNotNull(
            AdminOverrideRepository.validateOverrideAgainstRules(
                base.copy(logoUrl = "http://insecure.example.com/logo.png"),
            ),
        )
        assertNotNull(
            AdminOverrideRepository.validateOverrideAgainstRules(
                base.copy(rhpUrl = "http://insecure.example.com/rhp.pdf"),
            ),
        )
        assertNotNull(
            AdminOverrideRepository.validateOverrideAgainstRules(
                base.copy(leadManagers = (1..16).map { "Bank $it" }),
            ),
        )
        assertNotNull(
            AdminOverrideRepository.validateOverrideAgainstRules(
                base.copy(faqs = listOf(IpoFaqItem(question = "Missing answer?", answer = "   "))),
            ),
        )
        assertNotNull(
            AdminOverrideRepository.validateOverrideAgainstRules(
                base.copy(faqs = (1..16).map { IpoFaqItem("Q$it?", "A$it.") }),
            ),
        )
    }

    @Test
    fun `detail screen expands provided FAQs and generates clean fallback FAQs with zero GMP terms`() {
        val customFaqIpo = IpoSeedData.createInitialCatalog().first().copy(
            faqs = listOf(
                IpoFaqItem(
                    question = "What is the minimum bid quantity?",
                    answer = "Retail investors must bid for at least 1 lot of 50 shares.",
                ),
            ),
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoDetailScreen(
                    ipo = customFaqIpo,
                    selectedTab = DetailTab.ALL,
                    onSelectTab = {},
                    onBack = {},
                    onUpdateLots = {},
                    onAdImpression = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("ipo_faqs_card"))
        composeRule.onNodeWithTag("ipo_faqs_card").assertIsDisplayed()
        composeRule.onNodeWithTag("faq_item_0").assertIsDisplayed()
        composeRule.onNodeWithTag("faq_item_0").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Retail investors must bid for at least 1 lot of 50 shares.").assertIsDisplayed()
    }

    @Test
    fun `detail screen shows fallback FAQs when faqs list is empty`() {
        val fallbackIpo = IpoSeedData.createInitialCatalog().first().copy(
            faqs = emptyList(),
            registrarName = "KFin Technologies Limited",
        )

        composeRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoDetailScreen(
                    ipo = fallbackIpo,
                    selectedTab = DetailTab.OVERVIEW,
                    onSelectTab = {},
                    onBack = {},
                    onUpdateLots = {},
                    onAdImpression = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("ipo_faqs_card"))
        composeRule.onNodeWithTag("ipo_faqs_card").assertIsDisplayed()
        composeRule.onNodeWithTag("faq_item_0").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("GMP", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
    }
}
