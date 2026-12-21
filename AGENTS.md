# The Five HR — Android Engineering Rules

Start here, then use [docs/README.md](docs/README.md) to open only the guide relevant to your task.

## Workflow & Branches

- Branch off `staging` and open pull requests targeting `staging`.
- Never push directly to `staging` or `main`.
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
  - DI: **Koin**
  - Navigation: **Jetpack Navigation Compose** (type-safe routes + deep links)
  - State: **`ViewModel` + `StateFlow`** (survives rotation, backgrounding, and process death)
  - Networking: **Ktor Client (OkHttp)** + **`kotlinx.serialization`** generated/validated against the OpenAPI 3.1 contract
  - Local cache: **DataStore** (preferences) + **Room** (lightweight cache, wiped completely on sign-out or workspace switch)
- **Forbidden legacy patterns (do NOT extend or copy):**
  - Giant boolean-flag screen switchers (`MobileEntry.kt`)
  - Raw `HttpURLConnection` calls
  - Manual `org.json.JSONObject` parsing
  - Sprint-named packages (`mobile/lane6/`)
  - Dead `*Preview.kt` screens in production source sets
- **Backend contract:**
  - `staging` flavor → `https://api.staging.thefive.space`
  - `production` flavor → `https://api.thefive.space`
  - Versioned `/v1/...` routes only. Send `X-App-Version`, `X-Request-Id`, `X-Workplace-Id` (once verified), `Accept-Language` (`en` / `ar`), and `Idempotency-Key` on mutations.
  - Decode the standard `{ ok, data, meta }` / `{ ok, error: { code, message, requestId, fieldErrors } }` envelope in one shared network layer.

## Exact Web Mobile UI Parity (Hard Rule)

- Match the existing **web mobile UI** (**Settings V85** design language + **frozen sign-in/sign-up entry faces**) at `360–412dp` in **both English (LTR) and Arabic (RTL)**.
- Do **not** invent a new visual design, new colors, or new interaction patterns.
- Honor the **4-class Undo-first toast contract** and the single shared **Request Access** dialog.
- Full checklist: [DESIGN.md](DESIGN.md).

## Security, Updates, Observability & Play Store

- **Auth storage:** Only the rotating refresh token is persisted via `KeystoreRefreshStore` (AES/GCM). Access tokens stay in memory only.
- **Token refresh:** Use a single-flight `Mutex` so simultaneous `401` responses trigger exactly one refresh.
- **File uploads:** Request a signed upload URL (`POST /v1/uploads/sign`) and upload bytes directly to Storage — never buffer large files through the API.
- **Billing (Google Play compliance):** Show a calm, **view-only** Plan, Usage & Invoices screen. Never add external payment checkout buttons or links inside the app.
- **Account deletion:** Keep in-app account deletion reachable even when a workspace is suspended.
- **Updates & maintenance:** Support `/v1/config` startup gate, HTTP `426 Upgrade Required`, Play In-App Updates (Flexible/Immediate), and the staging APK update banner. See [docs/RELEASE.md](docs/RELEASE.md).
- **Observability:** Attach `X-Request-Id` to Sentry breadcrumbs, scrub all PII/tokens/salaries/biometrics before sending, and keep telemetry switchable. See [docs/OBSERVABILITY.md](docs/OBSERVABILITY.md).
- **Push notifications:** Register FCM token on sign-in/refresh, delete on sign-out/workspace switch, and route notification taps via Jetpack Navigation deep links.

## Verification Before Opening a PR

Run the checks in [TESTING.md](TESTING.md) (including `python3 scripts/check-architecture.py`) and follow [docs/agent-delivery.md](docs/agent-delivery.md) to attach exact results (plus EN & AR screenshots for UI changes) in the PR template.
