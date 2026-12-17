# Screen 05 - Leave Requests

**Web source:** `app/(app)/leaves/page.tsx`, `app/(app)/leave-mine/page.tsx`, `components/leaves/leaves-screen.tsx`.
**Page shape:** Work page inside `FiveHrScreenScaffold` with `FiveHrTopBar` and `FiveHrBottomBar`.

## Layout & Structure
1. **TopBar:** Title `Leave` / `الإجازات` + primary action `Request leave` (opens `FiveHrBottomSheet` form).
2. **View Switcher (`FiveHrSegmentedControl`):** `Live` (open requests + last 12 months) | `History`.
3. **Balances / Counts (`FiveHrNumberTiles`, 2-4 tiles):**
   - Employee: Annual left, Sick used, Pending requests.
   - HR/Manager: Waiting for approval, Approved this month, Out today.
4. **Filter Chips (`FiveHrFilterChip`):** `All`, `Waiting`, `Approved`, `Declined`.
5. **Requests List (`FiveHrGroupedList`):**
   - Row (`>= 56.dp`): Employee `FiveHrAvatar` (HR view) or Leave type icon tile (Employee view), leave type + date range (`17 Oct - 19 Oct, 3 days`, Latin digits `0-9`), trailing `FiveHrStatusDot` + word.
   - Deep-link focus (`?request=<id>`): highlights and scrolls to that exact request card at top.
   - Tapping a row opens detail `FiveHrBottomSheet` showing dates, balance impact, reason, attachment, and actions:
     - HR/Manager on waiting request: `Approve` (primary) + `Decline` (danger/secondary with optional reason field).
     - Employee on own waiting request: `Cancel request` via `FiveHrInlineConfirm` (red `Cancel request` + safe `Keep`).
6. **Request Leave Sheet (`FiveHrBottomSheet`):** Leave type (`FiveHrSelectField`), start/end dates (native Material 3 DateRangePicker themed with `FiveHrLightColorScheme`), calculated days summary, optional note (`FiveHrTextareaField`), pinned `Send request` (`52.dp` primary button).

## States
- **Loading:** `FiveHrSkeleton` for balance tiles + 4 request rows.
- **Empty / Zero:** `FiveHrStatePanel(Empty)` + `Request leave` CTA (or `Zero` for HR when no requests wait).
- **Error:** `FiveHrStatePanel(Failed)` + `Try again`; submission failure stays inline inside sheet.
- **Denied:** `FiveHrStatePanel(Denied)` + `FiveHrRequestAccess`.

## Copy (EN / AR)
| Key | English (LTR) | Arabic (RTL) |
|---|---|---|
| Title | Leave | الإجازات |
| Primary CTA | Request leave | طلب إجازة |
| Segments | Live / History | الحالية / السجل |
| Actions | Approve / Decline | موافقة / رفض |
| Cancel confirm | Cancel this leave request? | هل تريد إلغاء طلب الإجازة؟ |

## Arabic / RTL & Accessibility
- **RTL mirroring:** `FiveHrSegmentedControl` (`Live` / `History`), `FiveHrFilterChip` strip, and request rows mirror cleanly. Date picker calendar arrows flip direction in RTL; `FiveHrInlineConfirm` places safe `Keep` and red `Cancel request` side-by-side logically.
- **Cairo type & numerals:** Arabic copy in Cairo at V2 sizes (`26sp` balance tiles, `16sp` leave type/employee name, `14sp` date range). Day counts and date ranges (`17 أكتوبر - 19 أكتوبر، 3 أيام`) keep Latin digits `0-9` (`tnum, lnum`).
- **TalkBack & semantics:** Request rows announce requester, leave type, date range, day count, and status word together. Opening `FiveHrInlineConfirm` moves accessibility focus to the safe `Keep` button first. Approve/Decline buttons carry full context (`Approve leave for Sara Ahmed` / `الموافقة على إجازة سارة أحمد`).
- **Touch targets & contrast:** `Request leave` CTA, segmented pills, filter chips, calendar day cells, and Approve/Decline buttons all enforce `>= 48.dp`. Attention (`#8A5A00` on `#FFF4E0` = 5.6:1), Done (`#205A2B` on `#E7F6EE` = 7.4:1), and Failed (`#86281E` on `#FDECEC` = 7.5:1) exceed AA.
