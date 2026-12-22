/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.theme

import android.content.Context
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.theangelos.ui.settings.AngelAccent
import org.theangelos.ui.settings.AngelStyle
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
    val glassTint: Color,
    val glassTintLite: Color,
    val rimBright: Color,
    val rimDim: Color,
    val isDark: Boolean,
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
object AngelMotion {
    /** Finger-down response. */
    fun <T> press(): SpringSpec<T> = spring(dampingRatio = 0.72f, stiffness = 900f)

    /** State changes such as toggles. */
    fun <T> state(): SpringSpec<T> = spring(dampingRatio = 0.82f, stiffness = 420f)

    /** Panels and windows. */
    fun <T> panel(): SpringSpec<T> = spring(dampingRatio = 0.88f, stiffness = 240f)
}

private val LocalAngelColors = staticCompositionLocalOf<AngelColors> { error("No AngelTheme") }
private val LocalAngelShapes = staticCompositionLocalOf { AngelShapes(100) }
private val LocalAngelStyle = staticCompositionLocalOf { AngelStyle() }

object AngelTheme {
    val colors: AngelColors
        @Composable @ReadOnlyComposable get() = LocalAngelColors.current

    val shapes: AngelShapes
        @Composable @ReadOnlyComposable get() = LocalAngelShapes.current

    val style: AngelStyle
        @Composable @ReadOnlyComposable get() = LocalAngelStyle.current
}

@Composable
fun AngelTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val style by rememberAngelStyle()
    val context = LocalContext.current
    // Replaced whenever resources change, including a new wallpaper palette.
    val configuration = LocalConfiguration.current
    val colors =
        remember(context, configuration, dark, style.accent) {
            angelColors(dark, accentColor(context, style.accent, dark))
        }
    val shapes = remember(style.cornerPercent) { AngelShapes(style.cornerPercent) }
    val material = remember(colors) { colors.toMaterial() }

    MaterialTheme(colorScheme = material) {
        CompositionLocalProvider(
            LocalAngelColors provides colors,
            LocalAngelShapes provides shapes,
            LocalAngelStyle provides style,
            content = content,
        )
    }
}

fun accentColor(context: Context, accent: AngelAccent, dark: Boolean): Color =
    when (accent) {
        AngelAccent.WALLPAPER ->
            Color(
                context.getColor(
                    if (dark) android.R.color.system_accent1_300
                    else android.R.color.system_accent1_600
                )
            )
        AngelAccent.AZURE -> if (dark) Color(0xFF4C93FF) else Color(0xFF1F6FEB)
        AngelAccent.MINT -> if (dark) Color(0xFF3CCB9B) else Color(0xFF0B8563)
        AngelAccent.CORAL -> if (dark) Color(0xFFFF7A66) else Color(0xFFCF3F2B)
        AngelAccent.VIOLET -> if (dark) Color(0xFFA48BFF) else Color(0xFF6B4DE0)
        AngelAccent.AMBER -> if (dark) Color(0xFFFFB545) else Color(0xFF9A6200)
    }

private fun angelColors(dark: Boolean, accent: Color): AngelColors =
    if (dark) {
        AngelColors(
            canvas = Color(0xFF07080A),
            card = Color(0xFF1A1C20),
            control = Color(0xFF2A2D33),
            textPrimary = Color(0xFFF2F4F7),
            textSecondary = Color(0xFFA2A8B3),
            accent = accent,
            onAccent = Color(0xFF07080A),
            glassTint = Color(0x661A1C20),
            glassTintLite = Color(0xD91A1C20),
            rimBright = Color(0x59FFFFFF),
            rimDim = Color(0x0FFFFFFF),
            isDark = true,
        )
    } else {
        AngelColors(
            canvas = Color(0xFFF1F3F6),
            card = Color(0xFFFFFFFF),
            control = Color(0xFFE3E7ED),
            textPrimary = Color(0xFF111317),
            textSecondary = Color(0xFF5C636F),
            accent = accent,
            onAccent = Color(0xFFFFFFFF),
            glassTint = Color(0x73FFFFFF),
            glassTintLite = Color(0xE6FFFFFF),
            rimBright = Color(0xE6FFFFFF),
            rimDim = Color(0x33FFFFFF),
            isDark = false,
        )
    }

private fun AngelColors.toMaterial() =
    (if (isDark) darkColorScheme() else lightColorScheme()).copy(
        primary = accent,
        onPrimary = onAccent,
        background = canvas,
        onBackground = textPrimary,
        surface = card,
        onSurface = textPrimary,
        surfaceVariant = control,
        onSurfaceVariant = textSecondary,
    )
