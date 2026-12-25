/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.theangelos.ui.R
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.theme.AngelTheme
import org.theangelos.ui.theme.fontFamily
import org.theangelos.ui.theme.milk

// Measured on the real one, in points of a screen of 393 by 852.
private val ClockCompact = 127.dp
private val ListTop = 242.dp
private val MiniListTop = 122.dp
private val WidgetRoom = 84.dp
private val CardMargin = 11.dp
private val CardGap = 8.dp
private val ButtonSize = 60.dp
private val ButtonSide = 77.dp
private val ButtonBottom = 81.dp
private val BottomRoom = 152.dp

/** What the finger may not take from the panel, which is what closes the cover. */
private val HandleZone = 56.dp

private val Soft = Color.White.copy(alpha = 0.62f)

private val LocalCover = compositionLocalOf<AngelCover> { error("No cover") }
/** The notification that has been held, lifted over all the others, and where it was. */
private class Lifted(val notice: CoverNotice, val from: Float)

private val LocalLift = compositionLocalOf { mutableStateOf<Lifted?>(null) }
private val LocalScreen = compositionLocalOf { ScreenSize(1, 1) }

@Composable
internal fun CoverFace(cover: AngelCover) {
    AngelTheme {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val screen = ScreenSize(constraints.maxWidth, constraints.maxHeight)
            CompositionLocalProvider(
                LocalCover provides cover,
                LocalScreen provides screen,
                LocalLift provides remember { mutableStateOf(null) },
            ) {
                Face(cover, screen)
            }
        }
    }
}

