/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.theangelos.ui.glass.AngelBackdrop
import org.theangelos.ui.glass.angelGlass
import org.theangelos.ui.theme.AngelMotion
import org.theangelos.ui.theme.AngelTheme

@Composable
fun AngelGlassSurface(
    backdrop: AngelBackdrop?,
    modifier: Modifier = Modifier,
    radius: Dp = AngelTheme.shapes.largeRadius,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.angelGlass(backdrop, radius), content = content)
}

@Composable
fun AngelCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(AngelTheme.shapes.large)
            .background(AngelTheme.colors.card)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

/** Control centre tile: a label and its state, filled with the accent while on. */
@Composable
fun AngelToggleTile(
    label: String,
    state: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AngelTheme.colors
    val source = remember { MutableInteractionSource() }
    val fill by
        animateColorAsState(
            if (checked) colors.accent else colors.control,
            AngelMotion.state(),
            label = "tileFill",
        )
    val ink = if (checked) colors.onAccent else colors.textPrimary
    Column(
        modifier
            .pressScale(source)
            .clip(AngelTheme.shapes.medium)
            .drawBehind { drawRect(fill) }
            .toggleable(checked, source, null, role = Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = 72.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(label, color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(state, color = ink, fontSize = 13.sp)
    }
}

/** One option of a mutually exclusive set. */
@Composable
fun AngelChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AngelTheme.colors
    val source = remember { MutableInteractionSource() }
    val fill by
        animateColorAsState(
            if (selected) colors.accent else colors.control,
            AngelMotion.state(),
            label = "choiceFill",
        )
    Box(
        modifier
            .pressScale(source)
            .clip(AngelTheme.shapes.small)
            .drawBehind { drawRect(fill) }
            .selectable(selected, source, null, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) colors.onAccent else colors.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** Thick slider whose whole body is the track, as in brightness and volume. */
@Composable
fun AngelBarSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 52.dp,
    onValueChangeFinished: () -> Unit = {},
) {
    val colors = AngelTheme.colors
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val change by rememberUpdatedState(onValueChange)
    val finished by rememberUpdatedState(onValueChangeFinished)
    val current by rememberUpdatedState(value)

    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                setProgress { target ->
                    change(target.coerceIn(0f, 1f))
                    finished()
                    true
                }
            }
            .clip(AngelTheme.shapes.medium)
            .background(colors.control)
            .pointerInput(rtl) {
                detectTapGestures { tap ->
                    val fraction = (tap.x / size.width).coerceIn(0f, 1f)
                    change(if (rtl) 1f - fraction else fraction)
                    finished()
                }
            }
            .pointerInput(rtl) {
                // Relative dragging: touching the bar never makes the value jump.
                var dragged = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragged = current },
                    onDragEnd = { finished() },
                    onDragCancel = { finished() },
                ) { _, delta ->
                    dragged = (dragged + (if (rtl) -delta else delta) / size.width).coerceIn(0f, 1f)
                    change(dragged)
                }
            }
            .drawBehind {
                val filled = size.width * value.coerceIn(0f, 1f)
                drawRect(
                    colors.accent,
                    topLeft = Offset(if (rtl) size.width - filled else 0f, 0f),
                    size = Size(filled, size.height),
                )
            }
    )
}

@Composable
private fun Modifier.pressScale(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by
        animateFloatAsState(if (pressed) 0.96f else 1f, AngelMotion.press(), label = "press")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
