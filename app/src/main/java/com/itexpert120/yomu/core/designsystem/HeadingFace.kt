package com.itexpert120.yomu.core.designsystem

import android.content.res.AssetManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.itexpert120.yomu.core.model.HeadingFont

/** A face for headings, and how much larger it is set so every choice looks the same size. */
@Immutable
data class HeadingFace(val family: FontFamily, val scale: Float = 1f) {
    companion object {
        /** What titles are set in until the app has set the chosen face: a resource, so it needs no context. */
        val Literata = HeadingFace(LiterataDisplay)
    }
}

/** The face for [font], from the reading fonts already in the app. */
@Composable
fun rememberHeadingFace(font: HeadingFont): HeadingFace {
    val assets = LocalContext.current.assets
    return remember(font) {
        when (font) {
            HeadingFont.Literata -> HeadingFace.Literata
            HeadingFont.Lora -> HeadingFace(variable("Lora", assets))
            HeadingFont.Garamond -> HeadingFace(variable("Garamond", assets), scale = 1.14f)
            HeadingFont.Bitter -> HeadingFace(variable("Bitter", assets), scale = 0.96f)
            HeadingFont.Cardo -> HeadingFace(FontFamily(Font("fonts/Cardo-Bold.ttf", assets, FontWeight.Bold)))
        }
    }
}

@OptIn(ExperimentalTextApi::class)
private fun variable(name: String, assets: AssetManager) = FontFamily(
    listOf(500, 600, 700).map {
        Font("fonts/$name-Regular.ttf", assets, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    },
)
