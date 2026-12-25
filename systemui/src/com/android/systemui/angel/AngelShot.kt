/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.app.ActivityManager
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import android.os.UserHandle
import android.provider.Settings
import android.util.Log
import com.android.internal.app.AngelDialog
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** A screenshot opens as soon as it is taken, before it has been written, instead of going to a corner. */
object AngelShot {
    private const val TAG = "AngelShot"
    private const val STUDIO = "org.theangelos.studio"
    private val EDITOR = ComponentName(STUDIO, "$STUDIO.ShotActivity")

    /** Who opens the picture that is in the corner, or null for the one of Android. */
    @JvmStatic
    fun editor(context: Context): ComponentName? = if (AngelDialog.isOn(context)) EDITOR else null

    /** Returns the one that has to know where it is left, or null when it goes to the corner. */
    @JvmStatic
    fun open(context: Context, picture: Bitmap, user: UserHandle): Shown? {
        if (!AngelDialog.isOn(context)) return null
        if (Settings.Secure.getInt(context.contentResolver, "angel_shot_full", 1) == 0) return null
        if (user.identifier != ActivityManager.getCurrentUser()) return null
        // What is seen behind the lock does not open anything.
        if (context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false) return null
        val shown = Shown(context, picture)
        val intent =
            Intent()
                .setComponent(EDITOR)
                .putExtras(Bundle().apply { putBinder("angel_picture", shown) })
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
        return try {
            context.startActivityAsUser(intent, user)
            shown
        } catch (e: RuntimeException) {
            Log.w(TAG, "It can't be opened", e)
            null
        }
    }

    /** Gives the picture, and where it is once that is known. */
    class Shown(private val context: Context, private val picture: Bitmap) : Binder() {
        private val written = CountDownLatch(1)
        private var place: Uri? = null

        fun leftAt(uri: Uri?) {
            if (uri != null) {
                context.grantUriPermission(
                    STUDIO,
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            place = uri
            written.countDown()
        }

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            when (code) {
                IBinder.FIRST_CALL_TRANSACTION -> {
                    val plain =
                        if (picture.config == Bitmap.Config.HARDWARE) {
                            picture.copy(Bitmap.Config.ARGB_8888, false)
                        } else {
                            picture
                        }
                    plain.writeToParcel(reply ?: return false, 0)
                }
                IBinder.FIRST_CALL_TRANSACTION + 1 -> {
                    written.await(8, TimeUnit.SECONDS)
                    reply?.writeString(place?.toString())
                }
                else -> return super.onTransact(code, data, reply, flags)
            }
            return true
        }
    }
}
