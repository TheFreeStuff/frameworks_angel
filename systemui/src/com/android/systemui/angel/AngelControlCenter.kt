/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.app.StatusBarManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.UserHandle
import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.compose.animation.scene.ContentScope
import com.android.systemui.animation.Expandable
import com.android.systemui.common.shared.model.ContentDescription
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.common.ui.compose.Icon
import com.android.systemui.qs.composefragment.viewmodel.QSFragmentComposeViewModel
import com.android.systemui.qs.footer.ui.viewmodel.FooterActionsViewModel
import com.android.systemui.qs.panels.ui.compose.TileListener
import com.android.systemui.qs.panels.ui.viewmodel.TileViewModel
import com.android.systemui.res.R
import com.android.systemui.statusbar.StatusBarState
import java.util.Calendar
import kotlin.random.Random
import kotlinx.coroutines.delay
import org.theangelos.ui.R as AngelR
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.glass.angelSurface
import org.theangelos.ui.mascot.AngelMascot
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.ConnectionLayout
import org.theangelos.ui.settings.ControlLayout
import org.theangelos.ui.settings.ControlModule
import org.theangelos.ui.settings.SliderLayout
import org.theangelos.ui.settings.rememberAngelStyle
import org.theangelos.ui.shape.AngelCapsule
import org.theangelos.ui.theme.AngelTheme

/** Whether the user keeps the Angel control centre instead of the stock Quick Settings. */
@Composable
fun isAngelControlCenterEnabled(): Boolean {
    val style by rememberAngelStyle()
    return style[AngelOptions.ControlEnabled]
}

/** The row of tiles above the notifications. */
@Composable
fun ContentScope.AngelCompactControls(
    viewModel: QSFragmentComposeViewModel,
    listening: () -> Boolean,
    media: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    AngelTheme {
        val style = AngelTheme.style
        if (style[AngelOptions.Layout] == ControlLayout.GRID) {
            // Notifications come alone here. The controls have the whole panel for themselves.
            Column(modifier.padding(top = 8.dp)) { media() }
            return@AngelTheme
        }
        val all = viewModel.containerViewModel.tileGridViewModel.tileViewModels
        val columns = style[AngelOptions.TileColumns]
        val tiles = all.take(columns * style[AngelOptions.TileRowsCompact])
        Column(
            // Some air under the status bar.
            modifier.padding(top = 8.dp),
            Arrangement.spacedBy(style[AngelOptions.ControlGap].dp),
        ) {
            TileRows(tiles, columns)
            media()
        }
        TileListener(tiles, listening)
    }
}

/** The full control centre: a stack of modules in the order the user chose. */
@Composable
fun ContentScope.AngelControlCenter(
    viewModel: QSFragmentComposeViewModel,
    listening: () -> Boolean,
    media: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    AngelTheme {
        val style = AngelTheme.style
        if (style[AngelOptions.Layout] == ControlLayout.GRID) {
            AngelGridCenter(viewModel, listening, modifier)
            return@AngelTheme
        }
        val tiles = viewModel.containerViewModel.tileGridViewModel.tileViewModels
        val plaques = style[AngelOptions.Connections] == ConnectionLayout.PLAQUES
        val connections = remember(tiles, plaques) { pickConnections(tiles, if (plaques) 2 else 4) }
        val others = remember(tiles, connections) { tiles - connections.toSet() }
        Column(
            modifier.fillMaxWidth(),
            Arrangement.spacedBy(style[AngelOptions.ControlGap].dp),
        ) {
            for (module in style[AngelOptions.ControlOrder]) {
                key(module) {
                    when (module) {
                        ControlModule.CONTROLS -> Controls(viewModel, connections)
                        ControlModule.MEDIA -> media()
                        ControlModule.TILES -> TileRows(others, style[AngelOptions.TileColumns])
                    }
                }
            }
        }
        TileListener(tiles, listening)
    }
}

