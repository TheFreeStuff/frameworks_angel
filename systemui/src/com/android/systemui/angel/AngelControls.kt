/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A piece of the control centre, in cells. One without width was taken away by the user. */
internal data class Module(val id: String, val x: Int, val y: Int, val w: Int, val h: Int) {
    val isGone
        get() = w == 0

    fun touches(other: Module) =
        x < other.x + other.w && other.x < x + w && y < other.y + other.h && other.y < y + h
}

internal data class Span(val w: Int, val h: Int)

/**
 * Where everything is on the first page of the control centre. Any piece can be anywhere and there
 * may be holes, so what is kept is the place of each one and not an order.
 */
internal object AngelControls {
    const val COLUMNS = 4
    const val LINKS = "@links"
    const val PLAYER = "@player"
    const val BRIGHTNESS = "@brightness"
    const val VOLUME = "@volume"
    val OWN = listOf(LINKS, PLAYER, BRIGHTNESS, VOLUME)
    private const val KEY = "angel_controls"

    var modules by mutableStateOf(emptyList<Module>())
        private set

    /** Survives a visit to the gallery, which takes the place of the grid. */
    var arranging by mutableStateOf(false)

    private var loaded = false

    fun spans(id: String): List<Span> =
        when (id) {
            LINKS -> listOf(Span(2, 2), Span(4, 3), Span(4, 6))
            PLAYER -> listOf(Span(2, 2), Span(4, 2), Span(4, 4))
            BRIGHTNESS,
            VOLUME -> listOf(Span(1, 2), Span(1, 3), Span(1, 4))
            else -> listOf(Span(1, 1), Span(2, 1), Span(2, 2))
        }

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val text = Settings.Secure.getString(context.contentResolver, KEY)
        modules =
            text
                ?.split(';')
                ?.mapNotNull { part ->
                    // The name of a tile of an app has slashes and dots, but never this.
                    val at = part.split('|')
                    val n = at.drop(1).mapNotNull { it.toIntOrNull() }
                    if (n.size != 4) return@mapNotNull null
                    val module = Module(at[0], n[0], n[1], n[2], n[3])
                    module.takeIf {
                        it.isGone ||
                            it.x >= 0 && it.y in 0..MAX_ROW && it.x + it.w <= COLUMNS &&
                                Span(it.w, it.h) in spans(it.id)
                    }
                }
                ?.takeIf { it.isNotEmpty() } ?: DEFAULT
    }

    fun save(context: Context, next: List<Module>) {
        modules = next
        Settings.Secure.putString(
            context.contentResolver,
            KEY,
            next.joinToString(";") { "${it.id}|${it.x}|${it.y}|${it.w}|${it.h}" },
        )
    }

    /** What to show of [tiles]. Those nobody has placed yet go to the first hole. */
    fun shown(tiles: List<String>, links: List<String>): List<Module> {
        val there = modules.filter { !it.isGone && (it.id in OWN || it.id in tiles) }
        var all = there
        for (id in tiles) {
            if (id !in links && modules.none { it.id == id }) all = all + hole(all, id, Span(1, 1))
        }
        return all
    }

    /** Keeps [shown] without forgetting what is not there now, like the tile of a paused app. */
    fun keep(context: Context, shown: List<Module>) {
        val ids = shown.map { it.id }
        save(context, shown + modules.filter { it.id !in ids })
    }

    fun remove(context: Context, shown: List<Module>, id: String) =
        keep(context, shown.map { if (it.id == id) Module(id, 0, 0, 0, 0) else it })

    fun add(context: Context, id: String, span: Span? = null) {
        val rest = modules.filter { it.id != id }
        save(context, rest + hole(rest.filterNot { it.isGone }, id, span ?: spans(id).first()))
    }

    /** Puts [module] where it says. Whatever was there looks for the closest hole after it. */
    fun place(all: List<Module>, module: Module): List<Module> {
        val put =
            module.copy(
                x = module.x.coerceIn(0, COLUMNS - module.w),
                y = module.y.coerceIn(0, MAX_ROW),
            )
        val (hit, free) = all.filter { it.id != module.id }.partition { it.touches(put) }
        var next = free + put
        for (moved in hit.sortedWith(compareBy({ it.y }, { it.x }))) {
            next = next + hole(next, moved.id, Span(moved.w, moved.h), moved.y)
        }
        return next
    }

    private fun hole(all: List<Module>, id: String, span: Span, from: Int = 0): Module {
        var y = from
        while (true) {
            for (x in 0..COLUMNS - span.w) {
                val module = Module(id, x, y, span.w, span.h)
                if (all.none { it.touches(module) }) return module
            }
            y++
        }
    }

    private const val MAX_ROW = 40

    private val DEFAULT =
        listOf(
            Module(LINKS, 0, 0, 2, 2),
            Module(PLAYER, 2, 0, 2, 2),
            Module("rotation", 0, 2, 1, 1),
            Module("dnd", 0, 3, 2, 1),
            Module("modes_dnd", 0, 3, 2, 1),
            Module(BRIGHTNESS, 2, 2, 1, 2),
            Module(VOLUME, 3, 2, 1, 2),
        )
}
