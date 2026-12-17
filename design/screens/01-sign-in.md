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
