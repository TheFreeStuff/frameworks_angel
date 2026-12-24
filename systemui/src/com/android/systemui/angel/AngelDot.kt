/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.systemui.angel

import android.content.Context
import android.content.res.ColorStateList
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import com.android.systemui.privacy.PrivacyItem
import com.android.systemui.privacy.PrivacyType
import java.util.Collections
import java.util.WeakHashMap

/**
 * The dot that tells that something is listening or looking. iOS never shows words for it: a green
 * dot for the camera, an orange one for the microphone. The dot itself is always there.
 */
object AngelDot {
    private const val CAMERA = 0xFF30D158.toInt()
    private const val MICROPHONE = 0xFFFF9F0A.toInt()
    private const val PLACE = 0xFF0A84FF.toInt()

    private var color = CAMERA
    private val views: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())

    @JvmStatic
    fun isWorn(context: Context) =
        Settings.Secure.getInt(context.contentResolver, "angel_home_ios", 0) == 1

    /** Whether [items] are told by the dot alone. */
    fun takes(context: Context, items: List<PrivacyItem>): Boolean {
        if (!isWorn(context)) return false
        val types = items.map { it.privacyType }
        color =
            when {
                PrivacyType.TYPE_CAMERA in types -> CAMERA
                PrivacyType.TYPE_MICROPHONE in types -> MICROPHONE
                PrivacyType.TYPE_LOCATION in types -> PLACE
                else -> CAMERA
            }
        views.toList().forEach { view -> view.post { tint(view) } }
        return true
    }

    fun tint(view: View) {
        views.add(view)
        val dot = (view as? ViewGroup)?.getChildAt(0) as? ImageView ?: return
        dot.imageTintList = if (isWorn(view.context)) ColorStateList.valueOf(color) else null
    }
}
