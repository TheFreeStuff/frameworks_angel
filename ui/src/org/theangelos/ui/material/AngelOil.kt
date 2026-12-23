/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.material

import android.graphics.Matrix
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.res.imageResource
import org.theangelos.ui.R
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.theme.AngelTheme

/**
 * Brush strokes to lay over any flat color. It is a single repeated bitmap, so painting a surface
 * costs one textured draw and no shader work. The user picks the brush and which way it goes.
 */
@Composable
fun rememberOil(): Brush {
    val strokes = ImageBitmap.imageResource(R.drawable.angel_oil)
    val scale = AngelTheme.style[AngelOptions.StrokeSize] / 100f
    val angle = AngelTheme.style[AngelOptions.StrokeAngle].toFloat()
    return remember(strokes, scale, angle) {
        val shader = ImageShader(strokes, TileMode.Repeated, TileMode.Repeated)
        shader.setLocalMatrix(
            Matrix().apply {
                setScale(scale, scale)
                postRotate(angle)
            }
        )
        object : ShaderBrush() {
            override fun createShader(size: Size) = shader
        }
    }
}
