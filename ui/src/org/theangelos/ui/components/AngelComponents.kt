/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.theangelos.ui.glass.AngelBackdrop
import org.theangelos.ui.glass.angelGlass
import org.theangelos.ui.glass.angelSurface
import org.theangelos.ui.material.angelPainted
import org.theangelos.ui.material.rememberAngelPaint
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.SwitchForm
import org.theangelos.ui.theme.AngelSignals
import org.theangelos.ui.theme.AngelTheme

@Composable
fun AngelText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = AngelTheme.colors.textPrimary,
    size: TextUnit = 15.sp,
    weight: FontWeight = FontWeight.Normal,
    align: TextAlign = TextAlign.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    font: FontFamily = AngelTheme.type.text,
) {
    BasicText(
        text,
        modifier,
        TextStyle(
            color = color,
            fontSize = size,
            fontWeight = weight,
            fontFamily = font,
            lineHeight = size * 1.3f,
            textAlign = align,
        ),
        overflow = TextOverflow.Ellipsis,
        maxLines = maxLines,
    )
}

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
            .angelSurface(AngelTheme.shapes.large, AngelTheme.colors.card)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

/** One option of a mutually exclusive set. */
@Composable
fun AngelChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    font: FontFamily = AngelTheme.type.text,
) {
    val colors = AngelTheme.colors
    val paint = rememberAngelPaint(colors.accent)
    val source = remember { MutableInteractionSource() }
    val on by
        animateFloatAsState(
            if (selected) 1f else 0f,
            AngelTheme.motion.state(),
            label = "choice",
        )
    Box(
        modifier
            .pressScale(source)
            .angelSurface(AngelTheme.shapes.small, colors.control)
            .angelPainted(AngelTheme.shapes.small, paint, idle = false) { on }
            .selectable(selected, source, null, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        AngelText(
            label,
            color = if (selected) paint.ink else colors.textPrimary,
            size = 15.sp,
            weight = FontWeight.Medium,
            align = TextAlign.Center,
            maxLines = 2,
            font = font,
        )
    }
}

@Composable
fun AngelButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val paint = rememberAngelPaint(AngelTheme.colors.accent)
    val source = remember { MutableInteractionSource() }
    Box(
        modifier
            .pressScale(source)
            .angelPainted(AngelTheme.shapes.medium, paint) { 1f }
            .selectable(false, source, null, role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        AngelText(
            label,
            color = paint.ink,
            size = 15.sp,
            weight = FontWeight.SemiBold,
            align = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
fun AngelSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    description: String,
    modifier: Modifier = Modifier,
) {
    val colors = AngelTheme.colors
    val corners = AngelTheme.style[AngelOptions.SwitchCorners]
    val pill = AngelTheme.style[AngelOptions.SwitchStyle] == SwitchForm.PILL
    val source = remember { MutableInteractionSource() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val on by
        animateFloatAsState(if (checked) 1f else 0f, AngelTheme.motion.state(), label = "switch")
    Box(
        modifier
            .semantics { contentDescription = description }
            .toggleable(checked, source, null, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 9.dp)
            .size(if (pill) 62.dp else 54.dp, if (pill) 28.dp else 30.dp)
            .drawBehind {
                // The same frame that fills with paint in the menus of SystemUI.
                val full = on.coerceIn(0f, 1f)
                if (pill) {
                    val inset = 3.dp.toPx()
                    val width = 30.dp.toPx()
                    drawRoundRect(
                        lerp(colors.textPrimary.copy(alpha = 0.18f), AngelSignals.Green, full),
                        cornerRadius = CornerRadius(size.height / 2),
                    )
                    val at = (size.width - 2 * inset - width) * if (rtl) 1f - on else on
                    drawRoundRect(
                        Color.White,
                        Offset(inset + at, inset),
                        Size(width, size.height - 2 * inset),
                        CornerRadius(size.height / 2),
                    )
                    return@drawBehind
                }
                val corner = CornerRadius(corners.dp.toPx())
                val rim = 1.5.dp.toPx()
                drawRoundRect(colors.accent.copy(alpha = full), cornerRadius = corner)
                drawRoundRect(
                    colors.textSecondary.copy(alpha = 1f - full),
                    Offset(rim / 2, rim / 2),
                    Size(size.width - rim, size.height - rim),
                    corner,
                    Stroke(rim),
                )
                val margin = 6.dp.toPx()
                val side = size.height - 2 * margin
                val width = side * (0.36f + 0.64f * full)
                val travel = size.width - 2 * margin - width
                val left = margin + travel * if (rtl) 1f - on else on
                drawRoundRect(
                    lerp(colors.textSecondary, colors.onAccent, full),
                    Offset(left, margin),
                    Size(width, side),
                    CornerRadius((corners - 5).coerceAtLeast(0).dp.toPx()),
                )
            }
    )
}

/** Thick slider whose whole body is the track. */
@Composable
fun AngelBarSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    trackColor: Color = AngelTheme.colors.control,
    fillColor: Color = AngelTheme.colors.accent,
    shape: Shape = RoundedCornerShape(AngelTheme.shapes.mediumRadius),
    onTap: (() -> Unit)? = null,
    onValueChangeFinished: () -> Unit = {},
    content: @Composable BoxScope.() -> Unit = {},
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val change by rememberUpdatedState(onValueChange)
    val finished by rememberUpdatedState(onValueChangeFinished)
    val tapped by rememberUpdatedState(onTap)
    val current by rememberUpdatedState(value)

    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .sliderSemantics(value, description, { change(it) }, { finished() })
            .angelGauge(shape, vertical = false, trackColor, fillColor) { current }
            .pointerInput(rtl) {
                detectTapGestures { tap ->
                    val action = tapped
                    if (action != null) {
                        action()
                    } else {
                        val fraction = (tap.x / size.width).coerceIn(0f, 1f)
                        change(if (rtl) 1f - fraction else fraction)
                        finished()
                    }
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
            },
        content = content,
    )
}

internal fun Modifier.sliderSemantics(
    value: Float,
    description: String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) = semantics {
    contentDescription = description
    progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(0f, 1f), 0f..1f)
    setProgress { target ->
        onValueChange(target.coerceIn(0f, 1f))
        onValueChangeFinished()
        true
    }
}

@Composable
internal fun Modifier.pressScale(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val depth = AngelTheme.style[AngelOptions.MotionPress] / 100f
    val scale =
        animateFloatAsState(
            if (pressed) 1f - depth else 1f,
            AngelTheme.motion.press(),
            label = "press",
        )
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}
