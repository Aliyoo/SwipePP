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

## Phase 3: detail and yearbook

- Use native 1080 × 2340 at 420 dpi as the primary inspection viewport
  (about 411 × 891 dp), recording actual pixels and font scale.
- Give lightbox metadata stable contrast on light and dark imagery. Allow
  supporting badges to wrap below rather than squeezing date/time and size.
- Keep background indexing notices out of the lightbox and never let them
  replace a visible undo opportunity. Preserve actionable feedback.
- Keep the yearbook title and tools in one header row. Remove the duplicate
  calendar/gallery tabs from the top; use the existing bottom view switch,
  including on empty months. Keep review, treasures and gallery multi-select.

## Acceptance

Capture baseline and candidate with identical fixtures, viewport and text
scale. CI must pass tests, lint and emulator checks. Require actual portrait
screenshots of at least 720 × 1280 px. Use a 720 × 1280 px / 320 dpi
(360 × 640 dp) normal and large-font profile, with native 1080 × 2340 px / 420 dpi
(about 411 × 891 dp) at normal font scale as the main profile. Record actual pixels, density,
logical viewport and text scale independently. Reject captures below the
floor and report any emulator cap. Screenshots are not a substitute for
physical-device or TalkBack validation.

## Phase 4: selection and Trash

- Keep routine selection actions on the paper surface. Use vermilion only
  for moving to Trash, label the destination explicitly, and keep the count
  in the selection summary. Give the month toggle a dedicated fixed-width-by-
  content touch target in both grid and waterfall layouts.
- Give the empty Trash one scrollable, dock-inset-aware action area, retaining
  nonzero history. Label sample files separately from device file sizes; never
  present a sample size as space freed. Keep the existing confirmation and restore
  behavior; run sample-only verification without completing irreversible deletion.

## Phase 5: onboarding and timeline preferences

- Scroll gesture explanations independently of the introductory heading and
  exit actions. Let the action targets grow with system font size.
- Separate the timeline-order title and help, use short option labels, switch
  to vertical choices at large text or narrow widths, and let the preview wrap.

## Phase 6: content-first polish

- In Footprint, give the place name and media summary room to wrap. Keep the
  preview rail and coordinates in the expanded card; frame viewing as primary
  and organizing as a lightweight secondary action.
- Give large-text review headers a separate title row; match the bottom
  action heights without shrinking type. Distinguish the cleaner's current
  position from remaining work, and name the Trash action consistently.
- Collapse recommendations by default only when there are photos already
  treasured. Keep the recommendation actions, Undo, and month jumps.
- Feather the end of the photo-header scrim without weakening its coverage
  behind metadata. Expose the correct preview type for video accessibility.

## Final visual pass

- On large text in Gallery, keep the density control with the header and give
  quick filters a full row, single-line labels and 48 dp minimum touch targets.
- Refer to mixed photo/video navigation as items when a video is involved.
- Use the same short “珍藏” action label in large-text review as in the
  main gallery and media viewer; keep the existing operation and order.
