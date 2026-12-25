/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import java.io.File
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelSettings
import org.theangelos.ui.settings.AngelStyles
import org.theangelos.ui.settings.AngelTypeface

/** How the picture of a lock screen is treated. */
internal enum class LockFilter {
    NATURAL,
    MONO,
    DUOTONE,
    WASH,
}

/** How often a lock screen of several pictures changes. */
internal enum class LockTurn {
    TAP,
    LOCK,
    HOUR,
    DAY,
}

/** Everything the user can choose of a lock screen. There may be many, and one is in use. */
internal data class LockLook(
    /** `folds:` or `plain:` and a color, or `file:` and its name. */
    val paper: String,
    val font: AngelTypeface = AngelTypeface.INTER,
    val height: Int = 150,
    /** The time in one line with the date, and nothing else. */
    val mini: Boolean = false,
    val solid: Boolean = false,
    /** Of the figures. 0 follows the wallpaper. */
    val ink: Int = 0,
    /** From dark, 0, to light, 100. */
    val tone: Int = 50,
    val weight: Int = 50,
    val filter: LockFilter = LockFilter.NATURAL,
    val filterInk: Int = 0xFF5B9BF5.toInt(),
    val left: String = "torch",
    val right: String = "camera",
    val widgets: List<String> = emptyList(),
    /** What the home screen has: `pair` for the same, or `flat:`, `fade:` or `file:`. */
    val home: String = PAIR,
    val homeSoft: Boolean = false,
    /** The mode of the phone it goes with, or nothing. */
    val focus: String = "",
    /** When a paper of several pictures goes to the next one. */
    val turn: LockTurn = LockTurn.LOCK,
    /** The zero of the script the time is written in. */
    val zero: Char = '0',
    /** Of the glass of the figures, from deep, 0, to milky, 100. */
    val veil: Int = 50,
) {
    /** The color of a drawn paper, or null when it has none. */
    val paperInk: Int?
        get() =
            if (paper.substringBefore(':') in PICTURES) null
            else (paper.substringAfter(':').substringBefore('/').toLongOrNull(16) ?: 0L).toInt() or
                0xFF000000.toInt()

    fun withPaperInk(ink: Int): LockLook {
        val rest = paper.substringAfter(':')
        val tail = if ('/' in rest) "/" + rest.substringAfter('/') else ""
        return copy(paper = paper.substringBefore(':') + ":" + String.format("%06X", ink and 0xFFFFFF) + tail)
    }

    /** Next to a short clock there is room for the widgets, and under a tall one there is not. */
    val widgetsUp: Boolean
        get() = mini || height <= SHORT

    /** Null when it is the wallpaper who decides. */
    val color: Color?
        get() = if (ink == 0) null else shade(Color(ink), tone)

    fun toJson(): JSONObject =
        JSONObject()
            .put("paper", paper)
            .put("font", font.name)
            .put("height", height)
            .put("mini", mini)
            .put("solid", solid)
            .put("ink", ink)
            .put("tone", tone)
            .put("weight", weight)
            .put("filter", filter.name)
            .put("filterInk", filterInk)
            .put("left", left)
            .put("right", right)
            .put("widgets", JSONArray(widgets))
            .put("home", home)
            .put("homeSoft", homeSoft)
            .put("focus", focus)
            .put("turn", turn.name)
            .put("zero", zero.toString())
            .put("veil", veil)

    companion object {
        const val PAIR = "pair"
        /** Of the scripts that have figures of their own. */
        val ZEROS = listOf('0', '\u0660', '\u0966', '\u09E6', '\u17E0', '\u1040')
        /** Those that are not drawn with a color. */
        private val PICTURES = setOf("file", "mix", "sky")
        const val LOWEST = 78
        const val HIGHEST = 270
        private const val SHORT = 112

        fun shade(color: Color, tone: Int): Color =
            if (tone < 50) lerp(Color.Black, color, 0.25f + tone / 50f * 0.75f)
            else lerp(color, Color.White, (tone - 50) / 50f * 0.8f)

        fun fromJson(json: JSONObject): LockLook {
            val widgets = json.optJSONArray("widgets") ?: JSONArray()
            return LockLook(
                json.getString("paper"),
                AngelTypeface.entries.firstOrNull { it.name == json.optString("font") }
                    ?: AngelTypeface.INTER,
                json.optInt("height", 150).coerceIn(LOWEST, HIGHEST),
                json.optBoolean("mini"),
                json.optBoolean("solid"),
                json.optInt("ink"),
                json.optInt("tone", 50).coerceIn(0, 100),
                json.optInt("weight", 50).coerceIn(0, 100),
                LockFilter.entries.firstOrNull { it.name == json.optString("filter") }
                    ?: LockFilter.NATURAL,
                json.optInt("filterInk", 0xFF5B9BF5.toInt()),
                json.optString("left", "torch"),
                json.optString("right", "camera"),
                List(widgets.length()) { widgets.optString(it) },
                json.optString("home", PAIR),
                json.optBoolean("homeSoft"),
                json.optString("focus"),
                LockTurn.entries.firstOrNull { it.name == json.optString("turn") } ?: LockTurn.LOCK,
                json.optString("zero").firstOrNull()?.takeIf { it in ZEROS } ?: '0',
                json.optInt("veil", 50).coerceIn(0, 100),
            )
        }
    }
}

