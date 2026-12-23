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

    private val listener =
        MediaSessionManager.OnActiveSessionsChangedListener { follow(it.orEmpty()) }

    private val callback =
        object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) = read(metadata)

            override fun onPlaybackStateChanged(state: PlaybackState?) {
                playing = state?.isActive == true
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
        read(controller?.metadata)
    }

    private fun read(metadata: MediaMetadata?) {
        title = metadata?.getText(MediaMetadata.METADATA_KEY_TITLE)?.toString()
        artist = metadata?.getText(MediaMetadata.METADATA_KEY_ARTIST)?.toString()
        cover =
            (metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART))
                ?.asImageBitmap()
    }
}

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
