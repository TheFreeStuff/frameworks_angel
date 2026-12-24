/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.angel;

import static android.util.TypedValue.TYPE_INT_COLOR_ARGB8;

import android.content.Context;
import android.content.om.FabricatedOverlay;
import android.content.om.OverlayIdentifier;
import android.content.om.OverlayInfo;
import android.content.om.OverlayManager;
import android.content.om.OverlayManagerTransaction;
import android.graphics.Color;
import android.os.UserHandle;
import android.util.Log;

/**
 * What the apps that come with the phone need besides the colours of the system, so that each has
 * its own as in iOS: orange for the clock and the calculator, green for the messages.
 */
public final class AngelApps {
    private static final String TAG = "AngelApps";
    private static final String OWNER = "com.android.systemui";
    private static final String NIGHT = "night";
    private static final int ORANGE = 0xFFFF9F0A;
    private static final int GREEN = 0xFF34C759;

    private static final String[] APPS = {
        "com.android.calculator2", "com.android.deskclock", "com.android.dialer",
        "com.android.contacts", "com.android.messaging",
    };

    private AngelApps() {}

    /** Puts it on or takes it off, app by app, so that one that is missing does not stop others. */
    public static void apply(Context context, int user) {
        final OverlayManager manager = context.getSystemService(OverlayManager.class);
        final boolean worn = AngelPaint.isWorn(context);
        for (String app : APPS) {
            final OverlayIdentifier id = new OverlayIdentifier(OWNER, name(app));
            try {
                final OverlayInfo now = manager.getOverlayInfo(id, UserHandle.of(user));
                if (worn) {
                    manager.commit(new OverlayManagerTransaction.Builder()
                            .registerFabricatedOverlay(paint(app))
                            .setEnabled(id, true, user)
                            .build());
                } else if (now != null) {
                    manager.commit(new OverlayManagerTransaction.Builder()
                            .unregisterFabricatedOverlay(id)
                            .build());
                }
            } catch (RuntimeException e) {
                Log.w(TAG, "Cannot paint " + app, e);
            }
        }
    }

    private static String name(String app) {
        return "angel_" + app.substring(app.lastIndexOf('.') + 1);
    }

    private static FabricatedOverlay paint(String app) {
        final FabricatedOverlay of =
                new FabricatedOverlay.Builder(OWNER, name(app), app).build();
        switch (app) {
            case "com.android.calculator2":
                // The numbers, what is done with them, and the rest.
                both(of, app, "surface_variant", 0xFFE5E5EA, 0xFF333336);
                both(of, app, "secondary_container", ORANGE, ORANGE);
                both(of, app, "on_secondary_container", Color.WHITE, Color.WHITE);
                both(of, app, "tertiary", ORANGE, ORANGE);
                both(of, app, "on_tertiary", Color.WHITE, Color.WHITE);
                both(of, app, "primary_container", 0xFFD1D1D6, 0xFF5C5C5F);
                both(of, app, "on_primary_container", Color.BLACK, Color.WHITE);
                break;
            case "com.android.deskclock":
                both(of, app, "primary", ORANGE, ORANGE);
                both(of, app, "on_primary", Color.BLACK, Color.BLACK);
                both(of, app, "primary_container", 0xFFFFE9C9, 0xFF3A2A0E);
                both(of, app, "on_primary_container", ORANGE, ORANGE);
                both(of, app, "on_secondary_container", ORANGE, ORANGE);
                both(of, app, "secondary", ORANGE, ORANGE);
                both(of, app, "tertiary", ORANGE, ORANGE);
                break;
            case "com.android.dialer":
                color(of, app, "dialer_call_green", GREEN, null);
                color(of, app, "dialer_call_green", 0xFF30D158, NIGHT);
                color(of, app, "dialer_end_call_button_color", 0xFFFF3B30, null);
                color(of, app, "dialer_end_call_button_color", 0xFFFF453A, NIGHT);
                color(of, app, "dialer_call_icon_color", Color.WHITE, null);
                color(of, app, "dialer_call_icon_color", Color.WHITE, NIGHT);
                color(of, app, "dialer_link_color", 0xFF007AFF, null);
                color(of, app, "dialer_link_color", 0xFF0A84FF, NIGHT);
                break;
            case "com.android.contacts":
                for (String name : new String[] {"primary_color", "primary_color_dark",
                        "action_bar_background", "background_primary",
                        "contact_all_list_background_color", "list_item_pinned_header_color"}) {
                    color(of, app, name, Color.BLACK, NIGHT);
                }
                color(of, app, "contact_list_name_text_color", Color.WHITE, NIGHT);
                break;
            case "com.android.messaging":
                for (String name : new String[] {"action_bar_background_color",
                        "action_bar_background_color_dark",
                        "contextual_action_bar_background_color",
                        "archived_conversation_action_bar_background_color",
                        "archived_conversation_action_bar_background_color_dark"}) {
                    color(of, app, name, Color.BLACK, NIGHT);
                }
                // What is sent as a text message is green.
                for (String config : new String[] {null, NIGHT}) {
                    color(of, app, "message_bubble_color_outgoing", GREEN, config);
                    color(of, app, "message_text_color_outgoing", Color.WHITE, config);
                    color(of, app, "timestamp_text_outgoing", 0xCCFFFFFF, config);
                }
                break;
            default:
                break;
        }
        return of;
    }

    /** One of the names that the apps with Material 3 give to the colours of the system. */
    private static void both(FabricatedOverlay of, String app, String name, int light, int dark) {
        color(of, app, "m3_sys_color_dynamic_light_" + name, light, null);
        color(of, app, "m3_sys_color_dynamic_dark_" + name, dark, null);
    }

    private static void color(FabricatedOverlay of, String app, String name, int color,
            String config) {
        of.setResourceValue(app + ":color/" + name, TYPE_INT_COLOR_ARGB8, color, config);
    }
}
