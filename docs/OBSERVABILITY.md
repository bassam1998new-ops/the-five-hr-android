# Crash Reporting, Error Tracing & Analytics

This app uses strict privacy-scrubbed observability so every crash, slow screen, failed API call, and active app version can be traced end-to-end without leaking personal or HR data.

## Controls

- Build-time switch: `BuildConfig.FIVEHR_TELEMETRY_ENABLED` (env `FIVEHR_TELEMETRY_ENABLED`, default `true`). Off is a supported build: nothing is recorded or sent, and every screen behaves identically.
- Runtime opt-out: `Telemetry.setEnabled(false)` stops recording and clears pending telemetry immediately.

## Target Observability Stack

1. **Crash & Error Tracking — Sentry Android (EU `de.sentry.io`, org `the-five-saas`, project `thefivehr-android`):**
   - Captures Kotlin crashes, ANRs, failed network calls (`5xx` / transport errors), and slow screen renders.
   - Tagged with `release = versionName+versionCode` and `environment = staging | production`.
   - Production CI uploads **R8/ProGuard mapping files** so stack traces are de-obfuscated and **fails the production release job if the mapping upload fails**.
   - Every API call attaches its **`X-Request-Id`** header to Sentry breadcrumbs, linking any phone error directly to the matching API log line.
2. **Product & Release Analytics — PostHog (EU server, privacy-scrubbed, opt-outable):**
   - Runs on the **EU server** with **no session recording** and **no autocapture**.
   - Tracks screen views, cold-start duration, API latency (`p50`/`p95` by route template), active `app_version` share, and core funnels (sign-in, check-in method success/fail reason, leave submit, Dina stream).
   - Declared honestly as analytics in the Play Data Safety form (do not claim "zero tracking"). No ad tracking and no third-party data selling.

## Privacy Scrubbing (Fail-Closed)

Before any event leaves the phone:
- Strip Authorization/Bearer tokens, refresh tokens, passwords, cookies, and API keys.
- Strip emails, phone numbers, national IDs, salaries/payroll figures, document contents, and biometric payloads.
- Normalize route parameters (e.g., `/v1/people/<uuid>` → `/v1/people/{id}`).
- Allow only explicitly approved attribute keys and bounded value shapes; drop unknown keys.

## Legacy Telemetry Note

Existing builds may still include the first-party local queue posting to `/api/mobile/v1/telemetry` (`TelemetryScrubber` + `files/telemetry/events.jsonl`). As the clean rebuild migrates to the standalone `/v1/...` API, Sentry EU + scrubbed PostHog replace the legacy queue while keeping the exact same fail-closed scrubbing guarantees and opt-out switch.
