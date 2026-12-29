package com.itexpert120.yomu.app

import android.os.Build
import android.view.Window

/**
 * Leaves the refresh rate to the display and the user's own setting, at its fullest.
 *
 * The window must never ask for a display mode or rate itself (`preferredDisplayModeId`,
 * `preferredRefreshRate`): that pins the display for as long as the app is open, and tablets with a
 * refresh rate setting for each app then lock theirs as managed by the app, whatever they really run
 * it at. What is left to do is to decline Android 15's power saving, under which views without a
 * preference of their own are drawn at about 60 Hz on a faster display. The page curl, a surface
 * outside the window, asks for the full rate itself while a page turns.
 */
fun Window.runAtFullFrameRate() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) isFrameRatePowerSavingsBalanced = false
}
