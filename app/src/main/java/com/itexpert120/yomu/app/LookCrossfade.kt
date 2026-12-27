package com.itexpert120.yomu.app

import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.itexpert120.yomu.core.designsystem.YomuMotion
import com.itexpert120.yomu.core.designsystem.YomuThemeMode
import com.itexpert120.yomu.core.designsystem.yomuAnimationsEnabled
import com.itexpert120.yomu.core.model.HeadingFont
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** What the whole app is drawn in: changing either redraws every screen at once. */
data class AppLook(val mode: YomuThemeMode, val headingFont: HeadingFont)

/**
 * Carries the app from one [AppLook] to the next. The new look is composed once, under a picture of
 * the old one that fades away — so a theme or title font never cuts in, and nothing recomposes
 * during the fade.
 */
@Stable
class LookCrossfade(initial: AppLook) {
    /** The look to compose in; the asked-for one as soon as the old one's picture is up. */
    var shown by mutableStateOf(initial)
        private set
    private var picture by mutableStateOf<ImageBitmap?>(null)
    private val alpha = Animatable(0f)

    suspend fun goTo(look: AppLook, activity: Activity?) {
        if (look != shown) {
            val old = if (activity != null && yomuAnimationsEnabled()) activity.window.picture() else null
            if (old != null) alpha.snapTo(1f)
            picture = old?.asImageBitmap()
            shown = look
            // The first frame composes the new look, which is a long one; fade once it is there.
            repeat(2) { withFrameNanos { } }
        }
        if (picture != null) alpha.animateTo(0f, YomuMotion.scheme.defaultEffectsSpec())
        picture = null
    }

    fun overlay(): Modifier = Modifier.drawWithContent {
        drawContent()
        picture?.let { drawImage(it, alpha = alpha.value.coerceIn(0f, 1f)) }
    }
}

/** [loaded]: the saved look is known. What came before it was never seen, so there is no fade from it. */
@Composable
fun rememberLookCrossfade(look: AppLook, loaded: Boolean): LookCrossfade {
    val activity = LocalActivity.current
    val crossfade = remember(loaded) { LookCrossfade(look) }
    LaunchedEffect(crossfade, look) { crossfade.goTo(look, activity) }
    return crossfade
}

/** What the window shows now, or null when it can't be copied (the change is then a cut). */
private suspend fun Window.picture(): Bitmap? = suspendCancellableCoroutine { continuation ->
    val view = decorView
    val bitmap = if (view.width > 0 && view.height > 0) {
        Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    } else {
        null
    }
    if (bitmap == null) {
        continuation.resume(null)
    } else {
        runCatching {
            PixelCopy.request(
                this,
                bitmap,
                { result -> continuation.resume(bitmap.takeIf { result == PixelCopy.SUCCESS }) },
                Handler(Looper.getMainLooper()),
            )
        }.onFailure { continuation.resume(null) }
    }
}
