/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.media.AudioManager
import android.os.BatteryManager
import android.provider.AlarmClock
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Date
import kotlin.math.abs
import kotlin.math.cos
import kotlinx.coroutines.delay
import org.theangelos.ui.R
import org.theangelos.ui.components.AngelGlyph
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.settings.AngelTypeface

// Measured on the real one, in points of a screen of 393 by 852.
internal val ClockTop = 108.dp

/** Where they start when they go right under the clock. */
internal val LockLook.widgetTop
    get() = ClockTop + if (mini) 14.dp else height.dp + 16.dp

/** The [time] with the figures of another script. */
private fun written(time: String, zero: Char): String =
    if (zero == '0') time
    else time.map { if (it in '0'..'9') zero + (it - '0') else it }.joinToString("")

/** What the lock screen writes at the top. */
internal class LockWords(val time: String, val date: String)

internal fun lockWords(context: Context, now: Long): LockWords {
    val locale = context.resources.configuration.locales[0]
    // Short and without any sign between the words: "Thu Dec 24", "Jue 24 dic".
    val pattern = DateFormat.getBestDateTimePattern(locale, "EEEdMMM")
    val date =
        DateFormat.format(pattern, now)
            .toString()
            .filter { it != ',' && it != '.' }
            .replaceFirstChar { it.titlecase(locale) }
    val hours = if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm"
    return LockWords(DateFormat.format(hours, now).toString(), date)
}

/** Draws the date and the clock as [LockLook] says, wherever they are. */
internal class LockClock(private val density: Float) {
    private val glass = CoverGlass(density)
    private var figures = Figures(null, 50)
    private var font: AngelTypeface? = null
    private var weight = -1
    private var zero = '0'

    private var ink = 0
    private var inkVeil = 50
    private var milk: ColorMatrixColorFilter? = null

    /** The glass takes the color of the ink, as a stained one would. */
    private fun stain(color: Color, veil: Int): ColorMatrixColorFilter {
        val argb = color.toArgb()
        milk?.takeIf { ink == argb && inkVeil == veil }?.let { return it }
        fun row(at: Int, c: Float, m: FloatArray) {
            m[at * 6] = 0.34f
            m[at * 5 + 4] = c * 168f * (0.5f + veil / 100f)
        }
        val m = FloatArray(20)
        row(0, color.red, m)
        row(1, color.green, m)
        row(2, color.blue, m)
        m[18] = 1f
        ink = argb
        inkVeil = veil
        return ColorMatrixColorFilter(ColorMatrix(m)).also { milk = it }
    }

    private var cloud = 0f
    private var clouded: ColorMatrixColorFilter? = null

    /** Clear glass that gets whiter, up to 1, or darker, down to -1. */
    private fun milky(much: Float): ColorMatrixColorFilter {
        clouded?.takeIf { cloud == much }?.let { return it }
        val keep = 1f - 0.66f * abs(much)
        val add = if (much > 0) 168f * much else 0f
        val m =
            floatArrayOf(
                keep, 0f, 0f, 0f, add, 0f, keep, 0f, 0f, add, 0f, 0f, keep, 0f, add, 0f, 0f, 0f, 1f, 0f,
            )
        cloud = much
        return ColorMatrixColorFilter(ColorMatrix(m)).also { clouded = it }
    }