/** The collection of lock screens. */
internal object LockLooks {
    private const val KEY = "angel_locks"
    private const val TAG = "AngelLockLook"

    var all by mutableStateOf(emptyList<LockLook>())
        private set

    var index by mutableStateOf(0)
        private set

    /** The one in use. The font and the height are also in Angel Studio, which has the last word. */
    val current: LockLook
        get() = all.getOrNull(index) ?: DEFAULT

    private val DEFAULT = LockLook("folds:5B9BF5")
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        try {
            val json = JSONObject(Settings.Secure.getString(context.contentResolver, KEY) ?: return)
            val looks = json.getJSONArray("looks")
            all = List(looks.length()) { LockLook.fromJson(looks.getJSONObject(it)) }
            index = json.optInt("current").coerceIn(0, all.lastIndex.coerceAtLeast(0))
        } catch (e: JSONException) {
            Log.w(TAG, "The lock screens cannot be read", e)
        }
    }

    private fun save(context: Context) {
        val looks = JSONArray()
        for (look in all) looks.put(look.toJson())
        val json = JSONObject().put("current", index).put("looks", looks)
        Settings.Secure.putString(context.contentResolver, KEY, json.toString())
    }

    /** Adds one that is already on the phone, and it is the one in use. */
    fun add(context: Context, look: LockLook) {
        all = all + look
        index = all.lastIndex
        save(context)
    }

    /**
     * Slow. What there is becomes the first of the collection, and so does, after the others, a
     * wallpaper that was put on from another place.
     */
    fun adopt(context: Context): LockLook? {
        val isNew = all.isNotEmpty()
        if (isNew && !LockPapers.isChanged(context)) return null
        val name = LockPapers.adopt(context)
        if (isNew && name == null) return null
        LockPapers.note(context)
        val style = AngelStyles.current(context)
        return LockLook(
            paper = name ?: DEFAULT.paper,
            font = style[AngelOptions.LockFont],
            height = style[AngelOptions.LockHeight],
        )
    }

    fun put(context: Context, at: Int, look: LockLook) {
        val old = all.getOrNull(at)
        all = if (at in all.indices) all.toMutableList().also { it[at] = look } else all + look
        old?.let { sweep(context, it) }
        save(context)
    }

    fun remove(context: Context, at: Int) {
        if (all.size < 2 || at !in all.indices) return
        val gone = all[at]
        all = all.filterIndexed { n, _ -> n != at }
        if (index > at || index > all.lastIndex) index--
        sweep(context, gone)
        save(context)
    }

    /** Deletes the pictures of [gone] that no other one has. */
    private fun sweep(context: Context, gone: LockLook) {
        val used = all.flatMapTo(HashSet()) { LockPapers.filesOf(it) }
        for (file in LockPapers.filesOf(gone)) if (file !in used) LockPapers.forget(context, file)
    }

    private var turned = 0L

    /** If the one in use has several pictures, and it is time, the first one goes to the end. */
    fun turn(context: Context, why: LockTurn): Boolean {
        val look = all.getOrNull(index) ?: return false
        val files = look.paper.takeIf { it.startsWith("mix:") }?.substringAfter(':')?.split('|') ?: return false
        if (files.size < 2) return false
        val now = System.currentTimeMillis()
        val isTime =
            when (look.turn) {
                LockTurn.TAP,
                LockTurn.LOCK -> why == look.turn
                LockTurn.HOUR -> why == LockTurn.LOCK && now - turned > 3_600_000L
                LockTurn.DAY -> why == LockTurn.LOCK && now / 86_400_000L != turned / 86_400_000L
            }
        if (!isTime) return false
        turned = now
        val next = look.copy(paper = "mix:" + (files.drop(1) + files.first()).joinToString("|"))
        all = all.toMutableList().also { it[index] = next }
        save(context)
        return true
    }

    /** Puts on the one [at] that place. The wallpaper has to be changed apart, as it is slow. */
    fun wear(context: Context, at: Int) {
        index = at.coerceIn(0, all.lastIndex)
        save(context)
        val style = AngelStyles.current(context)
        val look = current
        AngelSettings.write(
            context.contentResolver,
            style.with(AngelOptions.LockFont, look.font).with(AngelOptions.LockHeight, look.height),
        )
    }
}

