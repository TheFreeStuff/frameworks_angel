/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.util.Log
import androidx.compose.ui.graphics.toArgb
import kotlin.math.max
import kotlin.math.roundToInt

/** The wallpaper of the lock screen, sharp for the sheet and out of focus for its glass. */
internal class CoverWallpaper(val sharp: Bitmap, val soft: Bitmap) {
    /** Carries [bitmap] to where the system shows it on a screen of this size. */
    fun matrix(bitmap: Bitmap, width: Int, height: Int): Matrix {
        // The system shows it a little larger, to have room to zoom out.
        val scale = max(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height) * ZOOM
        return Matrix().apply {
            setScale(scale, scale)
            postTranslate((width - bitmap.width * scale) / 2, (height - bitmap.height * scale) / 2)
        }
    }

    companion object {
        private const val ZOOM = 1.1f
        private const val SOFT_WIDTH = 108

        /** Slow: not for the main thread. Null for the wallpapers that move by themselves. */
        fun load(context: Context, width: Int): CoverWallpaper? {
            val manager = context.getSystemService(WallpaperManager::class.java) ?: return null
            return try {
                val own = manager.getDrawable(WallpaperManager.FLAG_LOCK)
                if (own == null && manager.wallpaperInfo != null) return null
                val picture =
                    ((own ?: manager.getDrawable(WallpaperManager.FLAG_SYSTEM)) as? BitmapDrawable)
                        ?.bitmap ?: return null
                val scale = (width.toFloat() / picture.width).coerceAtMost(1f)
                val sharp =
                    Bitmap.createScaledBitmap(
                        picture.copy(Bitmap.Config.ARGB_8888, false),
                        (picture.width * scale).roundToInt(),
                        (picture.height * scale).roundToInt(),
                        true,
                    )
                CoverWallpaper(sharp, soften(sharp))
            } catch (e: RuntimeException) {
                Log.w("AngelCover", "The wallpaper cannot be read", e)
                null
            }
        }

        /** The colors of the cover of a song, with nothing that can be told apart. */
        fun ofArt(cover: Bitmap): CoverWallpaper {
            val own = if (cover.config == Bitmap.Config.HARDWARE) cover.copy(Bitmap.Config.ARGB_8888, false) else cover
            // By halves until there are only spots.
            var small = own
            while (small.width > 24) {
                small = Bitmap.createScaledBitmap(small, small.width / 2, (small.height / 2).coerceAtLeast(1), true)
            }
            small = Bitmap.createScaledBitmap(small, 7, 7, true)
            val spots = soften(Bitmap.createScaledBitmap(small, SOFT_WIDTH, SOFT_WIDTH, true), SPOTS)
            val pixels = IntArray(spots.width * spots.height)
            spots.getPixels(pixels, 0, spots.width, 0, 0, spots.width, spots.height)
            for (i in pixels.indices) {
                val p = pixels[i]
                // A bit darker, so that the words are read over a white cover too.
                pixels[i] = Color.rgb(Color.red(p) * 7 / 10, Color.green(p) * 7 / 10, Color.blue(p) * 7 / 10)
            }
            val soft = Bitmap.createBitmap(pixels, spots.width, spots.height, Bitmap.Config.ARGB_8888)
            return CoverWallpaper(soft, soft)
        }

        fun soften(sharp: Bitmap, times: Int = SOFT): Bitmap {
            var small = sharp
            // By halves, so that every pixel counts.
            while (small.width > SOFT_WIDTH * 2) {
                small = Bitmap.createScaledBitmap(small, small.width / 2, small.height / 2, true)
            }
            val h = small.height * SOFT_WIDTH / small.width
            small = Bitmap.createScaledBitmap(small, SOFT_WIDTH, h, true)
            val pixels = IntArray(SOFT_WIDTH * h)
            small.getPixels(pixels, 0, SOFT_WIDTH, 0, 0, SOFT_WIDTH, h)
            repeat(times) {
                smear(pixels, SOFT_WIDTH, h, 1, SOFT_WIDTH)
                smear(pixels, h, SOFT_WIDTH, SOFT_WIDTH, 1)
            }
            return Bitmap.createBitmap(pixels, SOFT_WIDTH, h, Bitmap.Config.ARGB_8888)
        }

        private fun smear(pixels: IntArray, length: Int, lines: Int, step: Int, stride: Int) {
            val line = IntArray(length)
            for (n in 0 until lines) {
                for (i in 0 until length) line[i] = pixels[n * stride + i * step]
                for (i in 0 until length) {
                    var r = 0
                    var g = 0
                    var b = 0
                    for (k in -REACH..REACH) {
                        val p = line[(i + k).coerceIn(0, length - 1)]
                        r += Color.red(p)
                        g += Color.green(p)
                        b += Color.blue(p)
                    }
                    val total = REACH * 2 + 1
                    pixels[n * stride + i * step] = Color.rgb(r / total, g / total, b / total)
                }
            }
        }

        private const val REACH = 1

        /** Out of focus, but what is behind is still told apart. */
        private const val SOFT = 5

        /** With nothing left of what it was. */
        private const val SPOTS = 14
    }
}

