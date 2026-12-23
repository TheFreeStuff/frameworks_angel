/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.systemui.common.ui.compose.Icon
import com.android.systemui.volume.dialog.sliders.ui.viewmodel.VolumeDialogOverscrollViewModel
import com.android.systemui.volume.dialog.sliders.ui.viewmodel.VolumeDialogSliderViewModel
import org.theangelos.ui.components.AngelPillar
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.TilePalette
import org.theangelos.ui.theme.AngelPigments
import org.theangelos.ui.theme.AngelTheme
import org.theangelos.ui.theme.contentColorOn

/** The volume slider next to the buttons, painted like those of the control centre. */
@Composable
fun AngelVolumeDialogSlider(
    viewModel: VolumeDialogSliderViewModel,
    overscrollViewModel: VolumeDialogOverscrollViewModel,
) {
    val collected by viewModel.state.collectAsStateWithLifecycle(null)
    val state = collected ?: return
    val range = state.valueRange
    val span = (range.endInclusive - range.start).coerceAtLeast(1f)
    var dragged by remember { mutableStateOf<Float?>(null) }
    val value = dragged ?: ((state.value - range.start) / span)

    AngelTheme {
        val colorful = AngelTheme.style[AngelOptions.TileColors] == TilePalette.COLORFUL
        val fill = if (colorful) AngelPigments.Sanguine else AngelTheme.colors.accent
        AngelPillar(
            value,
            onValueChange = { target ->
                if (!state.isDisabled) {
                    if (dragged == null) viewModel.onSliderDragStarted()
                    dragged = target
                    val level = range.start + target.coerceIn(0f, 1f) * span
                    overscrollViewModel.setSlider(level, range.start, range.endInclusive)
                    viewModel.setStreamVolume(level, true)
                }
            },
            onValueChangeFinished = {
                dragged?.let {
                    viewModel.onSliderChangeFinished(range.start + it.coerceIn(0f, 1f) * span)
                    viewModel.onSliderDragFinished()
                }
                dragged = null
            },
            onTap = {},
            state.label,
            pillarShape(),
            Modifier.fillMaxSize().pointerInput(viewModel) {
                // Touches keep the dialog on screen.
                awaitPointerEventScope {
                    while (true) viewModel.onTouchEvent(awaitPointerEvent(PointerEventPass.Initial))
                }
            },
            fill,
        ) {
            Icon(
                icon = state.icon,
                tint = if (value > 0.12f) contentColorOn(fill) else AngelTheme.colors.textPrimary,
                modifier =
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp).size(22.dp),
            )
        }
    }
}
