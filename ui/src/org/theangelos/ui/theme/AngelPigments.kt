/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.theme

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelStyle
import org.theangelos.ui.settings.PartInk
import org.theangelos.ui.settings.Pigment
import org.theangelos.ui.settings.TilePalette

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

    /** The pigment of a Quick Settings tile, by its spec. */
    fun ofTile(spec: String): Color =
        when (spec) {
            "wifi",
            "internet" -> Lapis
            "bt" -> Verdigris
            "cell" -> Malachite
            "airplane" -> Ochre
            "hotspot" -> Lisa
            "flashlight" -> Naples
            "dnd",
            "modes_dnd" -> Madder
            "battery",
            "saver" -> Malachite
            "location" -> Sanguine
            "night" -> Umber
            "screenrecord" -> Sanguine
            "rotation" -> Bone
            "cast" -> Lapis
            "alarm" -> Ochre
            // Other tiles, including those of apps, get a stable pigment of their own.
            else -> pick(spec.hashCode())
        }
}

/** Bright colors that tell the state of a control at a glance. */
object AngelSignals {
    val Blue = Color(0xFF0A84FF)
    val Green = Color(0xFF34C759)
    val Sky = Color(0xFF0091FF)
    val Cyan = Color(0xFF3CD3FE)
    val Lime = Color(0xFF30D158)
    val Orange = Color(0xFFFF9500)
    val Red = Color(0xFFFF4245)
    val Yellow = Color(0xFFFFD600)
    val Indigo = Color(0xFF6D7CFF)
    val Teal = Color(0xFF30B0C7)
    val Graphite = Color(0xFF8E8E93)

    fun ofTile(spec: String): Color =
        when (spec) {
            "airplane",
            "alarm",
            "caffeine" -> Orange
            "wifi",
            "internet",
            "bt" -> Sky
            "cell",
            "hotspot" -> Lime
            "dnd",
            "modes_dnd" -> Indigo
            "dark" -> Color.Black
            "rotation",
            "screenrecord",
            "mictoggle",
            "cameratoggle" -> Red
            "battery",
            "saver",
            "night" -> Yellow
            "nfc",
            "sync" -> Teal
            else -> Blue
        }
}

/** The color a tile has of its own, in the palette the user picked. */
@Composable
fun tilePigment(spec: String): Color =
    if (AngelTheme.style[AngelOptions.TileColors] == TilePalette.SIGNAL) AngelSignals.ofTile(spec)
    else AngelPigments.ofTile(spec)

/** Null for the one that has no color of its own. */
val PartInk.color: Color?
    get() =
        when (this) {
            PartInk.OWN -> null
            PartInk.OCHRE -> AngelPigments.Ochre
            PartInk.SANGUINE -> AngelPigments.Sanguine
            PartInk.VERDIGRIS -> AngelPigments.Verdigris
            PartInk.LAPIS -> AngelPigments.Lapis
            PartInk.MALACHITE -> AngelPigments.Malachite
            PartInk.MADDER -> AngelPigments.Madder
            PartInk.NAPLES -> AngelPigments.Naples
            PartInk.BONE -> AngelPigments.Bone
            PartInk.LISA -> AngelPigments.Lisa
            PartInk.UMBER -> AngelPigments.Umber
        }

/** Whichever ink reads better on [background]. */
fun contentColorOn(background: Color, crystal: Boolean = false): Color =
    when {
        crystal -> if (background.luminance() > 0.6f) Color.Black else Color.White
        background.luminance() > 0.2f -> AngelPigments.Ink
        else -> AngelPigments.Chalk
    }

/** The color of a control whose own pigment is [own], in the palette the user picked. */
@Composable
fun controlPigment(own: Color): Color {
    val accent = AngelTheme.colors.accent
    return when (AngelTheme.style[AngelOptions.TileColors]) {
        TilePalette.ACCENT -> accent
        TilePalette.COLORFUL,
        TilePalette.SIGNAL -> own
        TilePalette.HARMONY -> remember(own, accent) { own.drawnTowards(accent) }
    }
}

/** The same, unless the user chose an [ink] for this very control. */
@Composable
fun controlPigment(own: Color, ink: PartInk): Color = ink.color ?: controlPigment(own)

/** Stays on its side of [accent], but close to it on the wheel and not much lighter or darker. */
private fun Color.drawnTowards(accent: Color): Color {
    val from = FloatArray(3).also { android.graphics.Color.colorToHSV(toArgb(), it) }
    val to = FloatArray(3).also { android.graphics.Color.colorToHSV(accent.toArgb(), it) }
    // A gray has no hue to lean on.
    if (to[1] < 0.08f) return Color.hsv(to[0], to[1], from[2])
    val turn = (from[0] - to[0] + 540f) % 360f - 180f
    val hue = (to[0] + turn * 0.22f + 360f) % 360f
    val light = from[2] * 0.4f + to[2] * 0.6f
    return Color.hsv(hue, (from[1] + to[1]) / 2, light)
}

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
