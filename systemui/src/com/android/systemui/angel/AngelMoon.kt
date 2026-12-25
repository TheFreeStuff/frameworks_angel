/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.systemui.angel

import android.database.ContentObserver
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.TextView
import org.theangelos.ui.settings.AngelStyles

/** The moon beside the hour while nobody may disturb, in the grid theme. */
class AngelMoon private constructor(private val clock: TextView) : View.OnAttachStateChangeListener {
    private val changes =
        object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(self: Boolean) = look()
        }
    private val styled = Runnable(::look)
    private var shown = false

    private fun look() {
        val context = clock.context
        val now =
            Settings.Global.getInt(context.contentResolver, Settings.Global.ZEN_MODE, 0) != 0 &&
                AngelPanel.isGrid(AngelStyles.current(context))
        if (now == shown) return
        shown = now
        val density = context.resources.displayMetrics.density
        clock.compoundDrawablePadding = (4 * density).toInt()
        clock.setCompoundDrawablesRelative(
            null,
            null,
            if (now) Moon().apply { setBounds(0, 0, (13 * density).toInt(), (13 * density).toInt()) } else null,
            null,
        )
    }

    override fun onViewAttachedToWindow(view: View) {
        val context = clock.context
        context.contentResolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ZEN_MODE),
            false,
            changes,
        )
        AngelStyles.addListener(context, styled)
        AngelGap.follow(clock)
        look()
    }

    override fun onViewDetachedFromWindow(view: View) {
        clock.context.contentResolver.unregisterContentObserver(changes)
        AngelStyles.removeListener(styled)
        AngelGap.leave(clock)
    }

    /** It always has the color of the hour. */
    private inner class Moon : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun draw(canvas: Canvas) {
            val r = bounds.width() / 2f
            val x = bounds.exactCenterX()
            val y = bounds.exactCenterY()
            val disc = Path().apply { addCircle(x, y, r * 0.96f, Path.Direction.CW) }
            val bite = Path().apply { addCircle(x + r * 0.5f, y - r * 0.42f, r * 0.8f, Path.Direction.CW) }
            disc.op(bite, Path.Op.DIFFERENCE)
            paint.color = clock.currentTextColor
            canvas.drawPath(disc, paint)
        }

        override fun setAlpha(alpha: Int) {}

        override fun setColorFilter(filter: ColorFilter?) {}

        @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    companion object {
        @JvmStatic
        fun follow(clock: TextView) = clock.addOnAttachStateChangeListener(AngelMoon(clock))
    }
}
