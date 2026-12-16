# Calendar entry: a day is a reading position, not a cleanup scope

Prior behavior used the tapped date to set both a day filter and that day's review status. An annual calendar tap and the monthly button now share a year/month scope (and the current media/permission rules). The optional date selects the closest currently eligible card, preserving the existing order for a tie and keeping a burst intact. A new round persists the full rotated queue, including the cards before the anchor. An already active round preserves its card membership and decisions; a calendar tap can rotate the visit without changing the saved task.

Normal calendar starts revalidate real access and freeze the exact media IDs, then open the cleaner directly. They do not show the generic scope drawer. On return, the existing monthly button resumes the saved round without a transient bottom hint covering it. The already-finished month gives a short inline message rather than starting a re-review. The explicit re-review button continues to work. A genuinely different unfinished scope retains the switch/continue dialog, and system settings and deletion confirmations are not bypassed. Other cleaner entry points retain their existing confirmation.

## Validation

- Native test fixture for October 2026 has four outstanding days and one reviewed date, with only bundled sample media. At 1080×2340: tap the 12th and see four month cards; keep one and reach the next date in the same circular order; use the monthly button and then the reviewed 18th without losing the prior decision or changing the session ID. The nearest outstanding date is the 21st.
- Run light standard, light 150%, dark 150%, and system animations disabled. Additional test: completely reviewed month shows the inline message and creates no task. Save nine stable screenshots, after visual transitions settle. API 29/34 baseline regression and unit coverage also apply.
