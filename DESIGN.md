# Web Mobile UI Parity Guide

The Android app uses the **exact existing web mobile UI** — never invent a new visual design.

## Visual Authority
- **Android Product Shell & Visual System (Prototype v13 Wave 0):** Light-only palette (`#F9F9F9`/`#F3F6FC` canvas, white cards, `#0011A8` primary blue, `#0D0D0D` primary pills, `#F47B20` orange strictly for late or action-needed items) with light system bars (`Theme.TheFiveHR`: `windowLightStatusBar = true`, `windowLightNavigationBar = true`).
- **Role-Adaptive Navigation & App Switcher:**
  - **Icons-only 5-tab bottom bar** (zero text labels under icons; TalkBack content descriptions localized EN/AR; numeric badges appear only on inactive tabs).
  - Role tabs: Owner/HR (`Home · People · Hiring · Payroll · More`), Manager (`Home · Team · Leave · Pay · Me`), Recruiter (`Home · Hiring · Candidates · Interviews · More`), Finance (`Home · Payroll · People · Reports · More`), Employee (`Home · Attendance · Leave · Pay · Me`).
  - Top bar: blue `HR` (or warm cream `My space`) App Switcher pill for multi-space roles (`HR`, `My space`, `Workplace`, `Finance`, `Sales`; `My space` switches role context to employee tabs while preserving identity; hidden for Manager/Employee or when Workplace is enabled), **blue Dina star mark (never a Dina portrait photo)**, Alerts bell with compact numeric badge, and user avatar.
  - **No search in top bars:** global search lives at the bottom of `More`/`Me` and on **long-press of the `More`/`Me` bottom tab**.
- **Row Text & Date Rules (`TEXTS.md` / `FiveTextRules`):** 4 short time forms (`10:10`, `Yesterday`, `Thu`, `20 Dec`), non-repeating job/team subtitles, standardized RTL-mirrored icon back arrows, and concentric blue-ring medallions for empty/offline/failed/no-access panels.
- **Auth Entry Screens (Sign-in & Sign-up):** Keep the frozen entry board visual design and fonts (**GS**, **Inter**, and **Cairo** for Arabic).
- **Product Fonts:** Cairo (Arabic), Poppins, Mulish, Spline Sans Mono.
- **Target Phone Widths:** `360dp–412dp` with zero clipping, horizontal overflow, or overlapping bottom navigation.

## Language & RTL Rules
- Every screen must work in **English (LTR)** and **Arabic (RTL)**.
- Mirror directional icons, paddings, sheets, and navigation transitions cleanly via `LocalLayoutDirection` / `start`/`end` modifiers.
- Use short Arabic labels in the bottom navigation bar so nothing truncates at larger system font sizes.
- Switching language updates layout direction immediately without losing navigation state.

## Undo-First Feedback Contract
Every meaningful write confirms itself with a persistent toast/snackbar and classifies Undo honestly:

| Class | Meaning | Required UX |
| --- | --- | --- |
| `client-reversible` | Nothing left the phone yet | Instant Undo restores local state |
| `server-compensating` | Audited reverse API action exists | Undo calls reverse endpoint and reports outcome |
| `delayed-commit` | Write is queued briefly | Undo cancels the queued write |
| `irreversible` | Sends, payroll approve/pay, deletions, external calls | **Confirm dialog before; no Undo after** (toast says so) |

> **Scope note:** Teams Chat and old Workplace are moved/cut from the Android rebuild; Notifications/Push and Hiring stay. Company switcher is deferred (profiles hold one company today).

## Shared Denied / Request Access Pattern
When a user lacks permission for a screen or action:
- Never show a dead-end error or ad-hoc button.
- Render the single shared **`RequestAccessDialog`**, naming only the real grantors returned by the API (for an HR member, the Owner), showing pending status once submitted, and hiding itself when nobody can grant access.

## Runtime Permissions & Biometrics
- Show a clear localized (EN/AR) rationale dialog before requesting **Camera**, **Location**, or **Notifications**.
- Location is requested only during active check-in flows — never background tracking.
- Denied permissions lead to calm recovery steps, never crashes.

## Play-Safe Billing UX
- Show a polished, **view-only** **Plan, Usage & Invoices** screen (current plan, active seats, Dina usage, renewal date, invoice history).
- Display a calm plain-text note: *"Workspace owners manage plan changes and payments on the web."*
- **Do not** add external payment checkout buttons or direct links to any payment page inside the app, and remove any pay link inside invoice PDFs.

## Shared Prototype UI Kit Mapping (`FiveProtoKit`)

To keep every Android screen visually identical to the approved Android Prototype v13 (instead of drifting into generic Material 3), assemble new and refactored screens from these shared primitives in `ui/components/`:

