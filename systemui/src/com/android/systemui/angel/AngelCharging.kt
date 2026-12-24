/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.BatteryManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import java.text.NumberFormat
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import org.theangelos.ui.R
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelStyle
import org.theangelos.ui.settings.AngelStyles
import org.theangelos.ui.theme.AngelPigments
import org.theangelos.ui.theme.accentColor

/** What is seen when the charger is plugged in: the critic's niche fills with paint. */
object AngelCharging {
    private const val TAG = "AngelCharging"

    private var scene: View? = null

    /** @return false if the user prefers the animation of Android. */
    @JvmStatic
    fun show(
        context: Context,
        windowManager: WindowManager,
        params: WindowManager.LayoutParams,
    ): Boolean {
        if (AngelIsland.charge(context)) return true
        val style = AngelStyles.current(context)
        if (!style[AngelOptions.ChargeScene]) return false
        if (scene != null) return true
        val level = batteryLevel(context) ?: return false
        val view = AngelChargingView(context, style, level)
        view.onFinished = {
            // Not from inside its own animation callback.
            view.post { remove(windowManager, view) }
        }
        params.packageName = context.opPackageName
        return try {
            windowManager.addView(view, params)
            scene = view
            true
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not show the charging scene", e)
            false
        }
    }

    /** The same level the status bar shows. */
    internal fun batteryLevel(context: Context): Int? {
        val battery =
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ?: return null
        val level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        return if (level < 0 || scale <= 0) null else (level * 100 / scale).coerceIn(0, 100)
    }

    private fun remove(windowManager: WindowManager, view: View) {
        if (scene !== view) return
        scene = null
        if (view.isAttachedToWindow) windowManager.removeView(view)
    }
}

