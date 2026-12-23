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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.random.Random
import org.json.JSONException
import org.json.JSONObject

/** A complete look: a value for each of [AngelOptions]. Options left alone keep their default. */
@Immutable
class AngelStyle private constructor(private val values: Map<String, Any>) {
    constructor() : this(emptyMap())

    operator fun <T : Any> get(option: AngelOption<T>): T = option.decode(values[option.key])

    fun <T : Any> with(option: AngelOption<T>, value: T) =
        AngelStyle(values + (option.key to option.encode(value)))

    /** Whether the user has chosen a value, even if it is the default one. */
    fun isSet(option: AngelOption<*>) = option.key in values

    fun reset(option: AngelOption<*>) = AngelStyle(values - option.key)

    /** Leaves [option] as it is in [base], which may not be its default. */
    fun reset(option: AngelOption<*>, base: AngelStyle): AngelStyle {
        val value = base.values[option.key] ?: return reset(option)
        return AngelStyle(values + (option.key to value))
    }

    /** Rolls the dice for [options], leaving out those that are not a matter of taste. */
    fun shuffled(
        options: List<AngelOption<*>> = AngelOptions.all,
        random: Random = Random.Default,
    ): AngelStyle =
        options.filter { it.shuffles }.fold(this) { style, option -> style.shuffle(option, random) }

    private fun <T : Any> shuffle(option: AngelOption<T>, random: Random) =
        with(option, option.random(random))

    /** The text form in which looks are stored and shared. */
    fun toJson(): String = JSONObject(values).toString()

    override fun equals(other: Any?) = other is AngelStyle && other.values == values

    override fun hashCode() = values.hashCode()

    companion object {
        /** Returns null if [text] is not a look. Unknown options are dropped. */
        fun fromJson(text: String): AngelStyle? =
            try {
                val json = JSONObject(text)
                val known = AngelOptions.all.map { it.key }.filter { json.has(it) }
                AngelStyle(known.associateWith { json.get(it) })
            } catch (e: JSONException) {
                null
            }
    }
}

object AngelSettings {
    const val KEY_STYLE = "angel_style"

    fun read(resolver: ContentResolver): AngelStyle =
        Settings.Secure.getString(resolver, KEY_STYLE)?.let(AngelStyle::fromJson) ?: AngelStyle()

    /** Requires WRITE_SECURE_SETTINGS. */
    fun write(resolver: ContentResolver, style: AngelStyle) {
        Settings.Secure.putString(resolver, KEY_STYLE, style.toJson())
    }
}

/**
 * The style of this process, kept up to date for code outside of Compose. Main thread only, except
 * for [current].
 */
object AngelStyles {
    @Volatile private var cached: AngelStyle? = null
    private val listeners = CopyOnWriteArraySet<Runnable>()

    @JvmStatic
    fun current(context: Context): AngelStyle =
        cached
            ?: synchronized(this) {
                cached
                    ?: AngelSettings.read(context.contentResolver).also {
                        cached = it
                        observe(context.contentResolver)
                    }
            }

    /** Calls [listener] on the main thread after each change, until [removeListener]. */
    @JvmStatic
    fun addListener(context: Context, listener: Runnable) {
        current(context)
        listeners += listener
    }

    @JvmStatic
    fun removeListener(listener: Runnable) {
        listeners -= listener
    }

    private fun observe(resolver: ContentResolver) {
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    val next = AngelSettings.read(resolver)
                    if (next == cached) return
                    cached = next
                    listeners.forEach(Runnable::run)
                }
            }
        resolver.registerContentObserver(
            Settings.Secure.getUriFor(AngelSettings.KEY_STYLE),
            false,
            observer,
        )
        // Catch a change made between the first read and the registration.
        Handler(Looper.getMainLooper()).post { observer.onChange(true) }
    }
}

/** The live [AngelStyle]; recomposes readers when the user changes it. */
@Composable
fun rememberAngelStyle(): State<AngelStyle> {
    val context = LocalContext.current.applicationContext ?: LocalContext.current
    val state = remember(context) { mutableStateOf(AngelStyles.current(context)) }
    DisposableEffect(context) {
        val listener = Runnable { state.value = AngelStyles.current(context) }
        AngelStyles.addListener(context, listener)
        listener.run()
        onDispose { AngelStyles.removeListener(listener) }
    }
    return state
}
