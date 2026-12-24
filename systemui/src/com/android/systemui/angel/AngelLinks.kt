/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.app.StatusBarManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.android.systemui.qs.panels.ui.viewmodel.TileViewModel
import java.time.Duration
import org.theangelos.ui.R as AngelR
import org.theangelos.ui.components.AngelTileState
import org.theangelos.ui.theme.AngelSignals

/** One of the connections: a tile of Android, or one that Android does not have. */
@Stable
internal class AngelLink(val spec: String, val tile: TileViewModel? = null) {
    /** Whether touching its name can lead somewhere, which two arrows tell. */
    val hasMenu
        get() = spec in listOf("wifi", "internet", "airdrop", "bt")
}

/** The connections of [tiles] and our own, in the order in which they are shown. */
internal fun angelLinks(tiles: List<TileViewModel>): List<AngelLink> {
    fun of(spec: String) = tiles.firstOrNull { it.spec.spec == spec }?.let { AngelLink(spec, it) }
    return listOfNotNull(
        of("airplane"),
        of("wifi") ?: of("internet"),
        AngelLink("airdrop"),
        of("cell"),
        of("bt"),
        of("hotspot"),
        AngelLink("vpn"),
    )
}

/** How a link that is not a tile is now. */
@Composable
internal fun rememberLinkState(spec: String): AngelTileState {
    val context = LocalContext.current
    return if (spec == "vpn") {
        val on = rememberVpn()
        val name = stringResource(AngelR.string.angel_vpn)
        val detail =
            stringResource(if (on) AngelR.string.angel_vpn_on else AngelR.string.angel_vpn_off)
        val open = {
            context.getSystemService(StatusBarManager::class.java)?.collapsePanels()
            context.startActivity(
                Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        AngelTileState(
            name, detail, name, detail, on, true, false, AngelSignals.Cyan, open, open,
        )
    } else {
        val sharing = rememberSharing()
        val on = sharing.open
        val name = stringResource(AngelR.string.angel_airdrop)
        val detail =
            stringResource(
                if (on) AngelR.string.angel_airdrop_everyone else AngelR.string.angel_airdrop_off
            )
        AngelTileState(
            name, detail, name, detail, on, sharing.exists, true, AngelSignals.Cyan,
            sharing::toggle, null,
        )
    }
}

/** Whether the phone lets others find it to send it files, which here goes through Bluetooth. */
@Stable
private class Sharing(private val context: Context) {
    private val adapter: BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter
    private var wanted = false

    val exists = adapter != null

    var open by mutableStateOf(false)
        private set

    private val changes =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (wanted && adapter?.state == BluetoothAdapter.STATE_ON) {
                    wanted = false
                    show(true)
                }
                look()
            }
        }

    fun start() {
        val filter =
            IntentFilter(BluetoothAdapter.ACTION_SCAN_MODE_CHANGED).apply {
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            }
        context.registerReceiver(changes, filter, Context.RECEIVER_EXPORTED)
        look()
    }

    fun stop() = context.unregisterReceiver(changes)

    fun toggle() {
        val its = adapter ?: return
        if (its.state == BluetoothAdapter.STATE_ON) {
            show(!open)
        } else {
            wanted = true
            its.enable()
        }
        look()
    }

    private fun show(visible: Boolean) {
        val its = adapter ?: return
        try {
            if (visible) its.setDiscoverableTimeout(Duration.ofMinutes(10))
            its.setScanMode(
                if (visible) BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE
                else BluetoothAdapter.SCAN_MODE_CONNECTABLE
            )
        } catch (e: RuntimeException) {
            Log.w("AngelLinks", "It cannot be seen", e)
        }
    }

    private fun look() {
        open =
            adapter?.state == BluetoothAdapter.STATE_ON &&
                adapter.scanMode == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE
    }
}

@Composable
private fun rememberSharing(): Sharing {
    val context = LocalContext.current.applicationContext
    val sharing = remember(context) { Sharing(context) }
    DisposableEffect(sharing) {
        sharing.start()
        onDispose { sharing.stop() }
    }
    return sharing
}

@Composable
private fun rememberVpn(): Boolean {
    val context = LocalContext.current.applicationContext
    var on by remember { mutableStateOf(false) }
    DisposableEffect(context) {
        val net = context.getSystemService(ConnectivityManager::class.java)
        val seen =
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    on = true
                }

                override fun onLost(network: Network) {
                    on = false
                }
            }
        val request =
            NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()
        net?.registerNetworkCallback(request, seen, Handler(Looper.getMainLooper()))
        onDispose { net?.unregisterNetworkCallback(seen) }
    }
    return on
}
