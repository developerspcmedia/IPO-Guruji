package com.example

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Resources
import com.example.ai.configureAppCheck
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.AppCheckToken
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppCheckInitTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        ShadowLog.clear()
        val appContext = androidx.test.core.app.ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            FirebaseApp.initializeApp(
                appContext,
                FirebaseOptions.Builder()
                    .setApplicationId("1:123456789012:android:abcdef123456")
                    .setApiKey("test-api-key")
                    .setProjectId("test-project-id")
                    .build(),
            )
        }
        context = appContext
    }

    @Test
    fun `release configuration installs PlayIntegrityAppCheckProviderFactory without recaptcha_site_key lookup`() {
        val lookedUpResources = mutableListOf<String>()
        val trackingResources = object : Resources(
            context.resources.assets,
            context.resources.displayMetrics,
            context.resources.configuration,
        ) {
            @Deprecated("Deprecated in Java")
            override fun getIdentifier(name: String, defType: String?, defPackage: String?): Int {
                lookedUpResources += name
                return 0
            }
        }
        val wrappedContext = object : ContextWrapper(context) {
            override fun getResources(): Resources = trackingResources
        }

        var installedFactory: AppCheckProviderFactory? = null
        configureAppCheck(
            context = wrappedContext,
            intent = null,
            isDebug = false,
            installFactory = { factory ->
                installedFactory = factory
                null
            },
        )

        assertNotNull(installedFactory)
        assertTrue(
            "Expected PlayIntegrityAppCheckProviderFactory in release, got ${installedFactory!!::class.java.name}",
            installedFactory is PlayIntegrityAppCheckProviderFactory,
        )
        assertFalse(
            "Release App Check setup must not look up recaptcha_site_key",
            lookedUpResources.any { it.contains("recaptcha", ignoreCase = true) },
        )

        val logs = ShadowLog.getLogsForTag("AppCheckInit")
        assertTrue(
            "Expected 'AppCheck provider: PlayIntegrity' log, got: ${logs.map { it.msg }}",
            logs.any { it.msg == "AppCheck provider: PlayIntegrity" },
        )
        assertFalse(
            "No recaptcha logs expected in release setup",
            logs.any { it.msg.contains("recaptcha", ignoreCase = true) },
        )
    }

    @Test
    fun `debug configuration installs DebugAppCheckProviderFactory and logs provider`() {
        val debugIntent = Intent().putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", "debug-secret-123")
        var installedFactory: AppCheckProviderFactory? = null

        configureAppCheck(
            context = context,
            intent = debugIntent,
            isDebug = true,
            installFactory = { factory ->
                installedFactory = factory
                null
            },
        )

        assertNotNull(installedFactory)
        assertTrue(
            "Expected DebugAppCheckProviderFactory in debug, got ${installedFactory!!::class.java.name}",
            installedFactory is DebugAppCheckProviderFactory,
        )

        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val savedSecret = context
            .getSharedPreferences("com.google.firebase.appcheck.debug.store.$persistenceKey", Context.MODE_PRIVATE)
            .getString("com.google.firebase.appcheck.debug.DEBUG_SECRET", null)
        assertEquals("debug-secret-123", savedSecret)

        val logs = ShadowLog.getLogsForTag("AppCheckInit")
        assertTrue(
            "Expected 'AppCheck provider: Debug' log, got: ${logs.map { it.msg }}",
            logs.any { it.msg == "AppCheck provider: Debug" },
        )
    }

    @Test
    fun `token fetch failure logs error message and exception class`() {
        val failureException = IllegalStateException("Play Integrity attestation rejected")

        configureAppCheck(
            context = context,
            intent = null,
            isDebug = false,
            installFactory = {
                Tasks.forException<AppCheckToken>(failureException)
            },
        )
        ShadowLooper.idleMainLooper()

        val logs = ShadowLog.getLogsForTag("AppCheckInit")
        assertTrue(
            "Expected token fetch failure log with exception class and message, got: ${logs.map { it.msg }}",
            logs.any {
                it.msg.contains("IllegalStateException") &&
                    it.msg.contains("Play Integrity attestation rejected")
            },
        )
    }
}
