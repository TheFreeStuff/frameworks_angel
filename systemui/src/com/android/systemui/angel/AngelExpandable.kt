/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.android.compose.animation.Expandable
import com.android.compose.animation.ExpandableController
import com.android.compose.animation.rememberExpandableController
import com.android.systemui.animation.Expandable

/**
 * Tells [expandable] that whatever it opens grows out of [content]. The content paints itself, so
 * [color] only shows on the way between it and the window.
 */
@Composable
internal fun AngelExpandable(
    expandable: Expandable,
    shape: Shape,
    color: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val travelling by rememberUpdatedState(color)
    val current = remember { arrayOfNulls<ExpandableController>(1) }
    val paint: () -> Color = remember {
        { if (current[0]?.isAnimating == true) travelling else Color.Transparent }
    }
    // Windows can only grow out of rounded rectangles. Any other shape is a crash, so those that
    // are drawn freely travel as the closest thing.
    val outline = shape as? RoundedCornerShape ?: TravelShape
    val controller = rememberExpandableController(color = paint, shape = outline)
    remember(controller) {
        // A new shape brings a new controller, and the first source is the one that gets used.
        // Expandable, which sees the same change, adds the new one.
        expandable.transitionSources.clear()
        current[0] = controller
        controller
    }
    Expandable(
        expandable = expandable,
        controller = controller,
        modifier = modifier,
        useModifierBasedImplementation = true,
        defaultMinSize = false,
    ) {
        content()
    }
}

private val TravelShape = RoundedCornerShape(24.dp)
