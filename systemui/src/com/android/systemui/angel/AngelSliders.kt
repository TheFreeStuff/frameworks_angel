/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.app.tracing.coroutines.launchTraced as launch
import com.android.compose.ui.graphics.painter.rememberDrawablePainter
import com.android.systemui.brightness.domain.model.GammaBrightness
import com.android.systemui.brightness.ui.viewmodel.BrightnessSliderViewModel
import com.android.systemui.brightness.ui.viewmodel.Drag
import com.android.systemui.res.R
import com.android.systemui.util.policy.PolicyRestriction
import kotlin.math.roundToInt
import org.theangelos.ui.R as AngelR
import org.theangelos.ui.components.AngelBarSlider
import org.theangelos.ui.components.AngelGlyph
import org.theangelos.ui.components.AngelPillar
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.ControlLayout
import org.theangelos.ui.settings.PartInk
import org.theangelos.ui.settings.SliderShape
import org.theangelos.ui.settings.TilePalette
import org.theangelos.ui.theme.AngelPigments
import org.theangelos.ui.theme.AngelSignals
import org.theangelos.ui.theme.AngelTheme
import org.theangelos.ui.theme.contentColorOn
import org.theangelos.ui.theme.controlPigment

/** Brightness. A tap switches automatic brightness. */
@Composable
internal fun AngelBrightness(
    viewModel: BrightnessSliderViewModel,
    vertical: Boolean,
    modifier: Modifier = Modifier,
    /** Without its glyph, which is somewhere else. */
    bare: Boolean = false,
    onHold: (() -> Unit)? = null,
) {
    val gamma = viewModel.currentBrightness.value
    val min = viewModel.minBrightness.value
    val span = (viewModel.maxBrightness.value - min).coerceAtLeast(1)
    val scope = rememberCoroutineScope()
    val restriction by
        viewModel.policyRestriction.collectAsStateWithLifecycle(PolicyRestriction.NoRestriction)
    val overridden by viewModel.brightnessOverriddenByWindow.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var dragged by remember { mutableStateOf<Float?>(null) }
    val value = dragged ?: ((gamma - min).toFloat() / span)

    fun toGamma(fraction: Float) = GammaBrightness(min + (fraction * span).roundToInt())

    AngelSlider(
        vertical = vertical,
        value = value,
        icon =
            if (AngelTheme.style[AngelOptions.Layout] == ControlLayout.GRID) AngelR.drawable.angel_glyph_sun
            else if (viewModel.autoMode) R.drawable.ic_qs_brightness_auto_on
            else BrightnessSliderViewModel.getIconForPercentage(value.coerceIn(0f, 1f) * 100f),
        description = stringResource(R.string.accessibility_brightness),
        fill = sliderPaint(AngelPigments.Naples, AngelTheme.style[AngelOptions.InkBrightness]),
        signal = AngelSignals.Yellow,
        onValueChange = {
            if (restriction is PolicyRestriction.NoRestriction && !overridden) {
                dragged = it
                scope.launch { viewModel.onDrag(Drag.Dragging(toGamma(it))) }
            }
        },
        onValueChangeFinished = {
            val last = dragged
            if (last != null) {
                scope.launch {
                    viewModel.onDrag(Drag.Stopped(toGamma(last)))
                    dragged = null
                }
            } else if (overridden) {
                viewModel.showToast(
                    context,
                    com.android.internal.R.string.brightness_unable_adjust_msg,
                )
            }
            viewModel.emitBrightnessTouchForFalsing()
        },
        onTap = {
            val current = restriction
            if (current is PolicyRestriction.Restricted) {
                viewModel.showPolicyRestrictionDialog(current)
            } else {
                viewModel.onIconClick()
            }
        },
        modifier = modifier,
        bare = bare,
        onHold = onHold,
    )
}

/** Media volume. A tap mutes and restores it. */
@Composable
internal fun AngelVolume(
    vertical: Boolean,
    modifier: Modifier = Modifier,
    bare: Boolean = false,
    onHold: (() -> Unit)? = null,
) {
    val volume = rememberMediaVolume()
    AngelSlider(
        vertical = vertical,
        value = volume.fraction,
        icon =
            when {
                AngelTheme.style[AngelOptions.Layout] == ControlLayout.GRID ->
                    when {
                        volume.fraction <= 0f -> AngelR.drawable.angel_glyph_volume_mute
                        volume.fraction < 0.5f -> AngelR.drawable.angel_glyph_volume_low
                        else -> AngelR.drawable.angel_glyph_volume
                    }
                volume.fraction <= 0f -> R.drawable.ic_volume_media_mute
                volume.fraction < 0.5f -> R.drawable.ic_volume_media_low
                else -> R.drawable.ic_volume_media
            },
        description = stringResource(R.string.stream_music),
        fill = sliderPaint(AngelPigments.Sanguine, AngelTheme.style[AngelOptions.InkVolume]),
        signal = AngelSignals.Cyan,
        onValueChange = volume::drag,
        onValueChangeFinished = volume::settle,
        onTap = volume::toggleMute,
        modifier = modifier,
        bare = bare,
        onHold = onHold,
    )
}

