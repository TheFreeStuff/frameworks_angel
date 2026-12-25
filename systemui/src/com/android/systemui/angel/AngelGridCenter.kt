/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.app.StatusBarManager
import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.systemui.animation.Expandable
import com.android.systemui.common.ui.compose.load
import com.android.systemui.qs.composefragment.viewmodel.QSFragmentComposeViewModel
import com.android.systemui.qs.panels.ui.compose.TileListener
import com.android.systemui.qs.panels.ui.viewmodel.TileViewModel
import com.android.systemui.res.R
import com.android.systemui.statusbar.StatusBarState
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.theangelos.ui.R as AngelR
import org.theangelos.ui.components.AngelGlyph
import org.theangelos.ui.components.AngelGlyphs
import org.theangelos.ui.components.AngelGridButton
import org.theangelos.ui.components.AngelGridCard
import org.theangelos.ui.components.AngelIcon
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.components.AngelTileState
import org.theangelos.ui.components.angelSwell
import org.theangelos.ui.glass.AngelHoles
import org.theangelos.ui.glass.LocalAngelHoleAlpha
import org.theangelos.ui.glass.LocalAngelHoles
import org.theangelos.ui.glass.punchHoles
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelStyle
import org.theangelos.ui.theme.AngelTheme

private val LinkSpecs = listOf("airplane", "wifi", "internet", "cell", "bt", "hotspot")
private val CardShape = RoundedCornerShape(34.dp)
private val PillShape = RoundedCornerShape(50)

/** How fast the line of the network goes after the finger. */
private const val GLIDE = 26f

/** How far down the icons of the status bar turn into those of the control centre. */
private const val TURNS = 0.39f

/** And when they are themselves again on the way back, in milliseconds. */
private const val BACK = 230f
private val Sliders = listOf(AngelControls.BRIGHTNESS, AngelControls.VOLUME)

/** Air at the sides, on top of the margin of the panel. The page glyphs live in it. */
private val GRID_INSET = 23.dp

/** From the first line of the panel to the grid: the two buttons and the line of the network. */
private val HEAD = 97.dp

/** How much of the shade the glass takes away. */
private const val CLEAR = 0.75f

/** From a page to the next one, in parts of the screen. */
private const val PAGE_STEP = 0.95f

/** What the pages stretch while they go by, and how fast they have to go for all of it, in dp/s. */
private const val STRETCH = 0.09f
private const val NARROWER = 0.066f
private const val CLOSER = 0.03f
private const val FULL_STRAIN = 800f

/** What grows to have the screen for itself starts this much higher than its page, in dp. */
private const val SHEET_LIFT = 28f

/** What the big player goes down from where the others start. */
private val PLAYER_DROP = 38.dp

/**
 * The pages, one over the other. They go with the finger, whole and out of the screen, and get to
 * their place like something that has weight.
 */
@Stable
private class PageRoll(val last: Int) {
    /** Which page is there, with decimals while it moves. It goes past the ends when pulled. */
    var at by mutableFloatStateOf(0f)
        private set

    /** From a page to the next one, in pixels. */
    var step = 1f
    /** The finger went on after the last one. */
    var onOut: () -> Unit = {}
    private var from = 0

    val page
        get() = at.roundToInt().coerceIn(0, last)

    val scroll = ScrollableState { by ->
        at -= by / step
        by
    }

    /** How stretched the pages are by their speed, from 0 to 1. */
    var strain by mutableFloatStateOf(0f)
        private set

    /** Follows the speed. It stretches at once and takes longer to come back. */
    suspend fun strain(density: Float) {
        while (true) {
            var last = at
            snapshotFlow { at }.first { it != last }
            var time = withFrameNanos { it }
            var half = strain
            do {
                val now = withFrameNanos { it }
                val seconds = ((now - time) / 1e9f).coerceIn(0.001f, 0.05f)
                time = now
                val speed = abs(at - last) * step / density / seconds
                last = at
                val goal = (speed / FULL_STRAIN).coerceAtMost(1f)
                val part = 1f - exp(-(if (goal > half) 40f else 22f) * seconds)
                half += (goal - half) * part
                strain += (half - strain) * part
            } while (strain > 0.002f || goal > 0f)
            strain = 0f
        }
    }

    val fling =
        object : FlingBehavior {
            override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
                val speed = -initialVelocity / step
                if (at > last + 0.05f && speed > 0.3f) {
                    onOut()
                    return 0f
                }
                val moved = at - from
                val next =
                    when {
                        speed > 0.5f -> floor(at).toInt() + 1
                        speed < -0.5f -> ceil(at).toInt() - 1
                        abs(moved) > 0.3f -> from + if (moved > 0) 1 else -1
                        else -> from
                    }
                settle(next.coerceIn(from - 1, from + 1), speed)
                return 0f
            }
        }

    private suspend fun settle(page: Int, speed: Float) {
        from = page.coerceIn(0, last)
        // As measured, some 8 points beyond its place. However hard the flick, it leaves no faster.
        animate(at, from.toFloat(), speed.coerceIn(-3f, 3f), spring(0.76f, 245f)) { now, _ ->
            at = now
        }
    }

    suspend fun go(page: Int) = scroll.scroll { settle(page, 0f) }

    fun reset() {
        at = 0f
        from = 0
    }
}

/** The pages of the control centre, whose glyphs are on the right edge. */
private enum class GridPage(val glyph: Int, val title: Int) {
    FAVORITES(AngelR.drawable.angel_glyph_heart, AngelR.string.angel_page_favorites),
    PLAYER(AngelR.drawable.angel_glyph_note, AngelR.string.angel_page_player),
    LINKS(AngelR.drawable.angel_glyph_cell, AngelR.string.angel_page_links),
}

