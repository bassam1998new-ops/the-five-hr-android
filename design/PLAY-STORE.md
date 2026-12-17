# The Five HR - Google Play Store Listing, Assets and Data Safety Spec

**Source of truth:** `DESIGN.md` (Settings V85, light-only), `PRODUCT.md`, `android/app/src/main/AndroidManifest.xml`, `android/app/build.gradle.kts`, and `lib/marketing/legal-pages.ts` (Privacy Policy updated 7 Dec 2026).
**Voice rules (`DESIGN.md`):** Calm, clear, practical, zero exclamation marks, no hype or vague AI claims. Sentence case. Modern Standard Arabic for Arabic copy; Latin digits (`0-9`) everywhere.

---

## 1. Store Listing Copy (EN + AR)

### 1.1 English (`en-US` / `en-GB`)
- **App name (max 30 chars):** `The Five HR` (11 chars)
- **Short description (max 80 chars):** `Bilingual HR, attendance, leave, and payroll for teams in Egypt.` (64 chars)
- **Category:** Business
- **Content rating target:** Everyone (business software; intended for users 18+)
- **Privacy Policy route:** `/privacy` on `thefive.space`
- **Support email:** `bassam@thefive.space` (Privacy: `privacy@thefive.space`)

**Full description (EN):**
The Five HR brings employee records, attendance check-in, leave requests, documents, and payroll into one bilingual workspace in English and Arabic.

For employees:
- Check in and check out using your company approved method (GPS, live office QR checkpoint, or consented face verification).
- View your attendance log, shift status, and leave balances.
- Request leave and track approval status in real time.
- Read and download your paid monthly payslips and company documents.
- Update your personal contact details or ask HR for changes.

For HR, managers, and business owners:
- Review what needs attention first from a calm, role-aware Home screen.
- Search the employee directory, check setup readiness, and open full employee profiles.
- Approve or decline leave requests, attendance corrections, and access requests.
- Review monthly payroll runs, adjustments, and net pay breakdowns before confirming.
- Work with Dina, the built-in HR assistant, to inspect records and prepare changes with explicit human confirmation before anything is saved.

Built for clarity and control:
- Full English (LTR) and Arabic (RTL) support with clear tabular numerals.
- Strict role-based permissions so each person sees only what they are allowed to access.
- Requires an active The Five HR company account.

### 1.2 Arabic (`ar`)
- **App name (max 30 chars):** `The Five HR` (11 chars - brand mark stays Latin per `DESIGN.md`)
- **Short description (max 80 chars):** `إدارة الموظفين والحضور والإجازات والرواتب بالعربية والإنجليزية.` (63 chars)
- **Privacy Policy route:** `/ar/privacy` on `thefive.space`

**Full description (AR):**
تجمع منصة The Five HR سجلات الموظفين، وتسجيل الحضور، وطلبات الإجازات، والمستندات، والرواتب في مساحة عمل واحدة باللغتين العربية والإنجليزية.

للموظفين:
- تسجيل الحضور والانصراف بالطريقة المعتمدة في شركتك (الموقع الجغرافي GPS، أو رمز QR المباشر في مقر العمل، أو التحقق بالوجه بعد الموافقة الصريحة).
- متابعة سجل الحضور وحالة الوردية ورصيد الإجازات.
- تقديم طلبات الإجازات ومتابعة حالة الموافقة لحظياً.
- الاطلاع على كشوف المرتبات المدفوعة وتحميلها بصيغة PDF ومراجعة مستنداتك.
- تحديث بيانات التواصل الشخصية أو إرسال طلب تعديل إلى الموارد البشرية.

