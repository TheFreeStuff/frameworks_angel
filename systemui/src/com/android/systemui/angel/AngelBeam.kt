/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.content.Context
import android.graphics.RuntimeShader
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.util.Log
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import org.theangelos.ui.R

/** The light of the camera: whether it is on, and how much where the phone can tell. */
internal class AngelTorch(context: Context, private val handler: Handler, private val lit: (Boolean) -> Unit) {
    private val cameras = context.getSystemService(CameraManager::class.java)!!
    private var id: String? = null
    private var steps = 1

    var isOn by mutableStateOf(false)
        private set

    /** From 0 to 1. It is remembered while it is off. */
    var level by mutableFloatStateOf(1f)
        private set

    private val listener =
        object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(camera: String, on: Boolean) {
                if (camera != id || isOn == on) return
                isOn = on
                lit(on)
            }

            override fun onTorchStrengthLevelChanged(camera: String, now: Int) {
                if (camera == id && steps > 1) level = now / steps.toFloat()
            }
        }

    fun start() {
        try {
            id =
                cameras.cameraIdList.firstOrNull {
                    val traits = cameras.getCameraCharacteristics(it)
                    traits[CameraCharacteristics.FLASH_INFO_AVAILABLE] == true &&
                        traits[CameraCharacteristics.LENS_FACING] == CameraCharacteristics.LENS_FACING_BACK
                }
            steps =
                id?.let {
                    cameras.getCameraCharacteristics(it)[CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL]
                } ?: 1
            cameras.registerTorchCallback(listener, handler)
        } catch (e: CameraAccessException) {
            Log.w(TAG, "The light cannot be followed", e)
        }
    }

    fun stop() = cameras.unregisterTorchCallback(listener)

    /** Whether there is something between all and nothing. */
    val hasLevels
        get() = steps > 1

    /** Returns whether something changed in the light itself. */
    fun shine(value: Float): Boolean {
        val camera = id ?: return false
        try {
            if (value <= 0.02f) {
                if (!isOn) return false
                cameras.setTorchMode(camera, false)
                return true
            }
            if (!hasLevels) {
                if (isOn) return false
                cameras.setTorchMode(camera, true)
                return true
            }
            val step = (value * steps).roundToInt().coerceIn(1, steps)
            if (isOn && step == (level * steps).roundToInt()) return false
            cameras.turnOnTorchWithStrengthLevel(camera, step)
            return true
        } catch (e: CameraAccessException) {
            // A camera that is in use keeps its light.
            Log.w(TAG, "The light does not answer", e)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "The light does not answer", e)
        }
        return false
    }

    private companion object {
        const val TAG = "AngelTorch"
    }
}

/** The beam of the light, which gets as long as the finger wants. */
@Composable
internal fun AngelBeam(torch: AngelTorch) {
    val view = LocalView.current
    /** Where the finger has it, or less than nothing when there is none. */
    var held by remember { mutableFloatStateOf(-1f) }
    val rest = if (torch.isOn) (if (torch.hasLevels) torch.level else 1f) else 0f
    val level by
        animateFloatAsState(if (held >= 0f) held else rest, spring(0.9f, if (held >= 0f) 2000f else 220f), label = "beam")
    val before by rememberUpdatedState(rest)
    val beam = remember { RuntimeShader(BEAM) }
    val brush = remember { ShaderBrush(beam) }
    val name = stringResource(R.string.angel_cover_torch)

    fun shine(value: Float) {
        if (torch.shine(value)) view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK)
    }

    Canvas(
        Modifier.fillMaxSize()
            .semantics {
                contentDescription = name
                progressBarRangeInfo = ProgressBarRangeInfo(before, 0f..1f)
                setProgress {
                    torch.shine(it)
                    true
                }
            }
            .pointerInput(torch) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val from = before
                    var way = 0f
                    var moved = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        way -= change.positionChange().y
                        change.consume()
                        if (!moved && abs(way) > viewConfiguration.touchSlop) moved = true
                        if (moved) {
                            held = (from + way / (REACH * density)).coerceIn(0f, 1f)
                            if (torch.hasLevels) shine(held)
                        }
                        if (!change.pressed) break
                    }
                    if (!moved) shine(if (from > 0f) 0f else if (torch.hasLevels) torch.level else 1f)
                    else shine(if (torch.hasLevels) held else if (held > 0.5f) 1f else 0f)
                    held = -1f
                }
            }
    ) {
        val u = 1.dp.toPx()
        val source = Offset(size.width / 2, SOURCE * u)
        if (level > 0.005f) {
            beam.setFloatUniform("source", source.x, source.y)
            beam.setFloatUniform("reach", REACH * u)
            beam.setFloatUniform("level", level)
            drawRect(brush)
        }
        arcs(source, level, u)
        body(source, level, u)
    }
}

