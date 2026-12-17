# Screen 10 - Notifications & Updates

**Web source:** `components/shell/notification-bell.tsx`, `app/(app)/updates/page.tsx`, `DESIGN.md` (§Messages, §Sound).
**Page shape:** Work page (or full-height `FiveHrBottomSheet` when opened from TopBar bell) with `FiveHrTopBar` and mirrored back arrow.

## Layout & Structure
1. **TopBar:** `Notifications` / `الإشعارات` + trailing `Mark all read` text button (`48.dp` tap target, disabled with reason when unread count is 0) + Settings gear icon (jumps to Settings -> My Notifications).
2. **Tabs (`FiveHrTabs`):** `All` | `Unread` (with numeric badge) | `Product updates`.
3. **Notification Stream (`FiveHrGroupedList` grouped by Today / Earlier):**
   - Each row (`>= 56.dp`): `30.dp` solid colour icon tile (`Brand` for general/leave/payroll, `Attention` amber for action needed, `Done` green for confirmed, `Failed` red for failure) or `FiveHrDinaPortrait(30.dp)` for Dina alerts.
   - Bold title (`16sp` `ink` for unread; regular `text` for read), 1-2 line quiet summary (`14sp` `textQuiet`), relative time (`2 h ago` up to 7 days, then `17 Oct`).
   - Unread indicator: `8.dp` `brand` dot at trailing edge (never relies on colour alone; announced in accessibility semantics as `Unread`).
   - Tapping marks read and deep-links straight to the target record (e.g. `leaves?request=<id>`, `ai/approvals`, `payslips-mine/[period]`).
4. **Android Push Adaptation:** Respects Android notification channels (Approvals, Attendance, Payroll, Dina) and OS notification permission; never imitates system permission prompts.

## Components Used
`FiveHrScreenScaffold`, `FiveHrTopBar`, `FiveHrTabs`, `FiveHrGroupedList`, `FiveHrGroupRow`, `FiveHrDinaPortrait`, `FiveHrButton`, `FiveHrStatePanel`, `FiveHrToastHost`.

## States
- **Loading:** `FiveHrSkeleton` matching 2 date groups and 6 notification rows.
- **Empty / Zero:** `FiveHrStatePanel(Zero)` (`You are all caught up` — neutral icon, no error styling).
- **Error:** `FiveHrStatePanel(Failed)` (`We could not load your notifications` + `Try again`).
- **Denied / OS push off:** Non-blocking `FiveHrMessage(Info)` at top with `Turn on in Android settings` button when system notifications are blocked.

## Copy (EN / AR)
| Key | English (LTR) | Arabic (RTL) |
|---|---|---|
| Title | Notifications | الإشعارات |
| Mark all | Mark all read | تحديد الكل كمقروء |
| Tabs | All / Unread / Updates | الكل / غير مقروءة / التحديثات |
| Empty | You are all caught up. | لا توجد إشعارات جديدة. |
| Error | We could not load your notifications. | تعذر تحميل الإشعارات. |