لمسؤولي الموارد البشرية والمديرين وأصحاب الشركات:
- متابعة ما يحتاج إلى مراجعة أولاً من شاشة رئيسية واضحة ومخصصة حسب الصلاحيات.
- البحث في دليل الموظفين ومتابعة جاهزية الإعداد وفتح ملفات الموظفين الكاملة.
- الموافقة على طلبات الإجازات وتصحيحات الحضور وطلبات الصلاحيات أو رفضها.
- مراجعة دورات الرواتب الشهرية والتعديلات وصافي المستحقات قبل الاعتماد النهائي.
- الاستعانة بمساعدة دينا داخل التطبيق لمراجعة البيانات وتجهيز التعديلات مع تأكيد بشري صريح قبل حفظ أي تغيير.

وضوح وتحكم كامل:
- دعم كامل للغتين العربية (RTL) والإنجليزية (LTR) مع أرقام واضحة.
- صلاحيات دقيقة حسب الدور لضمان عرض البيانات المصرح بها فقط.
- يتطلب حساب شركة فعّال على The Five HR.

---

## 2. Store Screenshots (8 Phone Screenshots, EN + AR Sets)

**Specs:** `1080 × 1920` (9:16) or `1080 × 2400`, PNG or JPEG, `<= 8 MB` each. Light-only canvas (`#F3F6FC`), no device frames, no watermarks, no "Beta" badges, no exclamation marks, fictional data only (`DEMO-*`). Capture a full `en` set (LTR) and a matching `ar` set (RTL, Cairo, Latin digits `0-9`).

| # | Screen (Spec) | Role / State | Fictional Data to Display |
|---|---|---|---|
| 1 | Home (`02-home.md`) | HR / Owner, Ready | Company "Nile Studio", attention summary (`2` approvals waiting, `1` leave request), calm status dots, Dina shortcut |
| 2 | Attendance (`04-attendance-and-checkin.md`) | Employee, Ready | `Oct 2026`, not checked in yet, tiles (`18` present, `1` late, `0` absent, `144 h`), daily log rows, GPS / Office QR options (never fake a verified face pass) |
| 3 | Leave (`05-leave-requests.md`) | HR, Live | `DEMO-L1` Annual leave `17 Oct - 19 Oct, 3 days` (Waiting), `DEMO-L2` Sick leave `12 Oct, 1 day` (Approved), `DEMO-L3` Annual leave `4 Oct - 5 Oct, 2 days` (Declined) |
| 4 | Approvals (`09-approvals-inbox.md`) | HR / Owner, Waiting + sheet open | `DEMO-A3` Dina proposal with Before -> After diff card and explicit Confirm / Decline buttons |
| 5 | Payroll & Payslip (`06-payroll.md`, `13-payroll-payslip-detail.md`) | Employee or HR, Paid run | Sample `Oct 2026` payslip: Gross `15,000.00 EGP`, Deductions `2,250.00 EGP`, Net `12,750.00 EGP` in Spline Sans Mono |
| 6 | Documents (`12-documents.md`) | Employee / HR, Ready | Sample folders (Contracts, Policies, Payslips) with fictional `DEMO-*` filenames |
| 7 | Dina Chat (`07-dina-chat.md`) | HR / Owner, Ready | Short grounded exchange using `dina_guide.webp`, showing a confirmation card before saving; never autonomous writes |
| 8 | Arabic RTL Showcase (Home or Leave) | `ar` locale | Full mirrored RTL layout, Cairo type, Latin digits `0-9`, Arabic month names (`أكتوبر 2026`) |

**Optional tablet set (7" / 10"):** Reuse screens 1, 3, 4 and 5 with edit forms capped at `560.dp`.
**Forbidden:** Real employee/company names or salaries, dark screens, unverified metrics, AI hype captions.

---

## 3. Feature Graphic Spec (`1024 × 500 px`)

