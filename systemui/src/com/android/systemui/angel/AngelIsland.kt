/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.StatusBarManager
import android.app.WindowConfiguration
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.database.ContentObserver
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.net.wifi.WifiClient
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.android.internal.policy.SystemBarUtils
import com.android.systemui.animation.Expandable
import com.android.systemui.compose.ComposeInitializer
import com.android.systemui.shared.system.TaskStackChangeListener
import com.android.systemui.shared.system.TaskStackChangeListeners
import com.android.systemui.statusbar.CommandQueue
import com.android.systemui.statusbar.chips.ui.model.OngoingActivityChipModel
import com.android.systemui.statusbar.chips.ui.viewmodel.rememberChronometerState
import com.android.systemui.statusbar.chips.ui.viewmodel.toFormatter
import com.android.systemui.statusbar.notification.icon.ui.viewbinder.NotificationIconContainerViewBinder
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay
import org.theangelos.ui.R
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelStyles
import org.theangelos.ui.settings.IslandShow
import org.theangelos.ui.theme.AngelTheme
import org.theangelos.ui.theme.fontFamily

/** What goes on by itself, told from inside of the island. */
internal sealed interface IslandThing {
    val key: String

    /** A call, a timer, a recording, or whatever an app says that is live. */
    class Live(val chip: OngoingActivityChipModel.Active, val icon: ImageBitmap?) : IslandThing {
        override val key
            get() = chip.key
    }

    class Music(val player: AngelNowPlaying) : IslandThing {
        override val key = "music"
    }

    /** It is told once and goes away. */
    class Charge(val level: Int) : IslandThing {
        override val key = "charge"
    }

    /** The battery is about to end. */
    class Low(val level: Int) : IslandThing {
        override val key = "low"
    }

    /** The phone lets no one disturb, or has stopped doing it. */
    class Quiet(val on: Boolean) : IslandThing {
        override val key = "quiet$on"
    }

    /** Somebody uses the network of this phone. It stays while they do. */
    data object Link : IslandThing {
        override val key = "link"
    }

    class Ring(val silent: Boolean) : IslandThing {
        override val key = "ring$silent"
    }

    class Headphones(val name: String, val level: Int) : IslandThing {
        override val key = "headphones"
    }

    /** The light of the camera. It opens by itself, and it can be made stronger there. */
    class Torch(val torch: AngelTorch) : IslandThing {
        override val key = "torch"
    }

    /** For how long the timer that is about to begin will last. It is only seen open. */
    data object Dial : IslandThing {
        override val key = "dial"
    }
}

/**
 * The Dynamic Island: a black pill around the camera that grows to tell what is going on, splits in
 * two when there are two things and opens while it is held.
 */
object AngelIsland {
    private const val TAG = "AngelIsland"
    private val LOW = intArrayOf(20, 10, 5)
    private val Calm = Color(0xFF7D7AFF)

    private val handler = Handler(Looper.getMainLooper())
    private var root: Root? = null
    private var player: AngelNowPlaying? = null

    private var mode by mutableStateOf(IslandShow.OFF)
    private var live by mutableStateOf<List<IslandThing.Live>>(emptyList())
    private var flash by mutableStateOf<IslandThing?>(null)
    private var opened by mutableStateOf<String?>(null)
    private var hidden by mutableStateOf<Set<String>>(emptySet())
    private var front by mutableStateOf("")
    private var awake by mutableStateOf(true)
    private var barShown by mutableStateOf(true)
    private var upright by mutableStateOf(true)
    private var torch by mutableStateOf<IslandThing.Torch?>(null)
    private var guests by mutableStateOf(0)

    /** Whether a call that rings is over it, as if it was the island that had grown. */
    internal var isCovered by mutableStateOf(false)
    private val unflash = Runnable { flash = null }

    /** Whether the island tells what the chips of the status bar would. */
    @JvmStatic
    fun takesChips(context: Context): Boolean {
        // Read from a composition, it has to hear about the island that comes and goes.
        if (mode == IslandShow.OFF) return false
        val style = AngelStyles.current(context)
        return AngelPanel.isGrid(style) && style[AngelOptions.Island] != IslandShow.OFF
    }

    /** What is live now, from the status bar. */
    @Composable
    internal fun Follow(
        chips: List<OngoingActivityChipModel.Active>,
        icons: NotificationIconContainerViewBinder.IconViewStore?,
    ) {
        androidx.compose.runtime.DisposableEffect(Unit) { onDispose(::clear) }
        SideEffect {
            val now = chips.filter { !it.isHidden }
            if (now.isEmpty()) {
                clear()
                return@SideEffect
            }
            handler.removeCallbacks(forget)
            live =
                now
                    .map { chip ->
                        IslandThing.Live(
                            chip,
                            live.firstOrNull { it.key == chip.key }?.icon ?: iconOf(chip, icons),
                        )
                    }
        }
    }

    /**
     * The status bar has nothing to say. While the panel is open it is because it is not there, and
     * what goes on stays in the island.
     */
    internal fun clear() {
        if (!isPanelOpen) live = emptyList()
    }

    private val forget = Runnable { live = emptyList() }
    private var isPanelOpen = false

    /** The panel has begun to come down, or has gone. */
    internal fun panel(open: Boolean) {
        if (isPanelOpen == open) return
        isPanelOpen = open
        handler.removeCallbacks(forget)
        // The status bar says it again as soon as it is back, if there is something.
        if (!open) {
            handler.postDelayed(forget, 900)
            if (opened == IslandThing.Dial.key) opened = null
        }
    }

