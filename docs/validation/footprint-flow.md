# Footprints: from map print to place page

Two directions considered with the existing paper palette and map: **stacked prints**, where colliding photo pins have a tiny two-place caption and open a chooser, and **map plus a persistent place strip**, which gives nearby photo cards more space but hides the lower part of the map. The build uses stacked prints to leave more of the map visible. The main selected print and all sheet headers keep the app's paper, fine border and ink typography; the photos carry the color.

- Cluster only intersecting projected print boxes, with caption dimensions accounted for at larger font scales. The stack keeps a real anchor and its exact place membership; unrelated prints are not folded into its count. Count is places, not photos. The first two place labels appear under the stack. The sheet names every live member and previews its photo, including when several locations use the exact same coordinates.
- Tap a single print to select it without an involuntary zoom. For a stack, tap to choose a member without panning or zooming. The map still has an explicit fit action and explicit jumps from the place book or right-hand rail.
- Lift the compact card to expand, then lift again to browse the place. Every gesture has a visible tap alternative. Back closes preview/grids first, then collapses and clears the card. Returning preserves map pan/zoom and book search/scroll. Coordinate groups stay intact when the detail header wraps.
- The existing media filtering, access and scoped cleaning checks are unchanged. One permission panel replaces duplicate location prompts.

## Native acceptance

API 34 fixture uses bundled demo photos only. Two places intentionally share coordinates and a third is distant. Check the two-name pin chooser, choosing either member, second upward swipe into media, common viewer return, unchanged map pin coordinates, and search restoration in the global book. Capture five compositor-stable frames for each of bright default, bright 150%, dark 150%, and bright with system animation disabled at 1080×2340. The additional map-fit test verifies the complete pin bounds, not clipped semantic bounds.

Viewport and frame timing on a physical Samsung and online tile quality remain separate acceptance checks.
