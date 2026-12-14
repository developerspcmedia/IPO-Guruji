package com.example

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.IpoDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.IpoNewsRepository
import com.example.data.repository.IpoRepository
import com.example.ui.navigation.AppNavigation
import com.example.ui.theme.IpoPulseTheme
import com.example.ui.viewmodel.BoardFilter
import com.example.ui.viewmodel.BoardTimelineTab
import com.example.ui.viewmodel.IpoBoardViewModel
import com.example.ui.viewmodel.StatusFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DrawerHomeNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `clicking sidebar Home from News, USA, and SME Listed tabs returns cleanly to India Homepage`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, IpoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = IpoRepository(ipoDao = db.ipoDao())
            val prefs = UserPreferencesRepository(context)
            val viewModel = IpoBoardViewModel(
                ipoRepository = repo,
                preferencesRepository = prefs,
                newsRepository = IpoNewsRepository(enableNetworkFetch = false),
            )

            composeRule.setContent {
                val uiState = viewModel.uiState.collectAsState().value
                IpoPulseTheme {
                    AppNavigation(
                        boardViewModel = viewModel,
                        uiState = uiState,
                        ipoRepository = repo,
                    )
                }
            }
            composeRule.waitForIdle()

            // 1) Navigate to News tab, open drawer, press Home -> must return to India Homepage
            composeRule.onNodeWithTag("bottom_bar_news").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("news_menu_drawer_button").assertIsDisplayed().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("drawer_item_home").assertIsDisplayed().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("menu_drawer_button").assertIsDisplayed()

            // 2) Navigate to USA tab, open drawer, press Home -> must return to India Homepage
            composeRule.onNodeWithTag("bottom_bar_usa").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("us_board_menu_button").assertIsDisplayed().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("drawer_item_home").assertIsDisplayed().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("menu_drawer_button").assertIsDisplayed()

            // 3) Put India board in SME + Listed + Search + SavedOnly, press Home -> must reset cleanly
            viewModel.setBoardFilter(BoardFilter.SME)
            viewModel.setTimelineTab(BoardTimelineTab.LISTED)
            viewModel.setSearchActive(true)
            viewModel.setSearchQuery("Tata")
            viewModel.setSavedOnlyFilter(true)
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("menu_drawer_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("drawer_item_home").assertIsDisplayed().performClick()
            composeRule.waitForIdle()

            val state = viewModel.uiState.value
            assertEquals(BoardTimelineTab.CURRENT, state.timelineTab)
            assertEquals(BoardFilter.MAINBOARD, state.boardFilter)
            assertEquals(StatusFilter.ALL, state.statusFilter)
            assertFalse(state.isSearchActive)
            assertEquals("", state.searchQuery)
            assertFalse(state.savedOnlyFilter)
        } finally {
            db.close()
        }
    }
}