- **Format:** PNG or JPEG, `1024 × 500`, `<= 15 MB`, no alpha. Separate `en` (LTR) and `ar` (RTL) variants.
- **Palette (`Color.kt`, light only):** canvas `#F3F6FC` with soft tint shapes `#EEF0FC` / `#DDE1F9`; brand `#0011A8`; headline `#0F1733`; subtitle `#5B6480`; white cards `#FFFFFF`, hairline `#E4E8F2`, `20px` radius, status dots `#1F9D55` / `#FF9F0A` / `#D93A3A`.
- **Typography:** EN Poppins Bold + Mulish SemiBold; AR Cairo Bold + SemiBold; Spline Sans Mono for sample numbers.
- **Layout:** text and logo inside the inner 80% width and clear of the bottom 15%.
  - Start side: "The Five HR" wordmark + tagline. EN: `Attendance, leave, and payroll. In English and Arabic.` AR: `الحضور والإجازات والرواتب. بالعربية والإنجليزية.`
  - End side: two overlapping white phone UI cards (Home summary + Dina confirmation card with `dina_guide.webp`).

---

## 4. Google Play Data Safety Form Answers

### 4A. Current preview build (`v0.1.0`)
Verified from `AndroidManifest.xml` and `app/build.gradle.kts` at `12ed1f0c701b` (re-check in REVIEW-4 and again once backend code lands):
- **Permissions:** none (no INTERNET, CAMERA, location, notifications or media).
- **Third-party SDKs:** none (Compose BOM + AndroidX only).
- **Data collected / shared:** none. Valid only for internal preview builds; do not submit once networking is added.

### 4B. Production connected release (from `lib/marketing/legal-pages.ts`, `package.json`, `lib/analytics/product-events.ts`)
- **Collects user data:** yes. **Encrypted in transit:** yes. **Sold or used for ads:** no. **Deletion request mechanism:** required, see blocker 2.

| Play category | Data type | Collected | Shared* | Required / Optional | Purpose / Source |
|---|---|---|---|---|---|
| Personal info | Name, email, phone, company/role, address, emergency contact, national ID / insurance no. | Yes | Processors only | Required / Optional extras | Account and HR records (`legal-pages.ts` §3) |
| Financial info | Salary, bank details, payroll figures; billing refs and transfer proof | Yes | Processors only (card numbers handled by Whop) | Required for payroll / billing | Payroll and billing (§3, §7) |
| Location | Location at check-in | When enabled | No | Optional (GPS check-in) | Workplace verification (§3, §5) |
| Photos and videos | Live face photo and enrollment reference (biometric consent); profile photo; attachments | When enabled | Processor only (AWS EU liveness / 1:1 match) | Optional | Identity verification and check-in (§3, §5, §7) |
| Files and docs | CVs, contracts, leave attachments, payslip PDFs | Yes | Processors only | Optional / App function | HR records (§3, §7) |
| Messages | Dina chat and support messages | Yes | Processors only (OpenAI / OpenRouter) | Optional | AI HR assistant and support (§6, §7) |
| App activity | Feature-usage events (no session recording; raw IDs hashed) | Planned if PostHog is added | Processor only | Optional | Product analytics |
| App info and performance | Crash diagnostics | Planned if Sentry is added | Check processor disclosure | Optional | See blocker 3 |
| Device or other IDs | Device / IP / log metadata | Yes | Processors only | Required | Auth, security, audit log (§3, §10) |

*Processors act on instructions only; confirm Play Console wording for "Shared".
**Not collected:** Advertising ID, contacts, SMS / call logs, health, browsing history, calendar, microphone (unless voice features ship on Android).

### Pre-launch Play Console blockers
1. **applicationId:** `space.thefive.hr.foundation` is locked after the first upload; decide whether to use `space.thefive.hr` first.
2. **Account deletion URL:** Play needs a public web link for account/data deletion; the legal pages currently list email only.
3. **Sub-processors:** Sentry is in `package.json` but not in the `legal-pages.ts` §7 list; reconcile before adding Sentry to Android.
4. **Developer identity:** Play developer verification needs verified legal entity or individual details.
5. **Biometric and cross-border transfer compliance:** still under review in the privacy policy (Egypt PDPL).
