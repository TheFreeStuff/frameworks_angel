/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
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
    fun toggle(context: Context, manager: GlobalActionsManager, orHide: Boolean): Boolean {
        if (!AngelPanel.isGrid(AngelStyles.current(context))) return false
        sheet?.let {
            if (orHide) it.leave()
            return true
        }
        sheet = Sheet(context, manager).also { it.arrive() }
        return true
    }

    @JvmStatic
    fun dismiss() {
        sheet?.leave()
    }

    @SuppressLint("ViewConstructor")
    private class Sheet(context: Context, private val manager: GlobalActionsManager) : View(context) {
        private val windows = context.getSystemService(WindowManager::class.java)!!
        private val density = resources.displayMetrics.density
        private val paper = AngelPanel.cover?.wallpaper
        private val lens = AngelLens(density)
        private val words = RenderNode("AngelPower")
        private val glass = RuntimeShader(DROP)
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
        private val track = RectF()
        private val close = RectF()
        private val symbol = RectF()
        private var shown = 0f
        private var slid = 0f
        private var grabbed = false
        private var pressed = false
        private var grabX = 0f
        private var restart = false
        private var leaving = false
        private var fade: ValueAnimator? = null
        private var back: ValueAnimator? = null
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
            contentDescription = label()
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

        private fun label() =
            context.getString(if (restart) org.theangelos.ui.R.string.angel_power_restart else org.theangelos.ui.R.string.angel_power_off)

        private val side
            get() = 46 * density

        private fun drop() = track.left + track.height() / 2 + slid * (track.width() - track.height())

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val wide = (width - 94 * density).coerceAtMost(330 * density)
            val top = 128 * density * (height / density / 844f).coerceIn(0.6f, 1.2f)
            track.set((width - wide) / 2, top, (width + wide) / 2, top + 84 * density)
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
            val gone = slid.coerceIn(0f, 1f)
            canvas.drawColor(Color.argb(((0.84f + 0.14f * gone) * 255 * shown).toInt(), 0, 0, 0))

            canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), (255 * shown).toInt())
            val margin = 10 * density
            val left = track.left - margin
            val top = track.top - margin
            words.setPosition(0, 0, (track.width() + 2 * margin).toInt(), (track.height() + 2 * margin).toInt())
            val x = drop()
            glass.setFloatUniform("middle", x - left, track.centerY() - top)
            glass.setFloatUniform("radius", side)
            glass.setFloatUniform("unit", density)
            glass.setFloatUniform("bright", 0.13f + 0.03f * (1 - gone))
            words.setRenderEffect(RenderEffect.createRuntimeShaderEffect(glass, "content"))
            val into = words.beginRecording()
            into.translate(-left, -top)
            write(into, gone, matrix)
            words.endRecording()
            canvas.save()
            canvas.translate(left, top)
            canvas.drawRenderNode(words)
            canvas.restore()
            power(canvas, x, track.centerY())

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

        private fun write(canvas: Canvas, gone: Float, matrix: Matrix?) {
            fill.shader = null
            if (paper != null) {
                lens.draw(canvas, track, track.height() / 2, paper.soft, matrix, Color.argb(196, 18, 18, 22))
                fill.color = Color.argb((255 * gone * 0.92f).toInt(), 0, 0, 0)
            } else {
                fill.color = Color.argb((40 * (1 - gone)).toInt(), 255, 255, 255)
            }
            canvas.drawRoundRect(track, track.height() / 2, track.height() / 2, fill)
            val label = label()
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
                    intArrayOf(0x99FFFFFF.toInt(), Color.WHITE, 0x99FFFFFF.toInt()),
                    null, Shader.TileMode.CLAMP,
                )
            canvas.drawText(label, x, track.centerY() - (text.ascent() + text.descent()) / 2, text)
        }

        private fun power(canvas: Canvas, x: Float, y: Float) {
            line.alpha = 255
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
                    grabbed = hypot(event.x - drop(), event.y - track.centerY()) < side * 1.2f
                    grabX = event.x - slid * (track.width() - track.height())
                    if (grabbed) {
                        back?.cancel()
                        postDelayed(swap, 1200)
                    } else if (!pressed) leave()
                }
                MotionEvent.ACTION_MOVE -> {
                    if (grabbed) {
                        slid = ((event.x - grabX) / (track.width() - track.height())).coerceIn(0f, 1f)
                        if (slid > 0.03f) removeCallbacks(swap)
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
                    if (grabbed) {
                        if (slid > 0.97f && event.actionMasked == MotionEvent.ACTION_UP) {
                            performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            leaving = true
                            if (restart) manager.reboot(false, null) else manager.shutdown()
                        } else {
                            back =
                                ValueAnimator.ofFloat(slid, 0f).apply {
                                    duration = 340
                                    addUpdateListener { slid = it.animatedValue as Float }
                                    start()
                                }
                        }
                    }
                    grabbed = false
                    pressed = false
                }
            }
            invalidate()
            return true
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
