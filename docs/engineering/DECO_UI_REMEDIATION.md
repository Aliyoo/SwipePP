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
- Label video cards as videos without losing resolution where it fits.
- Use a single compact recommendation action row with a visible low-weight
  treasure action and a separately labeled dismiss target. Preserve undo.
  Fit whole cards into the visible width and snap at the first card.
- Hide the swipe hint for a single saved item.

## Phase 2: overall hierarchy and safe area

Address cover/filter overlap, crowded yearbook and gallery headers, dock
label clipping, empty-state exit/CTA visibility, and readable metadata over
photo detail. Apply only after a settled reproduction of the affected state;
avoid treating every large-font wrap as a defect.

## Acceptance

Capture baseline and candidate with identical fixtures, viewport and text
scale. CI must pass tests, lint and emulator checks. Recheck 320dp/150% and
normal 411dp, including the high-pixel profile; a runner whose screenshot
height is capped must be reported as such. Do not equate higher pixel count
with extra dp, or claim screenshots as a physical-device/TalkBack substitute.
