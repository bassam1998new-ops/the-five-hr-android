# Android UI Fix Plan (`FIX-PLAN.md`)

Groups every finding from `REVIEW-1.md`, `REVIEW-2.md`, `REVIEW-3.md`, and `REVIEW-4.md` into **6 small, ordered builder PRs** organized by shared root cause.

**Execution note:** `REVIEW-4.md` was still merging to `staging` when this plan was branched; its findings are included here from the `REVIEW-4` draft authored in the previous turn. Each PR targets `staging` only.

---

## Summary & Recommended Order

| Order | PR | Shared Cause | Findings Covered | Risk / Dependency |
|---|---|---|---|---|
| 1 | **PR-1** | Foundation: Fonts, Scaffold, TopBar & Shared Controls | R1 `#1–#8, #14` | Unblocks all screen PRs |
| 2 | **PR-2** | `FiveHrStatePanel` (`Skeleton`, `Zero`, `Empty`, `Partial`, `RequestAccess`) | R1 `#9–#10`, R2 `#6`, R3 Leave `#4`, R3 Approvals `#2, #7`, R3 Notifications `#5`, R3 Profile `#7`, R4 Documents `#5` | Shared state contract |
| 3 | **PR-3** | Navigation Chrome: `FiveHrTopBar` Trailing Actions & `FiveHrSegmentedControl` | R1 `#11`, R2 `#1`, R3 Leave `#1–#2`, R3 Approvals `#1`, R3 Notifications `#1`, R3 Profile `#2`, R4 Documents `#1`, R4 Dina `#1` | Uses PR-1 `FiveHrScreenScaffold` |
| 4 | **PR-4** | Danger Confirm Dialogs, Dirty-Form Guards & `BackHandler` | R3 Leave `#11`, R3 Profile `#7`, R4 Documents `#4, #7`, R4 Payroll `#5, #7`, R4 Dina `#5`, R4 Settings `#3` | Safe focus & destructive tone |
| 5 | **PR-5** | Data Density, Forms, Rows & Screen-Specific Fixes | R1 `#12–#13`, R2 `#2–#5`, R3 Leave `#3, #5, #7, #9–#10`, R3 Approvals `#3–#6`, R3 Notifications `#2–#4, #6, #9`, R3 Profile `#1, #3, #5–#6`, R4 Documents `#2, #6`, R4 Payroll `#1, #3–#4, #6`, R4 Dina `#2–#4`, R4 Settings `#1–#2` | Main parity sweep |
| 6 | **PR-6** | Accessibility Semantics, Bidi / Date Formatting & Arabic Copy | R3 Leave `#6, #8, #12`, R3 Approvals `#8`, R3 Notifications `#7–#8`, R3 Profile `#4`, R4 Documents `#3`, R4 Payroll `#2`, R4 Dina `#6`, R4 Settings `#4` | Polish & RTL/TalkBack verification |

---

## PR-1: Foundation — Fonts, App Shell Scaffold & Shared Controls
**Why first:** Bundling the real OFL fonts, wrapping authenticated screens in `FiveHrScreenScaffold`, and upgrading `FiveControls.kt` unblocks every downstream screen PR without churning layout twice.

- **Files:**
  - `android/app/src/main/java/space/thefive/hr/foundation/MainActivity.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/theme/Type.kt`
  - `android/app/src/main/res/font/` (Poppins, Mulish, Cairo, Spline Sans Mono OFL TTFs)
  - `android/app/src/main/java/space/thefive/hr/ui/components/FiveControls.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/entry/EntryHome.kt`
