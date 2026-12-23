/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.theangelos.ui.theme.AngelTheme

/** Light catching the edge of glass: bright at the top left, fading, then a weaker return. */
@Composable
fun rememberRim(): Brush {
    val colors = AngelTheme.colors
    return remember(colors) {
        Brush.linearGradient(
            0f to colors.rimBright,
            0.45f to colors.rimDim,
            1f to colors.rimBright.copy(alpha = colors.rimBright.alpha * 0.55f),
        )
    }
}

/**
 * Paints a filled shape behind the content. Unlike clip plus background this never needs a mask,
 * which is what makes many curved surfaces affordable while they move.
 *
 * [fill] is read while drawing, so animating it does not recompose.
 */
fun Modifier.angelSurface(
    shape: Shape,
    rim: Brush? = null,
    rimWidth: Dp = 1.dp,
    fill: () -> Brush,
): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val stroke = Stroke(rimWidth.toPx())
    onDrawBehind {
        drawOutline(outline, fill())
        if (rim != null) drawOutline(outline, rim, style = stroke)
    }
}

fun Modifier.angelSurface(shape: Shape, color: Color, rim: Brush? = null): Modifier {
    val brush = SolidColor(color)
    return angelSurface(shape, rim) { brush }
}
