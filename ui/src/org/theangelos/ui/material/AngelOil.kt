/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.material

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.res.imageResource
import org.theangelos.ui.R

/**
 * Brush strokes to lay over any flat color. It is a single repeated bitmap, so painting a surface
 * costs one textured draw and no shader work.
 */
@Composable
fun rememberOil(): Brush {
    val strokes = ImageBitmap.imageResource(R.drawable.angel_oil)
    return remember(strokes) {
        ShaderBrush(ImageShader(strokes, TileMode.Repeated, TileMode.Repeated))
    }
}
