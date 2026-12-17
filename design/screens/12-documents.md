# Screen 12 - Documents Register & My Documents

**Web source:** `app/(app)/documents/page.tsx`, `app/(app)/documents-mine/page.tsx`, `components/documents/documents-screen.tsx`, `components/employee/documents-screen.tsx`.
**Page shape:** Work page inside `FiveHrScreenScaffold` (HR/Owner company register + Employee read-only `/documents-mine` with renewal request).

## Layout & Structure
1. **TopBar:** `Documents` / `المستندات` (HR) or `My documents` / `مستنداتي` (Employee) + primary `Upload document` button when permitted.
2. **Summary Strip (`FiveHrNumberTiles`, 2-4 tiles, HR view):** Total documents, Expiring soon (`attentionInk`), Expired (`failedInk`), Pending renewal.
3. **Search & Filters (HR view):** `FiveHrSearchField` + horizontal `FiveHrFilterChip` row (`All`, `Expiring soon`, `Expired`, `Contracts`, `IDs`).
4. **Documents List (`FiveHrGroupedList` on phone — replaces desktop table):**
   - Each row (`>= 56.dp`): `30.dp` solid icon tile (`Brand` valid, `Attention` expiring soon, `Failed` expired), bold document title + quiet employee name & expiry date (`17 Oct 2026`, Latin digits `0-9`), trailing `FiveHrStatusDot` + mirrored chevron.
   - Tapping opens document detail `FiveHrBottomSheet`:
     - Metadata definition list (owner, category, uploaded date, expiry date, status).
     - Actions: `Open file` (opens via Android system viewer / PDF intent; real action, `48.dp`), `Download`, Employee `Request renewal` (when expiring/expired), or HR `Delete document` via `FiveHrInlineConfirm` (everyday item removal; red `Delete` + safe `Keep`).
5. **Upload Sheet (`FiveHrBottomSheet`):** Android system document picker (`ActivityResultContracts.OpenDocument`), document type `FiveHrSelectField`, employee picker (HR), optional expiry date, `Upload document` primary `52.dp` button.

## Components Used
`FiveHrScreenScaffold`, `FiveHrTopBar`, `FiveHrBottomBar`, `FiveHrNumberTiles`, `FiveHrSearchField`, `FiveHrFilterChip`, `FiveHrGroupedList`, `FiveHrGroupRow`, `FiveHrStatusDot`, `FiveHrBottomSheet`, `FiveHrInlineConfirm`, `FiveHrButton`, `FiveHrToastHost`.

## States
- **Loading:** `FiveHrSkeleton` for summary tiles + 5 document rows.
- **Empty:** `FiveHrStatePanel(Empty)` (`No documents yet` + `Upload document` primary CTA when permitted; read-only calm copy for employees).
- **Filtered Empty:** `FiveHrStatePanel(Empty)` + `Clear filters` button.
- **Error:** `FiveHrStatePanel(Failed)` + `Try again`; upload or file-open failures show `FiveHrMessage(Failed)` inline.
- **Denied:** `FiveHrStatePanel(Denied)` + `FiveHrRequestAccess`.

## Copy (EN / AR)
| Key | English (LTR) | Arabic (RTL) |
|---|---|---|
| Title (HR / Emp) | Documents / My documents | المستندات / مستنداتي |
| Upload CTA | Upload document | رفع مستند |
| Statuses | Valid / Expiring soon / Expired | ساري / ينتهي قريباً / منتهي الصلاحية |
| Open / Renewal | Open file / Request renewal | فتح الملف / طلب تجديد |

## Arabic / RTL & Accessibility
- **RTL mirroring:** Search field, filter chips, document rows, and detail metadata rows mirror cleanly. Icon tile sits at start; status dot + mirrored `chevRight` sit at end. `FiveHrInlineConfirm` for delete mirrors button order logically.
- **Cairo type & numerals:** Arabic document names, categories, and status labels use Cairo (`16sp` title, `14sp` metadata). Expiry dates (`17 أكتوبر 2026`), file sizes (`1.4 MB`), and summary tile counts stay Latin digits `0-9` (`tnum, lnum`).
- **TalkBack & semantics:** Each row merges document title, owner, expiry date, and status (`Expiring soon` / `ينتهي قريباً`). `Open file` announces file type (`Open PDF file` / `فتح ملف PDF`). `FiveHrInlineConfirm` moves focus to safe `Keep` button on open.
- **Touch targets & contrast:** Upload CTA, search field, filter chips, document rows (`>= 56.dp`), and detail sheet actions (`Open file`, `Download`, `Request renewal`) all clear `>= 48.dp`. Status tones (`attentionInk` 5.6:1, `failedInk` 7.5:1) exceed AA.
