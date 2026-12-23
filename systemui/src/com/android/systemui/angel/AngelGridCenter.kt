/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.app.StatusBarManager
import android.content.Context
import android.telephony.TelephonyManager
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import kotlinx.coroutines.launch
import org.theangelos.ui.R as AngelR
import org.theangelos.ui.components.AngelGlyph
import org.theangelos.ui.components.AngelGlyphs
import org.theangelos.ui.components.AngelGridButton
import org.theangelos.ui.components.AngelGridCard
import org.theangelos.ui.components.AngelIcon
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.components.AngelTileState
import org.theangelos.ui.components.angelCrystal
import org.theangelos.ui.components.angelSwell
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelSettings
import org.theangelos.ui.settings.LinkSize
import org.theangelos.ui.theme.AngelTheme

private val LinkSpecs = listOf("airplane", "wifi", "internet", "cell", "bt", "hotspot")
private val FocusSpecs = listOf("dnd", "modes_dnd")
private val CardShape = RoundedCornerShape(38.dp)
private val PillShape = RoundedCornerShape(50)
private const val COLUMNS = 4

/** Air at the sides, on top of the margin of the panel. The page glyphs live in it. */
private val GRID_INSET = 13.dp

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
    val focus = remember(tiles) { tiles.firstOrNull { it.spec.spec in FocusSpecs } }
    val loose = remember(tiles, links, focus) { tiles - links.toSet() - setOfNotNull(focus) }
    val gap = Arrangement.spacedBy(style[AngelOptions.ControlGap].dp)
    // Everything arrives at once: it slides down the last stretch and stops without bouncing.
    val arrival =
        animateFloatAsState(viewModel.expansionState.progress, spring(1f, 220f), label = "arrival")
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }
    var arranging by remember { mutableStateOf(false) }
    val pager = rememberPagerState { GridPage.entries.size }
    val visible = viewModel.isQsVisibleAndAnyShadeExpanded
    LaunchedEffect(visible) {
        if (!visible) {
            expanded = false
            arranging = false
            pager.scrollToPage(0)
        }
    }
    // On the lock screen the shade keeps its gestures, as there is no other way out.
    val free = visible && viewModel.statusBarState == StatusBarState.SHADE
    DisposableEffect(free) {
        val back = Runnable {
            when {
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
    val height = (LocalConfiguration.current.screenHeightDp * 0.8f).dp

    Box(
        modifier
            .fillMaxWidth()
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
                val gone = growth.value.coerceIn(0f, 1f)
                alpha = 1f - gone
                scaleX = 1f - 0.06f * gone
                scaleY = scaleX
            },
            gap,
        ) {
            Column(Modifier.graphicsLayer { alpha = arrival.value.coerceIn(0f, 1f) }) {
                TopButtons(viewModel, Modifier, arranging) { arranging = !arranging }
                Operator(Modifier.height(22.dp).offset(y = (-6).dp).padding(start = 8.dp))
            }
            VerticalPager(
                pager,
                Modifier.fillMaxWidth().height(height).arriving(arrival).softEdges(pager),
                pageSpacing = 40.dp,
                beyondViewportPageCount = 1,
                // A short flick is enough.
                flingBehavior =
                    PagerDefaults.flingBehavior(pager, snapPositionalThreshold = 0.2f),
                userScrollEnabled = free && !arranging,
            ) { index ->
                val scroll = rememberScrollState()
                Column(
                    // When everything fits it must not scroll, or it would keep the flicks.
                    Modifier.fillMaxSize().verticalScroll(scroll, enabled = scroll.maxValue > 0),
                    gap,
                ) {
                    when (GridPage.entries[index]) {
                        GridPage.FAVORITES ->
                            Favorites(viewModel, links, focus, loose, arranging, gap) {
                                expanded = true
                            }
                        GridPage.PLAYER -> BigPlayer(Modifier.fillMaxWidth().aspectRatio(0.86f))
                        GridPage.LINKS -> LargeLinks(links, gap)
                    }
                }
            }
        }
        if (arranging) {
            AddControl(Modifier.align(Alignment.BottomCenter)) {
                arranging = false
                viewModel.containerViewModel.editModeViewModel.startEditing()
            }
        }
        PageGlyphs(
            GridPage.entries[pager.currentPage],
            Modifier.align(Alignment.CenterEnd)
                .offset(x = GRID_INSET + 6.dp)
                .width(GRID_INSET)
                .graphicsLayer {
                    // They wait for the modules to be in place.
                    val late = ((arrival.value - 0.7f) / 0.3f).coerceIn(0f, 1f)
                    alpha = late * (1f - growth.value.coerceIn(0f, 1f))
                },
        ) {
            scope.launch { pager.animateScrollToPage(it.ordinal) }
        }
        if (expanded || growth.value > 0.01f) {
            LinkSheet(links, growth, Modifier.matchParentSize()) { expanded = false }
        }
    }
    TileListener(tiles, listening)
}