@Composable
private fun Face(cover: AngelCover, screen: ScreenSize) {
    val density = LocalDensity.current
    val view = androidx.compose.ui.platform.LocalView.current
    val list = rememberLazyListState()
    val open = remember { mutableStateMapOf<String, Boolean>() }
    val notices = cover.notices
    val fresh = remember(notices) { notices.filter { it.fresh }.groupBy { it.owner } }
    val older = remember(notices) { notices.filterNot { it.fresh }.groupBy { it.owner } }
    val player = rememberNowPlaying()
    val hasPlayer = AngelTheme.style[AngelOptions.LockMedia] && player.title != null && !player.isCleared

    // Each visit starts from the top, with everything stacked again.
    LaunchedEffect(cover.visit) {
        open.clear()
        list.scrollToItem(0)
    }

    val style = AngelTheme.style
    val look =
        LockLooks.current.copy(
            font = style[AngelOptions.LockFont],
            height = style[AngelOptions.LockHeight],
        )
    val tall = if (look.mini) 0.dp else look.height.dp
    val compact = minOf(tall, ClockCompact)
    // With cards on the screen the widgets go up with the clock, and otherwise they stay low.
    val hasCards = cover.notices.isNotEmpty() || hasPlayer
    val shelf = if (look.widgets.isNotEmpty() && hasCards) WidgetRoom else 0.dp
    val listTop = (if (look.mini) MiniListTop else ListTop) + shelf
    // They wait at the bottom, as far down as they fit: on the lock the new ones, and otherwise the
    // first ones there are.
    var restHeight by remember { mutableStateOf(0) }
    val top =
        run {
            with(density) {
                val free = screen.height.toDp() - BottomRoom - restHeight.toDp()
                maxOf(free, ClockTop + tall + 14.dp + shelf).coerceAtLeast(listTop)
            }
        }
    val topPx = with(density) { top.toPx() }
    val listY by remember(topPx) {
        derivedStateOf {
            if (list.firstVisibleItemIndex > 0) -topPx else topPx - list.firstVisibleItemScrollOffset
        }
    }

    // It rests either all the way down or all the way up, never in between.
    val travel = topPx - with(density) { listTop.toPx() }
    LaunchedEffect(list.isScrollInProgress) {
        if (list.isScrollInProgress || list.firstVisibleItemIndex > 0) {
            return@LaunchedEffect
        }
        val at = list.firstVisibleItemScrollOffset.toFloat()
        if (at <= 0f || at >= travel) return@LaunchedEffect
        list.animateScrollBy(if (at > travel * 0.4f) travel - at else -at, spring(1f, 260f))
    }

    SideEffect {
        val handle = with(density) { HandleZone.toPx() }
        val bar = with(density) { 44.dp.toPx() }
        val centre = with(density) { ButtonSide.toPx() }
        val reach = with(density) { ButtonSize.toPx() } * 0.8f
        val row = screen.height - with(density) { ButtonBottom.toPx() }
        cover.takesTouch = { x, y ->
            val onButton =
                kotlin.math.abs(y - row) < reach &&
                    (kotlin.math.abs(x - centre) < reach ||
                        kotlin.math.abs(x - (screen.width - centre)) < reach)
            onButton || (y > bar && y < screen.height - handle && !cover.isOnSensor(x, y))
        }
    }

    // The cover of the song takes the screen if there is room for it: with nothing new to be read.
    val bigArt = cover.showsArt && hasPlayer && player.cover != null && fresh.isEmpty()
    val art = animateFloatAsState(if (bigArt) 1f else 0f, spring(1f, 210f), label = "art")
    LaunchedEffect(player.cover, cover.showsArt) {
        val picture = player.cover
        cover.art =
            if (picture == null || !cover.showsArt) cover.art
            else withContext(Dispatchers.Default) { CoverWallpaper.ofArt(picture.asAndroidBitmap()) }
    }
    DisposableEffect(Unit) {
        cover.artShade = { art.value }
        onDispose { cover.artShade = { 0f } }
    }
    val ground = with(density) { remember { CoverGlass(this.density) } }
    Canvas(Modifier.fillMaxSize()) { drawIntoCanvas { ground.drawArt(it.nativeCanvas, cover.scene(screen)) } }
    val seen by remember { derivedStateOf { art.value > 0.01f } }
    var artPlace by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    if (seen) {
        player.cover?.let { picture ->
            BigArt(picture, { art.value }, { topPx - listY }, { artPlace = it }) { cover.showsArt = false }
        }
        // The colors of the song are over the bar with the network and the battery, so it is
        // drawn again on them.
        var turn by remember { mutableIntStateOf(0) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(1000)
                turn++
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            turn
            drawIntoCanvas { cover.drawBar(it.nativeCanvas, art.value) }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().pointerInput(Unit) {
            // Only where there is nothing else, as the cards take their own.
            detectTapGestures(
                onLongPress = {
                    view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                    cover.editLock()
                },
                onTap = {
                    // The list is over the cover of the song, and takes the finger first.
                    if (cover.showsArt && artPlace.contains(it)) cover.showsArt = false
                    else cover.turnPicture(LockTurn.TAP)
                },
            )
        },
        state = list,
        contentPadding = PaddingValues(start = CardMargin, end = CardMargin, bottom = BottomRoom),
        verticalArrangement = Arrangement.spacedBy(CardGap),
    ) {
        item("top") { Spacer(Modifier.height((top - CardGap).coerceAtLeast(0.dp))) }
        val groups = older.entries.toList()
        val front = if (cover.isLock) emptyList() else groups.take(2)
        item("front") {
            Column(
                Modifier.onSizeChanged { restHeight = it.height },
                verticalArrangement = Arrangement.spacedBy(CardGap),
            ) {
                // Each one is over the next, which hides behind it when there is no more room.
                var depth = 0f
                for ((owner, group) in fresh) {
                    val under = depth--
                    key(owner) { Stack("new:$owner", group, open, Modifier.zIndex(under)) }
                }
                if (hasPlayer) {
                    Clearable({
                        cover.showsArt = false
                        player.clear()
                    }) {
                        Player(player, { art.value }) { cover.showsArt = !cover.showsArt }
                    }
                }
                if (front.isNotEmpty()) Heading(onClear = { cover.clear(older.values.flatten()) })
                for ((owner, group) in front) {
                    val under = depth--
                    key(owner) { Stack("old:$owner", group, open, Modifier.zIndex(under)) }
                }
            }
        }
        if (cover.isLock && groups.isNotEmpty()) {
            item("heading") { Heading(onClear = { cover.clear(older.values.flatten()) }) }
        }
        itemsIndexed(groups.drop(front.size), key = { _, it -> "old:" + it.key }) { index, (owner, group) ->
            // On the lock they wait out of sight, and nobody should see them go there.
            val moves = if (cover.isLock) null else spring<IntOffset>(0.86f, 380f)
            Box(Modifier.zIndex(-1f - index).animateItem(placementSpec = moves)) { Stack("old:$owner", group, open) }
        }
        if (groups.isEmpty()) {
            item("none") {
                Label(
                    stringResource(R.string.angel_cover_none),
                    17.sp,
                    color = Soft,
                    modifier = Modifier.fillMaxWidth().sinking(fades = true).padding(top = 40.dp),
                    centred = true,
                )
            }
        }
        // Enough room to bring the clock down to its small size even with an empty list.
        item("room") { Spacer(Modifier.height(screenRest(screen))) }
    }

    Clock(look, tall, compact, listTop, listY = { listY }, fold = { art.value })
    if (look.widgets.isNotEmpty()) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - art.value }) {
            LockWidgetRow(
                look.widgets,
                if (hasCards) {
                    Modifier.align(Alignment.TopCenter).offset {
                        // Right under the figures, however tall they are now.
                        val low = ClockTop.toPx() + 10.dp.toPx()
                        val under = low + compact.toPx() + (listY - listTop.toPx())
                        val most = low + tall.toPx()
                        IntOffset(0, minOf(under, most).toInt())
                    }
                } else {
                    if (look.widgetsUp) Modifier.align(Alignment.TopCenter).padding(top = look.widgetTop)
                    else Modifier.align(Alignment.BottomCenter).padding(bottom = 152.dp)
                },
            )
        }
    }
    Buttons(cover, look)
    Sensor(cover)

    val lift = LocalLift.current
    val gone = lift.value?.let { up -> notices.none { it.key == up.notice.key } } ?: false
    LaunchedEffect(cover.visit, cover.isShown, gone) { lift.value = null }
    lift.value?.let { up -> key(up.notice.key) { LiftedCard(up) { lift.value = null } } }
}

