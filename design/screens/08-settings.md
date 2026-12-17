# Screen 08 - Settings (Settings V85)

**Web source:** `app/(app)/settings/page.tsx`, `components/settings/settings-screen.tsx`, `docs/design/drops/shell-settings-2026-11-13/README.md` (canonical Settings V85 authority).
**Page shape:** Work page on `#F3F6FC` canvas using `FiveHrGroupedList` (`#F2F2F7` outer, `#FFFFFF` rows) for every settings section. Tapping a row pushes its dedicated sub-screen; Back restores scroll position.

## Layout & Structure
1. **TopBar:** `Settings` / `الإعدادات` (start) + Search icon (`FiveHrCommandSearch`) at end.
2. **Grouped Sections (`FiveHrGroupedList` with `30.dp` solid colour icon tiles):**
   - **Account & Preferences:**
     - Language (`English / العربية` -> opens `FiveHrBottomSheet` with instant locale + RTL switch).
     - My Notifications (sub-screen with `FiveHrSwitch` 52x32 toggles; applies immediately, no Save button; includes sound & Dina feedback toggles).
     - Security & Sign-in (two-step verification, active sessions).
   - **Company (Owner / permitted HR):**
     - Company profile & logo.
     - Working week & holidays.
     - Attendance & Check-in rules (places, shifts, QR checkpoints).
     - Payroll rules & calendar.
     - Leave policies.
   - **Team & Access (Owner / permitted HR):**
     - Access requests hub (pending badge count -> approve/decline requests with `FiveHrStatusMark`).
     - Team roles & permissions.
     - Billing & plans (Owner only).
   - **Account Action Group:**
     - `Sign out` row (red `Failed` icon tile, mirrored `logout` icon; opens `FiveHrAlertDialog` confirmation).

## Components Used
`FiveHrScreenScaffold`, `FiveHrTopBar`, `FiveHrBottomBar`, `FiveHrGroupedList`, `FiveHrGroupRow`, `FiveHrSwitch`, `FiveHrSegmentedControl`, `FiveHrStatusMark`, `FiveHrBottomSheet`, `FiveHrAlertDialog`, `FiveHrRequestAccess`, `FiveHrToastHost`.

## States
- **Loading:** `FiveHrSkeleton` matching 3 grouped list sections.
- **Toggle / Save feedback:** `FiveHrSwitch` updates optimistically and reverts with inline `FiveHrMessage(Failed)` if server write fails. Confirmed non-toggle edits show `FiveHrToastHost` white card.
- **Unavailable row:** Row shows `unavailableReason` on quiet line, greyed icon tile (`disabledFill`), non-clickable.
- **Error:** `FiveHrStatePanel(Failed)` + `Try again`.
- **Denied (restricted sub-screen):** `FiveHrStatePanel(Denied)` + `FiveHrRequestAccess` naming only real grantors (e.g. Owner for HR member).

## Copy (EN / AR)
| Key | English (LTR) | Arabic (RTL) |
|---|---|---|
| Title | Settings | الإعدادات |
| Group: Preferences | Preferences | التفضيلات |
| Group: Company | Company | الشركة |
| Group: Access | Team and access | الفريق والصلاحيات |
| Language row | Language | اللغة |
| Access requests | Access requests | طلبات الصلاحيات |
| Sign out | Sign out | تسجيل الخروج |

## Arabic / RTL & Accessibility
- **RTL mirroring:** All `FiveHrGroupedList` icon tiles sit at start, labels align to start, and trailing `chevRight` mirrors. `FiveHrSwitch` (52x32) slides toward start when ON in Arabic. `Sign out` `logout` icon mirrors.
- **Cairo type & numerals:** Section headings (`14sp` bold), row titles (`16sp` bold), and subtitles (`14sp`) use Cairo in Arabic (`0em` tracking). Pending counts, dates, and plan/billing figures keep Latin digits `0-9` (`tnum, lnum`).
- **TalkBack & semantics:** `FiveHrSwitch` rows merge title + subtitle + `Role.Switch` toggle state so tapping anywhere on the row or switch toggles cleanly and announces `On` / `Off` (`مفعّل` / `متوقف`). Unavailable rows announce `disabled` + `unavailableReason`. Language sheet announces instant RTL switch.
- **Touch targets & contrast:** Every settings row (`>= 56.dp`), switch (`48.dp` vertical tap area), search icon, and confirmation button meets `>= 48.dp`. `disabledText` (#6B7390) on `surface` (#FFFFFF) = 4.7:1 (passes AA even for muted unavailable explanations).
