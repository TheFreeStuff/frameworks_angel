/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.android.settingslib.notification.modes.ZenMode
import com.android.settingslib.notification.modes.ZenModesBackend
import java.util.concurrent.Executor

/**
 * The lock screens that go with a mode of the phone, as those of iOS go with a focus: one brings the
 * other, whichever is chosen first.
 */
internal object LockFocus {
    private const val TAG = "AngelLockFocus"

    /** Those there are, to choose from. */
    var modes by mutableStateOf(emptyList<ZenMode>())
        private set

    /** The lock screen there was before the mode brought its own. */
    private var resting = -1
    private var active = ""
    private var started = false

    fun start(context: Context, background: Executor) {
        if (started) return
        started = true
        val main = Handler(Looper.getMainLooper())
        val observer =
            object : ContentObserver(main) {
                override fun onChange(selfChange: Boolean) = refresh(context, background, main)
            }
        for (key in listOf(Settings.Global.ZEN_MODE, Settings.Global.ZEN_MODE_CONFIG_ETAG)) {
            context.contentResolver.registerContentObserver(Settings.Global.getUriFor(key), false, observer)
        }
        refresh(context, background, main)
    }

    private fun refresh(context: Context, background: Executor, main: Handler) =
        background.execute {
            val found =
                try {
                    ZenModesBackend.getInstance(context).modes.filter { it.isEnabled || it.isManualDnd }
                } catch (e: RuntimeException) {
                    Log.w(TAG, "The modes cannot be read", e)
                    return@execute
                }
            main.post {
                modes = found
                follow(context, background, found.filter { it.isActive }.map { it.id })
            }
        }

    private fun follow(context: Context, background: Executor, on: List<String>) {
        val looks = LockLooks.all
        val wanted = looks.indexOfFirst { it.focus.isNotEmpty() && it.focus in on }
        val next = looks.getOrNull(wanted)?.focus.orEmpty()
        if (next == active) return
        val was = active
        active = next
        val now = LockLooks.index
        val to =
            if (wanted >= 0) {
                if (was.isEmpty() && looks.getOrNull(now)?.focus.isNullOrEmpty()) resting = now
                wanted
            } else if (looks.getOrNull(now)?.focus == was && resting in looks.indices) {
                resting
            } else {
                return
            }
        if (to == now) return
        LockLooks.wear(context, to)
        val look = LockLooks.current
        background.execute { LockPapers.hang(context, look) }
    }

    /** The user has put on [look] by hand, so its mode comes with it and the last one goes. */
    fun chosen(context: Context, background: Executor, look: LockLook) {
        val was = active
        if (look.focus == was) return
        active = look.focus
        val known = modes
        background.execute {
            val backend = ZenModesBackend.getInstance(context)
            try {
                known.firstOrNull { it.id == was && it.isActive }?.let(backend::deactivateMode)
                known.firstOrNull { it.id == look.focus && !it.isActive }?.let {
                    if (it.isManualInvocationAllowed || it.isManualDnd) backend.activateMode(it, null)
                }
            } catch (e: RuntimeException) {
                Log.w(TAG, "The mode cannot be changed", e)
            }
        }
    }
}
