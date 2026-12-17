# The Five HR - Android-Native Patterns (PATTERNS.md)

**Visual authority:** `DESIGN.md` (Settings V85, light-only), `android/design/TOKENS.md`, `android/design/COMPONENTS.md`.
**Rule:** Adapt only what Android needs natively. Keep the exact colours (`#0011A8` brand, `#F3F6FC` page, `#FFFFFF` surfaces, `#F2F2F7` grouped lists), Poppins/Mulish + Cairo typography, shapes, copy, and human-in-the-loop safety boundaries.

---

## 1. Bottom Navigation vs Web Side Menu

| Aspect | Web Desktop (`> 900px`) | Android Phone (`< 600dp`) | Android Tablet (`>= 600dp`) |
|---|---|---|---|
| Navigation container | `248px` left/start sidebar rail with collapsible groups | `FiveHrBottomBar` (`64.dp` + `navigationBars` inset, `#FFFFFF`, `1.dp` top `line` hairline) | `NavigationRail` (`80.dp` compact or `248.dp` expanded on `>= 840dp`, `#FFFFFF`, `1.dp` trailing `line` hairline) |
| Hamburger drawer | Retired on web (`018b`) | **Never use a hamburger drawer.** Secondary destinations live behind the trailing **More** tab -> `FiveHrBottomSheet`. | Collapsible groups in rail; no overlay drawer. |
| Role-aware destinations | Filtered by server permissions | **Employee (5 tabs):** Home, Attendance, Payslips, Leave, Me. **HR / Owner (5 tabs):** Home, People, Attendance, Payroll, More (Approvals, Leave, Documents, Dina, Settings). | Same role-filtered destinations; Dina always reachable in TopBar + More. |
| Active state | Blue tint pill + `brand` text/icon | `brand` (`#0011A8`) `24.dp` icon + `12sp` bold label + subtle `brandTint` (`#EEF0FC`) indicator pill. Unselected: `textQuiet` (`#5B6480`). | Same active styling. |
| Bar visibility | Always visible | Hidden on Sign In, full-screen step flows (e.g. Face check-in camera), pushed detail screens (`people/[id]`, `payslips-mine/[period]`), and while soft keyboard is open on Dina Chat. | Persistent rail except Sign In and full-screen camera. |
| RTL | Logical start rail | Tabs order right-to-left automatically via `LocalLayoutDirection`; **Home** is always first (start), **More/Me** is always last (end). | Rail anchors to right (start) edge in Arabic. |

---

## 2. Back Behaviour

- **Android Predictive Back (`OnBackPressedDispatcher` / `BackHandler`):** Enabled app-wide. Swiping from either screen edge previews and returns cleanly along the navigation stack.
- **TopBar back button:** Start-aligned `48.dp` `FiveHrIconButton` using `hrBack` / `arrowLeft` (mirrored in Arabic RTL). Always executes the same action as system back.
- **Tab root behaviour:** Pressing Back on a non-Home bottom tab switches to **Home**; pressing Back on **Home** exits/minimises the app (never traps the user).
- **Overlays (`FiveHrBottomSheet`, `FiveHrAlertDialog`, `FiveHrCommandSearch`):** System back dismisses the topmost overlay first and restores focus to its trigger.
- **Pending-write lock:** When a sheet or critical confirmation has `pending = true` (server write in flight), system back and scrim-tap dismiss are blocked while the `3.dp` pulsing `brand` strip stays visible.
- **Unsaved form edits:** Back or Cancel with dirty form fields (e.g. My Profile Edit, Request Leave) opens `FiveHrAlertDialog` (`Discard unsaved changes?` / `هل تريد تجاهل التغييرات غير المحفوظة؟`) with focus on the safe `Keep editing` button.
- **Scroll restoration:** Returning from a detail screen (`people/[id]`, `payslips-mine/[period]`) restores the exact `LazyListState` scroll offset and active filter chips of the parent list.

---

## 3. Pull to Refresh

- **Component:** Material 3 `PullToRefreshBox` styled to The Five HR palette: **`#FFFFFF` circular container** with `1.dp` `line` border and **`#0011A8` (`brand`) spinner**. Never use M3 tonal tint.
- **Where enabled:** Live data lists and dashboards (Home, People directory, Attendance log, Leave requests, Payroll home, Approvals inbox, Notifications, Documents).
- **Where disabled:** Sign In, Edit forms (avoids accidental loss of input), Dina Chat (uses reverse scroll + pagination), and step-by-step Check-in / Camera capture.
- **Reduced motion:** Under `FiveHrTheme.motion.isReducedMotion`, disable elastic overshoot and show a steady top `3.dp` `brand` progress bar while refreshing.
- **Accessibility:** Announce `Refreshing` / `جارٍ التحديث` and `Updated` / `تم التحديث` politely via `LiveRegionMode.Polite`; never hijack focus. If refresh fails while existing data is visible, keep existing rows and show `FiveHrStatePanel(Partial)` or inline `FiveHrMessage(Failed)` rather than wiping the screen.

---

## 4. Snackbars vs Our Toasts (`FiveHrToastHost`)

