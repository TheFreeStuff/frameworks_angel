/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import com.android.systemui.qs.panels.ui.compose.infinitegrid.SmallTileContent
import com.android.systemui.qs.panels.ui.viewmodel.EditModeViewModel
import com.android.systemui.qs.panels.ui.viewmodel.EditTileViewModel
import com.android.systemui.qs.pipeline.shared.TileSpec
import org.theangelos.ui.R
import org.theangelos.ui.components.AngelButton
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.components.AngelTile
import org.theangelos.ui.components.AngelTileState
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.touchOf
import org.theangelos.ui.theme.AngelPigments
import org.theangelos.ui.theme.AngelTheme

/** Chooses and arranges the tiles, shown as they will look in the panel. */
@Composable
fun AngelEditMode(
    viewModel: EditModeViewModel,
    tiles: List<EditTileViewModel>,
    modifier: Modifier = Modifier,
) {
    if (isAngelGrid()) {
        AngelTheme { AngelControlGallery(viewModel, tiles, modifier) }
        return
    }
    val grid = rememberLazyGridState()
    val hanging = remember(grid) { Hanging(grid) }
    // Moves show at once; the system confirms them later with new tiles.
    LaunchedEffect(tiles) { hanging.show(tiles) }
    val view = LocalView.current

    AngelTheme {
        val style = AngelTheme.style
        val haptics = style[AngelOptions.Haptics]
        fun tick(effect: Int) {
            if (haptics) view.performHapticFeedback(effect)
        }
        LazyVerticalGrid(
            // With more, the names no longer fit.
            GridCells.Fixed(style[AngelOptions.TileColumns].coerceAtMost(4)),
            modifier.fillMaxSize().pointerInput(viewModel, haptics) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { at ->
                        if (hanging.pick(at)) {
                            // Otherwise the shade takes the drag to close itself.
                            view.parent?.requestDisallowInterceptTouchEvent(true)
                            tick(HapticFeedbackConstants.LONG_PRESS)
                        }
                    },
                    onDrag = { change, _ ->
                        if (hanging.dragged != null) {
                            change.consume()
                            if (hanging.moveTo(change.position)) {
                                tick(HapticFeedbackConstants.SEGMENT_TICK)
                            }
                        }
                    },
                    onDragEnd = { hanging.drop()?.let(viewModel::setTiles) },
                    onDragCancel = { hanging.drop()?.let(viewModel::setTiles) },
                )
            },
            grid,
            contentPadding = PaddingValues(bottom = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(style[AngelOptions.ControlGap].dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            userScrollEnabled = hanging.dragged == null,
        ) {
            item("header", { GridItemSpan(maxLineSpan) }) { Header(viewModel::stopEditing) }
            items(hanging.order, { it.tileSpec.spec }) { tile ->
                val lifted = hanging.dragged == tile.tileSpec.spec
                val index = hanging.order.indexOf(tile)
                fun shift(by: Int) =
                    moveAction(index + by, hanging.order.size) {
                        viewModel.addTile(tile.tileSpec, index + by)
                    }
                EditTile(
                    tile,
                    onTap =
                        if (!tile.isRemovable) null
                        else {
                            {
                                // Letting go of a tile without moving it is not a tap.
                                if (hanging.dragged == null) {
                                    tick(HapticFeedbackConstants.CONTEXT_CLICK)
                                    viewModel.removeTile(tile.tileSpec)
                                }
                            }
                        },
                    clickLabel = stringResource(R.string.angel_edit_remove),
                    actions =
                        listOfNotNull(
                            shift(-1)?.invoke(stringResource(R.string.angel_edit_earlier)),
                            shift(1)?.invoke(stringResource(R.string.angel_edit_later)),
                        ),
                    if (lifted) {
                        Modifier.zIndex(1f).graphicsLayer {
                            val offset = hanging.liftOffset()
                            translationX = offset.x
                            translationY = offset.y
                            scaleX = 1.12f
                            scaleY = 1.12f
                        }
                    } else {
                        Modifier.animateItem()
                    },
                )
            }
            item("store", { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier.padding(top = 18.dp, bottom = 4.dp),
                    Arrangement.spacedBy(4.dp),
                ) {
                    AngelText(
                        stringResource(R.string.angel_edit_store),
                        size = 24.sp,
                        weight = FontWeight.Bold,
                        font = AngelTheme.type.display,
                    )
                    if (hanging.stored.isEmpty() && tiles.isNotEmpty()) {
                        AngelText(
                            stringResource(R.string.angel_edit_store_empty),
                            color = AngelTheme.colors.textSecondary,
                        )
                    }
                }
            }
            items(hanging.stored, { it.tileSpec.spec }) { tile ->
                EditTile(
                    tile,
                    onTap = {
                        tick(HapticFeedbackConstants.CONTEXT_CLICK)
                        viewModel.addTile(tile.tileSpec)
                    },
                    clickLabel = stringResource(R.string.angel_edit_add),
                    actions = emptyList(),
                    Modifier.animateItem(),
                )
            }
        }
    }
}