/** The control centre as a grid of glass: [org.theangelos.ui.settings.ControlLayout.GRID]. */
@Composable
internal fun AngelGridCenter(
    viewModel: QSFragmentComposeViewModel,
    listening: () -> Boolean,
    modifier: Modifier = Modifier,
) {
    val style = AngelTheme.style
    val tiles = viewModel.containerViewModel.tileGridViewModel.tileViewModels
    val links = remember(tiles) { angelLinks(tiles) }
    val gap = Arrangement.spacedBy(style[AngelOptions.ControlGap].dp)
    val visible = viewModel.isQsVisibleAndAnyShadeExpanded
    // It is there at once, wherever the finger is, and falls into place a bit later.
    val shown = remember { Animatable(0f) }
    val rise = remember { Animatable(0f) }
    // Past that point it gives way, less and less.
    val pull = remember { Animatable(0f) }
    LaunchedEffect(viewModel) {
        snapshotFlow {
                val own = AngelPanel.presence
                val progress = viewModel.expansionState.progress
                if (AngelPanel.hidesNotices && viewModel.statusBarState == StatusBarState.SHADE) own
                else progress
            }
            .collectLatest { target ->
                coroutineScope {
                    launch {
                        val comes = target > shown.value
                        if (comes) shown.animateTo(target, tween(150, 0, LinearEasing))
                        else shown.animateTo(target, spring(1f, 289f))
                    }
                    launch { rise.animateTo(target, spring(0.8f, 260f)) }
                }
            }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { AngelPanel.pull }
            .collectLatest {
                if (it > 0f) pull.snapTo(it) else pull.animateTo(0f, spring(1f, 190f))
            }
    }
    val screen = LocalConfiguration.current.screenHeightDp
    val roll = remember { PageRoll(GridPage.entries.size - 1) }
    val density = LocalDensity.current.density
    roll.step = screen * PAGE_STEP * density
    LaunchedEffect(roll, density) { roll.strain(density) }
    // Pulled down from the first page it is the same as when it opens.
    val give = {
        rubber(pull.value * screen + (-roll.at).coerceAtLeast(0f) * roll.step / density)
    }
    val tail = { rubber((roll.at - roll.last).coerceAtLeast(0f) * roll.step / density) }
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    // The module that has the screen for itself, and the last one that did.
    var expanded by remember { mutableStateOf<String?>(null) }
    var lastExpanded by remember { mutableStateOf<String?>(null) }
    var arranging by AngelControls::arranging
    // The slider that has the screen for itself, and where it was.
    var big by remember { mutableStateOf<String?>(null) }
    var lastBig by remember { mutableStateOf<String?>(null) }
    val spots = remember { mutableMapOf<String, LayoutCoordinates>() }
    val swollen = animateFloatAsState(if (big != null) 1f else 0f, spring(0.84f, 420f), label = "swollen")
    remember { AngelControls.load(context) }
    val placed = AngelControls.modules
    val pieces =
        remember(tiles, placed) { AngelControls.shown(tiles.map { it.spec.spec }, LinkSpecs) }
            .filter { it.id != AngelControls.BRIGHTNESS || viewModel.isBrightnessSliderVisible }
    // While arranging, the line of icons leaves and the grid takes its place.
    val lift = animateFloatAsState(if (arranging) 1f else 0f, spring(1f, 480f), label = "lift")
    // The grid writes its own line.
    DisposableEffect(view, visible) {
        if (visible) {
            view.rootView.findViewById<View>(R.id.split_shade_status_bar)?.transitionAlpha = 0f
        }
        onDispose {
            view.rootView.findViewById<View>(R.id.split_shade_status_bar)?.transitionAlpha = 1f
        }
    }
    LaunchedEffect(visible) {
        if (!visible) {
            AngelPanel.reset()
            expanded = null
            big = null
            arranging = false
            roll.reset()
        }
    }
    // On the lock screen the shade keeps its gestures, as there is no other way out.
    val free = visible && viewModel.statusBarState == StatusBarState.SHADE
    DisposableEffect(free) {
        val back = Runnable {
            when {
                big != null -> big = null
                expanded != null -> expanded = null
                arranging -> arranging = false
                // It leaves at once, without stopping at the notifications.
                else -> context.closePanels()
            }
        }
        if (free) {
            AngelPanel.turnsPages = true
            AngelPanel.onBack = back
        }
        onDispose {
            if (AngelPanel.onBack === back) {
                AngelPanel.turnsPages = false
                AngelPanel.onBack = null
            }
        }
    }
    val growth = animateFloatAsState(if (expanded != null) 1f else 0f, spring(0.82f, 380f), label = "growth")
    val gone = { maxOf(growth.value, swollen.value).coerceIn(0f, 1f) }
    val height = (screen * 0.8f).dp
    DisposableEffect(free) {
        onDispose { AngelPanel.hideBar(false) }
    }
    LaunchedEffect(free) {
        if (free) snapshotFlow { shown.targetValue > 0f }.collect { AngelPanel.hideBar(it) }
    }
    val holes = remember { AngelHoles() }
    roll.onOut = { context.closePanels() }
    // First the network comes down with the finger, then the buttons and then the grid.
    // With a quick finger they are written for the first time when it has already gone by.
    val buttons = remember { Animatable(0f) }
    LaunchedEffect(viewModel) {
        // Nothing has moved before the first time, and it would be as if it were open.
        snapshotFlow { viewModel.isQsVisibleAndAnyShadeExpanded && AngelPanel.reach > 0.9f }
            .collectLatest { near ->
                buttons.animateTo(if (near) 1f else 0f, tween(60, if (near) 50 else 0, LinearEasing))
            }
    }
    // The line does not jump with a quick finger: it goes after it, and arrives in 200 ms.
    // The spring goes frame by frame, as one that began again each time the finger moves would never
    // get anywhere.
    val glide = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(free) {
        if (!free) return@LaunchedEffect
        val slowness = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
        snapshotFlow { AngelPanel.reach > 0f && AngelPanel.spent == 0f }
            .collectLatest { comes ->
                glide.floatValue = 0f
                if (!comes) return@collectLatest
                var speed = 0f
                var last = withFrameNanos { it }
                while (true) {
                    val now = withFrameNanos { it }
                    val time = if (slowness <= 0f) 1f else (now - last) / 1e9f / slowness
                    last = now
                    val aim = AngelPanel.reach
                    val off = glide.floatValue - aim
                    if (abs(off) < 0.001f && abs(speed) < 0.01f) {
                        glide.floatValue = aim
                        speed = 0f
                        snapshotFlow { AngelPanel.reach }.first { it != aim }
                        last = withFrameNanos { it }
                        continue
                    }
                    val push = speed + GLIDE * off
                    val fades = exp(-GLIDE * time)
                    glide.floatValue = aim + (off + push * time) * fades
                    speed = (speed - GLIDE * push * time) * fades
                }
            }
    }
    // What comes down at first are the icons of the status bar themselves. On their way they turn
    // into the battery with its number, and the network comes from the right.
    var carried by remember { mutableStateOf<AngelCarried?>(null) }
    val turned = remember { Animatable(0f) }
    val carrier = remember { Animatable(0f) }
    val slide = remember { Animatable(1f) }
    LaunchedEffect(free) {
        if (!free) return@LaunchedEffect
        // On the way back it is them again who arrive, and until then nobody else has them.
        snapshotFlow { if (AngelPanel.spent > 0f) -1 else if (AngelPanel.reach > 0f) 1 else 0 }
            .collect { way ->
                if (way == 1) {
                    // With the panel open they are not in their place, so the picture is kept.
                    carried = AngelPanel.lifted
                    turned.snapTo(0f)
                    carrier.snapTo(0f)
                    slide.snapTo(1f)
                }
                AngelPanel.cover?.hideIcons(way != 0 && carried != null)
            }
    }
    DisposableEffect(free) { onDispose { AngelPanel.cover?.hideIcons(false) } }
    LaunchedEffect(visible) {
        // The next time it begins from nothing, already in its first frame.
        if (!visible) {
            glide.floatValue = 0f
            carried = null
            turned.snapTo(0f)
            carrier.snapTo(0f)
            slide.snapTo(1f)
            buttons.snapTo(0f)
        }
    }
    LaunchedEffect(free) {
        if (!free) return@LaunchedEffect
        snapshotFlow { AngelPanel.reach > 0f && AngelPanel.spent == 0f && glide.floatValue >= TURNS }
            .collectLatest { turns ->
                if (turns) {
                    launch { turned.animateTo(1f, tween(40, easing = LinearEasing)) }
                    launch { carrier.animateTo(1f, tween(130, easing = LinearEasing)) }
                    slide.animateTo(0f, spring(1f, 400f))
                } else if (AngelPanel.spent == 0f) {
                    turned.snapTo(0f)
                    carrier.snapTo(0f)
                    slide.snapTo(1f)
                }
            }
    }
    // On the way back both go up, the network is lost on its way, and the battery only when it is already
    // next to the one of the status bar.
    val left = {
        when {
            !free -> shown.value
            AngelPanel.spent > 0f -> ((165f - AngelPanel.spent) / 95f).coerceIn(0f, 1f)
            else -> carrier.value
        }
    }
    val right = {
        when {
            !free -> shown.value
            AngelPanel.spent > 0f && carried != null ->
                ((BACK - AngelPanel.spent) / 40f).coerceIn(0f, 1f)
            AngelPanel.spent > 0f -> ((220f - AngelPanel.spent) / 60f).coerceIn(0f, 1f)
            else -> if (carried == null) carrier.value else turned.value
        }
    }
    val drop = {
        when {
            !free -> rise.value
            AngelPanel.spent > 0f -> AngelPanel.battery
            else -> glide.floatValue
        }
    }

    // On the lock screen there is a picture behind, which is not for taking away.
    CompositionLocalProvider(LocalAngelHoles provides holes.takeIf { free }) {
    Box(
        modifier
            .fillMaxWidth()
            .punchHoles(holes, CLEAR, { if (free) AngelPanel.reach * 0.22f else 0f }) {
                pull.value
                rise.value
                lift.value
                roll.at
                growth.value
                swollen.value
            }
            .padding(horizontal = GRID_INSET)
            .pointerInput(free) {
                if (!free) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    // Dragging turns pages here. Without this the shade would take it to close.
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                }
            }
            .scrollable(
                roll.scroll,
                Orientation.Vertical,
                enabled = free && !arranging && big == null && expanded == null,
                flingBehavior = roll.fling,
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onLongPress = {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        arranging = true
                    },
                    onTap = {
                        if (arranging) arranging = false
                        else context.closePanels()
                    },
                )
            }
    ) {
        Column(
            Modifier.fillMaxWidth().graphicsLayer {
                val away = gone()
                alpha = 1f - away
                scaleX = 1f - 0.06f * growth.value.coerceIn(0f, 1f)
                scaleY = scaleX
            }
        ) {
            var corner by remember { mutableStateOf(Offset.Zero) }
            Box(
                Modifier.fillMaxWidth()
                    .height(HEAD)
                    .onGloballyPositioned { corner = it.positionOnScreen() }
                    .drawBehind {
                        val icons = carried
                        val leaves = AngelPanel.spent > 0f
                        if (icons == null || !free || (!leaves && AngelPanel.reach <= 0f)) {
                            return@drawBehind
                        }
                        val seen = 1f - if (leaves) right() else turned.value
                        if (seen <= 0f) return@drawBehind
                        drawImage(
                            icons.image,
                            Offset(icons.x - corner.x, icons.y - corner.y + (drop() * 72f).dp.toPx()),
                            alpha = seen,
                        )
                    }
            ) {
                TopButtons(
                    viewModel,
                    Modifier.offset(y = (-18).dp).graphicsLayer {
                        alpha =
                            when {
                                !free -> shown.value
                                AngelPanel.spent > 0f -> buttons.value * (1f - AngelPanel.spent / 70f).coerceIn(0f, 1f)
                                else -> buttons.value
                            } * (1f - lift.value.coerceIn(0f, 1f))
                    },
                    arranging,
                ) {
                    arranging = !arranging
                }
                AngelStatusLine(
                    Modifier.offset(y = 57.dp).height(20.dp).padding(horizontal = 6.dp).graphicsLayer {
                        alpha = 1f - lift.value.coerceIn(0f, 1f)
                        translationY = (give() * 0.9f - (1f - drop()) * 72f).dp.toPx()
                    },
                    left,
                    right,
                    { if (free && AngelPanel.spent == 0f) slide.value else 0f },
                )
            }
            Box(
                Modifier.fillMaxWidth().height(height).graphicsLayer {
                    alpha = shown.value
                    translationY =
                        (give() - tail() - (1f - rise.value) * 12f - lift.value * 46f -
                                if (free) AngelPanel.lift * 48f else 0f)
                            .dp
                            .toPx()
                    // The pages come and go by the edges of the screen.
                    clip = false
                }
            ) {
            for (index in GridPage.entries.indices) {
                key(index) {
                val scroll = rememberScrollState()
                CompositionLocalProvider(
                    LocalAngelHoleAlpha provides
                        {
                            val left = roll.at.coerceIn(0f, roll.last.toFloat()) - index
                            shown.value * (1f - gone()) *
                                (1f - ((left - 0.36f) / 0.27f).coerceIn(0f, 1f))
                        }
                ) {
                Column(
                    // When everything fits it must not scroll, or it would keep the flicks.
                    Modifier.fillMaxSize().graphicsLayer {
                        val long = 1f + STRETCH * roll.strain
                        val away = (index - roll.at.coerceIn(0f, roll.last.toFloat())) * roll.step
                        // The one that leaves by the top is lost on its way.
                        val left = roll.at.coerceIn(0f, roll.last.toFloat()) - index
                        alpha = 1f - ((left - 0.36f) / 0.27f).coerceIn(0f, 1f)
                        // From the middle of the screen, wherever the page is.
                        translationY = away * long
                        transformOrigin =
                            TransformOrigin(
                                0.5f,
                                ((screen / 2f).dp - HEAD).toPx() / size.height.coerceAtLeast(1f),
                            )
                        scaleY = long
                        scaleX =
                            1f - roll.strain * if (index == GridPage.FAVORITES.ordinal) CLOSER else NARROWER
                    }.then(
                        if (scroll.maxValue in 1 until Int.MAX_VALUE) Modifier.verticalScroll(scroll)
                        else Modifier.verticalScroll(scroll, enabled = false)
                    ),
                    gap,
                ) {
                    when (GridPage.entries[index]) {
                        GridPage.FAVORITES ->
                            ControlGrid(
                                pieces,
                                arranging,
                                style[AngelOptions.ControlGap].dp,
                                stretch = { give() * 0.12f },
                                onLeave = { arranging = false },
                                onRemove = { id ->
                                    AngelControls.remove(context, pieces, id)
                                    val tile = tiles.firstOrNull { it.spec.spec == id }
                                    // The connections still need theirs.
                                    if (tile != null && id !in LinkSpecs) {
                                        viewModel.containerViewModel.editModeViewModel.removeTile(
                                            tile.spec
                                        )
                                    }
                                },
                                name = { id ->
                                    tiles
                                        .firstOrNull { it.spec.spec == id }
                                        ?.currentState
                                        ?.label
                                        ?.toString()
                                        .orEmpty()
                                },
                            ) { module, given ->
                                // Each one gets narrower than what they get together.
                                val place =
                                    given.graphicsLayer {
                                        scaleX = (1f - NARROWER * roll.strain) / (1f - CLOSER * roll.strain)
                                    }
                                val spot =
                                    if (module.id !in Sliders) place
                                    else place.onGloballyPositioned { spots[module.id] = it }
                                Piece(
                                    module,
                                    viewModel,
                                    tiles,
                                    links,
                                    gap,
                                    spot,
                                    onSwell = {
                                        lastBig = module.id
                                        big = module.id
                                    },
                                ) {
                                    lastExpanded = module.id
                                    expanded = module.id
                                }
                            }
                        GridPage.PLAYER ->
                            BigPlayer(Modifier.padding(top = PLAYER_DROP).fillMaxWidth())
                        GridPage.LINKS -> LargeLinks(links, gap)
                    }
                }
                }
                }
            }
            }
        }
        if (arranging) {
            AddControl(Modifier.align(Alignment.BottomCenter)) {
                viewModel.containerViewModel.editModeViewModel.startEditing()
            }
        }
        PageGlyphs(
            GridPage.entries[roll.page],
            Modifier.align(Alignment.CenterEnd)
                // In the middle of the screen and of what is left at the side.
                .offset(x = sideOf(style), y = (screen / 2f - 20f).dp - (HEAD + height) / 2)
                .width(sideOf(style))
                .graphicsLayer {
                    alpha = shown.value * shown.value * (1f - gone())
                },
        ) {
            scope.launch { roll.go(it.ordinal) }
        }
        val swelling = big ?: lastBig?.takeIf { swollen.value > 0.01f }
        if (swelling != null) {
            CompositionLocalProvider(LocalAngelHoleAlpha provides { shown.value }) {
                AngelBigSlider(
                    swelling == AngelControls.BRIGHTNESS,
                    viewModel,
                    swollen,
                    { spots[swelling] },
                    Modifier.matchParentSize(),
                ) {
                    big = null
                }
            }
        }
        val growing = expanded ?: lastExpanded?.takeIf { growth.value > 0.01f }
        if (growing != null) {
            CompositionLocalProvider(
                LocalAngelHoleAlpha provides
                    {
                        shown.value * (growth.value * 1.8f).coerceIn(0f, 1f)
                    }
            ) {
                Sheet(growing == AngelControls.PLAYER, links, gap, growth, Modifier.matchParentSize()) {
                    expanded = null
                }
            }
        }
    }
    }
    TileListener(tiles, listening)
}

