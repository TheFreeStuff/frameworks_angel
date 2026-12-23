# Angel UI

Visual language of The Angel OS, borrowed from a painter's workshop: pigments instead of accent colours, grounds instead of greys, oil, tempera or glass as materials, niches and medallions as shapes.

- `ui/`: the Compose library. Theme, materials, shapes, controls, the mascot and the catalogue of options.
- `systemui/`: the control centre, compiled into SystemUI.
- `tools/generate_art.py`: rebuilds the bitmaps.

Every option is declared once in `AngelOptions`. A look is a small JSON text with the options that differ from the default, so it can be copied and shared.

Part of **The Angel OS**, a custom ROM based on LineageOS 24 (Android 17).
Reference device: Xiaomi Redmi Note 13 4G (sapphire / sapphiren).

> Early development: builds on LineageOS 24 and runs on the reference device; performance is still being tuned.

Place it at `frameworks/angel` in the source tree.

Licensed under Apache-2.0.
