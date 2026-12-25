/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.components

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlinx.coroutines.launch
import org.theangelos.ui.glass.ClearGlass
import org.theangelos.ui.glass.LocalAngelHoles
import org.theangelos.ui.glass.angelHole
import org.theangelos.ui.glass.glassEdge
import org.theangelos.ui.glass.rememberRim
import org.theangelos.ui.material.angelPainted
import org.theangelos.ui.material.bareEdge
import org.theangelos.ui.material.rememberAngelPaint
import org.theangelos.ui.material.rememberOil
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.ControlLayout
import org.theangelos.ui.settings.PartInk
import org.theangelos.ui.settings.TileFill
import org.theangelos.ui.settings.TileShape
import org.theangelos.ui.shape.toShape
import org.theangelos.ui.theme.AngelTheme
import org.theangelos.ui.theme.controlPigment

/** What a control centre button says and does, however it is drawn. */
class AngelTileState(
    val label: String,
    /** The network, device or mode in use. May be empty. */
    val detail: String,
    val description: String,
    val stateDescription: String,
    val active: Boolean,
    val enabled: Boolean,
    /** Whether a click switches something, as opposed to opening it. */
    val toggle: Boolean,
    /** The tile's own color, for when the user wants each to have one. */
    val pigment: Color,
    val onClick: () -> Unit,
    val onLongClick: (() -> Unit)?,
    /** For plaques: opens the list behind it. The icon then keeps [onClick] for itself. */
    val onOpen: (() -> Unit)? = null,
    val ink: PartInk = PartInk.OWN,
    /** Null for the shape of the other tiles. */
    val form: TileShape? = null,
    /** Any number that is always the same for a tile. It decides which way it leans. */
    val seed: Int = 0,
    /** Goes around the painted part, for callers that animate it into something else. */
    val frame: AngelFrame? = null,
) {
    fun with(active: Boolean = this.active, onLongClick: (() -> Unit)? = this.onLongClick) =
        AngelTileState(
            label, detail, description, stateDescription, active, enabled, toggle, pigment,
            onClick, onLongClick, onOpen, ink, form, seed, frame,
        )

    /** The same, but touching it does something else. */
    fun doing(onClick: () -> Unit) =
        AngelTileState(
            label, detail, description, stateDescription, active, enabled, toggle, pigment,
            onClick, onLongClick, onOpen, ink, form, seed, frame,
        )

    /** The same with a name that says it better than the one of Android. */
    fun named(label: String) =
        AngelTileState(
            label, detail, description, stateDescription, active, enabled, toggle, pigment,
            onClick, onLongClick, onOpen, ink, form, seed, frame,
        )
}

typealias AngelFrame =
    @Composable (Shape, Color, Modifier, content: @Composable () -> Unit) -> Unit

/** Draws an icon with the given tint; the modifier carries its size. */
typealias AngelIcon = @Composable (Color, Modifier) -> Unit

/** Round, arched or any other of the user's shapes, with an optional name below. */
@Composable
fun AngelTile(
    state: AngelTileState,
    modifier: Modifier = Modifier,
    showLabel: Boolean = AngelTheme.style[AngelOptions.TileLabels],
    icon: AngelIcon,
) {
    val colors = AngelTheme.colors
    val style = AngelTheme.style
    val form = state.form ?: style[AngelOptions.TileForm]
    val lean = style[AngelOptions.TileTilt] * (Math.floorMod(state.seed * 37, 201) - 100) / 100f
    val corners = style[AngelOptions.Corners]
    val shape = remember(form, corners) { form.toShape(corners) }

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Painted(
            state,
            shape,
            Modifier.fillMaxWidth(style[AngelOptions.TileSize] / 100f)
                .aspectRatio(1f)
                .then(if (lean == 0f) Modifier else Modifier.rotate(lean)),
        ) { ink ->
            icon(
                ink,
                Modifier.align(Alignment.Center)
                    .fillMaxSize(style[AngelOptions.TileIcon] / 100f),
            )
        }
        if (showLabel) {
            AngelLabel(
                state.label,
                // The button already announces itself.
                Modifier.padding(top = 5.dp).clearAndSetSemantics {},
                color = if (state.enabled) colors.textPrimary else colors.textSecondary,
            )
        }
    }
}

