/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.material

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.theangelos.ui.glass.rememberRim
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.TileFill
import org.theangelos.ui.settings.TileIdle
import org.theangelos.ui.theme.AngelTheme
import org.theangelos.ui.theme.contentColorOn

/** How something that can be on or off is painted, following the user's choices. */
@Immutable
class AngelPaint(
    val idle: Brush?,
    val active: Brush,
    /** Brush strokes over [active], or null for the fills that have none. */
    val strokes: Brush?,
    val strokesAlpha: Float,
    val ring: Color?,
    /** Keeps [idle] visible over a background as dark as itself. */
    val edge: Brush?,
    val outline: Color?,
    val rim: Brush?,
    /** Thickness of [ring] and [outline]. */
    val line: Dp,
    /** Text and icons on top of [active]. */
    val ink: Color,
)

/** A hair of light from above, for surfaces whose rim the user has turned off. */
internal fun bareEdge(light: Color, strength: Float = 1f): Brush =
    Brush.verticalGradient(
        listOf(light.copy(alpha = 0.20f * strength), light.copy(alpha = 0.05f * strength))
    )

@Composable
fun rememberAngelPaint(pigment: Color, enabled: Boolean = true): AngelPaint {
    val colors = AngelTheme.colors
    val style = AngelTheme.style
    val oil = rememberOil()
    val rim = rememberRim()
    return remember(pigment, enabled, colors, style, oil, rim) {
        val fill = style[AngelOptions.TileStyle]
        val idle = style[AngelOptions.TileOff]
        val dim = if (enabled) 1f else 0.5f
        AngelPaint(
            idle =
                SolidColor(colors.glass.copy(alpha = colors.glass.alpha * dim))
                    .takeIf { idle == TileIdle.FILLED },
            active =
                when (fill) {
                    TileFill.OIL,
                    TileFill.SOLID -> SolidColor(pigment)
                    TileFill.GRADIENT ->
                        Brush.linearGradient(
                            listOf(
                                lerp(pigment, Color.White, 0.22f),
                                lerp(pigment, Color.Black, 0.18f),
                            )
                        )
                    TileFill.GLASS -> SolidColor(pigment.copy(alpha = 0.42f))
                    TileFill.OUTLINE -> SolidColor(pigment.copy(alpha = 0.12f))
                },
            strokes = oil.takeIf { fill == TileFill.OIL && style[AngelOptions.Grain] > 0 },
            strokesAlpha = style[AngelOptions.Grain] / 100f,
            ring = colors.textPrimary.copy(alpha = 0.22f * dim).takeIf { idle == TileIdle.RING },
            edge =
                bareEdge(colors.textPrimary, dim).takeIf {
                    idle == TileIdle.FILLED && style[AngelOptions.Rim] == 0
                },
            outline = pigment.takeIf { fill == TileFill.OUTLINE },
            rim = rim.takeIf { style[AngelOptions.Rim] > 0 },
            line = style[AngelOptions.TileLine].dp,
            ink =
                when (fill) {
                    TileFill.GLASS -> colors.textPrimary
                    TileFill.OUTLINE ->
                        // Dark pigments would vanish on a dark ground.
                        lerp(pigment, if (colors.isDark) Color.White else Color.Black, 0.3f)
                    else -> contentColorOn(pigment, colors.crystal)
                },
        )
    }
}

/**
 * Paints [shape] behind the content. [active] goes from 0 to 1 and is read while drawing. Set
 * [idle] to false for things that bring a surface of their own for when they are off.
 */
fun Modifier.angelPainted(
    shape: Shape,
    paint: AngelPaint,
    idle: Boolean = true,
    active: () -> Float,
): Modifier =
    drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val thin = Stroke(1.dp.toPx())
        val thick = Stroke(paint.line.toPx())
        onDrawBehind {
            val on = active().coerceIn(0f, 1f)
            if (idle && on < 1f) {
                paint.idle?.let { drawOutline(outline, it, alpha = 1f - on) }
                paint.edge?.let { drawOutline(outline, it, alpha = 1f - on, style = thin) }
                paint.ring?.let { drawOutline(outline, it, alpha = 1f - on, style = thick) }
            }
            if (on > 0f) {
                drawOutline(outline, paint.active, alpha = on)
                paint.strokes?.let { drawOutline(outline, it, alpha = on * paint.strokesAlpha) }
                paint.outline?.let { drawOutline(outline, it, alpha = on, style = thick) }
            }
            if (idle || on > 0f) paint.rim?.let { drawOutline(outline, it, style = thin) }
        }
    }
