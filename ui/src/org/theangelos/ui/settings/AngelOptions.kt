/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.settings

import java.math.BigInteger
import org.theangelos.ui.settings.AngelOption.Book
import org.theangelos.ui.settings.AngelOption.Choice
import org.theangelos.ui.settings.AngelOption.Order
import org.theangelos.ui.settings.AngelOption.Range
import org.theangelos.ui.settings.AngelOption.Toggle

/** How much GPU work glass surfaces inside apps are allowed to do. */
enum class GlassTier {
    /** Translucent fill and rim light only. No blur. */
    LITE,
    /** Adds backdrop blur. */
    FROSTED,
    /** Adds edge refraction and chromatic dispersion on top of a light blur. */
    LIQUID,
}

/** The paint box. Colors are in AngelPigments. */
enum class Pigment {
    WALLPAPER,
    OCHRE,
    SANGUINE,
    VERDIGRIS,
    LAPIS,
    MALACHITE,
    MADDER,
    NAPLES,
    BONE,
    LISA,
    /** Mixed from [AngelOptions.Hue] and [AngelOptions.Saturation]. */
    CUSTOM,
}

/** The paint of one single thing, when it does not follow the rest. */
enum class PartInk {
    /** Whatever the palette of the panel gives it. */
    OWN,
    OCHRE,
    SANGUINE,
    VERDIGRIS,
    LAPIS,
    MALACHITE,
    MADDER,
    NAPLES,
    BONE,
    LISA,
    UMBER,
}

/** The primed canvas everything is painted on: hue and saturation of the neutral colors. */
enum class Ground(val toneHue: Float, val toneSaturation: Float) {
    OLIVE(68f, 0.26f),
    UMBER(28f, 0.28f),
    SLATE(206f, 0.15f),
    WINE(345f, 0.26f),
    INK(0f, 0f),
    /** Clear glass. Text on it is pure white or black, without the warmth of the others. */
    CRYSTAL(240f, 0.04f),
}

/** Material You recipes Android can derive a palette with. Names are the platform's own. */
enum class PaletteStyle {
    TONAL_SPOT,
    VIBRANT,
    EXPRESSIVE,
    SPRITZ,
    FRUIT_SALAD,
    RAINBOW,
    MONOCHROMATIC,
}

/** Families registered in fonts_customization.xml. Null keeps what the system uses. */
enum class AngelTypeface(val family: String?) {
    SYSTEM(null),
    ALEGREYA("angel-alegreya"),
    ALEGREYA_SANS("angel-alegreya-sans"),
    FELL("angel-fell"),
    FRAKTUR("angel-fraktur"),
    CAVEAT("angel-caveat"),
    POSTER("angel-poster"),
    PIXEL("angel-pixel"),
    OUTFIT("angel-outfit"),
    INTER("angel-inter"),
}

enum class LabelWeight(val value: Int) {
    REGULAR(400),
    MEDIUM(500),
    BOLD(700),
}

enum class TileShape {
    CIRCLE,
    ARCH,
    SQUIRCLE,
    ROUNDED,
    SHIELD,
    FLOWER,
    HEXAGON,
    LEAF,
    DROP,
}

enum class TileFill {
    /** Pigment with visible brush strokes. */
    OIL,
    SOLID,
    GRADIENT,
    GLASS,
    OUTLINE,
}

/** What a tile that is off looks like. */
enum class TileIdle {
    FILLED,
    RING,
    BARE,
}

enum class TilePalette {
    /** Every active tile uses the accent. */
    ACCENT,
    /** Each tile has its own pigment. */
    COLORFUL,
    /** Each tile has its own pigment, drawn towards the accent. */
    HARMONY,
    /** Bright signal colors, on white discs in the grid. */
    SIGNAL,
}

enum class SliderLayout {
    PILLARS,
    BARS,
}

enum class SliderShape {
    ARCH,
    CAPSULE,
    BLOCK,
}

/** What the clock of the lock screen is painted with. */
enum class LockInk {
    /** The wallpaper decides. */
    WALLPAPER,
    ACCENT,
    CHALK,
    NAPLES,
    LISA,
    SANGUINE,
    WHITE,
}

enum class MediaPigment {
    /** The colors of the album cover, or the accent when there is none. */
    COVER,
    ACCENT,
}