/** Connections next to brightness and volume. */
@Composable
private fun ContentScope.Controls(
    viewModel: QSFragmentComposeViewModel,
    connections: List<TileViewModel>,
) {
    val style = AngelTheme.style
    val gap = Arrangement.spacedBy(style[AngelOptions.ControlGap].dp)
    val brightness = viewModel.isBrightnessSliderVisible
    val volume = style[AngelOptions.ControlVolume]
    val pillars = style[AngelOptions.ControlSliders] == SliderLayout.PILLARS
    val plaques = style[AngelOptions.Connections] == ConnectionLayout.PLAQUES

    if (pillars && (brightness || volume)) {
        Row(Modifier.fillMaxWidth().height(style[AngelOptions.ControlHeight].dp), gap) {
            val links: @Composable RowScope.() -> Unit = {
                // Wider than the sliders: names need the room, and even halves look stiff.
                val slot = Modifier.weight(if (brightness && volume) 1.22f else 2.2f)
                if (plaques) {
                    Column(slot.fillMaxHeight(), gap) {
                        for (tile in connections) {
                            key(tile.spec) {
                                AngelQsPlaque(tile, Modifier.fillMaxWidth().weight(1f))
                            }
                        }
                    }
                } else {
                    ConnectionCard(connections, 2, slot.fillMaxHeight())
                }
            }
            val sliders: @Composable RowScope.() -> Unit = {
                Row(Modifier.weight(1f).fillMaxHeight(), gap) {
                    val slot = Modifier.weight(1f).fillMaxHeight()
                    if (brightness) {
                        AngelBrightness(
                            viewModel.containerViewModel.brightnessSliderViewModel,
                            vertical = true,
                            slot,
                        )
                    }
                    if (volume) AngelVolume(vertical = true, slot)
                }
            }
            if (style[AngelOptions.ControlMirrored]) {
                sliders()
                links()
            } else {
                links()
                sliders()
            }
        }
    } else {
        Column(verticalArrangement = gap) {
            if (plaques) {
                Row(Modifier.fillMaxWidth().height(PlaqueHeight), gap) {
                    for (tile in connections) {
                        key(tile.spec) { AngelQsPlaque(tile, Modifier.weight(1f).fillMaxHeight()) }
                    }
                }
            } else {
                ConnectionCard(connections, 4, Modifier.fillMaxWidth())
            }
            val slot = Modifier.fillMaxWidth().height(56.dp)
            if (brightness) {
                AngelBrightness(
                    viewModel.containerViewModel.brightnessSliderViewModel,
                    vertical = false,
                    slot,
                )
            }
            if (volume) AngelVolume(vertical = false, slot)
        }
    }
}

private val PlaqueHeight = 76.dp