    /**
     * [y] is how far from its place it is on the canvas, and [slide] where that canvas is on the
     * screen, which the glass has to know.
     */
    fun draw(
        scope: DrawScope,
        look: LockLook,
        words: LockWords,
        height: Float,
        y: Float,
        slide: Float,
        scene: CoverScene,
        /** From the big clock, 0, to the one that is in the line of the date, 1. */
        fold: Float = if (look.mini) 1f else 0f,
    ) =
        with(scope) {
            if (font != look.font || weight != look.weight || zero != look.zero) {
                font = look.font
                weight = look.weight
                zero = look.zero
                val family =
                    if (look.font != AngelTypeface.INTER) look.font.family
                    else if (look.zero == '0') null
                    else "angel-inter"
                figures = Figures(family, look.weight)
            }
            val color = look.color
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                native.save()
                native.translate(0f, y)
                val time = written(words.time, look.zero)
                figures.drawLine(
                    native, time, words.date, size.width / 2, 100.dp.toPx(), 21.dp.toPx(), 24.dp.toPx(),
                    color, fold, ClockTop.toPx(), height,
                )
                if (fold <= 0f) {
                    val path = figures.time(time, height, density)
                    val left = (size.width - figures.width) / 2
                    val top = ClockTop.toPx()
                    native.translate(left, top)
                    val at = top + y + slide
                    val solid = if (look.solid) color ?: Color.White else null
                    val stained =
                        if (look.solid) null
                        else if (color != null) stain(color, look.veil)
                        else if (look.veil != 50) milky((look.veil - 50) / 50f)
                        else null
                    val pen = figures.pen * density
                    glass.drawFigures(native, scene, left, at, path, height, pen, solid, false, stained)
                    if (figures.isTraced) {
                        val dots = figures.dots
                        glass.drawFigures(
                            native, scene, left, at, dots, height, pen * DOT, solid, true, stained,
                        )
                    }
                }
                native.restore()
            }
        }
}

private const val DOT = 1.16f

/** Builds the outline of the time once for each height, and keeps the last one. */
private class Figures(private val family: String?, weight: Int) {
    val isTraced = family == null
    /** In dp, how thick the line is. Zero for those that come from a font. */
    val pen = if (family == null) 8f + weight * 0.12f else 0f
    private val outline = Path()
    /** Those of the colon, each to be marked with a round and somewhat thicker pen. */
    val dots = Path()
    private var last = ""
    private var lastHeight = 0f
    var width = 0f
        private set

    private val letters =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.create("angel-inter", Typeface.NORMAL), 600, false)
            textAlign = Paint.Align.CENTER
        }
    private val big =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface =
                Typeface.create(
                    Typeface.create(family ?: "angel-inter", Typeface.NORMAL),
                    (300 + weight * 6).coerceIn(300, 900),
                    false,
                )
            textSize = 200f
        }

    private val flying = Path()
    private val from = RectF()
    private val to = RectF()
    private val stretch = Matrix()

    /** The date, which makes room for the time as it comes into the line from [top]. */
    fun drawLine(
        canvas: android.graphics.Canvas,
        time: String,
        date: String,
        x: Float,
        base: Float,
        size: Float,
        gap: Float,
        color: Color?,
        fold: Float,
        top: Float,
        height: Float,
    ) {
        letters.textSize = size
        letters.color = (color ?: Color.White).toArgb()
        if (fold <= 0f) {
            canvas.drawText(date, x, base, letters)
            return
        }
        val short = letters.measureText(time)
        val aside = (short + gap) / 2
        canvas.drawText(date, x + aside * fold, base, letters)
        val at = x - (letters.measureText(date) + gap) / 2
        if (fold >= 1f) {
            canvas.drawText(time, at, base, letters)
            return
        }
        // The figures shrink on their way, and lose what they were stretched.
        letters.getTextPath(time, 0, time.length, 0f, 0f, flying)
        flying.computeBounds(from, true)
        fun mix(a: Float, b: Float) = a + (b - a) * fold
        val wide = mix(width.coerceAtLeast(from.width()), from.width())
        val high = mix(height, from.height())
        val middle = mix(x, at)
        val start = mix(top, base - from.height())
        to.set(middle - wide / 2, start, middle + wide / 2, start + high)
        stretch.setRectToRect(from, to, Matrix.ScaleToFit.FILL)
        flying.transform(stretch)
        canvas.drawPath(flying, letters)
    }

    fun time(time: String, height: Float, density: Float): Path {
        if (time == last && height == lastHeight) return outline
        last = time
        lastHeight = height
        outline.rewind()
        dots.rewind()
        if (family != null) write(time, height, density) else trace(time, height, density)
        return outline
    }

    /** With the letters of a font, which stretch as a picture does. */
    private fun write(time: String, height: Float, density: Float) {
        big.getTextPath(time, 0, time.length, 0f, 0f, outline)
        val box = RectF()
        outline.computeBounds(box, true)
        width = (300 * density).coerceAtMost(box.width() * height / box.height())
        val fit = Matrix()
        fit.setRectToRect(box, RectF(0f, 0f, width, height), Matrix.ScaleToFit.FILL)
        outline.transform(fit)
    }

    private fun trace(time: String, height: Float, density: Float) {
        val stroke = pen * density
        val digit = 66 * density
        val gap = 8 * density
        var x = 0f
        for (letter in time) {
            if (letter == ':') {
                val r = stroke * DOT / 2
                val apart = 14 * density + height * 0.05f
                for (y in floatArrayOf(-apart, apart)) {
                    dots.moveTo(x + r, height * 0.5f + y)
                    dots.rLineTo(0.01f, 0f)
                }
                x += r * 2 + gap
                continue
            }
            val value = Character.digit(letter, 10)
            if (value < 0) continue
            // A one is narrower than the rest.
            val wide = if (value == 1) digit * 0.62f else digit
            val line = AngelNumerals.path('0' + value, digit - stroke, height - stroke)
            outline.addPath(line, x + stroke / 2 - (digit - wide) * 0.45f, stroke / 2)
            x += wide + gap
        }
        width = x - gap
    }
}

