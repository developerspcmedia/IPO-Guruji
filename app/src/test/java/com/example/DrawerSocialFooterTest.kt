package com.example

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.AppNavigationDrawerSheet
import com.example.ui.components.DrawerMenuItemId
import com.example.ui.components.DrawerSocialLink
import com.example.ui.components.openDrawerSocialLink
import com.example.ui.theme.IpoPulseTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DrawerSocialFooterTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `social row is fixed in drawer footer outside scrollable menu list with version text below`() {
        composeTestRule.setContent {
            IpoPulseTheme(darkTheme = true) {
                AppNavigationDrawerSheet(
                    activeItem = DrawerMenuItemId.HOME,
                    liveIpoCount = 10,
                    lastSyncedLabel = "Just now",
                    drawerWidth = 300.dp,
                    onSelectItem = {},
                    onQuickSyncCatalog = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        // Social row and version text are immediately visible in the fixed footer without scrolling
        val socialRowNode = composeTestRule.onNodeWithTag("drawer_social_row").assertIsDisplayed()
        val versionNode = composeTestRule.onNodeWithTag("drawer_app_version_footer")
            .assertIsDisplayed()

        // Verify social row is inside fixed footer and NOT inside the scrollable menu list
        composeTestRule.onNode(
            hasTestTag("drawer_social_row") and hasAnyAncestor(hasTestTag("drawer_fixed_footer")),
        ).assertExists()
        composeTestRule.onNode(
            hasTestTag("drawer_social_row") and hasAnyAncestor(hasTestTag("drawer_scrollable_menu_list")),
        ).assertDoesNotExist()
        composeTestRule.onNode(
            hasTestTag("drawer_app_version_footer") and hasAnyAncestor(hasTestTag("drawer_scrollable_menu_list")),
        ).assertDoesNotExist()

        val initialSocialBounds = socialRowNode.getUnclippedBoundsInRoot()
        val versionBounds = versionNode.getUnclippedBoundsInRoot()

        // Version text sits below the social row and matches BuildConfig.VERSION_NAME
        assertTrue(
            "Expected version text top (${versionBounds.top}) to be below social row bottom (${initialSocialBounds.bottom})",
            versionBounds.top >= initialSocialBounds.bottom,
        )
        composeTestRule.onNode(
            hasTestTag("drawer_app_version_footer") and hasText("Version ${BuildConfig.VERSION_NAME}"),
        ).assertExists()

        // Scroll the menu list all the way to Exit App; fixed social row must not move
        composeTestRule.onNodeWithTag("drawer_item_exit_app").performScrollTo().assertIsDisplayed()
        composeTestRule.waitForIdle()
        val afterScrollSocialBounds = socialRowNode.getUnclippedBoundsInRoot()
        assertEquals(initialSocialBounds.top, afterScrollSocialBounds.top)
        assertEquals(initialSocialBounds.bottom, afterScrollSocialBounds.bottom)
    }

    @Test
    fun `each social icon has required contentDescription order size and opens exact URL`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val shadowApp = Shadows.shadowOf(app)

        composeTestRule.setContent {
            IpoPulseTheme(darkTheme = false) {
                AppNavigationDrawerSheet(
                    activeItem = DrawerMenuItemId.HOME,
                    liveIpoCount = 5,
                    lastSyncedLabel = "Just now",
                    drawerWidth = 300.dp,
                    onSelectItem = {},
                    onQuickSyncCatalog = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        val expected = listOf(
            "Facebook" to "https://www.facebook.com/developers.pcmedia",
            "Instagram" to "https://www.instagram.com/developers.pcmedia",
            "Play Store" to "https://play.google.com/store/apps/dev?id=8510856189020345692",
            "WhatsApp channel" to "https://whatsapp.com/channel/0029Vb9ydpK59PwQMSexbb0g",
        )

        var previousLeft = (-1).dp
        expected.forEach { (description, expectedUrl) ->
            val node = composeTestRule.onNodeWithContentDescription(description).assertIsDisplayed()
            val bounds = node.getUnclippedBoundsInRoot()

            // Verify left-to-right order and >= 44dp touch target
            assertTrue(
                "Expected $description (${bounds.left}) to appear to the right of previous icon ($previousLeft)",
                bounds.left > previousLeft,
            )
            assertTrue(
                "Expected $description width (${bounds.right - bounds.left}) >= 44.dp",
                (bounds.right - bounds.left) >= 44.dp,
            )
            assertTrue(
                "Expected $description height (${bounds.bottom - bounds.top}) >= 44.dp",
                (bounds.bottom - bounds.top) >= 44.dp,
            )
            previousLeft = bounds.left

            // Drain any stale intents then click the icon
            while (shadowApp.nextStartedActivity != null) {
                // clear queue
            }
            node.performClick()
            composeTestRule.waitForIdle()

            val startedIntent = shadowApp.nextStartedActivity
            assertNotNull("Expected Intent.ACTION_VIEW for $description", startedIntent)
            assertEquals(Intent.ACTION_VIEW, startedIntent.action)
            assertEquals(expectedUrl, startedIntent.dataString)
        }
    }

    @Test
    fun `Play Store link falls back to browser URL when Play app is unavailable`() {
        val baseContext = ApplicationProvider.getApplicationContext<Application>()
        val launchedIntents = mutableListOf<Intent>()
        val fallbackContext = object : ContextWrapper(baseContext) {
            override fun startActivity(intent: Intent) {
                if (intent.`package` == "com.android.vending") {
                    throw ActivityNotFoundException("Play Store app not installed")
                }
                launchedIntents += intent
            }
        }

        openDrawerSocialLink(
            context = fallbackContext,
            link = DrawerSocialLink.PLAY_STORE,
        )

        assertEquals(1, launchedIntents.size)
        val fallbackIntent = launchedIntents.single()
        assertEquals(Intent.ACTION_VIEW, fallbackIntent.action)
        assertNull("Fallback browser intent must not target com.android.vending", fallbackIntent.`package`)
        assertEquals(
            "https://play.google.com/store/apps/dev?id=8510856189020345692",
            fallbackIntent.dataString,
        )
    }
}