/** The volume lying down, between its two loudspeakers. */
@Composable
internal fun AngelVolumeLine(modifier: Modifier = Modifier) {
    val volume = rememberMediaVolume()
    val ink = AngelTheme.colors.textPrimary
    Row(modifier, Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
        AngelGlyph(AngelR.drawable.angel_glyph_speaker, ink, Modifier.size(17.dp))
        AngelLine(
            { volume.fraction },
            stringResource(R.string.stream_music),
            Modifier.weight(1f),
            thick = 8.dp,
            onValueChange = volume::drag,
            onValueChangeFinished = volume::settle,
        )
        AngelGlyph(AngelR.drawable.angel_glyph_volume, ink, Modifier.size(19.dp))
    }
}

/** A line that fills up, and that follows the finger from wherever it is touched. */
@Composable
internal fun AngelLine(
    value: () -> Float,
    description: String,
    modifier: Modifier,
    thick: Dp,
    enabled: Boolean = true,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    val ink = AngelTheme.colors.textPrimary
    val read by rememberUpdatedState(value)
    val change by rememberUpdatedState(onValueChange)
    val finish by rememberUpdatedState(onValueChangeFinished)
    Canvas(
        modifier
            .height(28.dp)
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(read().coerceIn(0f, 1f), 0f..1f)
                if (enabled) {
                    setProgress {
                        change(it.coerceIn(0f, 1f))
                        finish()
                        true
                    }
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                var at = 0f
                detectHorizontalDragGestures(
                    onDragStart = { at = read() },
                    onDragEnd = { finish() },
                    onDragCancel = { finish() },
                ) { touch, by ->
                    touch.consume()
                    at += by / size.width
                    change(at.coerceIn(0f, 1f))
                }
            }
    ) {
        val tall = thick.toPx()
        val top = (size.height - tall) / 2
        val round = CornerRadius(tall / 2)
        drawRoundRect(ink.copy(alpha = 0.42f), Offset(0f, top), Size(size.width, tall), round)
        clipRect(right = size.width * read().coerceIn(0f, 1f)) {
            drawRoundRect(ink, Offset(0f, top), Size(size.width, tall), round)
        }
    }
}