/** A lock screen as a picture, at its real size. */
@Composable
internal fun LockPicture(look: LockLook, paper: Bitmap) {
    val context = LocalContext.current
    val words = remember(rememberTick()) { lockWords(context, System.currentTimeMillis()) }
    val density = LocalDensity.current.density
    val clock = remember { LockClock(density) }
    val fold by
        animateFloatAsState(if (look.mini) 1f else 0f, spring(1f, 270f, 0.0005f), label = "fold")
    // What the glass shows has the same filter as what is around.
    val shown =
        remember(paper, look.filter, look.filterInk) {
            val filter = LockPapers.filterOf(look)
            if (filter == null) paper
            else
                Bitmap.createBitmap(paper.width / 2, paper.height / 2, Bitmap.Config.ARGB_8888).also {
                    val canvas = android.graphics.Canvas(it)
                    canvas.scale(0.5f, 0.5f)
                    val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = filter }
                    canvas.drawBitmap(paper, 0f, 0f, paint)
                }
        }
    val wallpaper = remember(shown) { CoverWallpaper(shown, CoverWallpaper.soften(shown)) }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val screen = ScreenSize(size.width.toInt(), size.height.toInt())
            drawIntoCanvas {
                val matrix = wallpaper.matrix(shown, screen.width, screen.height)
                it.nativeCanvas.drawBitmap(shown, matrix, FILTERED)
            }
            clock.draw(
                this, look, words, look.height.dp.toPx(), 0f, 0f, CoverScene(screen, wallpaper, null, 1f), fold,
            )
        }
        if (look.widgets.isNotEmpty()) {
            LockWidgetRow(
                look.widgets,
                if (look.widgetsUp) {
                    Modifier.align(Alignment.TopCenter).padding(top = look.widgetTop)
                } else {
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 152.dp)
                },
            )
        }
        for ((side, id) in listOf(Alignment.BottomStart to look.left, Alignment.BottomEnd to look.right)) {
            val action = LockActions.of(id) ?: continue
            Box(
                Modifier.align(side)
                    .padding(horizontal = 46.dp)
                    .padding(bottom = 58.dp)
                    .size(50.dp)
                    .background(Color.White.copy(alpha = 0.2f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                AngelGlyph(action.glyph, Color.White, Modifier.size(24.dp))
            }
        }
    }
}

private val FILTERED = Paint(Paint.FILTER_BITMAP_FLAG)

