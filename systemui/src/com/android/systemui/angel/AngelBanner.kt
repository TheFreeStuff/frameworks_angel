/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.dynamicanimation.animation.FloatPropertyCompat
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.android.internal.graphics.drawable.BackgroundBlurDrawable
import com.android.systemui.statusbar.notification.collection.NotificationEntry
import com.android.systemui.statusbar.notification.headsup.HeadsUpManager
import com.android.systemui.statusbar.notification.headsup.OnHeadsUpChangedListener
import kotlin.math.abs
import org.theangelos.ui.settings.AngelStyles
import org.theangelos.ui.theme.milk

/**
 * A notification that arrives while the phone is in use. It comes out of the camera, goes back up
 * with a flick and opens when it is pulled down. The system still decides when and for how long.
 */
@SuppressLint("ViewConstructor")
internal class AngelBanner(private val cover: AngelCover, private val manager: HeadsUpManager, host: ViewGroup) :
    FrameLayout(host.context), OnHeadsUpChangedListener {
    private val density = resources.displayMetrics.density
    private val plate = Plate()
    private var key: String? = null
    private var notice by mutableStateOf<CoverNotice?>(null)
    internal var whole by mutableStateOf(false)
        private set

    /** 0 inside of the camera and 1 in its place. */
    private var out = 0f
    private var pulled = 0f

    private val coming = spring("out", { out }) { out = it }
    private val pulling = spring("pulled", { pulled }) { pulled = it }

    private fun spring(name: String, read: () -> Float, write: (Float) -> Unit) =
        SpringAnimation(
                this,
                object : FloatPropertyCompat<AngelBanner>(name) {
                    override fun getValue(banner: AngelBanner) = read()

                    override fun setValue(banner: AngelBanner, value: Float) {
                        write(value)
                        place()
                    }
                },
            )
            .setMinimumVisibleChange(0.002f)

    init {
        clipChildren = false
        visibility = GONE
        val side = (9 * density).toInt()
        addView(
            plate,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                leftMargin = side
                rightMargin = side
                topMargin = (46 * density).toInt()
            },
        )
        plate.addView(
            ComposeView(context).apply {
                setContent {
                    notice?.let { CoverBanner(cover, it, whole, ::dismiss) }
                }
            },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
        )
        manager.addListener(this)
    }

    val isUp
        get() = key != null || out > 0.01f

    override fun onHeadsUpPinned(entry: NotificationEntry) {
        if (!cover.isEnabled) return
        key = entry.key
        whole = false
        notice = cover.describe(entry)
        plate.blacken(notice?.isRinging == true)
        visibility = VISIBLE
        cover.arrangeBanner()
        coming.spring = SpringForce(1f).setStiffness(270f).setDampingRatio(0.8f)
        coming.start()
        pulling.cancel()
        pulled = 0f
    }

    override fun onHeadsUpStateChanged(entry: NotificationEntry, isHeadsUp: Boolean) {
        if (entry.key != key) return
        if (isHeadsUp) notice = cover.describe(entry) else hide()
    }

    override fun onHeadsUpUnPinned(entry: NotificationEntry) {
        if (entry.key == key) hide()
    }

    private fun hide() {
        key = null
        coming.spring = SpringForce(0f).setStiffness(330f).setDampingRatio(1f)
        coming.addEndListener(
            object : androidx.dynamicanimation.animation.DynamicAnimation.OnAnimationEndListener {
                override fun onAnimationEnd(
                    animation: androidx.dynamicanimation.animation.DynamicAnimation<*>?,
                    canceled: Boolean,
                    value: Float,
                    velocity: Float,
                ) {
                    coming.removeEndListener(this)
                    if (key == null) {
                        visibility = GONE
                        cover.arrangeBanner()
                    }
                }
            }
        )
        coming.start()
    }

    private fun dismiss() {
        val gone = key ?: return
        hide()
        manager.setHeadsUpDismissTimerPaused(gone, false)
        manager.removeNotification(gone, /* releaseImmediately= */ true, "AngelBanner")
    }

    private fun place() {
        val scale = 0.34f + 0.66f * out
        plate.pivotX = plate.width / 2f
        plate.pivotY = 0f
        plate.scaleX = scale
        plate.scaleY = scale
        plate.translationY = -34 * density * (1 - out) + pulled
        plate.alpha = (out * 2.2f).coerceIn(0f, 1f)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        // Around the plate, the screen belongs to whatever is behind.
        if (event.actionMasked == MotionEvent.ACTION_DOWN && !plate.holds(event)) return false
        return super.dispatchTouchEvent(event)
    }

    private inner class Plate : FrameLayout(context) {
        private var frost: Drawable? = null
        /** A call does not come under the camera but around it, as the island grown. */
        private var black = false
        private val radius
            get() = (if (black) CALL_RADIUS else RADIUS) * density
        private val box = RectF()
        private val rim =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = density
            }
        private var tracker: VelocityTracker? = null
        private var downX = 0f
        private var downY = 0f
        private var dragging = false

        init {
            setWillNotDraw(false)
            clipToOutline = true
            outlineProvider =
                object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) =
                        outline.setRoundRect(0, 0, view.width, view.height, radius)
                }
        }

        fun blacken(now: Boolean) {
            if (black == now) return
            black = now
            layoutParams =
                (layoutParams as LayoutParams).apply {
                    topMargin = ((if (now) 9 else 46) * density).toInt()
                }
            invalidateOutline()
            invalidate()
        }

        fun holds(event: MotionEvent) =
            event.x >= left && event.x < right && event.y < bottom + translationY && event.y >= top + translationY

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            frost =
                viewRootImpl?.createBackgroundBlurDrawable()?.apply {
                    setBlurRadius((30 * density).toInt())
                    setCornerRadius(RADIUS * density)
                    setColor(milk(Color(0x73484850), AngelStyles.current(context)).toArgb())
                }
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            rim.shader =
                LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(0x80FFFFFF.toInt(), 0x1FFFFFFF, 0x1FFFFFFF, 0x66FFFFFF),
                    floatArrayOf(0f, 0.32f, 0.68f, 1f), Shader.TileMode.CLAMP,
                )
        }

        override fun onDraw(canvas: Canvas) {
            if (black) {
                canvas.drawColor(android.graphics.Color.BLACK)
                return
            }
            (frost as? BackgroundBlurDrawable)?.let {
                it.setBounds(0, 0, width, height)
                it.draw(canvas)
            }
            val half = density / 2
            box.set(half, half, width - half, height - half)
            canvas.drawRoundRect(box, radius - half, radius - half, rim)
        }

        override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> begin(event)
                MotionEvent.ACTION_MOVE ->
                    if (abs(event.rawY - downY) > 8 * density) {
                        dragging = true
                        return true
                    }
            }
            return false
        }

        private fun begin(event: MotionEvent) {
            downX = event.rawX
            downY = event.rawY
            dragging = false
            tracker?.recycle()
            tracker = VelocityTracker.obtain()
            key?.let { manager.setHeadsUpDismissTimerPaused(it, true) }
            parent.requestDisallowInterceptTouchEvent(true)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            val raw = MotionEvent.obtain(event).apply { setLocation(event.rawX, event.rawY) }
            tracker?.addMovement(raw)
            raw.recycle()
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    val by = event.rawY - downY
                    if (abs(by) > 8 * density) dragging = true
                    if (dragging) {
                        pulling.cancel()
                        pulled = if (by < 0) by else by * 0.32f
                        if (by > 46 * density && !whole) {
                            whole = true
                            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        }
                        place()
                    }
                }
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> {
                    tracker?.computeCurrentVelocity(1000)
                    val speed = tracker?.yVelocity ?: 0f
                    tracker?.recycle()
                    tracker = null
                    if (dragging && (pulled < -18 * density || speed < -500 * density)) {
                        dismiss()
                    } else if (!dragging && event.actionMasked == MotionEvent.ACTION_UP) {
                        notice?.let(cover::open)
                        dismiss()
                    } else if (!whole) {
                        // Opened, it waits for the user as long as it takes.
                        key?.let { manager.setHeadsUpDismissTimerPaused(it, false) }
                    }
                    pulling.spring = SpringForce(0f).setStiffness(330f).setDampingRatio(0.82f)
                    pulling.start()
                    dragging = false
                }
            }
            return true
        }
    }

    private companion object {
        const val RADIUS = 26f
        const val CALL_RADIUS = 42f
    }
}
