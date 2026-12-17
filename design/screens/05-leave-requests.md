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
