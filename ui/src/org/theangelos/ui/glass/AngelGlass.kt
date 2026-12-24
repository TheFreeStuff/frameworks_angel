/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.ui.glass

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.GlassTier
import org.theangelos.ui.shape.AngelContinuousShape
import org.theangelos.ui.theme.AngelTheme

/** The content that glass surfaces see through themselves. */
@Stable
class AngelBackdrop internal constructor(internal val layer: GraphicsLayer) {
    internal var origin by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberAngelBackdrop(): AngelBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { AngelBackdrop(layer) }
}

/**
 * Records this content so that glass can sample it. Glass using [backdrop] must be a sibling drawn
 * later, never a descendant: a layer cannot contain itself.
 */
@Composable
fun Modifier.angelBackdropSource(backdrop: AngelBackdrop): Modifier =
    if (AngelTheme.style[AngelOptions.Tier] == GlassTier.LITE) {
        this
    } else {
        onGloballyPositioned { backdrop.origin = it.positionInRoot() }
            .drawWithContent {
                backdrop.layer.record { this@drawWithContent.drawContent() }
                drawLayer(backdrop.layer)
            }
    }

/**
 * Turns this element into a sheet of glass over [backdrop], at the quality the user picked.
 * Without a backdrop it is always drawn as [GlassTier.LITE].
 */
@Composable
fun Modifier.angelGlass(
    backdrop: AngelBackdrop?,
    radius: Dp = AngelTheme.shapes.largeRadius,
    blurRadius: Dp = 22.dp,
    /** What the glass adds to what is seen through it. That of the theme when not given. */
    tint: Color = Color.Unspecified,
): Modifier {
    val colors = AngelTheme.colors
    val tier = if (backdrop == null) GlassTier.LITE else AngelTheme.style[AngelOptions.Tier]
    val shape = remember(radius) { AngelContinuousShape(radius) }
    val rim = rememberRim()

    val surface =
        if (backdrop == null || tier == GlassTier.LITE) {
            return angelSurface(shape, colors.glassTintLite, rim)
        } else {
            clip(shape)
                .sampledBackdrop(backdrop, tier, radius, blurRadius)
                .background(
                    // Clear glass: refraction carries the shape, so it needs less tint.
                    if (tint != Color.Unspecified) {
                        tint
                    } else if (tier == GlassTier.LIQUID) {
                        colors.glassTint.copy(alpha = colors.glassTint.alpha * 0.5f)
                    } else {
                        colors.glassTint
                    }
                )
        }
    return surface.angelSurface(shape, Color.Transparent, rim)
}

@Composable
private fun Modifier.sampledBackdrop(
    backdrop: AngelBackdrop,
    tier: GlassTier,
    radius: Dp,
    blurRadius: Dp,
): Modifier {
    val layer = rememberGraphicsLayer()
    val density = LocalDensity.current
    val effects =
        remember(tier, radius, blurRadius, density) {
            with(density) {
                GlassEffectCache(
                    liquid = tier == GlassTier.LIQUID,
                    radiusPx = radius.toPx(),
                    // A heavy blur would wipe out the detail that makes the bending visible.
                    blurPx = blurRadius.toPx() * if (tier == GlassTier.LIQUID) 0.2f else 1f,
                    depthPx = 26.dp.toPx(),
                    refractionPx = 40.dp.toPx(),
                )
            }
        }
    var origin by remember { mutableStateOf(Offset.Zero) }

    return onGloballyPositioned { origin = it.positionInRoot() }
        .drawWithContent {
            if (size.minDimension > 0f) {
                val offset = backdrop.origin - origin
                layer.renderEffect = effects.forSize(size)
                layer.record {
                    translate(offset.x, offset.y) { drawLayer(backdrop.layer) }
                }
                drawLayer(layer)
            }
            drawContent()
        }
}

/** Render effects are immutable, so rebuild one only when the surface changes size. */
private class GlassEffectCache(
    private val liquid: Boolean,
    private val radiusPx: Float,
    private val blurPx: Float,
    private val depthPx: Float,
    private val refractionPx: Float,
) {
    private var size = Size.Unspecified
    private var effect: androidx.compose.ui.graphics.RenderEffect? = null

    fun forSize(newSize: Size): androidx.compose.ui.graphics.RenderEffect {
        effect?.let { if (newSize == size) return it }
        val blur = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
        val platformEffect =
            if (liquid) {
                RenderEffect.createChainEffect(
                    RenderEffect.createRuntimeShaderEffect(lens(newSize), "backdrop"),
                    blur,
                )
            } else {
                blur
            }
        size = newSize
        return platformEffect.asComposeRenderEffect().also { effect = it }
    }

    private fun lens(size: Size) =
        RuntimeShader(LENS_AGSL).apply {
            val extent = size.minDimension / 2f
            setFloatUniform("bounds", size.width, size.height)
            setFloatUniform("radius", radiusPx.coerceAtMost(extent))
            setFloatUniform("depth", depthPx.coerceAtMost(extent))
            setFloatUniform("refraction", refractionPx)
            setFloatUniform("dispersion", 0.12f)
        }
}

/**
 * Bends the backdrop near the edge like the rounded lip of a lens. The flat middle returns early
 * with a single sample, which keeps large surfaces affordable on small GPUs.
 */
private const val LENS_AGSL =
    """
uniform shader backdrop;
uniform float2 bounds;
uniform float radius;
uniform float depth;
uniform float refraction;
uniform float dispersion;

half4 main(float2 xy) {
    float2 centre = bounds * 0.5;
    float2 p = xy - centre;
    float2 q = abs(p) - centre + radius;
    float2 outer = max(q, float2(0.0));
    float dist = min(max(q.x, q.y), 0.0) + length(outer) - radius;
    if (dist < -depth) {
        return backdrop.eval(xy);
    }

    float2 normal;
    if (q.x > 0.0 && q.y > 0.0) {
        normal = normalize(outer);
    } else {
        normal = q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0);
    }
    normal *= float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);

    float t = clamp(1.0 + dist / depth, 0.0, 1.0);
    float bend = 1.0 - sqrt(max(1.0 - t * t, 0.0));
    float2 shift = normal * (bend * refraction);

    half4 mid = backdrop.eval(xy - shift);
    half red = backdrop.eval(xy - shift * (1.0 + dispersion)).r;
    half blue = backdrop.eval(xy - shift * (1.0 - dispersion)).b;

    // Light from the upper left catches the lip, with a weaker glint on the far side.
    float facing = dot(normal, float2(-0.5, -0.866));
    float glint = t * t * t * (max(facing, 0.0) * 0.45 + max(-facing, 0.0) * 0.2);
    half3 color = half3(red, mid.g, blue) + half3(glint * mid.a);
    return half4(min(color, half3(mid.a)), mid.a);
}
"""
