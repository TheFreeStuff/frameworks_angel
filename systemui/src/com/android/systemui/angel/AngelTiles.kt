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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.android.compose.animation.scene.ContentScope
import com.android.systemui.animation.Expandable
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
import org.theangelos.ui.settings.PlaqueTap
import org.theangelos.ui.settings.touchOf
import org.theangelos.ui.theme.tilePigment
import org.theangelos.ui.theme.AngelTheme

/** Runs [content] with a live view of [tile], as a state and an icon that Angel buttons take. */
@Composable
internal fun TileContent(
    tile: TileViewModel,
    wide: Boolean,
    content: @Composable (AngelTileState, AngelIcon) -> Unit,
) {
    val view = LocalView.current
    val resources = LocalContext.current.resources
    val style = AngelTheme.style
    val haptics = style[AngelOptions.Haptics]
    val touch = remember(style, tile.spec) { style.touchOf(tile.spec.spec) }
    // Menus and pages grow out of this. It must have a source, or opening them is a crash.
    val expandable = remember { Expandable() }
    val ui by
        produceState(tile.currentState.toUiState(resources), tile, resources) {
            tile.state.collect { value = it.toUiState(resources) }
        }
    val icon by
        produceState(tile.currentState.toIconProvider(), tile) {
            tile.state.collect { value = it.toIconProvider() }
        }
    // Some tiles both switch and open something.
    val dual = ui.handlesToggleClick && ui.handlesMainClick
    val opens = wide && dual && style[AngelOptions.PlaqueTouch] == PlaqueTap.MENU
    fun buzz() {
        if (haptics) view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
    }
    content(
        AngelTileState(
            label =
                if (tile.spec.spec == "dnd" && AngelPanel.isGrid(style)) resources.getString(org.theangelos.ui.R.string.angel_focus_control)
                else ui.label,
            detail = ui.secondaryLabel,
            description = ui.accessibilityUiState.contentDescription,
            stateDescription = ui.accessibilityUiState.stateDescription,
            active = ui.visualState == Tile.STATE_ACTIVE,
            enabled = ui.handlesMainClick,
            toggle = ui.isToggleable,
            pigment = tilePigment(tile.spec.spec),
            onClick = {
                buzz()
                if (ui.handlesToggleClick) tile.toggleClick() else tile.mainClick(expandable)
            },
            // Holding opens the menu if nothing else does, or else the settings page.
            onLongClick =
                {
                        if (dual && !opens) {
                            tile.mainClick(expandable)
                        } else {
                            tile.settingsClick(expandable)
                        }
                    }
                    .takeIf { (dual && !opens) || ui.handlesSettingsClick },
            onOpen =
                {
                        buzz()
                        tile.mainClick(expandable)
                    }
                    .takeIf { opens },
            ink = touch.ink,
            form = touch.form,
            seed = tile.spec.spec.hashCode(),
            frame = { shape, color, modifier, body ->
                AngelExpandable(expandable, shape, color, modifier, body)
            },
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
        TileContent(tile, wide = false) { state, icon ->
            AngelTile(state, showLabel = showLabel, icon = icon)
        }
    }
}

/** The wide form of a tile. */
@Composable
internal fun ContentScope.AngelQsPlaque(tile: TileViewModel, modifier: Modifier = Modifier) {
    Element(tile.spec.toElementKey(), modifier) {
        TileContent(tile, wide = true) { state, icon ->
            AngelPlaque(state, Modifier.fillMaxSize(), icon)
        }
    }
}

private fun Context.resolve(provider: IconProvider): Icon =
    when (val icon = provider.icon) {
        null -> Icon.Resource(R.drawable.ic_error_outline, null)
        is QSTileImpl.ResourceIcon -> Icon.Resource(icon.resId, null)
        else -> Icon.Loaded(icon.getDrawable(this), null)
    }
