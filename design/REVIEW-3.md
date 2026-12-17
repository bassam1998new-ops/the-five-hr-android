# Android UI Parity Review - Round 3: Leave, Approvals, Notifications, Profile (REVIEW-3)

**Reviewed commit:** `origin/staging` at `12ed1f0c701b` (includes PRs `#2437` leave, `#2438` approvals, `#2439` notifications, `#2440` profile; `#2441` documents, `#2443` payroll, `#2444` Dina, and `#2445` settings are reserved for `REVIEW-4`).
**Scope:**
- `ui/leave/LeavePreview.kt` + `res/values[-ar]/leave_review2.xml` vs `screens/05-leave-requests.md`
- `ui/approvals/ApprovalsPreview.kt` + `res/values[-ar]/approvals.xml` vs `screens/09-approvals-inbox.md`
- `ui/notifications/NotificationsPreview.kt` + `res/values[-ar]/notifications.xml` vs `screens/10-notifications.md`
- `ui/profile/ProfilePreview.kt` + `res/values[-ar]/profile.xml` vs `screens/11-my-profile-edit.md`

**Note on shared wrappers:** `PreviewPanel` / `EntryHome.kt` / `FiveLists.kt` were not re-read in this pass; inherited `PreviewPanel` gaps (`FiveHrSkeleton`, `Zero`/`Partial` states, `FiveHrRequestAccess`) are noted from `REVIEW-2.md` for verification.

---

## 1. Leave Requests (`05-leave-requests.md`)

| # | Screen / Section | File:Line | What Differs | Exact Fix |
|---|---|---|---|---|
| 1 | TopBar & primary CTA | `LeavePreview.kt:50` | Renders `Request leave` (`FivePrimaryButton`) in the screen body rather than as the `FiveHrTopBar` trailing action (confirm `EntryHome.kt` chrome). | Move `Request leave` to `FiveHrTopBar` trailing action (`>= 48.dp`) and keep the body starting with the view switcher. |
| 2 | View switcher | `LeavePreview.kt:51` | Uses `FiveHrFilterStrip` for `Live` / `History` instead of `FiveHrSegmentedControl`. | Replace line 51 with `FiveHrSegmentedControl(listOf(leave_live, leave_history), history) { history = it }`. |
| 3 | History + Waiting filter conflict | `LeavePreview.kt:42,60` | When `history == 1` (`History`), line 42 excludes `status == 0` (`Waiting`), yet line 60 still shows the `Waiting` chip — tapping it always yields an empty list. | Hide the `Waiting` chip when `history == 1` (reset `filter = 0` when switching to `History`). |
| 4 | Empty state CTA | `LeavePreview.kt:61` | Uses `PreviewPanel(PreviewState.Zero, ..., {})` with a no-op retry lambda and no `Request leave` CTA for employees. | Render `FiveHrStatePanel(Empty)` with a `Request leave` button for employees, and `FiveHrStatePanel(Zero)` for HR when the queue is clear. |
| 5 | Deep-link focus | `LeavePreview.kt:31,99` | `initialRecordId` opens the detail sheet immediately instead of scrolling to and highlighting the target request card in the list. | Keep the sheet option or scroll/highlight the matching row (`brandTint` outline) when `initialRecordId` matches. |
| 6 | HR row requester name | `LeavePreview.kt:64-67` | In HR view (`!employeeRole`), `name` is passed only to `FiveHrAvatar(name)`; the visible row title is the leave type (`Annual leave`) with no requester name shown or announced. | Show `requester - leave type` (or requester title, type + date subtitle) in HR mode and merge requester, type, dates, day count, and status into TalkBack semantics. |
| 7 | Detail status colour | `LeavePreview.kt:102` | `FiveHrStatusDot(labels[record.status])` omits the status colour parameter, so Waiting, Approved, and Declined all render the same default colour inside the sheet. | Pass the same `when (record.status)` colour mapping used in lines 68-69 (`attention`, `done`, `failed`). |
| 8 | Date format | `LeavePreview.kt:76-78` | Displays selected range as raw ISO `YYYY-MM-DD - YYYY-MM-DD` instead of localized short dates (`17 Oct - 19 Oct`, Latin digits `0-9`). | Format with `DateTimeFormatter.ofPattern("d MMM", locale)` (forcing Latin digits `0-9` via `DecimalStyle.STANDARD`). |
| 9 | Note input & detail fields | `LeavePreview.kt:82,104` | Uses single-line `FiveField` instead of `FiveHrTextareaField`, and the detail sheet prints `review_not_set` without a balance-impact row. | Switch line 82 to `FiveHrTextareaField` and add a balance-impact line in the detail sheet when balance data is connected. |
| 10 | DatePicker height | `LeavePreview.kt:89-92` | Hardcodes `Modifier.height(400.dp)` on `DateRangePicker`, which can clip on small phones or scaled fonts, and uses `FiveSecondaryButton` as the trigger (`line 80`). | Use `Modifier.heightIn(min = 360.dp, max = 480.dp)` or scrollable dialog content; trigger from a field-style row with calendar glyph. |
| 11 | Discard & cancel confirmation | `LeavePreview.kt:95-98,109-113` | Uses plain `AlertDialog` instead of `FiveHrAlertDialog`, and `cancelConfirm` uses brand-blue `FivePrimaryButton` for destructive `Cancel request` without `FiveHrInlineConfirm` or focus shifting to safe `Keep`. | Use `FiveHrAlertDialog` for discard (initial focus on `Keep editing`) and `FiveHrInlineConfirm` for cancel (red `Cancel request`, initial focus on `Keep`). |
| 12 | Approve / Decline a11y & tone | `LeavePreview.kt:115-117` | Buttons lack requester-specific `contentDescription` (`Approve leave for <name>`), and `Decline` uses neutral `FiveSecondaryButton` instead of danger tone. | Add `semantics { contentDescription = ... }` with the requester name and apply danger/secondary-danger styling to `Decline`. |

