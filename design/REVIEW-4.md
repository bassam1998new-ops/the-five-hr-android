# Android UI Parity Review - Round 4: Documents, Payroll, Dina, Settings (REVIEW-4)

**Reviewed commit:** `origin/staging` (includes PRs `#2441` documents, `#2443` payroll, `#2444` Dina, `#2445` settings, `#2446` runtime QA; follows REVIEW-3 `#2449`).
**Scope:**
- `ui/documents/DocumentsPreview.kt` + `res/values[-ar]/documents.xml`
- `ui/payroll/PayrollPreview.kt` + `res/values[-ar]/payroll.xml`
- `ui/dina/DinaPreview.kt` + `res/values[-ar]/dina.xml`
- `ui/settings/SettingsPreview.kt` + `res/values[-ar]/settings.xml`

**Manifest / Gradle check:** `git diff 12ed1f0c701b..origin/staging -- android/app/src/main/AndroidManifest.xml android/app/build.gradle.kts` is empty, so PLAY-STORE.md section 4A needs no update. Re-check once the backend slice (`#2450`) adds networking.

---

## 1. Documents

| # | Screen / Section | File:Line | What Differs | Exact Fix |
|---|---|---|---|---|
| 1 | Upload CTA placement | `DocumentsPreview.kt:41` | `Upload document` (`FivePrimaryButton`) sits in the body above the panel instead of the `FiveHrTopBar` trailing action. | Move it to the TopBar trailing action (`>= 48.dp`) in HR mode so the body starts with the KPI tiles. |
| 2 | Wrong row glyph | `DocumentsPreview.kt:55` | Document rows use `FiveGlyph("payroll")`. | Use a document/file glyph. |
| 3 | Raw date input | `DocumentsPreview.kt:65` | Expiry date is a free-text `FiveField` with hint `YYYY-MM-DD`. | Use a field-style trigger that opens `DatePickerDialog` and shows localized short dates (Latin digits `0-9`). |
| 4 | Delete confirmation | `DocumentsPreview.kt:81-86` | Destructive `Delete document` is confirmed inline with a brand-blue `FivePrimaryButton`. | Use `FiveHrInlineConfirm` or `FiveHrAlertDialog`, danger styling, initial focus on `Keep`. |
| 5 | Empty state & retry | `DocumentsPreview.kt:42,49-51` | `PreviewPanel` retry is a no-op; the filtered empty card offers `Clear filters` only to HR and no `FiveHrStatePanel(Empty)`. | Render `FiveHrStatePanel(Empty)` with contextual copy; keep `Clear filters` when search/filter yields zero rows. |
| 6 | Detail status & uploaded date | `DocumentsPreview.kt:74-75` | Uploaded date shows `review_not_set`; the Status row has no coloured `FiveHrStatusDot`. | Add `FiveHrStatusDot` with the same status colour mapping as lines 56-57. |
| 7 | Dirty-form guard | `DocumentsPreview.kt:62` | Closing the upload sheet discards type, owner and expiry without asking. | Check dirty state and open `FiveHrAlertDialog` (`Keep editing` / `Discard`). |

### What Already Matches Well
- `DocumentsPreview.kt:34`: role filter, employees see only their own records.
- `DocumentsPreview.kt:56-57`: status dots use the semantic colours (done, attention, failed).
- `DocumentsPreview.kt:66-67,77-79,85`: offline write/file actions stay disabled with `review_not_connected`.
- `values-ar/documents.xml`: clean Modern Standard Arabic, Latin digits, no exclamation marks.

---

## 2. Payroll & Payslip Detail

| # | Screen / Section | File:Line | What Differs | Exact Fix |
|---|---|---|---|---|
| 1 | Dead helper | `PayrollPreview.kt:33` | `fun amount(value:String)=value` is never called. | Remove it, or replace with a locale-safe currency formatter (`DecimalStyle.STANDARD`). |
| 2 | Payday raw number | `PayrollPreview.kt:55,81` | Shows a bare `28` and `pay_payday + ": 28"` without month context. | Use a localized string resource with month context (e.g. `28 Oct`). |
| 3 | Duplicate Deductions label | `PayrollPreview.kt:92-93` | Both the group header and its first row use `R.string.pay_deductions`. | Give the row its own label (e.g. absence / tax deductions) once line items are connected. |
| 4 | Hardcoded gross | `PayrollPreview.kt:84-85` | Gross pay comes from a hardcoded `when(selected.id)` map. | Derive gross from numeric base + bonus in `DemoPay`. |
| 5 | Destructive remove tone | `PayrollPreview.kt:113-117` | `Remove from run` uses a brand-blue `FivePrimaryButton` inside a sheet. | Use `FiveHrAlertDialog` / `FiveHrInlineConfirm` with danger styling and focus on `Keep`. |
| 6 | Help question input | `PayrollPreview.kt:119` | `Your question` is a single-line `FiveField`. | Use `FiveHrTextareaField`. |
| 7 | Back with sheet open | `PayrollPreview.kt:34` | `BackHandler(selected!=null)` clears detail and sheet together, so Back with a sheet open exits the payslip. | Use `BackHandler(selected!=null && sheet.isBlank())` so Back closes the sheet first. |

