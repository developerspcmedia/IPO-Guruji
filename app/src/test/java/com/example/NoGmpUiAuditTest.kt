package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.IpoSeedData
import com.example.data.model.BoardType
import com.example.data.model.IpoEntity
import com.example.data.model.IpoNewsCatalog
import com.example.data.model.IpoStatus
import com.example.data.model.NewsCategory
import com.example.ui.components.IpoCard
import com.example.ui.components.buildBoardShareMessage
import com.example.ui.components.buildIpoShareMessage
import com.example.ui.screens.IpoDetailScreen
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.BoardSortMode
import com.example.ui.viewmodel.DetailTab
import com.example.ui.viewmodel.RadarSortMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NoGmpUiAuditTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val bannedPatterns = listOf(
        Regex("\\bgmp\\b", RegexOption.IGNORE_CASE),
        Regex("\\bsmp\\b", RegexOption.IGNORE_CASE),
        Regex("grey\\s*market", RegexOption.IGNORE_CASE),
        Regex("gray\\s*market", RegexOption.IGNORE_CASE),
        Regex("kostak", RegexOption.IGNORE_CASE),
        Regex("subject\\s+to\\s+sauda", RegexOption.IGNORE_CASE),
        Regex("expected\\s+gain", RegexOption.IGNORE_CASE),
        Regex("estimated\\s+listing", RegexOption.IGNORE_CASE),
        Regex("expected\\s+listing", RegexOption.IGNORE_CASE),
        Regex("est\\.?\\s+listing", RegexOption.IGNORE_CASE),
        Regex("unofficial", RegexOption.IGNORE_CASE),
        Regex("rumou?r", RegexOption.IGNORE_CASE),
    )

    private fun assertContainsNoBannedGmpTerms(surfaceName: String, text: String) {
        val hit = bannedPatterns.firstOrNull { it.containsMatchIn(text) }
        assertTrue(
            "Found prohibited GMP-related term (${hit?.pattern}) in $surfaceName: \"$text\"",
            hit == null,
        )
    }

    private fun collectAllSemanticsStrings(node: SemanticsNode, out: MutableList<String>) {
        node.config.getOrNull(SemanticsProperties.Text)?.forEach { annotated ->
            out += annotated.text
        }
        node.config.getOrNull(SemanticsProperties.EditableText)?.let { annotated ->
            out += annotated.text
        }
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.forEach { desc ->
            out += desc
        }
        node.children.forEach { child ->
            collectAllSemanticsStrings(child, out)
        }
    }

    private fun assertComposeTreeHasNoGmpText(surfaceName: String) {
        val mergedStrings = mutableListOf<String>()
        val unmergedStrings = mutableListOf<String>()
        collectAllSemanticsStrings(composeRule.onRoot(useUnmergedTree = false).fetchSemanticsNode(), mergedStrings)
        collectAllSemanticsStrings(composeRule.onRoot(useUnmergedTree = true).fetchSemanticsNode(), unmergedStrings)
        val combined = (mergedStrings + unmergedStrings).distinct()
        assertTrue("Expected rendered UI text for $surfaceName", combined.isNotEmpty())
        combined.forEach { text ->
            assertContainsNoBannedGmpTerms(surfaceName, text)
        }
    }

    private fun sampleIpo(
        id: String,
        name: String,
        status: IpoStatus,
        openDate: String,
        closeDate: String,
        allotmentDate: String,
        listingDate: String,
        priceLow: Int,
        priceHigh: Int,
        lotSize: Int,
        totalSubX: Double = 0.0,
        listingPrice: Double = 0.0,
        boardType: BoardType = BoardType.MAINBOARD,
    ): IpoEntity {
        val base = IpoSeedData.createInitialCatalog().first()
        return base.copy(
            id = id,
            companyName = name,
            boardType = boardType,
            status = status,
            openDate = openDate,
            closeDate = closeDate,
            allotmentDate = allotmentDate,
            listingDate = listingDate,
            priceLow = priceLow,
            priceHigh = priceHigh,
            lotSize = lotSize,
            totalSubX = totalSubX,
            listingPrice = listingPrice,
        )
    }

    @Test
    fun ipoCards_showOfficialDataPerStatus_andNeverRenderGmpText() {
        fun dateOffsetDays(days: Int): String {
            val cal = java.util.Calendar.getInstance()
            cal.add(java.util.Calendar.DAY_OF_YEAR, days)
            return java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.ENGLISH).format(cal.time)
        }

        val upcomingIpo = sampleIpo(
            id = "audit-upcoming",
            name = "Alpha Upcoming Ltd",
            status = IpoStatus.UPCOMING,
            openDate = dateOffsetDays(10),
            closeDate = dateOffsetDays(12),
            allotmentDate = dateOffsetDays(13),
            listingDate = dateOffsetDays(17),
            priceLow = 310,
            priceHigh = 325,
            lotSize = 46,
        )
        val liveIpo = sampleIpo(
            id = "audit-live",
            name = "Foodlink F&B Holdings",
            status = IpoStatus.LIVE,
            openDate = dateOffsetDays(-1),
            closeDate = dateOffsetDays(2),
            allotmentDate = dateOffsetDays(4),
            listingDate = dateOffsetDays(6),
            priceLow = 140,
            priceHigh = 148,
            lotSize = 100,
            totalSubX = 1.49,
        )
        val closedIpo = sampleIpo(
            id = "audit-closed",
            name = "Beta Closed Corp",
            status = IpoStatus.CLOSED,
            openDate = dateOffsetDays(-6),
            closeDate = dateOffsetDays(-2),
            allotmentDate = dateOffsetDays(1),
            listingDate = dateOffsetDays(4),
            priceLow = 200,
            priceHigh = 212,
            lotSize = 70,
            totalSubX = 8.20,
        )
        val listedIpo = sampleIpo(
            id = "audit-listed",
            name = "Gamma Listed Industries",
            status = IpoStatus.CLOSED,
            openDate = dateOffsetDays(-25),
            closeDate = dateOffsetDays(-22),
            allotmentDate = dateOffsetDays(-20),
            listingDate = dateOffsetDays(-16),
            priceLow = 95,
            priceHigh = 100,
            lotSize = 150,
            totalSubX = 14.50,
            listingPrice = 118.5,
        )

        composeRule.setContent {
            IpoPulseTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    IpoCard(ipo = upcomingIpo, onClick = {}, onShareClick = {})
                    IpoCard(ipo = liveIpo, onClick = {}, onShareClick = {})
                    IpoCard(ipo = closedIpo, onClick = {}, onShareClick = {})
                    IpoCard(ipo = listedIpo, onClick = {}, onShareClick = {}, isListedTab = true)
                }
            }
        }

        // Verify official data per status on each specific card
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("ipo_card_audit-upcoming")) and hasText("Price Band", substring = true),
            useUnmergedTree = true,
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("ipo_card_audit-upcoming")) and hasText("Lot Size", substring = true),
            useUnmergedTree = true,
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("ipo_card_audit-live")) and hasText("1.49x", substring = true),
            useUnmergedTree = true,
        ).performScrollTo().assertIsDisplayed()
        composeRule.onAllNodes(
            hasAnyAncestor(hasTestTag("ipo_card_audit-live")) and hasText("Close Date", substring = true),
            useUnmergedTree = true,
        ).onFirst().performScrollTo().assertIsDisplayed()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("ipo_card_audit-closed")) and hasText("Allotment Date", substring = true),
            useUnmergedTree = true,
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("ipo_card_audit-closed")) and hasText("Listing Date", substring = true),
            useUnmergedTree = true,
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("ipo_card_audit-listed")) and hasText("Issue Price", substring = true),
            useUnmergedTree = true,
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNode(
            hasAnyAncestor(hasTestTag("ipo_card_audit-listed")) and hasText("Listing Price", substring = true),
            useUnmergedTree = true,
        ).performScrollTo().assertIsDisplayed()

        // Verify ZERO GMP terms anywhere in the rendered tree
        assertComposeTreeHasNoGmpText("IpoCards(UPCOMING/LIVE/CLOSED/LISTED)")
    }

    @Test
    fun ipoDetailScreen_displaysPublicDataDisclaimer_andContainsNoGmpElements() {
        val liveIpo = sampleIpo(
            id = "audit-detail-live",
            name = "Foodlink F&B Holdings",
            status = IpoStatus.LIVE,
            openDate = "28 Nov 2026",
            closeDate = "02 Dec 2026",
            allotmentDate = "03 Dec 2026",
            listingDate = "05 Dec 2026",
            priceLow = 140,
            priceHigh = 148,
            lotSize = 100,
            totalSubX = 1.49,
        )

        composeRule.setContent {
            IpoPulseTheme {
                IpoDetailScreen(
                    ipo = liveIpo,
                    selectedTab = DetailTab.ALL,
                    onSelectTab = {},
                    onBack = {},
                    onUpdateLots = {},
                    onAdImpression = {},
                )
            }
        }

        // Scroll to public data disclaimer note and confirm exact wording
        composeRule.onNodeWithTag("detail_lazy_column")
            .performScrollToNode(hasTestTag("ipo_detail_public_data_note"))
        composeRule.onNodeWithText("Data from public sources. Not investment advice.").assertIsDisplayed()

        // Verify ZERO GMP terms anywhere in the detail screen tree
        assertComposeTreeHasNoGmpText("IpoDetailScreen(DetailTab.ALL)")
    }

    @Test
    fun stringResources_sortModes_newsCatalog_andShareMessages_containNoGmpText() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()

        // Audit every string resource declared in R.string
        R.string::class.java.fields.forEach { field ->
            val resId = field.getInt(null)
            val value = runCatching { context.getString(resId) }.getOrNull() ?: return@forEach
            assertContainsNoBannedGmpTerms("R.string.${field.name}", value)
        }

        // Audit sort/filter/tab/news labels
        RadarSortMode.entries.forEach { assertContainsNoBannedGmpTerms("RadarSortMode.${it.name}", it.label) }
        BoardSortMode.entries.forEach { assertContainsNoBannedGmpTerms("BoardSortMode.${it.name}", it.label) }
        DetailTab.entries.forEach { assertContainsNoBannedGmpTerms("DetailTab.${it.name}", it.label) }
        NewsCategory.entries.forEach { assertContainsNoBannedGmpTerms("NewsCategory.${it.name}", it.label) }

        // Audit bundled news items
        IpoNewsCatalog.getLatestNews().forEach { article ->
            assertContainsNoBannedGmpTerms("News(${article.id}).title", article.title)
            assertContainsNoBannedGmpTerms("News(${article.id}).summary", article.summary)
            article.fullBody.forEach { para ->
                assertContainsNoBannedGmpTerms("News(${article.id}).body", para)
            }
        }

        // Audit share text for all seed IPOs
        val initialCatalog = IpoSeedData.createInitialCatalog()
        initialCatalog.forEach { ipo ->
            assertContainsNoBannedGmpTerms("Share(${ipo.id})", buildIpoShareMessage(ipo))
        }
        assertContainsNoBannedGmpTerms("BoardShare", buildBoardShareMessage(initialCatalog))

        // Audit IpoEntity reflection fields to guarantee no GMP property exists on the data model
        val ipoFieldNames = IpoEntity::class.java.declaredFields.map { it.name }
        assertFalse(
            "IpoEntity must not declare any GMP field, found: $ipoFieldNames",
            ipoFieldNames.any { it.contains("gmp", ignoreCase = true) || it.contains("kostak", ignoreCase = true) },
        )
    }
}
