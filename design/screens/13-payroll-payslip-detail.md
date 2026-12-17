# Screen 13 - Payroll Payslip Detail

**Web source:** `app/(app)/payslips-mine/[period]/page.tsx`, `components/employee/payslips-screen.tsx`, `DESIGN.md` (§Words and formats).
**Page shape:** Pushed detail screen with `FiveHrTopBar` (mirrored back arrow), no bottom bar.
**Hard rules:** Paid payslips only; scoped strictly to the signed-in employee (or permitted HR viewer). All figures use tabular Latin digits (`0-9`), `EGP 18,450` / `18,450 ج.م`, deductions prefixed with minus (`- EGP 900`). Never place Dina half-body artwork on payslip errors or financial figures.

## Layout & Structure
1. **TopBar:** Mirrored back arrow + period title (`October 2026` / `أكتوبر 2026`) + trailing `Download PDF` / `Share` icon button (`48.dp` target, Android share sheet / Downloads).
2. **Net Pay Hero Card (`FiveHrCard`):**
   - Quiet label (`Net pay`), large tabular `metricNumber` (`26sp` bold `ink`), status dot (`Paid` green `#1F9D55`), payday (`28 Oct 2026`), payment method (e.g. Bank transfer).
3. **Summary Tiles (`FiveHrNumberTiles`, 3 tiles):** Gross earnings, Total deductions, Net pay.
4. **Earnings Breakdown (`FiveHrGroupedList`):** Start-aligned line item (Base salary, Allowances, Bonuses, Overtime) + end-aligned tabular amount (`+ EGP ...`).
5. **Deductions & Loans (`FiveHrGroupedList`):** Start-aligned item (Unpaid leave, Late penalties, Loan repayment, Tax/Social insurance) + end-aligned tabular amount (`- EGP ...` in `text` / `failedInk`).
6. **Footer Actions:** Primary `Download PDF` (`52.dp`) + secondary `Ask about this payslip` (opens `FiveHrBottomSheet` to submit a payslip help question to HR/Payroll).

## Components Used
`FiveHrScreenScaffold`, `FiveHrTopBar`, `FiveHrCard`, `FiveHrNumberTiles`, `FiveHrGroupedList`, `FiveHrGroupRow`, `FiveHrStatusDot`, `FiveHrButton`, `FiveHrBottomSheet`, `FiveHrToastHost`.

## States
- **Loading:** `FiveHrSkeleton` for hero card + 3 summary tiles + 6 breakdown rows.
- **Empty / Not available (unpaid or unknown period):** `FiveHrStatePanel(Empty)` (`This payslip is not available yet` + `Back to payslips` button; never leaks other employees).
- **Error (load or PDF download failed):** `FiveHrStatePanel(Failed)` + `Try again` (PDF error shows inline `FiveHrMessage(Failed)` with retry).
- **Denied:** `FiveHrStatePanel(Denied)` + `FiveHrRequestAccess`.

## Copy (EN / AR)
| Key | English (LTR) | Arabic (RTL) |
|---|---|---|
| Net pay | Net pay | صافي الراتب |
| Sections | Earnings / Deductions | المستحقات / الاستقطاعات |
| Download CTA | Download PDF | تحميل PDF |
| Help CTA | Ask about this payslip | استفسار عن هذا الكشف |
| Unavailable | This payslip is not available. | كشف المرتب هذا غير متاح. |