private class AngelChargingView(context: Context, style: AngelStyle, private val level: Int) :
    View(context) {

    var onFinished: () -> Unit = {}

    private val density = resources.displayMetrics.density
    private val portrait: Bitmap =
        BitmapFactory.decodeResource(resources, R.drawable.angel_mascot)
    private val oil: Bitmap = BitmapFactory.decodeResource(resources, R.drawable.angel_oil)

    private val ground = style[AngelOptions.GroundTone]
    private val veil = Color.hsl(ground.toneHue, ground.toneSaturation, 0.05f).toArgb()
    private val pigment =
        if (level <= LOW) AngelPigments.Sanguine else style.accentColor(context, dark = true)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val strokes =
        Paint(Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(oil, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            alpha = 255 * style[AngelOptions.Grain] / 100
        }
    private val frame =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = 7 * density
        }
    private val shadow =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = 13 * density
            color = 0xFF000000.toInt()
            alpha = 110
        }
    private val number =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AngelPigments.Chalk.toArgb()
            textSize = sp(64f)
            textAlign = Paint.Align.CENTER
            typeface = AngelLook.clockTypeface(context, Typeface.DEFAULT_BOLD)
        }
    private val words =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AngelPigments.Chalk.toArgb()
            textSize = sp(18f)
            typeface = Typeface.create(style[AngelOptions.DisplayFont].family, Typeface.ITALIC)
        }

    private val label = NumberFormat.getPercentInstance().format(level / 100.0)
    private val remark =
        resources
            .getStringArray(
                when {
                    level <= LOW -> R.array.angel_charge_low
                    level < 60 -> R.array.angel_charge_middle
                    level < 100 -> R.array.angel_charge_high
                    else -> R.array.angel_charge_full
                }
            )
            .random()
    private var remarkLayout: StaticLayout? = null

    private val niche = RectF()
    private val nicheShape = Path()
    private val source = Rect()
    private val liquid = Path()
    private var elapsed = 0f

    private val clock =
        ValueAnimator.ofFloat(0f, DURATION).apply {
            duration = DURATION.toLong()
            interpolator = LinearInterpolator()
            addUpdateListener {
                elapsed = it.animatedValue as Float
                invalidate()
            }
            addListener(
                object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) = onFinished()
                }
            )
        }

    private fun sp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        clock.start()
    }

    override fun onDetachedFromWindow() {
        clock.cancel()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val height = h * 0.34f
        val width = height * 0.78f
        niche.set((w - width) / 2f, h * 0.2f, (w + width) / 2f, h * 0.2f + height)
        val sill = 6 * density
        nicheShape.rewind()
        nicheShape.addRoundRect(
            niche,
            floatArrayOf(width / 2, width / 2, width / 2, width / 2, sill, sill, sill, sill),
            Path.Direction.CW,
        )
        // Fill the niche without stretching the picture.
        val scale = max(width / portrait.width, height / portrait.height)
        val across = (width / scale).toInt()
        val down = (height / scale).toInt()
        source.set(0, 0, across, down)
        source.offset((portrait.width - across) / 2, (portrait.height - down) / 2)
        frame.shader =
            LinearGradient(
                niche.left,
                niche.top,
                niche.right,
                niche.bottom,
                intArrayOf(
                    0xFFF0D28A.toInt(),
                    0xFF9A6A22.toInt(),
                    0xFFE2B75A.toInt(),
                    0xFF6E4615.toInt(),
                ),
                null,
                Shader.TileMode.CLAMP,
            )
        remarkLayout =
            StaticLayout.Builder.obtain(
                    remark,
                    0,
                    remark.length,
                    words,
                    (w - 64 * density).toInt().coerceIn(1, (420 * density).toInt()),
                )
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .build()
    }

    override fun onDraw(canvas: Canvas) {
        val shown =
            minOf(elapsed / FADE_IN, (DURATION - elapsed) / FADE_OUT, 1f).coerceAtLeast(0f)
        paint.color = veil
        paint.alpha = (225 * shown).toInt()
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

        val layer =
            canvas.saveLayerAlpha(
                0f,
                0f,
                width.toFloat(),
                height.toFloat(),
                (255 * shown).toInt(),
            )
        canvas.save()
        canvas.clipPath(nicheShape)
        paint.alpha = 255
        canvas.drawBitmap(portrait, source, niche, paint)
        pour(canvas)
        canvas.restore()

        // The shadow the frame casts keeps it apart from paint of its own color.
        canvas.drawPath(nicheShape, shadow)
        canvas.drawPath(nicheShape, frame)

        val x = width / 2f
        val baseline = niche.bottom + 84 * density
        canvas.drawText(label, x, baseline, number)
        remarkLayout?.let {
            canvas.translate(x - it.width / 2f, baseline + 22 * density)
            it.draw(canvas)
        }
        canvas.restoreToCount(layer)
    }

    /** The paint rises fast, slows down, and keeps swaying a little less each moment. */
    private fun pour(canvas: Canvas) {
        val progress = ((elapsed - FADE_IN) / POUR).coerceIn(0f, 1f)
        val risen = 1f - (1f - progress).pow(3)
        val surface = niche.bottom - niche.height() * level / 100f * risen
        val sway = density * (9f * (1f - elapsed / DURATION) + 1.5f)
        liquid.rewind()
        liquid.moveTo(niche.left, niche.bottom)
        for (step in 0..WAVE_STEPS) {
            val across = step / WAVE_STEPS.toFloat()
            val angle = across * 2.6f * PI.toFloat() + elapsed / 230f
            val y = surface + sway * (sin(angle) + 0.4f * sin(angle * 2.3f + 1f))
            liquid.lineTo(niche.left + niche.width() * across, y)
        }
        liquid.lineTo(niche.right, niche.bottom)
        liquid.close()
        paint.color = pigment.copy(alpha = 0.84f).toArgb()
        canvas.drawPath(liquid, paint)
        if (strokes.alpha > 0) {
            // The strokes travel with the paint.
            canvas.save()
            canvas.clipPath(liquid)
            canvas.translate(niche.left, surface)
            canvas.drawRect(0f, -niche.height(), niche.width(), niche.height() * 2, strokes)
            canvas.restore()
        }
    }

    private companion object {
        const val LOW = 20
        const val FADE_IN = 260f
        const val POUR = 1500f
        const val FADE_OUT = 420f
        const val DURATION = 3600f
        const val WAVE_STEPS = 48
    }
}
