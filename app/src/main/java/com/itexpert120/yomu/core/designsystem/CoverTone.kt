package com.itexpert120.yomu.core.designsystem

import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * The colour a cover lends to the surface its book sits on (Home's card, the book sheet). The hue is
 * the cover's own; how light and how strong it may be is ours, so white text always reads on it and
 * a shelf of books looks like one family.
 */
object CoverTone {
    private const val HUE_BINS = 24

    // Below this chroma a pixel is black, white or grey, and says nothing about the cover's colour.
    private const val GREY = 0.012f

    // A cover with less colour than this (a small red stamp on white) counts as colourless.
    private const val COLOUR_SHARE = 0.10f
    private const val MAX_CHROMA = 0.105f

    // A quiet cover (a dark, misty one) still gives a colour rather than a grey.
    private const val MIN_CHROMA = 0.045f

    /** The colour that stands for a cover, from its pixels (ARGB, any size; a few thousand is plenty). */
    fun seed(pixels: IntArray): Int {
        if (pixels.isEmpty()) return 0xFF5A625E.toInt()
        val weight = FloatArray(HUE_BINS)
        val sumL = FloatArray(HUE_BINS)
        val sumA = FloatArray(HUE_BINS)
        val sumB = FloatArray(HUE_BINS)
        var allL = 0f
        var coloured = 0
        for (pixel in pixels) {
            val (l, a, b) = oklab(pixel)
            allL += l
            val chroma = hypot(a, b)
            if (chroma < GREY) continue
            coloured++
            val bin = (((atan2(b, a) / TWO_PI + 1f) % 1f) * HUE_BINS).toInt().coerceIn(0, HUE_BINS - 1)
            weight[bin] += chroma
            sumL[bin] += l * chroma
            sumA[bin] += a * chroma
            sumB[bin] += b * chroma
        }
        if (coloured < pixels.size * COLOUR_SHARE) return argb(allL / pixels.size, -0.006f, 0.002f)
        // Neighbouring bins count half, so a hue that falls on a bin's edge isn't split out of the running.
        val best = weight.indices.maxBy { weight[it] + 0.5f * (weight[(it + 1) % HUE_BINS] + weight[(it + HUE_BINS - 1) % HUE_BINS]) }
        val w = weight[best].coerceAtLeast(1e-6f)
        return argb(sumL[best] / w, sumA[best] / w, sumB[best] / w)
    }

    /** [seed] as a surface for white text; [lift] steps it lighter for controls on that surface. */
    fun surface(seed: Color, dark: Boolean, lift: Float = 0f): Color {
        val (l, a, b) = oklab(seed.toArgbInt())
        val chroma = hypot(a, b)
        val hue = atan2(b, a)
        // A pale cover gives a slightly lighter surface than a deep one.
        val lightness = (if (dark) 0.33f else 0.39f) + 0.05f * l.coerceIn(0f, 1f) + lift
        var c = if (chroma < GREY) chroma else (chroma * 0.85f).coerceIn(MIN_CHROMA, MAX_CHROMA)
        repeat(12) {
            if (inGamut(lightness, c * cos(hue), c * sin(hue))) return@repeat
            c *= 0.9f
        }
        return Color(argb(lightness, c * cos(hue), c * sin(hue)))
    }

    /** [seed] as a mark on the page itself: a bar in a chart, a book's share of the time. */
    fun mark(seed: Color, dark: Boolean): Color = surface(seed, dark, lift = if (dark) 0.29f else 0.10f)

    private const val TWO_PI = (2 * Math.PI).toFloat()

    private fun Color.toArgbInt(): Int = ((255) shl 24) or ((red * 255 + 0.5f).toInt() shl 16) or ((green * 255 + 0.5f).toInt() shl 8) or (blue * 255 + 0.5f).toInt()

    private fun linear(channel: Int): Float {
        val c = channel / 255f
        return if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
    }

    private fun gamma(c: Float): Int {
        val v = if (c <= 0.0031308f) 12.92f * c else 1.055f * c.pow(1 / 2.4f) - 0.055f
        return (v * 255 + 0.5f).toInt().coerceIn(0, 255)
    }

    // Björn Ottosson's Oklab.
    private fun oklab(argb: Int): Triple<Float, Float, Float> {
        val r = linear(argb shr 16 and 0xFF)
        val g = linear(argb shr 8 and 0xFF)
        val b = linear(argb and 0xFF)
        val l = cbrt(0.41222147f * r + 0.53633254f * g + 0.051445995f * b)
        val m = cbrt(0.2119035f * r + 0.6806995f * g + 0.10739696f * b)
        val s = cbrt(0.08830246f * r + 0.28171884f * g + 0.6299787f * b)
        return Triple(
            0.21045426f * l + 0.7936178f * m - 0.004072047f * s,
            1.9779985f * l - 2.4285922f * m + 0.4505937f * s,
            0.025904037f * l + 0.78277177f * m - 0.80867577f * s,
        )
    }

    private fun linearRgb(lightness: Float, a: Float, b: Float): FloatArray {
        val l = (lightness + 0.39633778f * a + 0.21580376f * b).pow(3)
        val m = (lightness - 0.105561346f * a - 0.06385417f * b).pow(3)
        val s = (lightness - 0.08948418f * a - 1.2914855f * b).pow(3)
        return floatArrayOf(
            4.0767417f * l - 3.3077116f * m + 0.23096994f * s,
            -1.268438f * l + 2.6097574f * m - 0.34131938f * s,
            -0.0041960863f * l - 0.7034186f * m + 1.7076147f * s,
        )
    }

    private fun inGamut(l: Float, a: Float, b: Float) = linearRgb(l, a, b).all { it in -0.001f..1.001f }

    private fun argb(l: Float, a: Float, b: Float): Int {
        val (r, g, bl) = linearRgb(l, a, b)
        return (0xFF shl 24) or (gamma(r.coerceIn(0f, 1f)) shl 16) or (gamma(g.coerceIn(0f, 1f)) shl 8) or gamma(bl.coerceIn(0f, 1f))
    }
}

/** These colours as they are on a surface in a cover's colour ([CoverTone]): white words, a white button. */
fun StackColors.onCover(seed: Color): StackColors {
    val surface = CoverTone.surface(seed, isDark)
    val raised = CoverTone.surface(seed, isDark, lift = 0.055f)
    val soft = mix(surface, Color.White, 0.86f)
    return copy(
        desk = surface,
        sheet = surface,
        raised = raised,
        ink = Color.White,
        onInk = CoverTone.surface(seed, dark = true, lift = -0.04f),
        body = mix(surface, Color.White, 0.92f),
        muted = soft,
        faint = mix(surface, Color.White, 0.84f),
        rule = mix(surface, Color.White, 0.14f),
        track = mix(surface, Color.White, 0.3f),
        danger = Color(0xFFFFDDD8),
        accent = Color.White,
        onAccent = CoverTone.surface(seed, dark = true, lift = -0.04f),
        accentInk = Color.White,
        isDark = true,
        elevated = surface,
        lifted = CoverTone.surface(seed, isDark, lift = 0.15f),
    )
}

private fun mix(under: Color, over: Color, share: Float) = Color(
    red = under.red + (over.red - under.red) * share,
    green = under.green + (over.green - under.green) * share,
    blue = under.blue + (over.blue - under.blue) * share,
)

/** Runs [content] on a surface in a cover's colour: every token inside is that surface's own. */
@Composable
fun YomuCoverTheme(seed: Color, content: @Composable () -> Unit) {
    val page = YomuTheme.stack
    YomuSurfaceTheme(remember(page, seed) { page.onCover(seed) }, content)
}

/** Runs [content] in [colors] instead of the app's: a cover's surface, or the reader's page. */
@Composable
fun YomuSurfaceTheme(colors: StackColors, content: @Composable () -> Unit) {
    val indication = LocalIndication.current
    MaterialExpressiveTheme(
        colorScheme = remember(colors) { colors.toColorScheme() },
        motionScheme = MaterialTheme.motionScheme,
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography,
    ) {
        CompositionLocalProvider(LocalStackColors provides colors, LocalIndication provides indication, content = content)
    }
}

/** The fold by a book's spine: a fine highlight and crease down the cover's binding edge. Clip first. */
fun Modifier.coverSpine(): Modifier = drawWithCache {
    val fold = Brush.horizontalGradient(
        0f to Color.White.copy(alpha = 0.16f),
        0.12f to Color.White.copy(alpha = 0.04f),
        0.42f to Color.Black.copy(alpha = 0.05f),
        0.56f to Color.Black.copy(alpha = 0.24f),
        0.66f to Color.White.copy(alpha = 0.20f),
        1f to Color.Transparent,
        endX = size.width * 0.075f,
    )
    onDrawWithContent {
        drawContent()
        drawRect(fold, size = size.copy(width = size.width * 0.075f))
    }
}
