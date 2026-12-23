/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.app.ActivityThread
import android.app.WallpaperColors
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelStyles
import org.theangelos.ui.settings.MediaPigment
import org.theangelos.ui.settings.rememberAngelStyle
import org.theangelos.ui.theme.accentColor

/** What the parts of SystemUI that are not Compose need from the user's style. */
object AngelLook {
    /** Applies the user's blur strength to a radius in pixels. */
    @JvmStatic
    fun blurRadius(radius: Int): Int {
        // There is no application in unit tests.
        val application = ActivityThread.currentApplication() ?: return radius
        return radius * AngelStyles.current(application)[AngelOptions.Blur] / 100
    }

    /** The font for clocks, or [fallback] if the user keeps the one of the system. */
    @JvmStatic
    fun clockTypeface(context: Context, fallback: Typeface?): Typeface? {
        val family = AngelStyles.current(context)[AngelOptions.DisplayFont].family ?: return fallback
        // Create the regular style first: asking for a weight of a missing family would
        // silently give the default font.
        return Typeface.create(Typeface.create(family, Typeface.NORMAL), CLOCK_WEIGHT, false)
    }

    private var battery: MutableFloatState? = null

    /** Scale of the battery in the status bar. Compositions that read it follow its changes. */
    fun batteryScale(context: Context): Float {
        val state =
            battery
                ?: mutableFloatStateOf(1f).also { state ->
                    battery = state
                    val application = context.applicationContext ?: context
                    val update = Runnable {
                        val style = AngelStyles.current(application)
                        state.floatValue = style[AngelOptions.BarBatterySize] / 100f
                    }
                    AngelStyles.addListener(application, update)
                    update.run()
                }
        return state.floatValue
    }

    /** What to mix the colors of the music player from. */
    @JvmStatic
    fun mediaColors(context: Context, cover: WallpaperColors?): WallpaperColors {
        val style = AngelStyles.current(context)
        if (cover != null && style[AngelOptions.MediaColors] == MediaPigment.COVER) return cover
        val accent = style.accentColor(context, dark = true).toArgb()
        return WallpaperColors(Color.valueOf(accent), null, null)
    }

    private const val CLOCK_WEIGHT = 700
}

/** The outline of the music player. */
@Composable
fun angelMediaShape(): Shape {
    val style by rememberAngelStyle()
    val corners = style[AngelOptions.MediaCorners]
    return remember(corners) { RoundedCornerShape(corners.dp) }
}