/** The held card alone over the wallpaper out of focus, with what can be done with it below. */
@Composable
private fun LiftedCard(up: Lifted, gone: () -> Unit) {
    val cover = LocalCover.current
    val screen = LocalScreen.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val rise = remember { Animatable(0f) }
    var height by remember { mutableStateOf(0) }
    val keyboard = WindowInsets.ime.getBottom(density)
    val close: () -> Unit = {
        scope.launch {
            rise.animateTo(0f, spring(1f, 520f))
            gone()
        }
    }
    LaunchedEffect(Unit) { rise.animateTo(1f, spring(0.78f, 340f)) }
    DisposableEffect(Unit) {
        val back = Runnable { close() }
        val before = AngelPanel.onBack
        AngelPanel.onBack = back
        onDispose { if (AngelPanel.onBack === back) AngelPanel.onBack = before }
    }
    val low = screen.height - maxOf(keyboard.toFloat(), with(density) { 40.dp.toPx() })
    val room = low - with(density) { 12.dp.toPx() } - height
    val top by
        animateFloatAsState(
            minOf(up.from, room).coerceAtLeast(with(density) { 60.dp.toPx() }),
            spring(0.86f, 380f),
        )
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = rise.value.coerceIn(0f, 1f) }
            .frosted(0.dp, Color.Black.copy(alpha = 0.28f))
            .pointerInput(Unit) { detectTapGestures { close() } }
    )
    Column(
        Modifier.fillMaxWidth()
            .padding(horizontal = CardMargin)
            .graphicsLayer {
                val t = rise.value
                translationY = up.from + (top - up.from) * t
                scaleX = 1f + 0.02f * t
                scaleY = scaleX
            }
            .onSizeChanged { height = it.height },
        verticalArrangement = Arrangement.spacedBy(CardGap),
    ) {
        Column(
            Modifier.fillMaxWidth().frosted(24.dp).pointerInput(up.notice) {
                detectTapGestures {
                    cover.open(up.notice)
                    gone()
                }
            }
        ) {
            CardContent(up.notice, 0, true)
        }
        if (up.notice.actions.isNotEmpty()) {
            Column(
                Modifier.fillMaxWidth()
                    .graphicsLayer {
                        val t = rise.value
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        alpha = t.coerceIn(0f, 1f)
                        scaleX = 0.6f + 0.4f * t
                        scaleY = scaleX
                    }
                    .frosted(24.dp)
            ) {
                Actions(up.notice, line = false, done = close)
            }
        }
    }
}

@Composable
private fun screenRest(screen: ScreenSize): Dp =
    with(LocalDensity.current) { (screen.height.toDp() - ListTop - BottomRoom - 120.dp) * 0.5f }

/** The hour. Each visit already starts with the right one, not with that of the last time. */
@Composable
private fun rememberMinute(): Long {
    val cover = LocalCover.current
    var now by remember(cover.visit) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(cover.visit, cover.isShown) {
        while (cover.isShown) {
            now = System.currentTimeMillis()
            delay(DateUtils.MINUTE_IN_MILLIS - now % DateUtils.MINUTE_IN_MILLIS + 20)
        }
    }
    return now
}

// The date and the clock