enum class ConnectionLayout {
    /** Two wide plaques that also show the network or device in use. */
    PLAQUES,
    /** Four small tiles. */
    MEDALLIONS,
}

/** What touching a plaque does. */
enum class PlaqueTap {
    /** Opens the list of networks or devices. The icon is what switches it on and off. */
    MENU,
    SWITCH,
}

/** How the control centre is put together. */
enum class ControlLayout {
    /** Blocks one above the other, with names, as in the Lisa UltraTheme. */
    STACK,
    /** Modules of one, two or four cells on a grid of four columns, as in the iOS UltraTheme. */
    GRID,
}

enum class SwitchForm {
    /** A frame that fills with paint. */
    FRAME,
    /** A long white thumb on a green track. */
    PILL,
}

enum class ControlModule {
    CONTROLS,
    MEDIA,
    TILES,
}

/** App icon outline. */
enum class IconMask {
    SYSTEM,
    CIRCLE,
    SQUIRCLE,
    ARCH,
    SHIELD,
    FLOWER,
    HEXAGON,
    LEAF,
    DROP,
}

/** When the island around the camera is seen. */
enum class IslandShow {
    ALWAYS,
    ACTIVE,
    OFF,
}

/** Ordinals are the values LineageOS stores. */
enum class ClockPosition {
    END,
    CENTER,
    START,
}

enum class BatteryStyle {
    ICON,
    CIRCLE,
    TEXT,
    DOTTED,
}

enum class BatteryPercent {
    HIDDEN,
    INSIDE,
    BESIDE,
}

enum class QuickPulldown {
    OFF,
    RIGHT,
    LEFT,
}

/** The catalogue of everything that can be personalized. */
object AngelOptions {
    // Color
    val Accent = Choice("color.pigment", Pigment.OCHRE, Pigment.entries)
    val Hue = Range("color.hue", 42, 0..359)
    val Saturation = Range("color.saturation", 60, 0..100, tasteful = 25..58)
    val GroundTone = Choice("color.ground", Ground.OLIVE, Ground.entries)
    val SystemTint = Toggle("color.system", true).pinned()
    val Palette = Choice("color.palette", PaletteStyle.TONAL_SPOT, PaletteStyle.entries)

    // Material
    val Blur = Range("material.blur", 100, 0..200, step = 5, tasteful = 50..160)
    val Veil = Range("material.veil", 62, 0..100, tasteful = 45..85)
    val Opacity = Range("material.opacity", 72, 10..100, tasteful = 45..95)
    /** Of the glass of the iOS theme, from clear to tinted. Everything made of glass follows it. */
    val GlassTint = Range("material.tint", 0, 0..100).pinned()
    val Grain = Range("material.grain", 70, 0..100, tasteful = 30..100)
    val StrokeSize = Range("material.stroke", 100, 40..250, step = 5, tasteful = 60..180)
    val StrokeAngle = Range("material.angle", 0, 0..175, step = 5)
    val Rim = Range("material.rim", 0, 0..200, step = 5, tasteful = 0..120)
    val Tier = Choice("material.tier", GlassTier.FROSTED, GlassTier.entries)

    // Type
    val DisplayFont = Choice("type.display", AngelTypeface.ALEGREYA, AngelTypeface.entries)
    val TextFont = Choice("type.text", AngelTypeface.ALEGREYA_SANS, AngelTypeface.entries)
    val LockFont = Choice("type.lock", AngelTypeface.ALEGREYA, AngelTypeface.entries)
    val SystemFont = Choice("type.system", AngelTypeface.ALEGREYA_SANS, AngelTypeface.entries).pinned()
    val Weight = Choice("type.weight", LabelWeight.MEDIUM, LabelWeight.entries)
    val Capitals = Toggle("type.capitals", false)

    // Lock screen
    val LockColor = Choice("lock.ink", LockInk.CHALK, LockInk.entries)
    val LockBig = Toggle("lock.big", true)
    /** In dp, for the figures that grow taller without growing wider. */
    val LockHeight = Range("lock.height", 150, 80..270, step = 5)
    val LockDepth = Toggle("lock.depth", true)
    val LockMedia = Toggle("lock.media", true).pinned()
    val ChargeScene = Toggle("lock.charge", true).pinned()

