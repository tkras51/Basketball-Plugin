#!/usr/bin/env python3
"""Builds the basketball resource pack.

The plugin's ball is an item, and the reliable way to give one item a custom
texture on every client (1.20 through the current release) is a texture
override. This pack overrides the magma cream texture -- the plugin's ball
material -- so the ball is drawn as a basketball instead of a magma cube.

Run from the repository root:

    python3 resourcepack/make.py

It writes:

    resourcepack/assets/minecraft/textures/item/magma_cream.png   16 x 16 ball
    resourcepack/pack.png                                        64 x 64 icon
    Basketball-ResourcePack.zip                                  ready to use / upload
"""

from __future__ import annotations

import os
import zipfile

from PIL import Image

ROOT = os.path.dirname(os.path.abspath(__file__))
OUT_ZIP = os.path.join(os.path.dirname(ROOT), "Basketball-ResourcePack.zip")

TRANSPARENT = (0, 0, 0, 0)
SEAM = (24, 13, 8, 255)
ORANGE = (214, 108, 32, 255)
LIGHT = (243, 154, 68, 255)
DARK = (150, 66, 18, 255)

# The two curved panel seams, drawn by hand so they stay exactly one pixel wide.
# Rows 1-6 and 8-13, columns on the left; the right side is mirrored.
LEFT_ARC = {2: 5, 3: 4, 4: 4, 5: 4, 6: 4, 8: 4, 9: 4, 10: 4, 11: 4, 12: 4, 13: 5}


def in_ball(px: int, py: int) -> bool:
    """A 16 x 16 circle: pixel centres are at px + 0.5, so the ball is centred on 8."""
    dx = px + 0.5 - 8.0
    dy = py + 0.5 - 8.0
    return dx * dx + dy * dy <= 57.5


def is_seam(px: int, py: int) -> bool:
    if px == 7 or py == 7:
        return True
    if LEFT_ARC.get(py) == px:
        return True
    return LEFT_ARC.get(py) == 15 - px


def colour(px: int, py: int) -> tuple[int, int, int, int]:
    if not in_ball(px, py):
        return TRANSPARENT
    if is_seam(px, py):
        return SEAM

    dx = px + 0.5 - 8.0
    dy = py + 0.5 - 8.0

    # Shade the rim and light the top left, like a real ball under a key light.
    if dx * dx + dy * dy >= 6.3 * 6.3:
        return DARK
    if dx + dy <= -4.0:
        return LIGHT
    return ORANGE


def build_texture() -> Image.Image:
    image = Image.new("RGBA", (16, 16), TRANSPARENT)
    pixels = image.load()
    for py in range(16):
        for px in range(16):
            pixels[px, py] = colour(px, py)
    return image


def main() -> None:
    texture = build_texture()
    texture_path = os.path.join(
        ROOT, "assets", "minecraft", "textures", "item", "magma_cream.png"
    )
    os.makedirs(os.path.dirname(texture_path), exist_ok=True)
    texture.save(texture_path)

    texture.resize((64, 64), Image.NEAREST).save(os.path.join(ROOT, "pack.png"))

    with zipfile.ZipFile(OUT_ZIP, "w", zipfile.ZIP_DEFLATED) as archive:
        for folder, _, files in os.walk(ROOT):
            for name in files:
                path = os.path.join(folder, name)
                relative = os.path.relpath(path, ROOT)
                if relative == "make.py" or relative.startswith("."):
                    continue
                if relative.endswith(".zip"):
                    continue
                archive.write(path, relative)

    print("wrote", texture_path)
    print("wrote", OUT_ZIP, os.path.getsize(OUT_ZIP), "bytes")


if __name__ == "__main__":
    main()
