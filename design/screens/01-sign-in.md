# Screen 01 - Sign In

**Web source:** `app/(auth)/login/page.tsx`, `docs/design/customer-journey-2026-11-09/README.md` (frozen entry visual rules).
**Page shape:** Focused single-column form (max `560.dp` centred on tablet, `16.dp` side padding on phone). No bottom bar.

## Layout & Structure
1. **Top utility row:** Wordmark (start, never mirrored) + EN / العربية language toggle (`48.dp` tap target, end).
2. **Header:** Screen title (`32sp` bold) + optional invite or screen-lock notice (`FiveHrMessage` info tone).
3. **Form card (`FiveHrCard`, `20.dp` radius, `20.dp` padding):**
   - Email `FiveHrTextField` (`48.dp`, `KeyboardType.Email`, `ImeAction.Next`).
   - Password `FiveHrTextField` (`48.dp`, visibility toggle `48.dp` icon button, `ImeAction.Done`).
   - Keep me signed in toggle/checkbox (`48.dp` row) + trailing `Forgot password?` link (`brand`).
   - Primary `FiveHrButton` (`52.dp` Phone height, full width): `Sign in`.
   - Secondary `FiveHrButton` (white + `1.dp` `lineStrong`): `Continue with Google` (when OAuth enabled).
4. **Footer:** `Create a company account` link (`brand`).
5. **Password recovery:** Opens `FiveHrBottomSheet` with email field, human check if needed, and `Send reset link` CTA.

## Components Used
`FiveHrScreenScaffold`, `FiveHrCard`, `FiveHrTextField`, `FiveHrButton`, `FiveHrMessage`, `FiveHrBottomSheet`, `FiveHrToastHost`.

## States
- **Loading:** Primary button enters `Busy` state (label alpha 0, centred `18.dp` spinner, inputs disabled).
- **Empty / Validation:** Inline red error under missing/invalid field after blur or submit (`failed` text + `16.dp` alert icon).
- **Error:** `FiveHrMessage(tone = Failed)` above form with calm words + `Resend confirmation email` if unconfirmed. No raw error codes.
- **Denied / Account disabled:** `FiveHrMessage(tone = Attention)` advising to contact company HR/Owner.
- **Android IME & RTL:** `Modifier.imePadding()` on scrollable column; no forced blur; start/end mirror automatically.

## Copy (EN / AR)
| Key | English (LTR) | Arabic (RTL) |
|---|---|---|
| Title | Sign in | تسجيل الدخول |
| Email | Work email | البريد الإلكتروني للعمل |
| Password | Password | كلمة المرور |
| Forgot | Forgot password? | نسيت كلمة المرور؟ |
| Primary CTA | Sign in | تسجيل الدخول |
| Google CTA | Continue with Google | المتابعة باستخدام Google |
| Error | Email or password did not match. Check both and try again. | البريد الإلكتروني أو كلمة المرور غير صحيحة. تأكد منهما وحاول مرة أخرى. |

## Arabic / RTL & Accessibility
- **RTL mirroring:** Top row mirrors (wordmark stays on start edge and never flips; EN/العربية toggle sits at end). All field labels, placeholders, error messages, and links align to start. Recovery sheet slides vertically (direction-neutral).
- **Cairo type & numerals:** Arabic uses Cairo at exact V2 sizes (`32sp` title, `16sp` body/inputs, `14sp` hints/errors, `0em` tracking). Email and password inputs stay LTR text-aligned when typing Latin characters; digits in OTP/recovery codes stay Latin `0-9` (`tnum, lnum`).
- **TalkBack & semantics:** Password visibility icon announces `Show password` / `Hide password` (`إظهار كلمة المرور` / `إخفاء كلمة المرور`). Inline errors set `error(msg)` semantics and `LiveRegionMode.Assertive` on submit failure. Disabled Sign in button announces its `disabledReason`.
- **Touch targets & contrast:** Language toggle, visibility icon, checkbox row, `Forgot password?` link, and buttons all enforce `>= 48.dp`. Contrast >= 4.5:1: `ink` (#0F1733) on `surface` (#FFFFFF) = 17.5:1; `textQuiet` (#5B6480) on `#FFFFFF` = 5.9:1; `failed` (#D93A3A) on `#FFFFFF` = 4.9:1; white on `brand` (#0011A8) = 11.7:1.
