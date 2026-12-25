/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.view.View

/** What was on the screen when the cover began to come down, sharp and out of focus. */
internal class CoverBehind(val sharp: Bitmap, val soft: Bitmap)

/**
 * The pane of clear glass on which the cover travels. Whatever is behind stays where it is and is
 * seen through it; only the lip of the glass, all along its edge, bends it. A window cannot read
 * what other windows draw, so the lip works on a picture taken when the gesture starts, while the
 * rest of the pane is a real hole.
 */
@SuppressLint("ViewConstructor")
internal class AngelPane(context: Context) : View(context) {
    private val density = context.resources.displayMetrics.density
    private val radius = 35 * density
    private val depth = 44 * density
    private val lens = RuntimeShader(LIP)
    private val side = depth
    private val glass = Paint().apply { shader = lens }
    private val picture = Paint(Paint.FILTER_BITMAP_FLAG)
    private val shade = Paint()
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val place = Matrix()
    private var wallShader: BitmapShader? = null
    private var behindShader: BitmapShader? = null

    var wallpaper: CoverWallpaper? = null
        set(value) {
            field = value
            dress()
        }

    var behind: CoverBehind? = null
        set(value) {
            field = value
            dress()
        }

    /** Where the pane ends. */
    var edge = 0f
        set(value) {
            if (field != value) invalidate()
            field = value
        }

    /** How much of the wallpaper has already taken the place of what was behind. */
    var veil = 0f
        set(value) {
            if (field != value) invalidate()
            field = value
        }

    /** The wallpaper is already there, drawn by the system, as on the lock screen. */
    var overWallpaper = false
        set(value) {
            if (field != value) invalidate()
            field = value
        }

    /** How visible the home bar that travels with the pane is. */
    val barAlpha: Float
        get() =
            when {
                edge >= height - 0.5f -> 0f
                overWallpaper -> 1f
                else -> veil
            }

    /** How much of the status bar is still seen through the glass, and how tall it is. */
    var barSeen = 1f
        set(value) {
            if (field != value) invalidate()
            field = value
        }

    var barHeight = 0f

    /** What was behind comes closer as it vanishes. */
    var opening = false

    private fun dress() {
        if (width > 0) {
            wallShader =
                wallpaper?.let {
                    shaderOf(it.sharp).apply { setLocalMatrix(it.matrix(it.sharp, width, height)) }
                }
            behindShader = behind?.let { shaderOf(it.sharp).apply { setLocalMatrix(fit(it.sharp)) } }
        }
        invalidate()
    }