    // Shape and motion
    val Corners = Range("shape.corners", 100, 0..150, tasteful = 30..150)
    val DialogCorners = Range("shape.dialogs", 28, 0..48, tasteful = 8..40)
    val MenuCorners = Range("shape.menus", 14, 0..28)
    val SwitchCorners = Range("shape.switches", 8, 0..14)
    val SwitchStyle = Choice("shape.switch_form", SwitchForm.FRAME, SwitchForm.entries)
    val Icons = Choice("shape.icons", IconMask.SQUIRCLE, IconMask.entries)
    val IconOil = Range("shape.icon_oil", 60, 0..100, step = 5)
    val MotionSpeed = Range("motion.speed", 100, 50..200, step = 5, tasteful = 80..140)
    val MotionBounce = Range("motion.bounce", 30, 0..100, step = 5, tasteful = 0..70)
    val MotionPress = Range("motion.press", 8, 0..25, tasteful = 3..15)
    val SystemPace = Range("motion.system", 100, 50..200, step = 25).pinned()
    val Haptics = Toggle("motion.haptics", true).pinned()

    // Control centre
    val ControlEnabled = Toggle("control.enabled", true).pinned()
    val Layout = Choice("control.layout", ControlLayout.STACK, ControlLayout.entries).pinned()
    val ControlOrder = Order("control.order", ControlModule.entries)
    val Connections =
        Choice("control.connections", ConnectionLayout.PLAQUES, ConnectionLayout.entries)
    val PlaqueTouch = Choice("control.plaque_tap", PlaqueTap.MENU, PlaqueTap.entries).pinned()
    val ControlSliders = Choice("control.sliders", SliderLayout.PILLARS, SliderLayout.entries)
    val SliderForm = Choice("control.slider_shape", SliderShape.ARCH, SliderShape.entries)
    val InkBrightness = Choice("control.ink_brightness", PartInk.OWN, PartInk.entries).pinned()
    val InkVolume = Choice("control.ink_volume", PartInk.OWN, PartInk.entries).pinned()
    val SliderPercent = Toggle("control.slider_percent", false)
    val ControlMirrored = Toggle("control.mirrored", false)
    val ControlVolume = Toggle("control.volume", true).pinned()
    val ControlHeight = Range("control.height", 176, 120..280, step = 4, tasteful = 152..216)
    val ControlGap = Range("control.gap", 12, 4..24, tasteful = 8..18)
    val ControlMargin = Range("control.margin", 16, 6..36, tasteful = 12..24)
    val ControlMascot = Toggle("control.mascot", true).pinned()
    val ControlRemarks = Toggle("control.remarks", true).pinned()

    // Tiles
    val TileColumns = Range("tile.columns", 4, 3..6)
    val TileRowsCompact = Range("tile.rows_compact", 1, 1..3).pinned()
    val TileForm = Choice("tile.shape", TileShape.CIRCLE, TileShape.entries)
    val TileStyle = Choice("tile.fill", TileFill.OIL, TileFill.entries)
    val TileOff = Choice("tile.idle", TileIdle.FILLED, TileIdle.entries)
    val TileLine = Range("tile.line", 2, 1..6, tasteful = 1..4)
    val TileTilt = Range("tile.tilt", 0, 0..14, tasteful = 0..4)
    val TileColors = Choice("tile.palette", TilePalette.COLORFUL, TilePalette.entries)
    val TileSize = Range("tile.size", 78, 60..100, tasteful = 68..95)
    val TileIcon = Range("tile.icon", 40, 25..65, tasteful = 34..52)
    val TileLabels = Toggle("tile.labels", true).pinned()
    val TileLabelSize = Range("tile.label_size", 13, 9..18).pinned()

    /** A [TileTouch] for each tile the user painted on its own, by its spec. */
    val TileTouches = Book("tile.touches").pinned()

    // Notifications and volume
    val NotificationCorners = Range("notification.corners", 20, 0..40)
    val NotificationGap = Range("notification.gap", 4, 0..16, tasteful = 2..10)
    val VolumeCorners = Range("volume.corners", 26, 0..40)
    val VolumeWidth = Range("volume.width", 52, 40..80, tasteful = 44..66)
    val VolumeHeight = Range("volume.height", 254, 160..340, step = 2, tasteful = 200..300)

    val NotificationOpacity = Range("notification.opacity", 70, 10..100, step = 5, tasteful = 40..95)
    val NotificationText = Range("notification.text", 100, 80..150, step = 5, tasteful = 90..115)
    val MediaCorners = Range("notification.media", 28, 0..48)

