/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.app.UiModeManager
import android.content.res.Configuration
import android.hardware.display.ColorDisplayManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.systemui.qs.composefragment.viewmodel.QSFragmentComposeViewModel
import kotlin.math.roundToInt
import org.theangelos.ui.R
import org.theangelos.ui.components.AngelGlyph
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.components.angelCrystal
import org.theangelos.ui.components.angelSwell
import org.theangelos.ui.theme.AngelSignals

/**
 * The brightness or the volume with the whole screen. The slider travels from where it was,
 * [from], to the middle; its glyph waits over it, and what goes with it, below.
 */
@Composable
internal fun AngelBigSlider(
    brightness: Boolean,
    viewModel: QSFragmentComposeViewModel,
    growth: State<Float>,
    from: () -> LayoutCoordinates?,
    modifier: Modifier,
    onClose: () -> Unit,
) {
    val screen = LocalConfiguration.current.screenHeightDp
    var root by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // The panel starts 20 dp under the edge of the screen.
    fun down(part: Float) = (screen * part - 20f).dp
    val late = Modifier.graphicsLayer { alpha = ((growth.value - 0.35f) / 0.65f).coerceIn(0f, 1f) }
    Box(modifier.onGloballyPositioned { root = it }.clickable(null, null) { onClose() }) {
        AngelGlyph(
            if (brightness) R.drawable.angel_glyph_sun else R.drawable.angel_glyph_volume,
            Color.White,
            Modifier.align(Alignment.TopCenter).offset(y = down(0.174f) - 17.dp).then(late).size(34.dp),
        )
        val place =
            Modifier.layout { measurable, constraints ->
                val wide = 134.dp.toPx()
                val tall = 354.dp.toPx()
                val middle = Offset(constraints.maxWidth / 2f, down(0.494f).toPx())
                val end = Rect(middle - Offset(wide / 2, tall / 2), Size(wide, tall))
                val spot = from()?.takeIf { it.isAttached }
                val home = root?.takeIf { it.isAttached }
                val start =
                    if (spot != null && home != null) home.localBoundingBoxOf(spot, false) else end
                val box = lerp(start, end, growth.value)
                val placeable =
                    measurable.measure(
                        Constraints.fixed(
                            box.width.roundToInt().coerceAtLeast(1),
                            box.height.roundToInt().coerceAtLeast(1),
                        )
                    )
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place(box.left.roundToInt(), box.top.roundToInt())
                }
            }
        if (brightness) {
            val slider = viewModel.containerViewModel.brightnessSliderViewModel
            AngelBrightness(slider, vertical = true, place, bare = true)
            Row(
                Modifier.fillMaxWidth().offset(y = down(0.832f) - 27.dp).then(late),
                Arrangement.Center,
            ) {
                val context = LocalContext.current
                val night = LocalConfiguration.current.uiMode and Configuration.UI_MODE_NIGHT_MASK
                Choice(
                    R.drawable.angel_glyph_dark,
                    stringResource(R.string.angel_dark_mode),
                    night == Configuration.UI_MODE_NIGHT_YES,
                    Color.White,
                    Color.Black,
                ) {
                    context
                        .getSystemService(UiModeManager::class.java)
                        ?.setNightModeActivated(night != Configuration.UI_MODE_NIGHT_YES)
                }
                val warm = remember { context.getSystemService(ColorDisplayManager::class.java) }
                var isWarm by remember { mutableStateOf(warm?.isNightDisplayActivated == true) }
                Choice(
                    R.drawable.angel_glyph_night,
                    stringResource(R.string.angel_night_shift),
                    isWarm,
                    AngelSignals.Orange,
                    Color.White,
                ) {
                    if (warm?.setNightDisplayActivated(!isWarm) == true) isWarm = !isWarm
                }
                Choice(
                    R.drawable.angel_glyph_sun,
                    stringResource(R.string.angel_auto_brightness),
                    slider.autoMode,
                    AngelSignals.Blue,
                    Color.White,
                ) {
                    slider.onIconClick()
                }
            }
        } else {
            AngelVolume(vertical = true, place, bare = true)
        }
    }
}

@Composable
private fun Choice(
    glyph: Int,
    name: String,
    on: Boolean,
    paint: Color,
    ink: Color,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Column(
        Modifier.width(110.dp)
            .semantics(mergeDescendants = true) { contentDescription = name }
            .clickable(source, null, role = Role.Switch, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(54.dp).angelSwell(source).then(
                if (on) Modifier.background(paint, CircleShape) else Modifier.angelCrystal(CircleShape)
            ),
            contentAlignment = Alignment.Center,
        ) {
            AngelGlyph(glyph, if (on) ink else Color.White, Modifier.fillMaxSize(0.5f))
        }
        AngelText(
            name,
            // The longest one is a bit wider than its place, and there is room beside it.
            Modifier.padding(top = 7.dp).wrapContentWidth(unbounded = true),
            color = Color.White,
            size = 13.sp,
            weight = FontWeight.SemiBold,
            align = TextAlign.Center,
            maxLines = 1,
        )
        AngelText(
            stringResource(if (on) R.string.angel_state_on else R.string.angel_state_off),
            color = Color.White,
            size = 13.sp,
            align = TextAlign.Center,
            maxLines = 1,
        )
    }
}
