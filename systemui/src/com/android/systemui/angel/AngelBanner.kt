/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.animation.TimeAnimator
import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RenderEffect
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
 * A notification that arrives while the phone is in use. It comes out of the clock, goes back
 * to it with a flick and opens when it is pulled down. The system still decides when and for how long.
 */
@SuppressLint("ViewConstructor")
internal class AngelBanner(private val cover: AngelCover, private val manager: HeadsUpManager, host: ViewGroup) :
    FrameLayout(host.context), OnHeadsUpChangedListener {
    private val density = resources.displayMetrics.density
    private val plate = Plate()
    private val face = ComposeView(host.context)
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
        val side = (7 * density).toInt()
        addView(
            plate,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                leftMargin = side
                rightMargin = side
                topMargin = (46 * density).toInt()
            },
        )
        plate.addView(
            face.apply {
                setContent {
                    notice?.let { CoverBanner(cover, it, whole, ::dismiss) }
                }
            },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
        )
        manager.addListener(this)
    }

    val isUp
        get() = key != null || out > 0.01f || flight != null

    override fun onHeadsUpPinned(entry: NotificationEntry) {
        if (!cover.isEnabled) return
        val next = cover.describe(entry)
        key = entry.key
        whole = false
        notice = next
        plate.blacken(next.isRinging)
        AngelIsland.isCovered = next.isRinging
        AngelIsland.perch(null)
        visibility = VISIBLE
        cover.arrangeBanner()
        pulling.cancel()
        pulled = 0f
        halt()
        if (next.isRinging) {
            arriving = false
            coming.spring = SpringForce(1f).setStiffness(270f).setDampingRatio(0.8f)
            coming.start()
        } else {
            coming.cancel()
            arriving = true
            step(0f)
            // Its size is not known until it has its words.
            post { if (key == entry.key && arriving) fly(0f, WIDE.size - 1f, FRAME) }
        }
    }

    override fun onHeadsUpStateChanged(entry: NotificationEntry, isHeadsUp: Boolean) {
        if (entry.key != key) return
        if (isHeadsUp) notice = cover.describe(entry) else hide()
    }

    override fun onHeadsUpUnPinned(entry: NotificationEntry) {
        if (entry.key == key) hide()
    }

    private fun hide() {
        if (key == null) return
        key = null
        AngelIsland.isCovered = false
        if (notice?.isRinging != true) {
            halt()
            // It goes from the size that it has, in case it had not finished coming.
            val now = if (arriving) plate.scaleX else 1f
            arriving = false
            var from = 0
            while (from < THIN.size - 2 && THIN[from + 1] > now) from++
            fly(from.toFloat(), THIN.size - 1f, FRAME / 2)
            return
        }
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
                    if (key == null) gone()
                }
            }
        )
        coming.start()
    }

    private fun gone() {
        visibility = GONE
        out = 0f
        cover.arrangeBanner()
    }

    private fun dismiss() {
        val gone = key ?: return
        hide()
        manager.setHeadsUpDismissTimerPaused(gone, false)
        manager.removeNotification(gone, /* releaseImmediately= */ true, "AngelBanner")
    }

    // It is born under the clock, very small, and swoops down to its place while it grows. To go it
    // gets thinner until it is a bar under the clock, which is where all of them are kept.

    private var flight: TimeAnimator? = null
    private var arriving = false
    private val bar = RectF()
    private var barLight = 0f
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }

    private fun halt() {
        flight?.cancel()
        flight = null
        barLight = 0f
    }

    private fun fly(from: Float, to: Float, frame: Float) {
        halt()
        var time = from
        step(time)
        flight =
            TimeAnimator().apply {
                setTimeListener { _, _, passed ->
                    // A frame that is late does not skip any of the way: the first one always is.
                    time += passed.coerceAtMost(LATE) / frame
                    if (time < to) step(time) else land()
                }
                start()
            }
    }

    private fun land() {
        flight?.cancel()
        flight = null
        if (arriving) {
            arriving = false
            out = 1f
            place()
        } else {
            step(THIN.size - 1f)
            if (!cover.isShown) AngelIsland.perch(RectF(bar))
            barLight = 0f
            gone()
        }
    }

    private fun FloatArray.at(time: Float): Float {
        val i = time.toInt().coerceIn(0, size - 2)
        return this[i] + (this[i + 1] - this[i]) * (time - i).coerceIn(0f, 1f)
    }

    private fun step(time: Float) {
        val w = plate.width.toFloat()
        val h = plate.height.toFloat()
        plate.pivotX = w / 2
        plate.pivotY = h / 2
        if (arriving) {
            out = 1f
            val aside = ASIDE.at(time)
            val down = DOWN.at(time)
            // Where the clock is depends on the phone: only the way there has the same shape.
            val x = if (aside < 0) aside * (width / 2f - CLOCK_X * density) else aside * density
            val y =
                if (down < 0) down * (plate.top + h / 2 - (CLOCK_Y + 18) * density) else down * density
            plate.scaleX = WIDE.at(time)
            plate.scaleY = plate.scaleX
            plate.translationX = x
            plate.translationY = y + pulled
            plate.alpha = if (h == 0f) 0f else (time + 0.3f).coerceIn(0f, 1f)
            face.alpha = 1f
            face.setRenderEffect(null)
            return
        }
        val end = BAR_WIDE * density
        val wide = end + (w - end) * (THIN.at(time) - THIN.last()) / (1 - THIN.last())
        val tall = BAR_TALL * density + (h - BAR_TALL * density) * FLAT.at(time)
        val start = CLOCK_X * density - end / 2
        val x = plate.left + (start - plate.left) * EDGE.at(time) + wide / 2
        val rest = (CLOCK_Y + 15) * density
        val y = rest + (plate.top + h / 2 + pulled - rest) * RISE.at(time)
        plate.scaleX = wide / w.coerceAtLeast(1f)
        plate.scaleY = tall / h.coerceAtLeast(1f)
        plate.translationX = x - (plate.left + w / 2)
        plate.translationY = y - (plate.top + h / 2)
        plate.alpha = (1 - (time - 4) / 6).coerceIn(0f, 1f)
        face.alpha = (1 - (time - 2) / 6).coerceIn(0f, 1f)
        val far = ((time - 2) * 1.4f).coerceIn(0f, 8f) * density
        face.setRenderEffect(
            if (far < 1f) null else RenderEffect.createBlurEffect(far, far, Shader.TileMode.DECAL)
        )
        bar.set(x - wide / 2, y - tall / 2, x + wide / 2, y + tall / 2)
        barLight = ((time - 3) / 6).coerceIn(0f, 1f)
        invalidate()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (barLight == 0f) return
        barPaint.alpha = (AngelIsland.PERCH_LIGHT * 255 * barLight).toInt()
        val round = minOf(bar.height() / 2, RADIUS * density)
        canvas.drawRoundRect(bar, round, round, barPaint)
    }

    private fun place() {
        if (flight != null) return
        face.alpha = 1f
        face.setRenderEffect(null)
        val scale = 0.34f + 0.66f * out
        plate.pivotX = plate.width / 2f
        plate.pivotY = 0f
        plate.scaleX = scale
        plate.scaleY = scale
        plate.translationX = 0f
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
                    setBlurRadius((14 * density).toInt())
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

        // Measured in a real one. Coming, a picture each 33 ms; going, twice as many.
        const val FRAME = 33.4f
        /** The most that a frame may move it, in milliseconds. */
        const val LATE = 25L
        const val CLOCK_X = 43f
        const val CLOCK_Y = 14f
        const val BAR_WIDE = 55f
        const val BAR_TALL = 2.5f
        val WIDE =
            floatArrayOf(
                .108f, .108f, .11f, .11f, .142f, .237f, .402f, .541f, .67f, .78f, .866f, .93f, .975f, 1f,
                1.013f, 1.015f, 1.015f, 1.01f, 1.007f, 1.004f, 1.002f, 1f,
            )
        /** Of the way from the clock, and once there in dp. */
        val ASIDE =
            floatArrayOf(
                -1f, -1f, -1f, -1f, -.965f, -.863f, -.665f, -.518f, -.37f, -.246f, -.151f, -.077f, -.025f,
                -.004f, 1.5f, 2.5f, 2f, 1.3f, .7f, .3f, .1f, 0f,
            )
        val DOWN =
            floatArrayOf(
                -1f, -.942f, -.696f, -.425f, -.198f, -.065f, 1.3f, 3.9f, 4.3f, 4.8f, 3.8f, 3.1f, 1.3f, .7f,
                .3f, 0f, 0f, 0f, 0f, 0f, 0f, 0f,
            )
        val THIN =
            floatArrayOf(
                1f, .86f, .735f, .61f, .49f, .40f, .345f, .30f, .26f, .232f, .207f, .194f, .18f, .172f,
                .163f, .16f, .153f, .149f, .145f, .143f, .142f,
            )
        val FLAT =
            floatArrayOf(
                1f, .846f, .723f, .564f, .44f, .353f, .261f, .189f, .138f, .107f, .076f, .06f, .05f, .035f,
                .025f, .014f, .008f, .004f, .001f, 0f, 0f,
            )
        val EDGE =
            floatArrayOf(
                0f, .18f, .33f, .48f, .61f, .69f, .745f, .78f, .81f, .85f, .88f, .915f, .95f, .96f, .97f,
                .98f, .99f, 1f, 1f, 1f, 1f,
            )
        val RISE =
            floatArrayOf(
                1f, 1f, .99f, .985f, .985f, .93f, .83f, .70f, .58f, .47f, .385f, .30f, .226f, .18f, .134f,
                .105f, .084f, .07f, .05f, .02f, 0f,
            )
    }
}
