# Screen 09 - Approvals & Requests Inbox

**Web source:** `app/(app)/requests/page.tsx`, `app/(app)/ai/approvals/page.tsx`, `components/ai/dina-workspace/approvals-view.tsx`.
**Page shape:** Work page inside `FiveHrScreenScaffold` with `FiveHrTopBar` and `FiveHrBottomBar`.
**Hard rules:** Role-scoped reads only (never widen scope). Dina action proposals MUST re-validate live before -> after state on open; stale proposals render read-only without Confirm/Decline (AI-001: nothing writes without explicit human confirmation).

## Layout & Structure
1. **TopBar:** `Approvals` / `الموافقات` (or `Requests` / `الطلبات`) + pending count badge.
2. **View Switcher (`FiveHrSegmentedControl`):** `Waiting` | `To check` | `History` (for HR/Owner Dina + workspace approvals) or `Needs you` | `Mine` (for Requests queue).
3. **Category Filter Chips (`FiveHrFilterChip`):** `All`, `Leave`, `Attendance`, `Dina actions`, `Access`, `Payslip help`.
4. **Approval Cards / Grouped List (`FiveHrGroupedList`):**
   - Each row (`>= 56.dp`): `FiveHrAvatar` (or `FiveHrDinaPortrait(32.dp)` for Dina proposals), bold action summary + quiet requester & timestamp (`2 h ago`, Latin digits `0-9`), trailing `FiveHrStatusMark` (`Attention` amber tile when waiting, `Done` blue tick when resolved) + mirrored chevron.
   - Tapping opens detail `FiveHrBottomSheet`:
     - **Dina proposal:** Live **before -> after** diff card + `Confirm` (primary `52.dp`) and `Decline` (secondary) buttons; shows `Saved` only after real server write. If stale, shows `FiveHrMessage(Attention)` and hides action buttons.
     - **Leave / Attendance / Access request:** Full context + optional one-line note field + `Approve` (primary) / `Decline` (danger/secondary).
     - **Receipt review (`To check`):** Single `I checked it by hand` button (records review, never replays).

## Components Used
`FiveHrScreenScaffold`, `FiveHrTopBar`, `FiveHrBottomBar`, `FiveHrSegmentedControl`, `FiveHrFilterChip`, `FiveHrGroupedList`, `FiveHrGroupRow`, `FiveHrAvatar`, `FiveHrDinaPortrait`, `FiveHrStatusMark`, `FiveHrBottomSheet`, `FiveHrButton`, `FiveHrMessage`, `FiveHrToastHost`.

## States
- **Loading:** `FiveHrSkeleton` (`#EEF0FC` 2s pulse) matching segmented bar + 5 grouped rows.
- **Empty / Zero:** `FiveHrStatePanel(Zero)` (`Nothing waiting for you` — a zero queue is a good answer, not an error).
- **Partial:** `FiveHrStatePanel(Partial)` amber banner if one queue source (e.g. leave or attendance) failed while others loaded + `Try again`.
- **Error:** `FiveHrStatePanel(Failed)` with calm words + `Try again`; action failures stay inline inside the bottom sheet.
- **Denied:** `FiveHrStatePanel(Denied)` + `FiveHrRequestAccess`.

## Copy (EN / AR)
| Key | English (LTR) | Arabic (RTL) |
|---|---|---|
| Title | Approvals | الموافقات |
| Segments | Waiting / To check / History | قيد الانتظار / للمراجعة / السجل |
| Zero state | Nothing is waiting for your approval right now. | لا توجد طلبات بانتظار موافقتك الآن. |
| Actions | Approve / Decline / Confirm | موافقة / رفض / تأكيد |
