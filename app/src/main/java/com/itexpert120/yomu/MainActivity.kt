package com.itexpert120.yomu

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.animation.PathInterpolator
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.splashscreen.SplashScreenViewProvider
import androidx.fragment.app.FragmentActivity
import com.itexpert120.yomu.app.AppViewModel
import com.itexpert120.yomu.app.ExternalOpenViewModel
import com.itexpert120.yomu.app.SplashThemeStore
import com.itexpert120.yomu.app.YomuApp
import com.itexpert120.yomu.app.YomuSplashTheme
import com.itexpert120.yomu.app.enableYomuEdgeToEdge
import com.itexpert120.yomu.app.preferNativeRefreshRate
import com.itexpert120.yomu.app.shortcuts.AppShortcut
import com.itexpert120.yomu.app.toSplashTheme
import com.itexpert120.yomu.app.updateYomuSystemBarIcons
import com.itexpert120.yomu.core.designsystem.yomuAnimationsEnabled
import com.itexpert120.yomu.core.model.ThemePreference
import com.itexpert120.yomu.core.reader.ReaderEngine
import com.itexpert120.yomu.feature.reader.PageKeyHost
import dagger.hilt.android.AndroidEntryPoint

// FragmentActivity (not ComponentActivity) so the reading page, a fragment, can be hosted.
@AndroidEntryPoint
class MainActivity :
    FragmentActivity(),
    PageKeyHost {

    override var onPageKey: ((KeyEvent) -> Boolean)? = null

    // Before the views: the page (a WebView) would scroll on some of these keys itself, and the
    // window would change the volume. Sheets and dialogs are windows of their own, so never get here.
    @SuppressLint("RestrictedApi") // Activity's own public method; only androidx's override is marked.
    override fun dispatchKeyEvent(event: KeyEvent): Boolean = onPageKey?.invoke(event) == true || super.dispatchKeyEvent(event)

    // Activity-scoped so the same instance drives both the import (triggered here) and the
    // navigation to the imported book (collected inside the Compose nav host).
    private val appViewModel: AppViewModel by viewModels()
    private val externalOpenViewModel: ExternalOpenViewModel by viewModels()
    private val splashThemeStore by lazy { SplashThemeStore(this) }

    // Set once the start screen has its content (or a restored state needs no waiting).
    @Volatile private var contentReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashTheme = splashThemeStore.read()
        setTheme(splashTheme.styleRes)
        persistPlatformSplashTheme(splashTheme)
        val splashScreen = installSplashScreen()
        splashScreen.setOnExitAnimationListener(::animateSplashExit)
        // Before super.onCreate, so a page saved before a rotation, process death or app update can be
        // re-instantiated during restore instead of crashing; the reader replaces it.
        ReaderEngine.installRestoreGuard(this)
        super.onCreate(savedInstanceState)
        // Hold the splash until the theme is known and the library has its books, so the splash
        // fades straight into the real first frame (no skeleton swap, no sheet glide); capped so a
        // slow disk never holds the splash for long. A restored activity doesn't wait for content.
        val splashStart = SystemClock.uptimeMillis()
        contentReady = savedInstanceState != null
        splashScreen.setKeepOnScreenCondition {
            !appViewModel.appearance.value.isLoaded ||
                (!contentReady && SystemClock.uptimeMillis() - splashStart < SPLASH_CONTENT_WAIT_MS)
        }
        enableYomuEdgeToEdge()
        preferNativeRefreshRate()
        // Cold start from an external "Open with"/share, or a launcher quick action.
        if (savedInstanceState == null) handleExternalIntent(intent)
        setContent {
            YomuApp(
                appViewModel = appViewModel,
                externalOpenViewModel = externalOpenViewModel,
                onResolvedThemeChange = { updateYomuSystemBarIcons(it) },
                onSplashThemeChange = ::updateSplashTheme,
                onContentReady = { contentReady = true },
            )
        }
    }

    /**
     * Keeps the platform splash (the desk with the wordmark) visible until the first Compose frame is
     * ready, then lets the library take over through a short, reduced-motion-aware fade; nothing
     * scales.
     */
    private fun animateSplashExit(provider: SplashScreenViewProvider) {
        if (!yomuAnimationsEnabled()) {
            provider.remove()
            return
        }

        val splashView = provider.view
        val exitInterpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
        splashView.animate()
            .alpha(0f)
            .setDuration(SPLASH_EXIT_DURATION_MS)
            .setInterpolator(exitInterpolator)
            .setListener(
                object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        provider.remove()
                    }
                },
            )
            .start()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Warm start: the app is already running and the user opened another EPUB.
        handleExternalIntent(intent)
    }

    /**
     * A launcher quick action ([AppShortcut]), or an EPUB URI out of an ACTION_VIEW (intent.data) or
     * ACTION_SEND (EXTRA_STREAM) intent.
     */
    private fun handleExternalIntent(intent: Intent?) {
        AppShortcut.parse(intent?.action, intent?.getStringExtra(AppShortcut.EXTRA_BOOK_ID))?.let { shortcut ->
            externalOpenViewModel.onShortcut(shortcut)
            return
        }
        val uri = intent.extractEpubUri() ?: return
        externalOpenViewModel.onExternalUri(uri)
    }

    private fun updateSplashTheme(preference: ThemePreference, oledDark: Boolean) {
        val splashTheme = preference.toSplashTheme(oledDark)
        if (splashThemeStore.write(splashTheme)) persistPlatformSplashTheme(splashTheme)
    }

    private fun persistPlatformSplashTheme(theme: YomuSplashTheme) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setSplashScreenTheme(theme.styleRes)
        }
    }

    private companion object {
        const val SPLASH_EXIT_DURATION_MS = 220L

        // The longest the splash waits for the library's first content after the theme is known.
        const val SPLASH_CONTENT_WAIT_MS = 900L
    }
}

private fun Intent?.extractEpubUri(): Uri? {
    if (this == null) return null
    return when (action) {
        Intent.ACTION_VIEW -> data
        Intent.ACTION_SEND -> parcelableStreamExtra()
        else -> null
    }
}

@Suppress("DEPRECATION")
private fun Intent.parcelableStreamExtra(): Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
} else {
    getParcelableExtra(Intent.EXTRA_STREAM)
}