    private fun shaderOf(bitmap: Bitmap) =
        BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            filterMode = BitmapShader.FILTER_MODE_LINEAR
        }

    private fun fit(bitmap: Bitmap) =
        Matrix().apply {
            setScale(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height)
        }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = dress()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val moved = edge < h - 0.5f
        val open = (edge / h).coerceIn(0f, 1f)
        val wall = if (overWallpaper) 1f else veil
        if (!overWallpaper && veil > 0f) drawBackground(canvas, w, h)
        if (edge <= 0f) return

        // What is outside stays as bright as it was. The glass darkens what is seen through it, much
        // more while that is the home screen or an app than once it is the wallpaper.
        val inside = DARK * (1f - wall) + INSIDE * ((1f - open) * 8f).coerceAtMost(1f) * wall
        shade.color = Color.BLACK
        if (!moved) {
            if (inside > 0f) {
                shade.alpha = (inside * 255).toInt()
                canvas.drawRect(0f, 0f, w, h, shade)
            }
            return
        }

        val reach = (radius * REACH).coerceAtLeast(depth)
        val top = (edge - reach).coerceAtLeast(0f)
        shade.alpha = (inside * 255).toInt()
        canvas.drawRect(side, 0f, w - side, top, shade)

        val first = behindShader ?: wallShader
        val second = wallShader ?: behindShader
        val sees = if (wall >= 1f) wallShader != null else behindShader != null
        if (first != null && second != null) {
            lens.setInputShader("behind", first)
            lens.setInputShader("wall", second)
        } else {
            val none = android.graphics.LinearGradient(0f, 0f, 1f, 0f, 0, 0, Shader.TileMode.CLAMP)
            lens.setInputShader("behind", none)
            lens.setInputShader("wall", none)
        }
        lens.setFloatUniform("size", w, edge)
        lens.setFloatUniform("radius", radius)
        lens.setFloatUniform("depth", depth)
        lens.setFloatUniform("bend", 58 * density)
        lens.setFloatUniform("mixed", wall)
        lens.setFloatUniform("bar", barHeight)
        lens.setFloatUniform("bare", 1f - barSeen)
        lens.setFloatUniform("island", 42 * density)
        lens.setFloatUniform("inside", inside)
        lens.setFloatUniform("sees", if (sees) 1f else 0f)
        // Assigned again because a paint keeps the values it had when it got the shader.
        glass.shader = lens
        canvas.drawRect(0f, top, w, edge, glass)
        canvas.drawRect(0f, 0f, side, top, glass)
        canvas.drawRect(w - side, 0f, w, top, glass)

        // The home bar belongs to the cover once the cover is in place, and leaves with it.
        if (barAlpha > 0f) {
            line.alpha = (barAlpha * 255).toInt()
            val half = 68 * density
            val y = edge - 8 * density
            val thick = 2.5f * density
            canvas.drawRoundRect(w / 2 - half, y - thick, w / 2 + half, y + thick, thick, thick, line)
        }
    }

    private fun drawBackground(canvas: Canvas, w: Float, h: Float) {
        val seen = behind
        if (opening && seen != null && veil < 1f) {
            for ((bitmap, alpha) in arrayOf(seen.soft to 1f, seen.sharp to 1f - veil)) {
                place.set(fit(bitmap))
                val near = 1f + veil * 0.3f
                place.postScale(near, near, w / 2, h / 2)
                picture.shader = null
                picture.alpha = (alpha * 255).toInt()
                canvas.drawBitmap(bitmap, place, picture)
            }
        }
        val shader = wallShader
        if (shader == null) {
            shade.color = 0xFF10131A.toInt()
            shade.alpha = (veil * 255).toInt()
            canvas.drawRect(0f, 0f, w, h, shade)
        } else {
            picture.shader = shader
            picture.alpha = (veil * 255).toInt()
            canvas.drawRect(0f, 0f, w, h, picture)
        }
    }

    private companion object {
        const val INSIDE = 0.16f
        const val DARK = 0.42f
        /** The corner is not an arc: it starts to turn earlier. */
        const val REACH = 1.5f

        const val LIP =
            """
uniform shader behind;
uniform shader wall;
uniform float2 size;
uniform float radius;
uniform float depth;
uniform float bend;
uniform float mixed;
uniform float bar;
uniform float bare;
uniform float island;
uniform float inside;
uniform float sees;

// Distance to the edge of a sheet that has no upper end, with corners of continuous curvature.
float sheet(float2 p) {
    float r = radius * 1.35;
    float2 q = float2(abs(p.x - size.x * 0.5) - size.x * 0.5, p.y - size.y) + r;
    float2 o = max(q, float2(0.0));
    float2 o2 = o * o;
    float corner = pow(o2.x * o.x + o2.y * o.y, 1.0 / 3.0);
    return min(max(q.x, q.y), 0.0) + corner - r;
}

half3 see(float2 p) {
    // The island is above the glass, so the glass has nothing of it to bend.
    if (p.y < bar && abs(p.x - size.x * 0.5) < island) p.y = bar;
    half3 a = behind.eval(p).rgb;
    // The status bar goes out: what is right under it takes its place.
    if (bare > 0.0 && p.y < bar) a = mix(a, behind.eval(float2(p.x, bar)).rgb, half(bare));
    if (mixed <= 0.0) return a;
    return mix(a, wall.eval(p).rgb, half(mixed));
}

half4 main(float2 xy) {
    float d = sheet(xy);
    half cover = half(clamp(0.5 - d, 0.0, 1.0));
    half4 far = half4(0.0);
    if (d > 0.5) return far;
    half4 clear = half4(0.0, 0.0, 0.0, half(inside));
    if (d < -depth) return clear;

    float2 e = float2(1.0, 0.0);
    float2 n = float2(sheet(xy + e.xy) - sheet(xy - e.xy), sheet(xy + e.yx) - sheet(xy - e.yx));
    n /= max(length(n), 0.0001);
    float t = clamp(1.0 + d / depth, 0.0, 1.0);
    if (t <= 0.0) return clear;
    float lift = 1.0 - sqrt(max(1.0 - t * t, 0.0));
    float2 shift = n * lift * bend;
    float rim = smoothstep(-1.6, 0.0, d);
    half light = half(rim * (0.10 + 0.22 * abs(n.y)));

    half4 lip = clear;
    if (sees > 0.0) {
        // Colors only part where the glass is steepest.
        float split = 0.09 * t * t;
        half3 c = see(xy - shift);
        if (t > 0.6) {
            c.r = see(xy - shift * (1.0 + split)).r;
            c.b = see(xy - shift * (1.0 - split)).b;
        }
        lip = half4(c * half(1.0 - inside), 1.0);
    }
    lip.rgb = min(lip.rgb + light, half3(1.0));
    lip.a = max(lip.a, light);
    return mix(far, lip, cover);
}
"""
    }
}