/** An accessibility action still waiting for its label, or null if [target] is out of range. */
private fun moveAction(
    target: Int,
    count: Int,
    action: () -> Unit,
): ((String) -> CustomAccessibilityAction)? {
    if (target !in 0 until count) return null
    return { label ->
        CustomAccessibilityAction(label) {
            action()
            true
        }
    }
}

/** The order on screen, which runs ahead of the stored one while a tile is being moved. */
private class Hanging(private val grid: LazyGridState) {
    var order by mutableStateOf(emptyList<EditTileViewModel>())
        private set

    /** Changes together with [order]: a tile in both lists at once would crash the grid. */
    var stored by mutableStateOf(emptyList<EditTileViewModel>())
        private set

    var dragged by mutableStateOf<String?>(null)
        private set

    private var finger by mutableStateOf(Offset.Zero)
    private var grip = Offset.Zero
    private var moved = false
    private var latest = emptyList<EditTileViewModel>()

    fun show(tiles: List<EditTileViewModel>) {
        latest = tiles
        if (dragged != null) return
        order = tiles.filter { it.isCurrent }
        stored = tiles.filterNot { it.isCurrent }
    }

    /** Lifts the tile under the finger, if there is one. */
    fun pick(at: Offset): Boolean {
        val item = itemAt(at) ?: return false
        grip = at - item.offset.toOffset()
        finger = at
        moved = false
        dragged = item.key as String
        return true
    }

    /** Returns whether the tile changed places. */
    fun moveTo(at: Offset): Boolean {
        finger = at
        val target = itemAt(at)?.key ?: return false
        if (target == dragged) return false
        val from = order.indexOfFirst { it.tileSpec.spec == dragged }
        val to = order.indexOfFirst { it.tileSpec.spec == target }
        if (from < 0 || to < 0) return false
        order = order.toMutableList().apply { add(to, removeAt(from)) }
        moved = true
        return true
    }

    /** Lets go. Returns the new order if it changed. */
    fun drop(): List<TileSpec>? {
        val changed = dragged != null && moved
        dragged = null
        moved = false
        if (changed) return order.map { it.tileSpec }
        // Catch up with what arrived in the meantime.
        show(latest)
        return null
    }

    /** From where the grid puts the lifted tile to where the finger holds it. */
    fun liftOffset(): Offset {
        val item =
            grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == dragged } ?: return Offset.Zero
        return finger - grip - item.offset.toOffset()
    }

    private fun itemAt(at: Offset): LazyGridItemInfo? =
        grid.layoutInfo.visibleItemsInfo.firstOrNull { item ->
            order.any { it.tileSpec.spec == item.key } &&
                Rect(item.offset.toOffset(), item.size.toSize()).contains(at)
        }
}

@Composable
private fun Header(onDone: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 6.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            AngelText(
                stringResource(R.string.angel_edit_title),
                size = 30.sp,
                weight = FontWeight.Bold,
                font = AngelTheme.type.display,
            )
            AngelText(
                stringResource(R.string.angel_edit_hint),
                color = AngelTheme.colors.textSecondary,
            )
        }
        AngelButton(stringResource(R.string.angel_edit_done), onDone)
    }
}

/** A tile that is painted when it hangs in the panel and bare when it waits in the storeroom. */
@Composable
private fun EditTile(
    tile: EditTileViewModel,
    onTap: (() -> Unit)?,
    clickLabel: String,
    actions: List<CustomAccessibilityAction>,
    modifier: Modifier,
) {
    val name = tile.label.text
    val spec = tile.tileSpec.spec
    val touch = AngelTheme.style.touchOf(spec)
    val state =
        AngelTileState(
            label = name,
            detail = "",
            description = name,
            stateDescription = "",
            active = tile.isCurrent,
            enabled = true,
            toggle = false,
            pigment = AngelPigments.ofTile(spec),
            onClick = {},
            onLongClick = null,
            ink = touch.ink,
            form = touch.form,
        )
    Box(
        modifier.clearAndSetSemantics {
            contentDescription = listOfNotNull(name, tile.appName?.text).joinToString()
            role = Role.Button
            customActions = actions
            if (onTap != null) {
                onClick(clickLabel) {
                    onTap()
                    true
                }
            }
        }
    ) {
        // The name is the only way to tell many of these apart, so it always shows.
        AngelTile(state, showLabel = true) { tint, place ->
            // Unlike Icon, it can draw state lists.
            SmallTileContent(iconProvider = { tile.icon }, color = tint, modifier = place)
        }
        // Covers the tile, which would otherwise answer the touches itself.
        Box(Modifier.matchParentSize().clickable(null, null, onTap != null) { onTap?.invoke() })
        if (onTap != null) {
            Box(
                Modifier.align(Alignment.TopEnd)
                    .size(20.dp)
                    .background(
                        if (tile.isCurrent) AngelPigments.Sanguine else AngelPigments.Malachite,
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                AngelText(
                    if (tile.isCurrent) "−" else "+",
                    color = AngelPigments.Chalk,
                    size = 14.sp,
                    weight = FontWeight.Bold,
                )
            }
        }
    }
}