@Composable
private fun Clock(look: LockLook, tall: Dp, compact: Dp, listTop: Dp, listY: () -> Float, fold: () -> Float) {
    val context = LocalContext.current
    val cover = LocalCover.current
    val screen = LocalScreen.current
    val now = rememberMinute()
    val words = remember(now, context.resources.configuration) { lockWords(context, now) }
    val clock = with(LocalDensity.current) { remember { LockClock(density) } }

    Canvas(Modifier.fillMaxSize().semantics { contentDescription = "${words.time}, ${words.date}" }) {
        val list = listY()
        val room = list - listTop.toPx() + compact.toPx()
        val height = room.coerceIn(compact.toPx(), tall.toPx().coerceAtLeast(compact.toPx()))
        // Once it is as small as it gets, it leaves with the list.
        val pushed = (list - listTop.toPx()).coerceAtMost(0f)
        if (pushed < -ClockTop.toPx() - height) return@Canvas
        clock.draw(this, look, words, height, pushed, cover.slide, cover.scene(screen), if (look.mini) 1f else fold())
        if (cover.isLock) padlock(cover.isUnlocked, 58.dp.toPx() + pushed)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.padlock(open: Boolean, y: Float) {
    val u = 1.dp.toPx()
    val c = size.width / 2
    drawRoundRect(
        Color.White,
        Offset(c - 7 * u, y),
        Size(14 * u, 11 * u),
        androidx.compose.ui.geometry.CornerRadius(2.6f * u),
    )
    rotate(if (open) -28f else 0f, Offset(c - 4.4f * u, y)) {
        drawArc(
            Color.White,
            180f,
            180f,
            false,
            Offset(c - 4.4f * u, y - 7.5f * u),
            Size(8.8f * u, 9f * u),
            style = Stroke(1.9f * u),
        )
        drawLine(Color.White, Offset(c - 4.4f * u, y - 3 * u), Offset(c - 4.4f * u, y + u), 1.9f * u)
        if (!open) {
            drawLine(Color.White, Offset(c + 4.4f * u, y - 3 * u), Offset(c + 4.4f * u, y + u), 1.9f * u)
        }
    }
}

// The cards

/** Glass that knows where it is on the screen, so the wallpaper goes on through it. */
@Composable
private fun Modifier.frosted(radius: Dp, tint: Color = Color.White.copy(alpha = 0.14f)): Modifier {
    val cover = LocalCover.current
    val screen = LocalScreen.current
    val glass = with(LocalDensity.current) { remember { CoverGlass(density) } }
    var place by remember { mutableStateOf(Offset.Zero) }
    val argb = milk(tint, AngelTheme.style).toArgb()
    return onGloballyPositioned { place = it.positionInRoot() }
        .drawBehind {
            drawIntoCanvas {
                glass.draw(
                    it.nativeCanvas,
                    cover.scene(screen),
                    place.x,
                    place.y + cover.slide,
                    size.width,
                    size.height,
                    radius.toPx().coerceAtMost(size.minDimension / 2),
                    argb,
                )
            }
        }
}

/**
 * The cards wait in a pile over the buttons: of the one that comes next only the lower end is seen,
 * narrower and behind the last whole one. What is not a card just [fades].
 */
@Composable
private fun Modifier.sinking(fades: Boolean = false): Modifier {
    val screen = LocalScreen.current
    var bottom by remember { mutableStateOf(0f) }
    return onGloballyPositioned { bottom = it.positionInRoot().y + it.size.height }
        .graphicsLayer {
            val over = bottom - (screen.height - BottomRoom.toPx() + 4.dp.toPx())
            if (over <= 0f) return@graphicsLayer
            val sunk = over / (size.height + CardGap.toPx())
            if (fades) {
                alpha = (1f - sunk * 1.6f).coerceIn(0f, 1f)
                return@graphicsLayer
            }
            val near = sunk.coerceAtMost(1f)
            transformOrigin = TransformOrigin(0.5f, 1f)
            scaleX = 1f - near * 0.12f
            scaleY = scaleX
            translationY = near * 21.dp.toPx() - over
            alpha = (1f - (sunk - 1f) * 3f).coerceIn(0f, 1f)
        }
}

@Composable
private fun Stack(
    id: String,
    group: List<CoverNotice>,
    open: MutableMap<String, Boolean>,
    modifier: Modifier = Modifier,
) {
    val cover = LocalCover.current
    val expanded = open[id] == true && group.size > 1
    Column(
        modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CardGap),
    ) {
        if (expanded) {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Label(group[0].app, 20.sp, FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Pill(stringResource(R.string.angel_cover_less)) { open.remove(id) }
                ClearButton { cover.clear(group) }
            }
            // They come out from behind the first one.
            val fan = remember { Animatable(0f) }
            LaunchedEffect(Unit) { fan.animateTo(1f, spring(0.82f, 300f)) }
            for ((n, notice) in group.withIndex()) {
                Box(
                    Modifier.zIndex(-n.toFloat()).graphicsLayer {
                        translationY = (fan.value - 1f) * n * (size.height + CardGap.toPx())
                        if (n > 0) alpha = (fan.value * 1.6f).coerceIn(0f, 1f)
                    }
                ) {
                    Card(notice, emptyList()) { cover.open(notice) }
                }
            }
        } else {
            val behind = (group.size - 1).coerceAtMost(2)
            Box(Modifier.fillMaxWidth().padding(bottom = 8.dp * behind)) {
                for (n in behind downTo 1) {
                    Box(
                        Modifier.matchParentSize()
                            .offset(y = 8.dp * n)
                            .padding(horizontal = 12.dp * n)
                            .sinking()
                            .graphicsLayer { alpha = 1f - n * 0.25f }
                            .frosted(24.dp, Color.White.copy(alpha = 0.10f))
                    )
                }
                Card(group[0], group.drop(1)) {
                    if (group.size > 1) open[id] = true else cover.open(group[0])
                }
            }
        }
    }
}

/** One notification. Clearing it takes [rest] with it, the ones it has behind. */
@Composable
private fun Card(notice: CoverNotice, rest: List<CoverNotice>, onTap: () -> Unit) {
    val cover = LocalCover.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    // The finger moves it at once. Only what happens when it lets go is an animation.
    var shift by remember(notice.key) { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf<Job?>(null) }
    suspend fun glide(to: Float, speed: Float = 0f) =
        animate(shift, to, speed, spring(0.82f, 420f)) { value, _ -> shift = value }
    fun back() {
        settling?.cancel()
        settling = scope.launch { glide(0f) }
    }
    var width by remember { mutableStateOf(1) }
    val lift = LocalLift.current
    val isLifted = lift.value?.notice?.key == notice.key
    var at by remember { mutableFloatStateOf(0f) }
    var pressed by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (pressed) 0.97f else 1f, spring(0.7f, 600f))
    val choices = with(density) { 164.dp.toPx() }

    // The finger is followed from here, because the card itself moves away from under it.
    Box(
        Modifier.fillMaxWidth()
            .sinking()
            .onSizeChanged { width = it.width }
            .draggable(
                rememberDraggableState { by ->
                    shift = (shift + by).coerceAtMost(width * 0.5f)
                },
                Orientation.Horizontal,
                onDragStarted = { settling?.cancel() },
                onDragStopped = { speed ->
                    val end = shift + speed * 0.12f
                    settling = scope.launch { when {
                        end < -width * 0.62f && cover.canClear(notice) -> {
                            glide(-width * 1.1f, speed)
                            cover.clear(rest + notice)
                            // Still here if the system has kept it.
                            delay(600)
                            glide(0f)
                        }
                        end < -choices * 0.4f ->
                            glide(-choices, speed)
                        end > width * 0.4f -> {
                            cover.open(notice)
                            glide(0f)
                        }
                        else -> glide(0f, speed)
                    } }
                },
            )
    ) {
        val revealed by remember { derivedStateOf { shift < -1f } }
        if (revealed) {
            Row(
                Modifier.matchParentSize(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                Choice(R.string.angel_cover_options, { -shift / choices }) {
                    back()
                    cover.showOptions(notice)
                }
                Choice(R.string.angel_cover_clear, { -shift / choices }) {
                    cover.clear(rest + notice)
                    back()
                }
            }
        }
        Column(
            Modifier.fillMaxWidth()
                .onGloballyPositioned { at = it.positionInRoot().y }
                .graphicsLayer {
                    // What is seen meanwhile is the one that has been lifted.
                    alpha = if (isLifted) 0f else 1f
                    translationX = shift
                    scaleX = press
                    scaleY = press
                }
                .pointerInput(notice, rest) {
                    detectTapGestures(
                        onPress = {
                            pressed = true
                            tryAwaitRelease()
                            pressed = false
                        },
                        onLongPress = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            lift.value = Lifted(notice, at)
                        },
                    ) {
                        when {
                            shift < -1f -> back()
                            else -> onTap()
                        }
                    }
                }
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    onClick {
                        onTap()
                        true
                    }
                }
                .frosted(24.dp)
                .animateContentSize(spring(0.86f, 380f))
        ) {
            CardContent(notice, rest.size, false)
        }
    }
}

