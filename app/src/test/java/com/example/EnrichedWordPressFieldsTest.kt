package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import com.example.data.local.IpoSeedData
import com.example.data.model.BoardType
import com.example.data.model.CachedAdminOverrideEntity
import com.example.data.model.IpoOverrideDocument
import com.example.data.model.IpoOverrideMerger
import com.example.data.model.IpoStatus
import com.example.data.model.ValuationMetrics
import com.example.data.model.isSafeHttpsUrl
import com.example.data.repository.AdminOverrideRepository
import com.example.ui.screens.IpoDetailScreen
import com.example.ui.screens.isSafeContactEmail
import com.example.ui.screens.sanitizeDialPhone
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
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class EnrichedWordPressFieldsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `isSafeHttpsUrl and contact sanitizers enforce strict validation`() {
        assertTrue(isSafeHttpsUrl("https://cdn.example.com/anchor-list.pdf"))
        assertTrue(isSafeHttpsUrl("https://company.co.in"))
        assertFalse(isSafeHttpsUrl("http://insecure.example.com/anchor.pdf"))
        assertFalse(isSafeHttpsUrl("javascript:alert(1)"))
        assertFalse(isSafeHttpsUrl("https://user:pass@example.com/a.pdf"))
        assertFalse(isSafeHttpsUrl("https://example.com:8443/a.pdf"))
        assertFalse(isSafeHttpsUrl("https://localhost/a.pdf"))
        assertFalse(isSafeHttpsUrl("https://example.com/" + "a".repeat(490)))
        assertFalse(isSafeHttpsUrl(""))
        assertFalse(isSafeHttpsUrl(null))

        assertTrue(isSafeContactEmail("investors@example.com"))
        assertFalse(isSafeContactEmail("bad email@example.com"))
        assertFalse(isSafeContactEmail("missing-domain@localhost"))

        assertEquals("+91 40 6716 2222", sanitizeDialPhone("+91 40 6716 2222"))
        assertEquals("1800-309-4001", sanitizeDialPhone("1800-309-4001"))
        assertNull(sanitizeDialPhone("not-a-phone"))
        assertNull(sanitizeDialPhone(""))
    }

    @Test
    fun `override round-trip and merger populate all 16 enriched fields while preserving live subscription`() {
        val base = IpoSeedData.createInitialCatalog().first().copy(
            id = "wp-enriched-ipo",
            companyName = "Apex Precision Ltd",
            qibSubX = 14.2,
            bNiiSubX = 9.5,
            sNiiSubX = 6.3,
            retailSubX = 4.1,
            totalSubX = 8.8,
        )

        val overrideDoc = IpoOverrideDocument(
            id = "wp-enriched-ipo",
            targetIpoId = "wp-enriched-ipo",
            normalizedKey = IpoOverrideMerger.normalizeCompanyKey("Apex Precision Ltd"),
            companyName = "Apex Precision Ltd",
            published = true,
            employeeDiscount = "₹10 per share",
            marketMakerName = "Hem Finlease Private Limited",
            marketMakerShares = "1,50,000 Equity Shares",
            anchorBidDate = "18 Nov 2026",
            anchorPortionCr = 42.5,
            anchorShares = "35,41,666 shares",
            anchorLockIn30Date = "24 Dec 2026",
            anchorLockIn90Date = "22 Feb 2027",
            anchorPdfUrl = "https://cdn.example.com/anchor-allocation.pdf",
            companyAddress = "Plot 42, MIDC Phase II, Pune 411018",
            companyEmail = "investors@apexprecision.example.com",
            companyPhone = "+91 20 5555 0101",
            companyWebsite = "https://apexprecision.example.com",
            reviewVerdict = "Educational overview highlighting steady operating margins and working-capital deployment.",
            registrarEmail = "einward.ris@kfintech.com",
            registrarPhone = "+91 40 6716 2222",
            qibSubX = 999.0, // must never override live subscription
            totalSubX = 999.0,
        )

        // Room cache round-trip
        val cached = CachedAdminOverrideEntity.fromDocument(overrideDoc).toDocument()
        assertEquals("₹10 per share", cached.employeeDiscount)
        assertEquals("Hem Finlease Private Limited", cached.marketMakerName)
        assertEquals("1,50,000 Equity Shares", cached.marketMakerShares)
        assertEquals("18 Nov 2026", cached.anchorBidDate)
        assertEquals(42.5, cached.anchorPortionCr!!, 0.001)
        assertEquals("35,41,666 shares", cached.anchorShares)
        assertEquals("24 Dec 2026", cached.anchorLockIn30Date)
        assertEquals("22 Feb 2027", cached.anchorLockIn90Date)
        assertEquals("https://cdn.example.com/anchor-allocation.pdf", cached.anchorPdfUrl)
        assertEquals("Plot 42, MIDC Phase II, Pune 411018", cached.companyAddress)
        assertEquals("investors@apexprecision.example.com", cached.companyEmail)
        assertEquals("+91 20 5555 0101", cached.companyPhone)
        assertEquals("https://apexprecision.example.com", cached.companyWebsite)
        assertEquals(
            "Educational overview highlighting steady operating margins and working-capital deployment.",
            cached.reviewVerdict,
        )
        assertEquals("einward.ris@kfintech.com", cached.registrarEmail)
        assertEquals("+91 40 6716 2222", cached.registrarPhone)

        // Merger overlay keeps live subscription untouched
        val merged = IpoOverrideMerger.overlayEntity(base, cached)
        assertEquals(14.2, merged.qibSubX, 0.001)
        assertEquals(8.8, merged.totalSubX, 0.001)
        assertEquals("₹10 per share", merged.employeeDiscount)
        assertEquals("Hem Finlease Private Limited", merged.marketMakerName)
        assertEquals("1,50,000 Equity Shares", merged.marketMakerShares)
        assertEquals("18 Nov 2026", merged.anchorBidDate)
        assertEquals(42.5, merged.anchorPortionCr, 0.001)
        assertEquals("https://cdn.example.com/anchor-allocation.pdf", merged.anchorPdfUrl)
        assertEquals("https://apexprecision.example.com", merged.companyWebsite)
        assertEquals("einward.ris@kfintech.com", merged.registrarEmail)
        assertEquals("+91 40 6716 2222", merged.registrarPhone)
        assertTrue(overrideDoc.overriddenFieldCount(base) >= 16)
    }

    @Test
    fun `validateOverrideAgainstRules rejects invalid enriched fields`() {
        val valid = IpoOverrideDocument(
            id = "wp-valid",
            targetIpoId = "wp-valid",
            companyName = "Valid Company Ltd",
            employeeDiscount = "₹10 per share",
            anchorPortionCr = 12.5,
            anchorPdfUrl = "https://cdn.example.com/anchor.pdf",
            companyWebsite = "https://company.example.com",
            reviewVerdict = "Clean educational summary.",
        )
        assertNull(AdminOverrideRepository.validateOverrideAgainstRules(valid))

        assertNotNull(AdminOverrideRepository.validateOverrideAgainstRules(valid.copy(employeeDiscount = "a".repeat(61))))
        assertNotNull(AdminOverrideRepository.validateOverrideAgainstRules(valid.copy(marketMakerName = "a".repeat(141))))
        assertNotNull(AdminOverrideRepository.validateOverrideAgainstRules(valid.copy(marketMakerShares = "a".repeat(121))))
        assertNotNull(AdminOverrideRepository.validateOverrideAgainstRules(valid.copy(anchorBidDate = "a".repeat(21))))
        assertNotNull(AdminOverrideRepository.validateOverrideAgainstRules(valid.copy(anchorPortionCr = -5.0)))
        assertNotNull(AdminOverrideRepository.validateOverrideAgainstRules(valid.copy(anchorPdfUrl = "http://bad.example.com/a.pdf")))
        assertNotNull(AdminOverrideRepository.validateOverrideAgainstRules(valid.copy(companyWebsite = "http://bad.example.com")))
        assertNotNull(AdminOverrideRepository.validateOverrideAgainstRules(valid.copy(reviewVerdict = "a".repeat(1201))))
        assertNotNull(AdminOverrideRepository.validateOverrideAgainstRules(valid.copy(registrarEmail = "a".repeat(141))))
        assertNotNull(AdminOverrideRepository.validateOverrideAgainstRules(valid.copy(registrarPhone = "a".repeat(61))))
    }

    @Test
    fun `listed IPO detail screen renders enriched details, anchor metadata, editorial summary, contacts, and offer documents`() {
        val listedEnrichedIpo = IpoSeedData.createInitialCatalog().first().copy(
            id = "listed-wp-enriched",
            companyName = "Listed Enriched Tech Ltd",
            boardType = BoardType.SME,
            status = IpoStatus.CLOSED,
            openDate = "10 Nov 2025",
            closeDate = "12 Nov 2025",
            allotmentDate = "13 Nov 2025",
            listingDate = "17 Nov 2025",
            valuation = ValuationMetrics(
                eps = 12.4,
                peRatio = 18.2,
                ronwPercent = 16.0,
                roePercent = 16.0,
                debtToEquity = 0.25,
                navPerShare = 64.0,
                priceToBook = 3.1,
                marketCapCr = 845.5,
            ),
            rhpUrl = "https://nsearchives.nseindia.com/content/ipo/RHP_LISTED.pdf",
            drhpUrl = "https://www.sebi.gov.in/filings/public-issues/listed-drhp.pdf",
            employeeDiscount = "₹10 per share",
            marketMakerName = "Hem Finlease Private Limited",
            marketMakerShares = "1,50,000 Equity Shares",
            anchorBidDate = "09 Nov 2025",
            anchorPortionCr = 42.5,
            anchorShares = "35,41,666 shares",
            anchorLockIn30Date = "17 Dec 2025",
            anchorLockIn90Date = "15 Feb 2026",
            anchorPdfUrl = "https://cdn.example.com/anchor-list.pdf",
            companyAddress = "Plot 42, MIDC Phase II, Pune 411018",
            companyEmail = "investors@listedtech.example.com",
            companyPhone = "+91 20 5555 0101",
            companyWebsite = "https://listedtech.example.com",
            reviewVerdict = "Balanced summary covering revenue consistency and expansion capex plans.",
            registrarName = "KFin Technologies Limited",
            registrarEmail = "einward.ris@kfintech.com",
            registrarPhone = "+91 40 6716 2222",
        )

        composeRule.setContent {
            IpoPulseTheme {
                IpoDetailScreen(
                    ipo = listedEnrichedIpo,
                    selectedTab = DetailTab.ALL,
                    onSelectTab = {},
                    onBack = {},
                    onUpdateLots = {},
                    onAdImpression = {},
                )
            }
        }

        val listNode = composeRule.onNodeWithTag("detail_lazy_column")

        // Registrar email & phone chips
        listNode.performScrollToNode(hasTestTag("registrar_email_chip"))
        composeRule.onNodeWithTag("registrar_email_chip").assertIsDisplayed()
        listNode.performScrollToNode(hasTestTag("registrar_phone_chip"))
        composeRule.onNodeWithTag("registrar_phone_chip").assertIsDisplayed()

        // IPO Details breakdown: Employee Discount, Implied Market Cap, SME Market Maker
        listNode.performScrollToNode(hasTestTag("detail_employee_discount"))
        composeRule.onNodeWithTag("detail_employee_discount").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_implied_market_cap").assertIsDisplayed()
        listNode.performScrollToNode(hasTestTag("detail_market_maker"))
        composeRule.onNodeWithTag("detail_market_maker").assertIsDisplayed()

        // Enriched Anchor Investors card visible even on a listed IPO
        listNode.performScrollToNode(hasTestTag("anchor_investors_card"))
        composeRule.onNodeWithTag("anchor_bid_date").assertIsDisplayed()
        composeRule.onNodeWithTag("anchor_portion_cr").assertIsDisplayed()
        composeRule.onNodeWithTag("anchor_shares").assertIsDisplayed()
        composeRule.onNodeWithTag("anchor_lockin_30").assertIsDisplayed()
        composeRule.onNodeWithTag("anchor_lockin_90").assertIsDisplayed()
        composeRule.onNodeWithTag("anchor_pdf_button").assertIsDisplayed()

        // Company Registered Office & Investor Desk
        listNode.performScrollToNode(hasTestTag("company_office_contact_card"))
        composeRule.onNodeWithTag("company_address_row").assertIsDisplayed()
        composeRule.onNodeWithTag("company_email_row").assertIsDisplayed()
        composeRule.onNodeWithTag("company_phone_row").assertIsDisplayed()
        composeRule.onNodeWithTag("company_website_row").assertIsDisplayed()

        // Offer Documents card visible on listed IPO with RHP + Anchor PDF
        listNode.performScrollToNode(hasTestTag("offer_documents_card"))
        composeRule.onNodeWithTag("doc_row_rhp").assertIsDisplayed()
        composeRule.onNodeWithTag("doc_row_anchor_pdf").assertIsDisplayed()

        // Editorial Summary card above FAQs
        listNode.performScrollToNode(hasTestTag("editorial_summary_card"))
        composeRule.onNodeWithText("IPO Guruji Editorial Summary").assertIsDisplayed()
        composeRule.onNodeWithTag("editorial_summary_text").assertIsDisplayed()
    }
}