- **Findings:**
  - `R1 #1` — `MainActivity.kt:31-35`: Wrap authenticated screens in `FiveHrScreenScaffold` (`FiveHrTopBar`, role-aware `FiveHrBottomBar`, `FiveHrToastHost`).
  - `R1 #2` — `FiveControls.kt:32-37`: Upgrade `FivePrimaryButton` to `FiveHrButton` (pressed scale, `Busy`/`Done`/`Failed` states, disabled tokens).
  - `R1 #3` — `FiveControls.kt:55-61`: Explicit `BorderStroke(1.dp, lineStrong)`, V2 `brandTint` variant, and disabled tokens on `FiveSecondaryButton`.
  - `R1 #4` — `FiveControls.kt:71-78`: Add Level 1 elevation (`FiveHrElevation.Card = 2.dp`, soft `#0F1733` 5% shadow) to `FiveCard`.
  - `R1 #5` — `FiveControls.kt:90-99`: Upgrade `FiveField` to label-above, `48.dp` box, hint/error-below pattern.
  - `R1 #6` — `EntryHome.kt:42-45`: Sign In hierarchy (`32sp` title), EN/العربية toggle, `Forgot password?`, `Continue with Google`.
  - `R1 #7` — `EntryHome.kt:51-57`: Password `FiveHrTextField` (`48.dp`, show/hide toggle, `KeyboardType.Password`, error state).
  - `R1 #8` — `EntryHome.kt:64-74`: Build Home with `FiveHrTopBar`, `FiveHrNumberTiles`, `Needs attention` `FiveHrGroupedList`, role-aware `FiveHrBottomBar`; move `Sign out` to Settings.
  - `R1 #14` — `Type.kt:29` & `MainActivity.kt:31`: Bundle four OFL TTF families and pass `FiveHrFontFamilies(...)` to `TheFiveHrTheme`.

---

## PR-2: Shared State Panels (`FiveHrStatePanel`)
**Why grouped:** `PreviewPanel` currently uses a bare spinner and misses `Zero`, `Partial`, and `FiveHrRequestAccess`, causing the same gap to repeat across 7 screens.

- **Files:**
  - `android/app/src/main/java/space/thefive/hr/ui/entry/PreviewStates.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/attendance/AttendancePreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/leave/LeavePreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/approvals/ApprovalsPreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/notifications/NotificationsPreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/profile/ProfilePreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/documents/DocumentsPreview.kt`
- **Findings:**
  - `R1 #9` — `PreviewStates.kt:23-32`: Horizontal `LazyRow`/`FlowRow` dev chips (`>= 48.dp`); add `Zero` and `Partial` states.
  - `R1 #10` — `PreviewStates.kt:42-51`: Replace bare spinner with `FiveHrSkeleton`, add `48.dp` icon tile to `Empty`/`Error`/`NoAccess`, embed `FiveHrRequestAccess`.
  - `R2 #6` — `AttendancePreview.kt:40,61`: Adopt `FiveHrStatePanel` (`Skeleton`, `Zero`, `RequestAccess`).
  - `R3 Leave #4` — `LeavePreview.kt:61`: `FiveHrStatePanel(Empty)` with `Request leave` CTA for employees; `Zero` for HR.
  - `R3 Approvals #2, #7` — `ApprovalsPreview.kt:41,51,69`: `FiveHrStatePanel(Zero)` and `Partial` banner preview.
  - `R3 Notifications #5` — `NotificationsPreview.kt:42,64`: `FiveHrStatePanel(Zero)` and dedicated `notice_load_error` copy.
  - `R3 Profile #7` (unlinked state part) — `ProfilePreview.kt:35`: Add `Contact HR` / `FiveHrRequestAccess` on unlinked empty state.
  - `R4 Documents #5` — `DocumentsPreview.kt:42,49-51`: `FiveHrStatePanel(Empty)` with contextual copy and `Clear filters`.

---

## PR-3: Navigation Chrome — `FiveHrTopBar` Trailing Actions & `FiveHrSegmentedControl`
**Why grouped:** Multiple screens still place primary CTAs or Back buttons in the body and use `FiveHrFilterStrip` for top-level view switching.

- **Files:**
  - `android/app/src/main/java/space/thefive/hr/ui/people/PeoplePreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/attendance/AttendancePreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/leave/LeavePreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/approvals/ApprovalsPreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/notifications/NotificationsPreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/profile/ProfilePreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/documents/DocumentsPreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/dina/DinaPreview.kt`
