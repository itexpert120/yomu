package com.itexpert120.yomu.feature.reader

import android.animation.ObjectAnimator
import android.content.Context
import android.content.ContextWrapper
import android.graphics.drawable.ColorDrawable
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentContainerView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.itexpert120.yomu.core.reader.ReaderNavigator

/**
 * Hosts the engine's reading view inside Compose, in a [FragmentContainerView] the navigator fills
 * itself — the engine type never appears here. Yomu chrome is drawn over this by [ReaderScreen].
 */
@Composable
fun ReaderNavigatorHost(
    navigator: ReaderNavigator,
    backgroundArgb: Long,
    ready: Boolean,
    modifier: Modifier = Modifier,
) {
    val activity = LocalContext.current.findFragmentActivity()
    // Stable across configuration changes so a restored fragment can find its container view.
    val containerId = rememberSaveable { View.generateViewId() }
    val container = remember { mutableStateOf<FragmentContainerView?>(null) }

    // Leaving the reader removes this view while the page (a WebView) may hold focus. Android then
    // asks the window to refocus during the removal, which makes Compose search for focus and
    // remeasure lazy lists in the middle of applying the screen change — an internal Compose crash
    // ("pending composition has not been applied"). Drop the page's focus as soon as the reader
    // starts leaving (the destination pauses when its exit transition begins), before removal.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        container.value?.let { if (it.hasFocus()) it.clearFocus() }
    }

    // The page holds the focus while it is in front: without it Android spends the first arrow,
    // Space or Page Down on finding something to focus. Taken after the first frame, and on return.
    LifecycleResumeEffect(ready) {
        if (ready) container.value?.requestFocus()
        onPauseOrDispose { }
    }

    val fade = remember { PageColorFade(backgroundArgb.toInt()) }
    AndroidView(
        modifier = modifier,
        onRelease = { it.clearFocus() },
        factory = { context ->
            FragmentContainerView(context).also { container.value = it }.apply {
                id = containerId
                setBackgroundColor(backgroundArgb.toInt())
                navigator.host(this, activity.supportFragmentManager)
            }
        },
        update = { container -> fade.to(container, backgroundArgb.toInt()) },
    )

    DisposableEffect(navigator) {
        ReaderHostActivity.attach(activity)
        onDispose {
            ReaderHostActivity.detach(activity)
            navigator.unhost()
        }
    }
}

/** The room around the page takes a new theme's colour as the page does (applyColors in yomu-reader.js). */
private class PageColorFade(private var color: Int) {
    private var running: ObjectAnimator? = null

    fun to(view: View, next: Int) {
        if (next == color) return
        running?.cancel()
        val from = (view.background as? ColorDrawable)?.color ?: color
        color = next
        running = ObjectAnimator.ofArgb(view, "backgroundColor", from, next).setDuration(PageFadeMillis).apply { start() }
    }
}

private const val PageFadeMillis = 160L

private fun Context.findFragmentActivity(): FragmentActivity {
    var context = this
    while (context is ContextWrapper) {
        if (context is FragmentActivity) return context
        context = context.baseContext
    }
    error("Reader must be hosted in a FragmentActivity")
}