/** Changes when the minute does. A phone that sleeps does not count, so each visit looks again. */
@Composable
internal fun rememberTick(): Long {
    val visit = AngelPanel.visit
    var tick by
        remember(visit) {
            mutableLongStateOf(System.currentTimeMillis() / DateUtils.MINUTE_IN_MILLIS)
        }
    LaunchedEffect(visit) {
        while (true) {
            val now = System.currentTimeMillis()
            tick = now / DateUtils.MINUTE_IN_MILLIS
            delay(DateUtils.MINUTE_IN_MILLIS - now % DateUtils.MINUTE_IN_MILLIS + 20)
        }
    }
    return tick
}

/** What a button of the lock screen can do. */
internal class LockAction(val id: String, val glyph: Int, val title: Int)

internal object LockActions {
    val ALL =
        listOf(
            LockAction("torch", R.drawable.angel_glyph_torch, R.string.angel_cover_torch),
            LockAction("camera", R.drawable.angel_glyph_camera, R.string.angel_cover_camera),
            LockAction("qr", R.drawable.angel_glyph_qr, R.string.angel_action_qr),
            LockAction("timer", R.drawable.angel_glyph_timer, R.string.angel_action_timer),
            LockAction("dnd", R.drawable.angel_glyph_moon, R.string.angel_action_dnd),
            LockAction("mute", R.drawable.angel_glyph_volume_mute, R.string.angel_action_mute),
        )

    fun of(id: String) = ALL.firstOrNull { it.id == id }

    /** Whether it is on, for those that stay on. */
    fun isOn(context: Context, cover: AngelCover, id: String): Boolean =
        when (id) {
            "torch" -> cover.torch
            "dnd" ->
                context.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter !=
                    NotificationManager.INTERRUPTION_FILTER_ALL
            "mute" ->
                context.getSystemService(AudioManager::class.java)?.ringerModeInternal !=
                    AudioManager.RINGER_MODE_NORMAL
            else -> false
        }

    fun run(context: Context, cover: AngelCover, id: String) {
        when (id) {
            "torch" -> cover.toggleTorch()
            "camera" -> cover.openCamera()
            "qr" ->
                cover.openApp(
                    Intent("android.intent.action.SCAN_QR_CODE").takeIf {
                        it.resolveActivity(context.packageManager) != null
                    } ?: Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                )
            "timer" -> cover.openApp(Intent(AlarmClock.ACTION_SHOW_TIMERS))
            "dnd" -> {
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                val on = isOn(context, cover, id)
                manager.setInterruptionFilter(
                    if (on) NotificationManager.INTERRUPTION_FILTER_ALL
                    else NotificationManager.INTERRUPTION_FILTER_PRIORITY
                )
            }
            "mute" -> {
                val audio = context.getSystemService(AudioManager::class.java) ?: return
                audio.ringerModeInternal =
                    if (isOn(context, cover, id)) AudioManager.RINGER_MODE_NORMAL
                    else AudioManager.RINGER_MODE_VIBRATE
            }
        }
    }
}

/** The small things under the clock: round ones take a place, and long ones two, of four. */
internal object LockWidgets {
    const val BATTERY = "battery"
    const val ALARM = "alarm"
    const val DAY = "day"
    const val MOON = "moon"
    const val BATTERY_LONG = "battery2"
    const val ALARM_LONG = "alarm2"

    /** Who gives some of them. Without a [home] it has no icon of its own. */
    class App(
        private val home: android.content.ComponentName?,
        private val called: Int,
        val title: Int,
        val about: Int,
        val widgets: List<String>,
    ) {
        fun name(context: Context): String = context.getString(called)

        /** Slow. */
        fun icon(context: Context): android.graphics.drawable.Drawable? =
            try {
                home?.let {
                    if (it.className.isEmpty()) context.packageManager.getApplicationIcon(it.packageName)
                    else context.packageManager.getActivityIcon(it)
                }
            } catch (e: android.content.pm.PackageManager.NameNotFoundException) {
                null
            }
    }

