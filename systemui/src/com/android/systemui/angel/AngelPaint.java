/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel;

import android.content.Context;
import android.graphics.Color;
import android.provider.Settings;

import com.android.internal.graphics.ColorUtils;

/**
 * The colours that every app takes from the system. With the theme of iOS they do not come from
 * the wallpaper: they are its blue, its greys, and black or white behind.
 */
public final class AngelPaint {
    public static final String WORN = "angel_home_ios";

    private static final int BLUE = 0xFF007AFF;
    private static final int BLUE_DARK = 0xFF0A84FF;
    private static final int INDIGO = 0xFF5856D6;

    private AngelPaint() {}

    public static boolean isWorn(Context context) {
        return Settings.Secure.getInt(context.getContentResolver(), WORN, 0) == 1;
    }

    /** What [name] is, or [usual] if the theme has nothing to say about it. */
    public static int of(Context context, String name, boolean dark, int usual) {
        if (!isWorn(context)) return usual;
        if (name.startsWith("accent") || name.startsWith("neutral")) {
            final int cut = name.lastIndexOf('_');
            final int shade = Integer.parseInt(name.substring(cut + 1));
            switch (name.substring(0, cut)) {
                case "accent1":
                    return ramp(BLUE, shade);
                case "accent3":
                    return ramp(INDIGO, shade);
                default:
                    return grey(shade);
            }
        }
        switch (name) {
            case "primary":
            case "surface_tint":
            case "control_activated":
                return dark ? BLUE_DARK : BLUE;
            case "on_primary":
            case "on_error":
            case "on_tertiary":
            case "on_secondary":
                return Color.WHITE;
            case "primary_container":
                return dark ? 0xFF10304F : 0xFFD9EBFF;
            case "on_primary_container":
                return dark ? 0xFF5EB0FF : 0xFF0066D6;
            case "secondary":
                return dark ? 0xFF8E8E93 : 0xFF6C6C70;
            case "tertiary":
                return dark ? 0xFF5E5CE6 : INDIGO;
            case "tertiary_container":
                return dark ? 0xFF26264D : 0xFFE4E4FA;
            case "on_tertiary_container":
                return dark ? 0xFFA3A2F5 : 0xFF403EB0;
            case "background":
            case "surface":
            case "surface_dim":
                return dark ? Color.BLACK : 0xFFF2F2F7;
            case "surface_container_lowest":
                return dark ? Color.BLACK : Color.WHITE;
            case "surface_bright":
            case "surface_container_low":
                return dark ? 0xFF1C1C1E : Color.WHITE;
            case "surface_container":
                return dark ? 0xFF1C1C1E : 0xFFF2F2F7;
            case "surface_container_high":
                return dark ? 0xFF2C2C2E : 0xFFE9E9EE;
            case "secondary_container":
            case "surface_variant":
                return dark ? 0xFF2C2C2E : 0xFFE5E5EA;
            case "surface_container_highest":
                return dark ? 0xFF3A3A3C : 0xFFE5E5EA;
            case "on_secondary_container":
            case "on_background":
            case "on_surface":
            case "inverse_surface":
                return dark ? Color.WHITE : Color.BLACK;
            case "inverse_on_surface":
                return dark ? Color.BLACK : Color.WHITE;
            case "on_surface_variant":
                return dark ? 0xFF98989F : 0xFF6C6C70;
            case "outline":
                return 0xFF8E8E93;
            case "outline_variant":
                return dark ? 0xFF38383A : 0xFFD1D1D6;
            case "inverse_primary":
                return dark ? BLUE : BLUE_DARK;
            case "error":
                return dark ? 0xFFFF453A : 0xFFFF3B30;
            case "error_container":
                return dark ? 0xFF4A1512 : 0xFFFFE1DF;
            case "on_error_container":
                return dark ? 0xFFFF6961 : 0xFFD70015;
            default:
                return usual;
        }
    }

    /** Whether the system already wears it. */
    public static boolean isApplied(Context context) {
        return context.getColor(android.R.color.system_accent1_500) == ramp(BLUE, 500)
                && context.getColor(android.R.color.system_neutral1_500) == grey(500)
                && context.getColor(android.R.color.system_neutral1_900) == grey(900);
    }

    /** From white at 0 to black at 1000, with the colour itself at 500. */
    private static int ramp(int color, int shade) {
        return shade <= 500
                ? ColorUtils.blendARGB(Color.WHITE, color, shade / 500f)
                : ColorUtils.blendARGB(color, Color.BLACK, (shade - 500) / 500f);
    }

    /** The greys of iOS, which have a little blue in them. */
    private static int grey(int shade) {
        if (shade == 0) return Color.WHITE;
        if (shade <= 10) return 0xFFFAFAFC;
        if (shade <= 50) return 0xFFF2F2F7;
        if (shade <= 100) return 0xFFE5E5EA;
        if (shade <= 200) return 0xFFD1D1D6;
        if (shade <= 300) return 0xFFAEAEB2;
        if (shade <= 400) return 0xFF98989F;
        if (shade <= 500) return 0xFF8E8E93;
        if (shade <= 600) return 0xFF636366;
        if (shade <= 700) return 0xFF2C2C2E;
        // The ground of the apps is the 900 and their cards the 800.
        if (shade <= 800) return 0xFF1C1C1E;
        return Color.BLACK;
    }
}