/** What can be added to the grid, whose controls stay where they are under the sheet. */
@Composable
fun AngelAdding(viewModel: QSFragmentComposeViewModel) {
    val editor = viewModel.containerViewModel.editModeViewModel
    val adding by editor.isEditing.collectAsState()
    if (!adding) return
    val given by editor.tiles.collectAsState(emptyList())
    AngelTheme { AngelControlGallery(editor, given, Modifier.fillMaxSize()) }
}

/** Air between the grid and the edge of the screen. */
private fun sideOf(style: AngelStyle) = GRID_INSET + style[AngelOptions.ControlMargin].dp

/** How far something goes when it is pulled [by] this much, both in dp. */
private fun rubber(by: Float): Float = (1f - 1f / (by * 0.55f / 210f + 1f)) * 210f

private fun Context.closePanels() {
    getSystemService(StatusBarManager::class.java)?.collapsePanels()
}

/** Opens the gallery, [AngelControlGallery]. */
@Composable
private fun AddControl(modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.offset(y = (-20).dp).clickable(null, null, role = Role.Button, onClick = onClick).padding(vertical = 9.dp)
    ) {
        Row(
            Modifier.height(31.dp).padding(horizontal = 10.dp),
            Arrangement.spacedBy(5.dp),
            Alignment.CenterVertically,
        ) {
            // A disc with the plus cut out of it.
            Canvas(
                Modifier.size(14.dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            ) {
                drawCircle(Color.White)
                val half = 3.4.dp.toPx()
                for (arm in listOf(Offset(half, 0f), Offset(0f, half))) {
                    drawLine(
                        Color.Black, center - arm, center + arm, 1.6.dp.toPx(), StrokeCap.Round,
                        blendMode = BlendMode.Clear,
                    )
                }
            }
            AngelText(
                stringResource(AngelR.string.angel_add_control),
                size = 13.sp,
                weight = FontWeight.SemiBold,
            )
        }
    }
}