/** The pictures behind. All of them have the size of the screen. */
internal object LockPapers {
    private const val TAG = "AngelLockPapers"
    private const val HUNG = "angel_lock_paper"
    private const val WIDTH = 1080
    private const val HEIGHT = 2400
    private val kept = LruCache<String, Bitmap>(5)

    private fun folder(context: Context) = File(context.filesDir, "angel_locks").apply { mkdirs() }

    fun find(paper: String): Bitmap? = kept.get(paper)

    /** Slow. */
    fun load(context: Context, paper: String): Bitmap =
        kept.get(paper)
            ?: run {
                    val value = paper.substringAfter(':')
                    when (paper.substringBefore(':')) {
                        "mix" -> BitmapFactory.decodeFile(File(folder(context), value.substringBefore('|')).path)
                        "sky" -> LockArt.sky(value, WIDTH, HEIGHT)
                        EmojiPaper.KIND ->
                            EmojiPaper.of(paper)?.let { LockArt.emoji(it, color(it.hex), WIDTH, HEIGHT) }
                        "file" -> BitmapFactory.decodeFile(File(folder(context), value).path)
                        "plain" -> plain(color(value))
                        "flat" -> flat(color(value))
                        "fade" -> fade(color(value))
                        else -> folds(color(value))
                    } ?: folds(0xFF5B9BF5.toInt())
                }
                .also { kept.put(paper, it) }

    private fun color(hex: String) = (hex.toLongOrNull(16) ?: 0x5B9BF5L).toInt() or 0xFF000000.toInt()

    /** Slow. Keeps the wallpaper there is now. Null for those that move by themselves. */
    fun adopt(context: Context): String? {
        val manager = context.getSystemService(WallpaperManager::class.java) ?: return null
        return try {
            val own = manager.getDrawable(WallpaperManager.FLAG_LOCK)
            if (own == null && manager.wallpaperInfo != null) return null
            val drawable = own ?: manager.getDrawable(WallpaperManager.FLAG_SYSTEM)
            (drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap?.let { keep(context, it) }
        } catch (e: RuntimeException) {
            Log.w(TAG, "The wallpaper cannot be read", e)
            null
        }
    }

    /** Slow. Copies a picture of the user. */
    fun bring(context: Context, uri: Uri): String? =
        try {
            val source = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
            val picture =
                android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                    val least = minOf(info.size.width / WIDTH, info.size.height / HEIGHT)
                    if (least > 1) decoder.setTargetSampleSize(least)
                }
            keep(context, picture)
        } catch (e: java.io.IOException) {
            Log.w(TAG, "The picture cannot be read", e)
            null
        }

