# Screen 07 - Dina Chat

**Web source:** `app/(app)/ai/page.tsx`, `components/ai/ai-screen.tsx`, `DESIGN.md` (§Dina, §Mobile typing).
**Page shape:** Viewport-bound chat screen inside `FiveHrScreenScaffold` (messages scroll; TopBar and composer stay pinned with `Modifier.imePadding()`).

## Layout & Structure
1. **TopBar:** `FiveHrDinaPortrait(size = 32.dp)` (white border, never a robot icon or letter) + title `Dina` / `دينا` + trailing utility icons: History (`FiveHrBottomSheet` of past threads), New chat, and Approvals badge when pending.
2. **Message Stream (`LazyColumn`, auto-follows new text ONLY when user is at bottom):**
   - **User message:** `brandTint` (`#EEF0FC`) bubble on trailing edge (`chatUserBubble` shape, mirrors in RTL), max `75%` width, `ink` text.
   - **Dina message:** **No bubble** (plain text on page canvas, max `640.dp` width on tablet). Starts with `32.dp` `FiveHrDinaPortrait` + calm text.
   - **Structured answer blocks:**
     - Steps: numbered list.
     - Numbers: one chart (`Chart1/2/3`) with the finding written above + `Show the exact data` toggle.
     - Proposed HR/payroll changes: **before -> after** summary card + `Confirm` (primary) and `Cancel` (secondary) buttons. Shows `Saved` tick ONLY after real server write (human-in-the-loop approval gate).
     - Max ONE primary (blue) + ONE secondary (tint) button per answer.
   - **Suggested replies:** Outline `FiveHrFilterChip` row shown on the **last answer only**.
3. **Pinned Composer (bottom, above `imePadding()` + `navigationBars`):**
   - Single grouped wrapper with **one focus outline** on the outer frame (never on inner editor).
   - Text input grows from 1 to 6 lines (`>= 16sp` text); optional attachment / voice dictation icons (`48.dp` targets).
   - Trailing `Send` button (`brand` circle, `48.dp`) turns into `Stop` while Dina is streaming.

## Components Used
`FiveHrScreenScaffold`, `FiveHrTopBar`, `FiveHrDinaPortrait`, `FiveHrCard`, `FiveHrButton`, `FiveHrFilterChip`, `FiveHrMessage`, `FiveHrBottomSheet`, `FiveHrRequestAccess`.

## States
- **Welcome / Empty thread:** Single Dina welcome portrait (`84.dp`) on soft lavender panel + 3-4 starter suggestion chips.
- **Thinking / Streaming:** Three subtle `Blue400` dots (`ai-thinking`) while waiting; streams tokens live with `Stop` button.
- **Quota / Offline / Error:** `FiveHrMessage(Attention)` for quota/offline; `FiveHrMessage(Failed)` inline beside the failed turn with `Try again`.
- **Denied (no access to requested HR/payroll action):** Dina explains calmly and renders `FiveHrRequestAccess` (waiting != approved).

## Copy (EN / AR)
| Key | English (LTR) | Arabic (RTL) |
|---|---|---|
| Title | Dina | دينا |
| Input hint | Ask Dina about people, attendance, leave, or payroll... | اسأل دينا عن الموظفين أو الحضور أو الإجازات أو الرواتب... |
| Confirm write | Confirm change | تأكيد التعديل |
| Saved | Saved | تم الحفظ |
| Stop | Stop | إيقاف |

## Arabic / RTL & Accessibility
- **RTL mirroring:** User bubble (`chatUserBubble`) aligns to trailing edge (left in AR) and its `4.dp` corner tail mirrors automatically via logical `RoundedCornerShape`. Dina portrait stays at start edge (right in AR) and never mirrors. Composer Send icon (`arrow`) mirrors in RTL; Stop square does not.
- **Cairo type & numerals:** Arabic messages and composer input use Cairo (`16sp` body, `14sp` chips, `>= 16sp` input). Embedded HR/payroll numbers, dates, and charts keep Latin digits `0-9` (`tnum, lnum`).
- **TalkBack & semantics:** Streaming replies announce politely on completion (never spam per-token). `Send` / `Stop` button updates `contentDescription` (`Send message` / `Stop response`, `إرسال الرسالة` / `إيقاف الرد`). Proposed change cards announce `Before` and `After` values clearly; `Saved` announces only after real server write.
- **Touch targets & contrast:** History, New chat, composer attachment/voice, Send/Stop (`48.dp`), suggestion chips (`48.dp` tap box), and Confirm/Cancel buttons all clear `48.dp`. `ink` (#0F1733) on `brandTint` (#EEF0FC) user bubble = 15.3:1 contrast.
