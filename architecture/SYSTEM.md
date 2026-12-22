# Android Architecture

The Five HR for Android is a **100% native Kotlin + Jetpack Compose** client talking to a standalone, versioned REST/SSE API (`/v1/...`).

## Layers

1. **UI Layer (`Jetpack Compose`):** Stateless composables that render `UiState` and emit user events. Zero networking, zero JSON parsing, zero business logic inside screens.
2. **State & Navigation Layer (`ViewModel` + `StateFlow` + `Navigation 3`):** Owns screen state, survives rotation/backgrounding, exposes type-safe routes, and handles self-owned notification deep links (stable since November 2025).
3. **Data Layer (`Ktor` + `kotlinx.serialization` + `DataStore`):** Manages HTTP/SSE calls, standard envelope decoding, single-flight token refresh, retries with `Idempotency-Key`, and DataStore preferences (language & settings). Leave **Room** out of Slice 0 until offline storage is actually needed to avoid local staff DB risk.

## Module Layout

Keep a **single `:app` Gradle module** for now (`app/`, `core/`, `feature/`) with dependency versions in `gradle/libs.versions.toml` (added first in `#2647`). Split into separate Gradle modules only if builds get slow.

## Target Package Layout

```text
app/src/main/java/space/thefive/hr/
├── app/                    # Application class, Koin DI modules, MainActivity
├── core/
│   ├── config/             # BuildConfig flavors + /v1/config remote config + maintenance gate
│   ├── auth/               # Sole token owner: Supabase Auth + MFA + KeystoreRefreshStore + single-flight refresh
│   ├── network/            # Ktor (OkHttp) + kotlinx.serialization + headers + error envelope
│   ├── cache/              # DataStore (language & settings); Room deferred until offline storage is needed
│   ├── navigation/         # Navigation 3 (type-safe routes + self-owned deep links + single Legacy(section) route)
│   ├── ui/                 # Web mobile UI design system (Settings V85, Request Access, Undo toast)
│   ├── updates/            # Play In-App Updates (Flexible/Immediate) + integer version gate + staging download link
│   ├── push/               # FCM service (id + type payloads only), EN/AR channels, deep-link dispatcher
│   └── telemetry/          # Sentry EU + PostHog EU (no autocapture/session recording) + X-Request-Id + PII scrubber
└── feature/
    ├── auth/               # Frozen entry UI: Sign-in, Sign-up, MFA, Reset, Terms
    ├── home/               # Shell chrome (bottom bar + More drawer) & Dashboard
    ├── attendance/         # GPS, Office QR, Face Liveness, personal views, requests, HR setup
    ├── leave/              # Balance, request + workdays preview, history, HR decisions
    ├── payroll/            # My Payslips + PDF viewer, HR Payroll Hub, runs, employees, settings
    ├── people/             # Directory, person record, edit employee, documents
    ├── approvals/          # Unified Approvals Inbox & My Requests queue
    ├── dina/               # Live SSE chat, cancel, history, memory/knowledge, automations, artifacts
    ├── hiring/             # Roles, candidates, interviews, hiring links, archive
    ├── notifications/      # Inbox, unread badges, read/mark-all, preferences
    ├── company/            # Settings, tasks, calendar, projects, assets, finance, reports, audit, support, updates, search
    ├── billing/            # View-only Plan, Usage & Invoices (Google Play compliant; no payment links)
    └── account/            # Profile, EN/AR language switch, security/sessions, account deletion (in-app + web)
```

> **Scope notes:** Teams Chat and old Workplace are moved/cut from the Android rebuild while Notifications/Push and Hiring stay. Company switcher is deferred (profiles hold one company today).

## API & Network Contract

During migration, **two API URLs** coexist:
- Keep `FIVEHR_API_BASE_URL` for legacy screens until they are removed.
- Add `FIVEHR_API_V1_URL` for the new standalone API:

| Flavor | Package | `FIVEHR_API_V1_URL` |
| --- | --- | --- |
| `staging` | `space.thefive.hr.staging` | `https://api.staging.thefive.space` |
| `production` | `space.thefive.hr` | `https://api.thefive.space` |

No CORS configuration is needed for native Android API calls.

### Standard Headers
- `Authorization: Bearer <access_token>` (omitted on `/v1/config` and `/health/*`)
- `X-App-Version: <versionName>+<versionCode>`
- `X-Request-Id: <uuid>` (generated per request; attached to Sentry breadcrumbs)
- `X-Workplace-Id: <org_id>` (sent after verified workspace selection)
- `Accept-Language: en` or `ar`
- `Idempotency-Key: <uuid>` (sent on every mutation so retries never duplicate writes)

### Standard Envelopes
Success:
```json
{ "ok": true, "data": {}, "meta": { "requestId": "...", "serverTime": "..." } }
```
Error:
```json
{ "ok": false, "error": { "code": "...", "message": "...", "requestId": "...", "fieldErrors": {} } }
```

### Error Handling Policy
- **`401`:** Single-flight Mutex refresh once; retry original request once. If refresh fails, clear tokens/cache and navigate to Sign-in.
- **`403`:** Re-check access/capabilities; show shared **Request Access** dialog when denied.
- **`409`:** Refresh stale server state and surface clear conflict message.
- **`426`:** Immediately show blocking Update Required screen.
- **`429`:** Respect `Retry-After`; never tight-loop retry.
- **5xx / network timeout:** Bounded backoff on reads only; never silently auto-replay uncertain writes without an `Idempotency-Key`.

## File Uploads & Streaming
- **Uploads (documents, avatars, check-in photos):** `POST /v1/uploads/sign` → direct HTTP `PUT` to signed Storage URL → commit endpoint. Never send large file bytes through the API process.
- **Dina AI chat:** Native Server-Sent Events (`text/event-stream`) with immediate abort/cancel support.

## Auth & Session Rules
- **`core/auth` is the sole owner of session refresh tokens.** The legacy `mobile/` client asks `core/auth` for its token and never runs its own refresh (prevents Supabase reused-token session revocation).
- Only the rotating refresh token is persisted using `KeystoreRefreshStore` (AES/GCM, fresh IV per write, Android backup disabled).
- Access tokens remain in memory only.
- On logout or workspace switch: revoke session if reachable, unregister FCM token, wipe DataStore user preferences, and reset navigation back stack.
- Self-service account deletion works **both in-app and via a web page** (without the app), works even if the company workspace is suspended, and states what data is kept by law (e.g., payroll records).
- Push notification payloads carry **`id` and `type` only** (zero names, amounts, or leave reasons on the lock screen).
- Verified web-to-app links require `assetlinks.json` containing the Play App Signing fingerprint.

## Legacy Code Policy
Legacy files under `mobile/` (`MobileEntry.kt`, `MobileSession.kt`, `StagingAuth.kt`, `mobile/lane6/`, and dead `*Preview.kt` files) are **deprecated** and must not be extended. A single `Legacy(section)` route opens legacy `MobileEntry` through `LegacyBridge.kt` / `LegacyRoute.kt`; new code under `app/`, `core/`, and `feature/` must not import `space.thefive.hr.mobile.` anywhere else. Old screens are **deleted per slice** as clean `feature/*` replacements ship and pass staging verification (do not wait until the final slice).

## Catalog
- [COMPONENTS.yaml](COMPONENTS.yaml) — active foundation, deprecated legacy, and proposed rebuild modules.
- [INVARIANTS.yaml](INVARIANTS.yaml) — security, architecture, UI parity, Play Store, and observability invariants.
- Validate catalog and documentation links with `python3 scripts/check-architecture.py`.
