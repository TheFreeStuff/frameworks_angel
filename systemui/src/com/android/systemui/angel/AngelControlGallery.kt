/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.systemui.common.ui.compose.load
import com.android.systemui.qs.panels.ui.compose.infinitegrid.SmallTileContent
import com.android.systemui.qs.panels.ui.viewmodel.EditModeViewModel
import com.android.systemui.qs.panels.ui.viewmodel.EditTileViewModel
import com.android.systemui.qs.pipeline.shared.TileSpec
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.theangelos.ui.R
import org.theangelos.ui.components.AngelGlyph
import org.theangelos.ui.components.AngelGlyphs
import org.theangelos.ui.components.AngelIcon
import org.theangelos.ui.components.AngelText

/** Something the gallery can give. */
private class Offer(val id: String, val name: String, val icon: AngelIcon, val spec: TileSpec?)

/**
 * "Add a Control": a dark sheet over the control centre with everything that is not in it. First
 * some of it with the size that it would have there, then what the system has and then by app.
 */
@Composable
internal fun AngelControlGallery(
    viewModel: EditModeViewModel,
    tiles: List<EditTileViewModel>,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var words by remember { mutableStateOf("") }
    val down = remember { Animatable(1f) }
    val ready by rememberUpdatedState(tiles.isNotEmpty())
    LaunchedEffect(Unit) {
        // It does not go up empty.
        withTimeoutOrNull(300) { snapshotFlow { ready }.first { it } }
        down.animateTo(0f, spring(1f, 340f))
    }
    DisposableEffect(Unit) { onDispose { AngelPanel.cover?.type(false) } }
    fun leave() {
        scope.launch {
            down.animateTo(1f, spring(1f, 340f))
            viewModel.stopEditing()
        }
    }
    fun drop(speed: Float) {
        if (down.value > 0.14f || speed > 1200f) leave()
        else scope.launch { down.animateTo(0f, spring(1f, 340f)) }
    }
    fun pull(amount: Float) {
        val now = (down.value + amount / view.rootView.height).coerceAtLeast(0f)
        scope.launch(start = CoroutineStart.UNDISPATCHED) { down.snapTo(now) }
    }
    // From its first row, the list takes the whole sheet with it.
    val carry = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (down.value <= 0f || available.y >= 0f || source != NestedScrollSource.UserInput) {
                    return Offset.Zero
                }
                pull(available.y)
                return Offset(0f, available.y)
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (available.y <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                pull(available.y)
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (down.value <= 0f) return Velocity.Zero
                drop(available.y)
                return available
            }
        }
    }
    fun take(offer: Offer, span: Span? = null) {
        AngelControls.add(context, offer.id, span)
        val current = tiles.any { it.isCurrent && it.tileSpec.spec == offer.id }
        if (offer.spec != null && !current) viewModel.addTile(offer.spec)
        leave()
    }

    val placed = AngelControls.modules.filterNot { it.isGone }.map { it.id }
    val own =
        listOf(
                Triple(AngelControls.LINKS, R.string.angel_page_links, R.drawable.angel_glyph_cell),
                Triple(AngelControls.PLAYER, R.string.angel_page_player, R.drawable.angel_glyph_note),
                Triple(
                    AngelControls.BRIGHTNESS,
                    R.string.angel_control_brightness,
                    R.drawable.angel_glyph_sun,
                ),
                Triple(
                    AngelControls.VOLUME,
                    R.string.angel_control_volume,
                    R.drawable.angel_glyph_volume,
                ),
            )
            .filter { it.first !in placed }
            .map { (id, name, glyph) ->
                Offer(id, stringResource(name), { tint, place -> AngelGlyph(glyph, tint, place) }, null)
            }
    val offers =
        remember(tiles, placed) {
            tiles
                .filter { it.tileSpec.spec !in placed }
                .map { tile ->
                    val glyph = AngelGlyphs.ofTile(tile.tileSpec.spec)
                    tile to
                        Offer(
                            tile.tileSpec.spec,
                            named(context, tile.tileSpec.spec) ?: tile.label.text,
                            { tint, place ->
                                if (glyph != null) AngelGlyph(glyph, tint, place)
                                else
                                    SmallTileContent(
                                        iconProvider = { tile.icon },
                                        color = tint,
                                        modifier = place,
                                    )
                            },
                            tile.tileSpec,
                        )
                }
        }
    fun fits(name: String) = words.isBlank() || name.contains(words.trim(), ignoreCase = true)
    val sections =
        offers
            .filter { (tile, offer) -> fits(offer.name) || fits(tile.appName?.text ?: "\n") }
            .groupBy { (tile, _) -> tile.appName?.text ?: tile.category.label.load().orEmpty() }
    // Only what comes with the system has no app, and it goes first.
    val order = sections.entries.sortedBy { it.value.first().first.appName != null }

    Box(
        modifier
            .layout { measurable, constraints ->
                // The panel has margins, and the sheet reaches the edges of the screen.
                val root = view.rootView
                val placeable = measurable.measure(Constraints.fixed(root.width, root.height))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    val at = coordinates?.positionInRoot()
                    placeable.place(-(at?.x?.roundToInt() ?: 0), -(at?.y?.roundToInt() ?: 0))
                }
            }
            .clickable(null, null) { leave() }
            .padding(top = 55.dp)
            .graphicsLayer { translationY = down.value.coerceAtLeast(0f) * size.height }
            .background(Color(0xF5131313), RoundedCornerShape(topStart = 38.dp, topEnd = 38.dp))
            .clip(RoundedCornerShape(topStart = 38.dp, topEnd = 38.dp))
            .clickable(null, null) {}
    ) {
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxWidth().pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = { drop(0f) }
                    ) { change, amount ->
                        change.consume()
                        pull(amount)
                    }
                }
            ) {
                Box(
                    Modifier.align(Alignment.CenterHorizontally)
                        .padding(top = 12.dp, bottom = 15.dp)
                        .size(55.dp, 4.dp)
                        .background(Color.White.copy(alpha = 0.5f), CircleShape)
                )
                Search(words) { words = it }
            }
            val suggested = remember(offers) { suggest(offers.map { it.second }) }
            LazyVerticalGrid(
                GridCells.Fixed(4),
                Modifier.fillMaxSize().nestedScroll(carry),
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 27.dp, bottom = 60.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                if (words.isBlank() && suggested.isNotEmpty()) {
                    item("suggested", { GridItemSpan(maxLineSpan) }) {
                        Suggested(suggested) { offer, span -> take(offer, span) }
                    }
                }
                items(own.filter { fits(it.name) }, { it.id }) { OfferCell(it) { take(it) } }
                for ((index, section) in order.withIndex()) {
                    val app = section.value.first().first
                    val isFirst = index == 0 && own.isEmpty() && (suggested.isEmpty() || words.isNotBlank())
                    item("title $index", { GridItemSpan(maxLineSpan) }) {
                        Title(section.key, app, !isFirst)
                    }
                    items(section.value, { it.first.tileSpec.spec }) { (_, offer) ->
                        OfferCell(offer) { take(offer) }
                    }
                }
            }
        }
    }
}

