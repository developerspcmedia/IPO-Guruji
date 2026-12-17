package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.example.data.local.IpoSeedData
import com.example.data.model.BoardType
import com.example.ui.components.AppNavigationDrawerSheet
import com.example.ui.components.DrawerMenuItemId
import com.example.ui.screens.IpoBoardScreen
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.BoardFilter
import com.example.ui.viewmodel.BoardTimelineTab
import com.example.ui.viewmodel.IpoBoardUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SidebarAndBoardHeaderTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `drawer does not contain IPO Guruji text brand icon or Sync IPO Data while keeping profile and social row`() {
        composeTestRule.setContent {
            IpoPulseTheme(darkTheme = true) {
                AppNavigationDrawerSheet(
                    activeItem = DrawerMenuItemId.HOME,
                    liveIpoCount = 12,
                    lastSyncedLabel = "Just now",
                    drawerWidth = 300.dp,
                    onSelectItem = {},
                    onQuickSyncCatalog = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        // Removed brand header elements and sidebar sync button
        composeTestRule.onNodeWithText("IPO Guruji", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("IPO Guruji Brand Emblem").assertDoesNotExist()
        composeTestRule.onNodeWithText("Sync IPO Data", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithTag("drawer_sync_catalog_pill").assertDoesNotExist()

        // Preserved Investor Profile card, menu items, and fixed social row
        composeTestRule.onNodeWithTag("drawer_user_profile_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("drawer_item_home").assertIsDisplayed()
        composeTestRule.onNodeWithTag("drawer_social_row").assertIsDisplayed()
    }

    @Test
    fun `main header shows app icon and bold IPO Guruji only and moves Mainboard SME count label above first card`() {
        val sampleMainboardIpos = IpoSeedData.createInitialCatalog()
            .filter { it.boardType == BoardType.MAINBOARD }
            .take(2)
        assertTrue(sampleMainboardIpos.size == 2)
        val expectedLabel = "Mainboard • 2 IPOs"

        composeTestRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                IpoBoardScreen(
                    uiState = IpoBoardUiState(
                        isLoading = false,
                        allIpos = sampleMainboardIpos,
                        filteredIpos = sampleMainboardIpos,
                        boardFilter = BoardFilter.MAINBOARD,
                        timelineTab = BoardTimelineTab.CURRENT,
                        lastSyncedLabel = "Just now",
                        subscriptionSourcesStatusLine = "Sources: InvestorGain ✓, IPOWatch ✓, NSE ✓",
                    ),
                    onSelectBoardFilter = {},
                    onSelectStatusFilter = {},
                    onSearchQueryChange = {},
                    onToggleSearch = {},
                    onRefresh = {},
                    onOpenRadar = {},
                    onOpenSettings = {},
                    onIpoClick = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        // Top header shows app icon + "IPO Guruji" on the same line, plus right-aligned actions
        val logoNode = composeTestRule.onNode(
            hasTestTag("opening_brand_logo") and hasAnyAncestor(hasTestTag("board_top_header")),
        ).assertIsDisplayed()
        val titleNode = composeTestRule.onNode(
            hasTestTag("board_header_title") and
                hasText("IPO Guruji") and
                hasAnyAncestor(hasTestTag("board_top_header")),
        ).assertIsDisplayed()

        // Right-aligned header actions remain in the top bar
        composeTestRule.onNode(
            hasTestTag("share_board_button") and hasAnyAncestor(hasTestTag("board_top_header")),
        ).assertIsDisplayed()
        composeTestRule.onNode(
            hasTestTag("calendar_shortcut_button") and hasAnyAncestor(hasTestTag("board_top_header")),
        ).assertIsDisplayed()
        composeTestRule.onNode(
            hasTestTag("search_toggle_button") and hasAnyAncestor(hasTestTag("board_top_header")),
        ).assertIsDisplayed()
        composeTestRule.onNode(
            hasTestTag("settings_button") and hasAnyAncestor(hasTestTag("board_top_header")),
        ).assertIsDisplayed()

        // Brand icon and title are aligned on the same horizontal line
        val logoBounds = logoNode.getUnclippedBoundsInRoot()
        val titleBounds = titleNode.getUnclippedBoundsInRoot()
        assertTrue(
            "Expected app icon (${logoBounds.right}) to sit to the left of IPO Guruji (${titleBounds.left})",
            logoBounds.right <= titleBounds.left,
        )
        assertTrue(
            "Expected app icon and IPO Guruji title to be on the same line",
            titleBounds.top < logoBounds.bottom && titleBounds.bottom > logoBounds.top,
        )

        // Subtitle is NOT inside the top header
        composeTestRule.onNode(
            hasText(expectedLabel) and hasAnyAncestor(hasTestTag("board_top_header")),
        ).assertDoesNotExist()

        // Mainboard/SME and count label appears outside the top header, sticky above the list & first card
        val labelRowNode = composeTestRule.onNode(
            hasTestTag("board_count_label_text") and hasText(expectedLabel),
        ).assertIsDisplayed()
        composeTestRule.onNode(
            hasTestTag("board_count_label_row") and hasAnyAncestor(hasTestTag("ipo_lazy_column")),
        ).assertDoesNotExist()

        val firstCardNode = composeTestRule.onNodeWithTag("ipo_card_${sampleMainboardIpos.first().id}")
            .assertExists()
        val labelBounds = labelRowNode.getUnclippedBoundsInRoot()
        val listBounds = composeTestRule.onNodeWithTag("ipo_lazy_column").getUnclippedBoundsInRoot()
        val firstCardBounds = firstCardNode.getUnclippedBoundsInRoot()
        val headerBounds = composeTestRule.onNodeWithTag("board_top_header").getUnclippedBoundsInRoot()

        assertTrue(
            "Expected label row (${labelBounds.top}) below top header (${headerBounds.bottom})",
            labelBounds.top >= headerBounds.bottom,
        )
        assertTrue(
            "Expected label row (${labelBounds.bottom}) above list (${listBounds.top})",
            labelBounds.bottom <= listBounds.top + 4.dp,
        )
        assertTrue(
            "Expected label row (${labelBounds.bottom}) above first card (${firstCardBounds.top})",
            labelBounds.bottom <= firstCardBounds.top,
        )

        // Main screen sync banner remains intact without the Sources line
        composeTestRule.onNodeWithTag("market_pulse_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("board_subscription_sources_status").assertDoesNotExist()
        composeTestRule.onNodeWithText("Sources:", substring = true).assertDoesNotExist()
    }

    @Test
    fun `sme count label reflects SME board filter above listed cards`() {
        val sampleSmeIpos = IpoSeedData.createInitialCatalog()
            .filter { it.boardType == BoardType.SME }
            .take(1)
        assertTrue(sampleSmeIpos.size == 1)

        composeTestRule.setContent {
            IpoPulseTheme(darkTheme = true) {
                IpoBoardScreen(
                    uiState = IpoBoardUiState(
                        isLoading = false,
                        allIpos = sampleSmeIpos,
                        filteredIpos = sampleSmeIpos,
                        boardFilter = BoardFilter.SME,
                        timelineTab = BoardTimelineTab.LISTED,
                        lastSyncedLabel = "Just now",
                    ),
                    onSelectBoardFilter = {},
                    onSelectStatusFilter = {},
                    onSearchQueryChange = {},
                    onToggleSearch = {},
                    onRefresh = {},
                    onOpenRadar = {},
                    onOpenSettings = {},
                    onIpoClick = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNode(
            hasText("SME • 1 IPO") and hasAnyAncestor(hasTestTag("board_top_header")),
        ).assertDoesNotExist()
        composeTestRule.onNode(
            hasTestTag("board_count_label_text") and hasText("SME • 1 IPO"),
        ).assertIsDisplayed()
        composeTestRule.onNode(
            hasContentDescription("IPO Guruji Logo") and hasAnyAncestor(hasTestTag("board_top_header")),
        ).assertIsDisplayed()
    }
}