    val MediaColors = Choice("notification.media_color", MediaPigment.COVER, MediaPigment.entries)

    // Home screen
    val HomeIcons = Range("home.icons", 100, 75..130, step = 5, tasteful = 90..115)
    val HomeNames = Range("home.names", 100, 70..140, step = 5, tasteful = 90..110)
    val HomeBlur = Range("home.blur", 100, 0..200, step = 5, tasteful = 50..160)
    val HomeMenuBlur = Range("home.menu_blur", 100, 0..200, step = 5, tasteful = 50..160)
    val HomeMenuCorners = Range("home.menu_corners", 28, 0..40)
    val HomeDots = Range("home.dots", 6, 3..14, tasteful = 4..9)

    // Status and navigation bars
    val BarClock = Choice("bar.clock", ClockPosition.START, ClockPosition.entries)
    val BarSeconds = Toggle("bar.seconds", false).pinned()
    val BarBattery = Choice("bar.battery", BatteryStyle.ICON, BatteryStyle.entries)
    val BarPercent = Choice("bar.percent", BatteryPercent.HIDDEN, BatteryPercent.entries)
    val BarClockSize = Range("bar.clock_size", 14, 10..22, tasteful = 12..17)
    val BarIcons = Range("bar.icons", 100, 70..150, step = 5, tasteful = 85..120)
    val BarBatterySize = Range("bar.battery_size", 100, 70..160, step = 5, tasteful = 85..130)
    val BarInset = Range("bar.inset", 4, 0..32, tasteful = 2..14)
    val BarPulldown = Choice("bar.pulldown", QuickPulldown.OFF, QuickPulldown.entries).pinned()
    val BarSleep = Toggle("bar.sleep", false).pinned()
    val HandleVisible = Toggle("handle.visible", true).pinned()
    val HandleWidth = Range("handle.width", 108, 32..240, step = 4, tasteful = 60..180)
    val HandleThickness = Range("handle.thickness", 4, 2..12, step = 2, tasteful = 2..8)

    // Back gesture
    val BackCorners = Range("back.corners", 24, 0..24)
    val BackSize = Range("back.size", 48, 32..72, step = 2, tasteful = 40..60)
    val Island = Choice("bar.island", IslandShow.ALWAYS, IslandShow.entries).pinned()
    val BackArrow = Range("back.arrow", 4, 1..9, tasteful = 2..6)

    val all: List<AngelOption<*>> =
        listOf(
            Accent, Hue, Saturation, GroundTone, SystemTint, Palette,
            Blur, Veil, Opacity, GlassTint, Grain, StrokeSize, StrokeAngle, Rim, Tier,
            DisplayFont, TextFont, LockFont, SystemFont, Weight, Capitals,
            Corners, DialogCorners, MenuCorners, SwitchCorners, SwitchStyle, Icons, IconOil, MotionSpeed, MotionBounce, MotionPress, SystemPace, Haptics,
            ControlEnabled, Layout, ControlOrder, Connections, PlaqueTouch, ControlSliders, SliderForm, InkBrightness, InkVolume, SliderPercent,
            ControlMirrored, ControlVolume, ControlHeight, ControlGap, ControlMargin, ControlMascot,
            ControlRemarks,
            TileColumns, TileRowsCompact, TileForm, TileStyle, TileOff, TileLine, TileTilt, TileColors, TileSize,
            TileIcon, TileLabels, TileLabelSize, TileTouches,
            NotificationCorners, NotificationGap, NotificationOpacity, NotificationText, MediaCorners,
            MediaColors, HomeIcons, HomeNames, LockColor, LockBig, LockHeight,
            LockDepth, LockMedia, ChargeScene,
            HomeBlur, HomeMenuBlur, HomeMenuCorners, HomeDots, VolumeCorners, VolumeWidth, VolumeHeight,
            BarClock, BarClockSize, BarSeconds, BarIcons, BarBattery, BarBatterySize, BarPercent, BarInset, BarPulldown, BarSleep,
            HandleVisible, HandleWidth, HandleThickness, BackCorners, BackSize, BackArrow, Island,
        )

    val combinations: BigInteger
        get() = all.fold(BigInteger.ONE) { acc, option -> acc * option.variants }
}
