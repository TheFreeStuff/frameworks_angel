/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.graphics.toArgb
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** How the emojis of a wallpaper are laid out. */
internal enum class EmojiLayout {
    SMALL,
    MEDIUM,
    LARGE,
    RINGS,
    SPIRAL,
}

/** What an `emoji:` paper says: a color, a layout and up to six emojis. */
internal class EmojiPaper(val hex: String, val layout: EmojiLayout, val signs: List<String>) {
    override fun toString() = "$KIND:$hex/${layout.ordinal}/${signs.joinToString(" ")}"

    companion object {
        const val KIND = "emoji"
        const val MOST = 6

        fun of(paper: String): EmojiPaper? {
            if (!paper.startsWith("$KIND:")) return null
            val parts = paper.substringAfter(':').split('/', limit = 3)
            if (parts.size < 3) return null
            return EmojiPaper(
                parts[0],
                EmojiLayout.entries.getOrElse(parts[1].toIntOrNull() ?: 0) { EmojiLayout.MEDIUM },
                parts[2].split(' ').filter { it.isNotEmpty() }.take(MOST),
            )
        }
    }
}

/** The wallpapers that are drawn instead of being pictures. All of it is slow. */
internal object LockArt {
    fun emoji(paper: EmojiPaper, color: Int, width: Int, height: Int): Bitmap {
        val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        val ground = Paint(Paint.DITHER_FLAG)
        val ink = androidx.compose.ui.graphics.Color(color)
        ground.shader =
            LinearGradient(
                0f, 0f, 0f, height.toFloat(), LockLook.shade(ink, 58).toArgb(), LockLook.shade(ink, 42).toArgb(),
                Shader.TileMode.CLAMP,
            )
        canvas.drawPaint(ground)
        val signs = paper.signs.ifEmpty { listOf("🙂") }
        val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        fun put(n: Int, x: Float, y: Float, size: Float, turn: Float = 0f) {
            pen.textSize = size
            canvas.save()
            canvas.rotate(turn, x, y)
            canvas.drawText(signs[Math.floorMod(n, signs.size)], x, y - (pen.ascent() + pen.descent()) / 2, pen)
            canvas.restore()
        }
        when (paper.layout) {
            EmojiLayout.SMALL,
            EmojiLayout.MEDIUM,
            EmojiLayout.LARGE -> {
                val across = arrayOf(8, 5, 3)[paper.layout.ordinal]
                val step = width / across.toFloat()
                val rows = (height / step).toInt() + 2
                for (row in 0 until rows) {
                    // Every other row is moved half a place, so the last one is cut in two.
                    val shift = if (row % 2 == 0) 0.5f else 0f
                    for (n in 0..across) {
                        put(n + row * (if (signs.size > 2) 2 else 1), (n + shift) * step, row * step, step * 0.68f)
                    }
                }
            }
            EmojiLayout.RINGS -> {
                val x = width / 2f
                val y = height * 0.56f
                put(0, x, y, width * 0.2f)
                for (ring in 1..9) {
                    val r = width * 0.185f * ring
                    val count = 7 * ring
                    for (n in 0 until count) {
                        val a = 2 * PI * n / count + ring * 0.4
                        put(ring, x + (r * cos(a)).toFloat(), y + (r * sin(a)).toFloat(), width * 0.125f, (a * 180 / PI).toFloat() + 90f)
                    }
                }
            }
            EmojiLayout.SPIRAL -> {
                val x = width / 2f
                val y = height * 0.56f
                var a = 0.9
                var n = 0
                while (true) {
                    val r = width * 0.034 * a
                    if (r > height * 0.72) break
                    val size = (width * (0.07 + 0.0024 * a)).toFloat().coerceAtMost(width * 0.17f)
                    put(n++, x + (r * cos(a)).toFloat(), y + (r * sin(a)).toFloat(), size, (a * 180 / PI).toFloat() + 90f)
                    a += size * 1.08 / hypot(r, width * 0.034)
                }
            }
        }
        return picture
    }

