# The Five HR — Android Engineering Rules

Start here, then use [docs/README.md](docs/README.md) to open only the guide relevant to your task.

## Workflow & Branches

- Branch off `main` and open pull requests targeting `main` (this Android repo uses a single `main` branch; the `staging` Gradle flavor links to the backend `staging` environment at `https://api.staging.thefive.space`).
- Never push directly to `main`.
- Keep changes tightly scoped to one feature slice or engineering task; update affected docs in the same PR.
- Do not claim unperformed checks passed. Record exact commands and evidence in every PR.

## Public-Repo Safety (Hard Rule)

This repository (`the-five-hr-android`) is **PUBLIC**.

- **NEVER** commit secrets, API admin keys, Supabase service-role or secret keys, personal access tokens, signing keystores, customer data, private server/infrastructure details, or workflows that check out private repositories.
- **NEVER** create tracking issues or paste private architecture/ops details here. All internal Scrum/architecture tracking stays in the private backend workspace.
- See [docs/PUBLIC-REPO-SAFETY.md](docs/PUBLIC-REPO-SAFETY.md) before touching CI, configs, logs, or docs.

## Architecture Rules (Hard Rule)

Target architecture is **100% Native Kotlin + Jetpack Compose** (see [architecture/SYSTEM.md](architecture/SYSTEM.md), [architecture/COMPONENTS.yaml](architecture/COMPONENTS.yaml), and [architecture/INVARIANTS.yaml](architecture/INVARIANTS.yaml)):

- **Required stack:**
  - Single `:app` Gradle module for now (`app/`, `core/`, `feature/`); split into Gradle modules only if builds get slow
  - Dependency versions managed via Gradle version catalog (`gradle/libs.versions.toml`, added first in `#2647`)
  - DI: **Koin**
  - Navigation: **Navigation 3** (stable since November 2025; type-safe routes + self-owned deep-link handling)
  - State: **`ViewModel` + `StateFlow`** (survives rotation, backgrounding, and process death)
  - Networking: **Ktor Client (OkHttp)** + **`kotlinx.serialization`** generated/validated against the OpenAPI 3.1 contract
  - Local storage: **DataStore** (language & settings). Leave **Room** out of Slice 0 until offline storage is actually needed (avoids local staff DB risk)
- **Forbidden legacy patterns (do NOT extend or copy):**
  - Giant boolean-flag screen switchers (`MobileEntry.kt`)
  - Raw `HttpURLConnection` calls
  - Manual `org.json.JSONObject` parsing
  - Sprint-named packages (`mobile/lane6/`)
  - Dead `*Preview.kt` screens in production source sets
  - Direct imports of `space.thefive.hr.mobile.*` from `app/`, `core/`, or `feature/` outside the single legacy bridge (`LegacyBridge.kt` / `LegacyRoute.kt`)
- **Backend contract:**
  - Two API URLs during migration: keep `FIVEHR_API_BASE_URL` for legacy screens until removed, and add `FIVEHR_API_V1_URL` for the new standalone API:
    - `staging` flavor → `https://api.staging.thefive.space`
    - `production` flavor → `https://api.thefive.space`
  - Single `Legacy(section)` route opens legacy `MobileEntry` while old screens are migrated and **deleted per slice** (not deferred to the end).
  - No CORS configuration is needed for native Android API calls.
  - Versioned `/v1/...` routes only. Send `X-App-Version`, `X-Request-Id`, `X-Workplace-Id` (once verified), `Accept-Language` (`en` / `ar`), and `Idempotency-Key` on mutations.
  - Decode the standard `{ ok, data, meta }` / `{ ok, error: { code, message, requestId, fieldErrors } }` envelope in one shared network layer.
- **Scope notes:** Teams Chat and old Workplace are moved/cut from the Android rebuild; Notifications/Push and Hiring stay. Company switcher is deferred (profiles hold one company today).

## Exact Prototype & Web Mobile UI Parity (Hard Rule)

