/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.android.systemui.res.R
import org.theangelos.ui.settings.AngelStyles

/**
 * The passcode of iOS when it has letters: a title and a thin rounded box, over the keyboard. The
 * field is the one of the system, which only changes of clothes.
 */
class AngelPassphrase(private val host: ViewGroup) {
    private val context = host.context
    private val density = host.resources.displayMetrics.density
    private val entry = host.findViewById<TextView>(R.id.passwordEntry)
    private val messages = host.findViewById<View>(R.id.bouncer_message_view)
    private val stockGround: Drawable? = entry.background
    private val stockInk = entry.textColors
    private val stockSize = entry.textSize
    private val words =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
        }
    private val box =
        GradientDrawable().apply {
            cornerRadius = 13 * density
            setColor(0x1FFFFFFF)
            setStroke((1.2f * density).toInt().coerceAtLeast(1), 0xE6FFFFFF.toInt())
        }
    private var worn = false

    private fun isOn() = AngelPanel.isGrid(AngelStyles.current(context))

    fun dress() {
        val on = isOn()
        if (on == worn) return
        worn = on
        entry.background = if (on) box else stockGround
        if (on) {
            entry.setTextColor(Color.WHITE)
            entry.textSize = 19f
            entry.transformationMethod = PasswordTransformationMethod.getInstance()
            entry.setPadding((16 * density).toInt(), 0, (16 * density).toInt(), 0)
            entry.minimumHeight = (42 * density).toInt()
        } else {
            entry.setTextColor(stockInk)
            entry.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, stockSize)
        }
        // Its place is kept, since what it says still has to be read aloud.
        messages?.alpha = if (on) 0f else 1f
        host.setWillNotDraw(!on)
        host.invalidate()
    }

    fun draw(canvas: Canvas) {
        if (!worn) return
        val field = entry.parent as? View ?: return
        val middle = field.left + field.width / 2f
        words.textSize = 21 * density
        words.typeface = AngelLens.font(400)
        canvas.drawText(
            context.getString(org.theangelos.ui.R.string.angel_passcode_title),
            middle,
            field.top - 26 * density,
            words,
        )
    }
}
