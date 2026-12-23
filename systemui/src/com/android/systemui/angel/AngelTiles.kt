/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.content.Context
import android.service.quicksettings.Tile
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.android.compose.animation.scene.ContentScope
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.qs.panels.ui.compose.infinitegrid.SmallTileContent
import com.android.systemui.qs.panels.ui.viewmodel.IconProvider
import com.android.systemui.qs.panels.ui.viewmodel.TileViewModel
import com.android.systemui.qs.panels.ui.viewmodel.toIconProvider
import com.android.systemui.qs.panels.ui.viewmodel.toUiState
import com.android.systemui.qs.shared.ui.QuickSettings.Elements.toElementKey
import com.android.systemui.qs.tileimpl.QSTileImpl
import com.android.systemui.res.R
import org.theangelos.ui.components.AngelIcon
import org.theangelos.ui.components.AngelPlaque
import org.theangelos.ui.components.AngelTile
import org.theangelos.ui.components.AngelTileState
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.theme.AngelPigments
import org.theangelos.ui.theme.AngelTheme

/** Runs [content] with a live view of [tile], as a state and an icon that Angel buttons take. */
@Composable
private fun TileContent(
    tile: TileViewModel,
    content: @Composable (AngelTileState, AngelIcon) -> Unit,
) {
    val view = LocalView.current
    val resources = LocalContext.current.resources
    val haptics = AngelTheme.style[AngelOptions.Haptics]
    val ui by
        produceState(tile.currentState.toUiState(resources), tile, resources) {
            tile.state.collect { value = it.toUiState(resources) }
        }
    val icon by
        produceState(tile.currentState.toIconProvider(), tile) {
            tile.state.collect { value = it.toIconProvider() }
        }
    content(
        AngelTileState(
            label = ui.label,
            detail = ui.secondaryLabel,
            description = ui.accessibilityUiState.contentDescription,
            stateDescription = ui.accessibilityUiState.stateDescription,
            active = ui.visualState == Tile.STATE_ACTIVE,
            enabled = ui.handlesMainClick,
            toggle = ui.isToggleable,
            pigment = tilePigment(tile.spec.spec),
            onClick = {
                if (haptics) view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                if (ui.handlesToggleClick) tile.toggleClick() else tile.mainClick(tile.expandable)
            },
            // Holding opens the detail dialog when there is one, or else the settings page.
            onLongClick =
                {
                        if (ui.handlesToggleClick && ui.handlesMainClick) {
                            tile.mainClick(tile.expandable)
                        } else {
                            tile.settingsClick(tile.expandable)
                        }
                    }
                    .takeIf { ui.handlesToggleClick || ui.handlesSettingsClick },
        )
    ) { tint, modifier ->
        SmallTileContent(iconProvider = { resolve(icon) }, color = tint, modifier = modifier)
    }
}

/**
 * A Quick Settings tile. The same tile in the compact and in the full panel is one element, so it
 * travels between both while the shade is dragged.
 */
@Composable
internal fun ContentScope.AngelQsTile(
    tile: TileViewModel,
    modifier: Modifier = Modifier,
    showLabel: Boolean = AngelTheme.style[AngelOptions.TileLabels],
) {
    Element(tile.spec.toElementKey(), modifier) {
        TileContent(tile) { state, icon -> AngelTile(state, showLabel = showLabel, icon = icon) }
    }
}

/** The wide form of a tile. */
@Composable
internal fun ContentScope.AngelQsPlaque(tile: TileViewModel, modifier: Modifier = Modifier) {
    Element(tile.spec.toElementKey(), modifier) {
        TileContent(tile) { state, icon -> AngelPlaque(state, Modifier.fillMaxSize(), icon) }
    }
}

private fun Context.resolve(provider: IconProvider): Icon =
    when (val icon = provider.icon) {
        null -> Icon.Resource(R.drawable.ic_error_outline, null)
        is QSTileImpl.ResourceIcon -> Icon.Resource(icon.resId, null)
        else -> Icon.Loaded(icon.getDrawable(this), null)
    }

internal fun tilePigment(spec: String): Color =
    when (spec) {
        "wifi",
        "internet" -> AngelPigments.Lapis
        "bt" -> AngelPigments.Verdigris
        "cell" -> AngelPigments.Malachite
        "airplane" -> AngelPigments.Ochre
        "hotspot" -> AngelPigments.Lisa
        "flashlight" -> AngelPigments.Naples
        "dnd",
        "modes_dnd" -> AngelPigments.Madder
        "battery",
        "saver" -> AngelPigments.Malachite
        "location" -> AngelPigments.Sanguine
        "night" -> AngelPigments.Umber
        "screenrecord" -> AngelPigments.Sanguine
        "rotation" -> AngelPigments.Bone
        "cast" -> AngelPigments.Lapis
        "alarm" -> AngelPigments.Ochre
        // Other tiles, including those of apps, get a stable pigment of their own.
        else -> AngelPigments.pick(spec.hashCode())
    }
