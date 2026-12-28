package com.itexpert120.yomu.feature.reader

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.itexpert120.yomu.core.reader.PageTurn

/** The Activity, where hardware keys arrive before anything on screen sees them. */
interface PageKeyHost {
    /** Set while the reader is in front; true when it used the key. */
    var onPageKey: ((KeyEvent) -> Boolean)?
}

/** The turn [keyCode] asks for, or null for a key the page has no use for. */
internal fun pageTurnFor(keyCode: Int, shift: Boolean = false): PageTurn? = when (keyCode) {
    KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN -> PageTurn.Next
    KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_VOLUME_UP -> PageTurn.Previous
    KeyEvent.KEYCODE_DPAD_LEFT -> PageTurn.Left
    KeyEvent.KEYCODE_DPAD_RIGHT -> PageTurn.Right
    KeyEvent.KEYCODE_SPACE -> if (shift) PageTurn.Previous else PageTurn.Next
    else -> null
}

/**
 * Turns pages with hardware keys (a keyboard, a page-turner remote, the volume keys once switched
 * on). One press is one turn: repeats from a held key are swallowed, so they never pile up. A key
 * whose press was used is used up whole, its release included, or the system would show the volume
 * panel or beep for the rest of it.
 */
internal class PageKeys(
    private val volumeKeys: () -> Boolean,
    private val audioPlaying: () -> Boolean,
    /** A control over the page has the focus: it keeps the keys that move or press it. */
    private val controlFocused: () -> Boolean,
    private val onTurn: (PageTurn) -> Boolean,
) {
    private val held = HashSet<Int>()

    /** [modified]: Ctrl, Alt or Meta is down, which makes it someone else's shortcut. */
    fun onKey(keyCode: Int, down: Boolean, repeat: Int = 0, shift: Boolean = false, modified: Boolean = false): Boolean {
        if (!down) return held.remove(keyCode)
        if (repeat > 0) return keyCode in held
        held.remove(keyCode)
        val turn = pageTurnFor(keyCode, shift) ?: return false
        val left = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_UP -> !volumeKeys() || audioPlaying()
            KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_PAGE_UP -> modified
            else -> modified || controlFocused()
        }
        if (left || !onTurn(turn)) return false
        held += keyCode
        return true
    }
}

/** Gives the page the hardware keys while this destination is in front. */
@Composable
internal fun PageKeysEffect(volumeKeys: () -> Boolean, controlsShown: () -> Boolean, onTurn: (PageTurn) -> Boolean) {
    val activity = LocalActivity.current ?: return
    val host = activity as? PageKeyHost ?: return
    val keys = remember(activity) {
        val audio = activity.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        PageKeys(
            volumeKeys = volumeKeys,
            audioPlaying = { audio?.isMusicActive == true },
            controlFocused = { controlsShown() && !activity.pageHasFocus() },
            onTurn = onTurn,
        )
    }
    LifecycleResumeEffect(keys) {
        val handler: (KeyEvent) -> Boolean = { event ->
            event.action != KeyEvent.ACTION_MULTIPLE &&
                keys.onKey(
                    keyCode = event.keyCode,
                    down = event.action == KeyEvent.ACTION_DOWN,
                    repeat = event.repeatCount,
                    shift = event.isShiftPressed,
                    modified = event.isCtrlPressed || event.isAltPressed || event.isMetaPressed,
                )
        }
        host.onPageKey = handler
        onPauseOrDispose { if (host.onPageKey === handler) host.onPageKey = null }
    }
}

/** Compose's own controls focus the Compose view itself; the page is a view inside it. */
private fun Activity.pageHasFocus(): Boolean = currentFocus.let { it == null || it is android.webkit.WebView }