/** What is inside of a banner, whose glass is not of the cover. */
@Composable
internal fun CoverBanner(cover: AngelCover, notice: CoverNotice, whole: Boolean, done: () -> Unit) {
    AngelTheme {
        CompositionLocalProvider(LocalCover provides cover) {
            Column(Modifier.fillMaxWidth().animateContentSize(spring(0.86f, 380f))) {
                if (notice.isRinging) {
                    Ringing(notice, done)
                } else {
                    CardContent(notice, 0, whole)
                    if (whole) Actions(notice, done = done)
                }
            }
        }
    }
}

/** Somebody is calling: who, and the red and green buttons. */
@Composable
private fun Ringing(notice: CoverNotice, done: () -> Unit) {
    val cover = LocalCover.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 84.dp).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        (notice.person ?: notice.icon)?.let {
            Picture(it, Modifier.size(46.dp).clip(CircleShape))
        }
        Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
            Label(notice.text.toString(), 14.sp, color = Soft)
            Label(notice.title.toString(), 18.sp, FontWeight.SemiBold)
        }
        for (accept in listOf(false, true)) {
            Box(
                Modifier.padding(start = if (accept) 14.dp else 0.dp)
                    .size(46.dp)
                    .background(Color(if (accept) 0xFF34C759 else 0xFFFF3B30), CircleShape)
                    .tap(
                        stringResource(
                            if (accept) R.string.angel_call_accept else R.string.angel_call_decline
                        )
                    ) {
                        cover.pickUp(notice, accept)
                        done()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Glyph(
                    if (accept) R.drawable.angel_glyph_call else R.drawable.angel_glyph_hang_up,
                    27.dp,
                )
            }
        }
    }
}

/** The buttons of a notification. The ones that need an answer turn into a line to write it. */
@Composable
private fun Actions(notice: CoverNotice, line: Boolean = true, done: () -> Unit) {
    val cover = LocalCover.current
    var answering by remember(notice.entry.key) { mutableStateOf<Int?>(null) }
    answering?.let { index ->
        Answer {
            cover.answer(notice, index, it)
            answering = null
            done()
        }
        return
    }
    for ((n, action) in notice.actions.withIndex()) {
        Box(
            Modifier.fillMaxWidth()
                .drawBehind {
                    if (line || n > 0) {
                        drawRect(Color.White.copy(alpha = 0.16f), size = Size(size.width, 1f))
                    }
                }
                .pointerInput(action) {
                    detectTapGestures {
                        if (cover.canAnswer(notice, n)) {
                            answering = n
                        } else {
                            cover.act(notice, n)
                            done()
                        }
                    }
                }
                .padding(horizontal = 16.dp, vertical = 13.dp)
        ) {
            Label(action, 16.sp, FontWeight.Medium)
        }
    }
}

@Composable
private fun Answer(send: (String) -> Unit) {
    val cover = LocalCover.current
    var words by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val sendLabel = stringResource(R.string.angel_cover_send)
    // The window only takes the keyboard while this is here.
    DisposableEffect(Unit) {
        cover.type(true)
        onDispose { cover.type(false) }
    }
    LaunchedEffect(Unit) {
        delay(120)
        focus.requestFocus()
    }
    Row(
        Modifier.fillMaxWidth()
            .padding(10.dp)
            .background(Color.Black.copy(alpha = 0.22f), RoundedCornerShape(19.dp))
            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            words,
            { words = it },
            Modifier.weight(1f).focusRequester(focus),
            textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
            cursorBrush = SolidColor(Color(0xFF0A84FF)),
            maxLines = 4,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { if (words.isNotBlank()) send(words) }),
        )
        Box(
            Modifier.size(30.dp)
                .background(
                    Color(0xFF0A84FF).copy(alpha = if (words.isBlank()) 0.35f else 1f),
                    CircleShape,
                )
                .tap(sendLabel) { if (words.isNotBlank()) send(words) },
            contentAlignment = Alignment.Center,
        ) {
            Glyph(R.drawable.angel_glyph_send, 17.dp)
        }
    }
}

@Composable
private fun CardContent(notice: CoverNotice, more: Int, whole: Boolean) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 66.dp).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp)) {
            val person = notice.person
            if (person != null) {
                Picture(person, Modifier.size(38.dp).clip(CircleShape))
                notice.icon?.let {
                    Picture(it, Modifier.align(Alignment.BottomEnd).size(18.dp))
                }
            } else {
                notice.icon?.let { Picture(it, Modifier.size(38.dp).align(Alignment.Center)) }
            }
        }
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label(
                    notice.title.toString(),
                    15.sp,
                    FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Label(ago(notice.time), 13.sp, color = Soft, modifier = Modifier.padding(start = 8.dp))
            }
            if (notice.text.isNotBlank()) {
                Label(notice.text.toString(), 15.sp, lines = if (whole) 14 else 4)
            }
            if (more > 0) {
                Label(
                    LocalContext.current.resources.getQuantityString(
                        R.plurals.angel_cover_more,
                        more,
                        more,
                    ),
                    13.sp,
                    color = Soft,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        notice.picture?.let {
            Picture(it, Modifier.padding(start = 10.dp).size(38.dp).clip(RoundedCornerShape(7.dp)))
        }
    }
}

@Composable
private fun ago(time: Long): String {
    val now = rememberMinute()
    val context = LocalContext.current
    return remember(now, time) {
        val age = now - time
        when {
            age < DateUtils.MINUTE_IN_MILLIS -> context.getString(R.string.angel_cover_now)
            age < DateUtils.HOUR_IN_MILLIS ->
                DateUtils.getRelativeTimeSpanString(
                        time,
                        now,
                        DateUtils.MINUTE_IN_MILLIS,
                        DateUtils.FORMAT_ABBREV_RELATIVE,
                    )
                    .toString()
            DateUtils.isToday(time) -> DateFormat.getTimeFormat(context).format(Date(time))
            age < DateUtils.WEEK_IN_MILLIS ->
                DateUtils.formatDateTime(
                    context,
                    time,
                    DateUtils.FORMAT_SHOW_WEEKDAY or
                        DateUtils.FORMAT_ABBREV_WEEKDAY or
                        DateUtils.FORMAT_SHOW_TIME,
                )
            else -> DateUtils.formatDateTime(context, time, DateUtils.FORMAT_ABBREV_MONTH)
        }
    }
}

