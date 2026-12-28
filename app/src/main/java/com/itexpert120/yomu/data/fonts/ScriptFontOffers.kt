package com.itexpert120.yomu.data.fonts

import android.content.Context
import com.itexpert120.yomu.core.model.ScriptFont
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Which languages' fonts were already offered while reading: each is offered once on this device. */
@Singleton
class ScriptFontOffers @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("script_font_offers", Context.MODE_PRIVATE)

    fun answered(font: ScriptFont): Boolean = prefs.getBoolean(font.name, false)

    fun answer(font: ScriptFont) = prefs.edit().putBoolean(font.name, true).apply()
}
