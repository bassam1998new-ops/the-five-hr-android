# Screen 03 - Employees List & Profile

**Web source:** `app/(app)/people/page.tsx`, `app/(app)/people/[id]/page.tsx`, `components/people/*`.
**Page shape:** Work page (directory list -> pushes native detail screen on tap; Back restores scroll position).

## Part A - Employees List (`/people`)
1. **TopBar:** Title `People` / `الموظفون` + primary trailing action `Add employee` (or FAB/button when permitted; max one primary button).
2. **Summary strip (`FiveHrNumberTiles`, 2-4 tiles):** Active employees, Needs setup, On leave today (label above number; avoids Arabic pluralisation issues).
3. **Search & Filters:**
   - `FiveHrSearchField` (`48.dp`, single focus outline on wrapper) + Department `FiveHrSelectField` (opens `FiveHrBottomSheet`).
   - Horizontal scrollable `FiveHrFilterChip` row: `All`, `Needs setup`, `Unlinked login`, `On leave`.
4. **Directory (`FiveHrGroupedList` in `LazyColumn`):**
   - Each row (`>= 56.dp`): `FiveHrAvatar` (`40.dp`) at start, bold employee name + quiet job title/department, trailing `FiveHrStatusDot` (Active/On leave/Setup needed) + mirrored chevron.
   - Paginated 25 items at a time with `Show more` secondary button at bottom.

## Part B - Employee Profile (`/people/[id]`)
1. **TopBar:** Mirrored back arrow + employee name + overflow `FiveHrOverflowMenu` (destructive items red and last).
2. **Identity Header (`FiveHrCard`):** `FiveHrAvatar` (`56.dp`), full name (`22sp` bold), role & department (`14sp` `textQuiet`), status dot + word, phone/email quick links (`48.dp` targets).
3. **Section Tabs (`FiveHrTabs`):** `Overview`, `Attendance`, `Leave`, `Payroll`, `Documents` (only tabs viewer is permitted to see; unavailable tabs hidden or show disabled reason).
4. **Overview Tab:**
   - Definition list card (label start-aligned, value end-aligned, absent values shown as quiet `Not set`).
   - Readiness / Setup flags (`FiveHrGroupedList` with `FiveHrStatusMark` Done/Attention + inline fix button).
   - Quick actions card (employment vs login actions; everyday removals use `FiveHrInlineConfirm`, permanent access removal uses `FiveHrAlertDialog`).
   - Redaction notice (`FiveHrMessage(Info)`) if salary/sensitive fields are hidden for viewer role.

## States
- **Loading:** `FiveHrSkeleton` matching KPI tiles + 6 directory rows (or profile header + 4 rows).
- **Empty (no employees):** `FiveHrStatePanel(Empty)` + `Add employee` primary button.
- **Filtered Empty:** `FiveHrStatePanel(Empty)` with `Clear filters` button.
- **Partial:** `FiveHrStatePanel(Partial)` amber banner naming which secondary area failed (e.g. Segment counts) + `Try again`.
- **Error:** `FiveHrStatePanel(Failed)` + `Try again`.
- **Denied:** `FiveHrStatePanel(Denied)` + `FiveHrRequestAccess`.

## Copy (EN / AR)
| Key | English (LTR) | Arabic (RTL) |
|---|---|---|
| Directory title | People | الموظفون |
| Search hint | Search by name, role, or email | ابحث بالاسم أو الوظيفة أو البريد |
| Add CTA | Add employee | إضافة موظف |
| Tabs | Overview / Attendance / Leave / Payroll / Documents | نظرة عامة / الحضور / الإجازات / الرواتب / المستندات |
| Denied | You do not have access to People. | لا تملك صلاحية الوصول إلى الموظفين. |

## Arabic / RTL & Accessibility
- **RTL mirroring:** TopBar back arrow (`hrBack`) and row chevrons (`chevRight`) mirror. Search icon sits at start of `FiveHrSearchField`; filter chips scroll right-to-left. Definition rows place label at start and value at end; `FiveHrTabs` scroll start-to-end.
- **Cairo type & numerals:** Arabic directory uses Cairo (`22sp` header, `16sp` employee names, `14sp` roles/metadata). Employee codes (`DEMO-001`) stay in `Spline Sans Mono` (`monoData`) with LTR Latin digits `0-9`; phone numbers (`+20 10 1234 5678`) use LTR bidi isolation so `+` stays on the left.
- **TalkBack & semantics:** Directory rows merge avatar description, name, role, and status into one focusable node. Filter chips announce selected state (`Selected, Needs setup`). Unavailable tabs remain focusable and announce their `disabledReason`. Absent fields read `Not set` / `غير محدد` instead of blank.
- **Touch targets & contrast:** Back button, overflow menu, filter chips, tab items, phone/email actions, and `Show more` all enforce `>= 48.dp`. `doneInk` (#205A2B) on `doneTint` (#E7F6EE) = 7.4:1; `infoInk` (#1D4980) on `infoTint` (#E9F1FB) = 7.9:1.
