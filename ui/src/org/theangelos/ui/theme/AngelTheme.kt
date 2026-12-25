/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.theme

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelStyle
import org.theangelos.ui.settings.AngelTypeface
import org.theangelos.ui.settings.Ground
import org.theangelos.ui.settings.LabelWeight
import org.theangelos.ui.settings.rememberAngelStyle
import org.theangelos.ui.shape.AngelContinuousShape

@Immutable
data class AngelColors(
    val canvas: Color,
    val card: Color,
    val control: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    /** Fill of glass that floats over an already blurred window. */
    val glass: Color,
    val glassTint: Color,
    val glassTintLite: Color,
    val rimBright: Color,
    val rimDim: Color,
    val isDark: Boolean,
    /** On [Ground.CRYSTAL], where everything is neutral. */
    val crystal: Boolean = false,
)

@Immutable
class AngelShapes(percent: Int) {
    private val factor = percent / 100f
    val smallRadius: Dp = 14.dp * factor
    val mediumRadius: Dp = 22.dp * factor
    val largeRadius: Dp = 30.dp * factor
    val small = AngelContinuousShape(smallRadius)
    val medium = AngelContinuousShape(mediumRadius)
    val large = AngelContinuousShape(largeRadius)
}

/** Interruptible springs shared by every surface, so the system moves as one. */
@Immutable
class AngelMotion(speedPercent: Int, bouncePercent: Int) {
    private val pace = (speedPercent / 100f).let { it * it }
    private val damping = 1f - 0.6f * bouncePercent / 100f

    /** Finger-down response. */
    fun <T> press(): SpringSpec<T> = spring(damping, 900f * pace)

    /** State changes such as toggles. */
    fun <T> state(): SpringSpec<T> = spring((damping + 0.1f).coerceAtMost(1f), 420f * pace)

    /** Things that travel, such as pages. They do not bounce. */
    fun <T> settle(): SpringSpec<T> = spring(1f, 380f * pace)
}

/** Fonts and casing for the two roles text can have. */
@Immutable
class AngelType(style: AngelStyle) {
    /** Titles and big numbers. */
    val display: FontFamily = fontFamily(style[AngelOptions.DisplayFont])
    val text: FontFamily = fontFamily(style[AngelOptions.TextFont])
    val labelWeight = FontWeight(style[AngelOptions.Weight].value)
    val capitals = style[AngelOptions.Capitals]
}

/** The cut of the interface font for figures that fill the screen. */
val BigFigures: FontFamily = FontFamily((100..900 step 100).map { Font(DeviceFontFamilyName("angel-inter-display"), FontWeight(it)) })

fun fontFamily(typeface: AngelTypeface): FontFamily {
    val name = typeface.family ?: return FontFamily.Default
    val device = DeviceFontFamilyName(name)
    // Only this one has all of them, and asking the others would make up the ones they lack.
    val weights = if (typeface == AngelTypeface.INTER) (100..900 step 100).toList() else LabelWeight.entries.map { it.value }
    return FontFamily(weights.map { Font(device, FontWeight(it)) })
}

private val LocalAngelColors = staticCompositionLocalOf<AngelColors> { error("No AngelTheme") }
private val LocalAngelShapes = staticCompositionLocalOf { AngelShapes(100) }
private val LocalAngelMotion = staticCompositionLocalOf { AngelMotion(100, 30) }
private val LocalAngelStyle = staticCompositionLocalOf { AngelStyle() }
private val LocalAngelType = staticCompositionLocalOf { AngelType(AngelStyle()) }

object AngelTheme {
    val colors: AngelColors
        @Composable @ReadOnlyComposable get() = LocalAngelColors.current

    val shapes: AngelShapes
        @Composable @ReadOnlyComposable get() = LocalAngelShapes.current

    val motion: AngelMotion
        @Composable @ReadOnlyComposable get() = LocalAngelMotion.current

    val style: AngelStyle
        @Composable @ReadOnlyComposable get() = LocalAngelStyle.current

    val type: AngelType
        @Composable @ReadOnlyComposable get() = LocalAngelType.current
}

@Composable
fun AngelTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val style by rememberAngelStyle()
    AngelTheme(style, dark, content)
}

@Composable
fun AngelTheme(
    style: AngelStyle,
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    // Replaced whenever resources change, including a new wallpaper palette.
    val configuration = LocalConfiguration.current
    val colors =
        remember(context, configuration, dark, style) {
            angelColors(dark, style.accentColor(context, dark), style)
        }
    val corners = style[AngelOptions.Corners]
    val speed = style[AngelOptions.MotionSpeed]
    val bounce = style[AngelOptions.MotionBounce]

    CompositionLocalProvider(
        LocalAngelColors provides colors,
        LocalAngelShapes provides remember(corners) { AngelShapes(corners) },
        LocalAngelMotion provides remember(speed, bounce) { AngelMotion(speed, bounce) },
        LocalAngelStyle provides style,
        LocalAngelType provides remember(style) { AngelType(style) },
        content = content,
    )
}

/** What a glass of this [tint] turns into as the user asks for less transparency. */
fun milk(tint: Color, style: AngelStyle): Color {
    val amount = style[AngelOptions.GlassTint] / 100f
    return if (amount == 0f) tint else lerp(tint, Color(0xD13A3F49), amount)
}

private fun angelColors(dark: Boolean, accent: Color, style: AngelStyle): AngelColors {
    val ground = style[AngelOptions.GroundTone]
    val opacity = style[AngelOptions.Opacity] / 100f
    val rim = style[AngelOptions.Rim] / 100f
    fun tone(lightness: Float) = Color.hsl(ground.toneHue, ground.toneSaturation, lightness)
    // Light falls warm on a painting, never pure white.
    val crystal = ground == Ground.CRYSTAL
    fun rimColor(alpha: Float) = (if (crystal) Color.White else Color(0xFFFFF3D6))
        .copy(alpha = (alpha * rim).coerceAtMost(1f))
    return if (dark) {
        AngelColors(
            canvas = tone(0.075f),
            card = tone(0.125f),
            control = tone(0.20f),
            textPrimary = if (crystal) Color.White else AngelPigments.Chalk,
            textSecondary = if (crystal) Color(0xFFA3A3AB) else Color(0xFFB4AD95),
            accent = accent,
            onAccent = contentColorOn(accent, crystal),
            // Crystal lightens what is behind it instead of covering it.
            glass =
                if (crystal) milk(Color.White.copy(alpha = opacity * 0.3f), style)
                else tone(0.20f).copy(alpha = opacity),
            glassTint = tone(0.12f).copy(alpha = 0.40f),
            glassTintLite = tone(0.12f).copy(alpha = 0.85f),
            rimBright = rimColor(0.35f),
            rimDim = rimColor(0.06f),
            isDark = true,
            crystal = crystal,
        )
    } else {
        AngelColors(
            canvas = tone(0.90f),
            card = tone(0.955f),
            control = tone(0.83f),
            textPrimary = if (crystal) Color.Black else AngelPigments.Ink,
            textSecondary = if (crystal) Color(0xFF636369) else Color(0xFF5B5643),
            accent = accent,
            onAccent = contentColorOn(accent, crystal),
            glass = tone(0.96f).copy(alpha = opacity).let { if (crystal) milk(it, style) else it },
            glassTint = tone(0.96f).copy(alpha = 0.45f),
            glassTintLite = tone(0.96f).copy(alpha = 0.90f),
            rimBright = rimColor(0.90f),
            rimDim = rimColor(0.20f),
            isDark = false,
            crystal = crystal,
        )
    }
}
