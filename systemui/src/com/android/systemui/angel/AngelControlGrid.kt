/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.roundToInt
import org.theangelos.ui.R

/** The pieces of [shown] in their places. While [arranging] they move, stretch and go away. */
@Composable
internal fun ControlGrid(
    shown: List<Module>,
    arranging: Boolean,
    gap: Dp,
    /** What each row goes down more than the one above, in dp. */
    stretch: () -> Float,
    onLeave: () -> Unit,
    onRemove: (String) -> Unit,
    name: (String) -> String,
    content: @Composable (Module, Modifier) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    /** What it would be like if the finger let go now. */
    var trial by remember { mutableStateOf<List<Module>?>(null) }
    var held by remember { mutableStateOf<String?>(null) }
    var pull by remember { mutableStateOf(Offset.Zero) }
    var stretched by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(arranging) {
        if (!arranging) {
            trial = null
            held = null
            stretched = null
        }
    }
    val current by rememberUpdatedState(shown)
    val now = trial ?: shown
    val rows = now.maxOfOrNull { it.y + it.h } ?: 0
    val visible = if (arranging) maxOf(rows + 1, 7) else rows

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cell = (maxWidth - gap * (AngelControls.COLUMNS - 1)) / AngelControls.COLUMNS
        val pitch = cell + gap
        val pitchPx = with(LocalDensity.current) { pitch.toPx() }
        Box(Modifier.fillMaxWidth().height((pitch * visible - gap).coerceAtLeast(0.dp))) {
            if (arranging) Holes(now, visible, cell, pitch, onLeave)
            for (module in shown) {
                key(module.id) {
                    val at = now.firstOrNull { it.id == module.id } ?: module
                    val isHeld = held == module.id
                    val soft = spring<Dp>(0.82f, 340f)
                    val x by animateDpAsState(pitch * at.x, soft, label = "x")
                    val y by animateDpAsState(pitch * at.y, soft, label = "y")
                    val w by animateDpAsState(pitch * at.w - gap, soft, label = "w")
                    val h by animateDpAsState(pitch * at.h - gap, soft, label = "h")
                    // What arrives from the gallery swells into its place.
                    val birth = remember { Animatable(if (arranging) 0.4f else 1f) }
                    LaunchedEffect(Unit) { birth.animateTo(1f, spring(0.7f, 300f)) }
                    val home = Offset(pitchPx * module.x, pitchPx * module.y)
                    Box(
                        Modifier.offset {
                                if (isHeld) {
                                    androidx.compose.ui.unit.IntOffset(
                                        (home.x + pull.x).roundToInt(),
                                        (home.y + pull.y).roundToInt(),
                                    )
                                } else {
                                    androidx.compose.ui.unit.IntOffset(x.roundToPx(), y.roundToPx())
                                }
                            }
                            .zIndex(if (isHeld || stretched == module.id) 1f else 0f)
                            .graphicsLayer {
                                val size = birth.value * if (isHeld) 1.06f else 1f
                                scaleX = size
                                scaleY = size
                                translationY = at.y * stretch().dp.toPx()
                                alpha = ((birth.value - 0.4f) * 3f).coerceIn(0f, 1f)
                                    .let { if (birth.value >= 1f) 1f else it }
                            }
                            .size(w, h)
                    ) {
                        content(at, Modifier.fillMaxSize())
                        if (arranging) {
                            Handles(
                                at,
                                name(module.id),
                                Modifier.fillMaxSize().pointerInput(module.id, pitchPx) {
                                    detectDragGestures(
                                        onDragStart = {
                                            trial = current
                                            pull = Offset.Zero
                                            held = module.id
                                            view.performHapticFeedback(
                                                HapticFeedbackConstants.LONG_PRESS
                                            )
                                        },
                                        onDragEnd = {
                                            trial?.let { AngelControls.keep(context, it) }
                                            held = null
                                            trial = null
                                        },
                                        onDragCancel = {
                                            held = null
                                            trial = null
                                        },
                                    ) { change, amount ->
                                        change.consume()
                                        pull += amount
                                        val from = current.firstOrNull { it.id == module.id }
                                        if (from != null) {
                                            val next =
                                                from.copy(
                                                    x = from.x + (pull.x / pitchPx).roundToInt(),
                                                    y = from.y + (pull.y / pitchPx).roundToInt(),
                                                )
                                            val moved = AngelControls.place(current, next)
                                            if (moved != trial) {
                                                trial = moved
                                                view.performHapticFeedback(
                                                    HapticFeedbackConstants.SEGMENT_TICK
                                                )
                                            }
                                        }
                                    }
                                },
                                onRemove = { onRemove(module.id) },
                                shown = held == null,
                                stretching =
                                    Modifier.pointerInput(module.id, pitchPx) {
                                        var reach = Offset.Zero
                                        detectDragGestures(
                                            onDragStart = {
                                                reach = Offset.Zero
                                                stretched = module.id
                                                trial = current
                                            },
                                            onDragEnd = {
                                                trial?.let { AngelControls.keep(context, it) }
                                                stretched = null
                                                trial = null
                                            },
                                            onDragCancel = {
                                                stretched = null
                                                trial = null
                                            },
                                        ) { change, amount ->
                                            change.consume()
                                            reach += amount
                                            val from = current.firstOrNull { it.id == module.id }
                                            if (from != null) {
                                                val wide = from.w + reach.x / pitchPx
                                                val tall = from.h + reach.y / pitchPx
                                                val span =
                                                    AngelControls.spans(module.id).minBy {
                                                        abs(it.w - wide) + abs(it.h - tall)
                                                    }
                                                val next =
                                                    AngelControls.place(
                                                        current,
                                                        from.copy(w = span.w, h = span.h),
                                                    )
                                                if (next != trial) {
                                                    trial = next
                                                    view.performHapticFeedback(
                                                        HapticFeedbackConstants.SEGMENT_TICK
                                                    )
                                                }
                                            }
                                        }
                                    },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Discs barely there on every cell that is free. Touching one ends the arranging. */
@Composable
private fun Holes(now: List<Module>, rows: Int, cell: Dp, pitch: Dp, onLeave: () -> Unit) {
    Canvas(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onLeave() } }) {
        val radius = cell.toPx() / 2
        for (y in 0 until rows) {
            for (x in 0 until AngelControls.COLUMNS) {
                if (now.any { it.touches(Module("", x, y, 1, 1)) }) continue
                drawCircle(
                    Color.White.copy(alpha = 0.09f),
                    radius,
                    Offset(pitch.toPx() * x + radius, pitch.toPx() * y + radius),
                )
            }
        }
    }
}

/** The edge, the minus and the drop of glass at the corner. They cover the piece meanwhile. */
@Composable
private fun Handles(
    module: Module,
    name: String,
    modifier: Modifier,
    onRemove: () -> Unit,
    /** They go away while something is being moved. */
    shown: Boolean,
    stretching: Modifier,
) {
    val remove = stringResource(R.string.angel_remove) + " " + name
    val resize = stringResource(R.string.angel_resize) + " " + name
    val big = module.w > 1 && module.h > 1
    val seen by animateFloatAsState(if (shown) 1f else 0f, tween(160), label = "seen")
    Box(modifier.graphicsLayer { alpha = seen }) {
        Canvas(Modifier.fillMaxSize()) {
            val line = 0.9.dp.toPx()
            val radius = if (big) 34.dp.toPx() else size.minDimension / 2
            drawRoundRect(
                Color.White.copy(alpha = 0.5f),
                Offset(line / 2, line / 2),
                Size(size.width - line, size.height - line),
                CornerRadius(radius - line / 2),
                Stroke(line),
            )
            val drop = drop(size, radius, 2.5.dp.toPx(), 13.dp.toPx())
            drawPath(drop, Color.White.copy(alpha = 0.14f))
            drawPath(drop, Color.White.copy(alpha = 0.75f), style = Stroke(line))
        }
        Box(
            Modifier.align(Alignment.BottomEnd)
                .size(if (big) 56.dp else 38.dp)
                .semantics { contentDescription = resize }
                .then(stretching)
        )
        Canvas(
            Modifier.offset((-11).dp, (-11).dp)
                .size(38.dp)
                .semantics { contentDescription = remove }
                .clickable(null, null, role = Role.Button, onClick = onRemove)
        ) {
            val line = 0.9.dp.toPx()
            val radius = 12.5.dp.toPx()
            drawCircle(Color.White.copy(alpha = 0.18f), radius)
            drawCircle(Color.White.copy(alpha = 0.75f), radius - line / 2, style = Stroke(line))
            val half = 5.dp.toPx()
            drawLine(
                Color.White,
                center - Offset(half, 0f),
                center + Offset(half, 0f),
                2.dp.toPx(),
                StrokeCap.Round,
            )
        }
    }
}

/** A thick curve that follows the last corner of something of that [size], as an outline. */
private fun drop(size: Size, radius: Float, inside: Float, thick: Float): Path {
    val r = radius - inside
    val middle = Offset(size.width - radius, size.height - radius)
    val bend = android.graphics.Path()
    bend.addArc(middle.x - r, middle.y - r, middle.x + r, middle.y + r, 20f, 36f)
    val pen =
        android.graphics.Paint().apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = thick
            strokeCap = android.graphics.Paint.Cap.ROUND
        }
    val outline = android.graphics.Path()
    pen.getFillPath(bend, outline)
    return outline.asComposePath()
}
