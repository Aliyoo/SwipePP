# Deco launcher: Swipe Freeze

The confirmed square and round PNGs are the source of truth for the cinnabar
calendar card, its faint landscape, the two offset cards and the double gold
frame. The original SVG in `deco-icon.html` is kept as design history.

Run `python design/immersive-v2/icon/export_launcher.py` from the repository
root (requires Pillow and NumPy). Add `--check` to verify launcher assets
without rewriting them.

API 24–25 uses the five-density square and round PNGs. API 26+ uses a
transparent foreground and the existing ink-green gradient background;
the central composition fits the round mask. No animation or change to
in-app icons is involved.