    private fun iconOf(
        chip: OngoingActivityChipModel.Active,
        icons: NotificationIconContainerViewBinder.IconViewStore?,
    ): ImageBitmap? =
        try {
            chip.notificationKey?.let { icons?.iconView(it)?.drawable }
                ?.mutate()?.constantState?.newDrawable()?.apply { setTint(android.graphics.Color.WHITE) }
                ?.toBitmap(64, 64)?.asImageBitmap()
        } catch (e: RuntimeException) {
            Log.w(TAG, "No icon for ${chip.key}", e)
            null
        }

    /** Tells the level when the charger is plugged in. Returns whether it does. */
    fun charge(context: Context): Boolean {
        if (!takesChips(context) || root == null) return false
        val level = AngelCharging.batteryLevel(context) ?: return false
        tell(IslandThing.Charge(level), 2600)
        return true
    }

    /** Asks how long a timer has to last. Returns whether there is an island to do it. */
    internal fun dial(context: Context): Boolean {
        if (!takesChips(context) || root == null || !upright) return false
        handler.removeCallbacks(unflash)
        flash = null
        opened = IslandThing.Dial.key
        return true
    }

    private fun startTimer(context: Context, minutes: Int) {
        opened = null
        val timer =
            Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, minutes * 60)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        try {
            context.startActivityAsUser(timer, android.os.UserHandle.CURRENT)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Nobody keeps timers", e)
        }
    }

    private fun tell(thing: IslandThing, time: Long) {
        opened = null
        flash = thing
        handler.removeCallbacks(unflash)
        handler.postDelayed(unflash, time)
    }

    /** How bright the bar of the notifications is. */
    internal const val PERCH_LIGHT = 0.5f

    /** Leaves the bar where a banner has gone for a while, or takes it away if there is none. */
    internal fun perch(bar: RectF?) {
        root?.perch(bar)
    }

    /** Puts it on the screen or takes it away, as the user has chosen. */
    internal fun arrange(cover: AngelCover, context: Context, commands: CommandQueue) {
        val style = AngelStyles.current(context)
        // Behind the grid is left two thirds of the light, as measured.
        AngelPanel.veil = 1.1f * style[AngelOptions.Veil] / AngelOptions.Veil.default.toFloat()
        mode = if (AngelPanel.isGrid(style)) style[AngelOptions.Island] else IslandShow.OFF
        if (mode == IslandShow.OFF) {
            root?.let { it.leave() }
            root = null
            player?.stop()
            player = null
            torch?.torch?.stop()
            torch = null
            return
        }
        if (root != null) return
        val now = AngelNowPlaying(context).also { it.start() }
        player = now
        torch =
            IslandThing.Torch(
                AngelTorch(context, handler) { on ->
                    hidden = hidden - TORCH
                    // With the card open, whoever turns it off is looking at it.
                    if (on && awake) opened = TORCH
                }
                .also { it.start() }
            )
        // The cover lives in the window of the shade, and this one is another.
        val own =
            context.applicationContext.createWindowContext(
                context.display,
                WindowManager.LayoutParams.TYPE_VOLUME_OVERLAY,
                null,
            )
        root = Root(own, cover, now, commands).also { it.arrive() }
    }

    @SuppressLint("ViewConstructor")
    private class Root(
        context: Context,
        private val cover: AngelCover,
        private val player: AngelNowPlaying,
        private val commands: CommandQueue,
    ) : FrameLayout(context), ViewTreeObserver.OnComputeInternalInsetsListener {
        private val windows = context.getSystemService(WindowManager::class.java)!!
        private val density = resources.displayMetrics.density
        private val touched = Rect()
        private var ringer = -1
        private var battery = -1
        private var quiet = false
        private var calmedAt = 0L
        private val wifi = context.getSystemService(WifiManager::class.java)

        private val sharing =
            object : WifiManager.SoftApCallback {
                override fun onStateChanged(state: Int, failure: Int) {
                    if (state != WifiManager.WIFI_AP_STATE_ENABLED) guests = 0
                }

                override fun onConnectedClientsChanged(clients: MutableList<WifiClient>) {
                    guests = clients.size
                }
            }

        private fun isQuiet() =
            Settings.Global.getInt(context.contentResolver, Settings.Global.ZEN_MODE, 0) != 0

        private val calm =
            object : ContentObserver(handler) {
                override fun onChange(self: Boolean) {
                    val now = isQuiet()
                    if (now == quiet) return
                    quiet = now
                    calmedAt = SystemClock.uptimeMillis()
                    if (awake) tell(IslandThing.Quiet(now), 3000)
                }
            }

        /** Told once at each of the steps, and never while it charges. */
        private fun charged(intent: Intent) {
            val whole = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val now = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) * 100 / whole
            val before = battery
            battery = now
            if (before < 0 || now < 0 || !awake) return
            if (intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0) return
            if (LOW.any { it in now until before }) tell(IslandThing.Low(now), 2900)
        }

        private val bar =
            object : CommandQueue.Callbacks {
                override fun setWindowState(displayId: Int, window: Int, state: Int) {
                    if (displayId == 0 && window == StatusBarManager.WINDOW_STATUS_BAR) {
                        barShown = state == StatusBarManager.WINDOW_STATE_SHOWING
                    }
                }
            }

        private val tasks =
            object : TaskStackChangeListener {
                override fun onTaskMovedToFront(task: ActivityManager.RunningTaskInfo) {
                    front = task.topActivity?.packageName ?: task.baseActivity?.packageName ?: ""
                    if (task.topActivityType != WindowConfiguration.ACTIVITY_TYPE_HOME) cover.recents(false)
                    opened = null
                }
            }

        private val news =
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    when (intent.action) {
                        Intent.ACTION_SCREEN_OFF -> {
                            awake = false
                            opened = null
                        }
                        Intent.ACTION_SCREEN_ON -> awake = true
                        Intent.ACTION_BATTERY_CHANGED -> charged(intent)
                        AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                            val now = intent.getIntExtra(AudioManager.EXTRA_RINGER_MODE, 2)
                            // The first one only says how it was.
                            if (ringer >= 0 && !isInitialStickyBroadcast) {
                                val silent = now != AudioManager.RINGER_MODE_NORMAL
                                // Not to be disturbed also silences it, and is told by itself.
                                val calmed =
                                    quiet || isQuiet() || SystemClock.uptimeMillis() - calmedAt < 1500
                                if (!calmed && silent != (ringer != AudioManager.RINGER_MODE_NORMAL)) {
                                    tell(IslandThing.Ring(silent), 1900)
                                }
                            }
                            ringer = now
                        }
                        BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED -> {
                            val state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, 0)
                            val device =
                                intent.getParcelableExtra(
                                    BluetoothDevice.EXTRA_DEVICE,
                                    BluetoothDevice::class.java,
                                )
                            if (state == BluetoothProfile.STATE_CONNECTED && device != null) {
                                tell(
                                    IslandThing.Headphones(
                                        device.alias ?: device.name ?: "",
                                        device.batteryLevel,
                                    ),
                                    3200,
                                )
                            }
                        }
                    }
                }
            }

        init {
            addView(
                ComposeView(context).apply {
                    setContent { AngelTheme { Island(cover, player, ::place, ::pull) } }
                },
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
            )
        }

        private var perch: View? = null

        fun perch(bar: RectF?) {
            perch?.let {
                it.animate().cancel()
                removeView(it)
            }
            perch = null
            if (bar == null) return
            val view =
                View(context).apply {
                    background =
                        GradientDrawable().apply {
                            setColor(android.graphics.Color.WHITE)
                            cornerRadius = bar.height()
                        }
                    alpha = PERCH_LIGHT
                }
            perch = view
            addView(
                view,
                LayoutParams(bar.width().toInt(), bar.height().toInt().coerceAtLeast(1)).apply {
                    leftMargin = bar.left.toInt()
                    topMargin = bar.top.toInt()
                },
            )
            view.animate().alpha(0f).setStartDelay(2600).setDuration(300)
                .withEndAction { if (perch === view) perch(null) }.start()
        }

        fun arrive() {
            val params =
                WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    (ROOM * density).toInt(),
                    WindowManager.LayoutParams.TYPE_VOLUME_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                    PixelFormat.TRANSLUCENT,
                )
            params.gravity = Gravity.TOP
            params.title = "AngelIsland"
            params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            params.fitInsetsTypes = 0
            params.privateFlags =
                params.privateFlags or WindowManager.LayoutParams.SYSTEM_FLAG_SHOW_FOR_ALL_USERS
            params.setTrustedOverlay()
            windows.addView(this, params)
        }

        fun leave() = windows.removeView(this)

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            ComposeInitializer.onAttachedToWindow(this)
            viewTreeObserver.addOnComputeInternalInsetsListener(this)
            commands.addCallback(bar)
            TaskStackChangeListeners.getInstance().registerTaskStackListener(tasks)
            ringer = context.getSystemService(AudioManager::class.java)!!.ringerMode
            context.registerReceiver(
                news,
                IntentFilter(Intent.ACTION_SCREEN_OFF).apply {
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
                    addAction(Intent.ACTION_BATTERY_CHANGED)
                    addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
                },
                Context.RECEIVER_EXPORTED,
            )
            quiet = isQuiet()
            context.contentResolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ZEN_MODE), false, calm,
            )
            wifi?.registerSoftApCallback(context.mainExecutor, sharing)
            turned(resources.configuration)
        }

        override fun onDetachedFromWindow() {
            context.unregisterReceiver(news)
            context.contentResolver.unregisterContentObserver(calm)
            wifi?.unregisterSoftApCallback(sharing)
            guests = 0
            TaskStackChangeListeners.getInstance().unregisterTaskStackListener(tasks)
            commands.removeCallback(bar)
            viewTreeObserver.removeOnComputeInternalInsetsListener(this)
            ComposeInitializer.onDetachedFromWindow(this)
            super.onDetachedFromWindow()
        }

        override fun onConfigurationChanged(now: Configuration) {
            super.onConfigurationChanged(now)
            turned(now)
        }

        private fun turned(now: Configuration) {
            upright = now.orientation != Configuration.ORIENTATION_LANDSCAPE
        }

        /** Only the island takes the finger. The rest belongs to whatever is under it. */
        override fun onComputeInternalInsets(info: ViewTreeObserver.InternalInsetsInfo) {
            info.setTouchableInsets(ViewTreeObserver.InternalInsetsInfo.TOUCHABLE_INSETS_REGION)
            info.touchableRegion.set(touched)
        }

        private fun place(area: Rect) {
            if (touched == area) return
            touched.set(area)
            requestLayout()
        }

        /** The finger that comes down over it wants the notifications. */
        private fun pull() {
            context.getSystemService(StatusBarManager::class.java)?.expandNotificationsPanel()
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) opened = null
            return super.onTouchEvent(event)
        }

        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                opened = null
                return true
            }
            return super.dispatchTouchEvent(event)
        }
    }

    /** Where the camera is, in dp: the middle of the island and how tall it can be. */
    private fun measure(view: View): Pair<Float, Float> {
        val density = view.resources.displayMetrics.density
        val screen = view.resources.displayMetrics.widthPixels
        val hole =
            view.rootWindowInsets?.displayCutout?.boundingRectTop?.takeIf {
                !it.isEmpty && abs(it.exactCenterX() - screen / 2f) < screen * 0.1f
            }
        val bar = SystemBarUtils.getStatusBarHeight(view.context) / density
        // Some say that the hole goes up to the edge of the screen.
        val middle =
            if (hole == null || hole.top <= 0) bar / 2 else hole.exactCenterY() / density
        return middle to (2 * (middle - 2.5f)).coerceIn(23f, 37f)
    }

    @Composable
    private fun Island(
        cover: AngelCover,
        player: AngelNowPlaying,
        place: (Rect) -> Unit,
        pull: () -> Unit,
    ) {
        val view = androidx.compose.ui.platform.LocalView.current
        val density = view.resources.displayMetrics.density
        val (middle, tall) = remember(upright, barShown) { measure(view) }

        val music =
            remember(player) { IslandThing.Music(player) }
                .takeIf { player.title != null && !player.isCleared && isRecent(player) && front != player.owner }
        val things =
            listOfNotNull(torch?.takeIf { (it.torch.isOn || opened == TORCH) && TORCH !in hidden }) +
                (live + listOfNotNull(IslandThing.Link.takeIf { guests > 0 }, music)).filter {
                    it.key !in hidden && !cover.isLock
                }
        LaunchedEffect(live.map { it.key }, player.title, guests > 0) {
            // Whatever was put aside comes back when it is another thing.
            val now = live.map { it.key }.toSet()
            hidden =
                hidden
                    .filter { it in now || it == TORCH || it == IslandThing.Link.key && guests > 0 }
                    .toSet()
        }
        val told = flash
        val first = told ?: IslandThing.Dial.takeIf { opened == it.key } ?: things.firstOrNull()
        val isOpen = told == null && first != null && first !is IslandThing.Link && opened == first.key
        // Open, it takes the whole width and the other one waits.
        val second = if (told == null && !isOpen) things.getOrNull(1) else null
        val shown =
            awake && upright && !isCovered && (first != null || mode == IslandShow.ALWAYS && (barShown || cover.isShown))

        val idle = tall * 3.2f
        val side = tall * 1.36f
        val screen = view.resources.displayMetrics.widthPixels / density
        val openWide = if (first is IslandThing.Torch) BEAM_WIDTH else screen - 22
        val wide =
            when {
                isOpen -> openWide
                told is IslandThing.Charge || told is IslandThing.Low -> idle * 2.5f
                told is IslandThing.Headphones -> idle + 2 * 78
                told is IslandThing.Ring -> idle + 2 * 62
                told is IslandThing.Quiet -> idle * 1.48f
                second != null -> idle + side
                first != null -> idle + 2 * side
                else -> idle
            }
        val high = if (isOpen) heightOf(first!!, cover) else tall
        val grow = spring<Dp>(dampingRatio = 0.7f, stiffness = 240f)
        val width by animateDpAsState(if (shown) wide.dp else tall.dp, grow, label = "width")
        val height by animateDpAsState(high.dp, grow, label = "height")
        val round by animateDpAsState(if (!isOpen) (tall / 2).dp else if (first is IslandThing.Torch) 62.dp else 42.dp, grow, label = "round")
        val split by
            animateFloatAsState(
                if (second != null) 1f else 0f,
                spring(dampingRatio = 0.62f, stiffness = 200f),
                label = "split",
            )
        val seen by animateFloatAsState(if (shown) 1f else 0f, tween(200), label = "seen")
        var pressed by remember { mutableStateOf(false) }
        val swell by
            animateFloatAsState(
                if (pressed && !isOpen) 1.07f else 1f,
                spring(dampingRatio = 0.6f, stiffness = 420f),
                label = "swell",
            )
        // Both parts together stay in the middle.
        val shift = -(tall + GAP) / 2 * split
        val top = middle - tall / 2

        LaunchedEffect(screen) {
            // What is beside it leaves as its edges come, and is back when they go.
            snapshotFlow { if (seen < 0.05f) 0f to 0f else width.value to split }
                .collect { (now, part) ->
                    val off = (tall + GAP) / 2 * part
                    if (now == 0f) AngelGap.open(Float.MAX_VALUE, 0f)
                    else AngelGap.open(((screen - now) / 2 - off) * density, ((screen + now) / 2 + off) * density)
                }
        }

        LaunchedEffect(shown, first?.key, second?.key, isOpen, wide, high) {
            val area = Rect()
            if (shown && first != null) {
                val left = (screen - wide) / 2 + if (second != null) -(tall + GAP) / 2 else 0f
                val right = left + wide + if (second != null) tall + GAP else 0f
                area.set(
                    ((left - 4) * density).toInt(),
                    0,
                    ((right + 4) * density).toInt(),
                    ((top + high + 5) * density).toInt(),
                )
            }
            place(area)
        }

        Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
            if (split > 0.01f) {
                val part = remember(second?.key) { second } ?: things.lastOrNull()
                Box(
                    Modifier.offset(
                            (wide / 2 + shift + (tall + GAP) / 2 * split * 2 - tall / 2).dp,
                            top.dp,
                        )
                        .graphicsLayer {
                            alpha = seen
                            scaleX = 0.5f + 0.5f * split
                            scaleY = 0.5f + 0.5f * split
                        }
                        .size(tall.dp)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .touch(
                            { pressed = false },
                            onTap = { part?.let { open(it, cover, view) } },
                            onHold = {},
                            onAway = {},
                            onPull = pull,
                        ),
                    Alignment.Center,
                ) {
                    if (part != null) Lead(part, tall * 0.62f)
                }
            }
            Box(
                Modifier.offset(shift.dp, top.dp)
                    .graphicsLayer {
                        alpha = seen
                        scaleX = swell
                        scaleY = swell
                    }
                    .size(width, height)
                    .clip(RoundedCornerShape(round))
                    .background(Color.Black)
                    .touch(
                        { pressed = it && first != null && told == null },
                        onTap = { if (told == null) first?.let { open(it, cover, view) } },
                        onHold = {
                            if (told == null && first != null && !isOpen) {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                opened = first.key
                            }
                        },
                        onAway = {
                            if (isOpen) opened = null
                            else if (told == null && first != null) hidden = hidden + first.key
                        },
                        onPull = { if (!isOpen) pull() },
                        onPush = { opened = null },
                    ),
                Alignment.TopCenter,
            ) {
                AnimatedContent(
                    first to isOpen,
                    contentKey = { it.first?.key + it.second },
                    contentAlignment = Alignment.TopCenter,
                    transitionSpec = {
                        (fadeIn(tween(220, 90)) + scaleIn(tween(300, 60), 0.8f)) togetherWith
                            (fadeOut(tween(120)) + scaleOut(tween(160), 0.85f)) using
                            null
                    },
                    label = "content",
                ) { (thing, open) ->
                    // It is laid out as it will end, and the pill uncovers it as it grows.
                    if (thing == null) {
                        Spacer(Modifier.size(1.dp))
                    } else if (open) {
                        Box(Modifier.requiredWidth(if (thing is IslandThing.Torch) BEAM_WIDTH.dp else (screen - 22).dp)
                                .requiredHeight(heightOf(thing, cover).dp)) {
                            Opened(thing, cover)
                        }
                    } else {
                        Row(
                            Modifier.requiredWidth(wide.dp)
                                .height(tall.dp)
                                .padding(horizontal = (tall * 0.24f).dp),
                            Arrangement.SpaceBetween,
                            Alignment.CenterVertically,
                        ) {
                            Lead(thing, tall * 0.62f)
                            Trail(thing, second == null, tall)
                        }
                    }
                }
            }
        }
    }

    /** What stopped a moment ago may go on. */
    @Composable
    private fun isRecent(player: AngelNowPlaying): Boolean {
        var recent by remember { mutableStateOf(player.playing) }
        LaunchedEffect(player.playing) {
            if (player.playing) {
                recent = true
            } else {
                delay(20_000)
                recent = false
            }
        }
        return recent
    }

    private fun open(thing: IslandThing, cover: AngelCover, view: View) {
        if (thing is IslandThing.Dial) return
        if (thing is IslandThing.Torch) {
            opened = TORCH
            return
        }
        opened = null
        when (thing) {
            is IslandThing.Music -> thing.player.launch(view.context)
            is IslandThing.Link ->
                try {
                    view.context.startActivityAsUser(
                        Intent(Settings.ACTION_TETHER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        android.os.UserHandle.CURRENT,
                    )
                } catch (e: RuntimeException) {
                    Log.w(TAG, "No page for the hotspot", e)
                }
            is IslandThing.Live -> {
                val notice = noticeOf(thing, cover)
                if (notice != null) {
                    cover.open(notice)
                    return
                }
                when (val click = thing.chip.clickBehavior) {
                    is OngoingActivityChipModel.ClickBehavior.ExpandAction ->
                        click.onClick(Expandable.fromView(view))
                    is OngoingActivityChipModel.ClickBehavior.ShowHeadsUpNotification ->
                        click.onClick()
                    is OngoingActivityChipModel.ClickBehavior.HideHeadsUpNotification ->
                        click.onClick()
                    is OngoingActivityChipModel.ClickBehavior.None -> {}
                }
            }
            else -> {}
        }
    }

    private fun noticeOf(thing: IslandThing.Live, cover: AngelCover) =
        thing.chip.notificationKey?.let { key -> cover.notices.firstOrNull { it.key == key } }

    private fun heightOf(thing: IslandThing, cover: AngelCover): Float =
        when (thing) {
            is IslandThing.Music -> 178f
            is IslandThing.Dial -> 168f
            is IslandThing.Torch -> BEAM_HEIGHT
            is IslandThing.Live ->
                if (kindOf(thing) == Kind.CALL || noticeOf(thing, cover)?.actions.isNullOrEmpty()) 84f
                else 134f
            else -> 84f
        }

    private enum class Kind(val color: Color) {
        CALL(Color(0xFF30D158)),
        TIMER(Color(0xFFFF9F0A)),
        RECORD(Color(0xFFFF453A)),
        SHARE(Color(0xFF64A8FF)),
        OTHER(Color.White),
    }

    private fun kindOf(thing: IslandThing.Live): Kind {
        val key = thing.key
        return when {
            key.startsWith("callChip") ||
                thing.chip.notificationKey?.contains("dialer") == true -> Kind.CALL
            key == "ScreenRecord" -> Kind.RECORD
            key == "ShareToApp" || key == "CastToOtherDevice" -> Kind.SHARE
            thing.chip.managingPackageName?.contains("clock") == true ||
                thing.chip.notificationKey?.contains("deskclock") == true -> Kind.TIMER
            else -> Kind.OTHER
        }
    }

    /** What goes before the camera. */
    @Composable
    private fun Lead(thing: IslandThing, size: Float) {
        when (thing) {
            is IslandThing.Music -> {
                val cover = thing.player.cover
                if (cover != null) {
                    Image(
                        cover,
                        null,
                        Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.26f).dp)),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Glyph(R.drawable.angel_glyph_note, size, Color(0xFFFF375F))
                }
            }
            is IslandThing.Live ->
                when (kindOf(thing)) {
                    Kind.CALL -> Glyph(R.drawable.angel_glyph_call, size, Kind.CALL.color)
                    Kind.TIMER -> Glyph(R.drawable.angel_glyph_timer, size, Kind.TIMER.color)
                    Kind.RECORD -> Recording(size)
                    Kind.SHARE -> Glyph(R.drawable.angel_glyph_mirror, size, Kind.SHARE.color)
                    Kind.OTHER ->
                        thing.icon?.let { Image(it, null, Modifier.size(size.dp)) }
                            ?: Glyph(R.drawable.angel_glyph_bell, size, Color.White)
                }
            is IslandThing.Charge -> Words(stringResource(R.string.angel_island_charging), 14.sp)
            is IslandThing.Headphones -> Glyph(R.drawable.angel_glyph_headphones, size, Color.White)
            is IslandThing.Low -> Words(stringResource(R.string.angel_island_low), 14.sp)
            is IslandThing.Ring -> Bell(thing.silent, size)
            is IslandThing.Quiet ->
                Glyph(R.drawable.angel_glyph_moon, size, if (thing.on) Calm else Color(0xFF8E8E93))
            is IslandThing.Link -> Glyph(R.drawable.angel_glyph_link, size, Color(0xFF30D158))
            is IslandThing.Dial -> {}
            is IslandThing.Torch -> Glyph(R.drawable.angel_glyph_torch, size, Color(0xFFE6DEFF))
        }
    }

    /** The bell that swings, and is crossed out when it goes silent. */
    @Composable
    private fun Bell(silent: Boolean, size: Float) {
        var time by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(Unit) {
            val from = androidx.compose.runtime.withFrameNanos { it }
            while (time < 1.1f) {
                time = androidx.compose.runtime.withFrameNanos { (it - from) / 1e9f }
            }
        }
        val swing = if (silent) 1f else 1.6f
        Box(
            Modifier.graphicsLayer {
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.1f)
                rotationZ = 22f * swing * sin(time * 24f) * (1.1f - time).coerceAtLeast(0f)
            }
        ) {
            val red = Color(0xFFFF453A)
            Glyph(R.drawable.angel_glyph_bell, size, if (silent) red else Color.White)
            if (silent) {
                val line = ((time - 0.15f) / 0.25f).coerceIn(0f, 1f)
                Canvas(Modifier.size(size.dp)) {
                    val from = Offset(this.size.width * 0.12f, this.size.height * 0.1f)
                    val to = Offset(this.size.width * 0.88f, this.size.height * 0.9f)
                    val end = from + (to - from) * line
                    if (line > 0) {
                        val cap = androidx.compose.ui.graphics.StrokeCap.Round
                        drawLine(Color.Black, from, end, 4.5.dp.toPx(), cap)
                        drawLine(red, from, end, 1.8.dp.toPx(), cap)
                    }
                }
            }
        }
    }

    @Composable
    private fun Recording(size: Float) {
        Canvas(Modifier.size(size.dp)) {
            drawCircle(Kind.RECORD.color, this.size.width * 0.26f)
            drawCircle(Kind.RECORD.color, this.size.width * 0.42f, style = Stroke(1.6.dp.toPx()))
        }
    }

    /** How much is left, in red when it is little. */
    @Composable
    private fun Battery(level: Int) {
        val color = if (level <= 20) Color(0xFFFF453A) else Color(0xFF30D158)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Words("${level}%", 14.sp, color)
            Spacer(Modifier.width(5.dp))
            Canvas(Modifier.size(25.dp, 12.dp)) {
                val body = Size(size.width - 3.dp.toPx(), size.height)
                val corner = CornerRadius(3.8.dp.toPx())
                drawRoundRect(color.copy(alpha = 0.38f), size = body, cornerRadius = corner)
                drawRoundRect(
                    color,
                    size = Size(body.width * level / 100f, body.height),
                    cornerRadius = corner,
                )
                drawRoundRect(
                    color.copy(alpha = 0.5f),
                    Offset(body.width + 1.dp.toPx(), size.height * 0.32f),
                    Size(2.dp.toPx(), size.height * 0.36f),
                    CornerRadius(1.dp.toPx()),
                )
            }
        }
    }

    /** What goes after the camera. */
    @Composable
    private fun Trail(thing: IslandThing, alone: Boolean, tall: Float) {
        when (thing) {
            is IslandThing.Music ->
                if (alone) Waves(thing.player.playing, thing.player.cover, tall * 0.62f)
            is IslandThing.Live -> if (alone) Time(thing, 13.sp)
            is IslandThing.Dial,
            is IslandThing.Torch -> {}
            is IslandThing.Charge -> Battery(thing.level)
            is IslandThing.Low -> Battery(thing.level)
            is IslandThing.Link -> {}
            is IslandThing.Quiet ->
                Words(
                    stringResource(
                        if (thing.on) R.string.angel_island_on else R.string.angel_island_off
                    ),
                    14.sp,
                    if (thing.on) Calm else Color(0xFF8E8E93),
                )
            is IslandThing.Headphones ->
                if (thing.level in 0..100) {
                    Canvas(Modifier.size((tall * 0.6f).dp)) {
                        val pen = Stroke(2.4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        val inset = pen.width / 2
                        val round = Size(size.width - pen.width, size.height - pen.width)
                        val color = if (thing.level <= 20) Color(0xFFFF453A) else Color(0xFF30D158)
                        drawArc(color.copy(alpha = 0.3f), 0f, 360f, false, Offset(inset, inset), round, style = pen)
                        drawArc(color, -90f, 3.6f * thing.level, false, Offset(inset, inset), round, style = pen)
                    }
                } else {
                    Words(thing.name, 13.sp)
                }
            is IslandThing.Ring ->
                Words(
                    stringResource(
                        if (thing.silent) R.string.angel_island_silent else R.string.angel_island_ring
                    ),
                    14.sp,
                    if (thing.silent) Color(0xFFFF453A) else Color.White,
                )
        }
    }

    /** The time or the words that the app has given. */
    @Composable
    private fun Time(thing: IslandThing.Live, size: TextUnit, weight: FontWeight = FontWeight.Medium) {
        val color = kindOf(thing).color
        when (val content = thing.chip.content) {
            is OngoingActivityChipModel.Content.Timer ->
                rememberChronometerState(
                        content.value,
                        content.format.toFormatter(),
                        content.timeSource,
                    )
                    .currentTimeText
                    // As iOS writes it, without the first zero.
                    ?.let { if (it.length > 4 && it[0] == '0') it.substring(1) else it }
                    ?.let { Words(it, size, color, weight) }
            is OngoingActivityChipModel.Content.Text -> Words(content.text, size, color, weight)
            is OngoingActivityChipModel.Content.TextVariants ->
                Words(content.textVariants.minByOrNull { it.length }.orEmpty(), size, color, weight)
            is OngoingActivityChipModel.Content.Countdown ->
                Words("${content.secondsUntilStarted}", size, color, weight)
            is OngoingActivityChipModel.Content.ShortTimeDelta -> {
                val minutes = (content.time - System.currentTimeMillis()) / 60000
                Words(stringResource(R.string.angel_island_minutes, abs(minutes)), size, color, weight)
            }
            is OngoingActivityChipModel.Content.IconOnly -> {}
        }
    }

    /** The bars that move with the music, in the color of its cover. */
    @Composable
    private fun Waves(playing: Boolean, cover: ImageBitmap?, size: Float) {
        val color = remember(cover) { cover?.let(::tone) ?: Color(0xFFFF375F) }
        var time by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(playing, awake) {
            // Thirty times in a second are enough for something so small.
            while (playing && awake) {
                time += 0.033f
                delay(33)
            }
        }
        val loud by animateFloatAsState(if (playing) 1f else 0f, tween(350), label = "loud")
        Canvas(Modifier.size((size * 1.05f).dp, (size * 0.9f).dp)) {
            val many = 6
            val pen = this.size.width / (many * 2 - 1)
            for (n in 0 until many) {
                val sway = sin(time * (5.1f + n * 1.3f) + n * 1.7f) * sin(time * (2.3f + n * 0.7f) + n)
                val shape = 1f - abs(n - 2.5f) * 0.16f
                val part = 0.16f + loud * shape * (0.34f + 0.5f * abs(sway))
                val high = this.size.height * part.coerceIn(0.16f, 1f)
                drawRoundRect(
                    color,
                    Offset(n * 2 * pen, (this.size.height - high) / 2),
                    Size(pen, high),
                    CornerRadius(pen / 2),
                )
            }
        }
    }

    /** The color of a picture, bright enough to be read over black. */
    private fun tone(cover: ImageBitmap): Color {
        val small =
            android.graphics.Bitmap.createScaledBitmap(
                cover.asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false),
                8,
                8,
                true,
            )
        val hsv = FloatArray(3)
        var best = floatArrayOf(0f, 0f, 1f)
        var most = -1f
        for (x in 0 until 8) for (y in 0 until 8) {
            android.graphics.Color.colorToHSV(small.getPixel(x, y), hsv)
            val worth = hsv[1] * (0.3f + hsv[2])
            if (worth > most) {
                most = worth
                best = hsv.clone()
            }
        }
        best[1] = best[1].coerceAtMost(0.75f)
        best[2] = best[2].coerceAtLeast(0.85f)
        return Color(android.graphics.Color.HSVToColor(best))
    }

    @Composable
    private fun Opened(thing: IslandThing, cover: AngelCover) {
        when (thing) {
            is IslandThing.Music -> Player(thing.player)
            is IslandThing.Torch -> AngelBeam(thing.torch)
            is IslandThing.Dial -> {
                val context = androidx.compose.ui.platform.LocalContext.current
                AngelDial { startTimer(context, it) }
            }
            is IslandThing.Live ->
                if (kindOf(thing) == Kind.CALL) Call(thing, cover) else Activity(thing, cover)
            else -> {}
        }
    }

    @Composable
    private fun Call(thing: IslandThing.Live, cover: AngelCover) {
        val notice = noticeOf(thing, cover)
        Row(
            Modifier.fillMaxSize().padding(horizontal = 17.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val face = notice?.person ?: notice?.icon
            if (face != null) {
                Image(face, null, Modifier.size(50.dp).clip(CircleShape), contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Time(thing, 14.sp, FontWeight.Normal)
                Words(notice?.title?.toString().orEmpty(), 18.sp, weight = FontWeight.SemiBold)
            }
            Box(
                Modifier.size(50.dp)
                    .background(Color(0xFFFF3B30), CircleShape)
                    .button(stringResource(R.string.angel_call_decline)) {
                        opened = null
                        notice?.let(cover::hangUp)
                    },
                Alignment.Center,
            ) {
                Glyph(R.drawable.angel_glyph_hang_up, 29f, Color.White)
            }
        }
    }

    @Composable
    private fun Activity(thing: IslandThing.Live, cover: AngelCover) {
        val notice = noticeOf(thing, cover)
        val color = kindOf(thing).color
        Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 14.dp)) {
            Row(
                Modifier.fillMaxWidth().height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Lead(thing, 30f)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Words(notice?.title?.toString().orEmpty(), 16.sp, weight = FontWeight.Medium)
                    val text = notice?.text?.toString().orEmpty()
                    if (text.isNotBlank()) Words(text, 14.sp, Color(0x99EBEBF5))
                }
                Time(thing, 36.sp, FontWeight.Light)
            }
            val actions = notice?.actions.orEmpty().take(3)
            if (actions.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    Arrangement.spacedBy(8.dp),
                ) {
                    for ((n, action) in actions.withIndex()) {
                        val ink = if (color == Color.White || n > 0) Color.White else color
                        Box(
                            Modifier.weight(1f)
                                .height(40.dp)
                                .background(ink.copy(alpha = 0.22f), CircleShape)
                                .button(action) { cover.act(notice!!, n) },
                            Alignment.Center,
                        ) {
                            Words(action, 15.sp, ink)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Player(player: AngelNowPlaying) {
        var at by remember { mutableLongStateOf(player.position()) }
        LaunchedEffect(player.playing, player.title) {
            at = player.position()
            while (player.playing) {
                delay(500)
                at = player.position()
            }
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val art = player.cover
                if (art != null) {
                    Image(
                        art,
                        null,
                        Modifier.size(56.dp).clip(RoundedCornerShape(13.dp)),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        Modifier.size(56.dp).background(Color(0xFF2C2C2E), RoundedCornerShape(13.dp)),
                        Alignment.Center,
                    ) {
                        Glyph(R.drawable.angel_glyph_note, 28f, Color(0xFF8E8E93))
                    }
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Words(player.title.orEmpty(), 16.sp, weight = FontWeight.SemiBold)
                    Words(player.artist.orEmpty(), 15.sp, Color(0x99EBEBF5))
                }
                Waves(player.playing, art, 24f)
            }
            Spacer(Modifier.height(12.dp))
            val length = player.length
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Words(clock(at), 11.sp, Color(0x99EBEBF5))
                Canvas(Modifier.weight(1f).padding(horizontal = 9.dp).height(6.dp)) {
                    val round = CornerRadius(size.height / 2)
                    drawRoundRect(Color(0x4DFFFFFF), cornerRadius = round)
                    if (length > 0) {
                        drawRoundRect(
                            Color.White,
                            size = Size(size.width * (at.toFloat() / length).coerceIn(0f, 1f), size.height),
                            cornerRadius = round,
                        )
                    }
                }
                Words("-" + clock((length - at).coerceAtLeast(0)), 11.sp, Color(0x99EBEBF5))
            }
            Row(
                Modifier.fillMaxWidth().weight(1f),
                Arrangement.spacedBy(38.dp, Alignment.CenterHorizontally),
                Alignment.CenterVertically,
            ) {
                Glyph(
                    R.drawable.angel_glyph_previous,
                    36f,
                    Color.White,
                    Modifier.button(stringResource(R.string.angel_island_previous), player::previous),
                )
                Glyph(
                    if (player.playing) R.drawable.angel_glyph_pause else R.drawable.angel_glyph_play,
                    44f,
                    Color.White,
                    Modifier.button(stringResource(R.string.angel_island_play), player::toggle),
                )
                Glyph(
                    R.drawable.angel_glyph_next,
                    36f,
                    Color.White,
                    Modifier.button(stringResource(R.string.angel_island_next), player::next),
                )
            }
        }
    }

    private fun clock(time: Long): String {
        val seconds = time / 1000
        return "%d:%02d".format(seconds / 60, seconds % 60)
    }

    @Composable
    private fun Glyph(icon: Int, size: Float, color: Color, modifier: Modifier = Modifier) =
        Image(painterResource(icon), null, modifier.size(size.dp), colorFilter = ColorFilter.tint(color))

    @Composable
    private fun Words(
        text: String,
        size: TextUnit,
        color: Color = Color.White,
        weight: FontWeight = FontWeight.Medium,
    ) =
        BasicText(
            text,
            style =
                TextStyle(
                    color = color,
                    fontSize = size,
                    fontWeight = weight,
                    fontFamily = fontFamily(AngelTheme.style[AngelOptions.TextFont]),
                    fontFeatureSettings = "tnum",
                ),
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
        )

    private fun Modifier.button(label: String, onClick: () -> Unit): Modifier =
        pointerInput(onClick) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (change.changedToUp()) {
                            change.consume()
                            onClick()
                            break
                        }
                        if (!change.pressed) break
                    }
                }
            }
            .semantics {
                contentDescription = label
                role = Role.Button
                onClick {
                    onClick()
                    true
                }
            }

    /** Everything that a finger does to the island. */
    @Composable
    private fun Modifier.touch(
        onPress: (Boolean) -> Unit,
        onTap: () -> Unit,
        onHold: () -> Unit,
        onAway: () -> Unit,
        onPull: () -> Unit,
        onPush: () -> Unit = {},
    ): Modifier {
        val press by rememberUpdatedState(onPress)
        val tap by rememberUpdatedState(onTap)
        val hold by rememberUpdatedState(onHold)
        val away by rememberUpdatedState(onAway)
        val pull by rememberUpdatedState(onPull)
        val push by rememberUpdatedState(onPush)
        return pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = true)
                press(true)
                var moved = Offset.Zero
                var done = false
                var held = false
                val end = down.uptimeMillis + 330
                var now = down.uptimeMillis
                while (true) {
                    val event =
                        if (held || done) awaitPointerEvent()
                        else withTimeoutOrNull((end - now).coerceAtLeast(1)) { awaitPointerEvent() }
                    if (event == null) {
                        held = true
                        hold()
                        continue
                    }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    now = change.uptimeMillis
                    moved += change.positionChange()
                    if (!change.pressed) {
                        if (!held && !done && !change.isConsumed) tap()
                        break
                    }
                    if (done || held) continue
                    val slop = viewConfiguration.touchSlop
                    if (abs(moved.x) > slop * 2.4f && abs(moved.x) > abs(moved.y)) {
                        done = true
                        away()
                    } else if (moved.y > slop * 1.5f) {
                        done = true
                        pull()
                    } else if (moved.y < -slop * 1.5f) {
                        done = true
                        push()
                    }
                }
                press(false)
            }
        }
    }

    private const val GAP = 6f
    private const val ROOM = 380
    private const val TORCH = "torch"
}
