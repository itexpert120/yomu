package com.itexpert120.yomu.app

import android.app.Activity
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/**
 * Runs this window at the display's highest refresh rate, at the resolution it is in: animations tick
 * on vsync, and without being asked a display may stay at 120 Hz while the app is only given every
 * second frame. The system still wins when it must (battery saver, heat, the user's own setting).
 * Android 15's power saving, under which views without a rate of their own draw at about 60, is
 * declined too.
 *
 * Asked again whenever the display changes while the activity is started: some devices list only
 * their 60 Hz modes while battery saver is on, and a mode picked then would outlast it.
 */
fun ComponentActivity.runAtFullFrameRate() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) window.isFrameRatePowerSavingsBalanced = false
    askForFastestMode()
    val displays = getSystemService(DisplayManager::class.java) ?: return
    val listener = object : DisplayManager.DisplayListener {
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == currentDisplay()?.displayId) askForFastestMode()
        }

        override fun onDisplayAdded(displayId: Int) = Unit

        override fun onDisplayRemoved(displayId: Int) = Unit
    }
    lifecycle.addObserver(
        object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                askForFastestMode()
                displays.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
            }

            override fun onStop(owner: LifecycleOwner) = displays.unregisterDisplayListener(listener)
        },
    )
}

@Suppress("DEPRECATION")
private fun Activity.currentDisplay(): Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else windowManager.defaultDisplay

private fun Activity.askForFastestMode() {
    runCatching {
        val display = currentDisplay() ?: return
        val current = display.mode
        val fastest = display.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .maxByOrNull { it.refreshRate }
            ?: return
        val attributes = window.attributes
        // The display also changes for our own switch: don't lay the window out again for nothing.
        if (attributes.preferredDisplayModeId == fastest.modeId) return
        window.attributes = attributes.apply {
            preferredDisplayModeId = fastest.modeId
            preferredRefreshRate = fastest.refreshRate
        }
    }
}
