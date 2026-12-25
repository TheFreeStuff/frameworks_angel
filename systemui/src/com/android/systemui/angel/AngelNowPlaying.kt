/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext

/** Whatever is playing, for the small player of the grid. */
@Stable
internal class AngelNowPlaying(context: Context) {
    private val sessions = context.getSystemService(MediaSessionManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var controller: MediaController? = null

    var title by mutableStateOf<String?>(null)
        private set

    var artist by mutableStateOf<String?>(null)
        private set

    var cover by mutableStateOf<ImageBitmap?>(null)
        private set

    var playing by mutableStateOf(false)
        private set

    /** The app that plays, and how long the song is. */
    var owner by mutableStateOf<String?>(null)
        private set

    var length by androidx.compose.runtime.mutableLongStateOf(0L)
        private set

    private val listener =
        MediaSessionManager.OnActiveSessionsChangedListener { follow(it.orEmpty()) }

    private val callback =
        object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) = read(metadata)

            override fun onPlaybackStateChanged(state: PlaybackState?) {
                val before = playing
                playing = state?.isActive == true
                // What was cleared comes back when it is played again.
                if (playing && !before && cleared == owner) cleared = null
            }

            override fun onSessionDestroyed() = follow(emptyList())
        }

    fun start() {
        val none: ComponentName? = null
        sessions?.addOnActiveSessionsChangedListener(listener, none, handler)
        follow(sessions?.getActiveSessions(none).orEmpty())
    }

    fun stop() {
        sessions?.removeOnActiveSessionsChangedListener(listener)
        controller?.unregisterCallback(callback)
        controller = null
    }

    /** Taken away from the lock screen and from the island, though it goes on sounding. */
    val isCleared
        get() = owner != null && cleared == owner

    fun clear() {
        cleared = owner
    }

    /** Where it goes now, as players only say it when it changes. */
    fun position(): Long {
        val state = controller?.playbackState ?: return 0
        val since =
            if (state.isActive && state.lastPositionUpdateTime > 0) {
                android.os.SystemClock.elapsedRealtime() - state.lastPositionUpdateTime
            } else {
                0
            }
        val now = state.position + (since * state.playbackSpeed).toLong()
        return if (length > 0) now.coerceIn(0, length) else now.coerceAtLeast(0)
    }

    fun seek(to: Long) {
        controller?.transportControls?.seekTo(to)
    }

    /** Opens the app at whatever is playing. */
    fun launch(context: Context) {
        val its = controller ?: return
        val options =
            android.app.ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(
                    android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                )
                .toBundle()
        try {
            val session = its.sessionActivity
            if (session != null) {
                session.send(options)
                return
            }
        } catch (e: android.app.PendingIntent.CanceledException) {
            // It is opened as from the home screen.
        }
        context.packageManager.getLaunchIntentForPackage(its.packageName)?.let {
            context.startActivity(it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun previous() = controller?.transportControls?.skipToPrevious()

    fun next() = controller?.transportControls?.skipToNext()

    fun toggle() {
        val controls = controller?.transportControls ?: return
        if (playing) controls.pause() else controls.play()
    }

    /** The one that sounds, or else the one that was used last. */
    private fun follow(active: List<MediaController>) {
        controller?.unregisterCallback(callback)
        controller = active.firstOrNull { it.playbackState?.isActive == true } ?: active.firstOrNull()
        controller?.registerCallback(callback, handler)
        playing = controller?.playbackState?.isActive == true
        owner = controller?.packageName
        read(controller?.metadata)
    }

    private fun read(metadata: MediaMetadata?) {
        title = metadata?.getText(MediaMetadata.METADATA_KEY_TITLE)?.toString()
        length = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        artist = metadata?.getText(MediaMetadata.METADATA_KEY_ARTIST)?.toString()
        cover =
            (metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART))
                ?.asImageBitmap()
    }
}

/** The app whose player was cleared, for all the places that show it. */
private var cleared by mutableStateOf<String?>(null)

@Composable
internal fun rememberNowPlaying(): AngelNowPlaying {
    val context = LocalContext.current.applicationContext
    val player = remember(context) { AngelNowPlaying(context) }
    DisposableEffect(player) {
        player.start()
        onDispose { player.stop() }
    }
    return player
}
