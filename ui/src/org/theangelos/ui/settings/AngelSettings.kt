/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.settings

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** How much GPU work glass surfaces are allowed to do. */
enum class GlassTier {
    /** Translucent fill and rim light only. No blur. */
    LITE,
    /** Adds backdrop blur. */
    FROSTED,
    /** Adds edge refraction and chromatic dispersion on top of the blur. */
    LIQUID,
}

enum class AngelAccent {
    WALLPAPER,
    AZURE,
    MINT,
    CORAL,
    VIOLET,
    AMBER,
}

/** User choices that shape the whole system UI. */
data class AngelStyle(
    val tier: GlassTier = GlassTier.LITE,
    val accent: AngelAccent = AngelAccent.AZURE,
    /** 0 is square, 100 is the default roundness, 150 is the maximum. */
    val cornerPercent: Int = 100,
)

object AngelSettings {
    const val KEY_GLASS_TIER = "angel_glass_tier"
    const val KEY_ACCENT = "angel_accent"
    const val KEY_CORNERS = "angel_corner_percent"

    val CORNER_RANGE = 0..150

    fun read(resolver: ContentResolver): AngelStyle {
        val default = AngelStyle()
        fun int(key: String, def: Int) = Settings.Secure.getInt(resolver, key, def)
        return AngelStyle(
            tier = GlassTier.entries.getOrElse(int(KEY_GLASS_TIER, -1)) { default.tier },
            accent = AngelAccent.entries.getOrElse(int(KEY_ACCENT, -1)) { default.accent },
            cornerPercent = int(KEY_CORNERS, default.cornerPercent).coerceIn(CORNER_RANGE),
        )
    }

    /** Requires WRITE_SECURE_SETTINGS. */
    fun write(resolver: ContentResolver, style: AngelStyle) {
        Settings.Secure.putInt(resolver, KEY_GLASS_TIER, style.tier.ordinal)
        Settings.Secure.putInt(resolver, KEY_ACCENT, style.accent.ordinal)
        Settings.Secure.putInt(resolver, KEY_CORNERS, style.cornerPercent)
    }

    internal fun observe(context: Context, onChange: () -> Unit): ContentObserver {
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) = onChange()
            }
        for (key in listOf(KEY_GLASS_TIER, KEY_ACCENT, KEY_CORNERS)) {
            context.contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(key),
                false,
                observer,
            )
        }
        return observer
    }
}

/** The live [AngelStyle]; recomposes readers when the user changes it. */
@Composable
fun rememberAngelStyle(): State<AngelStyle> {
    val context = LocalContext.current
    val state = remember(context) { mutableStateOf(AngelSettings.read(context.contentResolver)) }
    DisposableEffect(context) {
        val refresh = { state.value = AngelSettings.read(context.contentResolver) }
        val observer = AngelSettings.observe(context, refresh)
        // Catch changes made between the first read and the registration.
        refresh()
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    return state
}