    private fun keep(context: Context, picture: Bitmap): String {
        val soft = picture.copy(Bitmap.Config.ARGB_8888, false)
        val scale = maxOf(WIDTH.toFloat() / soft.width, HEIGHT.toFloat() / soft.height)
        val whole = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val place = android.graphics.Matrix()
        place.setScale(scale, scale)
        place.postTranslate((WIDTH - soft.width * scale) / 2, (HEIGHT - soft.height * scale) / 2)
        Canvas(whole).drawBitmap(soft, place, Paint(Paint.FILTER_BITMAP_FLAG))
        val name = "${System.currentTimeMillis()}.jpg"
        File(folder(context), name).outputStream().use {
            whole.compress(Bitmap.CompressFormat.JPEG, 94, it)
        }
        return "file:$name".also { kept.put(it, whole) }
    }

    fun forget(context: Context, file: String) {
        kept.remove("file:$file")
        File(folder(context), file).delete()
    }

    /** The names of the pictures of the user that it has. */
    fun filesOf(look: LockLook): List<String> =
        listOf(look.paper, look.home).flatMap {
            when (it.substringBefore(':')) {
                "file",
                "mix" -> it.substringAfter(':').split('|')
                else -> emptyList()
            }
        }

    /** Slow. The picture of the lock screen as it is seen. */
    fun lockOf(context: Context, look: LockLook): Bitmap {
        val picture = load(context, look.paper)
        val filter = filterOf(look) ?: return picture
        return Bitmap.createBitmap(picture.width, picture.height, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawBitmap(picture, 0f, 0f, Paint().apply { colorFilter = filter })
        }
    }

    /** Slow. That of the home screen, which may be the same or another. */
    fun homeOf(context: Context, look: LockLook): Bitmap {
        val picture = if (look.home == LockLook.PAIR) lockOf(context, look) else load(context, look.home)
        if (!look.homeSoft) return picture
        val soft = CoverWallpaper.soften(picture)
        return Bitmap.createScaledBitmap(soft, WIDTH, HEIGHT, true)
    }