/** The line that ends the light, the dots of where it could get and the little sun at its side. */
private fun DrawScope.arcs(source: Offset, level: Float, u: Float) {
    fun arc(radius: Float, color: Color, stroke: Stroke) =
        drawArc(
            color,
            -90f - SPAN,
            2 * SPAN,
            false,
            source - Offset(radius, radius),
            Size(2 * radius, 2 * radius),
            style = stroke,
        )
    if (level < 0.02f) {
        val y = source.y - 9 * u
        drawLine(Color(0xFF8E97AD), Offset(source.x - 9 * u, y), Offset(source.x + 9 * u, y), 1.2f * u, StrokeCap.Round)
        return
    }
    val radius = (13 + (REACH - 13) * level) * u
    if (level < 0.97f) {
        val dots = PathEffect.dashPathEffect(floatArrayOf(0.01f, 6.2f * u))
        val seen = ((0.97f - level) * 12f).coerceIn(0f, 1f)
        arc(REACH * u, Color.White.copy(alpha = 0.6f * seen), Stroke(1.5f * u, cap = StrokeCap.Round, pathEffect = dots))
    }
    arc(radius, Color.White.copy(alpha = 0.92f), Stroke(1.5f * u, cap = StrokeCap.Round))
    val side = 45 * PI.toFloat() / 180
    val sun = source + Offset(sin(side) * radius, -cos(side) * radius)
    val ink = Color.White.copy(alpha = 0.85f)
    drawCircle(ink, 3.6f * u, sun, style = Stroke(1.2f * u))
    for (i in 0 until 8) {
        val turn = i * PI.toFloat() / 4
        drawCircle(ink, 0.85f * u, sun + Offset(sin(turn) * 7.6f * u, -cos(turn) * 7.6f * u))
    }
}

private fun DrawScope.body(source: Offset, level: Float, u: Float) {
    val on = (level * 3f).coerceIn(0f, 1f)
    val x = source.x
    val top = source.y + 12 * u
    val light =
        Brush.verticalGradient(
            listOf(lerp(Color(0xFF242E47), Color.White, on), lerp(Color(0xFF242E47), Color(0xFFC9B6FF), on)),
            top,
            top + 62 * u,
        )
    val edge = lerp(Color(0xFF56648A), Color.White, on)
    val neck =
        Path().apply {
            moveTo(x - 14.2f * u, top + 9.6f * u)
            lineTo(x + 14.2f * u, top + 9.6f * u)
            cubicTo(x + 14.2f * u, top + 17 * u, x + 8.5f * u, top + 18 * u, x + 8.5f * u, top + 25 * u)
            lineTo(x + 8.5f * u, top + 58 * u)
            quadraticTo(x + 8.5f * u, top + 62 * u, x + 4.5f * u, top + 62 * u)
            lineTo(x - 4.5f * u, top + 62 * u)
            quadraticTo(x - 8.5f * u, top + 62 * u, x - 8.5f * u, top + 58 * u)
            lineTo(x - 8.5f * u, top + 25 * u)
            cubicTo(x - 8.5f * u, top + 18 * u, x - 14.2f * u, top + 17 * u, x - 14.2f * u, top + 9.6f * u)
            close()
        }
    val line = Stroke(0.9f * u)
    drawPath(neck, light)
    drawPath(neck, edge, style = line)
    val head = Offset(x - 14.2f * u, top)
    val round = CornerRadius(2.4f * u)
    drawRoundRect(light, head, Size(28.4f * u, 7.4f * u), round)
    drawRoundRect(edge, head, Size(28.4f * u, 7.4f * u), round, line)
}

// Measured on the real one, in points: a card of 236 by 334.
internal const val BEAM_WIDTH = 236f
internal const val BEAM_HEIGHT = 334f
/** Of what the light comes from, under the top of the card. */
private const val SOURCE = 220f
/** From there to the line when it is all on. */
private const val REACH = 100f
/** Half of what the line opens, in degrees. */
private const val SPAN = 35f

private const val BEAM =
    """
    uniform float2 source;
    uniform float reach;
    uniform float level;

    float bell(float x, float middle, float wide) {
        float d = (x - middle) / wide;
        return exp(-d * d);
    }

    half4 main(float2 p) {
        float2 d = (p - source) / reach;
        float far = length(d);
        float turn = abs(atan(d.x, -d.y));
        // White in the middle, blue where it ends and a bit of orange out of it, as a lens does.
        float3 light = float3(0.80, 0.76, 1.0) * bell(turn, 0.0, 0.52)
            + float3(0.10, 0.26, 1.0) * bell(turn, 0.60, 0.24) * 0.95
            + float3(0.90, 0.42, 0.16) * bell(turn, 0.90, 0.15) * 0.62;
        float end = 1.0 - smoothstep(level * 0.62, level * 1.02 + 0.03, far);
        float start = smoothstep(0.0, 0.10, far + 0.04);
        light *= end * start * (0.20 / (far + 0.20)) * 1.75;
        // What the lamp itself lights around.
        float2 lamp = d - float2(0.0, 0.10);
        light += float3(0.95, 0.90, 1.0) * exp(-dot(d, d) * 90.0) * 1.1;
        light += float3(0.26, 0.24, 0.62) * exp(-dot(lamp, lamp) * 1.5) * 0.55;
        light *= sqrt(clamp(level, 0.0, 1.0));
        light = clamp(light, 0.0, 1.0);
        return half4(half3(light), 1.0);
    }
    """
