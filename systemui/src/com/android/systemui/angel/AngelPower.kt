/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.UserHandle
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.android.systemui.plugins.GlobalActions.GlobalActionsManager
import com.android.systemui.res.R
import kotlin.math.hypot
import org.theangelos.ui.settings.AngelStyles

/**
 * "Slide to power off", instead of the menu of the power button. The drop of glass bends the words
 * it goes over. Holding it still for a while changes it for a restart, which has no other place.
 */
object AngelPower {
    private var sheet: Sheet? = null

    /** Returns whether it takes the place of the menu. */
    @JvmStatic
    fun toggle(context: Context, manager: GlobalActionsManager, orHide: Boolean): Boolean =
        toggle(context, manager, orHide, true)

    /** The one of the control centre, that only turns the phone off. */
    @JvmStatic
    fun toggleFromPanel(context: Context, manager: GlobalActionsManager): Boolean =
        toggle(context, manager, true, false)

    private fun toggle(
        context: Context,
        manager: GlobalActionsManager,
        orHide: Boolean,
        help: Boolean,
    ): Boolean {
        if (!AngelPanel.isGrid(AngelStyles.current(context))) return false
        sheet?.let {
            if (orHide) it.leave()
            return true
        }
        sheet = Sheet(context, manager, help).also { it.arrive() }
        return true
    }

    @JvmStatic
    fun dismiss() {
        sheet?.leave()
    }