    private fun hung(context: Context): Int {
        val manager = context.getSystemService(WallpaperManager::class.java) ?: return -1
        val own = manager.getWallpaperId(WallpaperManager.FLAG_LOCK)
        return if (own >= 0) own else manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM)
    }

    /** Remembers which wallpaper is the one of the collection. */
    fun note(context: Context) {
        Settings.Secure.putInt(context.contentResolver, HUNG, hung(context))
    }

    /** Whether the wallpaper has been changed by another hand. */
    fun isChanged(context: Context): Boolean {
        val known = Settings.Secure.getInt(context.contentResolver, HUNG, -1)
        if (known < 0) note(context)
        return known >= 0 && known != hung(context)
    }

    /** Slow. Puts both on the phone. */
    fun hang(context: Context, look: LockLook) {
        val manager = context.getSystemService(WallpaperManager::class.java) ?: return
        val lock = lockOf(context, look)
        val both = WallpaperManager.FLAG_LOCK or WallpaperManager.FLAG_SYSTEM
        try {
            if (look.home == LockLook.PAIR && !look.homeSoft) {
                manager.setBitmap(lock, null, true, both)
            } else {
                manager.setBitmap(lock, null, true, WallpaperManager.FLAG_LOCK)
                manager.setBitmap(homeOf(context, look), null, true, WallpaperManager.FLAG_SYSTEM)
            }
            note(context)
        } catch (e: java.io.IOException) {
            Log.w(TAG, "The wallpaper cannot be set", e)
        }
    }

    fun filterOf(look: LockLook): ColorMatrixColorFilter? {
        if (look.filter == LockFilter.NATURAL) return null
        val matrix = ColorMatrix().apply { setSaturation(0f) }
        if (look.filter != LockFilter.MONO) {
            val ink = Color(look.filterInk)
            // Two inks go from almost black to the color. A wash only leans towards it.
            val low = if (look.filter == LockFilter.DUOTONE) 0.10f else 0.32f
            val high = if (look.filter == LockFilter.DUOTONE) 1.25f else 0.72f
            fun row(c: Float) = floatArrayOf(c * high, 0f, 0f, 0f, c * low * 255)
            val tint = ColorMatrix(FloatArray(20).also { m ->
                row(ink.red).copyInto(m, 0)
                m[6] = ink.green * high
                m[9] = ink.green * low * 255
                m[12] = ink.blue * high
                m[14] = ink.blue * low * 255
                m[18] = 1f
            })
            matrix.postConcat(tint)
        }
        return ColorMatrixColorFilter(matrix)
    }

    private fun mix(color: Int, tone: Int) = LockLook.shade(Color(color), tone).toArgb()

    private fun flat(color: Int) =
        Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

    private fun fade(color: Int): Bitmap {
        val picture = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.DITHER_FLAG)
        paint.shader =
            LinearGradient(
                0f, 0f, 0f, HEIGHT.toFloat(), mix(color, 82), mix(color, 34), Shader.TileMode.CLAMP,
            )
        Canvas(picture).drawPaint(paint)
        return picture
    }

    private fun plain(color: Int): Bitmap {
        val picture = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.DITHER_FLAG)
        paint.shader =
            LinearGradient(
                0f, 0f, WIDTH * 0.4f, HEIGHT.toFloat(),
                intArrayOf(mix(color, 66), mix(color, 50), mix(color, 30)), null,
                Shader.TileMode.CLAMP,
            )
        Canvas(picture).drawPaint(paint)
        return picture
    }

    /** Sheets of silk, one over the other, with light on their edges. */
    private fun folds(color: Int): Bitmap {
        val picture = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        val w = WIDTH.toFloat()
        val h = HEIGHT.toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        paint.shader =
            LinearGradient(0f, 0f, w, h * 0.5f, mix(color, 74), mix(color, 26), Shader.TileMode.CLAMP)
        canvas.drawPaint(paint)
        val edge =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3.5f
            }
        // Where each sheet enters on the left and leaves on the right, and how much it bends.
        val sheets =
            arrayOf(
                floatArrayOf(0.16f, 0.30f, -0.12f, 0.20f, 20f, 58f),
                floatArrayOf(0.44f, 0.24f, 0.10f, -0.05f, 60f, 22f),
                floatArrayOf(0.41f, 0.52f, -0.10f, 0.12f, 34f, 70f),
                floatArrayOf(0.78f, 0.46f, -0.16f, 0.16f, 64f, 30f),
                floatArrayOf(1.06f, 0.55f, -0.24f, 0.10f, 44f, 16f),
            )
        for (s in sheets) {
            val line =
                Path().apply {
                    moveTo(-8f, h * s[0])
                    cubicTo(w * 0.34f, h * (s[0] + s[2]), w * 0.62f, h * (s[1] + s[3]), w + 8f, h * s[1])
                }
            val sheet =
                Path(line).apply {
                    lineTo(w + 8f, h + 8f)
                    lineTo(-8f, h + 8f)
                    close()
                }
            val high = h * minOf(s[0], s[1])
            paint.shader =
                LinearGradient(
                    0f, high, w * 0.75f, high + h * 0.55f,
                    mix(color, s[4].roundToInt()), mix(color, s[5].roundToInt()),
                    Shader.TileMode.CLAMP,
                )
            paint.setShadowLayer(70f, 0f, -26f, 0x59000000)
            canvas.drawPath(sheet, paint)
            paint.clearShadowLayer()
            edge.shader =
                LinearGradient(
                    0f, 0f, w, 0f,
                    intArrayOf(mix(color, 96), mix(color, 62), mix(color, 100)), null,
                    Shader.TileMode.CLAMP,
                )
            canvas.drawPath(line, edge)
        }
        return picture
    }
}
