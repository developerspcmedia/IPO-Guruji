package com.example.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.AppCheckToken
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

private const val TAG = "AppCheckInit"

// App Check contract keys defined by the Firebase SDK and runtime harness.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val DEBUG_PROVIDER_FACTORY_CLASS =
    "com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory"

fun configureAppCheck(context: Context, intent: Intent?) {
    configureAppCheck(
        context = context,
        intent = intent,
        isDebug = BuildConfig.DEBUG,
    )
}

internal fun configureAppCheck(
    context: Context,
    intent: Intent?,
    isDebug: Boolean = BuildConfig.DEBUG,
    installFactory: (AppCheckProviderFactory) -> Task<AppCheckToken>? = { factory ->
        val appCheck = FirebaseAppCheck.getInstance()
        appCheck.installAppCheckProviderFactory(factory)
        appCheck.getAppCheckToken(false)
    },
) {
    try {
        // 1. Ensure FirebaseApp is initialized
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val factory = if (isDebug) {
            // 2. Debug: Read debug token from launch Intent extra
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)

            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE,
                )
                // CRITICAL: Use synchronous commit() so the secret is persisted before
                // DebugAppCheckProviderFactory reads it.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            val debugFactory = Class.forName(DEBUG_PROVIDER_FACTORY_CLASS)
                .getMethod("getInstance")
                .invoke(null) as AppCheckProviderFactory
            Log.i(TAG, "AppCheck provider: Debug")
            debugFactory
        } else {
            // 3. Release: Install Play Integrity provider factory
            Log.i(TAG, "AppCheck provider: PlayIntegrity")
            PlayIntegrityAppCheckProviderFactory.getInstance()
        }

        val tokenTask = installFactory(factory)
        if (tokenTask != null) {
            observeAppCheckTokenFailure(tokenTask)
        }
    } catch (e: Exception) {
        Log.e(
            TAG,
            "Failed to initialize Firebase App Check [${e.javaClass.name}]: ${e.message}",
            e,
        )
    }
}

internal fun observeAppCheckTokenFailure(tokenTask: Task<AppCheckToken>) {
    tokenTask.addOnFailureListener { e ->
        Log.e(
            TAG,
            "AppCheck token fetch failed [${e.javaClass.name}]: ${e.message}",
            e,
        )
    }
}
