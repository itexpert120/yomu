package com.itexpert120.yomu.core.designsystem

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.util.LruCache
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * The [shadow] of an opaque rounded surface that changes size while it is on screen (a sheet between
 * its pages). `dropShadow` blurs the whole surface again for every size, which a large soft shadow
 * makes slower than a frame; this blurs one small square with the surface's [corner]s, once, and
 * stretches the straight parts. Nothing is drawn under the middle: the surface covers it.
 */
fun Modifier.yomuStretchShadow(corner: Dp, shadow: Shadow): Modifier = drawWithCache {
    val spread = shadow.spread.toPx()
    val blur = shadow.radius.toPx()
    val tile = shadowTile((corner.toPx() + spread).coerceAtLeast(0f), blur)
    // The shadow's own box, blur included.
    val out = (spread + blur).roundToInt()
    val left = shadow.offset.x.toPx().roundToInt() - out
    val top = shadow.offset.y.toPx().roundToInt() - out
    val width = size.width.roundToInt() + out * 2
    val height = size.height.roundToInt() + out * 2
    val edge = minOf(tile.edge, width / 2, height / 2)
    val tint = ColorFilter.tint(shadow.color)
    val source = tile.image.width / 2
    // Start, stretched middle, end: where each is in the picture and on screen.
    val across = listOf(Slice(0, source, 0, edge), Slice(source, 1, edge, width - edge * 2), Slice(source + 1, source, width - edge, edge))
    val down = listOf(Slice(0, source, 0, edge), Slice(source, 1, edge, height - edge * 2), Slice(source + 1, source, height - edge, edge))
    onDrawBehind {
        down.forEachIndexed { row, y ->
            across.forEachIndexed { column, x ->
                if ((row != 1 || column != 1) && x.size > 0 && y.size > 0) {
                    drawImage(
                        image = tile.image,
                        srcOffset = IntOffset(x.from, y.from),
                        srcSize = IntSize(x.span, y.span),
                        dstOffset = IntOffset(left + x.at, top + y.at),
                        dstSize = IntSize(x.size, y.size),
                        alpha = shadow.alpha,
                        colorFilter = tint,
                    )
                }
            }
        }
    }
}

private class Slice(val from: Int, val span: Int, val at: Int, val size: Int)

/** A blurred rounded square; [edge] is how much of the screen each of its corners covers. */
private class ShadowTile(val image: ImageBitmap, val edge: Int)

private val tiles = LruCache<Pair<Int, Int>, ShadowTile>(4)

private fun shadowTile(corner: Float, blur: Float): ShadowTile {
    val key = corner.roundToInt() to blur.roundToInt()
    tiles.get(key)?.let { return it }
    // The blur reaches its radius inwards too, so the straight parts only start past it.
    val edge = ceil(blur * 2 + corner).toInt().coerceAtLeast(1)
    // Too soft for the smaller size to show.
    val half = (edge / TileScale).coerceAtLeast(1)
    val scale = half / edge.toFloat()
    val side = half * 2 + 1
    val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val inset = blur * scale
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { if (inset > 0f) maskFilter = BlurMaskFilter(inset, BlurMaskFilter.Blur.NORMAL) }
    Canvas(bitmap).drawRoundRect(inset, inset, side - inset, side - inset, corner * scale, corner * scale, paint)
    return ShadowTile(bitmap.asImageBitmap(), edge).also { tiles.put(key, it) }
}

private const val TileScale = 4