    @SuppressLint("ViewConstructor")
    private class Sheet(
        context: Context,
        private val manager: GlobalActionsManager,
        private val help: Boolean,
    ) : View(context) {
        private val windows = context.getSystemService(WindowManager::class.java)!!
        private val density = resources.displayMetrics.density
        private val paper = AngelPanel.cover?.wallpaper
        private val lens = AngelLens(density)
        private val text =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 22 * density
                typeface = AngelLens.font(400)
                textAlign = Paint.Align.CENTER
            }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val line =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                color = Color.WHITE
            }
        private val small =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 13 * density
                typeface = AngelLens.font(400)
                color = 0x99FFFFFF.toInt()
            }
        private val phone =
            context.getDrawable(org.theangelos.ui.R.drawable.angel_glyph_call)!!.mutate().apply {
                setTint(0x99FFFFFF.toInt())
            }

        /** One of those that slide. */
        private inner class Bar(val what: Int, val color: Int) {
            val track = RectF()
            val words = RenderNode("AngelPower")
            val glass = RuntimeShader(DROP)
            var slid = 0f
            var back: ValueAnimator? = null

            fun drop() = track.left + track.height() / 2 + slid * (track.width() - track.height())
        }

        private val bars =
            if (help) listOf(Bar(OFF, Color.WHITE), Bar(MEDICAL, Color.WHITE), Bar(SOS, RED))
            else listOf(Bar(OFF, Color.WHITE))
        private val close = RectF()
        private val symbol = RectF()
        private var shown = 0f
        private var held: Bar? = null
        private var pressed = false
        private var grabX = 0f
        private var restart = false
        private var leaving = false
        private var fade: ValueAnimator? = null
        private val shine =
            ValueAnimator.ofFloat(-0.35f, 1.35f).apply {
                duration = 2600
                repeatCount = ValueAnimator.INFINITE
                interpolator = null
                addUpdateListener { invalidate() }
            }
        private val swap = Runnable {
            restart = !restart
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            invalidate()
        }

        init {
            isFocusableInTouchMode = true
            contentDescription = bars.joinToString { label(it) }
        }

        fun arrive() {
            val params =
                WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_VOLUME_OVERLAY,
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                    PixelFormat.TRANSLUCENT,
                )
            params.title = "AngelPower"
            params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            params.fitInsetsTypes = 0
            windows.addView(this, params)
            requestFocus()
            manager.onGlobalActionsShown()
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            shine.start()
            go(1f)
        }

        fun leave(after: () -> Unit = {}) {
            if (leaving) return
            leaving = true
            sheet = null
            go(0f) {
                shine.cancel()
                windows.removeView(this)
                manager.onGlobalActionsHidden()
                after()
            }
        }

        private fun go(to: Float, end: () -> Unit = {}) {
            fade?.cancel()
            fade =
                ValueAnimator.ofFloat(shown, to).apply {
                    duration = 300
                    addUpdateListener {
                        shown = it.animatedValue as Float
                        invalidate()
                    }
                    addListener(
                        object : android.animation.AnimatorListenerAdapter() {
                            override fun onAnimationEnd(animation: android.animation.Animator) = end()
                        }
                    )
                    start()
                }
        }

        private fun label(bar: Bar) =
            context.getString(
                when (bar.what) {
                    MEDICAL -> org.theangelos.ui.R.string.angel_power_medical
                    SOS -> org.theangelos.ui.R.string.angel_power_sos
                    else ->
                        if (restart) org.theangelos.ui.R.string.angel_power_restart
                        else org.theangelos.ui.R.string.angel_power_off
                }
            )

        private val side
            get() = 46 * density

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val wide = (width - 94 * density).coerceAtMost(346 * density)
            val left = (width - wide) / 2
            val tall = 84 * density
            val top = 128 * density * (height / density / 844f).coerceIn(0.6f, 1.2f)
            bars[0].track.set(left, top, left + wide, top + tall)
            // The two that ask for help are one 124 under the other, around the middle.
            for (i in 1 until bars.size) {
                val y = height * 0.513f + (i - 1.5f) * 124 * density
                bars[i].track.set(left, y - tall / 2, left + wide, y + tall / 2)
            }
            val y = height * 0.82f
            close.set(width / 2f - 36.5f * density, y - 36.5f * density, width / 2f + 36.5f * density, y + 36.5f * density)
        }

        override fun onDraw(canvas: Canvas) {
            // The wallpaper out of focus, almost in the dark.
            var matrix: Matrix? = null
            if (paper != null) {
                matrix = paper.matrix(paper.soft, width, height)
                fill.alpha = (255 * shown).toInt()
                canvas.drawBitmap(paper.soft, matrix, fill.apply { isFilterBitmap = true })
            }
            val gone = bars.maxOf { it.slid }.coerceIn(0f, 1f)
            canvas.drawColor(Color.argb(((0.84f + 0.14f * gone) * 255 * shown).toInt(), 0, 0, 0))

            canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), (255 * shown).toInt())
            for (bar in bars) {
                // While one slides the others go away.
                val rest = bars.maxOf { if (it === bar) 0f else it.slid }.coerceIn(0f, 1f)
                if (rest < 1f) paint(canvas, bar, 1 - rest, matrix)
            }

            val size = if (pressed) 1.12f else 1f
            canvas.save()
            canvas.scale(size, size, close.centerX(), close.centerY())
            fill.shader = null
            fill.color = if (pressed) 0x66FFFFFF else 0x24FFFFFF
            fill.alpha = (fill.alpha * (1 - gone)).toInt()
            canvas.drawOval(close, fill)
            line.alpha = ((1 - gone) * 90).toInt()
            line.strokeWidth = density
            canvas.drawOval(close, line)
            line.alpha = ((1 - gone) * 255).toInt()
            line.strokeWidth = 3 * density
            val arm = 8 * density
            canvas.drawLine(close.centerX() - arm, close.centerY() - arm, close.centerX() + arm, close.centerY() + arm, line)
            canvas.drawLine(close.centerX() - arm, close.centerY() + arm, close.centerX() + arm, close.centerY() - arm, line)
            canvas.restore()
            canvas.restore()
        }

        private fun paint(canvas: Canvas, bar: Bar, alpha: Float, matrix: Matrix?) {
            val track = bar.track
            val gone = bar.slid.coerceIn(0f, 1f)
            val margin = 10 * density
            val left = track.left - margin
            val top = track.top - margin
            val words = bar.words
            words.setPosition(0, 0, (track.width() + 2 * margin).toInt(), (track.height() + 2 * margin).toInt())
            words.alpha = alpha
            val x = bar.drop()
            bar.glass.setFloatUniform("middle", x - left, track.centerY() - top)
            bar.glass.setFloatUniform("radius", side)
            bar.glass.setFloatUniform("unit", density)
            bar.glass.setFloatUniform("bright", 0.13f + 0.03f * (1 - gone))
            words.setRenderEffect(RenderEffect.createRuntimeShaderEffect(bar.glass, "content"))
            val into = words.beginRecording()
            into.translate(-left, -top)
            write(into, bar, gone, matrix)
            words.endRecording()
            canvas.save()
            canvas.translate(left, top)
            canvas.drawRenderNode(words)
            canvas.restore()
            when (bar.what) {
                OFF -> power(canvas, x, track.centerY(), alpha)
                MEDICAL -> star(canvas, x, track.centerY(), alpha)
                SOS -> sos(canvas, x, track, alpha * (1 - gone), alpha)
            }
        }

        private fun write(canvas: Canvas, bar: Bar, gone: Float, matrix: Matrix?) {
            val track = bar.track
            fill.shader = null
            if (paper != null) {
                lens.draw(canvas, track, track.height() / 2, paper.soft, matrix, Color.argb(196, 18, 18, 22))
                fill.color = Color.argb((255 * gone * 0.92f).toInt(), 0, 0, 0)
            } else {
                fill.color = Color.argb((40 * (1 - gone)).toInt(), 255, 255, 255)
            }
            canvas.drawRoundRect(track, track.height() / 2, track.height() / 2, fill)
            if (bar.what == SOS) {
                fill.color = Color.argb((28 * (1 - gone)).toInt(), 255, 40, 50)
                canvas.drawRoundRect(track, track.height() / 2, track.height() / 2, fill)
            }
            val label = label(bar)
            val x = (track.left + track.height() + 4 * density + track.right - 20 * density) / 2
            // A long word in another language must also fit.
            text.textSize = 22 * density
            val room = track.width() - track.height() - 24 * density
            val long = text.measureText(label)
            if (long > room) text.textSize *= room / long
            val at = track.left + (shine.animatedValue as? Float ?: 0f) * track.width()
            val reach = 62 * density
            text.shader =
                LinearGradient(
                    at - reach, 0f, at + reach, 0f,
                    intArrayOf(dim(bar.color), bar.color, dim(bar.color)),
                    null, Shader.TileMode.CLAMP,
                )
            canvas.drawText(label, x, track.centerY() - (text.ascent() + text.descent()) / 2, text)
        }

        private fun dim(color: Int) = (color and 0xFFFFFF) or (0x99 shl 24)

        private fun star(canvas: Canvas, x: Float, y: Float, alpha: Float) {
            line.alpha = (255 * alpha).toInt()
            line.strokeWidth = 7.4f * density
            line.strokeCap = Paint.Cap.BUTT
            val arm = 16 * density
            canvas.save()
            repeat(3) {
                canvas.drawLine(x, y - arm, x, y + arm, line)
                canvas.rotate(60f, x, y)
            }
            canvas.restore()
            line.strokeCap = Paint.Cap.ROUND
        }

        private fun sos(canvas: Canvas, x: Float, track: RectF, below: Float, alpha: Float) {
            text.shader = null
            text.color = RED
            text.alpha = (255 * alpha).toInt()
            text.textSize = 22 * density
            text.typeface = AngelLens.font(700)
            canvas.drawText("SOS", x, track.centerY() - (text.ascent() + text.descent()) / 2, text)
            text.typeface = AngelLens.font(400)
            text.color = Color.WHITE
            text.alpha = 255
            line.color = RED
            line.alpha = (230 * alpha).toInt()
            line.strokeWidth = 1.6f * density
            symbol.set(x - side * 0.83f, track.centerY() - side * 0.83f, x + side * 0.83f, track.centerY() + side * 0.83f)
            canvas.drawArc(symbol, 35f, 110f, false, line)
            canvas.drawArc(symbol, 215f, 110f, false, line)
            line.color = Color.WHITE
            // What it is for.
            val note = context.getString(org.theangelos.ui.R.string.angel_power_sos_note)
            val mark = 12 * density
            val wide = small.measureText(note) + mark + 5 * density
            val left = (width - wide) / 2
            val base = track.centerY() + 71 * density
            small.alpha = (0x99 * below).toInt()
            canvas.drawText(note, left + mark + 5 * density, base, small)
            val top = (base + (small.ascent() + small.descent()) / 2 - mark / 2).toInt()
            phone.setBounds(left.toInt(), top, (left + mark).toInt(), (top + mark).toInt())
            phone.alpha = (255 * below).toInt()
            phone.draw(canvas)
        }

        private fun power(canvas: Canvas, x: Float, y: Float, alpha: Float) {
            line.alpha = (255 * alpha).toInt()
            line.strokeWidth = 3.8f * density
            val radius = 15 * density
            symbol.set(x - radius, y - radius, x + radius, y + radius)
            if (restart) {
                canvas.drawArc(symbol, -30f, 300f, false, line)
                val tip = radius * 0.86f
                canvas.drawLine(x + tip, y - radius * 0.5f, x + tip, y - radius * 1.05f, line)
                canvas.drawLine(x + tip, y - radius * 0.5f, x + tip - radius * 0.55f, y - radius * 0.5f, line)
            } else {
                canvas.drawArc(symbol, -58f, 296f, false, line)
                canvas.drawLine(x, y - radius * 1.12f, x, y - radius * 0.18f, line)
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (leaving) return true
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    pressed = close.contains(event.x, event.y)
                    val bar =
                        bars.firstOrNull {
                            hypot(event.x - it.drop(), event.y - it.track.centerY()) < side * 1.2f
                        }
                    held = bar
                    if (bar != null) {
                        grabX = event.x - bar.slid * (bar.track.width() - bar.track.height())
                        bar.back?.cancel()
                        if (bar.what == OFF) postDelayed(swap, 1200)
                    } else if (!pressed && bars.none { it.track.contains(event.x, event.y) }) leave()
                }
                MotionEvent.ACTION_MOVE -> {
                    held?.let {
                        it.slid =
                            ((event.x - grabX) / (it.track.width() - it.track.height())).coerceIn(0f, 1f)
                        if (it.slid > 0.03f) removeCallbacks(swap)
                    }
                    pressed = pressed && close.contains(event.x, event.y)
                }
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> {
                    removeCallbacks(swap)
                    if (pressed && event.actionMasked == MotionEvent.ACTION_UP) {
                        performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        leave()
                    }
                    held?.let { bar ->
                        if (bar.slid > 0.97f && event.actionMasked == MotionEvent.ACTION_UP) {
                            performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            finish(bar)
                        } else {
                            bar.back =
                                ValueAnimator.ofFloat(bar.slid, 0f).apply {
                                    duration = 340
                                    addUpdateListener { bar.slid = it.animatedValue as Float }
                                    start()
                                }
                        }
                    }
                    held = null
                    pressed = false
                }
            }
            invalidate()
            return true
        }

        private fun finish(bar: Bar) {
            when (bar.what) {
                MEDICAL -> leave { open(Intent(TelephonyManager.ACTION_EMERGENCY_ASSISTANCE)) }
                // It does not call by itself: the number is still to be pressed.
                SOS ->
                    leave {
                        context
                            .getSystemService(TelecomManager::class.java)
                            ?.createLaunchEmergencyDialerIntent(null)
                            ?.let(::open)
                    }
                else -> {
                    leaving = true
                    if (restart) manager.reboot(false, null) else manager.shutdown()
                }
            }
        }

        private fun open(what: Intent) {
            try {
                context.startActivityAsUser(
                    what.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    UserHandle.CURRENT,
                )
            } catch (e: ActivityNotFoundException) {
                Log.w("AngelPower", "Nobody shows it", e)
            }
        }

        override fun onKeyDown(code: Int, event: KeyEvent): Boolean {
            if (code != KeyEvent.KEYCODE_BACK) return super.onKeyDown(code, event)
            leave()
            return true
        }

        override fun onWindowFocusChanged(focused: Boolean) {
            super.onWindowFocusChanged(focused)
            // The button that opened it turns the screen off when it is pressed again.
            if (!focused && shown == 1f) leave()
        }
    }

    private const val OFF = 0
    private const val MEDICAL = 1
    private const val SOS = 2
    private const val RED = 0xFFFF3B44.toInt()

    /** A round lens over whatever has been drawn, that lets the middle through as it is. */
    private const val DROP =
        """
        uniform shader content;
        uniform float2 middle;
        uniform float radius;
        uniform float unit;
        uniform float bright;

        half4 main(float2 xy) {
            float2 p = xy - middle;
            float away = length(p);
            float d = away - radius;
            half4 under = content.eval(xy);
            float cover = clamp(0.5 - d, 0.0, 1.0);
            if (cover <= 0.0) return under;
            float2 n = p / max(away, 0.001);
            float h = clamp(away / radius, 0.0, 1.0);
            float fold = smoothstep(0.55, 1.0, h);
            half4 seen = content.eval(xy - n * fold * fold * radius * 0.9);
            seen.rgb *= half(mix(0.55, 1.0, h));
            float line = smoothstep(-1.6 * unit, -0.4 * unit, d);
            float light = bright + line * (0.10 + 0.42 * abs(dot(n, float2(-0.5, -0.86))));
            half3 color = min(seen.rgb + half3(half(light)), half3(1.0));
            half alpha = max(seen.a, half(clamp(light * 2.0, 0.0, 1.0)));
            return mix(under, half4(color * alpha, alpha), half(cover));
        }
        """
}