    private fun home(owner: String, screen: String = "") = android.content.ComponentName(owner, screen)

    val APPS =
        listOf(
            App(
                null, R.string.angel_app_batteries, R.string.angel_widget_status,
                R.string.angel_about_status, listOf(BATTERY, BATTERY_LONG),
            ),
            App(
                home("org.lineageos.etar"), R.string.angel_app_calendar, R.string.angel_widget_day,
                R.string.angel_about_day, listOf(DAY),
            ),
            App(
                home("com.android.deskclock"), R.string.angel_app_clock, R.string.angel_widget_alarm,
                R.string.angel_about_alarm, listOf(ALARM, ALARM_LONG),
            ),
            App(
                home("org.theangelos.studio", "org.theangelos.studio.WeatherActivity"),
                R.string.angel_app_weather, R.string.angel_widget_moon, R.string.angel_about_moon, listOf(MOON),
            ),
        )

    fun span(id: String) = if (id.endsWith('2')) 2 else 1

    fun title(id: String) =
        when (id) {
            BATTERY,
            BATTERY_LONG -> R.string.angel_widget_battery
            ALARM,
            ALARM_LONG -> R.string.angel_widget_alarm
            MOON -> R.string.angel_widget_moon
            else -> R.string.angel_widget_day
        }
}

@Composable
internal fun LockWidgetRow(widgets: List<String>, modifier: Modifier) {
    Row(modifier, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        for (id in widgets) LockWidget(id, Modifier.height(72.dp))
    }
}

@Composable
internal fun LockWidget(id: String, modifier: Modifier) {
    val name = stringResource(LockWidgets.title(id))
    val wide = LockWidgets.span(id) == 2
    Box(
        modifier
            .width(if (wide) 154.dp else 72.dp)
            .fillMaxHeight()
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        when (id) {
            LockWidgets.BATTERY -> BatteryRing()
            LockWidgets.BATTERY_LONG -> BatteryLine(name)
            LockWidgets.ALARM -> AlarmDisc()
            LockWidgets.ALARM_LONG -> AlarmLine(name)
            LockWidgets.MOON -> MoonDisc()
            else -> DayDisc()
        }
    }
}

private val Faint = Color.White.copy(alpha = 0.17f)

@Composable
private fun Disc(content: @Composable () -> Unit) {
    Box(Modifier.size(66.dp).background(Faint, CircleShape), contentAlignment = Alignment.Center) {
        content()
    }
}

@Composable
private fun rememberBattery(): Pair<Int, Boolean> {
    val context = LocalContext.current
    var state by remember { mutableStateOf(0 to false) }
    DisposableEffect(context) {
        fun read(intent: Intent?) {
            if (intent == null) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            state = level * 100 / scale to (intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
        }
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = read(intent)
            }
        read(context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
        onDispose { context.unregisterReceiver(receiver) }
    }
    return state
}

@Composable
private fun BatteryRing() {
    val (level, _) = rememberBattery()
    Box(Modifier.size(66.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val line = 6.dp.toPx()
            val box = Size(size.width - line, size.height - line)
            val at = Offset(line / 2, line / 2)
            val stroke = Stroke(line, cap = StrokeCap.Round)
            drawArc(Color.White.copy(alpha = 0.28f), 135f, 270f, false, at, box, style = stroke)
            drawArc(Color.White, 135f, 2.7f * level, false, at, box, style = stroke)
        }
        AngelText("$level", color = Color.White, size = 21.sp, weight = FontWeight.SemiBold)
        AngelGlyph(
            R.drawable.angel_glyph_battery,
            Color.White,
            Modifier.align(Alignment.BottomCenter).size(15.dp),
        )
    }
}

@Composable
private fun BatteryLine(name: String) {
    val (level, plugged) = rememberBattery()
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp), Arrangement.spacedBy(6.dp)) {
        AngelText(name, color = Color.White, size = 14.sp, weight = FontWeight.SemiBold)
        AngelText(
            if (plugged) "$level %  ⚡︎" else "$level %",
            color = Color.White.copy(alpha = 0.8f),
            size = 14.sp,
        )
        Canvas(Modifier.fillMaxWidth().height(7.dp)) {
            val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
            drawRoundRect(Color.White.copy(alpha = 0.28f), cornerRadius = r)
            drawRoundRect(
                Color.White,
                size = Size((size.width * level / 100f).coerceAtLeast(size.height), size.height),
                cornerRadius = r,
            )
        }
    }
}

