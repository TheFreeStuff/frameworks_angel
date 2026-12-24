/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.content.Context
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.constraintlayout.widget.ConstraintSet
import com.android.systemui.res.R
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelStyle
import org.theangelos.ui.settings.AngelStyles
import org.theangelos.ui.settings.ControlLayout
import org.theangelos.ui.settings.rememberAngelStyle

/** What the shade has to know about the control centre while it is a grid. */
object AngelPanel {
    /** Dragging up turns pages now, so the shade must not take it to close. */
    @JvmField var turnsPages = false

    /** While the grid opens or is open by itself, when the notifications have no place. */
    @JvmField var hidesNotices = false

    /** How dark it is behind the grid, against what it is when nobody has chosen. */
    @JvmStatic var veil = 1f

    @JvmStatic
    fun hideNotices(context: Context, alone: Boolean) {
        // The shade forgets how it was opened as soon as it arrives, but it is still the grid
        // until it has gone.
        if (!alone && hidesNotices && cover?.isAway == false) return
        hidesNotices = alone && isGrid(AngelStyles.current(context))
    }

    internal var cover: AngelCover? = null

    /** The shade that opens now is the cover, which brings its own background. */
    @JvmStatic fun coversShade(): Boolean = cover?.takesShade == true

    /** The cover is, or would be if it opened now, what the panel moves. */
    @JvmStatic fun isCovering(): Boolean = coversShade() || isCovered()

    /** The cover is what is on the screen, whether it is the lock or not. */
    @JvmStatic fun isCovered(): Boolean = cover?.isUp == true

    /** Goes one step back, if the grid is there to do it. */
    @JvmField var onBack: Runnable? = null

    /** Returns whether the grid has dealt with it. */
    @JvmStatic fun goBack(): Boolean = onBack?.run() != null

    /** The grid has its own line on top, so of the header only the icons stay. */
    @JvmStatic
    fun arrangeHeader(context: Context, expanded: ConstraintSet, collapsed: ConstraintSet) {
        if (!isGrid(AngelStyles.current(context))) return
        // The cover already says what time it is.
        for (id in intArrayOf(R.id.clock, R.id.date)) {
            collapsed.setVisibility(id, View.INVISIBLE)
        }
        for (id in intArrayOf(R.id.clock, R.id.date, R.id.carrier_group)) {
            expanded.setVisibility(id, View.INVISIBLE)
        }
    }

    /** The player of Android has no place where the ones of iOS are. */
    @JvmStatic
    fun hidesPlayer(context: Context) = isGrid(AngelStyles.current(context))

    internal fun isGrid(style: AngelStyle) =
        style[AngelOptions.ControlEnabled] && style[AngelOptions.Layout] == ControlLayout.GRID
}

@Composable
fun isAngelGrid(): Boolean {
    val style by rememberAngelStyle()
    return AngelPanel.isGrid(style)
}