    /** The Moon or the Earth over the stars, with no photograph in them. */
    fun sky(name: String, width: Int, height: Int): Bitmap {
        val w = width / 2
        val h = height / 2
        val pixels = IntArray(w * h)
        val moon = name == "moon"
        val r = w * if (moon) 0.40f else 0.72f
        val cx = w * 0.5f
        val cy = h * if (moon) 0.56f else 0.80f
        // Towards the sun, which is on one side and a little in front.
        val lx = -0.62f
        val ly = -0.52f
        val lz = 0.59f
        for (y in 0 until h) {
            for (x in 0 until w) {
                val px = (x + 0.5f - cx) / r
                val py = (y + 0.5f - cy) / r
                val d = px * px + py * py
                val at = y * w + x
                if (d >= 1f) {
                    pixels[at] = if (moon) SPACE else air(sqrt(d), px, py, lx, ly)
                    continue
                }
                val pz = sqrt(1f - d)
                val edge = ((1f - sqrt(d)) * r).coerceIn(0f, 1f)
                pixels[at] =
                    if (moon) moon(px, py, pz, lx, ly, lz, edge) else earth(px, py, pz, lx, ly, lz)
            }
        }
        val picture = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
        val whole = Bitmap.createScaledBitmap(picture, width, height, true)
        val canvas = Canvas(whole)
        val chance = Random(27)
        val star = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(260) {
            val x = chance.nextFloat() * width
            val y = chance.nextFloat() * height
            val size = 0.7f + chance.nextFloat().pow(5) * 2.6f
            star.color = Color.argb(60 + chance.nextInt(170), 255, 250, 240)
            if (hypot(x - cx * 2, y - cy * 2) > r * 2.12f) canvas.drawCircle(x, y, size, star)
        }
        return whole
    }

    private const val SPACE = 0xFF020306.toInt()

    private fun moon(x: Float, y: Float, z: Float, lx: Float, ly: Float, lz: Float, edge: Float): Int {
        val e = 0.012f
        fun high(a: Float, b: Float, c: Float) = 0.5f * cloud(a * 5f, b * 5f, c * 5f, 5) - 0.9f * craters(a, b, c)
        val here = high(x, y, z)
        // The ground leans where the height changes, and that is what the light shows.
        val gx = (high(x + e, y, z) - here) / e
        val gy = (high(x, y + e, z) - here) / e
        val nx = x - gx * 0.10f
        val ny = y - gy * 0.10f
        val light = ((nx * lx + ny * ly + z * lz) / sqrt(nx * nx + ny * ny + z * z)).coerceAtLeast(0f)
        val sea = smooth(0.50f, 0.62f, cloud(x * 1.7f + 4f, y * 1.7f, z * 1.7f, 4))
        val tone = (0.80f - 0.36f * sea + 0.16f * (here - 0.2f)) * (0.012f + 1.12f * light.pow(0.85f)) * edge
        return rgb(tone, tone * 0.985f, tone * 0.955f)
    }

    private fun earth(x: Float, y: Float, z: Float, lx: Float, ly: Float, lz: Float): Int {
        val light = (x * lx + y * ly + z * lz)
        val day = smooth(-0.10f, 0.45f, light) * (0.25f + 0.85f * light.coerceAtLeast(0f))
        val form = cloud(x * 1.55f + 7.3f, y * 1.55f + 1.1f, z * 1.55f, 6)
        val land = smooth(0.515f, 0.535f, form)
        val dry = smooth(0.42f, 0.60f, cloud(x * 2.6f, y * 2.6f + 9f, z * 2.6f, 4))
        val ice = smooth(0.80f, 0.92f, abs(y) + 0.14f * form)
        var red = mix(0.015f, mix(0.10f, 0.46f, dry), land)
        var green = mix(0.085f, mix(0.22f, 0.36f, dry), land)
        var blue = mix(0.26f, mix(0.08f, 0.20f, dry), land)
        red = mix(red, 0.90f, ice)
        green = mix(green, 0.93f, ice)
        blue = mix(blue, 0.96f, ice)
        // The clouds go round with the wind, so they are longer than they are tall.
        val bent = 0.6f * cloud(x * 2f, y * 2f, z * 2f, 3)
        val white = smooth(0.50f, 0.74f, cloud(x * 2.3f + bent, y * 5.2f + bent, z * 2.3f + 3f, 6)) * 0.92f
        red = mix(red, 0.96f, white)
        green = mix(green, 0.97f, white)
        blue = mix(blue, 1f, white)
        // The sun on the water.
        val shine = (1f - land) * (1f - white) * max0(x * -0.36f + y * -0.30f + z * 0.88f).pow(40) * 0.35f
        // Seen from the side there is more air.
        val haze = (1f - z).pow(3) * 0.75f * day
        return rgb(
            red * day + shine + 0.32f * haze,
            green * day + shine + 0.60f * haze,
            blue * day + shine + 1.0f * haze + 0.004f,
        )
    }

