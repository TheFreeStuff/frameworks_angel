/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.animation.ValueAnimator
import android.content.Context
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.constraintlayout.widget.ConstraintSet
import com.android.systemui.res.R
import java.util.function.Consumer
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelStyle
import org.theangelos.ui.settings.AngelStyles
import org.theangelos.ui.settings.ControlLayout
import org.theangelos.ui.settings.rememberAngelStyle
import kotlin.math.exp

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

    /** How much of the grid is there, as the finger brings it or takes it away. */
    internal var presence by mutableFloatStateOf(0f)
        private set

    /** How far the finger went down after the grid came, in parts of the screen. */
    internal var pull by mutableFloatStateOf(0f)
        private set

    /** How dark and how blurred it is behind, which grows with the finger until the grid comes. */
    @JvmStatic
    var reach by mutableFloatStateOf(1f)
        private set

    /** How much of the way out it has gone since it was let go to close. */
    internal var lift by mutableFloatStateOf(0f)
        private set

    /**
     * How dark it is behind. The finger brings half of it, and the grid the rest when it comes, even
     * if the finger is still.
     */
    @JvmStatic val dark: Float get() = reach * (DUSK + (1f - DUSK) * called)

    /** Told when it gets darker by itself. */
    @JvmField var onDark: Runnable? = null

    private const val DUSK = 0.53f
    private var called = 0f
    private var calling: ValueAnimator? = null

    private fun call(comes: Boolean) {
        val to = if (comes) 1f else 0f
        if (aim == to) return
        aim = to
        calling?.cancel()
        calling =
            ValueAnimator.ofFloat(called, to).apply {
                duration = 130
                interpolator = LinearInterpolator()
                addUpdateListener {
                    called = it.animatedValue as Float
                    onDark?.run()
                }
                start()
            }
    }

    private var aim = 0f

    private fun uncall() {
        calling?.cancel()
        calling = null
        called = 0f
        aim = 0f
    }

    /** Milliseconds since it was let go to close, or 0 while it is not leaving. */
    internal var spent by mutableFloatStateOf(0f)
        private set

    /** Where the battery is on its way back to the status bar: 1 in the grid and 0 in its place. */
    internal val battery: Float
        get() = settling(16.5f * (spent - 27f).coerceAtLeast(0f) / 1000f)

    /** What of the status bar is on its way back, and whether it rises to its place. */
    private val coming = LinkedHashMap<android.view.View, Boolean>()

    /** [view] comes back at the pace of the grid that goes. */
    @JvmStatic
    fun bring(view: android.view.View, rises: Boolean) {
        view.animate().cancel()
        coming[view] = rises
        arrange()
    }

    /** [view] is no longer coming, and nothing else will be done to it. */
    @JvmStatic
    fun forget(view: android.view.View) {
        if (coming.remove(view) != null) view.translationY = 0f
    }

    private fun arrange() {
        if (coming.isEmpty()) return
        val share = if (isGoing) ((spent - 130f) / 170f).coerceIn(0f, 1f) else 1f
        for ((view, rises) in coming) {
            view.alpha = share
            view.translationY =
                if (rises) 11f * (1f - share) * (1f - share) * view.resources.displayMetrics.density else 0f
        }
        if (!isGoing) coming.clear()
    }

    /** The end of the status bar as it was before the panel moved, as the system hides it at once. */
    internal var lifted: AngelCarried? = null
        private set
    private var moved = false

    private var opening = true
    // The status bar asks from another thread.
    @Volatile private var leaving = 0f
    internal val isGoing: Boolean
        get() = leaving != 0f

    private var before = 0f

    /**
     * Follows the panel, which is open at 1. The grid does not come down with the finger: it
     * appears as soon as it is called, and from there the finger only stretches it.
     */
    @JvmStatic
    fun follow(at: Float, tracking: Boolean, closing: Boolean): Float {
        if (at > 0f && !moved) lifted = cover?.liftIcons()
        moved = at > 0f
        if (closing && !tracking) {
            if (leaving == 0f) {
                leaving = at.coerceAtLeast(0.01f)
                before = reach
            }
            presence = 0f
            // The panel only keeps the time. What is behind takes longer to clear than what is over it to leave.
            val time = (1f - at / leaving).coerceIn(0f, 1f) * LEAVE / 1000f
            reach = if (at <= 0f) 0f else before * settling(11f * time)
            lift = 1f - settling(25f * time)
            spent = (time * 1000f).coerceAtLeast(1f)
            arrange()
            // It stays open until the end. With less than that Android would fade all of it, and here
            // each thing leaves in its own way. It still has to change, or nobody is told that it goes.
            if (at > 0f) return 1f - 0.01f * spent / LEAVE
        } else {
            leaving = 0f
            lift = 0f
            spent = 0f
            arrange()
            if (at <= 0f) opening = true
            if (opening) {
                // Once there it does not blink if the finger trembles.
                presence = if (at > CALL * (if (presence > 0f) 0.7f else 1f)) 1f else 0f
                call(presence > 0f)
                pull = if (tracking) (at - CALL).coerceAtLeast(0f) else 0f
                reach = (at / CALL).coerceIn(0f, 1f)
            } else {
                presence = ((at - 0.55f) / 0.45f).coerceIn(0f, 1f)
                reach = (at / 0.7f).coerceIn(0f, 1f)
            }
        }
        if (at <= 0f) {
            opening = true
            presence = 0f
            pull = 0f
            uncall()
        } else if (at >= 1f && !tracking) {
            opening = false
        }
        // Nor does it fade while the finger takes it away.
        return if (!opening && at > 0f) 1f - 0.005f * (1f - at.coerceIn(0f, 1f)) else reach
    }

    /** It was open, so the finger is taking it away. */
    @JvmStatic fun isLeaving(): Boolean = !opening

    /**
     * The finger has gone, and what it stretched goes back. It only counts as open once it arrives:
     * until then the panel is still far, and the grid would go away to come again.
     */
    @JvmStatic
    fun letGo(stays: Boolean) {
        pull = 0f
        if (!stays) cover?.letGo() else if (!hidesNotices) cover?.stays()
    }

    /**
     * What is left of the way when the finger lets go of the notifications. Measured in a real one:
     * a spring that starts with the speed of the finger and does not go past its place, the same to
     * come and to leave.
     */
    @JvmStatic
    fun fall(animator: android.animation.ValueAnimator, way: Float, speed: Float) {
        if (way == 0f) return
        val push = (speed / way).coerceIn(0f, FALL)
        fun left(t: Float) = (1f + (FALL - push) * t) * exp(-FALL * t)
        val end = left(FALL_TIME)
        animator.duration = (FALL_TIME * 1000).toLong()
        animator.interpolator =
            android.animation.TimeInterpolator { (1f - left(it * FALL_TIME)) / (1f - end) }
    }

    private const val FALL = 17f
    private const val FALL_TIME = 0.42f

    /** The grid has gone, and the next time it comes from the edge. */
    internal fun reset() {
        opening = true
        moved = false
        leaving = 0f
        lift = 0f
        spent = 0f
        arrange()
        presence = 0f
        pull = 0f
        uncall()
    }

    /** What is left of the way at [t] for a spring that does not go past its place. */
    private fun settling(t: Float) = (1f + t) * exp(-t)

    /** In milliseconds, what the grid takes to leave. */
    const val LEAVE = 480

    /** This much of the screen brings the grid. */
    private const val CALL = 0.11f

    /** Told whether the grid covers the screen, as there is no home bar on it. */
    private val bars = mutableListOf<Consumer<Boolean>>()
    private var barless = false

    @JvmStatic
    fun addBar(bar: Consumer<Boolean>) {
        bars.add(bar)
        bar.accept(barless)
    }

    @JvmStatic
    fun removeBar(bar: Consumer<Boolean>) {
        bars.remove(bar)
    }

    internal fun hideBar(hidden: Boolean) {
        if (barless == hidden) return
        barless = hidden
        bars.forEach { it.accept(hidden) }
    }

    internal var cover: AngelCover? = null

    /** The home says that the apps that were open are seen, or not any more. */
    @JvmStatic
    fun recents(on: Boolean) {
        android.os.Handler(android.os.Looper.getMainLooper()).post { cover?.recents(on) }
    }

    /**
     * The app that is lifted takes the status bar with it. [place] has its width, in thousandths of
     * the screen, and over it, from the tenth bit, where it starts. Less than 0 when it is let go.
     */
    @JvmStatic
    fun carry(place: Int) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            if (place < 0) cover?.dropBar()
            else cover?.carryBar((place and 1023) / 1000f, (place shr 10).toFloat())
        }
    }

    /** For the windows that open with a status bar of their own: its picture, or that it is covered. */
    @JvmStatic
    fun bar(what: Int): android.graphics.Bitmap? {
        val cover = cover ?: return null
        if (what == 0) return if (cover.isEnabled) cover.pictureBar() else null
        android.os.Handler(android.os.Looper.getMainLooper()).post { cover.tuckBar(what == 1) }
        return null
    }

    /** What is open over the home puts it out of focus, and the status bar is a part of it. */
    @JvmStatic
    fun smear(on: Boolean) {
        android.os.Handler(android.os.Looper.getMainLooper()).post { cover?.smearBar(on) }
    }

    /** The shade that opens now is the cover, which brings its own background. */
    @JvmStatic fun coversShade(): Boolean = cover?.takesShade == true

    /** How many times the cover has come. */
    internal val visit: Int get() = cover?.visit ?: 0

    /** The UltraTheme of iOS is the one that is worn. */
    @JvmStatic fun isWorn(): Boolean = cover?.isEnabled == true

    /** The cover is, or would be if it opened now, what the panel moves. */
    @JvmStatic fun isCovering(): Boolean = coversShade() || isCovered()

    /** The cover is what is on the screen, whether it is the lock or not. */
    @JvmStatic fun isCovered(): Boolean = cover?.isUp == true

    /** Goes one step back, if the grid is there to do it. */
    @JvmField var onBack: Runnable? = null

    /** Whether the wallpaper is as it is, neither dark nor blurred, behind the passcode. */
    @JvmStatic fun isBare(): Boolean = cover?.isBare == true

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
        // Neither of them is written by Android when it is the grid: see AngelStatusLine.
        for (id in intArrayOf(R.id.clock, R.id.date, R.id.carrier_group, R.id.shade_header_system_icons)) {
            expanded.setVisibility(id, View.INVISIBLE)
        }
    }

    /** The player of Android has no place where the ones of iOS are. */
    @JvmStatic
    fun hidesPlayer(context: Context) = isGrid(AngelStyles.current(context))

    /** Of the icons at the end of the status bar only the plane is there, besides the networks. */
    @JvmStatic
    fun hidesIcon(context: Context, slot: String?) =
        slot != null && '/' !in slot && slot != "airplane" && isGrid(AngelStyles.current(context))

    internal fun isGrid(style: AngelStyle) =
        style[AngelOptions.ControlEnabled] && style[AngelOptions.Layout] == ControlLayout.GRID
}

@Composable
fun isAngelGrid(): Boolean {
    val style by rememberAngelStyle()
    return AngelPanel.isGrid(style)
}