/** What [module] shows, in the form that its size asks for. */
@Composable
private fun Piece(
    module: Module,
    viewModel: QSFragmentComposeViewModel,
    tiles: List<TileViewModel>,
    links: List<AngelLink>,
    gap: Arrangement.HorizontalOrVertical,
    modifier: Modifier,
    onSwell: () -> Unit,
    onExpand: () -> Unit,
) {
    when (module.id) {
        AngelControls.LINKS ->
            when (module.h) {
                2 -> LinkCard(links, modifier, onExpand)
                3 -> Column(modifier, gap) { LinkPills(links, gap) }
                else -> Column(modifier, gap) { LargeLinks(links, gap) }
            }
        AngelControls.PLAYER ->
            when {
                module.h > 2 -> BigPlayer(modifier)
                else -> PlayerCard(modifier, onExpand)
            }
        AngelControls.BRIGHTNESS ->
            AngelBrightness(
                viewModel.containerViewModel.brightnessSliderViewModel,
                vertical = true,
                modifier,
                onHold = onSwell,
            )
        AngelControls.VOLUME -> AngelVolume(vertical = true, modifier, onHold = onSwell)
        else -> {
            val tile =
                tiles.firstOrNull { it.spec.spec == module.id }?.let { AngelLink(module.id, it) }
                    ?: return
            when {
                module.h > 1 -> CardTile(tile, modifier)
                module.w > 1 -> WideTile(tile, modifier)
                else -> GridTile(tile, modifier)
            }
        }
    }
}

