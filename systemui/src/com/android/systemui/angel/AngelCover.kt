/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.MediaStore
import android.provider.Settings
import android.service.notification.NotificationStats
import android.util.Log
import android.view.IWindowManager
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.WindowManagerGlobal
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.window.ScreenCapture
import android.window.ScreenCaptureInternal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.core.graphics.drawable.toBitmap
import com.android.systemui.CoreStartable
import com.android.systemui.biometrics.AuthController
import com.android.systemui.camera.CameraGestureHelper
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.dagger.qualifiers.Background
import com.android.systemui.keyguard.KeyguardUnlockAnimationController
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.plugins.statusbar.StatusBarStateController
import com.android.systemui.res.R
import com.android.systemui.settings.UserTracker
import com.android.systemui.shade.NotificationShadeWindowView
import com.android.systemui.shade.data.repository.ShadeRepository
import com.android.systemui.statusbar.NotificationShadeWindowController
import com.android.systemui.statusbar.CommandQueue
import com.android.systemui.statusbar.StatusBarState
import com.android.systemui.statusbar.notification.NotificationActivityStarter
import com.android.systemui.statusbar.notification.collection.GroupEntry
import com.android.systemui.statusbar.notification.collection.NotifCollection
import com.android.systemui.statusbar.notification.collection.NotifPipeline
import com.android.systemui.statusbar.notification.collection.NotificationEntry
import com.android.systemui.statusbar.notification.collection.PipelineEntry
import com.android.systemui.statusbar.notification.collection.notifcollection.DismissedByUserStats
import com.android.systemui.statusbar.notification.collection.render.NotificationVisibilityProvider
import com.android.systemui.statusbar.notification.headsup.HeadsUpManager
import com.android.systemui.statusbar.policy.FlashlightController
import com.android.systemui.statusbar.policy.KeyguardStateController
import dagger.Lazy
import java.util.concurrent.Executor
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.exp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelStyles

/** A notification, reduced to what its card shows. */
internal class CoverNotice(
    val entry: NotificationEntry,
    val app: String,
    val title: CharSequence,
    val text: CharSequence,
    val time: Long,
    val icon: ImageBitmap?,
    val person: ImageBitmap?,
    val picture: ImageBitmap?,
    val fresh: Boolean,
    val actions: List<String>,
    /** Whether somebody is calling right now. */
    val isRinging: Boolean = false,
) {
    val key: String
        get() = entry.key

    val owner: String
        get() = entry.sbn.packageName
}

/**
 * The cover of iOS: one sheet with the date, the clock, the notifications and two buttons that is
 * both the lock screen and what comes down from the top when the phone is in use. It takes the place
 * of the shade and of the lock screen of the system, which go on working underneath, unseen.
 */
