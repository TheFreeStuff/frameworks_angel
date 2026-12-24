/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.systemui.common.ui.compose.load
import com.android.systemui.qs.panels.ui.compose.infinitegrid.SmallTileContent
import com.android.systemui.qs.panels.ui.viewmodel.EditModeViewModel
import com.android.systemui.qs.panels.ui.viewmodel.EditTileViewModel
import com.android.systemui.qs.pipeline.shared.TileSpec
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.theangelos.ui.R
import org.theangelos.ui.components.AngelGlyph
import org.theangelos.ui.components.AngelGlyphs
import org.theangelos.ui.components.AngelIcon
import org.theangelos.ui.components.AngelText

/** Something the gallery can give. */
private class Offer(val id: String, val name: String, val icon: AngelIcon, val spec: TileSpec?)

/**
 * "Add a Control": a dark sheet over the control centre with everything that is not in it, first
 * what the system has and then by app.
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
    LaunchedEffect(Unit) { down.animateTo(0f, spring(0.9f, 260f)) }
    DisposableEffect(Unit) { onDispose { AngelPanel.cover?.type(false) } }
    fun leave() {
        scope.launch {
            down.animateTo(1f, spring(1f, 420f))
            viewModel.stopEditing()
        }
    }
    fun take(offer: Offer) {
        AngelControls.add(context, offer.id)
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
                            tile.label.text,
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
            .padding(top = 74.dp)
            .graphicsLayer { translationY = down.value.coerceAtLeast(0f) * size.height }
            .background(Color(0xD92A2A2E), RoundedCornerShape(topStart = 38.dp, topEnd = 38.dp))
            .clip(RoundedCornerShape(topStart = 38.dp, topEnd = 38.dp))
            .clickable(null, null) {}
    ) {
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxWidth().pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (down.value > 0.14f) leave()
                            else scope.launch { down.animateTo(0f, spring(0.86f, 320f)) }
                        }
                    ) { change, amount ->
                        change.consume()
                        scope.launch {
                            down.snapTo((down.value + amount / view.rootView.height).coerceAtLeast(0f))
                        }
                    }
                }
            ) {
                Box(
                    Modifier.align(Alignment.CenterHorizontally)
                        .padding(top = 8.dp, bottom = 14.dp)
                        .size(36.dp, 5.dp)
                        .background(Color.White.copy(alpha = 0.35f), CircleShape)
                )
                Search(words) { words = it }
            }
            LazyVerticalGrid(
                GridCells.Fixed(4),
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 60.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(own.filter { fits(it.name) }, { it.id }) { OfferCell(it) { take(it) } }
                for ((index, section) in order.withIndex()) {
                    val app = section.value.first().first
                    if (index > 0 || own.isNotEmpty()) {
                        item("line $index", { GridItemSpan(maxLineSpan) }) {
                            Box(
                                Modifier.fillMaxWidth()
                                    .height(0.7.dp)
                                    .background(Color.White.copy(alpha = 0.13f))
                            )
                        }
                    }
                    item("title $index", { GridItemSpan(maxLineSpan) }) {
                        Row(
                            Modifier.padding(vertical = 2.dp),
                            Arrangement.spacedBy(8.dp),
                            Alignment.CenterVertically,
                        ) {
                            app.appIcon?.let { icon ->
                                Box(Modifier.size(26.dp).clip(RoundedCornerShape(7.dp))) {
                                    com.android.systemui.common.ui.compose.Icon(
                                        icon,
                                        tint = Color.Unspecified,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            AngelText(section.key, size = 15.sp, weight = FontWeight.Medium)
                        }
                    }
                    items(section.value, { it.first.tileSpec.spec }) { (_, offer) ->
                        OfferCell(offer) { take(offer) }
                    }
                }
            }
        }
    }
}

@Composable
private fun OfferCell(offer: Offer, onTake: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = offer.name }
            .clickable(null, null, role = Role.Button, onClick = onTake),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(60.dp).background(Color.White.copy(alpha = 0.13f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            offer.icon(Color.White, Modifier.size(27.dp))
        }
        AngelText(offer.name, size = 11.sp, maxLines = 2, align = TextAlign.Center)
    }
}

@Composable
private fun Search(words: String, onChange: (String) -> Unit) {
    val hint = stringResource(R.string.angel_search_controls)
    var typing by remember { mutableStateOf(false) }
    Row(
        Modifier.padding(horizontal = 20.dp)
            .fillMaxWidth()
            .height(46.dp)
            .background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        val faint = Color.White.copy(alpha = 0.45f)
        // Until it is touched, the hint is in the middle.
        if (!typing && words.isEmpty()) Spacer(Modifier.weight(1f))
        AngelGlyph(R.drawable.angel_glyph_search, faint, Modifier.size(20.dp))
        Box(
            if (typing || words.isNotEmpty()) Modifier.weight(1f) else Modifier,
            contentAlignment = Alignment.CenterStart,
        ) {
            if (words.isEmpty()) AngelText(hint, color = faint, size = 18.sp, maxLines = 1)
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
                textStyle = TextStyle(color = Color.White, fontSize = 18.sp),
                cursorBrush = SolidColor(Color(0xFF0A84FF)),
            )
        }
        if (!typing && words.isEmpty()) Spacer(Modifier.weight(1f))
    }
}
