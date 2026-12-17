# Screen 14 - Dina Settings

**Web source:** `app/(app)/ai/preferences-actions.ts`, `components/ai/dina-workspace/dina-settings.tsx`, `dina-settings-memory.tsx`, `dina-settings-permissions.tsx`, `dina-settings-notifications.tsx`, `dina-settings-connections.tsx`.
**Page shape:** Settings V85 work page (`#F3F6FC` canvas + `FiveHrGroupedList` sections), pushed from Dina Chat TopBar or Settings.

## Layout & Structure
1. **TopBar:** Mirrored back arrow + `Dina settings` / `إعدادات دينا` + `FiveHrDinaPortrait(30.dp)`.
2. **Personal Preferences (`FiveHrGroupedList` — available to every signed-in member):**
   - Response language & tone (`Auto (follow app)` / `English` / `Arabic` via `FiveHrBottomSheet`).
   - Focus record (optional active role/candidate/context; picker opens searchable `FiveHrBottomSheet` scoped to viewer permissions).
   - Interaction feedback: `Typing sound` (`FiveHrSwitch` 52x32, OFF by default) and `Send vibration` (`FiveHrSwitch` 52x32, OFF by default; Android haptic feedback).
3. **Permissions & Delegations (`FiveHrGroupedList`):**
   - Shows what Dina is permitted to do in the current user session (read-only mirror of server grants; never implies silent writes — all HR/payroll mutations still require human confirmation).
   - Row for `Request another capability` -> opens `FiveHrRequestAccess`.
4. **Memory & Knowledge (`FiveHrGroupedList`):**
   - Personal memory toggle (`FiveHrSwitch`) + `Manage saved memories` row (sub-screen with `FiveHrInlineConfirm` to remove an item).
   - Company knowledge (Owner / permitted HR only): status mark + link to company guidelines.
5. **Usage & Limits (`FiveHrCard`):** Monthly AI credit meter (`FiveHrFillBar` with exact numbers, Latin digits `0-9`) + Owner-only monthly limit setting.
6. **Reset Preferences:** Quiet text button `Reset my Dina preferences` -> opens `FiveHrAlertDialog` (clears to defaults via compare-and-set; never deletes user row).

## Components Used
`FiveHrScreenScaffold`, `FiveHrTopBar`, `FiveHrDinaPortrait`, `FiveHrGroupedList`, `FiveHrGroupRow`, `FiveHrSwitch`, `FiveHrFillBar`, `FiveHrBottomSheet`, `FiveHrInlineConfirm`, `FiveHrAlertDialog`, `FiveHrRequestAccess`, `FiveHrToastHost`.

## States
- **Loading:** `FiveHrSkeleton` matching 3 grouped list sections + credit bar.
- **Empty (no saved memories / no active delegations):** `FiveHrStatePanel(Zero)` inside the sub-screen (`No saved memories yet`).
- **Error (save or version conflict):** Reverts switch/field optimistically and shows inline `FiveHrMessage(Failed)` with `Try again`.
- **Denied (AI section disabled for user or company):** `FiveHrStatePanel(Denied)` + `FiveHrRequestAccess`.

## Copy (EN / AR)
| Key | English (LTR) | Arabic (RTL) |
|---|---|---|
| Title | Dina settings | إعدادات دينا |
| Groups | Preferences / Permissions / Memory / Usage | التفضيلات / الصلاحيات / الذاكرة / الاستخدام |
| Haptics | Typing sound / Send vibration | صوت الكتابة / اهتزاز الإرسال |
| Reset | Reset my Dina preferences | إعادة ضبط إعدادات دينا |

## Arabic / RTL & Accessibility
- **RTL mirroring:** TopBar back arrow mirrors; `FiveHrDinaPortrait` never mirrors. All `FiveHrGroupedList` rows, `FiveHrSwitch` travel (52x32), and `FiveHrFillBar` progress origin (fills right-to-left in AR) mirror automatically.
- **Cairo type & numerals:** Arabic section headers and preference labels use Cairo (`16sp` item, `14sp` quiet). Credit meter numbers (`120 / 500`) and dates keep tabular Latin digits `0-9` (`tnum, lnum`).
- **TalkBack & semantics:** Toggle rows merge label, description, and `Role.Switch` state (`Send vibration, Off` / `اهتزاز الإرسال، متوقف`). Credit meter announces exact count and percentage (`120 of 500 credits used`). Reset dialog moves focus to safe `Cancel` button first.
- **Touch targets & contrast:** Back button, every settings row (`>= 56.dp`), switches (`48.dp` hit area), memory delete triggers, and `Reset my Dina preferences` all enforce `>= 48.dp`. High contrast maintained across `#F2F2F7` groups and `#FFFFFF` rows.