/** Wide button that also says which network or device is in use. */
@Composable
fun AngelPlaque(state: AngelTileState, modifier: Modifier = Modifier, icon: AngelIcon) {
    val detail = state.detail.ifEmpty { state.stateDescription }
    Painted(state, AngelTheme.shapes.medium, modifier) { ink ->
        Row(
            Modifier.fillMaxSize()
                .padding(start = if (state.onOpen == null) 16.dp else 10.dp, end = 16.dp),
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            if (state.onOpen == null) {
                icon(ink, Modifier.size(28.dp))
            } else {
                Box(
                    Modifier.size(44.dp)
                        .background(ink.copy(alpha = 0.14f), CircleShape)
                        .toggleable(
                            state.active,
                            null,
                            null,
                            role = Role.Switch,
                            onValueChange = { state.onClick() },
                        )
                        .semantics { contentDescription = state.label },
                    contentAlignment = Alignment.Center,
                ) {
                    icon(ink, Modifier.size(26.dp))
                }
            }
            Column(Modifier.weight(1f).clearAndSetSemantics {}) {
                AngelText(
                    state.label,
                    color = ink,
                    size = 19.sp,
                    weight = FontWeight.Bold,
                    font = AngelTheme.type.display,
                    maxLines = 1,
                )
                if (detail.isNotEmpty()) {
                    AngelText(detail, color = ink.copy(alpha = 0.78f), size = 13.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Painted(
    state: AngelTileState,
    shape: Shape,
    modifier: Modifier,
    content: @Composable BoxScope.(Color) -> Unit,
) {
    val colors = AngelTheme.colors
    val pigment = controlPigment(state.pigment, state.ink)
    val paint = rememberAngelPaint(pigment, state.enabled)
    val source = remember { MutableInteractionSource() }
    val progress =
        animateFloatAsState(
            if (state.active) 1f else 0f,
            AngelTheme.motion.state(),
            label = "tile",
        )
    val body: @Composable (Modifier) -> Unit = { place ->
        Box(
            place
                .pressScale(source)
                .angelPainted(shape, paint) { progress.value }
                .combinedClickable(
                    source,
                    indication = null,
                    enabled = state.enabled || state.onLongClick != null,
                    onLongClick = state.onLongClick,
                    onClick = { if (state.enabled) (state.onOpen ?: state.onClick)() },
                )
                .semantics {
                    contentDescription = state.description
                    stateDescription = state.stateDescription
                    val switches = state.toggle && state.onOpen == null
                    role = if (switches) Role.Switch else Role.Button
                    if (switches) toggleableState = ToggleableState(state.active)
                }
        ) {
            content(
                when {
                    !state.enabled -> colors.textPrimary.copy(alpha = 0.35f)
                    state.active -> paint.ink
                    else -> colors.textPrimary
                }
            )
        }
    }
    val frame = state.frame
    if (frame == null) {
        body(modifier)
    } else {
        frame(shape, if (state.active) pigment else colors.glass, modifier) {
            body(Modifier.fillMaxSize())
        }
    }
}

/** The name under a tile, with the font, weight and casing of the user. */
@Composable
fun AngelLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = AngelTheme.colors.textPrimary,
) {
    val type = AngelTheme.type
    AngelText(
        if (type.capitals) text.uppercase() else text,
        modifier,
        color = color,
        size = AngelTheme.style[AngelOptions.TileLabelSize].sp,
        weight = type.labelWeight,
        align = TextAlign.Center,
        maxLines = 1,
    )
}

/** Vertical slider that fills from the bottom. A tap that does not drag runs [onTap]. */
@Composable
fun AngelPillar(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    onTap: () -> Unit,
    description: String,
    shape: Shape,
    modifier: Modifier = Modifier,
    fill: Color = AngelTheme.colors.accent,
    /** What to do when the finger stays, if anything. */
    onHold: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val view = LocalView.current
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onValueChange)
    val finished by rememberUpdatedState(onValueChangeFinished)
    val tap by rememberUpdatedState(onTap)
    val hold by rememberUpdatedState(onHold)
    // How far the finger went past an end, as a part of the height. Glass gives way a little.
    val elastic = AngelTheme.style[AngelOptions.Layout] == ControlLayout.GRID
    val pull = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    Box(
        modifier
            .then(
                if (!elastic) Modifier
                else
                    Modifier.graphicsLayer {
                        val over = pull.value
                        val give = abs(over) / (1f + 2.2f * abs(over)) * 0.55f
                        transformOrigin = TransformOrigin(0.5f, if (over > 0f) 1f else 0f)
                        scaleY = 1f + give
                        scaleX = 1f - give * 0.35f
                    }
            )
            .sliderSemantics(value, description, { change(it) }, { finished() })
            .angelGauge(shape, vertical = true, fill = fill) { current }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // Otherwise the shade takes the vertical drag to close itself.
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                    down.consume()
                    val start = current
                    var dragging = false
                    var held = false
                    try {
                        while (true) {
                            val waiting = hold != null && !dragging && !held
                            val left =
                                down.uptimeMillis + viewConfiguration.longPressTimeoutMillis -
                                    SystemClock.uptimeMillis()
                            val event =
                                if (!waiting) awaitPointerEvent()
                                else withTimeoutOrNull(left.coerceAtLeast(1)) { awaitPointerEvent() }
                            if (event == null) {
                                held = true
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                hold?.invoke()
                                continue
                            }
                            val pointer =
                                event.changes.firstOrNull { it.id == down.id } ?: break
                            val moved = pointer.position.y - down.position.y
                            if (!pointer.pressed) {
                                if (!dragging && !held && !pointer.isConsumed) tap()
                                pointer.consume()
                                break
                            }
                            dragging = dragging || abs(moved) > viewConfiguration.touchSlop
                            if (dragging) {
                                val target = start - moved / size.height
                                change(target.coerceIn(0f, 1f))
                                if (elastic) {
                                    val over = target - target.coerceIn(0f, 1f)
                                    scope.launch { pull.snapTo(over) }
                                }
                            }
                            pointer.consume()
                        }
                    } finally {
                        if (dragging) finished()
                        if (elastic) scope.launch { pull.animateTo(0f, spring(0.42f, 420f)) }
                    }
                }
            },
        content = content,
    )
}

/**
 * Paints a slider's body, filled up to [value]. The same outline is drawn twice through a
 * rectangular cut, because clipping to the shape would need a mask.
 */
@Composable
internal fun Modifier.angelGauge(
    shape: Shape,
    vertical: Boolean,
    track: Color = AngelTheme.colors.glass,
    fill: Color = AngelTheme.colors.accent,
    value: () -> Float,
): Modifier {
    val style = AngelTheme.style
    val oil =
        rememberOil().takeIf {
            style[AngelOptions.TileStyle] == TileFill.OIL && style[AngelOptions.Grain] > 0
        }
    val grain = style[AngelOptions.Grain] / 100f
    val light = AngelTheme.colors.textPrimary
    val rimmed = style[AngelOptions.Rim] > 0
    val rim =
        if (rimmed) rememberRim() else remember(light) { bareEdge(light) }
    if (vertical && LocalAngelHoles.current != null) {
        val shine = style[AngelOptions.Rim] / 100f
        return angelHole(shape).drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val edge = Stroke(1.dp.toPx())
            val clear = glassEdge(size, shine)
            onDrawBehind {
                drawOutline(outline, ClearGlass)
                drawOutline(outline, clear, style = edge)
                val amount = value().coerceIn(0f, 1f)
                if (amount > 0f) {
                    clipRect(top = size.height * (1f - amount)) { drawOutline(outline, fill) }
                }
            }
        }
    }
    return drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val stroke = Stroke(1.dp.toPx())
        val rtl = layoutDirection == LayoutDirection.Rtl
        onDrawBehind {
            drawOutline(outline, track)
            if (!rimmed) drawOutline(outline, rim, style = stroke)
            val amount = value().coerceIn(0f, 1f)
            if (amount > 0f) {
                clipRect(
                    left = if (!vertical && rtl) size.width * (1f - amount) else 0f,
                    top = if (vertical) size.height * (1f - amount) else 0f,
                    right = if (!vertical && !rtl) size.width * amount else size.width,
                ) {
                    drawOutline(outline, fill)
                    if (oil != null) drawOutline(outline, oil, alpha = grain)
                }
            }
            if (rimmed) drawOutline(outline, rim, style = stroke)
        }
    }
}
