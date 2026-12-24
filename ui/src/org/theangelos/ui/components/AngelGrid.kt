/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import org.theangelos.ui.R
import org.theangelos.ui.glass.ClearGlass
import org.theangelos.ui.glass.LocalAngelHoles
import org.theangelos.ui.glass.angelHole
import org.theangelos.ui.glass.glassEdge
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.theme.AngelTheme

/** Rounded glyphs that replace those of the platform in the grid. */
object AngelGlyphs {
    /** Null for tiles, such as those of apps, that keep the icon they bring. */
    @DrawableRes
    fun ofTile(spec: String): Int? =
        when (spec) {
            "airplane" -> R.drawable.angel_glyph_airplane
            "wifi",
            "internet" -> R.drawable.angel_glyph_wifi
            "cell" -> R.drawable.angel_glyph_bars
            "bt" -> R.drawable.angel_glyph_bluetooth
            "hotspot" -> R.drawable.angel_glyph_link
            "airdrop" -> R.drawable.angel_glyph_airdrop
            "dnd",
            "modes_dnd" -> R.drawable.angel_glyph_moon
            "rotation" -> R.drawable.angel_glyph_rotation
            "cast" -> R.drawable.angel_glyph_mirror
            "flashlight" -> R.drawable.angel_glyph_torch
            "alarm" -> R.drawable.angel_glyph_timer
            "battery",
            "saver" -> R.drawable.angel_glyph_battery
            "dark" -> R.drawable.angel_glyph_dark
            "night" -> R.drawable.angel_glyph_night
            "location" -> R.drawable.angel_glyph_location
            "nfc" -> R.drawable.angel_glyph_nfc
            "qr_code_scanner" -> R.drawable.angel_glyph_qr
            "screenrecord" -> R.drawable.angel_glyph_record
            "mictoggle" -> R.drawable.angel_glyph_mic_off
            "cameratoggle" -> R.drawable.angel_glyph_camera_off
            "vpn" -> R.drawable.angel_glyph_globe
            "controls" -> R.drawable.angel_glyph_home
            "wallet" -> R.drawable.angel_glyph_wallet
            "caffeine" -> R.drawable.angel_glyph_coffee
            "sync" -> R.drawable.angel_glyph_sync
            else -> null
        }
}

@Composable
fun AngelGlyph(@DrawableRes glyph: Int, tint: Color, modifier: Modifier = Modifier) {
    Image(painterResource(glyph), null, modifier, colorFilter = ColorFilter.tint(tint))
}

/**
 * A lens of glass over the blurred screen: a neutral tint, a breath of shade inside the edge and two
 * bright glints on it, facing each other. [lit] turns it into a white disc and is read while
 * drawing.
 */
@Composable
fun Modifier.angelCrystal(shape: Shape, lit: () -> Float = { 0f }): Modifier {
    val glass = AngelTheme.colors.glass
    val dark = AngelTheme.colors.isDark
    val shine = AngelTheme.style[AngelOptions.Rim] / 100f
    if (LocalAngelHoles.current != null) {
        return angelHole(shape).drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val light = glassEdge(size, shine)
            val edge = Stroke(1.dp.toPx())
            onDrawBehind {
                val on = lit().coerceIn(0f, 1f)
                drawOutline(outline, ClearGlass)
                if (on > 0f) drawOutline(outline, Color.White, alpha = on)
                if (on < 1f) drawOutline(outline, light, alpha = 1f - on, style = edge)
            }
        }
    }
    return drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val depth =
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = if (dark) 0.10f else 0.30f), Color.Transparent)
            )
        val shadow = Color.Black.copy(alpha = if (dark) 0.07f else 0.05f)
        fun glint(alpha: Float) = Color.White.copy(alpha = (alpha * shine).coerceIn(0f, 1f))
        // Always across the short side, or the glints of a tall piece would slide along its edge.
        val reach = size.minDimension
        val specular =
            Brush.linearGradient(
                0f to glint(0.85f),
                0.30f to glint(0.26f),
                0.70f to glint(0.20f),
                1f to glint(0.55f),
                start = Offset(size.width / 2 - reach / 2, size.height / 2 - reach / 2),
                end = Offset(size.width / 2 + reach / 2, size.height / 2 + reach / 2),
            )
        val lip = Stroke(3.dp.toPx())
        val edge = Stroke(1.dp.toPx())
        onDrawBehind {
            val on = lit().coerceIn(0f, 1f)
            drawOutline(outline, glass)
            drawOutline(outline, depth)
            drawOutline(outline, shadow, style = lip)
            if (on > 0f) drawOutline(outline, Color.White, alpha = on)
            drawOutline(outline, specular, style = edge)
        }
    }
}