/** From the edge of the grid to the first disc. */
private const val INSET = 14.5f

/** From one row to the next one. */
private const val ROW = 97f

/** The names that differ from those that the tiles have. */
private fun named(context: Context, spec: String): String? =
    when (spec) {
        "airplane" -> R.string.angel_tile_airplane
        "cell" -> R.string.angel_tile_cell
        "hotspot" -> R.string.angel_tile_hotspot
        "dark" -> R.string.angel_tile_dark
        "night" -> R.string.angel_tile_night
        "battery" -> R.string.angel_tile_battery
        "screenrecord" -> R.string.angel_tile_record
        "cast" -> R.string.angel_tile_mirror
        "qr_code_scanner" -> R.string.angel_tile_scan
        "font_scaling" -> R.string.angel_tile_text
        "controls" -> R.string.angel_tile_home
        "dnd",
        "modes_dnd" -> R.string.angel_tile_focus
        else -> null
    }?.let { context.getString(it) }

/** A place of the first page of the gallery, and what goes there if it can. */
private class Slot(val x: Int, val y: Int, val w: Int, val h: Int, vararg val wanted: String)

private val SLOTS =
    listOf(
        Slot(0, 0, 2, 2, "reading_mode", "wallet", "sync"),
        Slot(2, 0, 1, 1, "alarm"),
        Slot(3, 0, 1, 1, "caffeine"),
        Slot(2, 1, 1, 2, "font_scaling"),
        Slot(3, 1, 1, 1, "color_correction", "inversion"),
        Slot(0, 2, 1, 1, "hearing_devices", "mictoggle"),
        Slot(1, 2, 1, 1, "dark"),
        Slot(3, 2, 1, 1, "flashlight", "reduce_brightness"),
        Slot(0, 3, 2, 1, "hotspot", "location"),
        Slot(2, 3, 1, 1, "screenrecord", "cameratoggle"),
        Slot(3, 3, 1, 1, "notes", "airplane"),
        Slot(0, 4, 1, 1, "battery", "bt"),
        Slot(1, 4, 1, 1, "qr_code_scanner", "vpn"),
        Slot(2, 4, 2, 2, "controls", "wifi"),
        Slot(0, 5, 1, 1, "cast", "location"),
        Slot(1, 5, 1, 1, "dream", "night"),
    )

