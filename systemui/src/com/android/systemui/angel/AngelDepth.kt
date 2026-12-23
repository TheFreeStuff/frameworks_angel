/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.app.WallpaperManager
import android.content.Context
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlendMode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemProperties
import android.provider.Settings
import android.util.Log
import android.view.View
import android.view.ViewTreeObserver
import com.android.systemui.Dependency
import com.android.systemui.plugins.statusbar.StatusBarStateController
import java.io.File
import java.io.IOException
import java.util.WeakHashMap
import java.util.concurrent.Executors
import kotlin.math.max
import kotlinx.coroutines.DisposableHandle
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelStyles

/**
 * Hides the large clock where the figure of the wallpaper is, as if it stood behind.
 *
 * Nothing is drawn on top of the wallpaper. The clock is what gets cut, so the veil of the lock
 * screen and the way the wallpaper fades keep working by themselves.
 *
 * Only paintings that come with the outline of their figure can do this. Angel Studio notes which
 * one it hung, together with the number Android gave to that wallpaper. If the user hangs anything
 * else later, the numbers stop matching and the clock is left alone.
 */
object AngelDepth {
    private const val KEY = "angel_depth"
    private const val OUTLINES = "/product/media/angel/depth"
    private const val USER = "user"
    private val FIGURE = Uri.parse("content://org.theangelos.studio.figure")

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val roots = mutableSetOf<View>()
    private var observing = false
    private var name: String? = null
    private var outline: Bitmap? = null

    /** Cuts the views that [clock] returns, which are inside [root], until it is disposed. */
    @JvmStatic
    fun attach(root: View, clock: () -> List<View>): DisposableHandle {
        observe(root.context.applicationContext ?: root.context)
        val cutter = Cutter(root, clock)
        val watcher =
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(view: View) {
                    view.viewTreeObserver.addOnPreDrawListener(cutter)
                }

                override fun onViewDetachedFromWindow(view: View) {
                    view.viewTreeObserver.removeOnPreDrawListener(cutter)
                }
            }
        roots += root
        root.addOnAttachStateChangeListener(watcher)
        if (root.isAttachedToWindow) watcher.onViewAttachedToWindow(root)
        return DisposableHandle {
            roots -= root
            root.removeOnAttachStateChangeListener(watcher)
            watcher.onViewDetachedFromWindow(root)
            cutter.release()
        }
    }

    private fun observe(context: Context) {
        if (observing) return
        observing = true
        val refresh = Runnable { refresh(context) }
        AngelStyles.addListener(context, refresh)
        context.contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(KEY),
            false,
            object : ContentObserver(main) {
                override fun onChange(selfChange: Boolean) = refresh.run()
            },
        )
        context
            .getSystemService(WallpaperManager::class.java)
            ?.addOnColorsChangedListener({ _, _ -> refresh.run() }, main)
        refresh.run()
    }

    private fun refresh(context: Context) {
        val wanted = AngelStyles.current(context)[AngelOptions.LockDepth]
        worker.execute {
            val next = if (wanted) figure(context) else null
            main.post {
                if (next == name) return@post
                name = next
                outline = null
                worker.execute {
                    val bitmap = next?.let { load(context, it) }
                    main.post {
                        // Another change may have arrived in the meantime.
                        if (next == name) outline = bitmap
                        roots.forEach(View::invalidate)
                    }
                }
            }
        }
    }

    private fun load(context: Context, name: String): Bitmap? =
        if (name.endsWith(":$USER")) {
            try {
                context.contentResolver.openInputStream(FIGURE)?.use(BitmapFactory::decodeStream)
            } catch (e: IOException) {
                Log.w("AngelDepth", "The figure of the user is missing", e)
                null
            }
        } else {
            BitmapFactory.decodeFile("$OUTLINES/$name.webp")
        }

    /** The painting on the lock screen, or null if it is not one of those with an outline. */
    private fun figure(context: Context): String? {
        val manager = context.getSystemService(WallpaperManager::class.java) ?: return null
        val lock = manager.getWallpaperId(WallpaperManager.FLAG_LOCK)
        val id = if (lock >= 0) lock else manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM)
        val note = Settings.Secure.getString(context.contentResolver, KEY)
        if (note != null && note.substringBefore(':') == id.toString()) {
            val name = note.substringAfter(':')
            // The number tells apart the figures the user draws, which are all in the same place.
            return if (name == USER) note else name.takeIf { it.matches(Regex("[a-z_]+")) }
        }
        if (lock >= 0) return null
        // A live wallpaper has no file either, and only Angel Studio knows which figure is in it.
        if (manager.wallpaperInfo != null) return null
        // Nobody has hung anything yet, so it is the painting the system came with.
        val file = manager.getWallpaperFile(WallpaperManager.FLAG_SYSTEM)
        file?.close()
        if (file != null) return null
        val path = SystemProperties.get("ro.config.wallpaper")
        return File(path).nameWithoutExtension.takeIf { it.isNotEmpty() }
    }

    private class Cutter(private val root: View, private val clock: () -> List<View>) :
        ViewTreeObserver.OnPreDrawListener {
        /** Where the painting was, in the coordinates of each view, when it was last cut. */
        private val cuts = WeakHashMap<View, RectF>()
        private val zoom =
            root.resources.getFloat(com.android.internal.R.dimen.config_wallpaperMaxScale)
        private val status = Dependency.get(StatusBarStateController::class.java)
        private val place = IntArray(2)

        override fun onPreDraw(): Boolean {
            val outline = outline
            // On the ambient display there is no painting to stand behind.
            val figure = outline?.takeUnless { status.isDozing }
            for (view in clock()) {
                if (figure == null || view.width == 0) heal(view) else cut(view, figure)
            }
            return true
        }

        private fun cut(view: View, outline: Bitmap) {
            // As Android places it: covering the screen from its center.
            val scale =
                zoom *
                    max(
                        root.width / outline.width.toFloat(),
                        root.height / outline.height.toFloat(),
                    )
            val width = outline.width * scale
            val height = outline.height * scale
            view.getLocationInWindow(place)
            val scaleX = view.scaleX.takeIf { it > 0 } ?: return
            val scaleY = view.scaleY.takeIf { it > 0 } ?: return
            val left = ((root.width - width) / 2 - place[0]) / scaleX
            val top = ((root.height - height) / 2 - place[1]) / scaleY
            val target = RectF(left, top, left + width / scaleX, top + height / scaleY)
            if (cuts[view] == target) return
            cuts[view] = target
            view.setRenderEffect(
                RenderEffect.createBlendModeEffect(
                    RenderEffect.createOffsetEffect(0f, 0f),
                    RenderEffect.createBitmapEffect(
                        outline,
                        Rect(0, 0, outline.width, outline.height),
                        Rect().also(target::round),
                    ),
                    BlendMode.DST_OUT,
                )
            )
        }

        private fun heal(view: View) {
            if (cuts.remove(view) != null) view.setRenderEffect(null)
        }

        fun release() = cuts.keys.toList().forEach(::heal)
    }
}