- Match the approved **Android Prototype v13** visual system and deployed `/v1` web-mobile behavior at `360–412dp` in **both English (LTR) and Arabic (RTL)**.
- Do **not** invent a new visual design, new colors, new interaction patterns, or fake backend readiness/data.
- **5 Permanent Prototype-Parity Rules (mandatory for every screen PR):**
  1. **Use the Shared Prototype Kit (`FiveProtoKit` + `FiveV13Primitives` + `FiveHrBottomSheet` + `FiveHrSegmentedControl`):** Never add raw Material 3 `AlertDialog` for forms/pickers/details (reserve dialogs strictly for irreversible destructive confirms) and never add raw `OutlinedTextField` in new or refactored feature screens. Use `FiveProtoField`, `FiveProtoSearchBar`, `FiveProtoGroupedCard`, `FiveProtoListRow`, `FiveProtoHeroCard`, `FiveProtoPillButton`, `FiveHrBottomSheet`, and `FiveHrBlueRingEmptyState`.
  2. **Spec-Before-Code Table (Zero Fake Data / Zero Contract Drift):** Before editing Kotlin for any screen, map every prototype visual block against the exact **deployed** `/v1` contract schema (`Build` if canonically deployed, or `Held` with honest web-workspace notice if not yet deployed). Never guess readiness counts from filtered directory lists, never send unsupported PATCH keys, and always parse exact response schemas + reload authoritative server state.
  3. **Side-by-Side Visual Gate:** Before marking any UI screen complete, inspect **Prototype reference vs Android EN (LTR) vs Android AR (RTL)** screenshots at `360–412dp` against the 6-point checklist in [DESIGN.md](DESIGN.md). Never ship a blank, ellipsized, clipped, or fallback-glyph frame.
  4. **One Vertical Screen at a Time:** Upgrade and verify one screen end-to-end (shared kit + strict contract unit tests + EN/AR screenshots) before moving to the next screen, updating the Screen Parity Matrix in [DESIGN.md](DESIGN.md).
  5. **Automated Guardrail Gate:** Always run `python3 scripts/check-architecture.py`, which enforces valid `FiveGlyph` names, bans Dina woman portraits (`dina_guide`), bans Hiring AI `% match` scores (`hir_match_score`), and blocks known contract regressions.
- Honor the **4-class Undo-first toast contract** and the single shared **Request Access** dialog.
- Full checklist & component mapping: [DESIGN.md](DESIGN.md).

## Security, Updates, Observability & Play Store

- **Auth storage & single token owner:** Only the rotating refresh token is persisted via `KeystoreRefreshStore` (AES/GCM). Access tokens stay in memory only. **`core/auth` is the sole owner of session refresh tokens** — the legacy `mobile/` client requests its token from `core/auth` and never runs its own refresh (prevents Supabase reused-token session revocation).
- **Token refresh:** Use a single-flight `Mutex` so simultaneous `401` responses trigger exactly one refresh.
- **File uploads:** Request a signed upload URL (`POST /v1/uploads/sign`) and upload bytes directly to Storage — never buffer large files through the API.
- **Billing (Google Play compliance):** Show a calm, **view-only** Plan, Usage & Invoices screen with a plain-text note about managing payments on the web. Never add direct links to any payment page inside the app, and remove any pay link inside invoice PDFs.
- **Account deletion:** Support **both** in-app account deletion AND a web page that works without the app; both must work even when a workspace is suspended, and state what data is kept by law (e.g., payroll records).
- **Updates & maintenance:** Support `/v1/config` startup gate using whole-integer codes (`minSupportedCode`, `recommendedCode`, `latestCode`), HTTP `426 Upgrade Required`, Play In-App Updates (Flexible/Immediate; `min_supported_code` decides forced updates because Play update priority can only be set at release via API), and a normal download link for manually installed staging builds. See [docs/RELEASE.md](docs/RELEASE.md).
- **Observability:** Attach `X-Request-Id` to Sentry breadcrumbs, scrub all PII/tokens/salaries/biometrics before sending, fail the production release job if R8 mapping upload fails, and keep telemetry switchable. PostHog runs on the **EU server** with no session recording and no autocapture, and is declared honestly in Play Data Safety. See [docs/OBSERVABILITY.md](docs/OBSERVABILITY.md).
- **Push notifications & app links:** Register FCM token on sign-in/refresh, delete on sign-out/workspace switch. Push payloads carry **`id` and `type` only** (zero names, amounts, or leave reasons on the lock screen). Route notification taps via self-owned **Navigation 3** deep-link handling, and publish `assetlinks.json` with the Play signing fingerprint for verified web-to-app links.

## Verification Before Opening a PR

Run the checks in [TESTING.md](TESTING.md) (including `python3 scripts/check-architecture.py`) and follow [docs/agent-delivery.md](docs/agent-delivery.md) to attach exact results (plus EN & AR screenshots for UI changes) in the PR template.
