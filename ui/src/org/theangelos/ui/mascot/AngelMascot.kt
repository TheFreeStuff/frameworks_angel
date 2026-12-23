/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.mascot

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.delay
import org.theangelos.ui.R

/**
 * Calamardo Lisa, art critic in residence. Blinks now and then, and looks where [gaze] points:
 * each axis goes from -1 to 1, and zero is the pose of the painting.
 *
 * The picture is one bitmap without pupils. To change the mascot, replace that bitmap and the eye
 * geometry below.
 */
@Composable
fun AngelMascot(
    modifier: Modifier = Modifier,
    gaze: Offset = Offset.Zero,
    /** Set to false while nobody can see it, so that it does not keep drawing frames. */
    awake: Boolean = true,
) {
    val face = ImageBitmap.imageResource(R.drawable.angel_mascot_face)
    val lid = remember { Animatable(0f) }
    val look by animateOffsetAsState(gaze, spring(stiffness = 220f), label = "gaze")

    LaunchedEffect(awake) {
        lid.snapTo(0f)
        while (awake) {
            delay(Random.nextLong(2200, 6500))
            // Unhurried. Everything bores him.
            lid.animateTo(1f, tween(130))
            lid.animateTo(0f, tween(260))
        }
    }

    Canvas(modifier.aspectRatio(1f)) {
        drawImage(
            face,
            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            filterQuality = FilterQuality.Medium,
        )
        scale(size.width / SOURCE_SIZE, Offset.Zero) {
            eye(LeftEye, LeftPupil, Offset(look.x * if (look.x < 0) 16f else 1.5f, look.y * 4), lid.value)
            eye(RightEye, RightPupil, Offset(look.x * if (look.x < 0) 21f else 7f, look.y * 4), lid.value)
        }
    }
}

private fun DrawScope.eye(outline: Path, pupil: Rect, shift: Offset, closed: Float) {
    clipPath(outline) {
        val at = pupil.topLeft + shift
        drawRect(Color(0xFF7C3C42), at, pupil.size)
        drawRect(Color(0xFF43191D), at, pupil.size, style = Stroke(1.3f))
        if (closed > 0f) {
            val bounds = outline.getBounds()
            val height = (bounds.height + 2) * closed
            drawRect(LidPaint, bounds.topLeft, Size(bounds.width, height))
            drawLine(
                Color(0xFF2B331F),
                Offset(bounds.left, bounds.top + height),
                Offset(bounds.right, bounds.top + height),
                strokeWidth = 1.8f,
            )
        }
    }
}

// Geometry in pixels of the original picture.
private const val SOURCE_SIZE = 291f

private val LeftEye =
    Path().apply {
        moveTo(87f, 139.5f)
        lineTo(118.5f, 139.5f)
        lineTo(118f, 156f)
        quadraticTo(104f, 159f, 93f, 165f)
        quadraticTo(87f, 153f, 87f, 139.5f)
        close()
    }

private val RightEye =
    Path().apply {
        moveTo(121.5f, 139.5f)
        lineTo(150f, 139.5f)
        lineTo(169f, 143f)
        cubicTo(168f, 166f, 158f, 178.5f, 143f, 178.5f)
        cubicTo(130f, 177f, 121.5f, 160f, 121.5f, 139.5f)
        close()
    }

// They start above the eyelid, so that looking down does not leave a gap.
private val LeftPupil = Rect(106f, 128f, 117.5f, 158f)
private val RightPupil = Rect(145.5f, 128f, 159f, 164f)

private val LidPaint = Brush.verticalGradient(listOf(Color(0xFF9DAE9C), Color(0xFFB9C5A9)))