### What Already Matches Well
- `LeavePreview.kt:44-46`: Dirty-form guard checks every field before closing.
- `LeavePreview.kt:83,112,115,117`: Offline buttons stay disabled with `disabledReason = review_not_connected` — no fabricated writes.
- `values-ar/leave_review2.xml`: Clean Modern Standard Arabic with Latin digits `0-9` and zero exclamation marks.

---

## 2. Approvals Inbox (`09-approvals-inbox.md`)

| # | Screen / Section | File:Line | What Differs | Exact Fix |
|---|---|---|---|---|
| 1 | View switcher | `ApprovalsPreview.kt:36` | Uses `FiveHrFilterStrip(buckets, bucket)` instead of `FiveHrSegmentedControl`. | Replace with `FiveHrSegmentedControl` (`Waiting / To check / History` for HR/Owner; `Needs you / Mine` for employees). |
| 2 | Zero state component | `ApprovalsPreview.kt:41` | Empty list renders plain `FiveCard { Text(approval_zero) }` instead of `FiveHrStatePanel(Zero)` with neutral icon. | Replace with `FiveHrStatePanel(Zero, ...)`. |
| 3 | Sample row identity | `ApprovalsPreview.kt:44,46` | Every non-Dina row passes `people_sample_one` to `FiveHrAvatar` and reuses identical `approval_sample_meta` with no requester name. | Give each sample approval its own fictional requester/action summary so HR can distinguish rows at a glance. |
| 4 | Status mark & chevron | `ApprovalsPreview.kt:47` | Passes `item.bucket == 2` to `FiveHrStatusMark`, so `To check` (`bucket == 1`) shares the same amber state as `Waiting` (`0`); omits trailing mirrored chevron. | Distinguish `Waiting` (`Attention`), `To check` (neutral/info review icon), and `History` (`Done`), and append a mirrored `chevRight` glyph. |
| 5 | Stale Dina proposal callout | `ApprovalsPreview.kt:61` | Renders bare `Text(approval_stale, color = attentionInk)` instead of `FiveHrMessage(tone = Attention)` and lacks `LiveRegionMode.Polite` announcement. | Wrap in `FiveHrMessage(tone = Attention)` with `Modifier.semantics { liveRegion = LiveRegionMode.Polite }`. |
| 6 | Diff card clarity | `ApprovalsPreview.kt:55-60` | Stacks `Before` and `After` text lines in one plain `FiveCard` without visual separation or directional diff cue. | Pair `Before` (quiet/muted row) and `After` (tinted highlight row) with a divider or mirrored arrow between them. |
| 7 | Decline tone & Partial state | `ApprovalsPreview.kt:51,69` | `Decline` uses neutral `FiveSecondaryButton` instead of danger tone, and `PreviewStates` omits the `Partial` banner state required when one queue source fails. | Style `Decline` with danger tone and add a `Partial` state preview (`FiveHrStatePanel(Partial)` + `Try again`). |
| 8 | Pending badge & AR segment label | `ApprovalsPreview.kt:31` | No pending count exposed for the TopBar badge; `values/approvals.xml` reuses `leave_waiting` (`بانتظار الموافقة` in AR) instead of the spec's `قيد الانتظار`. | Expose pending count to TopBar badge and add dedicated `approval_waiting` string (`Waiting` / `قيد الانتظار`). |

