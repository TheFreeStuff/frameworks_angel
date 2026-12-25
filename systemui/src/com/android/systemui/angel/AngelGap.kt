/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.systemui.angel

import android.graphics.RenderEffect
import android.graphics.Shader
import android.view.View
import android.widget.TextView
import com.android.systemui.res.R
import java.lang.ref.WeakReference

/** Takes the hour and the signs of the bar out of the way of the island, out of focus, as it widens. */
object AngelGap {
    private val clocks = mutableListOf<WeakReference<TextView>>()
    private val place = IntArray(2)

    /** The [clock] of the status bar. The others are not beside the island. */
    fun follow(clock: TextView) {
        if (clock.id != R.id.clock) return
        clocks.removeAll { it.get() == null || it.get() === clock }
        clocks += WeakReference(clock)
    }

    fun leave(clock: TextView) {
        clocks.removeAll { it.get() == null || it.get() === clock }
    }

    /** The island goes from [left] to [right], in pixels of the screen. */
    fun open(left: Float, right: Float) {
        for (it in clocks) {
            val clock = it.get() ?: continue
            // They may touch a little before anything leaves.
            val near = 4 * clock.resources.displayMetrics.density
            clock.getLocationOnScreen(place)
            fade(clock, (place[0] + clock.width - near - left) / (3.5f * near))
            val signs = clock.rootView.findViewById<View>(R.id.system_icons) ?: continue
            signs.getLocationOnScreen(place)
            fade(signs, (right - near - place[0]) / (3.5f * near))
        }
    }

    private fun fade(view: View, much: Float) {
        val away = if (view.width == 0) 0f else much.coerceIn(0f, 1f)
        if (view.transitionAlpha == 1 - away) return
        view.transitionAlpha = 1 - away
        val radius = 7 * away * view.resources.displayMetrics.density
        view.setRenderEffect(
            if (radius < 1) null else RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.DECAL)
        )
    }
}