/** What shows up under a card that is pulled aside. */
@Composable
private fun Choice(label: Int, shown: () -> Float, onClick: () -> Unit) {
    val text = stringResource(label)
    Box(
        Modifier.width(74.dp)
            .fillMaxHeight()
            .graphicsLayer {
                val t = shown().coerceIn(0f, 1f)
                alpha = t
                scaleX = 0.7f + 0.3f * t
                scaleY = scaleX
            }
            .frosted(24.dp)
            .tap(text, onClick),
        contentAlignment = Alignment.Center,
    ) {
        Label(text, 14.sp, FontWeight.Medium)
    }
}

@Composable
private fun Heading(onClear: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .sinking(fades = true)
            .padding(start = 12.dp, end = 2.dp, top = 14.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(
            stringResource(R.string.angel_cover_title),
            22.sp,
            FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        ClearButton(onClear)
    }
}

/** A cross that asks before it clears. */
@Composable
private fun ClearButton(onClear: () -> Unit) {
    var asks by remember { mutableStateOf(false) }
    val text = stringResource(R.string.angel_cover_clear)
    LaunchedEffect(asks) {
        if (asks) {
            delay(3000)
            asks = false
        }
    }
    Box(
        Modifier.animateContentSize(spring(0.8f, 500f))
            .height(30.dp)
            .frosted(15.dp)
            .tap(text) {
                if (asks) onClear()
                asks = !asks
            },
        contentAlignment = Alignment.Center,
    ) {
        if (asks) {
            Label(text, 15.sp, FontWeight.Medium, modifier = Modifier.padding(horizontal = 14.dp))
        } else {
            Canvas(Modifier.size(30.dp)) {
                val a = 10.5.dp.toPx()
                val b = size.width - a
                val w = 1.9.dp.toPx()
                drawLine(Color.White, Offset(a, a), Offset(b, b), w, StrokeCap.Round)
                drawLine(Color.White, Offset(b, a), Offset(a, b), w, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun Pill(text: String, onClick: () -> Unit) {
    Box(
        Modifier.height(30.dp).frosted(15.dp).tap(text, onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Label(text, 15.sp, FontWeight.Medium)
    }
}

/** Pulled to the left it leaves room for a button that takes it away. */
@Composable
private fun Clearable(clear: () -> Unit, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val shift = remember { Animatable(0f) }
    val room = with(LocalDensity.current) { (74.dp + 8.dp).toPx() }
    var width by remember { mutableStateOf(0) }
    val leave: () -> Unit = {
        scope.launch {
            shift.animateTo(-width * 1.1f, spring(1f, 420f))
            clear()
        }
    }
    Box(
        Modifier.fillMaxWidth()
            .onSizeChanged { width = it.width }
            .draggable(
                rememberDraggableState { by ->
                    scope.launch { shift.snapTo((shift.value + by).coerceAtMost(0f)) }
                },
                Orientation.Horizontal,
                onDragStopped = { speed ->
                    val end = shift.value + speed * 0.12f
                    if (end < -width * 0.62f) leave()
                    else shift.animateTo(if (end < -room * 0.4f) -room else 0f, spring(0.86f, 380f), speed)
                },
            )
    ) {
        val open by remember { derivedStateOf { shift.value < -1f } }
        if (open) {
            Row(Modifier.matchParentSize(), horizontalArrangement = Arrangement.End) {
                Choice(R.string.angel_cover_clear, { -shift.value / room }, leave)
            }
        }
        Box(Modifier.graphicsLayer { translationX = shift.value }) { content() }
    }
}

/** The cover of the song in the middle of the screen, over its own colors. */
@Composable
private fun BigArt(
    picture: ImageBitmap,
    shown: () -> Float,
    away: () -> Float,
    placed: (androidx.compose.ui.geometry.Rect) -> Unit,
    close: () -> Unit,
) {
    val screen = LocalScreen.current
    val density = LocalDensity.current
    val height = with(density) { screen.height.toDp() }
    val side = with(density) { screen.width.toDp() } - CardMargin * 2
    // Between the date and the card, nearer to the card.
    val top = (height - BottomRoom - PlayerLow - 70.dp - side).coerceAtLeast(118.dp)
    val label = stringResource(R.string.angel_cover_art)
    Box(
        Modifier.padding(start = CardMargin, top = top)
            .size(side)
            .onGloballyPositioned { placed(it.boundsInRoot()) }
            .graphicsLayer {
                val t = shown()
                scaleX = 0.7f + 0.3f * t
                scaleY = scaleX
                // It gives way to the list as soon as this comes up.
                alpha = (t * 1.25f).coerceIn(0f, 1f) * (1f - away() / 110.dp.toPx()).coerceIn(0f, 1f)
                shadowElevation = 18.dp.toPx() * t
                shape = RoundedCornerShape(15.dp)
                clip = true
            }
            .tap(label, close)
    ) {
        Picture(picture, Modifier.fillMaxSize())
    }
}

/** How tall the card of the player is, alone and under the cover of the song. */
private val PlayerHigh = 165.dp
private val PlayerLow = 144.dp

/** Measured on the real one: the names go to the middle when the cover leaves for its own place. */
@Composable
private fun Player(player: AngelNowPlaying, big: () -> Float, onArt: () -> Unit) {
    val context = LocalContext.current
    var at by remember { mutableLongStateOf(player.position()) }
    /** Where the finger has taken it, from 0 to 1, or less than 0. */
    var pulled by remember { mutableFloatStateOf(-1f) }
    LaunchedEffect(player.playing, player.title) {
        at = player.position()
        while (player.playing) {
            delay(500)
            at = player.position()
        }
    }
    val length = player.length
    val now = if (pulled >= 0f) (pulled * length).toLong() else at
    val grown by animateFloatAsState(if (pulled >= 0f) 1f else 0f, spring(0.8f, 420f), label = "seek")
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .layout { measurable, limits ->
                val high = lerp(PlayerHigh.toPx(), PlayerLow.toPx(), big()).toInt()
                val card = measurable.measure(limits.copy(minHeight = high, maxHeight = high))
                layout(card.width, high) { card.place(0, 0) }
            }
            .sinking()
            .frosted(28.dp)
    ) {
        val wide = constraints.maxWidth
        fun Modifier.at(high: Dp, low: Dp) = offset { IntOffset(0, lerp(high.toPx(), low.toPx(), big()).toInt()) }
        val name = stringResource(R.string.angel_cover_art)
        Box(
            Modifier.offset(13.dp, 13.dp)
                .size(58.dp)
                .graphicsLayer {
                    val t = big()
                    scaleX = 1f - 0.5f * t
                    scaleY = scaleX
                    alpha = (1f - t * 1.7f).coerceIn(0f, 1f)
                }
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.18f))
                .tap(name, onArt),
            Alignment.Center,
        ) {
            val art = player.cover
            if (art != null) Picture(art, Modifier.fillMaxSize()) else Glyph(R.drawable.angel_glyph_note, 27.dp)
        }
        var words by remember { mutableStateOf(0) }
        Column(
            Modifier.offset {
                    val t = big()
                    IntOffset(
                        lerp(80.dp.toPx(), (wide - words) / 2f, t).toInt(),
                        lerp(22.dp.toPx(), 14.dp.toPx(), t).toInt(),
                    )
                }
                .widthIn(max = with(LocalDensity.current) { wide.toDp() } - 80.dp - 46.dp)
                .onSizeChanged { words = it.width }
                .pointerInput(player) { detectTapGestures { player.launch(context) } },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Both begin at the same edge until they are in the middle.
            var first by remember { mutableStateOf(0) }
            var second by remember { mutableStateOf(0) }
            fun Modifier.aligned(own: Int) = graphicsLayer {
                translationX = -(maxOf(first, second) - own) / 2f * (1f - big())
            }
            Label(
                player.title.orEmpty(), 17.sp, FontWeight.SemiBold,
                modifier = Modifier.onSizeChanged { first = it.width }.aligned(first),
            )
            Label(
                player.artist.orEmpty(), 16.sp, color = Soft,
                modifier = Modifier.onSizeChanged { second = it.width }.aligned(second),
            )
        }
        Beat(player.playing, Modifier.align(Alignment.TopEnd).at(24.dp, 20.dp).padding(end = 24.dp))

        // Where the song goes. The bar gets thicker while it is held.
        Row(
            Modifier.fillMaxWidth().at(76.dp, 53.dp).height(28.dp).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Label(moment(now), 12.sp, FontWeight.Medium, Soft, modifier = Modifier.width(35.dp))
            Canvas(
                Modifier.weight(1f).fillMaxHeight().pointerInput(player, length) {
                    if (length <= 0) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val from = player.position().toFloat() / length
                        var moved = 0f
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            moved += change.position.x - change.previousPosition.x
                            change.consume()
                            pulled = (from + moved / size.width).coerceIn(0f, 1f)
                            if (!change.pressed) break
                        }
                        if (moved != 0f) {
                            player.seek((pulled * length).toLong())
                            at = (pulled * length).toLong()
                        }
                        pulled = -1f
                    }
                }
            ) {
                val thick = (6 + 4 * grown).dp.toPx()
                val y = (size.height - thick) / 2
                val round = androidx.compose.ui.geometry.CornerRadius(thick / 2)
                drawRoundRect(Color.White.copy(alpha = 0.26f), Offset(0f, y), Size(size.width, thick), round)
                if (length > 0) {
                    val done = (now.toFloat() / length).coerceIn(0f, 1f)
                    drawRoundRect(Color.White.copy(alpha = 0.85f), Offset(0f, y), Size(size.width * done, thick), round)
                }
            }
            Label(
                "-" + moment((length - now).coerceAtLeast(0)), 12.sp, FontWeight.Medium, Soft,
                modifier = Modifier.width(38.dp).padding(start = 7.dp),
            )
        }

        Box(Modifier.fillMaxWidth().at(105.dp, 83.dp).height(52.dp)) {
            val previous = stringResource(R.string.angel_cover_previous)
            val toggle = stringResource(R.string.angel_cover_play)
            val next = stringResource(R.string.angel_cover_next)
            Box(Modifier.align(Alignment.Center).offset(x = -80.dp).size(56.dp, 52.dp).tap(previous) { player.previous() }, Alignment.Center) {
                Glyph(R.drawable.angel_glyph_previous, 38.dp)
            }
            Box(Modifier.align(Alignment.Center).size(56.dp, 52.dp).tap(toggle) { player.toggle() }, Alignment.Center) {
                Glyph(if (player.playing) R.drawable.angel_glyph_pause else R.drawable.angel_glyph_play, 44.dp)
            }
            Box(Modifier.align(Alignment.Center).offset(x = 80.dp).size(56.dp, 52.dp).tap(next) { player.next() }, Alignment.Center) {
                Glyph(R.drawable.angel_glyph_next, 38.dp)
            }
            val output = stringResource(R.string.angel_cover_output)
            Box(
                Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).size(48.dp).alpha(0.62f).tap(output) {
                    context.showOutputs()
                },
                Alignment.Center,
            ) {
                Glyph(R.drawable.angel_glyph_airplay_audio, 21.dp)
            }
        }
    }
}

private fun lerp(from: Float, to: Float, part: Float) = from + (to - from) * part

private fun moment(time: Long) = "%d:%02d".format(time / 60_000, time / 1000 % 60)

/** Five thin lines that move while it sounds. */
@Composable
private fun Beat(playing: Boolean, modifier: Modifier) {
    val cover = LocalCover.current
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing, cover.isShown) {
        while (playing && cover.isShown) {
            time += 0.05f
            delay(50)
        }
    }
    val loud by animateFloatAsState(if (playing) 1f else 0f, spring(1f, 160f), label = "beat")
    Canvas(modifier.size(19.dp, 14.dp)) {
        val pen = size.width / 13
        for (n in 0 until 6) {
            val sway = kotlin.math.sin(time * (5.1f + n * 1.3f) + n * 1.7f) * kotlin.math.sin(time * (2.3f + n * 0.7f) + n)
            val shape = 1f - kotlin.math.abs(n - 2.5f) * 0.16f
            val high = size.height * (0.14f + loud * shape * (0.34f + 0.5f * kotlin.math.abs(sway))).coerceIn(0.14f, 1f)
            val x = pen * (1 + 2.2f * n)
            drawLine(Soft, Offset(x, (size.height - high) / 2), Offset(x, (size.height + high) / 2), pen, StrokeCap.Round)
        }
    }
}