- **Findings:**
  - `R1 #11` — `PeoplePreview.kt:44-47`: Replace Back button with `FiveHrTopBar` (mirrored `hrBack`, `48.dp`) + summary `FiveHrNumberTiles` + search/filter strip.
  - `R2 #1` — `AttendancePreview.kt:36-38`: Replace Back button with `FiveHrTopBar`, add month picker pill and HR `FiveHrSegmentedControl` (`Calendar` / `By person`).
  - `R3 Leave #1` — `LeavePreview.kt:50`: Move `Request leave` to `FiveHrTopBar` trailing action (`>= 48.dp`).
  - `R3 Leave #2` — `LeavePreview.kt:51`: Replace `FiveHrFilterStrip` (`Live`/`History`) with `FiveHrSegmentedControl`.
  - `R3 Approvals #1` — `ApprovalsPreview.kt:36`: Replace `FiveHrFilterStrip` (`buckets`) with `FiveHrSegmentedControl`.
  - `R3 Notifications #1` — `NotificationsPreview.kt:37-40`: Move `Mark all read` and Settings gear icon into `FiveHrTopBar` trailing actions.
  - `R3 Profile #2` — `ProfilePreview.kt:38,46-47`: Move `Edit` to `FiveHrTopBar` trailing action; overlay `48.dp` camera badge on `FiveHrAvatar`.
  - `R4 Documents #1` — `DocumentsPreview.kt:41`: Move `Upload document` to `FiveHrTopBar` trailing action for HR mode.
  - `R4 Dina #1` — `DinaPreview.kt:29-34`: Hoist History and Settings `FiveHrIconButton` actions into `FiveHrTopBar`.

---

## PR-4: Danger Confirm Dialogs, Dirty-Form Guards & `BackHandler`
**Why grouped:** Destructive actions across 5 screens use brand-blue primary buttons or plain `AlertDialog` without initial focus on the safe cancel/keep option, and two screens have missing dirty-form or back-guard logic.

- **Files:**
  - `android/app/src/main/java/space/thefive/hr/ui/leave/LeavePreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/profile/ProfilePreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/documents/DocumentsPreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/payroll/PayrollPreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/dina/DinaPreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/settings/SettingsPreview.kt`
- **Findings:**
  - `R3 Leave #11` — `LeavePreview.kt:95-98,109-113`: Use `FiveHrAlertDialog` for discard (focus `Keep editing`) and `FiveHrInlineConfirm` for cancel (red `Cancel request`, focus `Keep`).
  - `R3 Profile #7` (dialog part) — `ProfilePreview.kt:66-68`: Swap plain `AlertDialog` for `FiveHrAlertDialog` focusing `Keep editing` first.
  - `R4 Documents #4` — `DocumentsPreview.kt:81-86`: Use `FiveHrInlineConfirm` / `FiveHrAlertDialog` with danger styling on `Delete document` and focus on `Keep`.
  - `R4 Documents #7` — `DocumentsPreview.kt:62`: Add dirty-form guard (`FiveHrAlertDialog`) when closing upload sheet with modified fields.
  - `R4 Payroll #5` — `PayrollPreview.kt:113-117`: Danger styling for `Remove from run` with safe focus on `Keep`.
  - `R4 Payroll #7` — `PayrollPreview.kt:34`: Guard `BackHandler(selected!=null && sheet.isBlank())` so Back dismisses the open sheet before exiting payslip detail.
  - `R4 Dina #5` — `DinaPreview.kt:120`: Apply `color = FiveHrTheme.colors.failed` to `Reset` confirmation text and focus `Cancel`.
  - `R4 Settings #3` — `SettingsPreview.kt:87-90`: Request initial focus on `Cancel` via `FocusRequester` in Sign-out dialog.

---

## PR-5: Data Density, Forms, Rows & Screen-Specific Fixes
**Why grouped:** Fixes card nesting, missing fields/glyphs, `rememberSaveable` state loss, multi-line textareas, and status indicator colour consistency.

- **Files:**
  - `android/app/src/main/java/space/thefive/hr/ui/people/PeoplePreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/attendance/AttendancePreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/leave/LeavePreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/approvals/ApprovalsPreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/notifications/NotificationsPreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/profile/ProfilePreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/documents/DocumentsPreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/payroll/PayrollPreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/dina/DinaPreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/settings/SettingsPreview.kt`