/** What goes in each place. The places left over take whatever nobody has asked for. */
private fun suggest(offers: List<Offer>): List<Pair<Slot, Offer>> {
    val left = offers.associateByTo(LinkedHashMap()) { it.id }
    val found = LinkedHashMap<Slot, Offer>()
    for (slot in SLOTS) {
        slot.wanted.firstNotNullOfOrNull { left.remove(it) }?.let { found[slot] = it }
    }
    // The tall one only makes sense for something with a level.
    val spare = left.values.iterator()
    return SLOTS.mapNotNull { slot ->
        val offer = found[slot] ?: if (slot.h > slot.w || !spare.hasNext()) null else spare.next()
        offer?.let { slot to it }
    }
}

@Composable
private fun Suggested(all: List<Pair<Slot, Offer>>, onTake: (Offer, Span?) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().height((ROW * all.maxOf { it.first.y + it.first.h }).dp)) {
        val pitch = (maxWidth.value - 2 * INSET - DISC) / 3
        for ((slot, offer) in all) {
            val wide = DISC + pitch * (slot.w - 1)
            val high = DISC + ROW * (slot.h - 1)
            val span = Span(slot.w, slot.h).takeIf { it in AngelControls.spans(offer.id) }
            Column(
                // The name may be wider than its disc.
                Modifier.offset((INSET + pitch * slot.x - 14).dp, (ROW * slot.y).dp)
                    .width((wide + 28).dp)
                    .semantics(mergeDescendants = true) { contentDescription = offer.name }
                    .clickable(null, null, role = Role.Button) { onTake(offer, span) },
                Arrangement.spacedBy(7.dp),
                Alignment.CenterHorizontally,
            ) {
                Face(offer, slot, Modifier.size(wide.dp, high.dp))
                Label(offer.name)
            }
        }
    }
}

/** An [offer] as it looks with the size of [slot]. */
@Composable
private fun Face(offer: Offer, slot: Slot, modifier: Modifier) {
    val shape = RoundedCornerShape(30.dp)
    Box(modifier.clip(shape).background(PLATE)) {
        when {
            slot.w == 2 && slot.h == 2 -> {
                offer.icon(Color.White, Modifier.padding(start = 15.dp, top = 15.dp).size(30.dp))
                AngelText(
                    offer.name,
                    Modifier.align(Alignment.BottomStart).padding(horizontal = 16.dp, vertical = 15.dp),
                    color = Color.White,
                    size = 13.sp,
                    weight = FontWeight.SemiBold,
                    maxLines = 2,
                )
            }
            slot.w == 2 ->
                Row(
                    Modifier.fillMaxSize().padding(start = 15.dp, end = 12.dp),
                    Arrangement.spacedBy(10.dp),
                    Alignment.CenterVertically,
                ) {
                    offer.icon(Color.White, Modifier.size(30.dp))
                    AngelText(
                        offer.name,
                        color = Color.White,
                        size = 13.sp,
                        weight = FontWeight.SemiBold,
                        maxLines = 2,
                    )
                }
            slot.h == 2 -> {
                Canvas(Modifier.fillMaxSize()) {
                    val middle = size.height / 2
                    drawRect(Color.White, Offset(0f, middle), Size(size.width, middle))
                    for (step in 1..5) {
                        val y = size.height * step / 6
                        val ink = if (step < 3) Color.White.copy(alpha = 0.3f) else Color.Black.copy(alpha = 0.08f)
                        if (step != 3) drawLine(ink, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                    }
                }
                Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 17.dp)) {
                    AngelText("A", Modifier.alignByBaseline(), BLUE, 16.sp, FontWeight.Medium)
                    AngelText("A", Modifier.alignByBaseline(), BLUE, 23.sp, FontWeight.Medium)
                }
            }
            else -> offer.icon(Color.White, Modifier.align(Alignment.Center).size(28.dp))
        }
    }
}