- **Rule:** **Never use the default dark-grey Material 3 `Snackbar`.** All bottom notifications render through `FiveHrToastHost` matching web `ToastHost` (`app/styles/shared-toasts.css`).
- **Look:** Single **`#FFFFFF`** card, `20.dp` radius (`Card`), `1.dp` `line` border, Level 2 shadow (`8.dp`, #0F1733 10%), min height `60.dp`, `12.dp` horizontal margin, anchored bottom-centre **above** `FiveHrBottomBar` + `navigationBars` (never underneath tabs or gesture bar).
- **Anatomy:** `32.dp` circular icon (`brand` on 8% tint, or `failed` on 8% tint for danger) + `14sp` bold `ink` title + optional `12.5sp` `textQuiet` body + max ONE action/Undo button (`48.dp` tap box, `brand` bold).
- **Undo-first 4-class contract (`DESIGN.md`):**
  1. **Client-reversible** (local edit): `4000ms` toast with `Undo` + `2.dp` draining `brand` bar at bottom (drains start-to-end; mirrors origin in RTL).
  2. **Server-compensating** (audited reverse action): `4000ms` toast with `Undo` (re-checks auth, reports its own failure inline).
  3. **Delayed commit** (queued write): `4000ms` toast with `Undo` cancelling queued write.
  4. **Irreversible** (payroll approved/paid, payslips sent, message sent, file deleted): **confirm before via `FiveHrCriticalConfirm` / `FiveHrAlertDialog`; NO Undo after**.
- **Errors:** Never use a disappearing toast for persistent errors, form validation, or permission denials — keep those beside the affected control or record (`FiveHrMessage` / `FiveHrStatePanel`).
- **Accessibility:** Pause auto-dismiss timer while TalkBack focus is inside the toast or while touched.

---

## 5. Biometric Sign-In Prompt

- **Role:** Optional Android convenience for **unlocking an existing signed-in session** (app resume / quick re-entry). It **never** replaces initial password/OAuth sign-in, server session verification, or human-in-the-loop payroll/HR confirmations.
- **Opt-in UX:** Offered inside Settings -> Security & Sign-in (`FiveHrSwitch` 52x32, OFF by default) or as a calm post-sign-in `FiveHrBottomSheet` (`Sign in faster with fingerprint or face` / `تسجيل دخول أسرع بالبصمة أو الوجه` with `Enable` primary + `Not now` ghost).
- **System Prompt (`BiometricPrompt`):**
  - Use AndroidX `BiometricPrompt` with `BIOMETRIC_STRONG` (fallback to `Use password` negative button, never an endless loop).
  - **Never imitate or draw a fake OS biometric dialog.** Explain why in a white `FiveHrCard` before invoking the OS sheet if needed.
  - Prompt copy (EN): Title `Unlock The Five HR`, Subtitle `Confirm it is you to open your company account`, Negative `Use password`.
  - Prompt copy (AR): Title `فتح The Five HR`, Subtitle `تأكّد من هويتك لفتح حساب شركتك`, Negative `استخدام كلمة المرور`.
- **Failure / Lockout:** On biometric error or lockout, drop cleanly to the standard Sign In screen (`01-sign-in.md`) with a calm `FiveHrMessage(Info)` explaining password sign-in is required. No error codes.

---

## 6. Push Notification Look & Channels

- **OS Permission Prompt (`POST_NOTIFICATIONS` on Android 13+):** Never fire on cold launch before sign-in. After sign-in (or in Settings -> My Notifications), explain value in a calm white `FiveHrBottomSheet` before launching the native Android permission dialog; never imitate the OS dialog.
- **Visual Style (Android System Shade):**
  - **Small icon:** Monochrome white vector glyph of The Five HR mark (never a coloured PNG or emoji).
  - **Accent colour:** `FiveHrPalette.Brand` (`#0011A8`) via `setColor(0xFF0011A8.toInt())` so app name and action labels carry brand blue.
  - **Large icon (optional):** Circular `FiveHrDinaPortrait` for Dina notifications or employee avatar for colleague requests (never on sensitive payroll alerts).
  - **Copy & numerals:** Calm, clear, sentence case, zero exclamation marks, EN or AR matching app locale, Latin digits `0-9`.
- **Lockscreen Privacy (`VISIBILITY_PRIVATE`):**
  - Payroll, payslip, and salary notifications **must** redact monetary amounts on the lockscreen (public summary: `New payslip ready` / `كشف مرتب جديد جاهز`; exact figures visible only after device unlock).
- **Android Notification Channels (user-configurable in OS & Settings -> My Notifications):**
  - `approvals` (High): Leave requests, attendance corrections, Dina pending confirmations, access requests.
  - `attendance` (Default): Shift check-in reminders, evidence updates.
  - `payroll` (Default, private visibility): Payslip issued, payroll run ready for approval.
  - `dina` (Default): Dina completed background reports or responses.
  - `general` (Low): Product updates and announcements.
- **Deep linking:** Tapping any push notification opens the exact target screen (`leaves?request=<id>`, `ai/approvals`, `payslips-mine/[period]`, `attendance`) and synthesises a proper back stack to Home so Back never strands the user.