/**
 * Frosted glass over the wallpaper. It reads the picture that is already out of focus instead of
 * asking the GPU for a blur, so a screen full of it costs the same as a screen full of colors.
 */
internal class CoverGlass(private val density: Float) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val veil = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = density
        }
    private val box = RectF()
    private var rimHeight = 0f

    /** A picture out of focus, laid where it is on the screen. */
    private class Layer {
        private var source: Bitmap? = null
        private var base = Matrix()
        private val local = Matrix()
        private var shader: BitmapShader? = null

        fun at(bitmap: Bitmap, left: Float, top: Float, fit: () -> Matrix): BitmapShader {
            if (source !== bitmap) {
                source = bitmap
                base = fit()
                shader =
                    BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                        filterMode = BitmapShader.FILTER_MODE_LINEAR
                    }
            }
            local.set(base)
            local.postTranslate(-left, -top)
            return shader!!.apply { setLocalMatrix(local) }
        }
    }

    private val wall = Layer()
    private val behind = Layer()
    private val art = Layer()

    /** Runs [draw] once for each thing that is seen through the glass now. */
    private inline fun through(scene: CoverScene, left: Float, top: Float, draw: () -> Unit): Boolean {
        val screen = scene.screen
        var any = false
        if (scene.veil < 1f && scene.behind != null) {
            val soft = scene.behind.soft
            fill.shader =
                behind.at(soft, left, top) {
                    Matrix().apply {
                        setScale(
                            screen.width.toFloat() / soft.width,
                            screen.height.toFloat() / soft.height,
                        )
                    }
                }
            fill.alpha = 255
            draw()
            any = true
        }
        if (scene.veil > 0f && scene.wallpaper != null) {
            val paper = scene.wallpaper
            fill.shader =
                wall.at(paper.soft, left, top) {
                    paper.matrix(paper.soft, screen.width, screen.height)
                }
            fill.alpha = if (any) (scene.veil * 255).toInt() else 255
            draw()
            any = true
        }
        if (scene.shade > 0f && scene.art != null) {
            val soft = scene.art.soft
            fill.shader = art.at(soft, left, top) { scene.art.matrix(soft, screen.width, screen.height) }
            fill.alpha = (scene.shade * 255).toInt()
            draw()
            any = true
        }
        return any
    }

    /** Only what is behind everything while the cover of a song is there, over the whole screen. */
    fun drawArt(canvas: Canvas, scene: CoverScene) {
        val soft = scene.art?.soft ?: return
        if (scene.shade <= 0f) return
        fill.colorFilter = null
        fill.shader = art.at(soft, 0f, 0f) { scene.art.matrix(soft, scene.screen.width, scene.screen.height) }
        fill.alpha = (scene.shade * 255).toInt()
        canvas.drawRect(0f, 0f, scene.screen.width.toFloat(), scene.screen.height.toFloat(), fill)
    }

    /** [left] and [top] are where the canvas starts on the screen. */
    fun draw(
        canvas: Canvas,
        scene: CoverScene,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        radius: Float,
        tint: Int = 0x24FFFFFF,
    ) {
        box.set(0f, 0f, width, height)
        fill.colorFilter = null
        if (!through(scene, left, top) { canvas.drawRoundRect(box, radius, radius, fill) }) {
            // For the moment that it takes to know what is behind.
            veil.color = 0x4D7C8494
            canvas.drawRoundRect(box, radius, radius, veil)
        }
        veil.color = tint
        canvas.drawRoundRect(box, radius, radius, veil)
        if (rimHeight != height) {
            rimHeight = height
            rim.shader =
                LinearGradient(
                    0f,
                    0f,
                    width,
                    height,
                    intArrayOf(0x80FFFFFF.toInt(), 0x1FFFFFFF, 0x1FFFFFFF, 0x66FFFFFF),
                    floatArrayOf(0f, 0.32f, 0.68f, 1f),
                    Shader.TileMode.CLAMP,
                )
        }
        // What fills the screen has no edge to light.
        if (radius == 0f) return
        val half = density / 2
        box.inset(half, half)
        canvas.drawRoundRect(box, radius - half, radius - half, rim)
    }

    /**
     * The figures of the clock: the wallpaper seen through a milky lens with a lit edge. They are the
     * line of a pen of [pen] pixels, or whole outlines if that is 0.
     */
    fun drawFigures(
        canvas: Canvas,
        scene: CoverScene,
        left: Float,
        top: Float,
        figures: Path,
        height: Float,
        pen: Float,
        tint: androidx.compose.ui.graphics.Color?,
        round: Boolean = false,
        stained: ColorMatrixColorFilter? = null,
    ) {
        val cap = if (round) Paint.Cap.ROUND else Paint.Cap.BUTT
        for (paint in arrayOf(fill, veil, edge)) paint.strokeCap = cap
        if (tint != null) {
            veil.color = tint.toArgb()
            write(canvas, figures, veil, pen)
            return
        }
        if (edgeHeight != height) {
            edgeHeight = height
            edge.shader =
                LinearGradient(
                    0f,
                    0f,
                    height * 0.35f,
                    height,
                    intArrayOf(0xF2FFFFFF.toInt(), 0x59FFFFFF, 0xB3FFFFFF.toInt()),
                    null,
                    Shader.TileMode.CLAMP,
                )
        }
        fill.colorFilter = stained ?: MILK
        val drawn =
            through(scene, left, top) {
                write(canvas, figures, fill, pen)
                if (pen > 0f) {
                    // Light all over, and the same glass again on top of everything but the edge. A
                    // pen that crosses its own line leaves no trace this way.
                    write(canvas, figures, edge, pen)
                    write(canvas, figures, fill, pen - density * 2)
                } else {
                    write(canvas, figures, edge, density)
                }
            }
        if (!drawn) {
            veil.color = 0x8CFFFFFF.toInt()
            write(canvas, figures, veil, pen)
        }
    }

    private fun write(canvas: Canvas, figures: Path, paint: Paint, width: Float) {
        paint.style = if (width > 0f) Paint.Style.STROKE else Paint.Style.FILL
        paint.strokeWidth = width
        paint.strokeJoin = Paint.Join.ROUND
        canvas.drawPath(figures, paint)
        paint.style = Paint.Style.FILL
    }

    private var edgeHeight = 0f
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG)

    private companion object {
        val MILK =
            ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        0.46f, 0f, 0f, 0f, 140f,
                        0f, 0.46f, 0f, 0f, 140f,
                        0f, 0f, 0.46f, 0f, 140f,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
            )
    }
}

/** Everything the glass may have behind. [veil] is how much of it is the wallpaper. */
internal class CoverScene(
    val screen: ScreenSize,
    val wallpaper: CoverWallpaper?,
    val behind: CoverBehind?,
    val veil: Float,
    /** The cover of what sounds, when it takes the place of the wallpaper, and how much it does. */
    val art: CoverWallpaper? = null,
    val shade: Float = 0f,
)

internal data class ScreenSize(val width: Int, val height: Int)
