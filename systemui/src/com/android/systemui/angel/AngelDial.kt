/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.theangelos.ui.R
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.theme.AngelTheme
import org.theangelos.ui.theme.fontFamily

/** A rule of minutes that slides under a mark, and what starts the timer. It is in the island. */
@Composable
internal fun AngelDial(onStart: (Int) -> Unit) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val at = remember { Animatable(FIRST).apply { updateBounds(1f, LAST) } }
    val pitch = view.resources.displayMetrics.density * PITCH
    val minutes = at.value.roundToInt()
    val measurer = rememberTextMeasurer()
    val family = fontFamily(AngelTheme.style[AngelOptions.TextFont])
    LaunchedEffect(Unit) {
        snapshotFlow { at.value.roundToInt() }.distinctUntilChanged().drop(1).collect {
            view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK)
        }
    }
    val name = stringResource(R.string.angel_action_timer)
    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier.padding(horizontal = 18.dp)
                .fillMaxWidth()
                .height(122.dp)
                .semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(minutes.toFloat(), 1f..LAST)
                    setProgress { scope.launch { at.snapTo(it.roundToInt().toFloat()) }; true }
                }
                .draggable(
                    rememberDraggableState { by -> scope.launch { at.snapTo(at.value - by / pitch) } },
                    Orientation.Horizontal,
                    onDragStopped = { speed ->
                        at.animateDecay(-speed / pitch, exponentialDecay(1.4f))
                        at.animateTo(at.value.roundToInt().toFloat(), spring(1f, 400f))
                    },
                )
                // Its two ends fade away.
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        ) {
            val middle = size.width / 2
            val around = middle / pitch
            for (n in ceil(at.value - around).toInt().coerceAtLeast(0)..floor(at.value + around).toInt()) {
                if (n > LAST) break
                val x = middle + (n - at.value) * pitch
                val ink = if (n <= at.value + 0.5f) ORANGE else ORANGE.copy(alpha = 0.4f)
                drawLine(ink, Offset(x, 67.5.dp.toPx()), Offset(x, 98.5.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
                if (n % 5 == 0) {
                    val text =
                        measurer.measure(
                            n.toString(),
                            TextStyle(
                                color = ink,
                                fontSize = 14.sp,
                                fontWeight = if (n <= at.value + 0.5f) FontWeight.SemiBold else FontWeight.Normal,
                                fontFamily = family,
                            ),
                        )
                    drawText(text, topLeft = Offset(x - text.size.width / 2f, 50.dp.toPx() - text.size.height / 2f))
                }
            }
            val mark = Path()
            mark.moveTo(middle, 107.dp.toPx())
            mark.lineTo(middle - 6.dp.toPx(), 117.dp.toPx())
            mark.lineTo(middle + 6.dp.toPx(), 117.dp.toPx())
            mark.close()
            drawPath(mark, ORANGE)
            drawRect(
                Brush.horizontalGradient(
                    0f to Color.Transparent, 0.16f to Color.Black, 0.84f to Color.Black, 1f to Color.Transparent,
                ),
                blendMode = BlendMode.DstIn,
            )
        }
        Box(
            Modifier.align(Alignment.BottomStart)
                .padding(start = 24.dp, bottom = 10.dp)
                .height(44.dp)
                .background(ORANGE.copy(alpha = 0.18f), CircleShape)
                .clickable(null, null, role = Role.Button) { onStart(minutes) }
                .padding(horizontal = 15.dp),
            Alignment.Center,
        ) {
            AngelText(stringResource(R.string.angel_timer_start), color = ORANGE, size = 16.sp, weight = FontWeight.Medium)
        }
        AngelText(
            "$minutes:00",
            Modifier.align(Alignment.BottomEnd).offset(y = (-3).dp).padding(end = 26.dp),
            color = ORANGE,
            size = 46.sp,
            weight = FontWeight.Light,
        )
    }
}

private val ORANGE = Color(0xFFFF9230)
/** From a minute to the next one, in dp. */
private const val PITCH = 9.8f
private const val FIRST = 15f
private const val LAST = 120f
