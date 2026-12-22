# Web Mobile UI Parity Guide

The Android app uses the **exact existing web mobile UI** — never invent a new visual design.

## Visual Authority
- **HR Product Screens:** **Settings V85** design language (matching the web app's mobile viewport tokens, spacing, typography, hierarchy, colors, empty/loading/error/denied states).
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

## What Every UI PR Must Include
- Side-by-side EN (LTR) and AR (RTL) screenshots at `360–412dp`.
- Proof of loading, empty, error, and denied states.
- Confirmation that rotating the phone preserves screen state.
