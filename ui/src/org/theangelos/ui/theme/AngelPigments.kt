/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.theme

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelStyle
import org.theangelos.ui.settings.Pigment

/** The paint box of The Angel OS, named after what painters ground five centuries ago. */
object AngelPigments {
    val Ochre = Color(0xFFC9943A)
    val Sanguine = Color(0xFFA8432F)
    val Verdigris = Color(0xFF4F8A78)
    val Lapis = Color(0xFF3B5C9A)
    val Malachite = Color(0xFF5C8244)
    val Madder = Color(0xFF9B3B5A)
    val Naples = Color(0xFFE3C454)
    val Bone = Color(0xFFD9CDA8)
    val Lisa = Color(0xFF9AA25C)
    val Umber = Color(0xFF8F6848)

    /** Dark and light inks for text and icons on top of paint. */
    val Ink = Color(0xFF16150D)
    val Chalk = Color(0xFFF6EEDA)

    private val wheel =
        listOf(Lapis, Ochre, Sanguine, Verdigris, Naples, Madder, Malachite, Umber, Lisa, Bone)

    /** A stable pigment for anything identified by a number. */
    fun pick(index: Int): Color = wheel[Math.floorMod(index, wheel.size)]
}

/** Whichever ink reads better on [background]. */
fun contentColorOn(background: Color): Color =
    if (background.luminance() > 0.2f) AngelPigments.Ink else AngelPigments.Chalk

/** The accent the user picked, before any theme is involved. */
fun AngelStyle.accentColor(context: Context, dark: Boolean): Color =
    when (this[AngelOptions.Accent]) {
        Pigment.WALLPAPER ->
            Color(
                context.getColor(
                    if (dark) android.R.color.system_accent1_300
                    else android.R.color.system_accent1_600
                )
            )
        Pigment.OCHRE -> AngelPigments.Ochre
        Pigment.SANGUINE -> AngelPigments.Sanguine
        Pigment.VERDIGRIS -> AngelPigments.Verdigris
        Pigment.LAPIS -> AngelPigments.Lapis
        Pigment.MALACHITE -> AngelPigments.Malachite
        Pigment.MADDER -> AngelPigments.Madder
        Pigment.NAPLES -> AngelPigments.Naples
        Pigment.BONE -> AngelPigments.Bone
        Pigment.LISA -> AngelPigments.Lisa
        Pigment.CUSTOM ->
            Color.hsl(
                this[AngelOptions.Hue].toFloat(),
                this[AngelOptions.Saturation] / 100f,
                0.5f,
            )
    }