@Composable
private fun ContentScope.ConnectionCard(
    tiles: List<TileViewModel>,
    columns: Int,
    modifier: Modifier,
) {
    // Two rows with names do not fit in the square card.
    val showLabels = columns > 2 && AngelTheme.style[AngelOptions.TileLabels]
    Column(
        modifier
            .angelSurface(AngelTheme.shapes.large, AngelTheme.colors.glass)
            .padding(10.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        for (row in tiles.chunked(columns)) {
            Row(Modifier.fillMaxWidth()) {
                for (tile in row) {
                    key(tile.spec) {
                        AngelQsTile(
                            tile,
                            Modifier.weight(1f).padding(horizontal = 4.dp),
                            showLabels,
                        )
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ContentScope.TileRows(tiles: List<TileViewModel>, columns: Int) {
    val gap = Arrangement.spacedBy(AngelTheme.style[AngelOptions.ControlGap].dp)
    Column(verticalArrangement = gap) {
        for (row in tiles.chunked(columns)) {
            Row(Modifier.fillMaxWidth(), gap) {
                for (tile in row) {
                    key(tile.spec) { AngelQsTile(tile, Modifier.weight(1f)) }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private val ConnectionSpecs = listOf("internet", "wifi", "bt", "cell", "airplane", "hotspot")

/** The tiles that go next to the sliders, topped up with others when the user removed some. */
private fun pickConnections(tiles: List<TileViewModel>, count: Int): List<TileViewModel> {
    val connections =
        ConnectionSpecs.mapNotNull { spec -> tiles.firstOrNull { it.spec.spec == spec } }
    return (connections + tiles).distinctBy { it.spec }.take(count)
}

/** The mascot, notices, edit, user, settings and power, in a row at the bottom. */
@Composable
fun AngelFooter(viewModel: QSFragmentComposeViewModel, modifier: Modifier = Modifier) {
    val footer: FooterActionsViewModel = viewModel.footerActionsViewModel
    val context = LocalContext.current
    LaunchedEffect(context, footer) { footer.observeDeviceMonitoringDialogRequests(context) }
    val security by footer.security.collectAsStateWithLifecycle(null)
    val services by footer.foregroundServices.collectAsStateWithLifecycle(null)
    val user by footer.userSwitcher.collectAsStateWithLifecycle(null)
    val settings by footer.settings.collectAsStateWithLifecycle(null)

    AngelTheme {
        // The grid has its own buttons on top, so only what must be told is left here.
        val grid = AngelTheme.style[AngelOptions.Layout] == ControlLayout.GRID
        Row(
            modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            Arrangement.spacedBy(10.dp),
            Alignment.CenterVertically,
        ) {
            if (!grid && AngelTheme.style[AngelOptions.ControlMascot]) {
                Critic(awake = viewModel.isQsVisibleAndAnyShadeExpanded)
            }
            Box(Modifier.weight(1f)) {
                val managed = security
                val running = services
                when {
                    // Being managed by an organization must always be disclosed.
                    managed != null ->
                        Notice(
                            managed.model.text,
                            managed.onClick?.let { open -> { from -> open(context, from) } },
                        )
                    !grid && running != null ->
                        Notice(running.model.text) { running.onClick(context, it) }
                    !grid &&
                        AngelTheme.style[AngelOptions.ControlMascot] &&
                        AngelTheme.style[AngelOptions.ControlRemarks] ->
                        Remark(awake = viewModel.isQsVisibleAndAnyShadeExpanded)
                }
            }
            if (!grid && viewModel.statusBarState == StatusBarState.SHADE) {
                RoundButton(
                    Icon.Resource(
                        R.drawable.ic_edit,
                        ContentDescription.Resource(R.string.accessibility_quick_settings_edit),
                    )
                ) {
                    viewModel.containerViewModel.editModeViewModel.startEditing()
                }
            }
            user?.let { RoundButton(it.icon, tinted = false, it.onClick) }
            if (!grid) {
                settings?.let { RoundButton(it.icon, onClick = it.onClick) }
                footer.power?.let { RoundButton(it.icon, onClick = it.onClick) }
            }
        }
    }
}

/** The mascot, looking around. It opens Angel Studio. */
@Composable
private fun Critic(awake: Boolean) {
    val context = LocalContext.current
    var gaze by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(awake) {
        while (awake) {
            delay(Random.nextLong(1500, 5000))
            gaze = Offset(Random.nextFloat() * 2 - 1, Random.nextFloat() * 2 - 1)
        }
    }
    AngelMascot(
        Modifier.size(48.dp)
            .clip(CircleShape)
            .clickable(null, null, onClickLabel = "Angel Studio", role = Role.Button) {
                context.getSystemService(StatusBarManager::class.java)?.collapsePanels()
                val studio =
                    Intent(STUDIO_ACTION).setPackage(STUDIO_PACKAGE)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    context.startActivityAsUser(studio, UserHandle.CURRENT)
                } catch (e: ActivityNotFoundException) {
                    Log.w("AngelControlCenter", "Angel Studio is not installed", e)
                }
            },
        gaze,
        awake,
    )
}

/** What the critic has to say, chosen again each time the panel opens. */
@Composable
private fun Remark(awake: Boolean) {
    val context = LocalContext.current
    var remark by remember { mutableStateOf("") }
    LaunchedEffect(awake) {
        if (!awake) return@LaunchedEffect
        val battery = AngelCharging.batteryLevel(context) ?: 100
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val remarks =
            when {
                battery <= 15 -> AngelR.array.angel_panel_low
                hour < 6 -> AngelR.array.angel_panel_night
                hour < 12 -> AngelR.array.angel_panel_morning
                hour < 20 -> AngelR.array.angel_panel_day
                else -> AngelR.array.angel_panel_evening
            }
        remark = context.resources.getStringArray(remarks).random()
    }
    AngelText(
        remark,
        color = AngelTheme.colors.textSecondary,
        size = 13.sp,
        maxLines = 2,
        font = AngelTheme.type.display,
    )
}

private const val STUDIO_ACTION = "org.theangelos.studio.action.OPEN"
private const val STUDIO_PACKAGE = "org.theangelos.studio"

@Composable
private fun Notice(text: String, onClick: ((Expandable) -> Unit)?) {
    val expandable = remember { Expandable() }
    AngelExpandable(expandable, AngelCapsule, AngelTheme.colors.glass) {
        Box(
            Modifier.heightIn(min = 48.dp)
                .angelSurface(AngelCapsule, AngelTheme.colors.glass)
                .clickable(null, null, enabled = onClick != null, role = Role.Button) {
                    onClick?.invoke(expandable)
                }
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            AngelText(text, size = 13.sp, weight = FontWeight.Medium, maxLines = 2)
        }
    }
}

@Composable
private fun RoundButton(icon: Icon, tinted: Boolean = true, onClick: (Expandable) -> Unit) {
    val expandable = remember { Expandable() }
    AngelExpandable(expandable, AngelCapsule, AngelTheme.colors.glass) {
        Box(
            Modifier.size(48.dp)
                .angelSurface(AngelCapsule, AngelTheme.colors.glass)
                .clickable(null, null, role = Role.Button) { onClick(expandable) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                Modifier.size(22.dp),
                if (tinted) AngelTheme.colors.textPrimary
                else Color.Unspecified,
            )
        }
    }
}
