# Deco UI remediation sequence

Base app: `4109815`. Source photos remain private. Capture with the app's demo media
and record the screenshot dimensions, density, font scale, logical viewport,
theme, route and media type. Compare settled frames only. Isolate or pause
moving media; exclude frames during transitions, loading and temporary notices.

## Phase 1: cleaner and annual recommendations

- Keep date/size on one predictable row and constrain optional location,
  lunar year and video duration separately. Never split a unit across lines.
- Apply explicit shared heights to each three-action row. Reserve room for
  two text lines at larger system text sizes without changing action order.
- Keep the media type readable in the carousel badge; show technical details in detail views.
- Use a single compact recommendation action row with a visible low-weight
  treasure action and a separately labeled dismiss target. Preserve undo.
  Fit whole cards into the visible width and snap at the first card.
- Hide the swipe hint for a single saved item.

## Phase 2: overall hierarchy and safe area

Address cover/filter overlap, crowded yearbook and gallery headers, dock
label clipping, empty-state exit/CTA visibility, and readable metadata over
photo detail. Apply only after a settled reproduction of the affected state;
avoid treating every large-font wrap as a defect.

### Second batch: responsive structure

- Give the cleaner title and gallery identity a full row on compact viewports
  and at larger text settings. Keep selection/search and back/undo available.
- Stack icon and title on narrow bottom navigation and match scroll-content
  clearance to the dock height; use a visual vault marker without consuming
  label width. The full pending count remains in the tab's accessible name.
- Size and clip the cover carousel to its remaining stage, leaving room for
  filters and the dock. Make the empty bookshelf panel scrollable rather than
  dropping its secondary demo action on short viewports.

Track photo-detail overlay contrast and the rest of the yearbook/settings
polish separately; these are not covered by the second-batch acceptance.

## Acceptance

Capture baseline and candidate with identical fixtures, viewport and text
scale. CI must pass tests, lint and emulator checks. Recheck 320dp/150% and
normal 411dp, including the high-pixel profile; a runner whose screenshot
height is capped must be reported as such. Do not equate higher pixel count
with extra dp, or claim screenshots as a physical-device/TalkBack substitute.
