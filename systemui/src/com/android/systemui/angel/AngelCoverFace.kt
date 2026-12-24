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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
private val ButtonSize = 50.dp
private val ButtonSide = 71.dp
private val ButtonBottom = 83.dp
private val BottomRoom = 124.dp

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
    val hasPlayer = AngelTheme.style[AngelOptions.LockMedia] && player.title != null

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

    LazyColumn(
        Modifier.fillMaxSize().pointerInput(Unit) {
            // Only where there is nothing else, as the cards take their own.
            detectTapGestures(
                onLongPress = {
                    view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                    cover.editLock()
                },
                onTap = { cover.turnPicture(LockTurn.TAP) },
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
                for ((owner, group) in fresh) {
                    key(owner) { Stack("new:$owner", group, open) }
                }
                if (hasPlayer) Player(player)
                if (front.isNotEmpty()) Heading(onClear = { cover.clear(older.values.flatten()) })
                for ((owner, group) in front) {
                    key(owner) { Stack("old:$owner", group, open) }
                }
            }
        }
        if (cover.isLock && groups.isNotEmpty()) {
            item("heading") { Heading(onClear = { cover.clear(older.values.flatten()) }) }
        }
        items(groups.drop(front.size), key = { "old:" + it.key }) { (owner, group) ->
            // On the lock they wait out of sight, and nobody should see them go there.
            val moves = if (cover.isLock) null else spring<IntOffset>(0.86f, 380f)
            Box(Modifier.animateItem(placementSpec = moves)) { Stack("old:$owner", group, open) }
        }
        if (groups.isEmpty()) {
            item("none") {
                Label(
                    stringResource(R.string.angel_cover_none),
                    17.sp,
                    color = Soft,
                    modifier = Modifier.fillMaxWidth().sinking().padding(top = 40.dp),
                    centred = true,
                )
            }
        }
        // Enough room to bring the clock down to its small size even with an empty list.
        item("room") { Spacer(Modifier.height(screenRest(screen))) }
    }

    Clock(look, tall, compact, listTop, listY = { listY })
    if (look.widgets.isNotEmpty()) {
        Box(Modifier.fillMaxSize()) {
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

@Composable
private fun rememberMinute(): Long {
    val cover = LocalCover.current
    val now by
        produceState(System.currentTimeMillis(), cover.isShown) {
            while (cover.isShown) {
                value = System.currentTimeMillis()
                delay(DateUtils.MINUTE_IN_MILLIS - value % DateUtils.MINUTE_IN_MILLIS + 20)
            }
        }
    return now
}

// The date and the clock

@Composable
private fun Clock(look: LockLook, tall: Dp, compact: Dp, listTop: Dp, listY: () -> Float) {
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
        clock.draw(this, look, words, height, pushed, cover.slide, cover.scene(screen))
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

/** The cards sink and fade as they reach the buttons, like a pile being formed. */
@Composable
private fun Modifier.sinking(): Modifier {
    val screen = LocalScreen.current
    var bottom by remember { mutableStateOf(0f) }
    return onGloballyPositioned { bottom = it.positionInRoot().y + it.size.height }
        .graphicsLayer {
            val limit = screen.height - BottomRoom.toPx() + 4.dp.toPx()
            val sunk = ((bottom - limit) / (size.height * 0.9f)).coerceIn(0f, 1f)
            if (sunk > 0f) {
                transformOrigin = TransformOrigin(0.5f, 0f)
                scaleX = 1f - sunk * 0.12f
                scaleY = scaleX
                alpha = (1f - sunk * 1.6f).coerceIn(0f, 1f)
                translationY = -sunk * size.height * 0.35f
            }
        }
}

@Composable
private fun Stack(id: String, group: List<CoverNotice>, open: MutableMap<String, Boolean>) {
    val cover = LocalCover.current
    val expanded = open[id] == true && group.size > 1
    Column(
        Modifier.fillMaxWidth(),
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
            .sinking()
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

@Composable
private fun Player(player: AngelNowPlaying) {
    Row(
        Modifier.fillMaxWidth().sinking().frosted(28.dp).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(56.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            val art = player.cover
            if (art != null) Picture(art, Modifier.fillMaxSize())
            else Glyph(R.drawable.angel_glyph_note, 26.dp)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Label(player.title.orEmpty(), 16.sp, FontWeight.SemiBold)
            Label(player.artist.orEmpty(), 15.sp, color = Soft)
        }
        val previous = stringResource(R.string.angel_cover_previous)
        val toggle = stringResource(R.string.angel_cover_play)
        val next = stringResource(R.string.angel_cover_next)
        Box(Modifier.size(38.dp).tap(previous) { player.previous() }, Alignment.Center) {
            Glyph(R.drawable.angel_glyph_previous, 24.dp)
        }
        Box(Modifier.size(44.dp).tap(toggle) { player.toggle() }, Alignment.Center) {
            Glyph(
                if (player.playing) R.drawable.angel_glyph_pause else R.drawable.angel_glyph_play,
                32.dp,
            )
        }
        Box(Modifier.size(38.dp).tap(next) { player.next() }, Alignment.Center) {
            Glyph(R.drawable.angel_glyph_next, 24.dp)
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
            Modifier.size(24.dp),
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
