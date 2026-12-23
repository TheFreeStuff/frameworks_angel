/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.graphics.Path
import kotlin.math.min

/**
 * Figures that grow taller without getting any thicker, which no font can do by scaling. Each is the
 * line a pen of constant width follows inside a box of [w] by [h].
 */
internal object AngelNumerals {
    /** Rounder than a circle. */
    private const val BOWL = 0.6f

    fun path(digit: Char, w: Float, h: Float): Path = Pen(w, h).apply { draw(digit) }.path

    private class Pen(private val w: Float, private val h: Float) {
        val path = Path()
        private var x = 0f
        private var y = 0f

        private fun move(toX: Float, toY: Float) {
            path.moveTo(toX, toY)
            x = toX
            y = toY
        }

        private fun line(toX: Float, toY: Float) {
            path.lineTo(toX, toY)
            x = toX
            y = toY
        }

        private fun curve(ax: Float, ay: Float, bx: Float, by: Float, toX: Float, toY: Float) {
            path.cubicTo(ax, ay, bx, by, toX, toY)
            x = toX
            y = toY
        }

        /** A quarter of a bowl that leaves upright and arrives lying down. */
        private fun up(toX: Float, toY: Float) =
            curve(x, y + (toY - y) * BOWL, toX + (x - toX) * (1 - BOWL), toY, toX, toY)

        /** A quarter of a bowl that leaves lying down and arrives upright. */
        private fun side(toX: Float, toY: Float) =
            curve(x + (toX - x) * BOWL, y, toX, toY + (y - toY) * (1 - BOWL), toX, toY)

        /** A closed ring between two heights. */
        private fun ring(left: Float, right: Float, top: Float, bottom: Float, r: Float) {
            val c = (left + right) / 2
            move(left, top + r)
            up(c, top)
            side(right, top + r)
            line(right, bottom - r)
            up(c, bottom)
            side(left, bottom - r)
            path.close()
        }

        fun draw(digit: Char) {
            val r = min(w * 0.56f, h * 0.30f)
            val c = w / 2
            when (digit) {
                '0' -> ring(0f, w, 0f, h, r)
                '1' -> {
                    move(w * 0.62f, h)
                    line(w * 0.62f, 0f)
                    line(w * 0.22f, min(w * 0.36f, h * 0.2f))
                }
                '2' -> {
                    move(0f, r)
                    up(c, 0f)
                    side(w, r)
                    curve(w, r + h * 0.2f, w * 0.7f, h * 0.5f, 0f, h)
                    line(w * 1.04f, h)
                }
                '3' -> {
                    val m = h * 0.475f
                    val a = min(r, m * 0.52f)
                    val b = min(r, (h - m) * 0.52f)
                    move(w * 0.02f, a)
                    up(c, 0f)
                    side(w * 0.96f, a)
                    line(w * 0.96f, m - a)
                    up(c * 0.95f, m)
                    line(w * 0.34f, m)
                    move(c * 0.95f, m)
                    side(w, m + b)
                    line(w, h - b)
                    up(c, h)
                    side(0f, h - b)
                }
                '4' -> {
                    val bar = h - min(h * 0.27f, w * 0.62f)
                    move(w * 0.76f, h)
                    line(w * 0.76f, 0f)
                    line(-w * 0.02f, bar)
                    line(w * 1.06f, bar)
                }
                '5' -> {
                    val m = h * 0.4f
                    val b = min(r, (h - m) * 0.5f)
                    move(w * 0.94f, 0f)
                    line(w * 0.1f, 0f)
                    line(w * 0.04f, m + b * 0.45f)
                    curve(w * 0.16f, m + b * 0.08f, w * 0.3f, m, c, m)
                    side(w, m + b)
                    line(w, h - b)
                    up(c, h)
                    side(0f, h - b * 0.85f)
                }
                '6',
                '9' -> {
                    val m = h * 0.38f
                    val b = min(r, (h - m) * 0.5f)
                    move(w * 0.97f, r * 0.92f)
                    curve(w * 0.94f, r * 0.35f, w * 0.78f, 0f, c, 0f)
                    side(0f, r * 1.1f)
                    line(0f, h - b)
                    up(c, h)
                    side(w, h - b)
                    line(w, m + b)
                    up(c, m)
                    side(0f, m + b)
                    if (digit == '9') {
                        path.transform(
                            android.graphics.Matrix().apply { setRotate(180f, w / 2, h / 2) }
                        )
                    }
                }
                '7' -> {
                    move(0f, 0f)
                    line(w, 0f)
                    curve(w * 0.62f, h * 0.34f, w * 0.34f, h * 0.64f, w * 0.3f, h)
                }
                '8' -> {
                    val m = h * 0.47f
                    ring(w * 0.05f, w * 0.95f, 0f, m, min(r, m * 0.5f))
                    ring(0f, w, m, h, min(r, (h - m) * 0.5f))
                }
            }
        }
    }
}
