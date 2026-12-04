"""Export Android launcher assets from the approved Swipe Freeze artwork.

Usage: python design/immersive-v2/icon/export_launcher.py [--check]
Dependencies: Pillow, numpy.
"""
import argparse
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter

HERE = Path(__file__).resolve().parent
RES = HERE.parents[2] / "app/src/main/res"
DENSITIES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}


def artworks():
    square = Image.open(HERE / "swipe-freeze-square.png").convert("RGBA")
    circle = Image.open(HERE / "swipe-freeze-round.png").convert("RGBA")
    assert square.size == circle.size == (1024, 1024)
    rgba = np.asarray(circle, dtype=np.float32)
    rgb = rgba[..., :3]
    t = np.linspace(0, 1, circle.height, dtype=np.float32)[:, None, None]
    # Match ic_launcher_background.xml. The approved preview also has a little
    # paper texture; keep it on the cards, but do not bake a green plate in
    # the adaptive foreground. The green ground must cover the launcher mask
    # independently of foreground movement.
    ground = (1 - t) * [23, 53, 47] + t * [20, 48, 41]
    delta = rgb - ground
    chroma_distance = np.abs(delta).max(axis=-1)
    near_art = np.clip((chroma_distance - 4.0) / 14.0, 0, 1)
    # A small dilation anchors the photographed texture and highlights inside
    # each stroke without treating flat green pixels as foreground.
    near_art = np.asarray(
        Image.fromarray(np.uint8(near_art * 255)).filter(ImageFilter.MaxFilter(3)),
        dtype=np.float32,
    ) / 255.0
    minimum_matte = np.maximum(delta / (255 - ground), -delta / ground).max(axis=-1)
    matte = np.maximum(near_art, minimum_matte) * (rgba[..., 3] == 255)
    matte[chroma_distance <= 4.0] = 0.0
    yy, xx = np.ogrid[:1024, :1024]
    matte[np.hypot(xx - 511.5, yy - 511.5) > 496] = 0
    foreground = np.where(
        matte[..., None] > 0, ground + delta / np.maximum(matte[..., None], 1e-6), 0
    )
    layer = np.dstack((foreground, 255 * matte))
    layer = Image.fromarray(np.rint(np.clip(layer, 0, 255)).astype(np.uint8))
    return square, circle, layer


def assets():
    square, circle, artwork = artworks()
    for density, scale in DENSITIES.items():
        for name, master in [("ic_launcher", square), ("ic_launcher_round", circle)]:
            path = RES / f"mipmap-{density}" / f"{name}.png"
            size = int(48 * scale)
            yield path, master.resize((size, size), Image.Resampling.LANCZOS)
        # AdaptiveIconDrawable shows the middle 72dp of its 108dp layers.
        # Place the already circle-safe composition inside that viewport.
        size, visible = int(108 * scale), int(72 * scale)
        layer = Image.new("RGBA", (size, size))
        offset = (size - visible) // 2
        layer.paste(artwork.resize((visible, visible), Image.Resampling.LANCZOS), (offset, offset))
        yield RES / f"drawable-{density}/ic_launcher_foreground.png", layer


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="verify generated assets without writing")
    args = parser.parse_args()
    for path, image in assets():
        if args.check:
            actual = Image.open(path).convert("RGBA")
            if actual.size != image.size or actual.tobytes() != image.tobytes():
                raise SystemExit(f"Generated pixels do not match {path}")
        else:
            image.save(path, optimize=True)


if __name__ == "__main__":
    main()
