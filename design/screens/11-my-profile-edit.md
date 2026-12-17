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

## Arabic / RTL & Accessibility
- **RTL mirroring:** TopBar back arrow mirrors; `Edit` action sits at trailing edge. Form labels, hints, and errors align to start; read-only HR rows place label at start and `Managed by HR` subtitle aligned to start. Avatar photo picker badge sits at bottom-end.
- **Cairo type & numerals:** Arabic labels and editable text use Cairo (`16sp` inputs >= mobile typing floor, `14sp` labels/hints). Employee code stays in `Spline Sans Mono` (`monoData`); phone numbers (`+20 10 1234 5678`) use LTR bidi isolation with Latin digits `0-9`.
- **TalkBack & semantics:** Avatar edit button announces `Change profile photo` / `تغيير الصورة الشخصية`. Read-only company fields announce `Managed by HR, read only` / `يُدار من قِبل الموارد البشرية، للعرض فقط`. Discard dialog focuses safe `Keep editing` action first.
- **Touch targets & contrast:** Avatar camera button, Edit action, every input (`48.dp`), `Save changes` (`52.dp`), and `Request a change` all enforce `>= 48.dp`. Validation errors (`failed` #D93A3A on `#FFFFFF` = 4.9:1) pair text with `16.dp` alert icon.