// The buttons

@Composable
private fun Buttons(cover: AngelCover, look: LockLook) {
    val context = LocalContext.current
    /** Not all of them tell when they change, but it is after they are pressed. */
    var pressed by remember { mutableStateOf(0) }
    Box(Modifier.fillMaxSize()) {
        val side = ButtonSide - ButtonSize / 2
        val low = ButtonBottom - ButtonSize / 2
        for ((place, id) in listOf(Alignment.BottomStart to look.left, Alignment.BottomEnd to look.right)) {
            val action = LockActions.of(id) ?: continue
            val on = remember(id, pressed, cover.visit, cover.torch) { LockActions.isOn(context, cover, id) }
            HoldButton(
                action.glyph,
                stringResource(action.title),
                on,
                Modifier.align(place).padding(horizontal = side).padding(bottom = low),
            ) {
                LockActions.run(context, cover, id)
                pressed++
            }
        }
    }
}

/** It swells under the finger and only acts when held, so that a pocket cannot press it. */
@Composable
private fun HoldButton(icon: Int, label: String, on: Boolean, modifier: Modifier, act: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    var down by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (down) 1.32f else 1f, spring(0.55f, 420f))
    val lit by animateFloatAsState(if (on) 1f else 0f, spring(1f, 700f))
    Box(
        modifier
            .size(ButtonSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .frosted(ButtonSize / 2, Color.White.copy(alpha = 0.12f + 0.84f * lit))
            .pointerInput(act) {
                awaitEachGesture {
                    awaitFirstDown()
                    down = true
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val released = withTimeoutOrNull(HOLD) { waitForUpOrCancellation() ?: Unit }
                    if (released == null) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        act()
                        down = false
                        waitForUpOrCancellation()
                    }
                    down = false
                }
            }
            .semantics {
                contentDescription = label
                role = Role.Button
                onClick {
                    act()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painterResource(icon),
            null,
            Modifier.size(if (icon == R.drawable.angel_glyph_torch) 39.dp else 32.dp),
            colorFilter = ColorFilter.tint(if (lit > 0.5f) Color.Black else Color.White),
        )
    }
}