    private fun air(d: Float, x: Float, y: Float, lx: Float, ly: Float): Int {
        val side = smooth(-0.55f, 0.9f, (x * lx + y * ly) / d + 0.15f)
        val glow = exp(-(d - 1f) * 42f) * side
        return rgb(0.008f + 0.30f * glow, 0.012f + 0.58f * glow, 0.024f + 1.0f * glow)
    }

    private fun max0(v: Float) = if (v > 0f) v else 0f

    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

    private fun smooth(a: Float, b: Float, v: Float): Float {
        val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3 - 2 * t)
    }

    private fun rgb(r: Float, g: Float, b: Float): Int {
        fun part(v: Float) = (v.coerceIn(0f, 1f).pow(1 / 1.25f) * 255).toInt()
        return Color.rgb(part(r), part(g), part(b))
    }

    /** Holes with a raised edge, in three sizes. */
    private fun craters(x: Float, y: Float, z: Float): Float {
        var all = 0f
        var size = 3.2f
        var deep = 0.05f
        repeat(3) {
            val ix = floor(x * size).toInt()
            val iy = floor(y * size).toInt()
            val iz = floor(z * size).toInt()
            var near = 9f
            for (a in ix - 1..ix + 1) for (b in iy - 1..iy + 1) for (c in iz - 1..iz + 1) {
                val dx = a + hash(a, b, c) - x * size
                val dy = b + hash(b, c, a + 7) - y * size
                val dz = c + hash(c, a, b + 13) - z * size
                val d = dx * dx + dy * dy + dz * dz
                if (d < near) near = d
            }
            val d = sqrt(near)
            all += deep * (1f - smooth(0.12f, 0.30f, d)) - deep * 0.5f * smooth(0.18f, 0.30f, d) * (1f - smooth(0.30f, 0.44f, d))
            size *= 2.3f
            deep *= 0.5f
        }
        return all
    }

    private fun cloud(x: Float, y: Float, z: Float, octaves: Int): Float {
        var sum = 0f
        var weight = 0.5f
        var whole = 0f
        var f = 1f
        repeat(octaves) {
            sum += weight * noise(x * f, y * f, z * f)
            whole += weight
            weight *= 0.5f
            f *= 2.03f
        }
        return sum / whole
    }

    private fun noise(x: Float, y: Float, z: Float): Float {
        val ix = floor(x).toInt()
        val iy = floor(y).toInt()
        val iz = floor(z).toInt()
        val u = (x - ix).let { it * it * (3 - 2 * it) }
        val v = (y - iy).let { it * it * (3 - 2 * it) }
        val w = (z - iz).let { it * it * (3 - 2 * it) }
        fun line(b: Int, c: Int) = mix(hash(ix, b, c), hash(ix + 1, b, c), u)
        return mix(
            mix(line(iy, iz), line(iy + 1, iz), v),
            mix(line(iy, iz + 1), line(iy + 1, iz + 1), v),
            w,
        )
    }

    private fun hash(a: Int, b: Int, c: Int): Float {
        var n = a * 374761393 + b * 668265263 + c * 1274126177
        n = (n xor (n ushr 13)) * 1274126177
        return ((n xor (n ushr 16)) and 0xFFFF) / 65535f
    }
}