### What Already Matches Well
- `ApprovalsPreview.kt:54-61`: Stale Dina proposal hides `Confirm`/`Decline` action buttons completely (enforces `AI-001`).
- `ApprovalsPreview.kt:62-64`: Receipt review (`To check`) exposes only `I checked it by hand`, never a replay action.
- `values/approvals.xml` & `values-ar/approvals.xml`: Exact zero-state copy parity EN + AR.

---

## 3. Notifications (`10-notifications.md`)

| # | Screen / Section | File:Line | What Differs | Exact Fix |
|---|---|---|---|---|
| 1 | Action placement | `NotificationsPreview.kt:37-40` | `Mark all read` and `My notifications settings` render as two full-width stacked `FiveSecondaryButton`s inside the body instead of `FiveHrTopBar` trailing controls. | Move `Mark all read` (text action, `>= 48.dp`) and a Settings gear icon (`48.dp`) into `FiveHrTopBar` trailing actions. |
| 2 | Unread vs read title weight | `NotificationsPreview.kt:47-59` | Read and unread rows render identical title styling in `FiveHrGroupRow`; only the trailing dot changes (spec: bold `ink` for unread, regular `text` for read). | Add an `emphasized` / `titleWeight` parameter to `FiveHrGroupRow` driven by `isUnread`. |
| 3 | Semantic tile colours | `NotificationsPreview.kt:56` | Every non-Dina icon tile uses `FiveHrTheme.colors.brand`, including the `alert` product-update tile (`line 23`). | Map tile colour by notification type: `brand` (general/leave/payroll), `attention` (action needed), `done` (confirmed), `failed` (failure). |
| 4 | Unread indicator density | `NotificationsPreview.kt:59` | Displays visible `Unread` text next to the dot on every unread row instead of a compact `8.dp` `brand` dot with `Unread` in merged TalkBack semantics. | Render an `8.dp` `brand` circle at trailing edge and append `notice_unread` to the row's semantics. |
| 5 | Zero state & error copy | `NotificationsPreview.kt:42,64` | Uses plain `FiveCard { Text(notice_caught_up) }` instead of `FiveHrStatePanel(Zero)`, and lacks the dedicated error copy (`We could not load your notifications.` / `تعذر تحميل الإشعارات.`). | Use `FiveHrStatePanel(Zero)` and pass dedicated `notice_load_error` strings to `Failed` state. |
| 6 | OS notifications off banner | `NotificationsPreview.kt:41` | Missing non-blocking `FiveHrMessage(Info)` with `Turn on in Android settings` CTA when OS push permission is blocked. | Add an optional `notificationsBlocked` flag rendering `FiveHrMessage(Info)` above the list when live push is wired. |
| 7 | Bidi-safe timestamp separator | `NotificationsPreview.kt:49` | Concatenates body and timestamp with `" - "` in one string, which can visually reorder in Arabic RTL with Latin digits. | Place timestamp on a separate quiet metadata row or isolate it with Unicode bidi isolates inside a dedicated meta slot. |
| 8 | Arabic tab grammar | `NotificationsPreview.kt:35` + `values-ar/notifications.xml` | Reuses singular `notice_unread` (`غير مقروء`) inside the tab label instead of `غير مقروءة` from the spec. | Add `notice_tab_unread` (`Unread` / `غير مقروءة`) for the tab label and keep `notice_unread` for row semantics. |
| 9 | Unused import & minor sheet | `NotificationsPreview.kt:5,65-67` | Unused `CircleShape` import on line 5; Product Update bottom sheet repeats the one-line body with no timestamp or close button. | Remove line 5 import and add date metadata + `Close` action to the update sheet. |

