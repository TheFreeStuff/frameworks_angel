#!/usr/bin/env python3
# Copyright (C) 2026 The Angel OS Project
# SPDX-License-Identifier: Apache-2.0
"""Rebuilds the bitmaps in ui/res/drawable-nodpi: the layered mascot and the oil texture."""

import pathlib

import numpy as np
from PIL import Image

HERE = pathlib.Path(__file__).parent
OUT = HERE.parent / "ui/res/drawable-nodpi"
SCALE = 2
# Pupils in the source picture: left, top, right, bottom. Kept in step with AngelMascot.kt.
PUPILS = {"left": (104, 137, 119, 160), "right": (143, 137, 162, 167)}


def mascot():
    source = Image.open(HERE / "mascot-source.jpg").convert("RGB")
    pixels = np.asarray(source).astype(float).copy()
    # The code draws the pupils, so that they can look around.
    for name, (x0, y0, x1, y1) in PUPILS.items():
        # A row under the eyelid is dark all along, so the lid is left alone.
        for y in range(y0 + 3, y1):
            a, b = pixels[y, x0 - 1].copy(), pixels[y, x1].copy()
            if name == "left":
                # There is hardly any white to the right of this pupil.
                b = a * 0.97
            t = np.linspace(0, 1, x1 - x0)[:, None]
            fill = a * (1 - t) + b * t
            if name == "left":
                # Do not paint over the nose, which rises towards the right.
                edge = 159 - (np.arange(x0, x1) - 107) * 0.27
                keep = (y < edge)[:, None]
                fill = np.where(keep, fill, pixels[y, x0:x1])
            pixels[y, x0:x1] = fill
    save(Image.fromarray(pixels.astype("uint8")), "angel_mascot_face")
    save(source, "angel_mascot")


def save(image, name):
    size = (image.width * SCALE, image.height * SCALE)
    image = image.resize(size, Image.LANCZOS)
    image.save(OUT / f"{name}.webp", quality=90, method=6)


def oil(size=384):
    """A tileable relief of short brush strokes: light and dark ridges over transparency."""
    rng = np.random.default_rng(1503)
    y, x = np.mgrid[0:size, 0:size]
    relief = np.zeros((size, size))
    # Dab by dab, each one a bundle of bristles with its own direction, like the real thing.
    for _ in range(1500):
        cx, cy = rng.uniform(0, size, 2)
        turn = 0.9 * np.sin(cx / size * 2 * np.pi) + 0.7 * np.cos(cy / size * 2 * np.pi)
        turn += rng.normal(0, 0.25)
        length, width = rng.uniform(22, 48), rng.uniform(6, 12)
        # Wrapped distances keep the tile seamless.
        dx = (x - cx + size / 2) % size - size / 2
        dy = (y - cy + size / 2) % size - size / 2
        near = (np.abs(dx) < 60) & (np.abs(dy) < 60)
        u = dx[near] * np.cos(turn) + dy[near] * np.sin(turn)
        v = -dx[near] * np.sin(turn) + dy[near] * np.cos(turn)
        body = np.clip(1.15 - (u / length) ** 4 - (v / width) ** 4, 0, 1)
        bristles = 0.35 * np.sin(v * rng.uniform(1.1, 1.9) + rng.uniform(0, 6))
        height = 1 + bristles + 0.5 * v / width
        relief[near] = relief[near] * (1 - body) + (rng.uniform(0.6, 1.4) + height) * body
    light = np.roll(relief, 1, 0) - np.roll(relief, -1, 0)
    light += 0.6 * (np.roll(relief, 1, 1) - np.roll(relief, -1, 1))
    light = np.tanh(light / light.std() * 0.7)
    alpha = np.abs(light) * 74
    tone = np.where(light > 0, 255, 0)
    rgba = np.dstack([tone, tone, tone * 0.92, alpha]).astype("uint8")
    Image.fromarray(rgba, "RGBA").save(OUT / "angel_oil.webp", quality=70, method=6)


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    mascot()
    oil()
