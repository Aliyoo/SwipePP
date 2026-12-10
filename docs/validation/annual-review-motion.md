# Annual review: a reading deck, not a cleanup gesture surface

This slice can be reviewed on its own. It does not depend on the Gallery/cleaner motion branch and does not alter permissions, the media store, or the Vault confirmation policy.

- **Read.** Horizontal drag moves the same decoded poster from adjacent to current, with a calm spring to dock it. Reverse before release or use the disabled edge: no page change. Reduced-motion mode keeps direct drag but drops deck transforms and settles immediately. Previous/next and TalkBack remain usable.
- **Preview.** Drag the ink-dot rail to preview an available item's date and poster. The preview is a bounded-size image and never starts a player. Commit only on pointer-up or an explicit accessibility set-progress action. Cancelling, a second finger, or a dominant vertical drag restores the original selection. Newly sampled annual rounds play in chronological order; existing rounds retain their actual IDs, order and undo history. Nothing enters a year from outside that year.
- **Act separately.** A vertical or ambiguous card gesture never calls keep, favorite, or trash. The existing three buttons still use the same scoped callbacks with durable undo. Tapping a video or motion photo card remains the sole media interaction; moving away from that card or opening the rules stops playback.

## Acceptance

- Unit cases cover annual order and scope, rail endpoints, axis and flick decisions. Robolectric exercises no-write swipes, TalkBack's progress action, ordinary video card play/pause, and page exit.
- Native API 34: 1080×2340 at 420 dpi, light default/light 150%/dark 150%, plus system animations off. The native case asserts item IDs and sample statuses before release, after cancellation and after deliberate seek. Explicit trash/undo exercises only bundled disposable demo items. Export settled frames only: start, seek, and undo. A separate test plays, pauses and resumes a real embedded synthetic MP4, then checks that opening rules stops it.
- Emulator interaction and screenshots are not frame-time measurements. For real-device acceptance, compare the integration build and the proposed build on the same Samsung and one mid-range device at fixed refresh and animation scales. Exercise ordinary and live media, drag/reverse, rapid rail scrubbing and repeat navigation; record frame timing/jank rather than inferring smoothness from stills. A commercial Samsung Motion Photo is separate from the synthetic JPEG+MP4 fixture.
