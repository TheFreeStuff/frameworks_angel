/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.settings

/** What the user wants for one tile only. A null [form] follows the other tiles. */
data class TileTouch(val ink: PartInk = PartInk.OWN, val form: TileShape? = null)

fun AngelStyle.touchOf(spec: String): TileTouch {
    val note = this[AngelOptions.TileTouches][spec] ?: return TileTouch()
    val ink = note.substringBefore('/')
    val form = note.substringAfter('/', "")
    return TileTouch(
        PartInk.entries.firstOrNull { it.name == ink } ?: PartInk.OWN,
        TileShape.entries.firstOrNull { it.name == form },
    )
}

fun AngelStyle.withTouch(spec: String, touch: TileTouch): AngelStyle {
    val book = this[AngelOptions.TileTouches]
    val next =
        if (touch == TileTouch()) book - spec
        else book + (spec to "${touch.ink.name}/${touch.form?.name.orEmpty()}")
    return if (next.isEmpty()) reset(AngelOptions.TileTouches)
    else with(AngelOptions.TileTouches, next)
}
