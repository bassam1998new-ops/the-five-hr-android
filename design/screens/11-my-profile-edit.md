# Screen 11 - My Profile & Edit

**Web source:** `app/(app)/me/page.tsx`, `app/(app)/me/employee/page.tsx`, `components/employee/me-screen.tsx`.
**Page shape:** Work page (Employee shell **Me** tab, or pushed from Settings) + single-column edit form (`max 560.dp`).

## Layout & Structure
1. **TopBar:** `My profile` / `ملفي الشخصي` + trailing `Edit` action (`48.dp` target) when editable fields exist.
2. **Identity Card (`FiveHrCard`):** `FiveHrAvatar` (`64.dp`, tap photo badge to pick/crop avatar via Android Photo Picker), full name (`22sp` bold), job title & department (`14sp` `textQuiet`), employee code (`monoData`), `FiveHrStatusDot` (`Active`).
3. **Editable Personal Details (`FiveHrCard` in Edit mode, single column):**
   - Display / preferred name (`FiveHrTextField`, label above, `48.dp`).
   - Phone number (`FiveHrTextField`, `KeyboardType.Phone`, formatted `+20 10 1234 5678`, Latin digits `0-9`).
   - Emergency contact name & phone (`FiveHrTextField`).
   - Address (`FiveHrTextareaField`).
   - **Company-managed fields** (work email, role, department, manager, hire date, salary): displayed as read-only `FiveHrGroupedList` rows with `unavailableReason` (`Managed by HR`) or `Request a change` button that submits an HR request instead of direct overwrite.
4. **Sticky Bottom Bar (Edit mode only, above `imePadding()`):** Primary `Save changes` (`52.dp` `FiveHrButton` with `Busy`/`Done`/`Failed` states) + secondary `Cancel`. Predictive back / Cancel with unsaved edits opens `FiveHrAlertDialog` (`Discard unsaved changes?`).

## Components Used
`FiveHrScreenScaffold`, `FiveHrTopBar`, `FiveHrCard`, `FiveHrAvatar`, `FiveHrTextField`, `FiveHrTextareaField`, `FiveHrGroupedList`, `FiveHrGroupRow`, `FiveHrButton`, `FiveHrButtonRow`, `FiveHrAlertDialog`, `FiveHrToastHost`.

## States
- **Loading:** `FiveHrSkeleton` for identity header card + 4 form fields.
- **Empty (unlinked employee record):** `FiveHrStatePanel(Empty)` explaining the account is not linked to an employee profile yet + `Contact HR` / `FiveHrRequestAccess`.
- **Validation / Save Error:** Inline red error with `16.dp` alert icon under invalid field; server save failure shows `FiveHrMessage(Failed)` above form without clearing typed edits.
- **Denied:** `FiveHrStatePanel(Denied)` + `FiveHrRequestAccess`.

## Copy (EN / AR)
| Key | English (LTR) | Arabic (RTL) |
|---|---|---|
| Title | My profile | ملفي الشخصي |
| Save CTA | Save changes | حفظ التغييرات |
| Read-only hint | Managed by HR | يُدار من قِبل الموارد البشرية |
| Discard title | Discard unsaved changes? | هل تريد تجاهل التغييرات غير المحفوظة؟ |
