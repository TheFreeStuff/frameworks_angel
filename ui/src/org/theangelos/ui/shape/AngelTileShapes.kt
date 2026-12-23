/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.shape

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import org.theangelos.ui.settings.TileShape

/** The outline of [this] tile shape. [cornerPercent] only affects shapes that have corners. */
fun TileShape.toShape(cornerPercent: Int): Shape =
    when (this) {
        TileShape.CIRCLE -> RoundedCornerShape(50)
        TileShape.SQUIRCLE -> PolarShape("squircle") { a ->
            (abs(cos(a)).pow(4) + abs(sin(a)).pow(4)).pow(-0.25f)
        }
        TileShape.ROUNDED -> AngelContinuousShape(18.dp * (cornerPercent / 100f))
        TileShape.FLOWER -> PolarShape("flower") { a -> 0.93f + 0.07f * cos(8 * a) }
        TileShape.HEXAGON -> PolarShape("hexagon") { a ->
            val sector = (PI / 3).toFloat()
            val within = ((a % sector) + sector) % sector - sector / 2
            // Mixed with a circle to soften the corners.
            0.70f * (cos(sector / 2) / cos(within)) + 0.28f
        }
        // The niche saints stand in on an altarpiece.
        TileShape.ARCH -> RoundedCornerShape(50, 50, 18, 18)
        TileShape.SHIELD -> RoundedCornerShape(16, 16, 50, 50)
        TileShape.LEAF -> RoundedCornerShape(50, 16, 50, 16)
        TileShape.DROP -> RoundedCornerShape(50, 50, 14, 50)
    }

/** A closed curve given by its distance to the centre, as a fraction of the half size. */
private class PolarShape(private val name: String, private val radius: (Float) -> Float) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = Path()
        for (i in 0 until POINTS) {
            val angle = (2 * PI * i / POINTS).toFloat()
            val r = radius(angle)
            val x = size.width / 2 * (1 + r * cos(angle))
            val y = size.height / 2 * (1 + r * sin(angle))
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }

    override fun equals(other: Any?) = other is PolarShape && other.name == name

    override fun hashCode() = name.hashCode()

    private companion object {
        const val POINTS = 120
    }
}