### What Already Matches Well
- `NotificationsPreview.kt:31`: Role-scoping hides HR-only approval notice from employees.
- `NotificationsPreview.kt:38-39`: `Mark all read` disables cleanly with `notice_caught_up` reason when unread count is `0`.
- `NotificationsPreview.kt:22` + `values/notifications.xml`: Never exposes salary numbers in payroll notification previews.

---

## 4. My Profile & Edit (`11-my-profile-edit.md`)

| # | Screen / Section | File:Line | What Differs | Exact Fix |
|---|---|---|---|---|
| 1 | Config-change edit loss (bug) | `ProfilePreview.kt:22,24-28` | `editing` uses `rememberSaveable`, but `name`, `phone`, `emergency`, `emergencyPhone`, and `address` use plain `remember`. Rotating the device while editing wipes every field and leaves `name` blank (false `"Enter a name"` error). | Change lines 24-28 to `rememberSaveable`. |
| 2 | Edit & photo trigger placement | `ProfilePreview.kt:38,46-47` | `Edit` sits inside the identity `FiveCard` as a full-width `FivePrimaryButton` instead of the `FiveHrTopBar` trailing action; `Change profile photo` is a disabled button instead of a camera badge on the avatar. | Move `Edit` to TopBar trailing action (`48.dp`) and overlay a `48.dp` touch-target camera badge at `Alignment.BottomEnd` of `FiveHrAvatar`. |
| 3 | Sticky bottom bar + IME | `ProfilePreview.kt:55-56` | `Save changes` and `Cancel` are inline inside the scrolling edit card rather than pinned in a sticky bottom bar above `imePadding()`. | Render the action row in `Scaffold.bottomBar` (or pinned bottom container with `Modifier.imePadding()`) only when `editing == true`. |
| 4 | Address input & phone bidi | `ProfilePreview.kt:51,53-54` | `Address` uses single-line `FiveField` instead of `FiveHrTextareaField`; phone fields lack explicit LTR bidi isolation in Arabic RTL. | Use `FiveHrTextareaField` for address and force `TextDirection.Ltr` on phone inputs while keeping labels RTL. |
| 5 | Job title & max width | `ProfilePreview.kt:41,49` | Displays department only without job title, and has no `widthIn(max = 560.dp)` constraint on tablets/wide screens. | Add job title line and wrap the edit column in `Modifier.widthIn(max = 560.dp)`. |
| 6 | Read-only values & Request a change | `ProfilePreview.kt:58-62` | Company-managed rows repeat only `"Managed by HR, read only"` with no sample field values and no `Request a change` button. | Show sample read-only values alongside `Managed by HR` and add a `Request a change` action. |
| 7 | Unlinked state & discard dialog | `ProfilePreview.kt:35,66-68` | Unlinked empty state relies on `PreviewPanel` without `Contact HR` / `FiveHrRequestAccess`; discard confirmation uses plain `AlertDialog` with no focus shift to `Keep editing`. | Pass a `Contact HR` action on unlinked empty state and swap `AlertDialog` for `FiveHrAlertDialog` focusing `Keep editing` first. |

### What Already Matches Well
- `ProfilePreview.kt:33`: `BackHandler(editing) { close() }` protects unsaved edits on predictive/system back.
- `ProfilePreview.kt:42`: Employee code uses `FiveHrTheme.textStyles.monoData` (`Spline Sans Mono`).
- `values/profile.xml` & `values-ar/profile.xml`: `Managed by HR, read only` / `يُدار من قِبل الموارد البشرية، للعرض فقط` matches spec exactly.