- **Findings:**
  - `R1 #12` — `PeoplePreview.kt:68-73`: Flatten double card nesting into one `FiveHrGroupedList` with `FiveHrAvatar`, `FiveHrStatusDot`, mirrored chevron.
  - `R1 #13` — `PeoplePreview.kt:58-63`: Profile identity card (`56.dp` avatar), role-filtered `FiveHrTabs`, definition rows, readiness `FiveHrGroupedList`.
  - `R2 #2` — `AttendancePreview.kt:41-46`: Split Today `FiveHrCard`, `FiveHrNumberTiles`, and Daily log `FiveHrGroupedList`.
  - `R2 #3` — `AttendancePreview.kt:48-50`: Selectable `FiveHrGroupRow` / `FiveHrWizardStepper` for check-in methods + GPS recovery path.
  - `R2 #4` — `AttendancePreview.kt:51-58`: Replace inner `FiveCard` with `FiveHrMessage(tone = Info, onWhiteSurface = true)`.
  - `R2 #5` — `AttendancePreview.kt:50-58`: Pre-camera permission card + mandatory `#FFFFFF` camera surface contract.
  - `R3 Leave #3` — `LeavePreview.kt:42,60`: Hide `Waiting` chip when `history == 1`.
  - `R3 Leave #5` — `LeavePreview.kt:31,99`: Scroll/highlight matching row on `initialRecordId`.
  - `R3 Leave #7` — `LeavePreview.kt:102`: Pass status colour mapping to `FiveHrStatusDot` inside detail sheet.
  - `R3 Leave #9` — `LeavePreview.kt:82,104`: Switch note input to `FiveHrTextareaField` and add balance-impact row.
  - `R3 Leave #10` — `LeavePreview.kt:80,89-92`: `heightIn(min = 360.dp, max = 480.dp)` on `DateRangePicker`; field-style trigger with calendar glyph.
  - `R3 Approvals #3` — `ApprovalsPreview.kt:44,46`: Distinct fictional requester/action summary per sample approval row.
  - `R3 Approvals #4` — `ApprovalsPreview.kt:47`: Distinguish `Waiting`, `To check`, and `History` marks + trailing mirrored chevron.
  - `R3 Approvals #5` — `ApprovalsPreview.kt:61`: Wrap stale Dina callout in `FiveHrMessage(tone = Attention)` with `LiveRegionMode.Polite`.
  - `R3 Approvals #6` — `ApprovalsPreview.kt:55-60`: Visual separation/directional cue between `Before` and `After`.
  - `R3 Notifications #2` — `NotificationsPreview.kt:47-59`: Emphasize unread titles (`titleWeight` / `emphasized` param on `FiveHrGroupRow`).
  - `R3 Notifications #3` — `NotificationsPreview.kt:56`: Map icon tile colour by notification type (`brand`, `attention`, `done`, `failed`).
  - `R3 Notifications #4` — `NotificationsPreview.kt:59`: Compact `8.dp` `brand` unread dot instead of visible `Unread` text.
  - `R3 Notifications #6` — `NotificationsPreview.kt:41`: Optional `notificationsBlocked` `FiveHrMessage(Info)` banner.
  - `R3 Notifications #9` — `NotificationsPreview.kt:5,65-67`: Remove unused `CircleShape` import; add date metadata + `Close` action to Product Update sheet.
  - `R3 Profile #1` — `ProfilePreview.kt:22,24-28`: Change `name`, `phone`, `emergency`, `emergencyPhone`, `address` to `rememberSaveable` (fixes rotation data loss bug).
  - `R3 Profile #3` — `ProfilePreview.kt:55-56`: Pin `Save changes`/`Cancel` in sticky bottom bar above `imePadding()` when `editing == true`.
  - `R3 Profile #5` — `ProfilePreview.kt:41,49`: Add job title line and `Modifier.widthIn(max = 560.dp)`.
  - `R3 Profile #6` — `ProfilePreview.kt:58-62`: Show sample read-only values + `Request a change` action.
  - `R4 Documents #2` — `DocumentsPreview.kt:55`: Replace `FiveGlyph("payroll")` with a document glyph.
  - `R4 Documents #6` — `DocumentsPreview.kt:74-75`: Pass status colour mapping to `FiveHrStatusDot` in detail sheet.
  - `R4 Payroll #1` — `PayrollPreview.kt:33`: Remove dead `fun amount(value:String)=value`.
  - `R4 Payroll #3` — `PayrollPreview.kt:92-93`: Deduplicate `Deductions` header vs row label.
  - `R4 Payroll #4` — `PayrollPreview.kt:84-85`: Derive gross pay from numeric `base + bonus`.
  - `R4 Payroll #6` — `PayrollPreview.kt:119`: Switch `Your question` input to `FiveHrTextareaField`.
  - `R4 Dina #2` — `DinaPreview.kt:50`: Use `Modifier.widthIn(max = 280.dp)` so short user bubbles hug text.
  - `R4 Dina #3` — `DinaPreview.kt:62-67`: Replace raw `OutlinedTextField` with shared `FiveHrChatComposer` / `FiveHrTextareaField`.
  - `R4 Dina #4` — `DinaPreview.kt:88`: Show selected language subtitle on `Response language` row.
  - `R4 Settings #1` — `SettingsPreview.kt:29-59`: Hide empty `FiveHrGroupedList` sections on search; show `No settings match` + `Clear search`.
  - `R4 Settings #2` — `SettingsPreview.kt:36-37,46`: Add missing `start={FiveGlyph(...)}` on `Dina settings`, `Documents`, and `Access requests`.