| Prototype Part | Compose Component | Rule |
| --- | --- | --- |
| Grouped list & rows (`g` / `li`) | `FiveProtoGroupedCard` + `FiveProtoListRow` | Borderless `18.dp` white card, hairline `LineRow` dividers, `>= 56.dp` row height, `fivePressScale`. |
| Form field (`.fld` / `.bx`) | `FiveProtoField` | Soft muted rounded fill (`14.dp`), clear inline error, forced `TextDirection.Ltr` on phone/email/numeric inputs in Arabic RTL. Do not add raw `OutlinedTextField` in new UI. |
| Search bar (`psr` / `.srch`) | `FiveProtoSearchBar` | Soft pill search bar with leading `"search"` glyph and inline `"close"` clear action. |
| Bottom sheet (`sheet`) | `FiveHrBottomSheet` | Use for all forms, details, filters, and pickers. Reserve `AlertDialog` strictly for irreversible destructive confirms. |
| Sliding segmented pill (`pseg`) | `FiveHrSegmentedControl` | Spring-animated sliding pill control with `>= 48.dp` tab targets. |
| Blue hero card (`heroB` / `pyh`) | `FiveProtoHeroCard` | `#0011A8` `24.dp` hero card with white/translucent hierarchy and tabular Latin digits. |
| Pill buttons (`.btn k / b / gy / dg`) | `FiveProtoPillButton` | Full `24.dp` pill buttons (`PrimaryBlack`, `BrandBlue`, `MutedGrey`, `Danger`) with `>= 48.dp` height and tactile press scale. |
| Empty / Error / Denied (`pemp`) | `FiveHrBlueRingEmptyState` + `FiveHrBlueRingMedallion` | Concentric blue-ring (or red-ring error) medallion, centered title/subtitle, single clear action. |
| Dina mark (`dn()`) | `FiveHrDinaMark` | Blue four-point star only; **never** render a woman portrait (`dina_guide`). |
| Rings & avatars (`ringn`, `pring`) | `FiveHrProgressRing`, `FiveHrStatusRingAvatar` | Solid blue (in), solid orange (late), dashed muted (not in — no "Not in" text under avatar). |

## 6-Point Side-by-Side Visual Gate (Required per Screen PR)

Compare the **Prototype reference**, **Android EN (LTR)**, and **Android AR (RTL)** screenshots at `360–412dp`:
1. Light status/navigation bar contrast + exact top-bar chrome (no search bar in top bars).
2. Exact card hierarchy, spacing, and tabular Latin digits (`0–9`, LTR on phone/currency/codes in AR).
3. Zero clipped badges, zero unexpected ellipsis on primary labels, `>= 48.dp` touch targets.
4. No generic Material 3 leftovers (heavy outline boxes, boxy dialogs for sheets/forms).
5. Every icon resolves to a verified `FiveGlyph` (zero unintended `"!"` fallbacks; zero `dina_guide`; zero Hiring `% match` score).
6. Honest loading, empty, error, denied (`RequestAccessDialog`), and held-backend states (zero fabricated readiness/counts).

## Screen Visual Parity Tracker

Track which screens already use the full `FiveProtoKit` visual layout vs which still need a pure-Android visual polish pass (independent of held backend routes):

| Screen | Backend-Safe Flows | `FiveProtoKit` Visual Parity | Next Pure-Android Polish Focus |
| --- | --- | --- | --- |
| Shell, Bottom Bar & Switcher | Done | Full `FiveProtoKit` | Done (5-tab icons-only bar, top chrome, App Switcher, spring transitions) |
| Home (6 Roles) | Done | Full `FiveProtoKit` | Done (6-role landing, zero legacy dialogs/inputs) |
| Profile & App Lock | Done (strict `PATCH /v1/profile` + `GET /v1/profile/checkin-record`) | Full `FiveProtoKit` | Done (zero `OutlinedTextField`, zero fake Change Photo) |
| People (5 Doors) | Canonical directory count; Add from options; record edit from detail authority and strict receipt + GET; held doors stay honest | Full `FiveProtoKit` | Recheck People edit and Add in EN/AR on real staging APK before declaring functional parity |
| Attendance (4 Modes) | Done | Full `FiveProtoKit` | Done (`FiveProtoSearchBar`, `FiveHrBottomSheet`, `FiveProtoField`, `FiveProtoPillButton`) |
| Leave | Done | Full `FiveProtoKit` | Done (`FiveHrBottomSheet` with pinned footers, `FiveProtoField`, `FiveProtoPillButton`) |
| Payslips & Payroll Hub | Done | Full `FiveProtoKit` | Done (`FiveHrBottomSheet` with pinned footers, `FiveProtoField`, `FiveProtoPillButton`; irreversible Approve/Mark Paid `AlertDialog` preserved) |
| Hiring & Share CV | Done (no AI score; fail-closed CV attach) | Full `FiveProtoKit` | Done (`FiveProtoSearchBar`, `FiveHrBottomSheet`, `FiveProtoField`, `FiveProtoPillButton`) |
| Dina AI | Done | Full `FiveProtoKit` | Done (`FiveHrBottomSheet` with pinned footers for history, settings, automations & artifacts; destructive reset confirm preserved) |
| Approvals Inbox | Done | Full `FiveProtoKit` | Done (`FiveHrBottomSheet` with pinned footers, `FiveProtoField`, `FiveProtoPillButton`) |
| Company, Reports & Billing | Done (Play-safe view-only) | Full `FiveProtoKit` | Done (`FiveProtoSearchBar`, `FiveProtoField`, `FiveProtoPillButton`) |
| Alerts / Notifications | Done (`3 + N more` grouping) | Full `FiveProtoKit` | Done (zero legacy dialogs/inputs, grouped notifications) |

## What Every UI PR Must Include
- Spec-Before-Code mapping (Prototype block → exact deployed `/v1` contract → Build or Held).
- Side-by-side EN (LTR) and AR (RTL) screenshots at `360–412dp` inspected for non-blank, unclipped rendering.
- Proof of loading, empty, error, and denied states.
- Confirmation that rotating the phone preserves screen state.
- Passing `python3 scripts/check-architecture.py` and focused contract + UI tests.
