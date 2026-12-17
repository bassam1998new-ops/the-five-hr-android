# Screen 02 - Home (Role-Aware Landing)

**Web source:** `app/(app)/home/page.tsx`, `components/home/home-frozen.css`, `DESIGN.md`.
**Page shape:** Work page inside `FiveHrScreenScaffold` with `FiveHrTopBar` and role-aware `FiveHrBottomBar`.

## Layout & Structure
Card order strictly follows `DESIGN.md`: **what this is -> numbers -> what needs attention -> what is happening -> buttons -> tip**.
1. **TopBar:** Company name + wordmark (start); Search (`FiveHrCommandSearch`) + Notifications bell with badge + Dina portrait (`30.dp` in `48.dp` target) at end.
2. **Greeting & Date:** `32sp` bold greeting + today date (`17 Oct 2026` / `17 أكتوبر 2026`, Latin digits `0-9`).
3. **KPI Strip (`FiveHrNumberTiles`, 2 to 4 tiles):**
   - HR/Owner: Checked in today, Pending leave requests, Days to payday, Active employees.
   - Employee: Today check-in status, Remaining leave days, Latest net payslip.
4. **Needs Attention (`FiveHrGroupedList`):** Rows with amber `Attention` icon tile (pending leave approvals, missing evidence, pending access requests). Tapping opens destination or `FiveHrBottomSheet`.
5. **Quick Actions (`FiveHrCard`):** Employee: `Check in` primary `52.dp` button + `Request leave` secondary. HR/Owner: `Add employee`, `Review payroll`, `Ask Dina`.
6. **What is happening (`FiveHrGroupedList`):** Recent team updates/check-ins with `FiveHrAvatar` and `FiveHrStatusDot`.

## Components Used
`FiveHrScreenScaffold`, `FiveHrTopBar`, `FiveHrBottomBar`, `FiveHrNumberTiles`, `FiveHrGroupedList`, `FiveHrGroupRow`, `FiveHrCard`, `FiveHrButton`, `FiveHrAvatar`, `FiveHrStatusDot`, `FiveHrDinaPortrait`, `FiveHrCommandSearch`.

## States
- **Loading:** Layout-matched `FiveHrSkeleton` (`#EEF0FC` 2s pulse) for KPI card + 3 grouped rows.
- **Empty:** `FiveHrStatePanel(Empty)` with optional single Dina welcome pose (`84.dp`) on soft lavender panel + one primary CTA.
- **Partial:** `FiveHrStatePanel(Partial)` amber banner above loaded cards + `Try again`.
- **Error:** `FiveHrStatePanel(Failed)` with calm words + `Try again`.
- **Denied:** Restricted sections omitted or replaced by `FiveHrRequestAccess`.

## Copy (EN / AR)
| Key | English (LTR) | Arabic (RTL) |
|---|---|---|
| Tab label | Home | الرئيسية |
| Attention group | Needs attention | يحتاج إلى مراجعة |
| Activity group | Today in your company | اليوم في شركتك |
| Employee CTA | Check in | تسجيل الحضور |
| Empty CTA | Add employee | إضافة موظف |

## Arabic / RTL & Accessibility
- **RTL mirroring:** TopBar mirrors (company name at start; Search, Notifications, Dina at end). `FiveHrNumberTiles` flow start-to-end; `FiveHrGroupRow` icon tiles sit at start and trailing chevrons (`chevRight`) mirror. Wordmark, avatars, Dina portrait, and checkmarks never mirror.
- **Cairo type & numerals:** Greeting (`32sp`), section titles (`22sp`), KPI figures (`26sp` bold), and row titles (`16sp`) switch to Cairo in Arabic (`0em` tracking). Dates (`17 أكتوبر 2026`), counts, and money (`18,450 ج.م`) always render Latin digits `0-9` with `tnum, lnum`.
- **TalkBack & semantics:** Each KPI tile merges label + value into one node (`Checked in today: 18`). Bell icon announces unread count (`Notifications, 3 unread` / `الإشعارات، 3 غير مقروءة`). Dina button announces `Ask Dina` / `اسأل دينا`. Status dots merge with their word (`Present`) so colour is never sole signal.
- **Touch targets & contrast:** Every TopBar icon, bottom tab, quick-action button, and grouped row is `>= 48.dp` (rows `>= 56.dp`). High contrast maintained on `#F3F6FC` canvas, `#FFFFFF` cards, and `#FFF4E0` / `#8A5A00` attention badges (5.6:1).