private fun Context.closePanels() {
    getSystemService(StatusBarManager::class.java)?.collapsePanels()
}

/** The name of the network, on the line of the status icons. */
@Composable
private fun Operator(modifier: Modifier) {
    val context = LocalContext.current
    val name =
        remember {
            context.getSystemService(TelephonyManager::class.java)?.networkOperatorName.orEmpty()
        }
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        AngelText(name, size = 13.sp, weight = FontWeight.SemiBold)
    }
}

/** Ends the arranging with the full list of tiles, the one of the platform. */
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

/** Everything on the first page. The connections decide what fits next to them. */
@Composable
private fun Favorites(
    viewModel: QSFragmentComposeViewModel,
    links: List<TileViewModel>,
    focus: TileViewModel?,
    loose: List<TileViewModel>,
    arranging: Boolean,
    gap: Arrangement.HorizontalOrVertical,
    onExpand: () -> Unit,
) {
    val style = AngelTheme.style
    val resolver = LocalContext.current.contentResolver
    val edit = viewModel.containerViewModel.editModeViewModel
    val onRemove: ((TileViewModel) -> Unit)? =
        if (arranging) { tile -> edit.removeTile(tile.spec) } else null
    // Sizes melt into each other: one blurs away while the other comes into focus.
    AnimatedContent(
        style[AngelOptions.Links],
        transitionSpec = {
            fadeIn(spring(1f, 300f)) togetherWith
                fadeOut(spring(1f, 500f)) using
                SizeTransform(clip = false) { _, _ -> spring(0.86f, 300f) }
        },
        label = "links",
    ) { size ->
        val haze by
            transition.animateFloat({ spring(1f, 300f) }, label = "haze") {
                if (it == EnterExitState.Visible) 0f else 1f
            }
        Resizable(
            size,
            arranging,
            Modifier.graphicsLayer {
                val blur = haze * 18.dp.toPx()
                renderEffect = if (blur > 0.5f) BlurEffect(blur, blur, TileMode.Decal) else null
            },
            onResize = { AngelSettings.write(resolver, style.with(AngelOptions.Links, it)) },
        ) {
            when (size) {
                LinkSize.SMALL ->
                    Row(Modifier.fillMaxWidth(), gap) {
                        val slot = Modifier.weight(1f).aspectRatio(1f)
                        LinkCard(links, slot, onExpand)
                        PlayerCard(slot)
                    }
                LinkSize.PILLS -> Column(verticalArrangement = gap) { LinkPills(links, gap) }
                LinkSize.LARGE -> Column(verticalArrangement = gap) { LargeLinks(links, gap) }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), gap) {
        Beside(focus, loose.take(2), onRemove, Modifier.weight(1f).aspectRatio(1f), gap)
        Row(Modifier.weight(1f).aspectRatio(1f), gap) {
            val slot = Modifier.weight(1f).fillMaxHeight()
            if (viewModel.isBrightnessSliderVisible) {
                AngelBrightness(
                    viewModel.containerViewModel.brightnessSliderViewModel,
                    vertical = true,
                    slot,
                )
            }
            if (style[AngelOptions.ControlVolume]) AngelVolume(vertical = true, slot)
        }
    }
    for (row in loose.drop(2).chunked(COLUMNS)) {
        Row(Modifier.fillMaxWidth(), gap) {
            for (tile in row) {
                key(tile.spec) { GridTile(tile, Modifier.weight(1f).aspectRatio(1f), onRemove) }
            }
            repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    if (style[AngelOptions.Links] != LinkSize.SMALL) {
        Row(Modifier.fillMaxWidth(), gap) {
            PlayerCard(Modifier.weight(1f).aspectRatio(1f))
            Spacer(Modifier.weight(1f))
        }
    }
}

/**
 * While arranging, puts an arc on the lower right corner of the connections. Pulling from it stretches
 * them, and past half the way they take the next size.
 */
@Composable
private fun Resizable(
    size: LinkSize,
    arranging: Boolean,
    modifier: Modifier,
    onResize: (LinkSize) -> Unit,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    val ink = AngelTheme.colors.textPrimary
    val scope = rememberCoroutineScope()
    val pull = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val resize by rememberUpdatedState(onResize)
    val name = stringResource(AngelR.string.angel_resize_links)
    Box(modifier) {
        Box(
            Modifier.graphicsLayer {
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = 1f + (pull.value.x / this.size.width).coerceIn(-0.12f, 0.12f)
                scaleY = 1f + (pull.value.y / this.size.height).coerceIn(-0.12f, 0.12f)
            }
        ) {
            content()
        }
        if (arranging) {
            // The small module only fills the left half.
            val width = if (size == LinkSize.SMALL) 0.5f else 1f
            Box(Modifier.matchParentSize()) {
                Box(Modifier.fillMaxWidth(width).fillMaxHeight()) {
                    Box(
                        Modifier.align(Alignment.BottomEnd)
                            .size(48.dp)
                            .semantics { contentDescription = name }
                            .pointerInput(size) {
                                detectDragGestures(
                                    onDragEnd = {
                                        val moved = pull.value.x + pull.value.y
                                        val step = 70.dp.toPx()
                                        val next =
                                            size.ordinal +
                                                when {
                                                    moved > step -> 1
                                                    moved < -step -> -1
                                                    else -> 0
                                                }
                                        val target =
                                            LinkSize.entries[
                                                next.coerceIn(0, LinkSize.entries.lastIndex)]
                                        if (target != size) {
                                            view.performHapticFeedback(
                                                HapticFeedbackConstants.CONFIRM
                                            )
                                            resize(target)
                                        }
                                        scope.launch {
                                            pull.animateTo(Offset.Zero, spring(0.8f, 300f))
                                        }
                                    },
                                    onDragCancel = { scope.launch { pull.snapTo(Offset.Zero) } },
                                ) { change, amount ->
                                    change.consume()
                                    scope.launch { pull.snapTo(pull.value + amount) }
                                }
                            }
                            .drawBehind {
                                val line = 4.dp.toPx()
                                val r = 30.dp.toPx()
                                drawArc(
                                    ink.copy(alpha = 0.8f),
                                    startAngle = 25f,
                                    sweepAngle = 40f,
                                    useCenter = false,
                                    topLeft =
                                        Offset(
                                            this.size.width - 2 * r - line,
                                            this.size.height - 2 * r - line,
                                        ),
                                    size = Size(2 * r, 2 * r),
                                    style = Stroke(line, cap = StrokeCap.Round),
                                )
                            }
                    )
                }
            }
        }
    }
}

/** Two round controls over a wide one. */
@Composable
private fun Beside(
    focus: TileViewModel?,
    pair: List<TileViewModel>,
    onRemove: ((TileViewModel) -> Unit)?,
    modifier: Modifier,
    gap: Arrangement.HorizontalOrVertical,
) {
    Column(modifier, gap) {
        val wide = Modifier.fillMaxWidth().weight(1f)
        Row(wide, gap) {
            for (tile in pair) {
                key(tile.spec) { GridTile(tile, Modifier.weight(1f).fillMaxHeight(), onRemove) }
            }
            repeat(2 - pair.size) { Spacer(Modifier.weight(1f)) }
        }
        if (focus != null) WideTile(focus, wide) else Spacer(wide)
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
private const val PILL_RATIO = 2.18f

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
        AngelText(state.label, size = 14.sp, weight = FontWeight.SemiBold, maxLines = 1)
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
    Column(modifier) {
        for (entry in GridPage.entries) {
            val title = stringResource(entry.title)
            Box(
                Modifier.fillMaxWidth()
                    .height(44.dp)
                    .semantics { contentDescription = title }
                    .selectable(entry == page, null, null, role = Role.Tab) { onPick(entry) },
                contentAlignment = Alignment.Center,
            ) {
                AngelGlyph(
                    entry.glyph,
                    AngelTheme.colors.textPrimary.copy(alpha = if (entry == page) 1f else 0.45f),
                    Modifier.size(13.dp),
                )
            }
        }
    }
}

/** Pages fade away at the top and at the bottom, but only while they move. */
private fun Modifier.softEdges(pager: PagerState): Modifier =
    graphicsLayer {
            compositingStrategy =
                if (pager.isScrollInProgress) CompositingStrategy.Offscreen
                else CompositingStrategy.Auto
        }
        .drawWithContent {
            drawContent()
            if (pager.isScrollInProgress) {
                val edge = (28.dp.toPx() / size.height).coerceAtMost(0.5f)
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        edge to Color.Black,
                        1f - edge to Color.Black,
                        1f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
        }

/** The last stretch of the way down. Things are visible well before they stop. */
private fun Modifier.arriving(arrival: State<Float>): Modifier = graphicsLayer {
    alpha = (arrival.value * 1.8f).coerceIn(0f, 1f)
    translationY = -(1f - arrival.value) * 52.dp.toPx()
}

@Composable
private fun TopButtons(
    viewModel: QSFragmentComposeViewModel,
    modifier: Modifier,
    arranging: Boolean,
    onArrange: () -> Unit,
) {
    Row(modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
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
                power.onClick,
            )
        }
    }
}

@Composable
private fun BareButton(glyph: Int, description: String, onClick: (Expandable) -> Unit) {
    val expandable = remember { Expandable() }
    val source = remember { MutableInteractionSource() }
    AngelExpandable(expandable, CircleShape, AngelTheme.colors.glass) {
        Box(
            // The disc is small, but the finger gets the whole of it.
            Modifier.size(44.dp)
                .semantics { contentDescription = description }
                .clickable(source, null, role = Role.Button) { onClick(expandable) }
                .angelSwell(source)
                .padding(6.dp)
                .angelCrystal(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            AngelGlyph(glyph, AngelTheme.colors.textPrimary, Modifier.size(20.dp))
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
private fun GridTile(
    tile: TileViewModel,
    modifier: Modifier,
    onRemove: ((TileViewModel) -> Unit)? = null,
) {
    GridContent(tile) { state, icon ->
        Box(modifier) {
            AngelGridButton(state, Modifier.fillMaxSize(), icon = icon)
            if (onRemove != null) {
                val name = stringResource(AngelR.string.angel_remove) + " " + state.label
                // The whole button is covered, so that nothing is switched while arranging.
                Box(
                    Modifier.matchParentSize()
                        .semantics { contentDescription = name }
                        .clickable(null, null, role = Role.Button) { onRemove(tile) }
                ) {
                    Box(
                        Modifier.size(22.dp).angelCrystal(CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(10.dp, 2.dp)
                                .background(AngelTheme.colors.textPrimary, CircleShape)
                        )
                    }
                }
            }
        }
    }
}

/** Two cells wide, with its name. */
@Composable
private fun WideTile(tile: TileViewModel, modifier: Modifier) {
    GridContent(tile) { state, icon ->
        AngelGridCard(PillShape, modifier) {
            Row(
                Modifier.fillMaxSize().padding(10.dp),
                Arrangement.spacedBy(10.dp),
                Alignment.CenterVertically,
            ) {
                AngelGridButton(
                    state,
                    Modifier.fillMaxHeight().aspectRatio(1f),
                    inside = true,
                    icon = icon,
                )
                Names(state, Modifier.weight(1f))
            }
        }
    }
}

/** Four connections in one piece of glass. Holding it, or its last cell, shows them all. */
@Composable
private fun LinkCard(links: List<TileViewModel>, modifier: Modifier, onExpand: () -> Unit) {
    val open = stringResource(R.string.accessibility_quick_settings_expand)
    AngelGridCard(CardShape, modifier) {
        val gap = Arrangement.spacedBy(10.dp)
        val big = links.take(3)
        val small = links.drop(3)
        Column(Modifier.fillMaxSize().padding(14.dp), gap) {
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
    Box(modifier.clickable(null, null) { onClose() }.padding(top = 58.dp)) {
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
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Cover(player, Modifier.size(46.dp), 11)
            Spacer(Modifier.weight(1f))
            Titles(player, 14)
            PlayerButtons(player, 1f)
        }
    }
}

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
            AngelGlyph(
                AngelR.drawable.angel_glyph_note,
                ink.copy(alpha = 0.35f),
                Modifier.fillMaxSize(0.45f),
            )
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