/** Swells under the finger instead of sinking, as a drop would. */
@Composable
fun Modifier.angelSwell(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val strength = AngelTheme.style[AngelOptions.MotionPress] / 100f
    val swell = animateFloatAsState(if (pressed) 1f else 0f, spring(0.45f, 520f), label = "swell")
    val holes = LocalAngelHoles.current
    LaunchedEffect(holes) {
        if (holes != null) snapshotFlow { swell.value }.collect { holes.move() }
    }
    return graphicsLayer {
        val scale = 1f + swell.value * strength
        scaleX = scale
        scaleY = scale
    }
}

/**
 * A round control. Alone on the grid it lights up in white and its glyph takes the color; inside a
 * bigger module, which is glass already, the disc itself takes the [AngelTileState.pigment].
 */
@Composable
fun AngelGridButton(
    state: AngelTileState,
    modifier: Modifier = Modifier,
    inside: Boolean = false,
    glyphSize: Float = if (inside || LocalAngelHoles.current == null) 0.46f else 0.56f,
    icon: AngelIcon,
) {
    val source = remember { MutableInteractionSource() }
    val on =
        animateFloatAsState(if (state.active) 1f else 0f, AngelTheme.motion.state(), label = "on")
    val rest = AngelTheme.colors.textPrimary
    val body: @Composable () -> Unit = {
        Box(
            Modifier.fillMaxSize()
                .angelSwell(source)
                .then(
                    if (inside) {
                        val off = rest.copy(alpha = 0.22f)
                        val lit = state.pigment
                        Modifier.drawWithCache {
                            val outline = CircleShape.createOutline(size, layoutDirection, this)
                            onDrawBehind {
                                drawOutline(outline, lerp(off, lit, on.value.coerceIn(0f, 1f)))
                            }
                        }
                    } else {
                        Modifier.angelCrystal(CircleShape) { on.value }
                    }
                )
                .angelTileActions(state, source),
            contentAlignment = Alignment.Center,
        ) {
            val lit = if (inside) Color.White else state.pigment
            val tint =
                if (!state.enabled) rest.copy(alpha = 0.35f)
                else lerp(rest, lit, on.value.coerceIn(0f, 1f))
            icon(tint, Modifier.fillMaxSize(glyphSize))
        }
    }
    val frame = state.frame
    if (frame == null) Box(modifier) { body() }
    else frame(CircleShape, AngelTheme.colors.glass, modifier, body)
}

/** What touching and reading a control does, however it looks. */
internal fun Modifier.angelTileActions(
    state: AngelTileState,
    source: MutableInteractionSource,
): Modifier =
    combinedClickable(
            source,
            indication = null,
            enabled = state.enabled || state.onLongClick != null,
            onLongClick = state.onLongClick,
            onClick = { if (state.enabled) state.onClick() },
        )
        .semantics {
            contentDescription = state.description
            stateDescription = state.stateDescription
            role = if (state.toggle) Role.Switch else Role.Button
            if (state.toggle) toggleableState = ToggleableState(state.active)
        }

/** A module of the grid, of glass. */
@Composable
fun AngelGridCard(
    shape: Shape,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.angelCrystal(shape), content = content)
}