@SysUISingleton
class AngelCover
@Inject
constructor(
    private val window: NotificationShadeWindowView,
    private val pipeline: NotifPipeline,
    private val collection: Lazy<NotifCollection>,
    private val visibility: Lazy<NotificationVisibilityProvider>,
    private val opener: Lazy<NotificationActivityStarter>,
    private val activityStarter: ActivityStarter,
    private val camera: Lazy<CameraGestureHelper>,
    private val flashlight: FlashlightController,
    private val keyguard: KeyguardStateController,
    private val state: StatusBarStateController,
    private val shade: ShadeRepository,
    private val auth: AuthController,
    private val users: UserTracker,
    private val unlockAnimation: Lazy<KeyguardUnlockAnimationController>,
    private val windowManager: IWindowManager,
    private val headsUp: HeadsUpManager,
    private val shadeWindow: Lazy<NotificationShadeWindowController>,
    private val commands: CommandQueue,
    @Application private val scope: CoroutineScope,
    @Background private val background: Executor,
) : CoreStartable {
    private val context: Context = window.context
    private val handler = Handler(Looper.getMainLooper())
    private val icons = HashMap<String, ImageBitmap?>()

    internal var notices by mutableStateOf<List<CoverNotice>>(emptyList())
        private set

    internal var wallpaper by mutableStateOf<CoverWallpaper?>(null)
        private set

    internal var isLock by mutableStateOf(false)
        private set

    internal var isUnlocked by mutableStateOf(false)
        private set

    internal var isShown by mutableStateOf(false)
        private set

    internal var torch by mutableStateOf(false)
        private set

    internal class Sensor(val x: Float, val y: Float, val radius: Float)

    /** The fingerprint reader under the screen, if it is in use. */
    internal var sensor by mutableStateOf<Sensor?>(null)
        private set

    internal fun isOnSensor(x: Float, y: Float): Boolean {
        val it = sensor ?: return false
        return isLock && !isUnlocked && kotlin.math.hypot(x - it.x, y - it.y) < it.radius
    }

    /** Grows each time the cover appears, for whatever has to start again. */
    internal var visit by mutableIntStateOf(0)
        private set

    /** Whether the cover of what sounds fills the screen, which is remembered until it is touched. */
    internal var showsArt by mutableStateOf(false)
    internal var art by mutableStateOf<CoverWallpaper?>(null)

    /** How much of the wallpaper it hides now. */
    internal var artShade: () -> Float = { 0f }

    /** Where the sheet is, for the glass to know what it has behind. */
    internal var slide by mutableFloatStateOf(0f)
        private set

    private var enabled = false

    internal val isEnabled
        get() = enabled

    private var fraction = 0f
    private var controls = 0f
    private var doze = 0f
    private var leaving: ValueAnimator? = null
    private var settling: ValueAnimator? = null
    private var homeBar = true
    private var carried = false
    private var barless = false
    private var arrived = false
    private var closing = false
    private var flown = false
    private var pictures = 0

    /** What was on the screen when the cover began to come down. */
    private var behind by mutableStateOf<CoverBehind?>(null)

    /** How much of what is behind is already the wallpaper. */
    private var veil by mutableFloatStateOf(0f)
    private var lastUnlock = System.currentTimeMillis()

    private val pane = AngelPane(context)
    private val face = FaceView(context)
    private val banner by lazy { AngelBanner(this, headsUp, window) }
    private val root: View? by lazy { window.findViewById(R.id.keyguard_root_view) }
    private val header: View? by lazy { window.findViewById(R.id.split_shade_status_bar) }
    private val stack: View? by lazy { window.findViewById(R.id.shared_notification_container) }

    /** Whether the shade, if it opens now, is the cover. */
    val takesShade: Boolean
        get() = enabled && !isLock && !AngelPanel.hidesNotices

    /** Nothing of the shade is on the screen. */
    val isAway: Boolean
        get() = fraction == 0f

    val isUp: Boolean
        get() = enabled && isShown

    override fun start() {
        AngelVolume.follow(context.applicationContext, background)
        AngelPanel.cover = this
        AngelPanel.addBar { hidden ->
            barless = hidden
            showHomeBar()
        }
        LockLooks.load(context)
        LockFocus.start(context, background)
        AngelLockEditor.listen(context, background)
        AngelBedside.start(context)
        val scrim = window.findViewById<View>(R.id.scrim_notifications)
        window.addView(pane, window.indexOfChild(scrim) + 1, fill())
        window.addView(face, window.indexOfChild(stack) + 1, fill())
        // StandBy leaves it lying down, and the glass has to reach the end of the screen again.
        window.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) window.post(::arrange)
        }
        face.addView(ComposeView(context).apply { setContent { CoverFace(this@AngelCover) } }, fill())
        window.addView(banner, window.indexOfChild(face) + 1, fill())
        isLock = state.state != StatusBarState.SHADE
        doze = state.dozeAmount
        state.addCallback(
            object : StatusBarStateController.StateListener {
                override fun onStateChanged(newState: Int) {
                    val lock = newState != StatusBarState.SHADE
                    if (isLock && !lock) lastUnlock = System.currentTimeMillis()
                    if (isLock != lock) {
                        isLock = lock
                        if (lock) stopLeaving()
                        if (lock) landHome()
                        if (lock) followBar(true)
                        refresh()
                    }
                    arrange()
                }

                override fun onDozeAmountChanged(linear: Float, eased: Float) {
                    doze = eased
                    if (linear == 1f) {
                        AngelLockEditor.close()
                        turnPicture(LockTurn.LOCK)
                    }
                    arrange()
                }
            }
        )
        keyguard.addCallback(
            object : KeyguardStateController.Callback {
                override fun onUnlockedChanged() = readLock()

                override fun onKeyguardShowingChanged() = readLock()

                override fun onKeyguardGoingAwayChanged() {
                    if (keyguard.isKeyguardGoingAway) leave()
                }
            }
        )
        flashlight.addCallback(
            object : FlashlightController.FlashlightListener {
                override fun onFlashlightChanged(on: Boolean) {
                    handler.post { torch = on }
                }

                override fun onFlashlightError() {
                    handler.post { torch = false }
                }

                override fun onFlashlightAvailabilityChanged(available: Boolean) {}
            }
        )
        pipeline.addOnAfterRenderListListener { entries -> read(ArrayList(entries)) }
        context
            .getSystemService(WallpaperManager::class.java)
            ?.addOnColorsChangedListener({ _, _ -> loadWallpaper() }, handler)
        AngelStyles.addListener(context) { handler.post(::readStyle) }
        scope.launch { shade.legacyShadeExpansion.collect(::expand) }
        scope.launch { shade.qsExpansion.collect(::coverWithControls) }
        readLock()
        readStyle()
    }

    private fun fill() =
        FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )

    private val bornWith = AngelStyles.current(context)[AngelOptions.SystemFont]

    /** A process keeps the letters it was born with, so for new ones it has to be born again. */
    private val rebirth = Runnable { Process.killProcess(Process.myPid()) }

    private fun readStyle() {
        val style = AngelStyles.current(context)
        handler.removeCallbacks(rebirth)
        if (style[AngelOptions.SystemFont] != bornWith) handler.postDelayed(rebirth, REBIRTH_DELAY)
        val now = AngelPanel.isGrid(style)
        if (now && !enabled) {
            enabled = true
            letHomeCount()
            loadWallpaper()
            refresh()
        }
        enabled = now
        AngelIsland.arrange(this, context, commands)
        arrange()
    }

    /**
     * The badges of the home screen need its access to the notifications, which nobody gives by
     * default. It is given once: whoever takes it away later is right.
     */
    private fun letHomeCount() {
        val resolver = context.contentResolver
        if (Settings.Secure.getInt(resolver, HOME_COUNTS, 0) == 1) return
        val home = ComponentName(
            "com.android.launcher3", "com.android.launcher3.notification.NotificationListener")
        try {
            context.getSystemService(NotificationManager::class.java)
                ?.setNotificationListenerAccessGranted(home, true, false)
            Settings.Secure.putInt(resolver, HOME_COUNTS, 1)
        } catch (e: RuntimeException) {
            Log.w("AngelCover", "The home screen will have no badges", e)
        }
    }

    private fun readLock() {
        isUnlocked = keyguard.canDismissLockScreen()
        val place = auth.udfpsLocation?.takeIf { auth.isUdfpsEnrolled(users.userId) }
        sensor = place?.let { Sensor(it.x.toFloat(), it.y.toFloat(), auth.udfpsRadius) }
    }

    private fun loadWallpaper() {
        if (!enabled) return
        val width = context.resources.displayMetrics.widthPixels
        background.execute {
            val read = CoverWallpaper.load(context, width)
            handler.post {
                wallpaper = read
                pane.wallpaper = read
            }
        }
    }

    // Where it is

    /** The panel is open this much, from 0 to 1. */
    private fun expand(now: Float) {
        if (fraction == now) return
        val before = fraction
        fraction = now
        AngelIsland.panel(now > 0f)
        if (enabled && !isLock) follow(before, now) else followBar(true)
        if (before > 0f && now == 0f) AngelPanel.hidesNotices = false
        arrange()
    }

    /**
     * What is behind the pane when it is not the lock screen. While it comes down it is whatever was
     * on the screen; when it arrives the wallpaper takes its place, and stays until the pane is
     * almost gone again.
     */
    private fun follow(before: Float, now: Float) {
        if (AngelPanel.hidesNotices) {
            followBar(true)
            return
        }
        // It goes at once, and takes a bit longer to come back.
        val under = now * window.height < BAR_GOES * context.resources.displayMetrics.density
        if (before == 0f) greet()
        if (!under) greeting = false
        if (!greeting) followBar(under, if (under) BAR_FADE else BAR_LEAVES)
        if (before == 0f) {
            arrived = false
            closing = false
            away = false
            clearTo(0f)
            veilTo(0f)
            aside = lineUp()
            takePicture()
        }
        when {
            // The last stretch of the spring takes long, and nobody should have to wait for it.
            // While the finger holds it, what is behind stays there.
            now >= ARRIVAL && !arrived -> if (!shade.legacyShadeTracking.value) arrive()
            arrived && now >= ARRIVAL -> {
                if (closing && away) fadeVeil(1f, 100)
                closing = false
            }
            arrived && (closing || now < before) -> {
                if (!away || !closing) settling?.cancel()
                pane.opening = false
                val first = !closing
                if (first) {
                    closing = true
                    flown = false
                    unlockAnimation.get().angelPrepareHome()
                }
                if (away) {
                    // The icons are not there, so the lip bends the wallpaper.
                    if (first) fadeVeil(0f, 80)
                } else {
                    val left = ((now - VEIL_END) / (VEIL_START - VEIL_END)).coerceIn(0f, 1f)
                    veilTo(minOf(left, if (first) 1f else veil.coerceAtLeast(left)))
                }
                if (now < ICONS_BACK && now < before && !flown) {
                    flown = true
                    unlockAnimation.get().angelPlayHome()
                }
            }
        }
        if (now == 0f) {
            hello?.cancel()
            greeting = false
            pane.hello = 0f
            followBar(true)
            settling?.cancel()
            // Nobody has called them back.
            if (away && !flown) unlockAnimation.get().angelLandHome()
            away = false
            flown = false
            arrived = false
            closing = false
            behind = null
            pane.behind = null
            clearing?.cancel()
            clearTo(0f)
            veilTo(0f)
        }
    }

    /** It is in its place, and from here on what is behind is the wallpaper. */
    private fun arrive() {
        arrived = true
        // What was behind comes closer as it goes, unless it has already gone.
        pane.opening = !away
        fadeVeil(1f, 220)
    }

    private fun fadeVeil(to: Float, time: Long) {
        settling?.cancel()
        settling =
            ValueAnimator.ofFloat(veil, to).apply {
                duration = time
                addUpdateListener { veilTo(it.animatedValue as Float) }
                start()
            }
    }

    /**
     * The finger has gone and the pane goes down by itself. The home screen does not wait for it:
     * its icons fly to the front and are lost at once, and the glass goes on over the wallpaper.
     */
    internal fun stays() {
        if (!enabled || isLock || fraction <= 0f) return
        val home = unlockAnimation.get()
        if (!arrived && !away && home.angelIsHomeUnder()) {
            away = true
            flown = false
            home.angelSendHome()
            clearing?.cancel()
            clearing =
                ValueAnimator.ofFloat(cleared, 1f).apply {
                    duration = AWAY
                    addUpdateListener { clearTo(it.animatedValue as Float) }
                    start()
                }
        }
        if (fraction >= ARRIVAL && !arrived) arrive()
    }

    /** The home screen has gone, or is back in its place, without the pane having closed. */
    private fun landHome() {
        if (!away) return
        away = false
        unlockAnimation.get().angelLandHome()
    }

    private var away = false
    private var clearing: ValueAnimator? = null
    private var cleared by mutableFloatStateOf(0f)

    /** How much of what was behind the glass has been replaced by the wallpaper alone. */
    private fun clearTo(now: Float) {
        cleared = now
        pane.cleared = now
    }

    /**
     * As the pane begins to come its home bar is there for a moment, and the status bar is not. Then
     * it is the other way round, with the status bar bent by the glass.
     */
    private fun greet() {
        greeting = true
        handler.removeCallbacks(hush)
        // It has to be in the picture of what is behind, so it waits for it.
        handler.postDelayed(hush, 100)
        hello?.cancel()
        hello =
            ValueAnimator.ofFloat(0f, HELLO).apply {
                duration = HELLO.toLong()
                interpolator = android.view.animation.LinearInterpolator()
                addUpdateListener {
                    val time = it.animatedValue as Float
                    pane.hello = if (fraction <= 0f) 0f else ((200f - time) / 120f).coerceIn(0f, 1f)
                    if (time >= HELLO && greeting) {
                        greeting = false
                        handler.removeCallbacks(hush)
                        val low = fraction * window.height
                        followBar(low < BAR_GOES * context.resources.displayMetrics.density, 60)
                    }
                }
                start()
            }
    }

    private val hush = Runnable { if (greeting && fraction > 0f) followBar(false, 30) }
    private var greeting = false
    private var hello: ValueAnimator? = null

    private class PictureArgs : ScreenCaptureInternal.CaptureArgs.Builder<PictureArgs>()

    private fun veilTo(now: Float) {
        veil = now
        pane.veil = now
    }

    /** The status bar is seen through the glass, bent, until the glass has come down a little. */
    private fun followBar(wanted: Boolean, time: Long = BAR_FADE, wait: Long = 0L) {
        barWanted = wanted
        val on = wanted && !inRecents
        if (on == barOn) return
        barOn = on
        val view = findBar()
        pane.barHeight = view?.height?.toFloat() ?: 0f
        barFade?.cancel()
        barFade =
            ValueAnimator.ofFloat(pane.barSeen, if (on) 1f else 0f).apply {
                duration = time
                startDelay = wait
                addUpdateListener {
                    pane.barSeen = it.animatedValue as Float
                    view?.alpha = pane.barSeen
                }
                start()
            }
    }

    /** The battery of the pane is where the one of the status bar was. How far that is. */
    private fun lineUp(): Float {
        val id = com.android.systemui.res.R.id.statusIcons
        val there = findBar()?.findViewById<View>(id) ?: return aside
        val here = header?.findViewById<View>(id) ?: return aside
        if (there.width == 0 || here.width == 0) return aside
        val at = IntArray(2)
        there.getLocationInWindow(at)
        val right = at[0] + there.width
        // Rounding leaves the icons a pixel off, and more than that would be another layout.
        val one = lastSeen(there)
        val other = lastSeen(here)
        if (one != null && other != null) {
            one.getLocationInWindow(at)
            val middle = at[1] + one.height / 2f
            other.getLocationInWindow(at)
            val off = middle - (at[1] + other.height / 2f) + (header?.translationY ?: 0f)
            if (abs(off) < 4f) lift = off
        }
        // The battery is not one of them, and it rounds its own way.
        val full = findBar()?.findViewById<View>(com.android.systemui.res.R.id.battery_composable_view)
        val own = header?.findViewById<View>(com.android.systemui.res.R.id.battery_meter_composable_view)
        if (full != null && own != null && full.height > 0 && own.height > 0) {
            full.getLocationInWindow(at)
            val middle = at[1] + full.height / 2f
            own.getLocationInWindow(at)
            val off = middle - (at[1] + own.height / 2f) + (header?.translationY ?: 0f) + own.translationY
            if (abs(off - lift) < 4f) own.translationY = off - lift
        }
        here.getLocationInWindow(at)
        return right - (at[0] + here.width) + (header?.translationX ?: 0f)
    }

    private fun lastSeen(icons: View): View? {
        val all = icons as? ViewGroup ?: return null
        return (all.childCount - 1 downTo 0).map { all.getChildAt(it) }
            .firstOrNull { it.visibility == View.VISIBLE && it.height > 0 && it.width > 0 }
    }

    private var aside = 0f
    private var lift = 0f

    private fun findBar(): View? {
        val view =
            barView
                ?: WindowManagerGlobal.getInstance().windowViews.firstOrNull {
                    (it.layoutParams as? WindowManager.LayoutParams)?.title?.toString() == "StatusBar"
                }
        barView = view
        return view
    }

    /** Among the apps that were open there is no hour, nor battery. */
    internal fun recents(on: Boolean) {
        if (inRecents == on) return
        inRecents = on && enabled
        if (!inRecents) placeBar(1f, 0f)
        followBar(barWanted)
    }

    /** The status bar goes with the app that the finger lifts, and is lost on the way. */
    internal fun carryBar(scale: Float, top: Float) {
        if (!enabled) return
        if (!inRecents) {
            inRecents = true
            followBar(barWanted, CARRIED)
        }
        placeBar(scale, top)
    }

    /** The app has been let go, and the bar comes back where it always is. */
    internal fun dropBar() {
        if (!inRecents) return
        inRecents = false
        barFade?.cancel()
        pane.barSeen = 0f
        barView?.alpha = 0f
        placeBar(1f, 0f)
        followBar(barWanted, RETURNS, RETURNS_LATE)
    }

    private fun placeBar(scale: Float, top: Float) {
        val view = barView ?: return
        view.pivotX = view.width / 2f
        view.pivotY = 0f
        view.scaleX = scale
        view.scaleY = scale
        view.translationY = top
    }

    /** What is at the end of the status bar, to be carried by someone else. */
    internal fun liftIcons(): AngelCarried? {
        val icons = systemIcons() ?: return null
        if (!icons.isShown || icons.width == 0 || icons.height == 0 || pane.barSeen < 1f) return null
        val picture = Bitmap.createBitmap(icons.width, icons.height, Bitmap.Config.ARGB_8888)
        icons.draw(android.graphics.Canvas(picture))
        val at = IntArray(2)
        icons.getLocationOnScreen(at)
        return AngelCarried(picture, at[0].toFloat(), at[1].toFloat())
    }

    /** Whoever carries them does not want them twice. */
    internal fun hideIcons(on: Boolean) {
        if (iconsGone == on) return
        iconsGone = on
        systemIcons()?.transitionAlpha = if (on) 0f else 1f
    }

    private fun systemIcons() =
        findBar()?.findViewById<View>(com.android.systemui.res.R.id.system_icons)

    private var iconsGone = false

    /** The status bar alone, with nothing behind. Not in the main thread, which draws it. */
    internal fun pictureBar(): Bitmap? {
        val drawing =
            java.util.concurrent.FutureTask<Bitmap?> {
                val view = findBar()
                // Halfway to somewhere it is not worth a picture.
                val still = !tucked && !iconsGone && pane.barSeen >= 1f && smeared <= 0f && fraction <= 0f
                if (view == null || !still || view.width == 0 || view.height == 0) null
                else
                    Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                        view.draw(android.graphics.Canvas(it))
                    }
            }
        handler.post(drawing)
        return try {
            drawing.get(1, java.util.concurrent.TimeUnit.SECONDS)
        } catch (e: Exception) {
            Log.w("AngelCover", "The status bar has no picture", e)
            null
        }
    }

    /** The window that opens is over the status bar, until it is the status bar of that window. */
    internal fun tuckBar(on: Boolean) {
        handler.removeCallbacks(untuck)
        if (on == tucked || on && (!enabled || !barOn)) return
        tucked = on
        barFade?.cancel()
        pane.barSeen = if (on || !barOn) 0f else 1f
        findBar()?.alpha = pane.barSeen
        // Nobody can leave the phone without it.
        if (on) handler.postDelayed(untuck, TUCKED)
    }

    private var tucked = false
    private val untuck = Runnable { tuckBar(false) }

    /** The status bar loses its focus at the pace of the folder that opens, or gets it back. */
    internal fun smearBar(on: Boolean) {
        if (on && !enabled) return
        val view = findBar() ?: return
        val from = smeared
        val to = if (on) 1f else 0f
        smear?.cancel()
        smear =
            ValueAnimator.ofFloat(0f, SMEARS).apply {
                duration = (SMEARS * 1000).toLong()
                interpolator = android.view.animation.LinearInterpolator()
                addUpdateListener {
                    val turn = (if (on) 20f else 23f) * (it.animatedValue as Float)
                    val left = (1f + turn) * kotlin.math.exp(-turn)
                    smeared = if (it.animatedFraction >= 1f) to else to + (from - to) * left
                    val radius = SMEAR * smeared * context.resources.displayMetrics.density
                    view.setRenderEffect(
                        if (radius < 1f) null
                        else
                            android.graphics.RenderEffect.createBlurEffect(
                                radius,
                                radius,
                                android.graphics.Shader.TileMode.DECAL,
                            )
                    )
                }
                start()
            }
    }

    private var smear: ValueAnimator? = null
    private var smeared = 0f
    private var inRecents = false
    private var barWanted = true
    private var barOn = true
    private var barView: View? = null
    private var barFade: ValueAnimator? = null

    /** The glass bends what is behind, and for that it needs to have it. */
    private fun takePicture() {
        val shade = window.viewRootImpl?.surfaceControl ?: return
        val id = ++pictures
        background.execute {
            val sharp = capture(shade, PICTURE_SCALE) ?: return@execute
            // At once, as the lip has nothing to bend without it. What is out of focus is needed later.
            showBehind(id, CoverBehind(sharp, sharp))
            // Bringing the big one back from the graphics stops what they are drawing for the finger.
            val small = capture(shade, SMALL_SCALE) ?: return@execute
            val soft = CoverWallpaper.soften(small.copy(Bitmap.Config.ARGB_8888, false))
            showBehind(id, CoverBehind(sharp, soft))
        }
    }

    private fun capture(shade: android.view.SurfaceControl, scale: Float): Bitmap? =
        try {
            val args =
                PictureArgs()
                    .setExcludeLayers(arrayOf(shade))
                    .setFrameScale(scale)
                    .setExclusionMask(ScreenCapture.ScreenCaptureParams.FLAG_STATUS_BAR)
                    .build()
            val listener = ScreenCaptureInternal.createSyncCaptureListener()
            windowManager.captureDisplay(context.displayId, args, listener)
            listener.buffer?.asBitmap()
        } catch (e: Exception) {
            Log.w("AngelCover", "What is behind cannot be seen", e)
            null
        }

    private fun showBehind(id: Int, it: CoverBehind) {
        handler.post {
            // It may have arrived late, when the pane is no longer there or is there again.
            if (id != pictures || fraction == 0f || isLock) return@post
            if (behind == null) {
                handler.removeCallbacks(hush)
                hush.run()
            }
            behind = it
            pane.behind = it
        }
    }

    /** The bar of the lock screen, that is under everything of this one, drawn as it is now. */
    internal fun drawBar(canvas: android.graphics.Canvas, seen: Float) {
        if (!isLock || seen <= 0f) return
        val bar = window.findViewById<View>(com.android.systemui.res.R.id.keyguard_header) ?: return
        if (bar.visibility != View.VISIBLE || bar.width == 0) return
        val at = IntArray(2)
        bar.getLocationInWindow(at)
        val x = at[0].toFloat()
        val y = at[1].toFloat()
        val layer =
            canvas.saveLayerAlpha(x, y, x + bar.width, y + bar.height, (255 * seen * bar.alpha).toInt())
        canvas.translate(x, y)
        bar.draw(canvas)
        canvas.restoreToCount(layer)
    }

    internal fun scene(screen: ScreenSize) =
        CoverScene(screen, wallpaper, behind, if (isLock) 1f else maxOf(veil, cleared), art, if (art == null) 0f else artShade())

    /** The control center is open this much, from 0 to 1. */
    private fun coverWithControls(now: Float) {
        if (controls == now) return
        controls = now
        arrange()
    }

    private fun arrange() {
        val open =
            when {
                !enabled -> false
                leaving != null -> true
                isLock -> doze < 1f && fraction > 0f
                else -> fraction > 0f && !AngelPanel.hidesNotices
            }
        if (open && !isShown) {
            visit++
            // The bar where a banner went to stay has them all under it now.
            AngelIsland.perch(null)
        }
        isShown = open
        face.visibility = if (open) View.VISIBLE else View.INVISIBLE
        pane.visibility = if (open) View.VISIBLE else View.INVISIBLE
        pane.overWallpaper = isLock || leaving != null
        if (open) {
            val height = window.height.toFloat()
            val y = if (leaving != null) face.translationY else (fraction - 1f) * height
            place(y)
            val controlled = if (isLock) (1f - controls * 2.5f).coerceIn(0f, 1f) else 1f
            face.alpha = if (isLock) (1f - doze) * controlled else 1f
        }
        moveHomeBar(open)
        // The ones of the system stay in their place, but nobody sees them.
        root?.transitionAlpha = if (enabled && isLock && doze < 1f) 0f else 1f
        val replaced = open || enabled && isLock && doze < 1f
        stack?.transitionAlpha = if (replaced || enabled && banner.isUp) 0f else 1f
        stack?.visibility = if (replaced) View.INVISIBLE else View.VISIBLE
        // With only a banner, the icons on top are the ones of the status bar.
        header?.transitionAlpha = if (enabled && !open) 0f else 1f
        if (!open) {
            header?.translationY = 0f
            header?.translationX = 0f
        }
    }

    /** The window of the shade only takes the keyboard while somebody writes in it. */
    internal fun type(writing: Boolean) = shadeWindow.get().onRemoteInputActive(writing)

    /** The banner has come or gone, and the one of the system has to go or come. */
    internal fun arrangeBanner() = arrange()

    /** While the pane carries the home bar, the one of the system is not there. */
    private fun moveHomeBar(open: Boolean) {
        carried = open && pane.barAlpha >= 0.5f
        showHomeBar()
    }

    /** The control centre has none either. */
    private fun showHomeBar() {
        val now = !carried && !barless
        if (now == homeBar) return
        homeBar = now
        unlockAnimation.get().angelShowHomeBar(now)
    }

    private fun place(y: Float) {
        face.translationY = y
        pane.edge = window.height + y
        slide = y
        // The status bar of the pane comes from above with the rest of it.
        val own = !isLock && leaving == null
        header?.translationY = if (own) y + lift else 0f
        header?.translationX = if (own) aside else 0f
    }

    /**
     * The lock is open: the cover goes on up and out, whether the home screen is there or not yet,
     * and the icons arrive while it goes away.
     */
    private fun leave(asked: Boolean = true) {
        if (!enabled || !isLock || leaving != null || !isShown) return
        if (!waiting) {
            waiting = true
            unlockAnimation.get().addKeyguardUnlockAnimationListener(homeListener)
        }
        homeSeen = false
        val from = face.translationY
        val rest = from + window.height
        var gone = -1f
        var start = from
        leaving =
            ValueAnimator.ofFloat(0f, LONGEST_LEAVE).apply {
                duration = (LONGEST_LEAVE * 1000).toLong()
                interpolator = LinearInterpolator()
                addUpdateListener {
                    val time = it.animatedValue as Float
                    if (!asked && time >= PATIENCE && isLock && !keyguard.isKeyguardGoingAway) {
                        // The gesture did not open anything in the end.
                        it.cancel()
                        return@addUpdateListener
                    }
                    if (gone < 0f && (homeSeen || time >= PATIENCE)) {
                        gone = time
                        start = face.translationY
                    }
                    val risen = from - rest * risen(time)
                    if (gone < 0f) {
                        place(risen)
                    } else {
                        val done = ((time - gone) / LAST_STRETCH).coerceIn(0f, 1f)
                        val last = start - (start + window.height) * done * (0.4f + 0.6f * done)
                        // It never goes slower because the home screen has come.
                        place(minOf(risen, last))
                        if (done == 1f) {
                            it.cancel()
                            return@addUpdateListener
                        }
                    }
                    moveHomeBar(true)
                }
                addListener(
                    object : android.animation.AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: android.animation.Animator) {
                            leaving = null
                            arrange()
                        }
                    }
                )
                start()
            }
    }

    /** What the cover has gone up of what was left, this long after it was let go. */
    private fun risen(time: Float): Float {
        val at = time * 30f
        val i = at.toInt().coerceAtMost(RISE.size - 2)
        val slow = RISE[i] + (RISE[i + 1] - RISE[i]) * (at - i).coerceIn(0f, 1f)
        // With a quick finger it already comes at that speed.
        return maxOf(slow, 0.45f * (1f - exp(-time / 0.11f)))
    }

    /**
     * The finger has gone, on its way out. The system takes a moment to say that the lock is open, and
     * the cover does not stop to wait for it.
     */
    internal fun letGo() {
        if (isUnlocked && doze == 0f && fraction < 1f) leave(asked = false)
    }

    /** The passcode goes straight on the wallpaper, without anything that hides it. */
    internal val isBare
        get() = enabled && isLock

    private var waiting = false
    private var homeSeen = false

    private val homeListener =
        object : KeyguardUnlockAnimationController.KeyguardUnlockAnimationListener {
            override fun onUnlockAnimationStarted(
                playingCannedAnimation: Boolean,
                isWakeAndUnlockNotFromDream: Boolean,
                unlockAnimationStartDelay: Long,
                unlockAnimationDuration: Long,
            ) {
                homeSeen = true
            }
        }

    private fun stopLeaving() {
        leaving?.cancel()
        leaving = null
    }

    // The notifications

    private var latest: List<PipelineEntry> = emptyList()

    private fun read(entries: List<PipelineEntry>) {
        latest = entries
        if (enabled) refresh()
    }

    private fun refresh() {
        if (!enabled) return
        // The newest goes first, whatever the system thinks of it.
        notices = latest.flatMap(::unfold).map(::describe).sortedByDescending { it.time }
    }

    private fun unfold(entry: PipelineEntry): List<NotificationEntry> =
        when (entry) {
            is NotificationEntry -> listOf(entry)
            is GroupEntry -> entry.children.ifEmpty { listOfNotNull(entry.summary) }
            else -> emptyList()
        }

    internal fun describe(entry: NotificationEntry): CoverNotice {
        val notification = entry.sbn.notification
        val extras = notification.extras
        val app = appName(entry)
        val hidden = entry.isSensitive.value && isLock && !keyguard.canDismissLockScreen()
        var title: CharSequence = ""
        var text: CharSequence = ""
        var person: ImageBitmap? = null
        var picture: ImageBitmap? = null
        if (!hidden) {
            title =
                extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
                    ?: extras.getCharSequence(Notification.EXTRA_TITLE)
                    ?: ""
            text =
                lastMessage(notification)
                    // Some apps put the whole conversation in the long one.
                    ?: extras.getCharSequence(Notification.EXTRA_TEXT).takeIf { isMessage(notification) }
                    ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                    ?: extras.getCharSequence(Notification.EXTRA_TEXT)
                    ?: ""
            val large = notification.getLargeIcon()?.let(::draw)
            // Not every app says who is writing in the way the system expects.
            val isPerson = entry.ranking.isConversation || isMessage(notification)
            if (isPerson) person = large else picture = large
            extras.getParcelable(Notification.EXTRA_PICTURE, Bitmap::class.java)?.let {
                picture = small(it)
            }
        }
        val icon =
            icons.getOrPut(entry.sbn.packageName + entry.sbn.user.identifier) {
                try {
                    val manager = context.packageManager
                    val drawable = manager.getApplicationIcon(entry.sbn.packageName)
                    draw(manager.getUserBadgedIcon(drawable, entry.sbn.user))
                } catch (e: Exception) {
                    null
                }
            }
        return CoverNotice(
            entry = entry,
            app = app,
            title = title.ifBlank { app },
            text = if (hidden) context.getString(org.theangelos.ui.R.string.angel_cover_hidden) else text,
            time = notification.getWhen().takeIf { it > 0 } ?: entry.sbn.postTime,
            icon = icon,
            person = person,
            picture = picture,
            fresh = isLock && entry.sbn.postTime > lastUnlock,
            actions =
                if (hidden) emptyList() else notification.actions.orEmpty().map { "${it.title}" },
            isRinging =
                !hidden &&
                    extras.getInt(Notification.EXTRA_CALL_TYPE) ==
                        Notification.CallStyle.CALL_TYPE_INCOMING &&
                    extras.containsKey(Notification.EXTRA_ANSWER_INTENT),
        )
    }

    /** Takes the call of [notice], or rejects it. */
    internal fun pickUp(notice: CoverNotice, accept: Boolean) {
        val intent =
            notice.entry.sbn.notification.extras.getParcelable(
                if (accept) Notification.EXTRA_ANSWER_INTENT
                else Notification.EXTRA_DECLINE_INTENT,
                PendingIntent::class.java,
            )
        when {
            intent == null -> open(notice)
            intent.isActivity -> activityStarter.postStartActivityDismissingKeyguard(intent)
            else -> send(intent)
        }
    }

    /** Ends the call that [notice] tells of. */
    internal fun hangUp(notice: CoverNotice) {
        notice.entry.sbn.notification.extras
            .getParcelable(Notification.EXTRA_HANG_UP_INTENT, PendingIntent::class.java)
            ?.let(::send) ?: open(notice)
    }

    private fun isMessage(notification: Notification) =
        notification.category == Notification.CATEGORY_MESSAGE ||
            notification.category == Notification.CATEGORY_CALL ||
            notification.category == Notification.CATEGORY_MISSED_CALL ||
            notification.isStyle(Notification.MessagingStyle::class.java)

    private fun lastMessage(notification: Notification): CharSequence? {
        val style =
            Notification.Builder.recoverBuilder(context, notification).style
                as? Notification.MessagingStyle ?: return null
        val message = style.messages.lastOrNull() ?: return null
        val sender = message.senderPerson?.name
        return if (style.isGroupConversation && sender != null) "$sender: ${message.text}"
        else message.text
    }

    private fun appName(entry: NotificationEntry): String =
        try {
            val manager = context.packageManager
            manager.getApplicationLabel(manager.getApplicationInfo(entry.sbn.packageName, 0)).toString()
        } catch (e: Exception) {
            entry.sbn.packageName
        }

    private fun draw(icon: Icon): ImageBitmap? = icon.loadDrawable(context)?.let(::draw)

    private fun draw(drawable: Drawable): ImageBitmap? =
        try {
            drawable.toBitmap(ICON, ICON).asImageBitmap()
        } catch (e: RuntimeException) {
            null
        }

    private fun small(picture: Bitmap): ImageBitmap {
        val side = minOf(picture.width, picture.height)
        val square =
            Bitmap.createBitmap(
                picture,
                (picture.width - side) / 2,
                (picture.height - side) / 2,
                side,
                side,
            )
        return Bitmap.createScaledBitmap(square, ICON, ICON, true).asImageBitmap()
    }

    // What the user does with it

    internal fun open(notice: CoverNotice) {
        val row = notice.entry.row
        if (row != null) {
            opener.get().onNotificationClicked(notice.entry, row)
            return
        }
        notice.entry.sbn.notification.contentIntent?.let {
            activityStarter.postStartActivityDismissingKeyguard(it)
        }
    }

    internal fun clear(gone: List<CoverNotice>) {
        for (notice in gone) {
            if (!canClear(notice)) continue
            collection
                .get()
                .dismissNotification(
                    notice.entry,
                    DismissedByUserStats(
                        NotificationStats.DISMISSAL_SHADE,
                        NotificationStats.DISMISS_SENTIMENT_NEUTRAL,
                        visibility.get().obtain(notice.entry, true),
                    ),
                )
        }
    }

    /** Presses one of the buttons that the notification brings. */
    internal fun act(notice: CoverNotice, index: Int) {
        val action = notice.entry.sbn.notification.actions?.getOrNull(index) ?: return
        val intent = action.actionIntent
        when {
            // It needs something written, and there is no keyboard on the cover.
            action.remoteInputs?.any { it.allowFreeFormInput } == true || intent == null ->
                open(notice)
            intent.isActivity -> activityStarter.postStartActivityDismissingKeyguard(intent)
            action.isAuthenticationRequired && isLock ->
                activityStarter.dismissKeyguardThenExecute(
                    {
                        send(intent)
                        false
                    },
                    null,
                    false,
                )
            else -> send(intent)
        }
    }

    private fun lineOf(notice: CoverNotice, index: Int) =
        notice.entry.sbn.notification.actions?.getOrNull(index)?.remoteInputs?.firstOrNull {
            it.allowFreeFormInput
        }

    /** Whether it can be written right here. Never with the phone locked. */
    internal fun canAnswer(notice: CoverNotice, index: Int) =
        lineOf(notice, index) != null && (!isLock || isUnlocked)

    internal fun answer(notice: CoverNotice, index: Int, words: String) {
        val action = notice.entry.sbn.notification.actions?.getOrNull(index) ?: return
        val line = lineOf(notice, index) ?: return
        val filled = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        val results = android.os.Bundle().apply { putCharSequence(line.resultKey, words) }
        RemoteInput.addResultsToIntent(action.remoteInputs, filled, results)
        RemoteInput.setResultsSource(filled, RemoteInput.SOURCE_FREE_FORM_INPUT)
        try {
            action.actionIntent?.send(context, 0, filled)
        } catch (e: PendingIntent.CanceledException) {
            Log.w("AngelCover", "The app has withdrawn the action", e)
        }
    }

    private fun send(intent: PendingIntent) {
        try {
            intent.send()
        } catch (e: PendingIntent.CanceledException) {
            Log.w("AngelCover", "The app has withdrawn the action", e)
        }
    }

    internal fun showOptions(notice: CoverNotice) =
        activityStarter.postStartActivityDismissingKeyguard(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, notice.owner)
                .putExtra("app_uid", notice.entry.sbn.uid)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            0,
        )

    internal fun canClear(notice: CoverNotice) =
        notice.entry.isDismissableForState(isLock && !isUnlocked)

    /** Leaves the cover for an app, unlocking first if it has to. */
    internal fun openApp(intent: Intent) =
        activityStarter.postStartActivityDismissingKeyguard(
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            0,
        )

    /** Another picture, if the lock screen has several and this is when they change. */
    internal fun turnPicture(why: LockTurn) {
        if (!enabled || !isLock || !LockLooks.turn(context, why)) return
        val look = LockLooks.current
        background.execute { LockPapers.hang(context, look) }
    }

    /** Only the owner of the phone changes how it looks, so it has to be open. */
    internal fun editLock() {
        if (!isLock || isUnlocked) {
            AngelLockEditor.open(context, background)
            return
        }
        activityStarter.dismissKeyguardThenExecute(
            {
                AngelLockEditor.open(context, background)
                false
            },
            null,
            false,
        )
    }

    internal fun toggleTorch() = flashlight.setFlashlight(!flashlight.isEnabled)

    internal fun openCamera() {
        if (isLock) {
            camera.get().launchCamera(CAMERA_SOURCE)
        } else {
            activityStarter.startActivity(
                Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
                /* dismissShade= */ true,
            )
        }
    }

    /** What the face covers of the screen, set by the face itself. In pixels of the window. */
    internal var takesTouch: (x: Float, y: Float) -> Boolean = { _, _ -> false }

    /** The date, the clock, the cards and the buttons. */
    private inner class FaceView(context: Context) : FrameLayout(context) {
        private var mine = false

        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                mine = translationY == 0f && takesTouch(event.x, event.y)
                if (mine) parent?.requestDisallowInterceptTouchEvent(true)
            }
            if (!mine) return false
            super.dispatchTouchEvent(event)
            return true
        }
    }

    private companion object {
        const val HOME_COUNTS = "angel_home_badges"
        /** Seconds the cover waits for the home screen, and takes to go once it is there. */
        const val PATIENCE = 0.6f
        const val LAST_STRETCH = 0.13f
        const val LONGEST_LEAVE = 1f
        /** Measured, thirty times a second. */
        val RISE = floatArrayOf(0f, 0.09f, 0.23f, 0.41f, 0.62f, 0.75f, 0.86f, 0.94f, 1f)

        const val ICON = 132
        const val PICTURE_SCALE = 0.75f
        const val SMALL_SCALE = 0.25f
        const val TUCKED = 1000L
        /** The blur of the home behind a folder, in dp, and how long it is followed, in seconds. */
        const val SMEAR = 13.3f
        const val SMEARS = 0.45f
        /** How long the bar lasts on an app that is lifted, and how it comes back. */
        const val CARRIED = 240L
        const val RETURNS = 170L
        const val RETURNS_LATE = 30L
        /** From here on the cover is considered to be in place. */
        const val ARRIVAL = 0.975f
        /** How far down the glass is, in dp, when the status bar goes out, and how long it takes. */
        const val BAR_GOES = 75f
        const val BAR_FADE = 110L
        const val BAR_LEAVES = 45L
        /** Until the status bar is seen again, in milliseconds. */
        const val HELLO = 265f
        /** The part of the way back in which the wallpaper vanishes. */
        const val VEIL_START = 0.24f
        const val VEIL_END = 0.04f
        /** Where the pane is when the icons begin to come back, and what they take to go. */
        const val ICONS_BACK = 0.28f
        const val AWAY = 90L
        const val REBIRTH_DELAY = 3000L
        const val CAMERA_SOURCE = android.app.StatusBarManager.CAMERA_LAUNCH_SOURCE_QUICK_AFFORDANCE
    }
}

/** A picture of the icons of the status bar, and where they are on the screen. */
internal class AngelCarried(picture: Bitmap, val x: Float, val y: Float) {
    val image = picture.asImageBitmap()
}