@Composable
private fun rememberAlarm(): Long? {
    val context = LocalContext.current
    val tick = rememberTick()
    return remember(tick) {
        context.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime
    }
}

private fun hour(context: Context, time: Long) = DateFormat.getTimeFormat(context).format(Date(time))

@Composable
private fun AlarmDisc() {
    val alarm = rememberAlarm()
    val context = LocalContext.current
    Disc {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AngelGlyph(R.drawable.angel_glyph_timer, Color.White, Modifier.size(20.dp))
            AngelText(
                alarm?.let { hour(context, it).substringBefore(' ') } ?: "–",
                color = Color.White,
                size = 15.sp,
                weight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun AlarmLine(name: String) {
    val alarm = rememberAlarm()
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp), Arrangement.spacedBy(3.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            AngelGlyph(R.drawable.angel_glyph_timer, Color.White, Modifier.size(16.dp))
            AngelText(name, color = Color.White, size = 14.sp, weight = FontWeight.SemiBold)
        }
        AngelText(
            alarm?.let { hour(context, it) } ?: stringResource(R.string.angel_widget_no_alarm),
            color = Color.White,
            size = if (alarm != null) 22.sp else 14.sp,
            weight = FontWeight.Medium,
            maxLines = 1,
        )
        if (alarm != null) {
            AngelText(
                DateUtils.formatDateTime(
                    context, alarm, DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY,
                ),
                color = Color.White.copy(alpha = 0.75f),
                size = 13.sp,
            )
        }
    }
}

@Composable
private fun DayDisc() {
    val context = LocalContext.current
    val tick = rememberTick()
    val locale = context.resources.configuration.locales[0]
    val now = remember(tick) { System.currentTimeMillis() }
    Disc {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AngelText(
                DateFormat.format("EEE", now).toString().uppercase(locale).trimEnd('.'),
                color = Color.White.copy(alpha = 0.85f),
                size = 11.sp,
                weight = FontWeight.SemiBold,
            )
            AngelText(
                DateFormat.format("d", now).toString(),
                color = Color.White,
                size = 26.sp,
                weight = FontWeight.Medium,
            )
        }
    }
}

/** How the moon is tonight. A new one was seen on the 6th of January of 2000 at 18:14. */
@Composable
private fun MoonDisc() {
    val tick = rememberTick()
    val phase =
        remember(tick / (60 * 6)) {
            val days = (System.currentTimeMillis() - 947182440000L) / 86400000.0
            ((days / 29.530588853) % 1.0).toFloat()
        }
    Disc {
        Canvas(Modifier.size(46.dp)) {
            val r = size.minDimension / 2
            drawCircle(Color.White.copy(alpha = 0.22f), r)
            // The lit part is half a disc and an ellipse that takes from it or adds to it.
            val bend = cos(phase * 2 * Math.PI).toFloat()
            val waxing = phase < 0.5f
            val lit =
                androidx.compose.ui.graphics.Path().apply {
                    val whole = androidx.compose.ui.geometry.Rect(0f, 0f, 2 * r, 2 * r)
                    arcTo(whole, -90f, if (waxing) 180f else -180f, true)
                    val wide = r * abs(bend)
                    val inner = androidx.compose.ui.geometry.Rect(r - wide, 0f, r + wide, 2 * r)
                    val back = if (waxing == bend > 0) -180f else 180f
                    arcTo(inner, 90f, back, false)
                    close()
                }
            drawPath(lit, Color.White)
        }
    }
}
