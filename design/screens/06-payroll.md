# Screen 06 - Payroll View & Payslips

**Web source:** `app/(app)/payroll/page.tsx`, `app/(app)/payslips-mine/page.tsx`, `app/(app)/payslips-mine/[period]/page.tsx`, `docs/design/drops/payroll-hr-2026-10-29/OWNER-DECISIONS.md`.
**Hard rules:** Tabular Latin digits (`0-9`) everywhere; money formatted `EGP 18,450` / `18,450 ج.م` (deductions `- EGP 900`). Approving/paying payroll or sending payslips to everyone is **irreversible**: always uses `FiveHrCriticalConfirm` / `FiveHrAlertDialog` (confirm before, no Undo after). Never place Dina half-body artwork on payroll errors or money confirmations.

## Part A - HR / Finance Payroll Home (`/payroll`)
1. **TopBar:** `Payroll` / `الرواتب` + period selector pill (`Oct 2026` -> `FiveHrBottomSheet`) + overflow menu (`Payroll settings`, `History`).
2. **Period Totals (`FiveHrNumberTiles`, 2-4 tiles):** Total net pay, Employees in run, Adjustments, Payday.
3. **Readiness & Needs Attention (`FiveHrGroupedList`):** Missing pay profiles, unresolved attendance hours, approval checklist with `FiveHrStatusMark` (Done/Attention/Working).
4. **Employees in Run (`FiveHrGroupedList` on phone):**
   - Each row: `FiveHrAvatar`, name + role, end-aligned net pay in tabular bold + status dot. Tapping opens employee breakdown `FiveHrBottomSheet` (base, bonuses, deductions, loans, net; add adjustment action; remove from run via `FiveHrInlineConfirm`).
   - Optional 2D worksheet comparison scrolls horizontally inside its own `FiveHrCard` only.
5. **Primary Run Action:** Single bottom/card primary `FiveHrButton` (`52.dp`): `Approve payroll` (opens `FiveHrCriticalConfirm` showing exact headcount and total net pay; disabled with reason line if blockers remain).

## Part B - Employee Payslips (`/payslips-mine`, `/payslips-mine/[period]`)
1. **TopBar:** `Payslips` / `كشوف المرتبات`.
2. **Latest Payslip Card (`FiveHrCard`):** Period, net pay (`26sp` `metricNumber`), payday, `View breakdown` + `Download PDF` (`48.dp`).
3. **Breakdown Screen:** Earnings (+), Deductions (-), Net total in clean key-value rows (start label, end tabular amount).
4. **Past Periods (`FiveHrGroupedList`):** Monthly rows with net amount and mirrored chevron.

## States
- **Loading:** `FiveHrSkeleton` for totals + 5 rows.
- **Empty:** `FiveHrStatePanel(Empty)` (e.g., no payslips issued yet; or setup payroll CTA for HR).
- **Partial:** `FiveHrStatePanel(Partial)` amber banner if evidence/hours sync is incomplete.
- **Error:** `FiveHrStatePanel(Failed)` + `Try again` (no Dina illustration, no error codes).
- **Denied:** `FiveHrStatePanel(Denied)` + `FiveHrRequestAccess(sectionKey = payroll:manage)`.

## Copy (EN / AR)
| Key | English (LTR) | Arabic (RTL) |
|---|---|---|
| Title (HR / Emp) | Payroll / Payslips | الرواتب / كشوف المرتبات |
| Approve CTA | Approve payroll | اعتماد الرواتب |
| Critical confirm | Approve and lock payroll for 24 employees (EGP 342,800)? This cannot be undone. | اعتماد وقفل الرواتب لـ 24 موظفاً (342,800 ج.م)؟ لا يمكن التراجع عن هذا الإجراء. |
