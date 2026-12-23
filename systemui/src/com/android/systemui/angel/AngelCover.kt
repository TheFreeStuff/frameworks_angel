/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.MediaStore
import android.provider.Settings
import android.service.notification.NotificationStats
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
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
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.plugins.statusbar.StatusBarStateController
import com.android.systemui.res.R
import com.android.systemui.settings.UserTracker
import com.android.systemui.shade.NotificationShadeWindowView
import com.android.systemui.shade.data.repository.ShadeRepository
import com.android.systemui.statusbar.StatusBarState
import com.android.systemui.statusbar.notification.NotificationActivityStarter
import com.android.systemui.statusbar.notification.collection.GroupEntry
import com.android.systemui.statusbar.notification.collection.NotifCollection
import com.android.systemui.statusbar.notification.collection.NotifPipeline
import com.android.systemui.statusbar.notification.collection.NotificationEntry
import com.android.systemui.statusbar.notification.collection.PipelineEntry
import com.android.systemui.statusbar.notification.collection.notifcollection.DismissedByUserStats
import com.android.systemui.statusbar.notification.collection.render.NotificationVisibilityProvider
import com.android.systemui.statusbar.policy.FlashlightController
import com.android.systemui.statusbar.policy.KeyguardStateController
import dagger.Lazy
import java.util.concurrent.Executor
import javax.inject.Inject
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

    /** Where the sheet is, for the glass to know what it has behind. */
    internal var slide by mutableFloatStateOf(0f)
        private set

    private var enabled = false
    private var fraction = 0f
    private var controls = 0f
    private var doze = 0f
    private var leaving: ValueAnimator? = null
    private var lastUnlock = System.currentTimeMillis()

    private val sheet = SheetView(context)
    private val face = FaceView(context)
    private val root: View? by lazy { window.findViewById(R.id.keyguard_root_view) }
    private val stack: View? by lazy { window.findViewById(R.id.shared_notification_container) }

    /** Whether the shade, if it opens now, is the cover. */
    val takesShade: Boolean
        get() = enabled && !isLock && !AngelPanel.hidesNotices

    val isUp: Boolean
        get() = enabled && isShown

    override fun start() {
        AngelPanel.cover = this
        val scrim = window.findViewById<View>(R.id.scrim_notifications)
        window.addView(sheet, window.indexOfChild(scrim) + 1, fill())
        window.addView(face, window.indexOfChild(stack) + 1, fill())
        face.addView(ComposeView(context).apply { setContent { CoverFace(this@AngelCover) } }, fill())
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
                        refresh()
                    }
                    arrange()
                }

                override fun onDozeAmountChanged(linear: Float, eased: Float) {
                    doze = eased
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
            loadWallpaper()
            refresh()
        }
        enabled = now
        arrange()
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
                sheet.wallpaper = read
            }
        }
    }

    // Where it is

    /** The panel is open this much, from 0 to 1. */
    private fun expand(now: Float) {
        if (fraction == now) return
        fraction = now
        arrange()
    }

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
        if (open && !isShown) visit++
        isShown = open
        face.visibility = if (open) View.VISIBLE else View.INVISIBLE
        sheet.visibility = if (open && !isLock && leaving == null) View.VISIBLE else View.INVISIBLE
        if (open) {
            val height = window.height.toFloat()
            val y = if (leaving != null) face.translationY else (fraction - 1f) * height
            place(y)
            val controlled = if (isLock) (1f - controls * 2.5f).coerceIn(0f, 1f) else 1f
            face.alpha = if (isLock) (1f - doze) * controlled else 1f
        }
        // The ones of the system stay in their place, but nobody sees them.
        root?.transitionAlpha = if (enabled && isLock && doze < 1f) 0f else 1f
        val replaced = open || enabled && isLock && doze < 1f
        stack?.transitionAlpha = if (replaced) 0f else 1f
        stack?.visibility = if (replaced) View.INVISIBLE else View.VISIBLE
    }

    private fun place(y: Float) {
        face.translationY = y
        sheet.translationY = y
        slide = y
    }

    /** The lock is open: the cover goes up and leaves the home screen in sight. */
    private fun leave() {
        if (!enabled || !isLock || leaving != null || !isShown) return
        val from = face.translationY
        leaving =
            ValueAnimator.ofFloat(from, -window.height.toFloat()).apply {
                duration = 380
                interpolator = PathInterpolator(0.3f, 0f, 0.1f, 1f)
                addUpdateListener { place(it.animatedValue as Float) }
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
        notices = latest.flatMap(::unfold).map(::describe)
    }

    private fun unfold(entry: PipelineEntry): List<NotificationEntry> =
        when (entry) {
            is NotificationEntry -> listOf(entry)
            is GroupEntry -> entry.children.ifEmpty { listOfNotNull(entry.summary) }
            else -> emptyList()
        }

    private fun describe(entry: NotificationEntry): CoverNotice {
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
                    ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                    ?: extras.getCharSequence(Notification.EXTRA_TEXT)
                    ?: ""
            val large = notification.getLargeIcon()?.let(::draw)
            if (entry.ranking.isConversation) person = large else picture = large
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
        )
    }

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

    /** The wallpaper that comes down with the face when there is something else behind. */
    private class SheetView(context: Context) : View(context) {
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val corner = 40 * context.resources.displayMetrics.density

        var wallpaper: CoverWallpaper? = null
            set(value) {
                field = value
                dress()
            }

        init {
            clipToOutline = true
            outlineProvider =
                object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        // The upper corners are always out of the screen.
                        outline.setRoundRect(0, -corner.toInt(), view.width, view.height, corner)
                    }
                }
        }

        private fun dress() {
            val image = wallpaper
            paint.shader =
                if (image == null || width == 0) null
                else
                    BitmapShader(image.sharp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                        setLocalMatrix(image.matrix(image.sharp, width, height))
                    }
            invalidate()
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = dress()

        @SuppressLint("MissingSuperCall")
        override fun onDraw(canvas: Canvas) {
            if (paint.shader == null) canvas.drawColor(0xFF10131A.toInt())
            else canvas.drawPaint(paint)
        }
    }

    private companion object {
        const val ICON = 132
        const val REBIRTH_DELAY = 3000L
        const val CAMERA_SOURCE = android.app.StatusBarManager.CAMERA_LAUNCH_SOURCE_QUICK_AFFORDANCE
    }
}
