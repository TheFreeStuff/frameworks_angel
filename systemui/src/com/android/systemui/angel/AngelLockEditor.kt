/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.android.systemui.compose.ComposeInitializer
import java.util.concurrent.Executor
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.theangelos.ui.R
import org.theangelos.ui.components.AngelGlyph
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelSettings
import org.theangelos.ui.settings.AngelStyles
import org.theangelos.ui.settings.AngelTypeface
import org.theangelos.ui.theme.AngelTheme
import org.theangelos.ui.theme.fontFamily

/**
 * What comes out when the lock screen is held: the collection of them on black, and from there the
 * editor of each one, where everything that can be changed has a line around it.
 */
@SuppressLint("ViewConstructor")
internal class AngelLockEditor
private constructor(context: Context, private val background: Executor) : FrameLayout(context) {
    private val windows = context.getSystemService(WindowManager::class.java)!!
    private val handler = Handler(Looper.getMainLooper())

    /** What the pages show. It is the stored collection until something is being changed. */
    private var draft by mutableStateOf<LockLook?>(null)
    private var adding by mutableStateOf(false)
    /** The one that is ready, while the user says what the home screen gets. */
    private var ready by mutableStateOf<LockLook?>(null)
    /** The one whose home screen is being changed. */
    private var home by mutableStateOf<LockLook?>(null)
    /** Whether the lock screen and the home one are side by side, to choose which to change. */
    private var pair by mutableStateOf(false)
    /** Whether the modes are being shown, to link one to the lock screen. */
    private var linking by mutableStateOf(false)
    private var isOpen by mutableStateOf(true)
    /** The place of the one being edited. Past the end for a new one. */
    private var place by mutableStateOf(LockLooks.index)
    private val before = LockLooks.all.getOrNull(LockLooks.index)

    /** Hidden while the user is somewhere else choosing a picture. */
    private var away = false
    /** Whether they asked for more than one. */
    private var several = false

    private val photos =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                visibility = VISIBLE
                away = false
                val clip = intent.clipData ?: return
                val uri = clip.getItemAt(0)?.uri ?: return
                if (several) {
                    background.execute {
                        val files =
                            List(clip.itemCount) { clip.getItemAt(it).uri }
                                .mapNotNull { LockPapers.bring(context, it)?.substringAfter(':') }
                        if (files.isEmpty()) return@execute
                        handler.post {
                            begin(LockLook("mix:" + files.joinToString("|"), homeSoft = true))
                        }
                    }
                    return
                }
                background.execute {
                    val paper = LockPapers.bring(context, uri) ?: return@execute
                    handler.post {
                        val at = home
                        val now = draft
                        // Another picture for the one that is being changed.
                        if (at == null && now != null) draft = now.copy(paper = paper)
                        else if (at == null) begin(LockLook(paper, homeSoft = true))
                        else home = at.copy(home = paper, homeSoft = false)
                    }
                }
            }
        }

    /** The gesture to go home leaves everything as it was. */
    private val leaving =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_SCREEN_OFF) close()
                else if (intent.getStringExtra("reason") == "homekey" && !away) isOpen = false
            }
        }

    init {
        setBackgroundColor(0)
        addView(
            ComposeView(context).apply { setContent { AngelTheme { Everything() } } },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
    }

    override fun onAttachedToWindow() {
        ComposeInitializer.onAttachedToWindow(this)
        super.onAttachedToWindow()
        context.registerReceiver(
            photos,
            IntentFilter(PHOTO),
            android.Manifest.permission.WRITE_SECURE_SETTINGS,
            handler,
            Context.RECEIVER_EXPORTED,
        )
        context.registerReceiver(
            leaving,
            IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS).apply { addAction(Intent.ACTION_SCREEN_OFF) },
            null,
            handler,
            Context.RECEIVER_EXPORTED,
        )
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        context.unregisterReceiver(photos)
        context.unregisterReceiver(leaving)
        ComposeInitializer.onDetachedFromWindow(this)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_UP) back()
        return true
    }

    private fun back() {
        when {
            linking -> linking = false
            home != null -> home = null
            ready != null -> ready = null
            pair -> pair = false
            adding -> adding = false
            draft != null -> draft = null
            else -> isOpen = false
        }
    }

    private fun gone() {
        if (isAttachedToWindow) windows.removeView(this)
        current = null
    }

    private fun begin(look: LockLook) {
        adding = false
        place = LockLooks.all.size
        draft = look
    }

    private fun choosePhoto(many: Boolean = false) {
        away = true
        several = many
        visibility = GONE
        val intent =
            Intent(PICK)
                .setPackage("org.theangelos.studio")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("many", many)
        try {
            context.startActivity(intent)
        } catch (e: android.content.ActivityNotFoundException) {
            visibility = VISIBLE
            away = false
        }
    }

    /** Puts on the look [at] this place, and goes away. */
    private fun wear(at: Int) {
        LockLooks.wear(context, at)
        val look = LockLooks.current
        val same =
            before != null && before.paper == look.paper && before.filter == look.filter &&
                before.filterInk == look.filterInk && before.home == look.home &&
                before.homeSoft == look.homeSoft
        if (!same) background.execute { LockPapers.hang(context, look) }
        LockFocus.chosen(context, background, look)
        isOpen = false
    }

    /** Keeps it and puts it on. */
    private fun finish(look: LockLook) {
        val at = place
        ready = null
        LockLooks.put(context, at, look)
        wear(at)
    }

    // The places: the collection, the editor, the shop and the home screen

    @Composable
    private fun Everything() {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val full = Size(maxWidth.value, maxHeight.value)
            /** 1 when the lock screen takes the whole of the screen, 0 when it is a card. */
            val zoom = remember { Animatable(1f) }
            /** Without it the first thing seen would be the editor. */
            var settled by remember { mutableStateOf(false) }
            val editing = draft != null
            LaunchedEffect(editing, isOpen) {
                zoom.animateTo(if (editing || !isOpen) 1f else 0f, spring(0.86f, 240f))
                settled = true
                if (!isOpen) gone()
            }
            val chrome by
                animateFloatAsState(if (editing && isOpen) 1f else 0f, spring(1f, 300f), label = "chrome")
            Canvas(Modifier.fillMaxSize()) { drawRect(Color.Black) }
            Collection(full) { zoom.value }
            val look = draft ?: LockLooks.all.getOrNull(place) ?: LockLooks.current
            if (zoom.value > 0.001f || editing) {
                LockCard(
                    look,
                    full,
                    Modifier.graphicsLayer {
                        val s = CARD + (1f - CARD) * zoom.value
                        scaleX = s
                        scaleY = s
                        translationY = (1f - zoom.value) * RISE * size.height
                        shape = RoundedCornerShape((CORNER.dp / CARD))
                        clip = true
                    },
                )
            }
            if (chrome > 0.01f && draft != null) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = chrome }) { Editor(draft!!, full) }
            }
            AnimatedVisibility(
                adding,
                enter = slideInVertically(spring(0.92f, 280f)) { it },
                exit = slideOutVertically(spring(1f, 380f)) { it },
            ) {
                Shop()
            }
            Shown(LockLooks.all.getOrNull(place)?.takeIf { pair && isOpen }, slides = false) { PairChooser(it, full) }
            PairSheet(ready, full)
            FocusSheet()
            Shown(home?.takeIf { isOpen }, slides = false) { HomeEditor(it, full) }
        }
    }

    /** The modes of the phone, for the lock screen in the middle to go with one of them. */
    @Composable
    private fun FocusSheet() {
        if (linking) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { linking = false } })
        }
        Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
            AnimatedVisibility(
                linking && isOpen,
                enter = slideInVertically(spring(0.86f, 320f)) { it } + fadeIn(),
                exit = slideOutVertically(spring(1f, 420f)) { it } + fadeOut(),
            ) {
                val look = LockLooks.all.getOrNull(place)
                Column(
                    Modifier.padding(8.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(42.dp))
                        .background(Color(0xF5232529))
                        .pointerInput(Unit) { detectTapGestures {} }
                        .padding(top = 18.dp, bottom = 26.dp)
                ) {
                    PanelTitle(stringResource(R.string.angel_lock_link))
                    Spacer(Modifier.height(10.dp))
                    Column(Modifier.height(300.dp).verticalScroll(rememberScrollState())) {
                        for (mode in LockFocus.modes) {
                            val chosen = look?.focus == mode.id
                            Row(
                                Modifier.fillMaxWidth()
                                    .height(54.dp)
                                    .clickable(null, null, role = Role.RadioButton) {
                                        if (look == null) return@clickable
                                        // Each mode has only one.
                                        LockLooks.all.forEachIndexed { n, other ->
                                            if (n != place && other.focus == mode.id) {
                                                LockLooks.put(context, n, other.copy(focus = ""))
                                            }
                                        }
                                        LockLooks.put(context, place, look.copy(focus = if (chosen) "" else mode.id))
                                    }
                                    .padding(horizontal = 24.dp),
                                Arrangement.spacedBy(14.dp),
                                Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier.size(34.dp).background(Color(0xFF5E5CE6), CircleShape),
                                    Alignment.Center,
                                ) {
                                    AngelGlyph(R.drawable.angel_glyph_moon, Color.White, Modifier.size(19.dp))
                                }
                                AngelText(mode.name, Modifier.weight(1f), color = Color.White, size = 17.sp)
                                if (chosen) {
                                    AngelText("✓", color = Color(0xFF0A84FF), size = 19.sp, weight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /** Keeps what was there while it goes. */
    @Composable
    private fun Shown(look: LockLook?, slides: Boolean, content: @Composable (LockLook) -> Unit) {
        var last by remember { mutableStateOf(look) }
        if (look != null) last = look
        AnimatedVisibility(
            look != null,
            enter =
                if (slides) slideInVertically(spring(0.86f, 320f)) { it } + fadeIn()
                else fadeIn(spring(1f, 420f)),
            exit =
                if (slides) slideOutVertically(spring(1f, 420f)) { it } + fadeOut()
                else fadeOut(spring(1f, 420f)),
        ) {
            last?.let { content(it) }
        }
    }

    // The home screen that goes with it

    /** The home screen in small: the wallpaper and where the icons would be. */
    @Composable
    private fun HomeCard(look: LockLook, modifier: Modifier) {
        val paper by
            produceState<Bitmap?>(null, look.paper, look.filter, look.filterInk, look.home, look.homeSoft) {
                value = withContext(Dispatchers.IO) { LockPapers.homeOf(context, look) }
            }
        Canvas(modifier.background(Color(0xFF15161A))) {
            paper?.let {
                drawImage(
                    it.asImageBitmap(),
                    dstSize =
                        androidx.compose.ui.unit.IntSize(size.width.roundToInt(), size.height.roundToInt()),
                )
            }
            val side = size.width * 0.158f
            val pitch = size.width * 0.232f
            val left = (size.width - pitch * 3 - side) / 2
            for (row in 0..3) for (column in 0..3) {
                drawRoundRect(
                    Color.White.copy(alpha = 0.5f),
                    Offset(left + column * pitch, size.height * 0.1f + row * size.height * 0.115f),
                    Size(side, side),
                    androidx.compose.ui.geometry.CornerRadius(side * 0.27f),
                )
            }
            val gap = size.width * 0.042f
            val tall = size.height * 0.112f
            drawRoundRect(
                Color.White.copy(alpha = 0.24f),
                Offset(gap, size.height - gap - tall),
                Size(size.width - 2 * gap, tall),
                androidx.compose.ui.geometry.CornerRadius(tall * 0.46f),
            )
        }
    }

    /** A small lock screen next to a small home screen. */
    @Composable
    private fun Two(look: LockLook, full: Size, scale: Float, gap: Dp, onLock: () -> Unit, onHome: () -> Unit) {
        val shape = RoundedCornerShape((CORNER * scale * 1.1f).dp)
        val each = Modifier.size((full.width * scale).dp, (full.height * scale).dp).clip(shape)
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            Box(each.clickable(null, null, role = Role.Button, onClick = onLock), Alignment.Center) {
                LockCard(
                    look,
                    full,
                    Modifier.graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
                )
            }
            HomeCard(look, each.clickable(null, null, role = Role.Button, onClick = onHome))
        }
    }

    @Composable
    private fun PairChooser(look: LockLook, full: Size) {
        Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { pair = false } }) {
            AngelText(
                stringResource(R.string.angel_lock_customize_now),
                Modifier.align(Alignment.TopCenter).padding(top = 92.dp),
                color = Color.White,
                size = 17.sp,
                weight = FontWeight.SemiBold,
            )
            Column(
                Modifier.align(Alignment.Center),
                Arrangement.spacedBy(14.dp),
                Alignment.CenterHorizontally,
            ) {
                Two(
                    look,
                    full,
                    0.44f,
                    14.dp,
                    onLock = {
                        draft = look
                        pair = false
                    },
                    onHome = {
                        home = look
                        pair = false
                    },
                )
                Row(Modifier.width((full.width * 0.88f + 14).dp)) {
                    for (title in listOf(R.string.angel_lock_screen, R.string.angel_home_screen)) {
                        Box(Modifier.weight(1f), Alignment.Center) {
                            AngelText(stringResource(title), color = Color.White, size = 13.sp)
                        }
                    }
                }
            }
        }
    }

    /** After the lock screen is done, whether the home one goes with it. */
    @Composable
    private fun PairSheet(look: LockLook?, full: Size) {
        val dim by animateFloatAsState(if (look != null) 0.18f else 0f, label = "dim")
        if (look != null) {
            Box(
                Modifier.fillMaxSize()
                    .drawBehind { drawRect(Color.Black.copy(alpha = dim)) }
                    .pointerInput(Unit) { detectTapGestures { ready = null } }
            )
        }
        Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
            Shown(look?.takeIf { isOpen }, slides = true) { shown ->
                Column(
                    Modifier.padding(8.dp)
                        .fillMaxWidth()
                        .height((full.height * 0.47f).dp)
                        .panelGlass(shown, full, light = true)
                        .pointerInput(Unit) { detectTapGestures {} }
                        .padding(horizontal = 46.dp, vertical = 24.dp),
                    Arrangement.SpaceBetween,
                    Alignment.CenterHorizontally,
                ) {
                    Two(shown, full, 0.235f, 8.dp, onLock = { ready = null }) {
                        ready = null
                        home = shown
                    }
                    Box(
                        Modifier.fillMaxWidth()
                            .height(46.dp)
                            .background(Color(0xFF0A84FF), CircleShape)
                            .clickable(null, null, role = Role.Button) { finish(shown) },
                        Alignment.Center,
                    ) {
                        AngelText(
                            stringResource(R.string.angel_lock_pair),
                            color = Color.White,
                            size = 17.sp,
                            weight = FontWeight.Medium,
                        )
                    }
                    AngelText(
                        stringResource(R.string.angel_lock_home),
                        Modifier.clickable(null, null, role = Role.Button) {
                            ready = null
                            home = shown
                        },
                        color = Color(0xFF111214),
                        size = 17.sp,
                        weight = FontWeight.Medium,
                    )
                }
            }
        }
    }

    @Composable
    private fun HomeEditor(look: LockLook, full: Size) {
        val kind = look.home.substringBefore(':')
        /** Which of the two that have a color is showing them. */
        var inks by remember { mutableStateOf(false) }
        var last by remember { mutableStateOf("5B9BF5") }
        if (kind == "flat" || kind == "fade") last = look.home.substringAfter(':')
        val under by animateFloatAsState(if (inks) 0f else 1f, label = "under")
        fun change(next: LockLook) {
            home = next
        }
        Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { inks = false } }) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 26.dp).padding(top = 28.dp),
                Arrangement.SpaceBetween,
            ) {
                TopPill(stringResource(android.R.string.cancel)) { home = null }
                TopPill(stringResource(R.string.angel_edit_done)) { finish(look) }
            }
            HomeCard(
                look,
                Modifier.align(Alignment.TopCenter)
                    .padding(top = (full.height * 0.148f).dp)
                    .size((full.width * 0.66f).dp, (full.height * 0.66f).dp)
                    .clip(RoundedCornerShape(34.dp)),
            )
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp).graphicsLayer { alpha = under },
                Arrangement.spacedBy(17.dp),
                Alignment.CenterVertically,
            ) {
                HomeChoice(R.string.angel_home_pair, kind == LockLook.PAIR, onClick = {
                    inks = false
                    change(look.copy(home = LockLook.PAIR))
                }) {
                    // Half and half.
                    drawArc(Color.White, 90f, 180f, true, topLeft = Offset(size.width * 0.14f, size.height * 0.14f), size = size * 0.72f)
                    drawCircle(Color.White, size.width * 0.36f, style = Stroke(1.6.dp.toPx()))
                }
                val ink = Color((last.toLongOrNull(16) ?: 0L).toInt() or 0xFF000000.toInt())
                HomeChoice(R.string.angel_lock_color, kind == "flat", onClick = {
                    inks = kind != "flat" || !inks
                    change(look.copy(home = "flat:$last", homeSoft = false))
                }) {
                    drawCircle(ink)
                }
                HomeChoice(R.string.angel_home_gradient, kind == "fade", onClick = {
                    inks = kind != "fade" || !inks
                    change(look.copy(home = "fade:$last", homeSoft = false))
                }) {
                    drawCircle(Brush.verticalGradient(listOf(LockLook.shade(ink, 82), LockLook.shade(ink, 34))))
                }
                HomeChoice(R.string.angel_lock_photos, kind == "file", R.drawable.angel_glyph_picture, onClick = {
                    inks = false
                    choosePhoto()
                })
                Box(Modifier.size(1.dp, 34.dp).background(Color.White.copy(alpha = 0.3f)))
                HomeChoice(R.string.angel_home_blur, look.homeSoft, R.drawable.angel_glyph_drop, onClick = {
                    change(look.copy(homeSoft = !look.homeSoft))
                })
            }
            AnimatedVisibility(
                inks,
                Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(spring(0.86f, 320f)) { it } + fadeIn(),
                exit = slideOutVertically(spring(1f, 420f)) { it } + fadeOut(),
            ) {
                Column(
                    Modifier.padding(8.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(42.dp))
                        .background(Color(0xF22A2C31))
                        .pointerInput(Unit) { detectTapGestures {} }
                        .padding(vertical = 18.dp)
                ) {
                    var base by remember { mutableStateOf(0) }
                    var tone by remember { mutableStateOf(50) }
                    fun paint(ink: Color) {
                        val hex = String.format("%06X", ink.toArgb() and 0xFFFFFF)
                        val now = home ?: return
                        home = now.copy(home = now.home.substringBefore(':') + ":" + hex)
                    }
                    PanelTitle(
                        stringResource(if (kind == "fade") R.string.angel_home_gradient else R.string.angel_lock_color)
                    )
                    for (row in PALETTE.chunked(6)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 26.dp).padding(top = 18.dp),
                            Arrangement.SpaceBetween,
                        ) {
                            for (drop in row) {
                                Drop(Brush.linearGradient(listOf(drop, drop)), base == drop.toArgb(), "") {
                                    base = drop.toArgb()
                                    tone = 50
                                    paint(drop)
                                }
                            }
                        }
                    }
                    if (base != 0) {
                        Slider(tone, Color(base), Modifier.padding(top = 20.dp, bottom = 8.dp), onDone = {
                            paint(LockLook.shade(Color(base), tone))
                        }) {
                            tone = it
                        }
                    }
                }
            }
        }
    }

    /** One of the round buttons under the home screen, with its name. */
    @Composable
    private fun HomeChoice(
        title: Int,
        chosen: Boolean,
        glyph: Int = 0,
        onClick: () -> Unit,
        draw: (androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit)? = null,
    ) {
        val name = stringResource(title)
        val lit by animateFloatAsState(if (chosen) 1f else 0f, spring(1f, 500f), label = "lit")
        Column(
            Modifier.width(46.dp).clickable(null, null, role = Role.RadioButton, onClick = onClick),
            Arrangement.spacedBy(7.dp),
            Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(38.dp)
                    .border((2f * lit).dp, Color.White.copy(alpha = if (glyph == 0) lit else 0f), CircleShape)
                    .padding(if (glyph == 0) (4f * lit).dp else 0.dp),
                Alignment.Center,
            ) {
                if (draw != null) Canvas(Modifier.fillMaxSize()) { draw() }
                if (glyph != 0) {
                    val back = androidx.compose.ui.graphics.lerp(Color(0xFF1D1E22), Color.White, lit)
                    Box(Modifier.fillMaxSize().background(back, CircleShape), Alignment.Center) {
                        val ink = androidx.compose.ui.graphics.lerp(Color.White, Color.Black, lit)
                        AngelGlyph(glyph, ink, Modifier.size(19.dp))
                    }
                }
            }
            AngelText(name, color = Color.White, size = 10.sp, weight = FontWeight.SemiBold)
        }
    }

    /** The plate of a panel: what is under it, out of focus, and a veil. */
    @Composable
    private fun Modifier.panelGlass(look: LockLook, full: Size, light: Boolean, behind: GraphicsLayer? = null): Modifier {
        val blurred = rememberGraphicsLayer()
        val scene by
            produceState<CoverWallpaper?>(null, look.paper, look.filter, look.filterInk) {
                value =
                    withContext(Dispatchers.IO) {
                        val picture = LockPapers.lockOf(context, look)
                        CoverWallpaper(picture, CoverWallpaper.soften(picture))
                    }
            }
        var at by remember { mutableStateOf(Offset.Zero) }
        val density = LocalDensity.current
        val veil = if (light) 0xA6F4F6FA.toInt() else 0x8C2A2E36.toInt()
        val radius = with(density) { 42.dp.toPx() }
        return this.onGloballyPositioned { at = it.positionInRoot() }
            .drawBehind {
                val width = with(density) { full.width.dp.toPx() }
                val height = with(density) { full.height.dp.toPx() }
                val outline =
                    androidx.compose.ui.graphics.Path().apply {
                        addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                0f, 0f, size.width, size.height,
                                androidx.compose.ui.geometry.CornerRadius(radius),
                            )
                        )
                    }
                val soft = scene?.soft
                if (soft == null) {
                    drawPath(outline, Color(if (light) 0xFFB9BEC6 else 0xFF3A3E46))
                } else {
                    clipPath(outline) {
                        drawImage(
                            soft.asImageBitmap(),
                            dstOffset = IntOffset(-at.x.roundToInt(), -at.y.roundToInt()),
                            dstSize = androidx.compose.ui.unit.IntSize(width.roundToInt(), height.roundToInt()),
                        )
                    }
                }
                if (behind != null && !behind.isReleased && size.minDimension > 0f) {
                    val blur = 9.dp.toPx()
                    blurred.renderEffect = BlurEffect(blur, blur, TileMode.Decal)
                    blurred.record { translate(-at.x, -at.y) { drawLayer(behind) } }
                    clipPath(outline) { drawLayer(blurred) }
                }
                drawPath(outline, Color(veil))
                drawPath(
                    outline,
                    Brush.linearGradient(
                        0f to Color.White.copy(alpha = 0.5f),
                        0.32f to Color.White.copy(alpha = 0.12f),
                        0.68f to Color.White.copy(alpha = 0.12f),
                        1f to Color.White.copy(alpha = 0.4f),
                    ),
                    style = Stroke(1.dp.toPx()),
                )
            }
    }

    @Composable
    private fun Collection(full: Size, zoom: () -> Float) {
        val looks = LockLooks.all
        val pager = rememberPagerState(LockLooks.index) { LockLooks.all.size }
        val view = LocalView.current
        val scope = rememberCoroutineScope()
        LaunchedEffect(pager.currentPage) {
            if (draft == null && isOpen) place = pager.currentPage
        }
        LaunchedEffect(looks.size) {
            if (looks.isNotEmpty()) pager.scrollToPage(place.coerceIn(0, looks.lastIndex))
        }
        val width = (full.width * CARD).dp
        val height = (full.height * CARD).dp
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - zoom() }) {
            AngelText(
                stringResource(R.string.angel_lock_collection).uppercase(),
                Modifier.align(Alignment.TopCenter).padding(top = 92.dp),
                color = Color.White,
                size = 14.sp,
                weight = FontWeight.SemiBold,
            )
            HorizontalPager(
                pager,
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = ((full.width * (1 - CARD)) / 2).dp),
                pageSize = PageSize.Fixed(width),
                pageSpacing = 22.dp,
                beyondViewportPageCount = 1,
                key = { it },
            ) { index ->
                val look = LockLooks.all.getOrNull(index) ?: return@HorizontalPager
                val lift = remember(look) { Animatable(0f) }
                Box(
                    Modifier.fillMaxSize().offset(y = (full.height * RISE).dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // It waits under the card, which has to be pushed up to see it.
                    if (lift.value < -8f && LockLooks.all.size > 1) {
                        val name = stringResource(R.string.angel_lock_delete)
                        Box(
                            Modifier.align(Alignment.Center)
                                .offset(y = height / 2 - 44.dp)
                                .size(56.dp)
                                .background(Color(0xFFFF453A), CircleShape)
                                .semantics { contentDescription = name }
                                .clickable(null, null, role = Role.Button) {
                                    LockLooks.remove(context, index)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            AngelGlyph(R.drawable.angel_glyph_trash, Color.White, Modifier.size(24.dp))
                        }
                    }
                    Box(
                        Modifier.offset { IntOffset(0, lift.value.roundToInt()) }
                            .requiredSize(width, height)
                            .draggable(
                                rememberDraggableState { by ->
                                    scope.launch { lift.snapTo((lift.value + by).coerceIn(-420f, 0f)) }
                                },
                                Orientation.Vertical,
                                enabled = LockLooks.all.size > 1,
                                onDragStopped = {
                                    lift.animateTo(if (lift.value < -130f) -300f else 0f, spring(0.8f, 320f))
                                },
                            )
                            .clickable(null, null) {
                                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                place = index
                                wear(index)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        LockCard(
                            look,
                            full,
                            Modifier.graphicsLayer {
                                // The big one is over it, and would be seen twice.
                                alpha = if (zoom() > 0.001f && index == place) 0f else 1f
                                scaleX = CARD
                                scaleY = CARD
                                shape = RoundedCornerShape(CORNER.dp / CARD)
                                clip = true
                            },
                        )
                        if (zoom() < 0.001f) {
                            Box(
                                Modifier.matchParentSize()
                                    .border(0.8.dp, Color.White.copy(alpha = 0.26f), RoundedCornerShape(CORNER.dp))
                            )
                        }
                        val mode = LockFocus.modes.firstOrNull { it.id == look.focus }?.name
                        Row(
                            Modifier.align(Alignment.BottomCenter)
                                .padding(bottom = 34.dp)
                                .height(30.dp)
                                .background(Color(0x66303338), CircleShape)
                                .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                .clickable(null, null, role = Role.Button) {
                                    place = index
                                    linking = true
                                }
                                .padding(horizontal = 12.dp),
                            Arrangement.spacedBy(5.dp),
                            Alignment.CenterVertically,
                        ) {
                            AngelGlyph(
                                if (mode == null) R.drawable.angel_glyph_link else R.drawable.angel_glyph_moon,
                                Color.White,
                                Modifier.size(14.dp),
                            )
                            AngelText(
                                mode ?: stringResource(R.string.angel_lock_focus),
                                color = Color.White,
                                size = 13.sp,
                                weight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
            Column(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp),
                Arrangement.spacedBy(20.dp),
                Alignment.CenterHorizontally,
            ) {
                Dots(looks.size, pager.currentPage)
                Box(Modifier.fillMaxWidth()) {
                    Dark(
                        Modifier.align(Alignment.Center).size(176.dp, 50.dp),
                        stringResource(R.string.angel_lock_customize),
                        onClick = {
                            place = pager.currentPage
                            pair = true
                        },
                    ) {
                        AngelText(
                            stringResource(R.string.angel_lock_customize),
                            color = Color.White,
                            size = 17.sp,
                            weight = FontWeight.SemiBold,
                        )
                    }
                    Dark(
                        Modifier.align(Alignment.CenterEnd).padding(end = 44.dp).size(50.dp),
                        stringResource(R.string.angel_lock_new),
                        onClick = { adding = true },
                    ) {
                        AngelGlyph(R.drawable.angel_glyph_add, Color.White, Modifier.size(22.dp))
                    }
                }
            }
        }
    }

    /** A whole lock screen, drawn at its size. */
    @Composable
    private fun LockCard(look: LockLook, full: Size, modifier: Modifier) {
        val paper by
            produceState<Bitmap?>(LockPapers.find(look.paper), look.paper) {
                value = withContext(Dispatchers.IO) { LockPapers.load(context, look.paper) }
            }
        Box(modifier.requiredSize(full.width.dp, full.height.dp).background(Color(0xFF15161A))) {
            paper?.let { LockPicture(look, it) }
        }
    }

    // The editor

    private enum class Panel {
        CLOCK,
        COLOR,
        WIDGETS,
        EMOJI,
        TURN,
        LEFT,
        RIGHT,
    }

    @Composable
    private fun Editor(look: LockLook, full: Size) {
        var panel by remember { mutableStateOf<Panel?>(null) }
        val view = LocalView.current
        fun change(next: LockLook) {
            draft = next
        }
        val behind = rememberGraphicsLayer()
        var asks by remember { mutableStateOf(false) }
        Box(
            Modifier.fillMaxSize()
                // Swiping goes through the filters. Anything else closes the panel.
                .pointerInput(Unit) {
                    var way = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { way = 0f },
                        onDragEnd = {
                            val at = draft
                            if (at != null && kotlin.math.abs(way) > 60.dp.toPx()) {
                                val all = LockFilter.entries
                                val next = at.filter.ordinal + if (way < 0) 1 else -1
                                if (next in all.indices) {
                                    view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
                                    draft = at.copy(filter = all[next])
                                }
                            }
                        },
                    ) { _, by ->
                        way += by
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures {
                        panel = null
                        asks = false
                    }
                }
        ) {
            // The date, or the only line there is with the small clock.
            Framed(
                Modifier.padding(top = 78.dp).padding(horizontal = 14.dp).fillMaxWidth().height(32.dp),
                16.dp,
                stringResource(R.string.angel_lock_font),
                panel == Panel.CLOCK && look.mini,
            ) {
                panel = Panel.CLOCK
            }
            val fold by animateFloatAsState(if (look.mini) 1f else 0f, spring(1f, 270f), label = "fold")
            if (look.mini && fold < 0.99f) {
                Box(
                    Modifier.padding(top = 110.dp)
                        .padding(horizontal = 16.dp)
                        .fillMaxWidth()
                        .height(look.height.dp + 14.dp)
                        .graphicsLayer { alpha = 1f - fold }
                        .border(1.3.dp, Color.White.copy(alpha = 0.38f), RoundedCornerShape(14.dp))
                )
            }
            if (!look.mini) ClockFrame(look, panel == Panel.CLOCK, ::change) { panel = Panel.CLOCK }
            // The panels come over what is at the end of the screen, which is seen through them.
            val rest by animateFloatAsState(if (panel == null) 1f else 0f, label = "rest")
            Box(
                Modifier.fillMaxSize().drawWithContent {
                    behind.record { this@drawWithContent.drawContent() }
                    drawLayer(behind)
                }
            ) {
                val room =
                    if (look.widgetsUp) Modifier.align(Alignment.TopCenter).padding(top = look.widgetTop - 6.dp)
                    else Modifier.align(Alignment.BottomCenter).padding(bottom = 143.dp)
                if (panel == null || panel == Panel.WIDGETS) Framed(
                    room
                        .padding(horizontal = 16.dp)
                        .fillMaxWidth()
                        .height(90.dp),
                    16.dp,
                    stringResource(R.string.angel_lock_widgets),
                    panel == Panel.WIDGETS,
                ) {
                    panel = Panel.WIDGETS
                }
                if (panel == null || panel == Panel.WIDGETS) {
                    // Over the widgets, which are part of the picture, what takes them away.
                    val row =
                        if (look.widgetsUp) Modifier.align(Alignment.TopCenter).padding(top = look.widgetTop)
                        else Modifier.align(Alignment.BottomCenter).padding(bottom = 152.dp)
                    Row(row, Arrangement.spacedBy(10.dp)) {
                        for (id in look.widgets) {
                            Box(Modifier.size(if (LockWidgets.span(id) == 2) 154.dp else 72.dp, 72.dp)) {
                                Minus(Modifier.offset((-9).dp, (-9).dp), stringResource(LockWidgets.title(id))) {
                                    change(look.copy(widgets = look.widgets - id))
                                }
                            }
                        }
                    }
                }
                if (look.widgets.isEmpty() && (panel == null || panel == Panel.WIDGETS)) {
                    Row(
                        room.height(90.dp),
                        Arrangement.spacedBy(6.dp),
                        Alignment.CenterVertically,
                    ) {
                        PlusDisc(17.dp)
                        AngelText(
                            stringResource(R.string.angel_lock_widgets).uppercase(),
                            color = Color.White,
                            size = 13.sp,
                            weight = FontWeight.SemiBold,
                        )
                    }
                }
                val paperPanel =
                    when (look.paper.substringBefore(':')) {
                        EmojiPaper.KIND -> Panel.EMOJI
                        "mix" -> Panel.TURN
                        else -> null
                    }
                if (paperPanel != null) {
                    val name =
                        stringResource(
                            if (paperPanel == Panel.EMOJI) R.string.angel_lock_emoji
                            else R.string.angel_lock_shuffle
                        )
                    Box(
                        Modifier.align(Alignment.BottomStart)
                            .padding(bottom = 243.dp, start = 26.dp)
                            .size(36.dp)
                            .background(Color.Black.copy(alpha = 0.32f), CircleShape)
                            .border(0.8.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                            .semantics { contentDescription = name }
                            .clickable(null, null, role = Role.Button) { panel = paperPanel },
                        contentAlignment = Alignment.Center,
                    ) {
                        AngelGlyph(
                            if (paperPanel == Panel.EMOJI) R.drawable.angel_glyph_smile
                            else R.drawable.angel_glyph_shuffle,
                            Color.White,
                            Modifier.size(22.dp),
                        )
                    }
                }
                if (look.paper.startsWith("file:")) {
                    val small by
                        produceState<Bitmap?>(null, look.paper) {
                            value = withContext(Dispatchers.IO) { LockPapers.load(context, look.paper) }
                        }
                    val other = stringResource(R.string.angel_lock_photos)
                    Box(
                        Modifier.align(Alignment.BottomStart)
                            .padding(bottom = 246.dp, start = 35.dp)
                            .size(50.dp, 40.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .semantics { contentDescription = other }
                            .clickable(null, null, role = Role.Button) { choosePhoto() }
                    ) {
                        small?.let {
                            androidx.compose.foundation.Image(
                                it.asImageBitmap(),
                                null,
                                Modifier.fillMaxSize(),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            )
                        }
                    }
                    if (!look.filter.hasInk) {
                        More(Modifier.align(Alignment.BottomEnd).padding(bottom = 248.dp, end = 45.dp)) {
                            asks = !asks
                        }
                    }
                }
                if (look.filter.hasInk || look.paperInk != null) {
                    RoundGlyph(
                        Modifier.align(Alignment.BottomEnd).padding(bottom = 246.dp, end = 26.dp),
                        stringResource(R.string.angel_lock_background),
                    ) {
                        panel = Panel.COLOR
                    }
                }
                for (side in listOf(Panel.LEFT, Panel.RIGHT)) {
                    val isLeft = side == Panel.LEFT
                    val action = if (isLeft) look.left else look.right
                    val name =
                        stringResource(if (isLeft) R.string.angel_lock_left else R.string.angel_lock_right)
                    Box(
                        Modifier.align(if (isLeft) Alignment.BottomStart else Alignment.BottomEnd)
                            .padding(horizontal = 40.dp)
                            .padding(bottom = 52.dp)
                            .size(62.dp)
                    ) {
                        Framed(Modifier.fillMaxSize(), 31.dp, name, panel == side) { panel = side }
                        if (action != "none") {
                            Minus(Modifier.offset((-6).dp, (-6).dp), name) {
                                change(if (isLeft) look.copy(left = "none") else look.copy(right = "none"))
                            }
                        } else {
                            AngelGlyph(
                                R.drawable.angel_glyph_add,
                                Color.White,
                                Modifier.align(Alignment.Center).size(20.dp),
                            )
                        }
                    }
                }
                Column(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 58.dp),
                    Arrangement.spacedBy(12.dp),
                    Alignment.CenterHorizontally,
                ) {
                    AngelText(
                        stringResource(look.filter.title),
                        color = Color.White,
                        size = 15.sp,
                        weight = FontWeight.Medium,
                    )
                    Dots(LockFilter.entries.size, look.filter.ordinal)
                }
            }
            DepthMenu(asks && panel == null, Modifier.align(Alignment.BottomEnd))
            Row(
                Modifier.fillMaxWidth()
                    .padding(horizontal = 26.dp)
                    .padding(top = 28.dp)
                    .graphicsLayer { alpha = rest },
                Arrangement.SpaceBetween,
            ) {
                TopPill(stringResource(android.R.string.cancel)) { draft = null }
                val isNew = place >= LockLooks.all.size
                TopPill(stringResource(if (isNew) R.string.angel_lock_add else R.string.angel_edit_done)) {
                    panel = null
                    if (isNew) ready = look else finish(look)
                }
            }
            Panels(panel, look, full, behind, ::change) { panel = null }
        }
    }

    /** Around the figures, with the arc that makes them taller. */
    @Composable
    private fun ClockFrame(look: LockLook, chosen: Boolean, change: (LockLook) -> Unit, open: () -> Unit) {
        val density = LocalDensity.current
        val now by rememberUpdatedState(look)
        val name = stringResource(R.string.angel_lock_font)
        Box(
            Modifier.padding(top = 104.dp + 12.dp - 6.dp)
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .height(look.height.dp + 14.dp)
        ) {
            Framed(Modifier.fillMaxSize(), 14.dp, name, chosen, open)
            Canvas(
                Modifier.align(Alignment.BottomEnd).size(44.dp).pointerInput(Unit) {
                    var from = 0
                    var way = 0f
                    detectDragGestures(
                        onDragStart = {
                            from = now.height
                            way = 0f
                        }
                    ) { event, by ->
                        event.consume()
                        way += with(density) { by.y.toDp().value }
                        val next = (from + way).roundToInt().coerceIn(LockLook.LOWEST, LockLook.HIGHEST)
                        if (next != now.height) change(now.copy(height = next / 2 * 2))
                    }
                }
            ) {
                val r = 14.dp.toPx()
                drawArc(
                    Color.White.copy(alpha = 0.85f),
                    12f,
                    66f,
                    false,
                    Offset(size.width - 2 * r, size.height - 2 * r),
                    Size(2 * r, 2 * r),
                    style = Stroke(7.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
    }

    @Composable
    private fun BoxScope.Panels(
        panel: Panel?,
        look: LockLook,
        full: Size,
        behind: GraphicsLayer,
        change: (LockLook) -> Unit,
        close: () -> Unit,
    ) {
        var last by remember { mutableStateOf(Panel.CLOCK) }
        if (panel != null) last = panel
        AnimatedVisibility(
            panel != null,
            Modifier.align(Alignment.BottomCenter),
            // Measured: it stops without a bounce, and it is never see-through on its way.
            enter = slideInVertically(spring(1f, 270f)) { it },
            exit = slideOutVertically(spring(1f, 270f)) { it },
        ) {
            Column(
                Modifier.padding(6.7.dp)
                    .fillMaxWidth()
                    .panelGlass(look, full, light = false, behind)
                    .pointerInput(Unit) { detectTapGestures {} }
                    .then(
                        if (last == Panel.WIDGETS) Modifier.height((full.height * 0.545f).dp)
                        else Modifier.padding(vertical = 20.dp)
                    )
            ) {
                when (last) {
                    Panel.CLOCK -> ClockPanel(look, change)
                    Panel.COLOR -> ColorPanel(look, change)
                    Panel.WIDGETS -> WidgetPanel(look, change, close)
                    Panel.EMOJI -> EmojiPanel(look, change)
                    Panel.TURN -> TurnPanel(look, change)
                    Panel.LEFT ->
                        ActionPanel(look.left) {
                            change(look.copy(left = it))
                            close()
                        }
                    Panel.RIGHT ->
                        ActionPanel(look.right) {
                            change(look.copy(right = it))
                            close()
                        }
                }
            }
        }
    }

    @Composable
    private fun PanelTitle(text: String, start: @Composable () -> Unit = {}, end: @Composable () -> Unit = {}) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(34.dp)) {
            AngelText(
                text,
                Modifier.align(Alignment.Center),
                color = Color.White,
                size = 17.sp,
                weight = FontWeight.SemiBold,
            )
            Box(Modifier.align(Alignment.CenterStart)) { start() }
            Box(Modifier.align(Alignment.CenterEnd)) { end() }
        }
    }

    @Composable
    private fun ColumnScope.ClockPanel(look: LockLook, change: (LockLook) -> Unit) {
        val mini = stringResource(R.string.angel_lock_mini)
        /** Whether it is the scripts what can be chosen, and not the fonts. */
        var scripts by remember { mutableStateOf(false) }
        val world = stringResource(R.string.angel_lock_numerals)
        PanelTitle(
            stringResource(if (scripts) R.string.angel_lock_numerals else R.string.angel_lock_font),
            start = {
                Canvas(
                    Modifier.size(34.dp)
                        .semantics { contentDescription = world }
                        .clickable(null, null, role = Role.Button) { scripts = !scripts }
                        .padding(4.5.dp)
                ) {
                    globe()
                }
            },
        ) {
            // A line over a block: the small clock and the big one.
            Column(
                Modifier.size(34.dp)
                    .semantics { contentDescription = mini }
                    .clickable(null, null, role = Role.Switch) { change(look.copy(mini = !look.mini)) },
                Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                Alignment.CenterHorizontally,
            ) {
                val line = Modifier.size(22.dp, 6.dp)
                val block = Modifier.size(22.dp, 11.dp)
                val shape = RoundedCornerShape(3.dp)
                Box(
                    if (look.mini) line.background(Color.White, shape)
                    else line.border(1.5.dp, Color.White, shape)
                )
                Box(
                    if (look.mini) block.border(1.5.dp, Color.White, shape)
                    else block.background(Color.White, shape)
                )
            }
        }
        Row(
            Modifier.padding(top = 23.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 27.dp),
            Arrangement.spacedBy(22.dp),
        ) {
            if (scripts) {
                for (zero in LockLook.ZEROS) {
                    Box(
                        Modifier.size(74.dp, 61.dp)
                            .border(
                                1.5.dp,
                                Color.White.copy(alpha = if (zero == look.zero) 0.6f else 0f),
                                RoundedCornerShape(12.dp),
                            )
                            .clickable(null, null, role = Role.RadioButton) { change(look.copy(zero = zero)) },
                        contentAlignment = Alignment.Center,
                    ) {
                        AngelText("${zero + 1}${zero + 2}", color = Color.White, size = 40.sp, weight = FontWeight.Medium)
                    }
                }
            } else for (font in FONTS) {
                Box(
                    Modifier.size(74.dp, 61.dp)
                        .semantics { contentDescription = font.name.lowercase().replace('_', ' ') }
                        .border(
                            1.5.dp,
                            Color.White.copy(alpha = if (font == look.font) 0.6f else 0f),
                            RoundedCornerShape(12.dp),
                        )
                        .clickable(null, null, role = Role.RadioButton) {
                            change(look.copy(font = font))
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    AngelText(
                        "12",
                        color = Color.White,
                        size = 44.sp,
                        weight = FontWeight.Medium,
                        font = fontFamily(font),
                    )
                }
            }
        }
        AnimatedVisibility(!look.mini, enter = GROW, exit = SHRINK) {
            Slider(look.weight, Color.White, Modifier.padding(top = 15.dp), wedge = true) {
                change(look.copy(weight = it))
            }
        }
        Box(
            Modifier.padding(horizontal = 27.dp)
                .padding(top = 24.dp, bottom = 24.dp)
                .fillMaxWidth()
                .height(0.7.dp)
                .background(Color.White.copy(alpha = 0.14f))
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 27.dp),
            Arrangement.spacedBy(11.6.dp),
            Alignment.CenterVertically,
        ) {
            // The first one is no color: it comes from the wallpaper.
            Drop(
                Brush.linearGradient(listOf(Color(0xFF8FA9BF), Color(0xFFA8C2B0))),
                look.ink == 0,
                stringResource(R.string.angel_lock_auto),
            ) {
                change(look.copy(ink = 0))
            }
            for (ink in INKS) {
                Drop(Brush.linearGradient(listOf(ink, ink)), look.ink == ink.toArgb(), "") {
                    change(look.copy(ink = ink.toArgb()))
                }
            }
        }
        AnimatedVisibility(look.ink != 0, enter = GROW, exit = SHRINK) {
            var last by remember { mutableStateOf(look.ink) }
            if (look.ink != 0) last = look.ink
            InkSlider(100 - look.tone, Color(last), Modifier.padding(top = 24.dp)) {
                change(look.copy(tone = 100 - it))
            }
        }
        AnimatedVisibility(!look.mini && !look.solid, enter = GROW, exit = SHRINK) {
            Slider(look.veil, Color.White, Modifier.padding(top = 24.dp)) { change(look.copy(veil = it)) }
        }
        AnimatedVisibility(!look.mini, enter = GROW, exit = SHRINK) {
            Row(Modifier.padding(top = 26.dp).padding(horizontal = 62.dp).height(39.dp)) {
                for (solid in listOf(false, true)) {
                    Box(
                        Modifier.weight(1f)
                            .fillMaxSize()
                            .background(
                                Color.White.copy(alpha = if (look.solid == solid) 0.16f else 0f),
                                CircleShape,
                            )
                            .clickable(null, null, role = Role.Tab) { change(look.copy(solid = solid)) },
                        contentAlignment = Alignment.Center,
                    ) {
                        AngelText(
                            stringResource(if (solid) R.string.angel_lock_solid else R.string.angel_lock_glass),
                            color = Color.White.copy(alpha = if (look.solid == solid) 1f else 0.6f),
                            size = 14.sp,
                            weight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
        AnimatedVisibility(look.mini, enter = GROW, exit = SHRINK) { Spacer(Modifier.height(18.dp)) }
    }

    @Composable
    private fun ColumnScope.ColorPanel(look: LockLook, change: (LockLook) -> Unit) {
        val drawn = look.paperInk != null && !look.filter.hasInk
        val now = look.paperInk?.takeIf { drawn } ?: look.filterInk
        fun paint(ink: Int) =
            change(if (drawn) look.withPaperInk(ink) else look.copy(filterInk = ink))
        PanelTitle(stringResource(R.string.angel_lock_background))
        /** The one that was touched, which the slider makes lighter or darker. */
        var base by remember { mutableStateOf(now) }
        var tone by remember { mutableStateOf(50) }
        for (row in PALETTE.chunked(6)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 26.dp).padding(top = 18.dp),
                Arrangement.SpaceBetween,
            ) {
                for (ink in row) {
                    Drop(Brush.linearGradient(listOf(ink, ink)), base == ink.toArgb(), "") {
                        base = ink.toArgb()
                        tone = 50
                        paint(base)
                    }
                }
            }
        }
        // A drawn wallpaper takes a while, so it waits for the finger to be done.
        Slider(tone, Color(base), Modifier.padding(top = 20.dp, bottom = 8.dp), onDone = {
            paint(LockLook.shade(Color(base), tone).toArgb())
        }) {
            tone = it
        }
    }

    /** Up to six emojis, and how they are laid out. */
    @Composable
    private fun ColumnScope.EmojiPanel(look: LockLook, change: (LockLook) -> Unit) {
        val paper = EmojiPaper.of(look.paper) ?: return
        fun set(signs: List<String> = paper.signs, layout: EmojiLayout = paper.layout) =
            change(look.copy(paper = EmojiPaper(paper.hex, layout, signs).toString()))
        PanelTitle(stringResource(R.string.angel_lock_emoji))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 26.dp).padding(top = 14.dp).height(48.dp)
                .background(Color.White.copy(alpha = 0.12f), CircleShape),
            Arrangement.Center,
            Alignment.CenterVertically,
        ) {
            for (sign in paper.signs) {
                AngelText(
                    sign,
                    Modifier.clickable(null, null, enabled = paper.signs.size > 1, role = Role.Button) {
                            set(paper.signs - sign)
                        }
                        .padding(horizontal = 7.dp),
                    size = 27.sp,
                )
            }
        }
        Row(
            Modifier.padding(top = 14.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 22.dp),
            Arrangement.spacedBy(6.dp),
        ) {
            for (column in EMOJIS.chunked(4)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (sign in column) {
                        val on = sign in paper.signs
                        Box(
                            Modifier.size(44.dp)
                                .background(Color.White.copy(alpha = if (on) 0.22f else 0f), RoundedCornerShape(12.dp))
                                .clickable(null, null, role = Role.Checkbox) {
                                    if (on) {
                                        if (paper.signs.size > 1) set(paper.signs - sign)
                                    } else {
                                        set((paper.signs + sign).takeLast(EmojiPaper.MOST))
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            AngelText(sign, size = 29.sp)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(top = 14.dp), Arrangement.spacedBy(8.dp)) {
            for (layout in EmojiLayout.entries) {
                val on = layout == paper.layout
                val name = stringResource(layout.title)
                Box(
                    Modifier.weight(1f)
                        .height(44.dp)
                        .background(Color.White.copy(alpha = if (on) 1f else 0.14f), RoundedCornerShape(14.dp))
                        .semantics { contentDescription = name }
                        .clickable(null, null, role = Role.RadioButton) { set(layout = layout) },
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.size(28.dp)) { pattern(layout, if (on) Color.Black else Color.White) }
                }
            }
        }
    }

    /** When the next picture comes. */
    @Composable
    private fun ColumnScope.TurnPanel(look: LockLook, change: (LockLook) -> Unit) {
        PanelTitle(stringResource(R.string.angel_lock_shuffle))
        for (turn in LockTurn.entries) {
            Row(
                Modifier.fillMaxWidth()
                    .clickable(null, null, role = Role.RadioButton) { change(look.copy(turn = turn)) }
                    .padding(horizontal = 26.dp)
                    .height(48.dp),
                Arrangement.SpaceBetween,
                Alignment.CenterVertically,
            ) {
                AngelText(stringResource(turn.title), color = Color.White, size = 17.sp)
                if (turn == look.turn) {
                    Canvas(Modifier.size(15.dp, 12.dp)) {
                        val pen = 2.2.dp.toPx()
                        val low = Offset(size.width * 0.36f, size.height)
                        drawLine(Color.White, Offset(0f, size.height * 0.55f), low, pen, StrokeCap.Round)
                        drawLine(Color.White, low, Offset(size.width, 0f), pen, StrokeCap.Round)
                    }
                }
            }
        }
    }

    /** The apps that have widgets, and those of the one that is touched. */
    @Composable
    private fun ColumnScope.WidgetPanel(look: LockLook, change: (LockLook) -> Unit, close: () -> Unit) {
        var app by remember { mutableStateOf<LockWidgets.App?>(null) }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Crossfade(app, Modifier.fillMaxSize(), tween(220), label = "app") { shown ->
                if (shown == null) WidgetApps { app = it }
                else WidgetSheet(shown, look, change) { close() }
            }
        }
    }

    @Composable
    private fun WidgetApps(open: (LockWidgets.App) -> Unit) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(top = 5.dp).size(50.dp, 4.5.dp).background(Color.White.copy(alpha = 0.5f), CircleShape))
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 64.dp)) {
                for (app in LockWidgets.APPS) {
                    val name = app.name(context)
                    Row(
                        Modifier.fillMaxWidth()
                            .height(69.dp)
                            .clickable(null, null, role = Role.Button) { open(app) }
                            .padding(start = 27.dp),
                        Arrangement.spacedBy(16.dp),
                        Alignment.CenterVertically,
                    ) {
                        WidgetAppIcon(app, 46.dp)
                        AngelText(name, color = Color.White, size = 17.sp, weight = FontWeight.Medium)
                    }
                }
            }
        }
    }

    @Composable
    private fun WidgetSheet(app: LockWidgets.App, look: LockLook, change: (LockLook) -> Unit, close: () -> Unit) {
        val dark = Color(0xFF111114)
        val away = stringResource(R.string.angel_lock_close)
        val used = look.widgets.sumOf { LockWidgets.span(it) }
        val view = LocalView.current
        Column(
            Modifier.fillMaxSize().background(Color(0xFFF1EFF4), RoundedCornerShape(42.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(top = 18.dp).height(42.dp)) {
                Row(
                    Modifier.align(Alignment.CenterStart),
                    Arrangement.spacedBy(14.dp),
                    Alignment.CenterVertically,
                ) {
                    WidgetAppIcon(app, 31.dp)
                    AngelText(app.name(context), color = dark, size = 16.sp, weight = FontWeight.Medium)
                }
                Canvas(
                    Modifier.align(Alignment.CenterEnd)
                        .size(34.dp)
                        .semantics { contentDescription = away }
                        .clickable(null, null, role = Role.Button, onClick = close)
                        .padding(9.dp)
                ) {
                    val line = 2.dp.toPx()
                    drawLine(dark, Offset.Zero, Offset(size.width, size.height), line, StrokeCap.Round)
                    drawLine(dark, Offset(size.width, 0f), Offset(0f, size.height), line, StrokeCap.Round)
                }
            }
            AngelText(
                stringResource(app.title),
                Modifier.padding(top = 20.dp),
                color = dark,
                size = 25.sp,
                weight = FontWeight.Bold,
            )
            AngelText(
                stringResource(app.about),
                Modifier.padding(top = 5.dp).padding(horizontal = 24.dp),
                color = Color(0xFF8A8A8E),
                size = 15.sp,
                align = TextAlign.Center,
            )
            Row(Modifier.weight(1f), Arrangement.spacedBy(19.dp), Alignment.CenterVertically) {
                for (id in app.widgets) {
                    val on = id in look.widgets
                    val fits = !on && used + LockWidgets.span(id) <= 4
                    val plate = RoundedCornerShape(10.dp)
                    Box(
                        Modifier.graphicsLayer { alpha = if (fits || on) 1f else 0.4f }
                            .shadow(12.dp, plate, clip = false)
                            .background(Brush.verticalGradient(listOf(Color(0xFF8B898E), Color(0xFF69676C))), plate)
                            .clickable(null, null, enabled = fits, role = Role.Button) {
                                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                change(look.copy(widgets = look.widgets + id))
                            }
                    ) {
                        LockWidget(id, Modifier.height(72.dp))
                    }
                }
            }
            AngelText(
                stringResource(R.string.angel_lock_tap),
                Modifier.padding(bottom = 88.dp),
                color = Color(0xFF8A8A8E),
                size = 15.sp,
            )
        }
    }

    @Composable
    private fun WidgetAppIcon(app: LockWidgets.App, side: Dp) {
        val icon by
            produceState<Bitmap?>(null, app) {
                value = withContext(Dispatchers.IO) { app.icon(context)?.toBitmap(160, 160) }
            }
        val picture = icon
        val shape = RoundedCornerShape(side * 0.235f)
        if (picture != null) {
            androidx.compose.foundation.Image(picture.asImageBitmap(), null, Modifier.size(side).clip(shape))
            return
        }
        // The one of the battery is not an app here.
        Canvas(Modifier.size(side).background(Brush.verticalGradient(listOf(Color(0xFF54D66A), Color(0xFF2DB54B))), shape)) {
            val wide = size.width * 0.56f
            val high = size.height * 0.29f
            drawRoundRect(
                Color.White,
                Offset((size.width - wide) / 2 - size.width * 0.02f, (size.height - high) / 2),
                Size(wide, high),
                androidx.compose.ui.geometry.CornerRadius(high * 0.33f),
            )
            drawRoundRect(
                Color.White.copy(alpha = 0.8f),
                Offset((size.width + wide) / 2, size.height * 0.45f),
                Size(size.width * 0.03f, size.height * 0.1f),
                androidx.compose.ui.geometry.CornerRadius(size.width * 0.015f),
            )
        }
    }

    @Composable
    private fun ColumnScope.ActionPanel(chosen: String, pick: (String) -> Unit) {
        PanelTitle(stringResource(R.string.angel_lock_control))
        for (row in LockActions.ALL.chunked(4)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(top = 18.dp)) {
                for (action in row) {
                    Column(
                        Modifier.weight(1f).clickable(null, null, role = Role.RadioButton) {
                            pick(action.id)
                        },
                        Arrangement.spacedBy(6.dp),
                        Alignment.CenterHorizontally,
                    ) {
                        val on = action.id == chosen
                        Box(
                            Modifier.size(58.dp)
                                .background(Color.White.copy(alpha = if (on) 1f else 0.14f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            AngelGlyph(
                                action.glyph,
                                if (on) Color.Black else Color.White,
                                Modifier.size(26.dp),
                            )
                        }
                        AngelText(
                            stringResource(action.title),
                            color = Color.White,
                            size = 12.sp,
                            maxLines = 1,
                            align = TextAlign.Center,
                        )
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    // The shop

    @Composable
    private fun Shop() {
        Column(
            Modifier.fillMaxSize()
                .background(Color(0xFF050506))
                .pointerInput(Unit) { detectTapGestures {} }
                .verticalScroll(rememberScrollState())
                .padding(bottom = 60.dp)
        ) {
            Box(Modifier.padding(start = 26.dp, top = 44.dp)) {
                TopPill(stringResource(android.R.string.cancel)) { adding = false }
            }
            Row(
                Modifier.padding(top = 26.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                Arrangement.spacedBy(0.dp),
            ) {
                ShopButton(stringResource(R.string.angel_lock_photos), ::choosePhoto) { petals() }
                ShopButton(stringResource(R.string.angel_lock_shuffle), { choosePhoto(many = true) }) { shuffled() }
                ShopButton(stringResource(R.string.angel_lock_emoji), {
                    begin(LockLook(EmojiPaper("F2C94C", EmojiLayout.MEDIUM, listOf("😀", "🎾")).toString()))
                }) {
                    ball(Offset(size.width * 0.28f, size.height * 0.30f), size.width * 0.23f, Color(0xFFC7E04B))
                    ball(Offset(size.width * 0.64f, size.height * 0.64f), size.width * 0.31f, Color(0xFFFFC93C))
                    val eye = size.width * 0.035f
                    drawCircle(Color(0xFF4A3000), eye, Offset(size.width * 0.54f, size.height * 0.57f))
                    drawCircle(Color(0xFF4A3000), eye, Offset(size.width * 0.74f, size.height * 0.57f))
                    drawArc(
                        Color(0xFF4A3000), 15f, 150f, true,
                        Offset(size.width * 0.47f, size.height * 0.49f), Size(size.width * 0.34f, size.height * 0.34f),
                    )
                }
                ShopButton(stringResource(R.string.angel_lock_color), { begin(LockLook("plain:B57BF5")) }) {
                    drawCircle(
                        Brush.verticalGradient(listOf(Color(0xFFA36BF2), Color(0xFFF08FA0), Color(0xFFFFD04F))),
                        size.width * 0.42f,
                    )
                }
                ShopButton(stringResource(R.string.angel_lock_sky), { begin(LockLook("sky:earth")) }) {
                    val line = Stroke(1.dp.toPx())
                    for (n in 1..3) drawCircle(Color.White.copy(alpha = 0.35f), size.width * 0.15f * n, style = line)
                    drawCircle(Color(0xFFFFB347), size.width * 0.07f)
                    drawCircle(Color(0xFF6FB7FF), size.width * 0.05f, Offset(size.width * 0.72f, size.height * 0.30f))
                    drawCircle(Color(0xFFE98A5B), size.width * 0.04f, Offset(size.width * 0.12f, size.height * 0.70f))
                }
            }
            ShopSection(
                R.string.angel_lock_featured,
                null,
                listOf(
                    LockLook("plain:F2784B") to R.string.angel_lock_color,
                    LockLook("folds:D8A94A", height = 230) to R.string.angel_lock_folds,
                    LockLook("sky:earth") to R.string.angel_lock_earth,
                ),
            )
            ShopSection(
                R.string.angel_lock_folds,
                R.string.angel_lock_folds_about,
                OFFERED.map { LockLook("folds:$it", height = 230) to 0 },
            )
            ShopSection(
                R.string.angel_lock_sky,
                R.string.angel_lock_sky_about,
                listOf(
                    LockLook("sky:earth") to R.string.angel_lock_earth,
                    LockLook("sky:moon") to R.string.angel_lock_moon,
                ),
            )
            ShopSection(
                R.string.angel_lock_emoji,
                R.string.angel_lock_emoji_about,
                listOf(
                    EmojiPaper("8FBFD6", EmojiLayout.MEDIUM, listOf("🐙", "🐚", "🐠")),
                    EmojiPaper("E98A84", EmojiLayout.RINGS, listOf("🍓", "🍒", "🍉")),
                    EmojiPaper("A0D98A", EmojiLayout.SPIRAL, listOf("🌵", "🌼", "🐸")),
                    EmojiPaper("2A2D36", EmojiLayout.LARGE, listOf("👻", "🎃")),
                )
                    .map { LockLook(it.toString()) to 0 },
            )
            ShopSection(
                R.string.angel_lock_color,
                R.string.angel_lock_color_about,
                OFFERED.map { LockLook("plain:$it") to 0 },
            )
        }
    }

    @Composable
    private fun ShopSection(title: Int, about: Int?, looks: List<Pair<LockLook, Int>>) {
        AngelText(
            stringResource(title),
            Modifier.padding(start = 32.dp, top = 24.dp, bottom = if (about == null) 8.dp else 3.dp),
            color = Color.White,
            size = 20.sp,
            weight = FontWeight.Bold,
        )
        if (about != null) {
            AngelText(
                stringResource(about),
                Modifier.padding(start = 32.dp, end = 32.dp, bottom = 8.dp),
                color = Color.White.copy(alpha = 0.92f),
                size = 14.sp,
            )
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 32.dp),
            Arrangement.spacedBy(14.dp),
        ) {
            for ((look, name) in looks) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ShopCard(look)
                    if (name != 0) {
                        AngelText(
                            stringResource(name),
                            Modifier.padding(top = 5.dp),
                            color = Color.White,
                            size = 13.sp,
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun ShopCard(look: LockLook) {
        val picture by
            produceState<Bitmap?>(null, look.paper) {
                value =
                    withContext(Dispatchers.IO) {
                        Bitmap.createScaledBitmap(LockPapers.load(context, look.paper), 270, 600, true)
                    }
            }
        Box(
            Modifier.size(100.dp, 217.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(Color(0xFF1C1D21))
                .clickable(null, null, role = Role.Button) { begin(look) }
        ) {
            picture?.let { small ->
                val image = remember(small) { small.asImageBitmap() }
                Canvas(Modifier.fillMaxSize()) {
                    drawImage(
                        image,
                        dstSize =
                            androidx.compose.ui.unit.IntSize(size.width.roundToInt(), size.height.roundToInt()),
                    )
                }
            }
            // The figures of each one, as tall as they will be.
            val tall = look.height > 170
            AngelText(
                "9:41",
                Modifier.align(Alignment.TopCenter).padding(top = if (tall) 38.dp else 24.dp).graphicsLayer {
                    scaleY = if (tall) 2.1f else 1f
                },
                color = Color.White.copy(alpha = if (tall) 0.62f else 0.85f),
                size = 33.sp,
                weight = if (tall) FontWeight.Medium else FontWeight.SemiBold,
                font = fontFamily(AngelTypeface.INTER),
            )
        }
    }

    companion object {
        private const val PHOTO = "org.theangelos.action.LOCK_PHOTO"
        private const val PICK = "org.theangelos.action.PICK_LOCK_PHOTO"
        private const val CARD = 0.68f
        /** How much higher than the middle the cards are, of the height. */
        private const val RISE = -0.012f
        private const val CORNER = 42

        private val FONTS =
            listOf(
                AngelTypeface.INTER,
                AngelTypeface.OUTFIT,
                AngelTypeface.ALEGREYA_SANS,
                AngelTypeface.ALEGREYA,
                AngelTypeface.FELL,
                AngelTypeface.POSTER,
                AngelTypeface.PIXEL,
                AngelTypeface.CAVEAT,
            )
        private val PALETTE =
            listOf(
                0xFF3EC5F5, 0xFF5B9BF5, 0xFFA9A2F7, 0xFFB57BF5, 0xFFE07ABF, 0xFFE98A84,
                0xFFE99A7C, 0xFFE5B56B, 0xFFE3CB62, 0xFFE0E38A, 0xFFC6E384, 0xFFA0D98A,
                0xFFA3CDBF, 0xFF8FBFD6, 0xFFB5AEDB, 0xFFB4B7BD, 0xFFE6E9F2, 0xFF08080A,
            )
                .map { Color(it) }
        private val INKS = listOf(Color(0xFF08080A), Color.White) + PALETTE.dropLast(2)
        private val EMOJIS =
            ("😀 😍 😎 🥳 😂 🥹 😴 🤖 👻 🎃 💀 👽 🐙 🐠 🐚 🐸 🐶 🐱 🦊 🐼 🦄 🐝 🦋 🐢 🌵 🌼 🌸 🌻 🍀 🍄 🌈 ⭐ " +
                    "🌙 ☀️ ⚡ 🔥 💧 ❄️ ❤️ 💜 🍓 🍒 🍉 🍋 🍑 🥑 🍕 🍩 🍦 ☕ 🎾 ⚽ 🏀 🎮 🎧 🎸 🎨 🚀 ✈️ 🏝️ 💎 👑 🎁 🎄")
                .split(' ')
        private val OFFERED = listOf("5B9BF5", "B57BF5", "D8A94A", "C9CDD6", "E9807A", "4FB59B", "2A2D36")

        private var current: AngelLockEditor? = null
        private var asked = false

        /** Asked from the home screen or from Settings. */
        const val ASKED = "org.theangelos.action.LOCK_SCREENS"

        /** Listens to who asks for the collection from another app. */
        fun listen(context: Context, background: Executor) {
            context.registerReceiver(
                object : android.content.BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) =
                        // The one of the shade would hang it from there, where nothing is seen
                        // while the shade is closed.
                        open(context.applicationContext, background)
                },
                IntentFilter(ASKED),
                android.Manifest.permission.WRITE_SECURE_SETTINGS,
                Handler(Looper.getMainLooper()),
                Context.RECEIVER_EXPORTED,
            )
        }

        /** Shows the collection over everything. */
        fun open(context: Context, background: Executor) {
            if (current != null || asked) return
            asked = true
            LockLooks.load(context)
            val handler = Handler(Looper.getMainLooper())
            background.execute {
                val first = LockLooks.adopt(context)
                (first ?: LockLooks.current).let { LockPapers.load(context, it.paper) }
                handler.post {
                    asked = false
                    if (first != null) LockLooks.add(context, first)
                    val editor = AngelLockEditor(context, background)
                    val params =
                        WindowManager.LayoutParams(
                            WindowManager.LayoutParams.MATCH_PARENT,
                            WindowManager.LayoutParams.MATCH_PARENT,
                            WindowManager.LayoutParams.TYPE_VOLUME_OVERLAY,
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                            PixelFormat.TRANSLUCENT,
                        )
                    params.title = "AngelLockEditor"
                    params.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    params.fitInsetsTypes = 0
                    editor.windows.addView(editor, params)
                    editor.isFocusableInTouchMode = true
                    editor.requestFocus()
                    current = editor
                }
            }
        }

        /** The screen has been turned off, so whatever was not finished is lost. */
        fun close() {
            current?.takeIf { !it.away }?.gone()
        }
    }
}

private val LockFilter.hasInk
    get() = this == LockFilter.DUOTONE || this == LockFilter.WASH

private val LockFilter.title
    get() =
        when (this) {
            LockFilter.NATURAL -> R.string.angel_lock_natural
            LockFilter.MONO -> R.string.angel_lock_mono
            LockFilter.DUOTONE -> R.string.angel_lock_duotone
            LockFilter.WASH -> R.string.angel_lock_wash
        }

@Composable
private fun Framed(modifier: Modifier, corner: Dp, name: String, chosen: Boolean, onClick: () -> Unit) {
    // The chosen one beats, once every 1.35 seconds.
    val beat =
        if (!chosen) null
        else
            rememberInfiniteTransition(label = "beat")
                .animateFloat(
                    1f,
                    0f,
                    infiniteRepeatable(tween(675, easing = EaseInOut), RepeatMode.Reverse),
                    label = "beat",
                )
    Box(
        modifier
            .semantics { contentDescription = name }
            .drawBehind {
                val line = 1.3.dp.toPx()
                drawRoundRect(
                    Color.White.copy(alpha = if (beat == null) 0.38f else 0.36f + 0.56f * beat.value),
                    Offset(line / 2, line / 2),
                    Size(size.width - line, size.height - line),
                    androidx.compose.ui.geometry.CornerRadius(corner.toPx() - line / 2),
                    Stroke(line),
                )
            }
            .clickable(null, null, role = Role.Button, onClick = onClick)
    )
}

@Composable
private fun Minus(modifier: Modifier, name: String, onClick: () -> Unit) {
    val remove = stringResource(R.string.angel_remove) + " " + name
    Box(
        modifier
            .size(24.dp)
            .background(Color(0xE6D5D8DE), CircleShape)
            .semantics { contentDescription = remove }
            .clickable(null, null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(11.dp, 2.dp).background(Color(0xFF33353A), CircleShape))
    }
}

@Composable
private fun RoundGlyph(modifier: Modifier, name: String, onClick: () -> Unit) {
    Box(
        modifier
            .size(30.dp)
            .background(Brush.sweepGradient(listOf(Color(0xFFFF6B6B), Color(0xFFFFD93D), Color(0xFF6BCB77), Color(0xFF4D96FF), Color(0xFFB57BF5), Color(0xFFFF6B6B))), CircleShape)
            .border(3.dp, Color.White, CircleShape)
            .semantics { contentDescription = name }
            .clickable(null, null, role = Role.Button, onClick = onClick)
    )
}

/** The disc with three dots. */
@Composable
private fun More(modifier: Modifier, onClick: () -> Unit) {
    val name = stringResource(R.string.angel_lock_more)
    Canvas(
        modifier
            .size(27.dp)
            .semantics { contentDescription = name }
            .clickable(null, null, role = Role.Button, onClick = onClick)
    ) {
        drawCircle(Color.White)
        for (n in -1..1) {
            drawCircle(Color(0xFF1C2026), 1.7.dp.toPx(), center + Offset(n * 5.8.dp.toPx(), 0f))
        }
    }
}

/** A white disc with the plus cut out. */
@Composable
private fun PlusDisc(side: Dp) {
    Canvas(
        Modifier.size(side).graphicsLayer {
            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
        }
    ) {
        drawCircle(Color.White)
        val half = size.width * 0.25f
        for (arm in listOf(Offset(half, 0f), Offset(0f, half))) {
            drawLine(
                Color.Black, center - arm, center + arm, size.width * 0.115f, StrokeCap.Round,
                blendMode = androidx.compose.ui.graphics.BlendMode.Clear,
            )
        }
    }
}

/** What the three dots open: whether the subject goes over the clock. */
@Composable
private fun DepthMenu(shown: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val origin = androidx.compose.ui.graphics.TransformOrigin(1f, 1f)
    AnimatedVisibility(
        shown,
        modifier.padding(bottom = 284.dp, end = 30.dp),
        enter = androidx.compose.animation.scaleIn(spring(0.78f, 380f), 0.3f, origin) + fadeIn(),
        exit = androidx.compose.animation.scaleOut(spring(1f, 500f), 0.3f, origin) + fadeOut(),
    ) {
        val on = AngelTheme.style[AngelOptions.LockDepth]
        Row(
            Modifier.width(232.dp)
                .height(52.dp)
                .background(Color(0xF22A2E36), CircleShape)
                .clickable(null, null, role = Role.Switch) {
                    AngelSettings.write(
                        context.contentResolver,
                        AngelStyles.current(context).with(AngelOptions.LockDepth, !on),
                    )
                }
                .padding(horizontal = 20.dp),
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            AngelText(if (on) "✓" else "", Modifier.width(18.dp), color = Color.White, weight = FontWeight.Bold)
            AngelText(stringResource(R.string.angel_lock_depth), color = Color.White, size = 17.sp)
        }
    }
}

/** A round world with its lines cut out. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.globe() {
    val r = size.minDimension / 2
    val ink = Color(0xFF39434E)
    val pen = Stroke(r * 0.1f)
    drawCircle(Color.White, r)
    drawOval(ink, center - Offset(r * 0.46f, r), Size(r * 0.92f, r * 2), style = pen)
    drawLine(ink, center - Offset(0f, r), center + Offset(0f, r), r * 0.1f)
    for (y in listOf(-0.48f, 0f, 0.48f)) {
        drawLine(ink, center + Offset(-r, r * y), center + Offset(r, r * y), r * 0.1f)
    }
}

/** What a panel no longer needs folds as the panel goes down. */
private val GROW = expandVertically(spring(1f, 270f)) + fadeIn(tween(200, 80))
private val SHRINK = shrinkVertically(spring(1f, 270f)) + fadeOut(tween(110))

@Composable
private fun TopPill(text: String, onClick: () -> Unit) {
    Box(
        Modifier.height(30.dp)
            .background(Color.Black.copy(alpha = 0.32f), CircleShape)
            .border(0.8.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .clickable(null, null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        AngelText(text, color = Color.White, size = 15.sp, weight = FontWeight.SemiBold)
    }
}

@Composable
private fun Dark(modifier: Modifier, name: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier
            .background(Color(0xFF17181B), CircleShape)
            .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
            .semantics { contentDescription = name }
            .clickable(null, null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun Dots(count: Int, now: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        repeat(count) {
            Box(
                Modifier.size(7.dp)
                    .background(Color.White.copy(alpha = if (it == now) 1f else 0.4f), CircleShape)
            )
        }
    }
}

@Composable
private fun Drop(brush: Brush, chosen: Boolean, name: String, onClick: () -> Unit) {
    val ring by animateFloatAsState(if (chosen) 1f else 0f, spring(0.8f, 420f), label = "ring")
    Box(
        Modifier.size(44.dp)
            .border((2.4f * ring).dp, Color.White.copy(alpha = ring), CircleShape)
            .semantics { contentDescription = name }
            .clickable(null, null, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(33.dp)
                .background(brush, CircleShape)
                .border(0.7.dp, Color.White.copy(alpha = 0.18f), CircleShape)
        )
    }
}

/** From the dark to the light of [ink], with a round handle of the color it gives. */
@Composable
private fun InkSlider(value: Int, ink: Color, modifier: Modifier, onChange: (Int) -> Unit) {
    val change by rememberUpdatedState(onChange)
    Canvas(
        modifier.padding(horizontal = 30.dp).fillMaxWidth().height(32.dp).pointerInput(Unit) {
            awaitEachGesture {
                fun at(x: Float) =
                    change(((x - size.height / 2f) / (size.width - size.height) * 100).roundToInt().coerceIn(0, 100))
                val down = awaitFirstDown()
                down.consume()
                at(down.position.x)
                drag(down.id) {
                    it.consume()
                    at(it.position.x)
                }
            }
        }
    ) {
        val thick = 12.dp.toPx()
        drawRoundRect(
            Brush.horizontalGradient(listOf(LockLook.shade(ink, 100), LockLook.shade(ink, 50), LockLook.shade(ink, 0))),
            Offset(0f, (size.height - thick) / 2),
            Size(size.width, thick),
            androidx.compose.ui.geometry.CornerRadius(thick / 2),
        )
        val r = size.height / 2
        val at = Offset(r + (size.width - 2 * r) * value / 100f, r)
        drawCircle(LockLook.shade(ink, 100 - value), r - 1.dp.toPx(), at)
        drawCircle(Color.White, r - 1.dp.toPx(), at, style = Stroke(2.dp.toPx()))
    }
}

/** From 0 to 100, on a line that goes from the dark to the light of [ink]. */
@Composable
private fun Slider(
    value: Int,
    ink: Color,
    modifier: Modifier,
    onDone: () -> Unit = {},
    /** Whether the line gets thicker towards the end. */
    wedge: Boolean = false,
    onChange: (Int) -> Unit,
) {
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    val low = if (ink == Color.White) Color.White.copy(alpha = 0.12f) else LockLook.shade(ink, 0)
    val high = if (ink == Color.White) Color.White.copy(alpha = 0.6f) else LockLook.shade(ink, 100)
    Canvas(
        modifier
            .padding(horizontal = 30.dp)
            .fillMaxWidth()
            .height(30.dp)
            .pointerInput(Unit) {
                val end = 16.dp.toPx()
                fun at(x: Float) =
                    ((x - end) / (size.width - 2 * end) * 100).roundToInt().coerceIn(0, 100)
                detectDragGestures(onDragEnd = { done() }) { event, _ ->
                    event.consume()
                    change(at(event.position.x))
                }
            }
            .pointerInput(Unit) {
                val end = 16.dp.toPx()
                detectTapGestures {
                    change(((it.x - end) / (size.width - 2 * end) * 100).roundToInt().coerceIn(0, 100))
                    done()
                }
            }
    ) {
        val c = size.height / 2
        val h = 6.dp.toPx()
        if (wedge) {
            val thin = 1.5.dp.toPx()
            val thick = 5.dp.toPx()
            val line = androidx.compose.ui.graphics.Path()
            line.moveTo(0f, c - thin)
            line.lineTo(size.width - thick, c - thick)
            line.arcTo(
                androidx.compose.ui.geometry.Rect(Offset(size.width - thick, c), thick), -90f, 180f, false,
            )
            line.lineTo(0f, c + thin)
            line.close()
            drawPath(line, Color.White.copy(alpha = 0.26f))
        } else
            drawRoundRect(
                Brush.horizontalGradient(listOf(low, ink.copy(alpha = if (ink == Color.White) 0.3f else 1f), high)),
                Offset(0f, c - h / 2),
                Size(size.width, h),
                androidx.compose.ui.geometry.CornerRadius(h / 2),
            )
        val w = 36.dp.toPx()
        val t = 24.dp.toPx()
        val x = (size.width - w) * value / 100f
        drawRoundRect(
            Color.White,
            Offset(x, c - t / 2),
            Size(w, t),
            androidx.compose.ui.geometry.CornerRadius(t / 2),
        )
    }
}

/** One of the kinds of wallpaper there are, drawn on a dark circle. */
@Composable
private fun ShopButton(
    name: String,
    onClick: () -> Unit,
    draw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
) {
    Column(
        Modifier.width(81.dp).clickable(null, null, role = Role.Button, onClick = onClick),
        Arrangement.spacedBy(7.dp),
        Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(62.dp)
                .background(Color(0xFF111215), CircleShape)
                .border(0.8.dp, Color.White.copy(alpha = 0.10f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(46.dp)) { draw() }
        }
        AngelText(name, color = Color.White, size = 12.sp, maxLines = 1)
    }
}

/** A flower of eight colors, one over the other. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.petals() {
    val inks =
        longArrayOf(
            0xFFF7A21B, 0xFFF2C81E, 0xFF9CCB3B, 0xFF45B58B, 0xFF4B9FD8, 0xFF7A6FD0, 0xFFC766AE, 0xFFEB5B5B,
        )
    val wide = size.width * 0.27f
    val tall = size.height * 0.42f
    for ((n, ink) in inks.withIndex()) {
        rotate(n * 45f) {
            drawRoundRect(
                Color(ink).copy(alpha = 0.86f),
                Offset(center.x - wide / 2, center.y - tall - size.height * 0.05f),
                Size(wide, tall),
                androidx.compose.ui.geometry.CornerRadius(wide / 2),
            )
        }
    }
}

/** Several pictures in a pile, and the arrows that cross. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.shuffled() {
    val round = androidx.compose.ui.geometry.CornerRadius(size.width * 0.12f)
    drawRoundRect(Color(0xFF6E9A3E), Offset(size.width * 0.15f, size.height * 0.09f), Size(size.width * 0.70f, size.height * 0.5f), round)
    drawRoundRect(Color(0xFFA9CF52), Offset(size.width * 0.04f, size.height * 0.20f), Size(size.width * 0.92f, size.height * 0.70f), round)
    val ink = Color(0xFF1B260B)
    val pen = 2.dp.toPx()
    val left = size.width * 0.24f
    val right = size.width * 0.74f
    val high = size.height * 0.43f
    val low = size.height * 0.67f
    for ((from, to) in listOf(high to low, low to high)) {
        val way =
            androidx.compose.ui.graphics.Path().apply {
                moveTo(left, from)
                cubicTo(size.width * 0.46f, from, size.width * 0.46f, to, right, to)
            }
        drawPath(way, ink, style = Stroke(pen, cap = StrokeCap.Round))
        val tip = size.width * 0.07f
        drawLine(ink, Offset(right - tip, to - tip), Offset(right, to), pen, StrokeCap.Round)
        drawLine(ink, Offset(right - tip, to + tip), Offset(right, to), pen, StrokeCap.Round)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.ball(at: Offset, radius: Float, ink: Color) =
    drawCircle(
        Brush.radialGradient(
            listOf(LockLook.shade(ink, 70), ink, LockLook.shade(ink, 32)),
            Offset(at.x - radius * 0.35f, at.y - radius * 0.45f),
            radius * 1.7f,
        ),
        radius,
        at,
    )

/** The layout in little. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.pattern(layout: EmojiLayout, ink: Color) {
    when (layout) {
        EmojiLayout.RINGS -> {
            drawCircle(ink, size.width * 0.08f)
            for ((ring, count) in listOf(1 to 7, 2 to 13)) for (n in 0 until count) {
                val a = 2 * Math.PI * n / count
                val r = size.width * 0.22f * ring
                drawCircle(ink, size.width * 0.055f, Offset(center.x + (r * kotlin.math.cos(a)).toFloat(), center.y + (r * kotlin.math.sin(a)).toFloat()))
            }
        }
        EmojiLayout.SPIRAL ->
            for (n in 0..22) {
                val a = 0.9 + n * 0.62
                val r = size.width * 0.032 * a
                drawCircle(ink, size.width * 0.05f, Offset(center.x + (r * kotlin.math.cos(a)).toFloat(), center.y + (r * kotlin.math.sin(a)).toFloat()))
            }
        else -> {
            val across = arrayOf(5, 4, 3)[layout.ordinal]
            val step = size.width / across
            for (row in 0 until across) for (n in 0 until across - row % 2) {
                drawCircle(ink, step * 0.27f, Offset((n + if (row % 2 == 0) 0.5f else 1f) * step, (row + 0.5f) * step))
            }
        }
    }
}

private val EmojiLayout.title
    get() =
        when (this) {
            EmojiLayout.SMALL -> R.string.angel_lock_grid_small
            EmojiLayout.MEDIUM -> R.string.angel_lock_grid_medium
            EmojiLayout.LARGE -> R.string.angel_lock_grid_large
            EmojiLayout.RINGS -> R.string.angel_lock_rings
            EmojiLayout.SPIRAL -> R.string.angel_lock_spiral
        }

private val LockTurn.title
    get() =
        when (this) {
            LockTurn.TAP -> R.string.angel_lock_turn_tap
            LockTurn.LOCK -> R.string.angel_lock_turn_lock
            LockTurn.HOUR -> R.string.angel_lock_turn_hour
            LockTurn.DAY -> R.string.angel_lock_turn_day
        }