private const val HOLD = 260L

/** iPhones have no reader under the glass; here a thin ring says where to put the finger. */
@Composable
private fun Sensor(cover: AngelCover) {
    val sensor = cover.sensor ?: return
    if (!cover.isLock || cover.isUnlocked) return
    Canvas(Modifier.fillMaxSize()) {
        drawCircle(
            Color.White.copy(alpha = 0.34f),
            sensor.radius * 0.82f,
            Offset(sensor.x, sensor.y),
            style = Stroke(1.5.dp.toPx()),
        )
    }
}

// Pieces

@Composable
private fun Label(
    text: String,
    size: TextUnit,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Color.White,
    lines: Int = 1,
    modifier: Modifier = Modifier,
    centred: Boolean = false,
) {
    val family = fontFamily(AngelTheme.style[AngelOptions.TextFont])
    BasicText(
        text,
        modifier,
        TextStyle(
            color = color,
            fontSize = size,
            fontWeight = weight,
            fontFamily = family,
            lineHeight = size * 1.3f,
            letterSpacing = (-0.01).sp,
            textAlign =
                if (centred) androidx.compose.ui.text.style.TextAlign.Center
                else androidx.compose.ui.text.style.TextAlign.Start,
        ),
        overflow = TextOverflow.Ellipsis,
        maxLines = lines,
    )
}

@Composable
private fun Picture(bitmap: ImageBitmap, modifier: Modifier) =
    Image(bitmap, null, modifier, contentScale = ContentScale.Crop)

@Composable
private fun Glyph(icon: Int, size: Dp) =
    Image(painterResource(icon), null, Modifier.size(size), colorFilter = ColorFilter.tint(Color.White))

private fun Modifier.tap(label: String, onClick: () -> Unit): Modifier =
    pointerInput(onClick) { detectTapGestures { onClick() } }
        .semantics {
            contentDescription = label
            role = Role.Button
            onClick {
                onClick()
                true
            }
        }
