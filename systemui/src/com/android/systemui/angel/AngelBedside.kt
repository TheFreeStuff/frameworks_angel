/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.RemoteException
import android.os.ServiceManager
import android.os.SystemClock
import android.provider.Settings
import android.service.dreams.DreamService
import android.service.dreams.IDreamManager
import android.util.Log
import kotlin.math.abs

/**
 * Brings StandBy when the phone, asleep and charging, is laid on its side. The system only does it
 * when the screen goes off by itself, not with the button nor afterwards.
 */
internal class AngelBedside private constructor(private val context: Context) : SensorEventListener {
    private val handler = Handler(Looper.getMainLooper())
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val power = context.getSystemService(PowerManager::class.java)
    /** The sensor says nothing while the processor sleeps. It is only held while charging. */
    private val awake =
        power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SysUI:AngelBedside").apply {
            setReferenceCounted(false)
        }
    private var watching = false
    private var lying = false
    /** They turned it off, so it has to be stood up before it comes again. */
    private var refused = false
    private var dreamEnd = 0L

    private val bring = Runnable {
        if (!lying || refused || power.isInteractive) return@Runnable
        try {
            IDreamManager.Stub.asInterface(ServiceManager.getService(DreamService.DREAM_SERVICE))
                ?.dream()
        } catch (e: RemoteException) {
            Log.w(TAG, "StandBy cannot start", e)
        }
    }

    private val events =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    // This and the next one come in any order.
                    Intent.ACTION_DREAMING_STOPPED -> {
                        dreamEnd = SystemClock.elapsedRealtime()
                        if (!power.isInteractive) refused = true
                    }
                    Intent.ACTION_SCREEN_OFF ->
                        refused = SystemClock.elapsedRealtime() - dreamEnd < JUST_NOW
                }
                arrange()
            }
        }

    private fun arrange() {
        val watch = !power.isInteractive && isWanted() && isCharging()
        if (watch == watching) return
        watching = watch
        lying = false
        handler.removeCallbacks(bring)
        if (watch) {
            val sensor = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
            awake.acquire()
            sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL, handler)
        } else {
            sensors.unregisterListener(this)
            awake.release()
        }
    }

    private fun isWanted(): Boolean {
        val resolver = context.contentResolver
        return Settings.Secure.getInt(resolver, Settings.Secure.SCREENSAVER_ENABLED, 0) == 1 &&
            Settings.Secure.getInt(resolver, Settings.Secure.SCREENSAVER_ACTIVATE_ON_SLEEP, 0) == 1 &&
            Settings.Secure.getString(resolver, Settings.Secure.SCREENSAVER_COMPONENTS) == STANDBY
    }

    private fun isCharging() =
        (context
            .registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0

    override fun onSensorChanged(event: SensorEvent) {
        val x = abs(event.values[0])
        val y = abs(event.values[1])
        val now = x > 5.5f && x > y * 1.6f
        if (now == lying) return
        lying = now
        handler.removeCallbacks(bring)
        if (now) handler.postDelayed(bring, PATIENCE) else refused = false
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}

    companion object {
        private const val TAG = "AngelBedside"
        private const val STANDBY = "org.theangelos.studio/org.theangelos.studio.StandBy"
        private const val PATIENCE = 900L
        private const val JUST_NOW = 3500L

        fun start(context: Context) {
            val bedside = AngelBedside(context)
            context.registerReceiver(
                bedside.events,
                IntentFilter(Intent.ACTION_SCREEN_OFF).apply {
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_DREAMING_STARTED)
                    addAction(Intent.ACTION_DREAMING_STOPPED)
                    addAction(Intent.ACTION_POWER_CONNECTED)
                    addAction(Intent.ACTION_POWER_DISCONNECTED)
                },
                null,
                bedside.handler,
                Context.RECEIVER_EXPORTED,
            )
        }
    }
}
