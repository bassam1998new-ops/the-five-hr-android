# Screen 04 - Attendance & Check-In

**Web source:** `app/(app)/attendance/page.tsx`, `app/(app)/attendance-mine/page.tsx`, `app/(app-face)/home/check-in/page.tsx`, `DESIGN.md` (19 locked check-in workflows, shared camera presentation 9 Dec 2026).
**Hard rules:** Shared employee-login kiosks are retired. QR validity alone is never proof of presence; pending is not counted. **Camera steps stay white** (`#FFFFFF` surface, `#0011A8` guidance/progress, `#D93A3A` recording indicator only while SDK records; never black/navy).

## Part A - Employee Self-Service Check-In & Attendance (`/attendance-mine`, `/home/check-in`)
1. **TopBar:** `Attendance` / `الحضور` + month picker pill (`Oct 2026` -> opens `FiveHrBottomSheet`).
2. **Today Action Card (`FiveHrCard`):**
   - Current shift status (`FiveHrStatusDot` + check-in time in 24-hour format, Latin digits `0-9`).
   - Single primary `FiveHrButton` (`52.dp`): `Check in` (or `Check out` when clocked in); secondary `FiveHrButton` for break or evidence if required.
   - Step-by-step check-in flow (`FiveHrWizardStepper` when 3+ steps): Location/GPS check -> Office QR scan (live short-lived checkpoint) -> Face liveness capture on **white** surface with `48.dp` Cancel reachable while opening.
   - GPS recovery (D1): clear calm recovery sheet offering Retry GPS, Scan office QR, or Request HR witness — never auto-counts inaccurate GPS.
3. **Month Summary (`FiveHrNumberTiles`):** Days present, Late, Absent, Hours worked.
4. **Daily Log (`FiveHrGroupedList`):** Date, check-in/out times (24h tabular), status dot + word (`Present`, `Pending HR`, `Absent`). Tapping opens day detail `FiveHrBottomSheet`.

## Part B - HR Attendance Management (`/attendance`)
1. **TopBar:** `Attendance` + month selector + segmented view switch (`FiveHrSegmentedControl`: `Calendar` | `By person`).
2. **Filter Bar:** Search field + team/status `FiveHrFilterChip` strip (`All`, `Needs review`, `Pending evidence`, `Absent`).
3. **Summary (`FiveHrNumberTiles`):** Present, Late, Pending review, Absent.
4. **List (`FiveHrGroupedList`):** Employee rows with `FiveHrAvatar`, shift time, proof badges (Face / GPS / QR / Witness), and `FiveHrStatusMark`. Tapping opens evidence review `FiveHrBottomSheet` (never labels a counted witnessed punch Pending HR).

## States
- **Loading:** `FiveHrSkeleton` for summary tiles + 5 attendance rows.
- **Empty / Zero:** `FiveHrStatePanel(Zero)` when no punches exist for the selected month yet.
- **Camera/Location Permission Denied:** Explain why before launching Android OS permission prompt; if denied, show `FiveHrMessage(Attention)` + `Open app settings` button. Never imitate OS permission dialogs.
- **Error:** `FiveHrStatePanel(Failed)` + `Try again`.
- **Denied:** `FiveHrStatePanel(Denied)` + `FiveHrRequestAccess`.

## Copy (EN / AR)
| Key | English (LTR) | Arabic (RTL) |
|---|---|---|
| Title | Attendance | الحضور |
| Primary CTA | Check in / Check out | تسجيل الحضور / تسجيل الانصراف |
| Views | Calendar / By person | التقويم / حسب الموظف |
| Pending | Pending HR review (not counted yet) | بانتظار مراجعة الموارد البشرية (غير محتسب بعد) |

## Arabic / RTL & Accessibility
- **RTL mirroring:** `FiveHrWizardStepper` progress bar fills from right to left in Arabic; step connectors run start-to-end. `FiveHrSegmentedControl` (`Calendar` / `By person`) thumb glides smoothly in RTL. Camera preview and live face oval never mirror; Cancel button sits at logical start (`48.dp`).
- **Cairo type & numerals:** Arabic labels and check-in guidance use Cairo (`16sp` body, `14sp` hints). 24-hour times (`09:04`, `17:30`), durations (`8h 26m`), and dates always render tabular Latin digits `0-9` (`tnum, lnum`).
- **TalkBack & semantics:** Live check-in status announces state and time together (`Checked in at 09:04, Present`). Pending HR punches explicitly announce `not counted yet` / `غير محتسب بعد`. Camera SDK guidance announces step changes politely; recording indicator announces `Recording` only when SDK is actively recording.
- **Touch targets & contrast:** Month picker pill, Check in/out (`52.dp`), Cancel during camera opening (`>= 48.dp`), filter chips, and daily log rows (`>= 56.dp`) all clear `48.dp`. White camera surface (#FFFFFF) with `brand` (#0011A8, 11.7:1) guidance and `failed` (#D93A3A, 4.9:1) recording dot.
