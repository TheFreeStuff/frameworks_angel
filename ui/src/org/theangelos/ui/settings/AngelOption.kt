/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.settings

import java.math.BigInteger
import java.util.TreeMap
import kotlin.random.Random
import org.json.JSONException
import org.json.JSONObject

/**
 * One thing the user can personalize. Declaring an option in [AngelOptions] is enough for it to be
 * stored, exported, shuffled and shown in Angel Studio.
 */
sealed class AngelOption<T : Any>(val key: String, val default: T) {
    /** Turns a stored value into a usable one; anything unexpected becomes the default. */
    internal abstract fun decode(raw: Any?): T

    internal abstract fun encode(value: T): Any

    abstract fun random(random: Random): T

    abstract val variants: BigInteger

    /** Whether "surprise me" may touch this option. */
    var shuffles = true
        private set

    internal fun pinned() = apply { shuffles = false }

    class Range(
        key: String,
        default: Int,
        val range: IntRange,
        val step: Int = 1,
        /** The span "surprise me" picks from, so that results stay usable. */
        private val tasteful: IntRange = range,
    ) : AngelOption<Int>(key, default) {
        override fun decode(raw: Any?) = (raw as? Number)?.toInt()?.coerceIn(range) ?: default

        override fun encode(value: Int) = snap(value)

        fun snap(value: Int) =
            (range.first + Math.round((value - range.first) / step.toFloat()) * step)
                .coerceIn(range)

        override fun random(random: Random) =
            snap(random.nextInt(tasteful.first, tasteful.last + 1))

        override val variants
            get() = BigInteger.valueOf(((range.last - range.first) / step + 1).toLong())
    }

    class Toggle(key: String, default: Boolean) : AngelOption<Boolean>(key, default) {
        override fun decode(raw: Any?) = raw as? Boolean ?: default

        override fun encode(value: Boolean) = value

        override fun random(random: Random) = random.nextBoolean()

        override val variants: BigInteger = BigInteger.TWO
    }

    class Choice<E : Enum<E>>(key: String, default: E, val entries: List<E>) :
        AngelOption<E>(key, default) {
        override fun decode(raw: Any?) = entries.firstOrNull { it.name == raw } ?: default

        override fun encode(value: E) = value.name

        override fun random(random: Random) = entries.random(random)

        override val variants
            get() = BigInteger.valueOf(entries.size.toLong())
    }

    /** Notes about things that are not known beforehand, such as the tiles each phone has. */
    class Book(key: String) : AngelOption<Map<String, String>>(key, emptyMap()) {
        override fun decode(raw: Any?): Map<String, String> {
            val text = raw as? String ?: return default
            return try {
                val json = JSONObject(text)
                json.keys().asSequence().associateWith { json.optString(it) }
            } catch (e: JSONException) {
                default
            }
        }

        // Sorted, so that equal books are equal looks.
        override fun encode(value: Map<String, String>) = JSONObject(TreeMap(value)).toString()

        override fun random(random: Random) = default

        override val variants: BigInteger = BigInteger.ONE
    }

    /** A full permutation of [entries]. */
    class Order<E : Enum<E>>(key: String, val entries: List<E>) :
        AngelOption<List<E>>(key, entries) {
        override fun decode(raw: Any?): List<E> {
            val stored =
                (raw as? String).orEmpty().split(',').mapNotNull { name ->
                    entries.firstOrNull { it.name == name }
                }
            // Entries added by an update go last.
            return (stored + entries).distinct()
        }

        override fun encode(value: List<E>) = value.joinToString(",") { it.name }

        override fun random(random: Random) = entries.shuffled(random)

        override val variants
            get() =
                (1..entries.size).fold(BigInteger.ONE) { acc, n ->
                    acc * BigInteger.valueOf(n.toLong())
                }
    }
}