### What Already Matches Well
- `PayrollPreview.kt:56-59`: pre-approval checklist blocks approval with `pay_approval_blocked`.
- `PayrollPreview.kt:64,89-90,93-94`: money uses `monoData` for tabular alignment.
- `PayrollPreview.kt:67-68,97,100,110,116,120`: write/PDF actions disabled with explicit reasons.
- `values-ar/payroll.xml`: Arabic currency format with Latin digits.

---

## 3. Dina Chat & Dina Settings

| # | Screen / Section | File:Line | What Differs | Exact Fix |
|---|---|---|---|---|
| 1 | Chat header actions | `DinaPreview.kt:29-34` | Avatar, title, History and Settings are a custom body `Row`, not `FiveHrTopBar`. | Move History and Settings icon buttons into `FiveHrTopBar`. |
| 2 | Short bubble width | `DinaPreview.kt:50` | User bubbles use `fillMaxWidth(0.75f)`, so short messages stretch. | Use `widthIn(max = 280.dp)` so bubbles hug their text. |
| 3 | Raw composer | `DinaPreview.kt:62-67` | Raw Material `OutlinedTextField` with inline colour overrides. | Extract a shared `FiveHrChatComposer` (or use `FiveHrTextareaField`) in `FiveControls.kt`; keep Send as an icon with `contentDescription`. |
| 4 | Language row value | `DinaPreview.kt:88` | The Language row has no subtitle for the current choice. | Pass the selected language (Auto / English / Arabic) as the subtitle. |
| 5 | Reset dialog tone | `DinaPreview.kt:120` | `Reset` uses the brand colour. | Use `FiveHrTheme.colors.failed` and initial focus on `Cancel`. |
| 6 | Usage indicator a11y | `DinaPreview.kt:104` | `LinearProgressIndicator` has no description of usage (120 / 500). | Add semantics with the localized count and limit. |

### What Already Matches Well
- `DinaPreview.kt:30,42,55`: real `dina_guide` image, circular, localized description.
- `DinaPreview.kt:46-48`: suggestion chips adapt by role.
- `DinaPreview.kt:95`: states the human-in-the-loop rule for HR and payroll changes.
- `values-ar/dina.xml`: clean Arabic with Latin digits.

---

## 4. Settings

| # | Screen / Section | File:Line | What Differs | Exact Fix |
|---|---|---|---|---|
| 1 | Empty search results | `SettingsPreview.kt:29-59` | With no matches, section headers still render as empty cards; Sample role and Sign out never filter. | Hide empty groups and show a `No settings match` card with `Clear search`. |
| 2 | Missing row glyphs | `SettingsPreview.kt:36-37,46` | Dina settings, Documents and Access requests have no start glyph while sibling rows do. | Add matching `FiveGlyph` icons. |
| 3 | Sign-out dialog focus | `SettingsPreview.kt:87-90` | Red `Sign out` is right, but there is no initial focus on safe `Cancel`. | Request initial focus on `Cancel` with a `FocusRequester`. |
| 4 | Switch rows a11y | `SettingsPreview.kt:72-75` | Only the switch thumb toggles; tapping the row text does nothing. | Make the whole row `toggleable` with `Role.Switch`. |

### What Already Matches Well
- `SettingsPreview.kt:31-58`: clear grouping (Preferences, Company, Team and access, Sample role, Sign out).
- `SettingsPreview.kt:61-64`: language switcher marks the active language.
- `SettingsPreview.kt:85`: biometric notice says biometrics only unlock an existing verified session.
- `values-ar/settings.xml`: clean Arabic, no exclamation marks.
