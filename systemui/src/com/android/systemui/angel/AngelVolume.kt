/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.annotation.SuppressLint
import android.app.ActivityThread
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.dynamicanimation.animation.FloatPropertyCompat
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.android.internal.graphics.drawable.BackgroundBlurDrawable
import com.android.systemui.plugins.VolumeDialogController
import com.android.systemui.volume.dialog.shared.model.VolumeDialogStateModel
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.theangelos.ui.settings.AngelStyles

/**
 * The volume of iOS: a capsule of glass that comes out of the left edge, next to the buttons, and
 * gets thin after a moment to be out of the way.
 */
object AngelVolume {
    private var bar: Bar? = null
    private var state = VolumeDialogStateModel()

    /** Follows the volume for as long as [scope] lives. */
    fun follow(scope: CoroutineScope, states: Flow<VolumeDialogStateModel>) {
        scope.launch(Dispatchers.Main) {
            states.collect {
                state = it
                bar?.refresh()
            }
        }
    }

    /** Shows it instead of the panel of the system. Returns whether it does. */
    fun show(controller: VolumeDialogController): Boolean {
        val context = ActivityThread.currentApplication() ?: return false
        if (!AngelPanel.isGrid(AngelStyles.current(context))) return false
        context.mainExecutor.execute {
            val now = bar ?: Bar(context, controller).also { bar = it }
            now.arrive()
        }
        return true
    }

    @SuppressLint("ViewConstructor")
    private class Bar(context: Context, private val controller: VolumeDialogController) : View(context) {
        private val windows = context.getSystemService(WindowManager::class.java)!!
        private val density = resources.displayMetrics.density
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val line =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
        private val shape = RectF()
        private val clip = Path()
        private val sign = Path()
        private var frost: Drawable? = null
        private var stream = AudioManager.STREAM_MUSIC
        private var held = false
        private var level = 0f

        /** 0 out of the screen, 1 in its place. */
        private var out = 0f
        /** 1 with its symbol and 0 thin. */
        private var wide = 1f
        private var stretch = 0f

        private inner class Part(name: String, val read: () -> Float, val write: (Float) -> Unit) {
            val spring =
                SpringAnimation(
                    this@Bar,
                    object : FloatPropertyCompat<Bar>(name) {
                        override fun getValue(bar: Bar) = read()

                        override fun setValue(bar: Bar, value: Float) {
                            write(value)
                            invalidate()
                        }
                    },
                )

            init {
                spring.setMinimumVisibleChange(0.002f)
            }

            fun go(to: Float, stiffness: Float, damping: Float) {
                spring.spring = SpringForce(to).setStiffness(stiffness).setDampingRatio(damping)
                spring.start()
            }
        }

        private val leaving = Part("out", { out }) { out = it }
        private val widening = Part("wide", { wide }) { wide = it }
        private val filling = Part("level", { level }) { level = it }
        private val stretching = Part("stretch", { stretch }) { stretch = it }
        private val narrow = Runnable { widening.go(0f, 260f, 0.9f) }
        private val gone = Runnable {
            if (isAttachedToWindow) windows.removeViewImmediate(this)
            bar = null
            controller.notifyVisible(false)
        }
        private val leave = Runnable {
            leaving.go(0f, 260f, 1f)
            postDelayed(gone, 420)
        }

        fun arrive() {
            if (!isAttachedToWindow && parent == null) {
                stream = active()
                level = fraction()
                val params =
                    WindowManager.LayoutParams(
                        (74 * density).toInt(),
                        (190 * density).toInt(),
                        WindowManager.LayoutParams.TYPE_VOLUME_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                        PixelFormat.TRANSLUCENT,
                    )
                params.gravity = Gravity.LEFT or Gravity.TOP
                params.y = (148 * density).toInt()
                params.title = "AngelVolume"
                params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                params.fitInsetsTypes = 0
                windows.addView(this, params)
                controller.notifyVisible(true)
                widening.go(1f, 260f, 0.9f)
            } else {
                // Pushing against an end stretches it.
                val now = fraction()
                if (now >= 1f || now <= 0f) {
                    stretch = if (now >= 1f) 1f else -1f
                    stretching.go(0f, 380f, 0.5f)
                }
            }
            removeCallbacks(gone)
            leaving.go(1f, 320f, 0.82f)
            refresh()
            stay()
        }

        private fun stay() {
            controller.userActivity()
            removeCallbacks(narrow)
            removeCallbacks(leave)
            if (held) return
            postDelayed(narrow, 900)
            postDelayed(leave, 2000)
        }

        private fun active(): Int =
            state.activeStream.takeIf { it != VolumeDialogStateModel.NO_ACTIVE_STREAM }
                ?: AudioManager.STREAM_MUSIC

        private fun fraction(): Float {
            val model = state.streamModels[stream] ?: return level
            if (model.muted) return 0f
            val span = (model.levelMax - model.levelMin).coerceAtLeast(1)
            return ((model.level - model.levelMin).toFloat() / span).coerceIn(0f, 1f)
        }

        fun refresh() {
            if (held) return
            stream = active()
            filling.go(fraction(), 520f, 0.9f)
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            frost =
                viewRootImpl?.createBackgroundBlurDrawable()?.apply {
                    setBlurRadius((26 * density).toInt())
                    setColor(0x59303036)
                }
        }

