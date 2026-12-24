/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.app.StatusBarManager
import android.content.Context
import android.content.Intent
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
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
private val CardShape = RoundedCornerShape(38.dp)
private val PillShape = RoundedCornerShape(50)
private val Sliders = listOf(AngelControls.BRIGHTNESS, AngelControls.VOLUME)

/** Air at the sides, on top of the margin of the panel. The page glyphs live in it. */
private val GRID_INSET = 23.dp

/** From the first line of the panel to the grid: the two buttons and the line of the network. */
private val HEAD = 97.dp

/** How much of the shade the glass takes away. */
private const val CLEAR = 0.45f

/** What a page moves when it changes, against what the finger does. */
private const val PAGE_DRIFT = 0.07f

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
    val links =
        remember(tiles) {
            LinkSpecs.mapNotNull { spec -> tiles.firstOrNull { it.spec.spec == spec } }
        }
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
                        shown.animateTo(target, tween(if (comes) 120 else 170, 0, LinearEasing))
                    }
                    launch { rise.animateTo(target, spring(1f, 240f)) }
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
    val give = { rubber(pull.value * screen) }
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }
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
    val lift = animateFloatAsState(if (arranging) 1f else 0f, spring(0.9f, 300f), label = "lift")
    // The grid writes its own line.
    DisposableEffect(view, visible) {
        if (visible) {
            view.rootView.findViewById<View>(R.id.split_shade_status_bar)?.transitionAlpha = 0f
        }
        onDispose {
            view.rootView.findViewById<View>(R.id.split_shade_status_bar)?.transitionAlpha = 1f
        }
    }
    val pager = rememberPagerState { GridPage.entries.size }
    LaunchedEffect(visible) {
        if (!visible) {
            AngelPanel.reset()
            expanded = false
            big = null
            arranging = false
            pager.scrollToPage(0)
        }
    }
    // On the lock screen the shade keeps its gestures, as there is no other way out.
    val free = visible && viewModel.statusBarState == StatusBarState.SHADE
    DisposableEffect(free) {
        val back = Runnable {
            when {
                big != null -> big = null
                expanded -> expanded = false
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
    val growth = animateFloatAsState(if (expanded) 1f else 0f, spring(0.86f, 300f), label = "growth")
    val gone = { maxOf(growth.value, swollen.value).coerceIn(0f, 1f) }
    val height = (screen * 0.8f).dp
    DisposableEffect(free) {
        onDispose { AngelPanel.hideBar(false) }
    }
    LaunchedEffect(free) {
        if (free) snapshotFlow { shown.targetValue > 0f }.collect { AngelPanel.hideBar(it) }
    }
    val holes = remember { AngelHoles() }

    // On the lock screen there is a picture behind, which is not for taking away.
    CompositionLocalProvider(LocalAngelHoles provides holes.takeIf { free }) {
    Box(
        modifier
            .fillMaxWidth()
            .punchHoles(holes, CLEAR) {
                pull.value
                rise.value
                lift.value
                pager.currentPageOffsetFraction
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
            Box(Modifier.fillMaxWidth().height(HEAD)) {
                TopButtons(
                    viewModel,
                    Modifier.offset(y = (-18).dp).graphicsLayer {
                        alpha = shown.value * (1f - lift.value.coerceIn(0f, 1f))
                    },
                    arranging,
                ) {
                    arranging = !arranging
                }
                AngelStatusLine(
                    Modifier.offset(y = 57.dp).height(20.dp).padding(horizontal = 6.dp).graphicsLayer {
                        alpha = shown.value * (1f - lift.value.coerceIn(0f, 1f))
                        translationY = (give() * 0.5f - (1f - rise.value) * 25f).dp.toPx()
                    }
                )
            }
            VerticalPager(
                pager,
                Modifier.fillMaxWidth().height(height).graphicsLayer {
                    alpha = shown.value
                    translationY =
                        (give() - (1f - rise.value) * 50f - lift.value * 46f).dp.toPx()
                    // The last row can go under the end of the page.
                    clip = false
                },
                beyondViewportPageCount = 1,
                // A short flick is enough.
                flingBehavior =
                    PagerDefaults.flingBehavior(pager, snapPositionalThreshold = 0.2f),
                userScrollEnabled = free && !arranging,
            ) { index ->
                val scroll = rememberScrollState()
                // One page melts into the other almost where it is.
                val far = { pager.currentPage - index + pager.currentPageOffsetFraction }
                val there = { (1f - abs(far())).coerceIn(0f, 1f) }
                CompositionLocalProvider(
                    LocalAngelHoleAlpha provides
                        {
                            shown.value * there() * (1f - gone())
                        }
                ) {
                Column(
                    // When everything fits it must not scroll, or it would keep the flicks.
                    Modifier.fillMaxSize().graphicsLayer {
                        val at = far()
                        alpha = there()
                        // Whole again when it is away, or it would take the touches of the other.
                        translationY = if (abs(at) < 1f) at * size.height * (1f - PAGE_DRIFT) else 0f
                    }.verticalScroll(scroll, enabled = scroll.maxValue > 0),
                    gap,
                ) {
                    when (GridPage.entries[index]) {
                        GridPage.FAVORITES ->
                            ControlGrid(
                                pieces,
                                arranging,
                                style[AngelOptions.ControlGap].dp,
                                stretch = { give() * 0.03f },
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
                            ) { module, place ->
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
                                    expanded = true
                                }
                            }
                        GridPage.PLAYER -> BigPlayer(Modifier.fillMaxWidth().aspectRatio(0.86f))
                        GridPage.LINKS -> LargeLinks(links, gap)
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
            GridPage.entries[pager.currentPage],
            Modifier.align(Alignment.CenterEnd)
                // In the middle of the screen and of what is left at the side.
                .offset(x = sideOf(style), y = (screen / 2f - 20f).dp - (HEAD + height) / 2)
                .width(sideOf(style))
                .graphicsLayer {
                    alpha = shown.value * (1f - gone())
                },
        ) {
            scope.launch { pager.animateScrollToPage(it.ordinal) }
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
        if (expanded || growth.value > 0.01f) {
            CompositionLocalProvider(
                LocalAngelHoleAlpha provides
                    {
                        shown.value * (growth.value * 1.8f).coerceIn(0f, 1f)
                    }
            ) {
                LinkSheet(links, growth, Modifier.matchParentSize()) { expanded = false }
            }
        }
    }
    }
    TileListener(tiles, listening)
}

/** Air between the grid and the edge of the screen. */
private fun sideOf(style: AngelStyle) = GRID_INSET + style[AngelOptions.ControlMargin].dp

/** How far something goes when it is pulled [by] this much, both in dp. */
private fun rubber(by: Float): Float = (1f - 1f / (by * 0.55f / 95f + 1f)) * 95f

private fun Context.closePanels() {
    getSystemService(StatusBarManager::class.java)?.collapsePanels()
}

/** Opens the gallery, [AngelControlGallery]. */
@Composable
private fun AddControl(modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .height(48.dp)
            .clickable(null, null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        AngelGlyph(
            AngelR.drawable.angel_glyph_add,
            AngelTheme.colors.textPrimary,
            Modifier.size(18.dp),
        )
        AngelText(
            stringResource(AngelR.string.angel_add_control),
            size = 15.sp,
            weight = FontWeight.SemiBold,
        )
    }
}

/** What [module] shows, in the form that its size asks for. */
@Composable
private fun Piece(
    module: Module,
    viewModel: QSFragmentComposeViewModel,
    tiles: List<TileViewModel>,
    links: List<TileViewModel>,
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
                else -> PlayerCard(modifier)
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
            val tile = tiles.firstOrNull { it.spec.spec == module.id } ?: return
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
private fun LinkPills(links: List<TileViewModel>, gap: Arrangement.HorizontalOrVertical) {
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
private fun LargeLinks(links: List<TileViewModel>, gap: Arrangement.HorizontalOrVertical) {
    val long = Modifier.fillMaxWidth().aspectRatio(PILL_RATIO * 2)
    val plane = links.firstOrNull { it.spec.spec == "airplane" }
    val others = links - setOfNotNull(plane)
    plane?.let { WideTile(it, long) }
    for (pair in others.take(4).chunked(2)) {
        Row(Modifier.fillMaxWidth(), gap) {
            for (tile in pair) {
                key(tile.spec) { CardTile(tile, Modifier.weight(1f).aspectRatio(1f)) }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    for (tile in others.drop(4)) key(tile.spec) { WideTile(tile, long) }
}

/** Two cells over one, counting the space between them. */
private const val PILL_RATIO = 2.22f

@Composable
private fun CardTile(tile: TileViewModel, modifier: Modifier) {
    GridContent(tile) { state, icon ->
        AngelGridCard(CardShape, modifier) {
            Column(Modifier.fillMaxSize().padding(16.dp), Arrangement.SpaceBetween) {
                AngelGridButton(state, Modifier.size(48.dp), inside = true, icon = icon)
                Names(state, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Names(state: AngelTileState, modifier: Modifier) {
    Column(modifier) {
        // The long ones go in two lines before losing a letter.
        val long = state.label.length > 9
        AngelText(state.label, size = if (long) 13.sp else 14.sp, weight = FontWeight.SemiBold, maxLines = 2)
        AngelText(
            state.detail.ifEmpty { state.stateDescription },
            color = AngelTheme.colors.textPrimary.copy(alpha = 0.65f),
            size = 12.sp,
            maxLines = 1,
        )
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
                .padding(7.5.dp)
                .background(AngelTheme.colors.textPrimary.copy(alpha = 0.14f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            AngelGlyph(glyph, AngelTheme.colors.textPrimary, Modifier.size(19.dp))
        }
    }
}

/** The same [tile] with the glyph of the grid, for those that have one. */
@Composable
private fun GridContent(tile: TileViewModel, content: @Composable (AngelTileState, AngelIcon) -> Unit) {
    val spec = tile.spec.spec
    TileContent(tile, wide = false) { state, own ->
        val glyph = AngelGlyphs.ofTile(spec)
        // Here it is a lock, so it lights up when the screen does not turn.
        val shown = if (spec == "rotation") state.with(active = !state.active) else state
        content(shown) { tint, place ->
            if (glyph != null) AngelGlyph(glyph, tint, place) else own(tint, place)
        }
    }
}

@Composable
private fun GridTile(tile: TileViewModel, modifier: Modifier) {
    GridContent(tile) { state, icon -> AngelGridButton(state, modifier, icon = icon) }
}

/** Two cells wide, with its name. */
@Composable
private fun WideTile(tile: TileViewModel, modifier: Modifier) {
    GridContent(tile) { state, icon ->
        AngelGridCard(PillShape, modifier) {
            Row(
                Modifier.fillMaxSize().padding(13.5.dp),
                Arrangement.spacedBy(8.dp),
                Alignment.CenterVertically,
            ) {
                AngelGridButton(
                    state,
                    Modifier.fillMaxHeight().aspectRatio(1f),
                    inside = true,
                    icon = icon,
                )
                if (tile.spec.spec in FocusSpecs) FocusName(state, Modifier.weight(1f))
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
        Canvas(Modifier.size(7.dp, 12.dp)) {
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
}

/** Four connections in one piece of glass. Holding it, or its last cell, shows them all. */
@Composable
private fun LinkCard(links: List<TileViewModel>, modifier: Modifier, onExpand: () -> Unit) {
    val open = stringResource(R.string.accessibility_quick_settings_expand)
    AngelGridCard(CardShape, modifier) {
        val gap = Arrangement.spacedBy(14.dp)
        // Flying, sharing and Wi-Fi are the big ones, and then the network of the phone.
        val order = listOf("airplane", "hotspot", "wifi", "internet", "cell", "bt")
        val sorted = links.sortedBy { order.indexOf(it.spec.spec) }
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
private fun LinkDisc(tile: TileViewModel, modifier: Modifier, onExpand: () -> Unit) {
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
private fun SmallDisc(tile: TileViewModel, modifier: Modifier) {
    GridContent(tile) { state, icon ->
        Box(
            modifier.graphicsLayer {
                shape = CircleShape
                clip = true
            },
            contentAlignment = Alignment.Center,
        ) {
            val color =
                if (state.active) state.pigment else AngelTheme.colors.textPrimary.copy(alpha = 0.16f)
            Canvas(Modifier.fillMaxSize()) { drawRect(color) }
            icon(
                if (state.active) Color.White else AngelTheme.colors.textPrimary,
                Modifier.fillMaxSize(0.6f),
            )
        }
    }
}

/** Every connection with its name. It grows out of the corner where the small module was. */
@Composable
private fun LinkSheet(
    links: List<TileViewModel>,
    growth: State<Float>,
    modifier: Modifier,
    onClose: () -> Unit,
) {
    Box(modifier.clickable(null, null) { onClose() }.padding(top = HEAD)) {
        AngelGridCard(
            CardShape,
            Modifier.fillMaxWidth()
                .graphicsLayer {
                    val at = growth.value
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = 0.47f + 0.53f * at
                    scaleY = scaleX
                    alpha = (at * 1.8f).coerceIn(0f, 1f)
                }
                // Touches between the discs do not close it.
                .clickable(null, null) {},
        ) {
            val gap = Arrangement.spacedBy(12.dp)
            Column(Modifier.padding(14.dp), gap) { LinkPills(links, gap) }
        }
    }
}

/** What is playing: the cover, then its name, then the buttons. */
@Composable
private fun PlayerCard(modifier: Modifier) {
    val player = rememberNowPlaying()
    AngelGridCard(CardShape, modifier) {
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
            .background(AngelTheme.colors.textPrimary.copy(alpha = 0.10f), CircleShape)
            .semantics { contentDescription = name }
            .clickable(source, null, role = Role.Button) {
                context.sendBroadcast(Intent(OUTPUTS).setPackage(context.packageName))
            },
        contentAlignment = Alignment.Center,
    ) {
        AngelGlyph(
            AngelR.drawable.angel_glyph_airplay,
            AngelTheme.colors.textPrimary,
            Modifier.size(20.dp),
        )
    }
}

private const val OUTPUTS =
    "com.android.systemui.action.LAUNCH_SYSTEM_MEDIA_OUTPUT_DIALOG"

/** The same with a whole page for itself. */
@Composable
private fun BigPlayer(modifier: Modifier) {
    val player = rememberNowPlaying()
    AngelGridCard(CardShape, modifier) {
        Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(16.dp)) {
            Cover(
                player,
                Modifier.weight(1f).aspectRatio(1f).align(Alignment.CenterHorizontally),
                22,
            )
            Titles(player, 19)
            PlayerButtons(player, 1.3f)
        }
    }
}

@Composable
private fun Cover(player: AngelNowPlaying, modifier: Modifier, corner: Int) {
    val ink = AngelTheme.colors.textPrimary
    val shape = RoundedCornerShape(corner.dp)
    val cover = player.cover
    if (cover != null) {
        Image(cover, null, modifier.clip(shape), contentScale = ContentScale.Crop)
    } else {
        Box(
            modifier.background(ink.copy(alpha = 0.10f), shape),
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
    val on = player.title != null
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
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
            AngelTheme.colors.textPrimary.copy(alpha = if (enabled) 1f else 0.4f),
            Modifier.size(size),
        )
    }
}
