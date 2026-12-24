/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.TextView
import com.android.keyguard.PasswordTextView
import com.android.systemui.res.R
import java.util.Date
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import org.theangelos.ui.settings.AngelStyles

/**
 * The passcode of iOS, drawn over the keypad of the system. Each key presses the one that is under
 * it, so whatever has to do with the lock itself stays with the system.
 */
class AngelPasscode(private val host: ViewGroup) {
    private val context = host.context
    private val density = host.resources.displayMetrics.density
    private val lens = AngelLens(density)
    private val entry = host.findViewById<PasswordTextView>(R.id.pinEntry)
    private val digits =
        intArrayOf(R.id.key0, R.id.key1, R.id.key2, R.id.key3, R.id.key4, R.id.key5, R.id.key6, R.id.key7, R.id.key8, R.id.key9)
            .map { host.findViewById<View>(it) }
    private val erase = host.findViewById<View>(R.id.delete_button)
    private val enter = host.findViewById<View>(R.id.key_enter)
    private val messages = host.findViewById<ViewGroup>(R.id.keyguard_bouncer_message_container)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val ring =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.WHITE
        }
    private val box = RectF()
    private val place = IntArray(2)
    private val lit = FloatArray(10)
    private var pressed = NOTHING
    private var typed = 0
    private var shake = 0f
    private var erased = false

    /** How many digits it has, or 0 when only the user knows and has to say when they finish. */
    private var length = 0
    private var onCancel: Runnable? = null

    fun setUp(length: Int, onCancel: Runnable) {
        this.length = length
        this.onCancel = onCancel
        host.invalidate()
    }

    /** Seconds since the keys began to come out, and how much of them has already gone. */
    private var age = LONG_AGO
    private var gone = 0f
    private var moving: ValueAnimator? = null

    /** What the name of the operator was like before the time took its place. */
    private class Operator(val view: TextView) {
        val words: CharSequence = view.text
        val size = view.textSize
        val face: Typeface? = view.typeface
        val shift = view.translationX
    }

    private var operator: Operator? = null

    /** The lock screen says whose the line is, but the passcode says what time it is. */
    private val tick: Runnable =
        object : Runnable {
            override fun run() {
                val was = operator
                if (host.isShown && gone == 0f) {
                    val view =
                        was?.view ?: host.rootView.findViewById<TextView?>(R.id.keyguard_carrier_text) ?: return
                    if (was == null) operator = Operator(view)
                    val now = DateFormat.getTimeFormat(context).format(Date()).filter { it.isDigit() || it == ':' }
                    if (view.text.toString() != now) {
                        view.text = now
                        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, 17 * density)
                        view.typeface = AngelLens.font(600)
                        view.translationX = 10 * density
                    }
                    host.postDelayed(this, 200)
                } else if (was != null) {
                    was.view.text = was.words
                    was.view.setTextSize(TypedValue.COMPLEX_UNIT_PX, was.size)
                    was.view.typeface = was.face
                    was.view.translationX = was.shift
                    operator = null
                }
            }
        }

    /** The keys come out of the one in the middle. */
    fun appear() {
        moving?.cancel()
        host.removeCallbacks(tick)
        host.postDelayed(tick, 50)
        gone = 0f
        age = 0f
        moving =
            ValueAnimator.ofFloat(0f, LONG_AGO).apply {
                duration = (LONG_AGO * 1000).toLong()
                interpolator = LinearInterpolator()
                addUpdateListener {
                    age = it.animatedValue as Float
                    host.invalidate()
                }
                start()
            }
    }

    /**
     * They go back to it while the phone opens. The home screen takes a moment to be there, so
     * [then] does not wait for the keys.
     */
    fun leave(then: Runnable?): Boolean {
        moving?.cancel()
        age = LONG_AGO
        moving =
            ValueAnimator.ofFloat(0f, 1f).apply {
                startDelay = 60
                duration = 160
                interpolator = LinearInterpolator()
                addUpdateListener {
                    gone = it.animatedValue as Float
                    host.invalidate()
                }
                start()
            }
        then?.run()
        return true
    }

    /** How far from the middle key each one is now, against where it lives. It goes a bit past. */
    private fun spread(time: Float): Float {
        if (time <= 0f) return CLOSE
        val fast = SPRING * sqrt(1 - DAMPING * DAMPING)
        val wave = cos(fast * time) + DAMPING * SPRING / fast * sin(fast * time)
        return 1 - (1 - CLOSE) * exp(-DAMPING * SPRING * time) * wave
    }

    private fun waits(digit: Int): Float {
        if (digit == 0) return 0.12f
        return 0.028f * hypot(((digit - 1) % 3 - 1).toFloat(), ((digit - 1) / 3 - 1).toFloat())
    }

    /** What everything that is written now is multiplied by. */
    private var ink = 1f

    private fun shown(from: Float, time: Float) = ((age - from) / time).coerceIn(0f, 1f)

    fun isOn() = AngelPanel.isGrid(AngelStyles.current(context))

    private val screenWide
        get() = context.resources.displayMetrics.widthPixels.toFloat()

    private val screenHigh
        get() = context.resources.configuration.windowConfiguration.maxBounds.height().toFloat()

    /** From the points of the real one, 844 high, to this screen. */
    private fun y(value: Float) = value * screenHigh / 844f

    private fun keyX(digit: Int) =
        screenWide / 2 + if (digit == 0) 0f else (((digit - 1) % 3) - 1) * 105 * density

    private fun keyY(digit: Int) =
        y(346f) + (if (digit == 0) 3 else (digit - 1) / 3) * 94 * density

    fun draw(canvas: Canvas) {
        val now = entry.text.length
        if (now != typed) {
            if (now == 0 && typed > 1 && !erased) wrong()
            typed = now
        }
        erased = false
        host.getLocationOnScreen(place)
        canvas.save()
        canvas.translate(-place[0].toFloat(), -place[1].toFloat())
        val middle = screenWide / 2
        ink = shown(0f, 0.1f) * (1 - gone * 0.6f)
        write(canvas, context.getString(org.theangelos.ui.R.string.angel_passcode_title), middle, y(153f), 21f, 400)
        val (note, isLocked) = note()
        if (note.isNotEmpty()) {
            var line = y(153f) + 26 * density
            for (part in split(note, 14.5f)) {
                write(canvas, part, middle, line, 14.5f, if (isLocked) 600 else 400)
                line += 18 * density
            }
        }
        dots(canvas, middle + shake, y(233f))

        val paper = AngelPanel.cover?.wallpaper
        val matrix = paper?.matrix(paper.sharp, screenWide.toInt(), screenHigh.toInt())
        for (digit in 0..9) key(canvas, digit, paper, matrix)

        ink = shown(0.16f, 0.12f) * (1 - gone)
        val under = y(779f)
        write(canvas, context.getString(org.theangelos.ui.R.string.angel_passcode_emergency), keyX(1), under, 16f, 400, EMERGENCY)
        val canErase = now > 0
        write(
            canvas,
            context.getString(if (canErase) org.theangelos.ui.R.string.angel_passcode_delete else android.R.string.cancel),
            keyX(3), under, 16f, 400, ERASE,
        )
        ink = 1f
        canvas.restore()
    }

    private fun note(): Pair<String, Boolean> {
        val found = mutableListOf<String>()
        fun look(view: View) {
            if (view is TextView && view.text.isNotBlank()) found += view.text.toString()
            if (view is ViewGroup) for (i in 0 until view.childCount) look(view.getChildAt(i))
        }
        messages?.let(::look)
        // While it is locked for some time, how long is what matters. Otherwise the first line of
        // the system only repeats the title.
        return if (!entry.isEnabled) found.firstOrNull().orEmpty() to true
        else found.getOrNull(1).orEmpty() to false
    }

    private fun split(words: String, size: Float): List<String> {
        text.textSize = size * density
        text.typeface = AngelLens.font(400)
        val lines = mutableListOf("")
        for (word in words.split(' ')) {
            val longer = (lines.last() + " " + word).trim()
            if (text.measureText(longer) > 250 * density && lines.last().isNotEmpty()) lines += word
            else lines[lines.lastIndex] = longer
        }
        return lines.take(3)
    }

    private fun dots(canvas: Canvas, x: Float, y: Float) {
        ring.strokeWidth = 1.6f * density
        ring.alpha = (255 * ink).toInt()
        fill.alpha = ring.alpha
        val radius = 6.3f * density
        if (length > 0) {
            val pitch = (37 * density).coerceAtMost(260 * density / length)
            for (i in 0 until length) {
                val at = x + (i - (length - 1) / 2f) * pitch
                if (i < typed) canvas.drawCircle(at, y, radius + density * 0.8f, fill)
                else canvas.drawCircle(at, y, radius, ring)
            }
            return
        }
        // Of any length: a field, and a button to say that it is all.
        val half = 92 * density
        box.set(x - half, y - 17 * density, x + half, y + 17 * density)
        ring.strokeWidth = 1.2f * density
        ring.alpha = (200 * ink).toInt()
        canvas.drawRoundRect(box, 17 * density, 17 * density, ring)
        val pitch = (17 * density).coerceAtMost(160 * density / typed.coerceAtLeast(1))
        for (i in 0 until typed) {
            canvas.drawCircle(x + (i - (typed - 1) / 2f) * pitch, y, 5 * density, fill)
        }
        if (typed > 0) write(canvas, "OK", x + half + 32 * density, y, 17f, 600, ENTER)
    }

    private fun key(canvas: Canvas, digit: Int, paper: CoverWallpaper?, matrix: Matrix?) {
        val time = age - waits(digit)
        if (time <= 0f || gone >= 1f) return
        val seen = (time / 0.1f).coerceAtMost(1f) * (1 - gone)
        val away = spread(time) * (1 - 0.4f * gone * gone)
        val x = keyX(5) + (keyX(digit) - keyX(5)) * away
        val y = keyY(5) + (keyY(digit) - keyY(5)) * away
        val radius = 39 * density * (1 + 0.07f * lit[digit]) * (0.4f + 0.6f * away)
        ink = 1f
        // The glass and what is written on it come and go as one thing.
        val layer = seen < 1f
        if (layer) {
            canvas.saveLayerAlpha(x - 60 * density, y - 60 * density, x + 60 * density, y + 60 * density, (seen * 255).toInt())
        }
        box.set(x - radius, y - radius, x + radius, y + radius)
        val alpha = (0x2B + (0x8C - 0x2B) * lit[digit]).toInt()
        lens.draw(canvas, box, radius, paper?.sharp, matrix, alpha shl 24 or 0xFFFFFF)
        write(canvas, digit.toString(), x, if (digit == 0) y else y - 6 * density, 36f, 400)
        LETTERS[digit]?.let {
            text.letterSpacing = 0.16f
            write(canvas, it, x + density, y + 19 * density, 10.5f, 700)
            text.letterSpacing = 0f
        }
        if (layer) canvas.restore()
    }

    private fun write(canvas: Canvas, words: String, x: Float, y: Float, size: Float, weight: Int, key: Int = NOTHING) {
        text.textSize = size * density
        text.typeface = AngelLens.font(weight)
        text.alpha = ((if (key != NOTHING && key == pressed) 110 else 255) * ink).toInt()
        canvas.drawText(words, x, y - (text.ascent() + text.descent()) / 2, text)
        text.alpha = 255
    }

    private fun wrong() {
        host.performHapticFeedback(HapticFeedbackConstants.REJECT)
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 460
            addUpdateListener {
                val t = it.animatedValue as Float
                shake = sin(t * 3.5f * 2 * PI.toFloat()) * (1 - t) * 34 * density
                host.invalidate()
            }
            start()
        }
    }

    private fun at(x: Float, y: Float): Int {
        for (digit in 0..9) if (hypot(x - keyX(digit), y - keyY(digit)) < 47 * density) return digit
        val under = y(779f)
        if (abs(y - under) < 30 * density) {
            if (abs(x - keyX(1)) < 60 * density) return EMERGENCY
            if (abs(x - keyX(3)) < 60 * density) return ERASE
        }
        if (length == 0 && abs(y - y(233f)) < 26 * density && x > screenWide / 2 + 96 * density) return ENTER
        return NOTHING
    }

    fun touch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN,
            // Whoever types fast has the next finger down before lifting the last one.
            MotionEvent.ACTION_POINTER_DOWN -> {
                val i = event.actionIndex
                val shift = event.rawX - event.x to event.rawY - event.y
                pressed = at(event.getX(i) + shift.first, event.getY(i) + shift.second)
                if (pressed in 0..9) {
                    light(pressed, 1f, 40)
                    if (entry.isEnabled) digits[pressed]?.performClick()
                    host.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    light(pressed, 0f, 420)
                }
            }
            MotionEvent.ACTION_UP -> {
                val key = pressed
                pressed = NOTHING
                if (key == at(event.rawX, event.rawY)) {
                    when (key) {
                        ERASE ->
                            if (entry.text.isNotEmpty()) {
                                erased = true
                                erase?.performClick()
                            } else onCancel?.run()
                        ENTER -> enter?.performClick()
                        EMERGENCY ->
                            host.findViewById<View>(R.id.emergency_call_button)?.performClick()
                    }
                }
            }
            MotionEvent.ACTION_CANCEL -> pressed = NOTHING
        }
        host.invalidate()
        return true
    }

    private val lights = arrayOfNulls<ValueAnimator>(10)

    private fun light(digit: Int, to: Float, time: Long) {
        if (to == 1f) {
            lights[digit]?.cancel()
            lit[digit] = 1f
            return
        }
        lights[digit] =
            ValueAnimator.ofFloat(lit[digit], to).apply {
                duration = time
                startDelay = 60
                addUpdateListener {
                    lit[digit] = it.animatedValue as Float
                    host.invalidate()
                }
                start()
            }
    }

    private companion object {
        const val NOTHING = -1
        /** By then everything is in its place. */
        const val LONG_AGO = 0.7f
        /** Measured frame by frame: where the keys start, and the spring that takes them. */
        const val CLOSE = 0.6f
        const val SPRING = 21f
        const val DAMPING = 0.56f
        const val ERASE = 10
        const val ENTER = 11
        const val EMERGENCY = 12
        val LETTERS =
            arrayOf(null, " ", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ")
    }
}
