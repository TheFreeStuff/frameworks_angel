/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp

/**
 * Glass does not get darker when the screen behind it does: the light goes through it. So the shade
 * that dims the screen is taken away wherever there is a piece of glass.
 *
 * It works on what the window has painted so far, which is why [punchHoles] cannot be inside of
 * anything that fades.
 */
class AngelHoles {
    internal class Hole {
        var place: LayoutCoordinates? = null
        var shape: Shape? = null
        var alpha: () -> Float = { 1f }
    }

    internal val all = LinkedHashSet<Hole>()
    internal var root: LayoutCoordinates? = null
    private var tick by mutableIntStateOf(0)

    /** Some piece is not where it was. */
    fun move() {
        tick++
    }

    internal fun watch() = tick
}

/** Null where glass has nothing to take away, as over a picture. */
val LocalAngelHoles = compositionLocalOf<AngelHoles?> { null }

/** How much there is of the pieces inside, which come and go with their pages. */
val LocalAngelHoleAlpha = compositionLocalOf<() -> Float> { { 1f } }

/** Goes under all of the glass. [watch] reads whatever moves the pieces without a new layout. */
fun Modifier.punchHoles(
    holes: AngelHoles,
    strength: Float,
    /** How dark the top of the screen gets, where the network is written. */
    dusk: () -> Float = { 0f },
    watch: () -> Unit,
): Modifier =
    onGloballyPositioned { holes.root = it }
        .drawBehind {
            holes.watch()
            watch()
            val root = holes.root?.takeIf { it.isAttached } ?: return@drawBehind
            val dark = dusk().coerceIn(0f, 1f)
            if (dark > 0f) {
                val up = root.positionInWindow()
                val wide = size.width + 2 * up.x
                val deep = 300.dp.toPx()
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = dark),
                        0.35f to Color.Black.copy(alpha = dark * 0.8f),
                        1f to Color.Transparent,
                        startY = -up.y,
                        endY = deep - up.y,
                    ),
                    Offset(-up.x, -up.y),
                    Size(wide, deep),
                )
            }
            for (hole in holes.all) {
                val place = hole.place?.takeIf { it.isAttached } ?: continue
                val shape = hole.shape ?: continue
                val alpha = hole.alpha().coerceIn(0f, 1f) * strength
                if (alpha <= 0.004f) continue
                val box = root.localBoundingBoxOf(place, clipBounds = false)
                if (box.width <= 0f || box.height <= 0f) continue
                val outline = shape.createOutline(box.size, layoutDirection, this)
                translate(box.left, box.top) {
                    drawOutline(outline, Color.Black, alpha, blendMode = BlendMode.DstOut)
                }
            }
        }

@Composable
internal fun Modifier.angelHole(shape: Shape): Modifier {
    val holes = LocalAngelHoles.current ?: return this
    val hole = remember(holes) { AngelHoles.Hole() }
    hole.shape = shape
    hole.alpha = LocalAngelHoleAlpha.current
    DisposableEffect(holes, hole) {
        holes.all.add(hole)
        holes.move()
        onDispose {
            holes.all.remove(hole)
            holes.move()
        }
    }
    return onGloballyPositioned {
        hole.place = it
        holes.move()
    }
}

/** The light on the edge: it comes from above, and some of it leaves from below. */
internal fun glassEdge(size: Size, shine: Float): Brush {
    fun light(alpha: Float) = Color.White.copy(alpha = (alpha * shine).coerceIn(0f, 1f))
    val turn = (size.width.coerceAtMost(size.height) * 0.42f / size.height).coerceAtMost(0.5f)
    return Brush.verticalGradient(
        0f to light(0.62f),
        turn to light(0.24f),
        1f - turn to light(0.24f),
        1f to light(0.58f),
        endY = size.height,
    )
}

/** What the glass itself adds to the light that goes through. */
internal val ClearGlass = Color.White.copy(alpha = 0.22f)