        override fun onDraw(canvas: Canvas) {
            val thin = 7 * density
            val broad = 47 * density
            val w = thin + (broad - thin) * wide.coerceIn(0f, 1.15f)
            val h = (148 + 8 * abs(stretch)) * density
            val at = 9 * density + 5 * density * wide
            val x = -broad - 6 * density + (at + broad + 6 * density) * out
            val top = 21 * density - if (stretch > 0) stretch * 8 * density else 0f
            shape.set(x, top, x + w, top + h)
            val radius = w / 2
            (frost as? BackgroundBlurDrawable)?.let {
                it.setCornerRadius(radius)
                it.setBounds(shape.left.roundToInt(), shape.top.roundToInt(), shape.right.roundToInt(), shape.bottom.roundToInt())
                it.draw(canvas)
            }
            clip.rewind()
            clip.addRoundRect(shape, radius, radius, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clip)
            fill.shader = null
            fill.color = 0x2EFFFFFF
            canvas.drawRect(shape, fill)
            fill.color = Color.WHITE
            canvas.drawRect(shape.left, shape.bottom - h * level.coerceIn(0f, 1f), shape.right, shape.bottom, fill)
            canvas.restore()
            line.strokeWidth = density
            line.shader =
                LinearGradient(
                    shape.left, shape.top, shape.right, shape.bottom,
                    intArrayOf(0x99FFFFFF.toInt(), 0x1FFFFFFF, 0x1FFFFFFF, 0x73FFFFFF),
                    floatArrayOf(0f, 0.35f, 0.65f, 1f), Shader.TileMode.CLAMP,
                )
            shape.inset(density / 2, density / 2)
            canvas.drawRoundRect(shape, radius, radius, line)
            line.shader = null
            val seen = ((wide - 0.55f) / 0.45f).coerceIn(0f, 1f)
            if (seen > 0f) symbol(canvas, shape.centerX(), shape.bottom - 23 * density, seen)
        }

        private fun symbol(canvas: Canvas, x: Float, y: Float, seen: Float) {
            val u = density * 0.95f
            val color = if (level > 0.16f) 0xFF7C7C82.toInt() else Color.WHITE
            fill.color = color
            fill.alpha = (255 * seen).toInt()
            line.color = color
            line.alpha = (255 * seen).toInt()
            line.strokeWidth = 2 * u
            sign.rewind()
            if (stream == AudioManager.STREAM_RING || stream == AudioManager.STREAM_NOTIFICATION) {
                // A bell.
                sign.moveTo(x - 9 * u, y + 5 * u)
                sign.quadTo(x - 6 * u, y + 2 * u, x - 6 * u, y - 3 * u)
                sign.cubicTo(x - 6 * u, y - 12 * u, x + 6 * u, y - 12 * u, x + 6 * u, y - 3 * u)
                sign.quadTo(x + 6 * u, y + 2 * u, x + 9 * u, y + 5 * u)
                sign.close()
                canvas.drawPath(sign, fill)
                canvas.drawCircle(x, y + 7.5f * u, 2.4f * u, fill)
                return
            }
            val waves = if (level <= 0.001f) 0 else if (level < 0.34f) 1 else if (level < 0.67f) 2 else 3
            val left = x - 10 * u
            sign.moveTo(left, y - 3 * u)
            sign.lineTo(left + 3.6f * u, y - 3 * u)
            sign.lineTo(left + 8.4f * u, y - 7.2f * u)
            sign.lineTo(left + 8.4f * u, y + 7.2f * u)
            sign.lineTo(left + 3.6f * u, y + 3 * u)
            sign.lineTo(left, y + 3 * u)
            sign.close()
            canvas.drawPath(sign, fill)
            line.strokeWidth = 1.4f * u
            canvas.drawPath(sign, line)
            line.strokeWidth = 2 * u
            for (i in 0 until waves) {
                val r = (4.2f + 3.6f * i) * u
                val cx = left + 8.6f * u
                canvas.drawArc(cx - r, y - r, cx + r, y + r, -42f, 84f, false, line)
            }
            if (waves == 0) canvas.drawLine(x - 10 * u, y - 9 * u, x + 9 * u, y + 9 * u, line)
        }

        private var downY = 0f
        private var downLevel = 0f

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    held = true
                    downY = event.y
                    downLevel = level
                    widening.go(1f, 380f, 0.8f)
                    controller.setActiveStream(stream, false)
                }
                MotionEvent.ACTION_MOVE -> {
                    val wanted = downLevel + (downY - event.y) / (148 * density)
                    filling.spring.cancel()
                    level = wanted.coerceIn(0f, 1f)
                    stretch = ((wanted - level) * 1.4f).coerceIn(-1f, 1f)
                    state.streamModels[stream]?.let {
                        val to = it.levelMin + (level * (it.levelMax - it.levelMin)).roundToInt()
                        if (to != it.level) {
                            controller.setStreamVolume(stream, to, true)
                            if (to == it.levelMin || to == it.levelMax) {
                                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                        }
                    }
                    invalidate()
                }
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> {
                    held = false
                    stretching.go(0f, 380f, 0.5f)
                }
            }
            stay()
            return true
        }
    }
}
