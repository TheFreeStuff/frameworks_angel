/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.Typeface

/** Clear glass over a picture: it bends what is near its edge, and light catches the rim. */
internal class AngelLens(private val density: Float) {
    private val shader = RuntimeShader(CODE)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = this@AngelLens.shader }
    private val plain = Paint(Paint.ANTI_ALIAS_FLAG)
    private var source: Bitmap? = null
    private var picture: BitmapShader? = null

    /** [matrix] carries [bitmap] to the coordinates of the canvas. [tint] is what the glass adds. */
    fun draw(canvas: Canvas, bounds: RectF, radius: Float, bitmap: Bitmap?, matrix: Matrix?, tint: Int) {
        if (bitmap == null || matrix == null || !canvas.isHardwareAccelerated) {
            plain.color = tint
            canvas.drawRoundRect(bounds, radius, radius, plain)
            return
        }
        if (source !== bitmap) {
            source = bitmap
            picture =
                BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                    filterMode = BitmapShader.FILTER_MODE_LINEAR
                }
        }
        shader.setInputShader("content", picture!!.apply { setLocalMatrix(matrix) })
        shader.setFloatUniform("middle", bounds.centerX(), bounds.centerY())
        shader.setFloatUniform("size", bounds.width(), bounds.height())
        shader.setFloatUniform("radius", radius)
        shader.setFloatUniform("curve", minOf(bounds.width(), bounds.height()) * 0.36f)
        shader.setFloatUniform("unit", density)
        shader.setFloatUniform(
            "tint",
            (tint shr 16 and 0xFF) / 255f,
            (tint shr 8 and 0xFF) / 255f,
            (tint and 0xFF) / 255f,
            (tint ushr 24) / 255f,
        )
        // The shader is the same object, but the canvas keeps the uniforms it has at each call.
        paint.shader = shader
        canvas.drawRect(bounds.left - 1, bounds.top - 1, bounds.right + 1, bounds.bottom + 1, paint)
    }

    companion object {
        fun font(weight: Int): Typeface =
            Typeface.create(Typeface.create("angel-inter", Typeface.NORMAL), weight, false)

        private const val CODE =
            """
            uniform shader content;
            uniform float2 middle;
            uniform float2 size;
            uniform float radius;
            uniform float curve;
            uniform float unit;
            uniform float4 tint;

            float away(float2 p) {
                float2 q = abs(p) - size * 0.5 + radius;
                return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - radius;
            }

            half4 main(float2 xy) {
                float2 p = xy - middle;
                float d = away(p);
                float cover = clamp(0.5 - d, 0.0, 1.0);
                if (cover <= 0.0) return half4(0.0);
                float2 slope = float2(away(p + float2(1.0, 0.0)) - away(p - float2(1.0, 0.0)),
                    away(p + float2(0.0, 1.0)) - away(p - float2(0.0, 1.0)));
                float2 n = slope / max(length(slope), 0.001);
                float h = clamp(1.0 + d / curve, 0.0, 1.0);
                float bend = (1.0 - sqrt(max(1.0 - h * h, 0.0))) * curve * 1.5;
                half3 color = content.eval(xy - n * bend).rgb;
                color = mix(color, half3(tint.rgb), half(tint.a));
                float light = dot(n, float2(-0.6, -0.8));
                float line = smoothstep(-1.5 * unit, -0.4 * unit, d);
                float shine = line * (0.10 + 0.5 * pow(abs(light), 3.0)) + h * h * 0.06;
                color = min(color + half3(half(shine)), half3(1.0));
                return half4(color * half(cover), half(cover));
            }
            """
    }
}
