/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.telephony.SignalStrength
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.theangelos.ui.R as AngelR
import org.theangelos.ui.components.AngelGlyph
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.theme.AngelSignals

/** The line over the grid: the network on the left, and what is on and the battery on the right. */
@Composable
internal fun AngelStatusLine(
    modifier: Modifier,
    left: () -> Float = { 1f },
    right: () -> Float = { 1f },
    /** How far both sides still are from their places, from 1 to 0. */
    slide: () -> Float = { 0f },
) {
    val status = rememberPhoneStatus()
    val ink = Color.White
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).graphicsLayer {
                alpha = left()
                translationX = (slide() * 30f).dp.toPx()
            },
            Arrangement.spacedBy(5.dp),
            Alignment.CenterVertically,
        ) {
            if (status.flying) {
                AngelGlyph(AngelR.drawable.angel_glyph_airplane, ink, Modifier.size(18.dp))
            } else {
                Bars(status.bars, ink)
                if (status.carrier.isNotEmpty()) {
                    AngelText(
                        status.carrier,
                        Modifier.weight(1f, fill = false),
                        color = ink,
                        size = 16.sp,
                        weight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
            if (status.wifi) AngelGlyph(AngelR.drawable.angel_glyph_wifi, ink, Modifier.size(20.dp))
        }
        Row(
            Modifier.graphicsLayer {
                alpha = right()
                translationX = (slide() * 18f).dp.toPx()
            },
            Arrangement.spacedBy(5.dp),
            Alignment.CenterVertically,
        ) {
            if (status.alarm) Alarm(ink)
            if (status.locked) {
                AngelGlyph(AngelR.drawable.angel_glyph_rotation, ink, Modifier.size(17.dp))
            }
            AngelText(
                "${status.battery}%",
                color = ink,
                size = 16.sp,
                weight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Battery(status, ink)
        }
    }
}

@Composable
private fun Bars(level: Int, ink: Color) {
    Canvas(Modifier.size(18.dp, 12.dp)) {
        val wide = 3.2f.dp.toPx()
        val step = (size.width - wide) / 3
        for (bar in 0..3) {
            val tall = size.height * (0.36f + 0.64f * bar / 3)
            drawRoundRect(
                ink.copy(alpha = if (bar < level) 1f else 0.35f),
                Offset(step * bar, size.height - tall),
                Size(wide, tall),
                CornerRadius(1.dp.toPx()),
            )
        }
    }
}

@Composable
private fun Battery(status: PhoneStatus, ink: Color) {
    Canvas(Modifier.size(28.dp, 14.dp)) {
        val body = Size(25.5f.dp.toPx(), size.height)
        val corner = CornerRadius(4.4f.dp.toPx())
        val paint =
            when {
                status.charging -> AngelSignals.Green
                status.saving -> AngelSignals.Yellow
                status.battery <= 20 -> AngelSignals.Red
                else -> ink
            }
        drawRoundRect(ink.copy(alpha = 0.38f), size = body, cornerRadius = corner)
        clipRect(right = body.width * status.battery / 100f) {
            drawRoundRect(paint, size = body, cornerRadius = corner)
        }
        // The pole, half of a circle.
        clipRect(left = body.width + 1.dp.toPx()) {
            drawCircle(
                ink.copy(alpha = if (status.battery >= 100) 1f else 0.45f),
                2.4f.dp.toPx(),
                Offset(body.width + 0.4f.dp.toPx(), size.height / 2),
            )
        }
        if (status.charging) {
            val u = size.height / 14
            val x = body.width / 2
            drawPath(
                Path().apply {
                    moveTo(x + 1.6f * u, 2 * u)
                    lineTo(x - 3.6f * u, 7.9f * u)
                    lineTo(x - 0.4f * u, 7.9f * u)
                    lineTo(x - 1.6f * u, 12 * u)
                    lineTo(x + 3.6f * u, 6.1f * u)
                    lineTo(x + 0.4f * u, 6.1f * u)
                    close()
                },
                ink,
            )
        }
    }
}

@Composable
private fun Alarm(ink: Color) {
    Canvas(Modifier.size(14.dp)) {
        val u = size.width / 14
        val line = Stroke(1.6f * u, cap = StrokeCap.Round)
        drawCircle(ink, 5 * u, Offset(7 * u, 7.8f * u), style = line)
        drawLine(ink, Offset(7 * u, 5.2f * u), Offset(7 * u, 8 * u), 1.4f * u, StrokeCap.Round)
        drawLine(ink, Offset(7 * u, 8 * u), Offset(8.8f * u, 9 * u), 1.4f * u, StrokeCap.Round)
        drawLine(ink, Offset(1.2f * u, 3.4f * u), Offset(3.4f * u, 1.4f * u), 1.6f * u, StrokeCap.Round)
        drawLine(ink, Offset(12.8f * u, 3.4f * u), Offset(10.6f * u, 1.4f * u), 1.6f * u, StrokeCap.Round)
    }
}

@Stable
private class PhoneStatus(private val context: Context) {
    var bars by mutableIntStateOf(0)
    var carrier by mutableStateOf("")
    var wifi by mutableStateOf(false)
    var flying by mutableStateOf(false)
    var alarm by mutableStateOf(false)
    var locked by mutableStateOf(false)
    var battery by mutableIntStateOf(100)
    var charging by mutableStateOf(false)
    var saving by mutableStateOf(false)

    private val phone = context.getSystemService(TelephonyManager::class.java)
    private val net = context.getSystemService(ConnectivityManager::class.java)
    private val main = Handler(Looper.getMainLooper())

    private val signal =
        object : TelephonyCallback(), TelephonyCallback.SignalStrengthsListener {
            override fun onSignalStrengthsChanged(strength: SignalStrength) {
                bars = strength.level
            }
        }

    private val network =
        object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, now: NetworkCapabilities) {
                main.post { wifi = now.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) }
            }

            override fun onLost(network: Network) {
                main.post { wifi = false }
            }
        }

    private val changes =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_BATTERY_CHANGED) read(intent) else look()
            }
        }

    private val turning =
        object : ContentObserver(main) {
            override fun onChange(self: Boolean) = look()
        }

    fun start() {
        val filter =
            IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply {
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
                addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
                addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
                addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            }
        context.registerReceiver(changes, filter, Context.RECEIVER_EXPORTED)?.let(::read)
        context.contentResolver.registerContentObserver(
            Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION),
            false,
            turning,
        )
        net?.registerDefaultNetworkCallback(network)
        phone?.registerTelephonyCallback(context.mainExecutor, signal)
        look()
    }

    fun stop() {
        context.unregisterReceiver(changes)
        context.contentResolver.unregisterContentObserver(turning)
        net?.unregisterNetworkCallback(network)
        phone?.unregisterTelephonyCallback(signal)
    }

    private fun look() {
        val resolver = context.contentResolver
        carrier = phone?.networkOperatorName.orEmpty()
        bars = phone?.signalStrength?.level ?: 0
        flying = Settings.Global.getInt(resolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
        locked = Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 0
        alarm = context.getSystemService(AlarmManager::class.java)?.nextAlarmClock != null
        saving = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
    }

    private fun read(intent: Intent) {
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        battery = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / scale
        charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    }
}

@Composable
private fun rememberPhoneStatus(): PhoneStatus {
    val context = LocalContext.current.applicationContext
    val status = remember(context) { PhoneStatus(context) }
    DisposableEffect(status) {
        status.start()
        onDispose { status.stop() }
    }
    return status
}