/** The connections in two columns, each with its name and what it is connected to. */
@Composable
private fun LinkPills(links: List<AngelLink>, gap: Arrangement.HorizontalOrVertical) {
    for (pair in links.chunked(2)) {
        Row(Modifier.fillMaxWidth(), gap) {
            for (tile in pair) {
                key(tile.spec) { WideTile(tile, Modifier.weight(1f).aspectRatio(PILL_RATIO)) }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** Airplane mode, four cards and whatever is left. */
@Composable
private fun LargeLinks(links: List<AngelLink>, gap: Arrangement.HorizontalOrVertical) {
    val long = Modifier.fillMaxWidth().aspectRatio(PILL_RATIO * 2)
    val cards = links.filter { it.spec !in LongLinks }
    links.firstOrNull { it.spec == "airplane" }?.let { WideTile(it, long) }
    for (pair in cards.chunked(2)) {
        Row(Modifier.fillMaxWidth(), gap) {
            for (tile in pair) {
                key(tile.spec) { CardTile(tile, Modifier.weight(1f).aspectRatio(1f)) }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    for (tile in links) {
        if (tile.spec in LongLinks && tile.spec != "airplane") key(tile.spec) { WideTile(tile, long) }
    }
}

/** Those that take the whole width of their page. */
private val LongLinks = setOf("airplane", "hotspot", "vpn")

/** Two cells over one, counting the space between them. */
private const val PILL_RATIO = 2.22f

@Composable
private fun CardTile(tile: AngelLink, modifier: Modifier) {
    GridContent(tile) { state, icon ->
        AngelGridCard(CardShape, modifier) {
            Column(
                Modifier.fillMaxSize().padding(start = 13.dp, top = 13.dp, end = 10.dp, bottom = 16.dp),
                Arrangement.SpaceBetween,
            ) {
                AngelGridButton(state, Modifier.size(41.dp), inside = true, glyphSize = 0.56f, icon = icon)
                Names(state, Modifier.fillMaxWidth().padding(start = 4.dp), tile.hasMenu)
            }
        }
    }
}

@Composable
private fun Names(state: AngelTileState, modifier: Modifier, menu: Boolean = false) {
    Column(modifier) {
        AngelText(state.label, size = 14.sp, weight = FontWeight.SemiBold, maxLines = 1)
        val ink = AngelTheme.colors.textPrimary.copy(alpha = 0.72f)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            AngelText(
                state.detail.ifEmpty { state.stateDescription },
                Modifier.weight(1f, fill = false),
                color = ink,
                size = 13.sp,
                maxLines = 1,
            )
            if (menu) Arrows(ink, Modifier.size(6.dp, 10.dp))
        }
    }
}

@Composable
private fun PageGlyphs(page: GridPage, modifier: Modifier, onPick: (GridPage) -> Unit) {
    val pick by rememberUpdatedState(onPick)
    Column(
        modifier.pointerInput(Unit) {
            // A finger sliding along them goes through the pages.
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var last = -1
                while (true) {
                    val at = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!at.pressed) break
                    if (last < 0 && abs(at.position.y - down.position.y) < viewConfiguration.touchSlop) continue
                    at.consume()
                    val pages = GridPage.entries
                    val now = (at.position.y / size.height * pages.size).toInt().coerceIn(0, pages.size - 1)
                    if (now != last) pick(pages[now])
                    last = now
                }
            }
        }
    ) {
        for (entry in GridPage.entries) {
            val title = stringResource(entry.title)
            Box(
                Modifier.fillMaxWidth()
                    .height(55.dp)
                    .semantics { contentDescription = title }
                    .selectable(entry == page, null, null, role = Role.Tab) { onPick(entry) },
                contentAlignment = Alignment.Center,
            ) {
                AngelGlyph(
                    entry.glyph,
                    AngelTheme.colors.textPrimary.copy(alpha = if (entry == page) 1f else 0.5f),
                    Modifier.size(19.dp),
                )
            }
        }
    }
}

/** Wider than the grid by the air that the buttons have around. */
private fun Modifier.requiredSide(): Modifier = layout { measurable, constraints ->
    val air = 7.5.dp.roundToPx()
    val wide = constraints.maxWidth + 2 * air
    val placeable = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-air, 0) }
}

@Composable
private fun TopButtons(
    viewModel: QSFragmentComposeViewModel,
    modifier: Modifier,
    arranging: Boolean,
    onArrange: () -> Unit,
) {
    // The discs, and not what the finger gets, are in line with the grid.
    Row(modifier.requiredSide(), Arrangement.SpaceBetween) {
        if (viewModel.statusBarState == StatusBarState.SHADE) {
            BareButton(
                AngelR.drawable.angel_glyph_add,
                stringResource(R.string.accessibility_quick_settings_edit),
            ) {
                onArrange()
            }
        } else {
            Spacer(Modifier.size(44.dp))
        }
        // While arranging nothing here must turn the phone off by mistake.
        viewModel.footerActionsViewModel.power?.takeIf { !arranging }?.let { power ->
            val description = power.icon.contentDescription
            BareButton(
                AngelR.drawable.angel_glyph_power,
                description?.load().orEmpty(),
                held = true,
                power.onClick,
            )
        }
    }
}

@Composable
private fun BareButton(
    glyph: Int,
    description: String,
    /** Whether it asks for a long press, so that a touch in passing does nothing. */
    held: Boolean = false,
    onClick: (Expandable) -> Unit,
) {
    val expandable = remember { Expandable() }
    val source = remember { MutableInteractionSource() }
    AngelExpandable(expandable, CircleShape, AngelTheme.colors.glass) {
        Box(
            // The disc is small, but the finger gets the whole of it.
            Modifier.size(44.dp)
                .semantics { contentDescription = description }
                .combinedClickable(
                    source,
                    null,
                    role = Role.Button,
                    onLongClick = if (held) ({ onClick(expandable) }) else null,
                ) {
                    if (!held) onClick(expandable)
                }
                .angelSwell(source)
                .padding(7.5.dp),
            contentAlignment = Alignment.Center,
        ) {
            AngelGlyph(glyph, AngelTheme.colors.textPrimary, Modifier.size(19.dp))
        }
    }
}

/** The same [tile] with the glyph of the grid, for those that have one. */
@Composable
private fun GridContent(link: AngelLink, content: @Composable (AngelTileState, AngelIcon) -> Unit) {
    val spec = link.spec
    val tile = link.tile
    if (tile == null) {
        val glyph = AngelGlyphs.ofTile(spec) ?: return
        content(rememberLinkState(spec)) { tint, place -> AngelGlyph(glyph, tint, place) }
        return
    }
    val hotspot = stringResource(AngelR.string.angel_hotspot)
    val context = LocalContext.current
    TileContent(tile, wide = false) { state, own ->
        val glyph = AngelGlyphs.ofTile(spec)
        // Here it is a lock, so it lights up when the screen does not turn.
        val shown = if (spec == "rotation") state.with(active = !state.active)
            else if (spec == "hotspot") state.named(hotspot)
            else if (spec == "alarm") state.doing { if (!AngelIsland.dial(context)) state.onClick() }
            else state
        content(shown) { tint, place ->
            if (spec == "rotation" && !shown.active) {
                AngelGlyph(AngelR.drawable.angel_glyph_rotation_open, tint, place)
            } else if (glyph != null) AngelGlyph(glyph, tint, place) else own(tint, place)
        }
    }
}

@Composable
private fun GridTile(tile: AngelLink, modifier: Modifier) {
    GridContent(tile) { state, icon -> AngelGridButton(state, modifier, icon = icon) }
}

/** Two cells wide, with its name. */
@Composable
private fun WideTile(tile: AngelLink, modifier: Modifier) {
    GridContent(tile) { state, icon ->
        AngelGridCard(PillShape, modifier) {
            Row(
                Modifier.fillMaxSize().padding(if (tile.spec in LongLinks) 10.5.dp else 13.5.dp),
                Arrangement.spacedBy(if (tile.spec in LongLinks) 10.dp else 8.dp),
                Alignment.CenterVertically,
            ) {
                AngelGridButton(
                    state,
                    Modifier.fillMaxHeight().aspectRatio(1f),
                    inside = true,
                    icon = icon,
                )
                if (tile.spec in FocusSpecs) FocusName(state, Modifier.weight(1f))
                else Names(state, Modifier.weight(1f))
            }
        }
    }
}

private val FocusSpecs = setOf("dnd", "modes_dnd")

/** One line, and the arrows of a menu. */
@Composable
private fun FocusName(state: AngelTileState, modifier: Modifier) {
    val ink = AngelTheme.colors.textPrimary
    Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        AngelText(
            state.label,
            Modifier.weight(1f, fill = false),
            size = 16.sp,
            weight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Arrows(ink, Modifier.size(7.dp, 12.dp))
    }
}

/** One up and one down, as in what opens a menu. */
@Composable
private fun Arrows(ink: Color, modifier: Modifier) {
    Canvas(modifier) {
        val line = 1.6.dp.toPx()
        val edge = line / 2
        val rise = 3.dp.toPx()
        for (up in listOf(true, false)) {
            val tip = if (up) edge else size.height - edge
            val foot = if (up) tip + rise else tip - rise
            val middle = Offset(size.width / 2, tip)
            drawLine(ink, Offset(edge, foot), middle, line, StrokeCap.Round)
            drawLine(ink, Offset(size.width - edge, foot), middle, line, StrokeCap.Round)
        }
    }
}

/** Four connections in one piece of glass. Holding it, or its last cell, shows them all. */
@Composable
private fun LinkCard(links: List<AngelLink>, modifier: Modifier, onExpand: () -> Unit) {
    val open = stringResource(R.string.accessibility_quick_settings_expand)
    AngelGridCard(CardShape, modifier) {
        val gap = Arrangement.spacedBy(14.dp)
        // Flying, sharing and Wi-Fi are the big ones, and then the network of the phone.
        val order = listOf("airplane", "airdrop", "wifi", "internet", "cell", "bt", "hotspot", "vpn")
        val sorted = links.sortedBy { order.indexOf(it.spec) }
        val big = sorted.take(3)
        val small = sorted.drop(3)
        Column(Modifier.fillMaxSize().padding(13.dp), gap) {
            for (row in 0..1) {
                Row(Modifier.fillMaxWidth().weight(1f), gap) {
                    for (column in 0..1) {
                        val index = row * 2 + column
                        val cell = Modifier.weight(1f).fillMaxHeight()
                        when {
                            index < big.size -> LinkDisc(big[index], cell, onExpand)
                            index == 3 && small.isNotEmpty() ->
                                Column(
                                    cell
                                        .semantics { contentDescription = open }
                                        .clickable(null, null, role = Role.Button) { onExpand() },
                                    Arrangement.spacedBy(5.dp),
                                ) {
                                    for (pair in small.take(4).chunked(2)) {
                                        Row(
                                            Modifier.fillMaxWidth().weight(1f),
                                            Arrangement.spacedBy(5.dp),
                                        ) {
                                            for (tile in pair) {
                                                SmallDisc(tile, Modifier.weight(1f).fillMaxHeight())
                                            }
                                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                                        }
                                    }
                                    if (small.size <= 2) Spacer(Modifier.weight(1f))
                                }
                            else -> Spacer(cell)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LinkDisc(tile: AngelLink, modifier: Modifier, onExpand: () -> Unit) {
    GridContent(tile) { state, icon ->
        AngelGridButton(
            state.with(onLongClick = onExpand),
            modifier,
            inside = true,
            glyphSize = 0.52f,
            icon = icon,
        )
    }
}

/** Only shows how things are. The cell it is in opens the sheet. */
@Composable
private fun SmallDisc(tile: AngelLink, modifier: Modifier) {
    GridContent(tile) { state, icon ->
        Box(
            modifier.graphicsLayer {
                shape = CircleShape
                clip = true
            },
            contentAlignment = Alignment.Center,
        ) {
            val color =
                if (state.active) state.pigment else AngelTheme.colors.textPrimary.copy(alpha = 0.22f)
            Canvas(Modifier.fillMaxSize()) { drawRect(color) }
            icon(
                if (state.active) Color.White else AngelTheme.colors.textPrimary,
                Modifier.fillMaxSize(0.6f),
            )
        }
    }
}

/** A module with the screen for itself. It grows out of the corner where the small one was. */
@Composable
private fun Sheet(
    player: Boolean,
    links: List<AngelLink>,
    gap: Arrangement.HorizontalOrVertical,
    growth: State<Float>,
    modifier: Modifier,
    onClose: () -> Unit,
) {
    Box(modifier.clickable(null, null) { onClose() }.padding(top = HEAD)) {
        Column(
            Modifier.fillMaxWidth()
                .graphicsLayer {
                    val at = growth.value
                    transformOrigin = TransformOrigin(if (player) 1f else 0f, 0f)
                    scaleX = 0.47f + 0.53f * at
                    scaleY = scaleX
                    alpha = (at * 1.8f).coerceIn(0f, 1f)
                    translationY =
                        at * ((if (player) PLAYER_DROP.value else 0f) - SHEET_LIFT).dp.toPx()
                },
            gap,
        ) {
            // Touches on the glass do not close it.
            if (player) BigPlayer(Modifier.fillMaxWidth().clickable(null, null) {})
            else LargeLinks(links, gap)
        }
    }
}

/** What is playing: the cover, then its name, then the buttons. */
@Composable
private fun PlayerCard(modifier: Modifier, onExpand: () -> Unit) {
    val player = rememberNowPlaying()
    val view = LocalView.current
    AngelGridCard(
        CardShape,
        modifier.pointerInput(Unit) {
            detectTapGestures(
                onLongPress = {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    onExpand()
                }
            )
        },
    ) {
        Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 14.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Cover(player, Modifier.size(51.dp), 12)
                Outputs()
            }
            Spacer(Modifier.weight(1f))
            Titles(player, 15)
            Spacer(Modifier.height(4.dp))
            PlayerButtons(player, 1f)
        }
    }
}

/** Where it sounds. */
@Composable
private fun Outputs() {
    val context = LocalContext.current
    val source = remember { MutableInteractionSource() }
    val name = stringResource(R.string.media_output_dialog_accessibility_title)
    Box(
        Modifier.size(39.dp)
            .angelSwell(source)
            .background(AngelTheme.colors.textPrimary.copy(alpha = 0.22f), CircleShape)
            .semantics { contentDescription = name }
            .clickable(source, null, role = Role.Button) {
                context.showOutputs()
            },
        contentAlignment = Alignment.Center,
    ) {
        AngelGlyph(
            AngelR.drawable.angel_glyph_airplay_audio,
            AngelTheme.colors.textPrimary,
            Modifier.size(22.dp),
        )
    }
}

private const val OUTPUTS =
    "com.android.systemui.action.LAUNCH_SYSTEM_MEDIA_OUTPUT_DIALOG"

/**
 * The same with a whole page for itself. Everything in it is as wide as the glass allows, so all
 * the measures are in parts of its width, which is 294 where they were taken.
 */
@Composable
private fun BigPlayer(modifier: Modifier) {
    val player = rememberNowPlaying()
    val context = LocalContext.current
    val ink = AngelTheme.colors.textPrimary
    AngelGridCard(CardShape, modifier) {
        BoxWithConstraints {
            val u = maxWidth / 294
            Column(
                Modifier.fillMaxWidth().height(u * 527).padding(horizontal = u * 22),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(u * 23))
                Cover(player, Modifier.fillMaxWidth().aspectRatio(1f), 10)
                Spacer(Modifier.height(u * 19))
                Row(
                    Modifier.fillMaxWidth().height(u * 40),
                    Arrangement.spacedBy(12.dp),
                    Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) { Titles(player, 17) }
                    Waves(player.playing, ink)
                }
                Spacer(Modifier.height(u * 1))
                Progress(player, ink)
                Row(
                    Modifier.fillMaxWidth().height(u * 52).padding(horizontal = u * 42),
                    Arrangement.SpaceBetween,
                    Alignment.CenterVertically,
                ) {
                    PlayerKeys(player, 1.35f)
                }
                Spacer(Modifier.height(u * 14))
                AngelVolumeLine(Modifier.fillMaxWidth())
                Spacer(Modifier.height(u * 8))
                Row(
                    Modifier.height(29.dp)
                        .background(ink.copy(alpha = 0.22f), CircleShape)
                        .clickable(null, null, role = Role.Button) { context.showOutputs() }
                        .padding(horizontal = 11.dp),
                    Arrangement.spacedBy(5.dp),
                    Alignment.CenterVertically,
                ) {
                    AngelGlyph(AngelR.drawable.angel_glyph_airplay_audio, ink, Modifier.size(16.dp))
                    AngelText(
                        stringResource(AngelR.string.angel_airplay),
                        color = ink,
                        size = 13.sp,
                        weight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

/** Six small bars that dance while it sounds, and are dots when it does not. */
@Composable
private fun Waves(playing: Boolean, ink: Color) {
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        if (!playing) time.floatValue = 0f
        else while (true) withFrameMillis { time.floatValue = it % 100_000 / 1000f }
    }
    Canvas(Modifier.size(20.dp, 18.dp)) {
        val wide = 2.dp.toPx()
        val step = (size.width - wide) / 5
        val now = time.floatValue
        for (bar in 0..5) {
            val much =
                if (now == 0f) 0f
                else 0.5f + 0.5f * sin(now * (5.1f + bar * 0.83f) + bar * 1.9f) * sin(now * 3.3f + bar)
            val tall = wide + (size.height - wide) * much.coerceIn(0f, 1f)
            drawRoundRect(
                ink,
                Offset(step * bar, (size.height - tall) / 2),
                Size(wide, tall),
                CornerRadius(wide / 2),
            )
        }
    }
}

/** How much of the song has gone, and how much is left. */
@Composable
private fun Progress(player: AngelNowPlaying, ink: Color) {
    var now by remember { mutableLongStateOf(0L) }
    var dragged by remember { mutableStateOf<Float?>(null) }
    val length = player.length
    LaunchedEffect(player, player.title, player.playing, length) {
        while (true) {
            now = player.position()
            if (!player.playing) break
            delay(500)
        }
    }
    val there = length > 0
    val part = { dragged ?: if (there) now.toFloat() / length else 0f }
    AngelLine(
        part,
        stringResource(AngelR.string.angel_page_player),
        Modifier.fillMaxWidth(),
        thick = 6.dp,
        enabled = there,
        onValueChange = { dragged = it },
        onValueChangeFinished = {
            dragged?.let {
                now = (it * length).toLong()
                player.seek(now)
            }
            dragged = null
        },
    )
    Row(Modifier.fillMaxWidth().offset(y = (-6).dp), Arrangement.SpaceBetween) {
        val gone = (part() * length).toLong()
        for (text in listOf(clock(gone, there), if (there) "-" + clock(length - gone, true) else clock(0, false))) {
            AngelText(text, color = ink.copy(alpha = 0.72f), size = 12.sp, weight = FontWeight.Medium)
        }
    }
}

private fun clock(time: Long, there: Boolean) =
    if (there) DateUtils.formatElapsedTime(time.coerceAtLeast(0) / 1000).removePrefix("0")
    else "--:--"

internal fun Context.showOutputs() = sendBroadcast(Intent(OUTPUTS).setPackage(packageName))

@Composable
private fun Cover(player: AngelNowPlaying, modifier: Modifier, corner: Int) {
    val ink = AngelTheme.colors.textPrimary
    val shape = RoundedCornerShape(corner.dp)
    val cover = player.cover
    if (cover != null) {
        Image(cover, null, modifier.clip(shape), contentScale = ContentScale.Crop)
    } else {
        Box(
            modifier.background(ink.copy(alpha = 0.20f), shape),
            contentAlignment = Alignment.Center,
        ) {
        }
    }
}

@Composable
private fun Titles(player: AngelNowPlaying, size: Int) {
    AngelText(
        player.title ?: stringResource(AngelR.string.angel_not_playing),
        size = size.sp,
        weight = FontWeight.SemiBold,
        maxLines = 1,
    )
    player.artist?.let {
        AngelText(
            it,
            color = AngelTheme.colors.textPrimary.copy(alpha = 0.65f),
            size = (size - 1).sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun PlayerButtons(player: AngelNowPlaying, scale: Float) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        PlayerKeys(player, scale)
    }
}

@Composable
private fun PlayerKeys(player: AngelNowPlaying, scale: Float) {
    val on = player.title != null
    PlayerButton(
        AngelR.drawable.angel_glyph_previous,
        stringResource(R.string.controls_media_button_prev),
        on,
        30.dp * scale,
    ) {
        player.previous()
    }
    PlayerButton(
        if (player.playing) AngelR.drawable.angel_glyph_pause
        else AngelR.drawable.angel_glyph_play,
        stringResource(
            if (player.playing) R.string.controls_media_button_pause
            else R.string.controls_media_button_play
        ),
        on,
        38.dp * scale,
    ) {
        player.toggle()
    }
    PlayerButton(
        AngelR.drawable.angel_glyph_next,
        stringResource(R.string.controls_media_button_next),
        on,
        30.dp * scale,
    ) {
        player.next()
    }
}

@Composable
private fun PlayerButton(
    glyph: Int,
    description: String,
    enabled: Boolean,
    size: Dp,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.size(44.dp)
            .angelSwell(source)
            .semantics { contentDescription = description }
            .clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AngelGlyph(
            glyph,
            AngelTheme.colors.textPrimary.copy(alpha = if (enabled || glyph == AngelR.drawable.angel_glyph_play) 1f else 0.72f),
            Modifier.size(size),
        )
    }
}