@Composable
private fun AngelSlider(
    vertical: Boolean,
    value: Float,
    @DrawableRes icon: Int,
    description: String,
    fill: Color,
    /** The glyph on top of the paint, in the palette of signals. */
    signal: Color,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    onTap: () -> Unit,
    modifier: Modifier,
    bare: Boolean,
    onHold: (() -> Unit)?,
) {
    val colors = AngelTheme.colors
    val style = AngelTheme.style
    // The icon sits where the fill starts, so its color follows whether the fill covers it.
    val covered = value > if (vertical) 0.14f else 0.09f
    val ink =
        when {
            !covered -> colors.textPrimary
            style[AngelOptions.TileColors] == TilePalette.SIGNAL -> signal
            else -> contentColorOn(fill)
        }
    val context = LocalContext.current
    val glyph: @Composable (Modifier) -> Unit = { place ->
        Image(
            // Some of these icons are state lists, which painterResource does not support.
            rememberDrawablePainter(remember(context, icon) { context.getDrawable(icon) }),
            contentDescription = null,
            modifier = place.size(26.dp),
            colorFilter = ColorFilter.tint(ink),
        )
    }
    // Written in two inks, which meet exactly where the paint ends.
    val percent: @Composable BoxScope.(Alignment, PaddingValues) -> Unit = { place, margin ->
        if (style[AngelOptions.SliderPercent]) {
            val shown = value.coerceIn(0f, 1f)
            for (painted in listOf(true, false)) {
                Box(
                    Modifier.matchParentSize().drawWithContent {
                        val edge = if (vertical) size.height * (1 - shown) else size.width * shown
                        val before = painted != vertical
                        clipRect(
                            left = if (vertical || before) 0f else edge,
                            top = if (!vertical || before) 0f else edge,
                            right = if (vertical || !before) size.width else edge,
                            bottom = if (!vertical || !before) size.height else edge,
                        ) {
                            this@drawWithContent.drawContent()
                        }
                    }
                ) {
                    AngelText(
                        "${(shown * 100).roundToInt()}",
                        Modifier.align(place)
                            .padding(margin)
                            .then(if (painted) Modifier.clearAndSetSemantics {} else Modifier),
                        color = if (painted) contentColorOn(fill) else colors.textPrimary,
                        size = 20.sp,
                        weight = FontWeight.Bold,
                        font = AngelTheme.type.display,
                    )
                }
            }
        }
    }
    if (vertical) {
        AngelPillar(
            value,
            onValueChange,
            onValueChangeFinished,
            onTap,
            description,
            pillarShape(),
            modifier,
            fill,
            onHold,
        ) {
            percent(Alignment.TopCenter, PaddingValues(top = 20.dp))
            if (!bare) glyph(Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp))
        }
    } else {
        AngelBarSlider(
            value,
            onValueChange,
            description,
            modifier,
            trackColor = colors.glass,
            fillColor = fill,
            shape =
                when (style[AngelOptions.SliderForm]) {
                    SliderShape.BLOCK -> RoundedCornerShape(AngelTheme.shapes.smallRadius)
                    // An arch lying down would only look like a mistake.
                    else -> RoundedCornerShape(50)
                },
            onTap = onTap,
            onValueChangeFinished = onValueChangeFinished,
        ) {
            glyph(Modifier.align(Alignment.CenterStart).padding(start = 18.dp))
            percent(Alignment.CenterEnd, PaddingValues(end = 20.dp))
        }
    }
}

/** White in the palette of signals, where only the glyph has a color. */
@Composable
private fun sliderPaint(own: Color, ink: PartInk): Color =
    if (ink == PartInk.OWN && AngelTheme.style[AngelOptions.TileColors] == TilePalette.SIGNAL) {
        Color.White
    } else {
        controlPigment(own, ink)
    }

/** The form the user chose for upright sliders. */
@Composable
internal fun pillarShape(): Shape {
    val block = AngelTheme.shapes.smallRadius
    return when (AngelTheme.style[AngelOptions.SliderForm]) {
        SliderShape.ARCH -> RoundedCornerShape(TopRound, TopRound, block, block)
        SliderShape.CAPSULE -> RoundedCornerShape(50)
        SliderShape.BLOCK -> RoundedCornerShape(block)
    }
}

/** More than half of any slider's width, so the top corners meet in a semicircle. */
private val TopRound = 200.dp

@Stable
private class MediaVolume(private val audio: AudioManager) {
    private val min = audio.getStreamMinVolume(STREAM)
    private val span = (audio.getStreamMaxVolume(STREAM) - min).coerceAtLeast(1)
    private var dragging = false

    var fraction by mutableFloatStateOf(read())
        private set

    fun refresh() {
        if (!dragging) fraction = read()
    }

    fun drag(target: Float) {
        dragging = true
        // The bar follows the finger; the stream only has a few steps.
        fraction = target
        val step = min + (target * span).roundToInt()
        if (step != audio.getStreamVolume(STREAM)) audio.setStreamVolume(STREAM, step, 0)
    }

    fun settle() {
        dragging = false
        refresh()
    }

    fun toggleMute() {
        audio.adjustStreamVolume(STREAM, AudioManager.ADJUST_TOGGLE_MUTE, 0)
        refresh()
    }

    private fun read(): Float =
        if (audio.isStreamMute(STREAM)) 0f
        else (audio.getStreamVolume(STREAM) - min).toFloat() / span

    private companion object {
        const val STREAM = AudioManager.STREAM_MUSIC
    }
}

@Composable
private fun rememberMediaVolume(): MediaVolume {
    val context = LocalContext.current.applicationContext
    val volume = remember(context) { MediaVolume(context.getSystemService(AudioManager::class.java)!!) }
    DisposableEffect(context, volume) {
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = volume.refresh()
            }
        val filter =
            IntentFilter(AudioManager.VOLUME_CHANGED_ACTION).apply {
                addAction(AudioManager.STREAM_MUTE_CHANGED_ACTION)
            }
        context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        volume.refresh()
        onDispose { context.unregisterReceiver(receiver) }
    }
    return volume
}
