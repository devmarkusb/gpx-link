#!/usr/bin/env python3
"""Generate shared brand bitmaps: Play listing graphics and desktop GUI icons."""

from __future__ import annotations

import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

BLUE = (0x25, 0x63, 0xEB)
WHITE = (255, 255, 255)
INK = "#143629"
PAPER = "#FFF6E3"

_REPO = Path(__file__).resolve().parent.parent
OUT_DIR = _REPO / "android/fastlane/metadata/android/en-US/images"
SOURCE_DIR = _REPO / "scripts/play-assets"
SHOT_DIR = OUT_DIR / "phoneScreenshots"
DESKTOP_ICON_DIR = _REPO / "src/gpx_link/gui/icons"
DESKTOP_ICON_SIZES = (16, 32, 64, 128, 256, 512)


def try_font(size: int) -> ImageFont.FreeTypeFont | ImageFont.ImageFont:
    candidates = [
        "/System/Library/Fonts/Supplemental/Arial Bold.ttf",
        "/System/Library/Fonts/Supplemental/Arial.ttf",
        "/Library/Fonts/Arial.ttf",
        "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
        "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf",
    ]
    for p in candidates:
        fp = Path(p)
        if fp.is_file():
            return ImageFont.truetype(str(fp), size=size)
    return ImageFont.load_default()


def draw_pin(
    draw: ImageDraw.ImageDraw,
    cx: float,
    cy: float,
    scale: float,
    fill,
    outline=None,
) -> None:
    """Simple map-pin silhouette (symmetric teardrop)."""
    r = 12 * scale
    stem_h = 28 * scale
    tip_y = cy + stem_h
    tip_x = cx
    pin_outline = outline or fill
    base_l = (cx - r * 0.85, cy + r * 0.35)
    base_r = (cx + r * 0.85, cy + r * 0.35)
    draw.polygon([base_l, base_r, (tip_x, tip_y)], fill=fill, outline=pin_outline)
    draw.ellipse((cx - r, cy - r, cx + r, cy + r), fill=fill, outline=pin_outline)
    hole_r = r * 0.38
    draw.ellipse(
        (cx - hole_r, cy - hole_r, cx + hole_r, cy + hole_r),
        fill=WHITE if fill == BLUE else BLUE,
        outline=None,
    )


def gen_icon_512() -> Image.Image:
    w = h = 512
    img = Image.new("RGBA", (w, h), WHITE + (255,))
    draw = ImageDraw.Draw(img)
    draw.rounded_rectangle((0, 0, w - 1, h - 1), radius=112, fill=WHITE)
    draw_pin(draw, w / 2, h / 2 - 18, scale=11.2, fill=BLUE)
    return img.convert("RGB")


def gen_feature_1024_500() -> Image.Image:
    with Image.open(SOURCE_DIR / "route-landscape.jpg") as source:
        image = source.convert("RGB")
    draw = ImageDraw.Draw(image)
    draw.text((96, 142), "Maps GPX", font=try_font(64), fill=INK)
    draw.multiline_text(
        (100, 230),
        "Explore the stops\non your GPX route",
        font=try_font(32),
        fill=INK,
        spacing=4,
    )
    return image


def phone_card(source_name: str, caption: str) -> Image.Image:
    image = Image.new("RGB", (1080, 1920), PAPER)
    draw = ImageDraw.Draw(image)
    draw.multiline_text(
        (540, 148),
        caption,
        font=try_font(78),
        fill=INK,
        anchor="mm",
        align="center",
        spacing=0,
    )
    with Image.open(SOURCE_DIR / source_name) as source:
        capture = source.convert("RGB")
    # Center the complete capture, including map attribution and navigation.
    capture = capture.resize((800, 1600), Image.Resampling.LANCZOS)
    draw.rectangle((137, 287, 942, 1892), fill=INK)
    image.paste(capture, (140, 290))
    return image


def write_desktop_icons(icon: Image.Image) -> None:
    DESKTOP_ICON_DIR.mkdir(parents=True, exist_ok=True)
    for size in DESKTOP_ICON_SIZES:
        path = DESKTOP_ICON_DIR / (
            "app_icon.png" if size == 512 else f"app_icon_{size}.png"
        )
        resized = icon.resize((size, size), Image.Resampling.LANCZOS)
        resized.save(path, "PNG", optimize=True)
        print(f"Wrote {path}")


def main() -> int:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    SHOT_DIR.mkdir(parents=True, exist_ok=True)

    icon = gen_icon_512()
    icon_path = OUT_DIR / "icon.png"
    icon.save(icon_path, "PNG", optimize=True)
    print(f"Wrote {icon_path}")

    write_desktop_icons(icon)

    feat = gen_feature_1024_500()
    feat_path = OUT_DIR / "featureGraphic.png"
    feat.save(feat_path, "PNG", optimize=True)
    print(f"Wrote {feat_path}")

    shots = [
        (
            "01-Screenshot_20260507-233753_Maps GPX.jpg",
            "01-waypoints",
            "Look up a route stop\nin Google Maps",
        ),
        (
            "02-Screenshot_20260508-002540_Maps GPX.jpg",
            "02-files",
            "Choose which GPX\nfiles to show",
        ),
        (
            "03-Screenshot_20260508-002659_Maps GPX.jpg",
            "03-route",
            "See the whole route\nand its stops",
        ),
    ]
    for source_name, name, caption in shots:
        phone_card(source_name, caption).save(SHOT_DIR / f"{name}.png", optimize=True)

    return 0


if __name__ == "__main__":
    sys.exit(main())
