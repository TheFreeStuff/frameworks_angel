/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.app.ActivityThread
import android.content.Context
import android.graphics.Typeface
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelStyles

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

    private const val CLOCK_WEIGHT = 700
}