private const val DISC = 60f
private val PLATE = Color.White.copy(alpha = 0.24f)
private val BLUE = Color(0xFF3B82F6)

@Composable
private fun Label(name: String) =
    AngelText(name, color = Color.White.copy(alpha = 0.78f), size = 11.sp, maxLines = 2, align = TextAlign.Center)

/** Where the controls of the system or of an [app] begin. */
@Composable
private fun Title(name: String, app: EditTileViewModel, hasLine: Boolean) {
    Column(Modifier.fillMaxWidth().padding(horizontal = INSET.dp)) {
        if (hasLine) {
            Box(
                Modifier.padding(top = 13.dp, bottom = 15.dp)
                    .fillMaxWidth()
                    .height(0.7.dp)
                    .background(Color.White.copy(alpha = 0.16f))
            )
        }
        Row(
            Modifier.height(27.dp),
            Arrangement.spacedBy(9.dp),
            Alignment.CenterVertically,
        ) {
            app.appIcon?.let { icon ->
                Box(Modifier.size(27.dp).clip(RoundedCornerShape(7.dp))) {
                    com.android.systemui.common.ui.compose.Icon(
                        icon,
                        tint = Color.Unspecified,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            AngelText(name, color = Color.White, size = 15.sp, weight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun OfferCell(offer: Offer, onTake: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .height(ROW.dp)
            .semantics(mergeDescendants = true) { contentDescription = offer.name }
            .clickable(null, null, role = Role.Button, onClick = onTake),
        Arrangement.spacedBy(7.dp),
        Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(DISC.dp).background(PLATE, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            offer.icon(Color.White, Modifier.size(28.dp))
        }
        Label(offer.name)
    }
}

@Composable
private fun Search(words: String, onChange: (String) -> Unit) {
    val hint = stringResource(R.string.angel_search_controls)
    var typing by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val isOpen = typing || words.isNotEmpty()
    Row(Modifier.padding(horizontal = 22.5.dp).fillMaxWidth(), Arrangement.spacedBy(9.dp)) {
        val rim =
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.3f)))
        Row(
            Modifier.weight(1f)
                .height(42.dp)
                .background(Color.White.copy(alpha = 0.16f), CircleShape)
                .border(0.7.dp, rim, CircleShape)
                .padding(horizontal = 14.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            val faint = Color.White.copy(alpha = 0.62f)
            // Until it is touched, the hint is in the middle.
            if (!typing && words.isEmpty()) Spacer(Modifier.weight(1f))
            AngelGlyph(R.drawable.angel_glyph_search, faint, Modifier.size(19.dp))
            Box(
                if (typing || words.isNotEmpty()) Modifier.weight(1f) else Modifier,
                contentAlignment = Alignment.CenterStart,
            ) {
                if (words.isEmpty()) AngelText(hint, color = faint, size = 17.sp, maxLines = 1)
                BasicTextField(
                    words,
                    onChange,
                    Modifier.matchParentSize()
                        .padding(top = 1.dp)
                        .semantics { contentDescription = hint }
                        .onFocusChanged {
                            typing = it.isFocused
                            // The shade does not let the keyboard in unless it is asked to.
                            AngelPanel.cover?.type(it.isFocused)
                        },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 17.sp),
                    cursorBrush = SolidColor(Color(0xFF0A84FF)),
                )
            }
            if (!typing && words.isEmpty()) Spacer(Modifier.weight(1f))
        }
        AnimatedVisibility(isOpen, enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
            val close = stringResource(android.R.string.cancel)
            Box(
                Modifier.size(42.dp)
                    .background(Color.White.copy(alpha = 0.16f), CircleShape)
                    .border(0.7.dp, rim, CircleShape)
                    .semantics { contentDescription = close }
                    .clickable(null, null, role = Role.Button) {
                        onChange("")
                        focus.clearFocus()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(14.dp)) {
                    val wide = 2.dp.toPx()
                    drawLine(Color.White, Offset.Zero, Offset(size.width, size.height), wide, StrokeCap.Round)
                    drawLine(Color.White, Offset(size.width, 0f), Offset(0f, size.height), wide, StrokeCap.Round)
                }
            }
        }
    }
}
