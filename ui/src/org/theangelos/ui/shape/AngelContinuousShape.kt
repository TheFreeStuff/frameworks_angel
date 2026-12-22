/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.shape

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

val AngelCapsule: Shape = RoundedCornerShape(percent = 50)

/**
 * A rectangle whose corners ease into the edges instead of switching abruptly from line to arc.
 * Falls back to a plain round rect when there is no room for the easing.
 */
data class AngelContinuousShape(val radius: Dp) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val r = with(density) { radius.toPx() }.coerceIn(0f, size.minDimension / 2f)
        if (r == 0f) return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        if (r * EXTENT > size.minDimension / 2f) {
            return Outline.Rounded(
                RoundRect(0f, 0f, size.width, size.height, CornerRadius(r, r))
            )
        }
        return Outline.Generic(continuousPath(size.width, size.height, r))
    }

    private fun continuousPath(w: Float, h: Float, r: Float) =
        Path().apply {
            moveTo(r * EXTENT, 0f)
            // Each corner maps (along the incoming edge, along the outgoing edge) to x, y.
            corner(r) { a, b -> w - a to b }
            corner(r) { a, b -> w - b to h - a }
            corner(r) { a, b -> a to h - b }
            corner(r) { a, b -> b to a }
            close()
        }

    private inline fun Path.corner(r: Float, map: (Float, Float) -> Pair<Float, Float>) {
        fun line(p: Pair<Float, Float>) = lineTo(p.first, p.second)
        fun cubic(p: Pair<Float, Float>, q: Pair<Float, Float>, e: Pair<Float, Float>) =
            cubicTo(p.first, p.second, q.first, q.second, e.first, e.second)

        line(map(EXTENT * r, 0f))
        cubic(map(1.08849f * r, 0f), map(0.86841f * r, 0f), map(0.63149f * r, 0.07491f * r))
        cubic(
            map(0.37282f * r, 0.16906f * r),
            map(0.16906f * r, 0.37282f * r),
            map(0.07491f * r, 0.63149f * r),
        )
        cubic(map(0f, 0.86841f * r), map(0f, 1.08849f * r), map(0f, EXTENT * r))
    }

    private companion object {
        /** How far the easing reaches along each edge, in radii. */
        const val EXTENT = 1.52866f
    }
}
