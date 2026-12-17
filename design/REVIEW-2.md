# Android UI Parity Review - Round 2: Attendance (REVIEW-2)

**Reviewed commit:** `origin/staging` after PR #2427 (`Android step 11: attendance and check-in preview`).
**Scope:** `android/app/src/main/java/space/thefive/hr/ui/attendance/AttendancePreview.kt` and `res/values[-ar]/attendance.xml` against `screens/04-attendance-and-checkin.md`, `COMPONENTS.md`, and `DESIGN.md` (19 locked check-in workflows + 9 Dec 2026 shared white-camera rule).

---

## Parity Mismatches

| # | Screen / Section | File:Line | What Differs | Exact Fix |
|---|---|---|---|---|
| 1 | TopBar & Chrome | `AttendancePreview.kt:36-38` | Uses a full-width `FiveSecondaryButton` for Back instead of `FiveHrTopBar` with a mirrored `48.dp` `hrBack` icon; missing month selector pill (`Oct 2026` -> `FiveHrBottomSheet`) and HR view switcher (`FiveHrSegmentedControl`: `Calendar` / `By person`). | Replace Back button with `FiveHrTopBar` (mirrored `hrBack`, `48.dp` target), add month picker pill in TopBar/header, and add `FiveHrSegmentedControl` for HR attendance views per `screens/04-attendance-and-checkin.md`. |
| 2 | Today & Summary | `AttendancePreview.kt:41-46` | Merges Today status, Check in CTA, and Attendance history into one `PreviewPanel` `FiveCard`; omits `FiveHrStatusDot` for current shift state, omits `FiveHrNumberTiles` (Days present, Late, Absent, Hours worked), and renders empty history as bare text. | Separate into distinct cards: Today `FiveHrCard` (with `FiveHrStatusDot` + `Check in` `52.dp` primary button) -> `FiveHrNumberTiles` -> Daily log `FiveHrGroupedList` (or `FiveHrStatePanel(Zero)` when no punches exist for the month). |
| 3 | Check-in Flow | `AttendancePreview.kt:48-50` | Shows two plain `FiveSecondaryButton`s (`Workplace QR`, `Face verification`) with no active/selected visual state when `method` is chosen, no `FiveHrWizardStepper` for multi-step check-in, and no GPS/location step or D1 GPS recovery / HR witness path. | Render method choices as selectable `FiveHrGroupRow` items (`selected = method == ...`, `brandTint` fill + `brand` title + `30.dp` icon tile) or `FiveHrWizardStepper` steps, and include GPS recovery (Retry GPS / Scan office QR / Request HR witness) per `screens/04-attendance-and-checkin.md`. |
| 4 | Method Notice | `AttendancePreview.kt:51-58` | Double card nesting (`FiveCard` inside `PreviewPanel` `FiveCard`) to display the local-preview unavailability notice. | Replace the inner `FiveCard` with `FiveHrMessage(tone = Info, onWhiteSurface = true)` (`#F2F2F7` surface on white card, `30.dp` `brand` icon tile, bold title + quiet body) per `COMPONENTS.md §3.5`. |
| 5 | Camera Contract | `AttendancePreview.kt:50-58` | Face verification branch does not yet model the pre-camera OS permission explanation card or the mandatory white (`#FFFFFF`) camera surface with `48.dp` Cancel target and `#0011A8` guidance (`DESIGN.md` 9 Dec 2026). | When wiring live Face capture, keep camera chrome strictly white (`#FFFFFF`, never black/navy), explain Android camera permission calmly before calling the OS prompt, and keep a `48.dp` Cancel button reachable while opening. |
| 6 | State Panels | `AttendancePreview.kt:40,61` | Inherits `PreviewPanel` gaps from `REVIEW-1`: bare spinner instead of `FiveHrSkeleton`, missing `Zero` and `Partial` states, and `NoAccess` lacks `FiveHrRequestAccess`. | Adopt `FiveHrStatePanel` (`COMPONENTS.md §7.1`) so Loading uses layout-matched `FiveHrSkeleton`, no-records uses `Zero`, and Denied embeds `FiveHrRequestAccess`. |

---

## What Already Matches Well
- `AttendancePreview.kt:43,55-56`: Truthfully states `No attendance has been recorded` and refuses to fabricate presence, GPS, or face proof offline — honours the non-negotiable check-in safety contract in `DESIGN.md`.
- `AttendancePreview.kt:29-30`: Proper `BackHandler` step-back from check-in methods to Attendance overview before closing.
- `res/values/attendance.xml` & `res/values-ar/attendance.xml`: Clean, calm EN + Modern Standard Arabic copy with zero exclamation marks or error codes.