---

## PR-6: Accessibility Semantics, Bidi / Date Formatting & Arabic Copy
**Why last:** Final polish pass across TalkBack labels, `Role.Switch` touch targets, `TextDirection.Ltr` phone/number isolation, `DecimalStyle.STANDARD` short dates, and Arabic grammar.

- **Files:**
  - `android/app/src/main/java/space/thefive/hr/ui/leave/LeavePreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/approvals/ApprovalsPreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/notifications/NotificationsPreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/profile/ProfilePreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/documents/DocumentsPreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/payroll/PayrollPreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/dina/DinaPreview.kt`
  - `android/app/src/main/java/space/thefive/hr/ui/settings/SettingsPreview.kt`
  - `android/app/src/main/res/values[-ar]/approvals.xml`
  - `android/app/src/main/res/values[-ar]/notifications.xml`
- **Findings:**
  - `R3 Leave #6` — `LeavePreview.kt:64-67`: Show requester name in HR row and merge requester/type/dates/days/status into TalkBack semantics.
  - `R3 Leave #8` — `LeavePreview.kt:76-78`: Format date range as localized short dates (`17 Oct - 19 Oct`, `DecimalStyle.STANDARD`).
  - `R3 Leave #12` — `LeavePreview.kt:115-117`: Requester-specific `contentDescription` on Approve/Decline + danger tone on `Decline`.
  - `R3 Approvals #8` — `ApprovalsPreview.kt:31` + `values[-ar]/approvals.xml`: Expose pending count for TopBar badge; add `approval_waiting` (`Waiting` / `قيد الانتظار`).
  - `R3 Notifications #7` — `NotificationsPreview.kt:49`: Bidi-safe separate metadata slot for timestamps in Arabic RTL.
  - `R3 Notifications #8` — `NotificationsPreview.kt:35` + `values-ar/notifications.xml`: Add `notice_tab_unread` (`Unread` / `غير مقروءة`).
  - `R3 Profile #4` — `ProfilePreview.kt:51,53-54`: `FiveHrTextareaField` for address; `TextDirection.Ltr` on phone inputs in Arabic RTL.
  - `R4 Documents #3` — `DocumentsPreview.kt:65`: Replace raw `YYYY-MM-DD` input with `DatePickerDialog` trigger formatting localized short dates (`17 Oct 2027`).
  - `R4 Payroll #2` — `PayrollPreview.kt:55,81`: Format payday with month context (`28 Oct`) via localized string resource.
  - `R4 Dina #6` — `DinaPreview.kt:104`: Add `contentDescription` to `LinearProgressIndicator` announcing `120 / 500`.
  - `R4 Settings #4` — `SettingsPreview.kt:72-75`: Make full `FiveHrGroupRow` toggleable with `Role.Switch` (`>= 48.dp` touch target).
