# Shipping The Five HR for Android

Two flavors, one build number, one signed bundle for Google Play. This guide covers the full release, update, and rollout lifecycle.

## Flavors

| | `staging` | `production` |
|---|---|---|
| Package | `space.thefive.hr.staging` | `space.thefive.hr` |
| Standalone API (`FIVEHR_API_V1_URL`) | `https://api.staging.thefive.space` | `https://api.thefive.space` |
| Auth host | `supabase-staging.preview.thefive.space` | `voszttqkdosyqqdfgvnu.supabase.co` |
| Launcher name | "The Five HR staging" | "The Five HR" |
| Store build | never uploaded | the only one that goes to Play |

During migration, `FIVEHR_API_BASE_URL` is kept for legacy screens until removed, and `FIVEHR_API_V1_URL` points to the new standalone API. Both flavors can sit on one phone, and installing one can never replace the other. Allowed hosts are compiled in per flavor so a staging build cannot talk to production and a production build cannot talk to staging. No CORS configuration is needed for native Android API calls.

Build commands:

```bash
./gradlew assembleStagingDebug      # app/build/outputs/apk/staging/debug/
./gradlew assembleProductionDebug
./gradlew bundleProductionRelease   # app/build/outputs/bundle/productionRelease/
```

## Build Number

`version.properties` at the repo root is the **single source of truth** for `versionCode` and `versionName`. Play refuses any upload whose `versionCode` is not higher than the previous one:

```bash
./gradlew bumpVersion                        # versionCode 1 -> 2, versionName unchanged
./gradlew bumpVersion -PversionName=1.1.0    # both at once
```

CI builds read the same file; `FIVEHR_VERSION_CODE` / `FIVEHR_VERSION_NAME` can override it for a one-off build only.

## Signing

A release build without a signing key fails on purpose instead of producing an unsigned artifact.

Create the upload key once and back it up securely (never commit it):

```bash
keytool -genkeypair -v -keystore thefive-release.jks -alias thefive \
  -keyalg RSA -keysize 4096 -validity 10000
```

Locally, configure it in git-ignored `keystore.properties` at the repo root:

```properties
storeFile=/absolute/path/to/thefive-release.jks
storePassword=...
keyAlias=thefive
keyPassword=...
```

The keystore is PKCS12 (JDK 9+ default). Do **not** set `-storetype JKS` explicitly or a PKCS12 keystore will fail to open.

## GitHub Actions Secrets

Repository → Settings → Secrets and variables → Actions:

| Secret | What it is |
|---|---|
| `FIVEHR_KEYSTORE_BASE64` | Base64-encoded `.jks` upload keystore |
| `FIVEHR_KEYSTORE_PASSWORD` | Keystore password |
| `FIVEHR_KEY_ALIAS` | Upload key alias |
| `FIVEHR_KEY_PASSWORD` | Upload key password |
| `SENTRY_AUTH_TOKEN` | Used to upload R8/ProGuard mapping files to Sentry EU during release builds |

## Release Pipelines

- **PR & `staging` checks** (`.github/workflows/android.yml`): runs automatically on every PR to `staging` (public-repo secret scan, `check-architecture.py`, build, unit tests, lint; emulator job runs on manual `workflow_dispatch`).
- **Staging APK** (`.github/workflows/release-staging.yml`): builds and publishes the signed staging APK on the `staging-latest` pre-release for manual phone installs.
- **Production Bundle** (`.github/workflows/release-production.yml`): on release tag `vX.Y.Z`, builds R8-minified signed `bundleProductionRelease` (`.aab`), uploads R8 mapping files to **Sentry EU** (**fails the release job if the mapping upload fails**), and publishes to Google Play **Internal Testing**.

## In-App Updates, Version Gate & Maintenance Mode

Every API request sends `X-App-Version: <versionName>+<versionCode>`, and startup fetches `GET /v1/config` returning whole-integer version codes (`minSupportedCode`, `recommendedCode`, `latestCode` — never `-staging` text comparisons):

- **Soft update (`currentCode < recommendedCode`):** Production uses **Google Play In-App Updates (Flexible)** — downloads in the background and prompts calmly to restart.
- **Force update (`currentCode < minSupportedCode` or HTTP `426 Upgrade Required`):** Because Play update priority can only be set at release via API, `min_supported_code` (whole integer) decides forced updates. Production uses **Google Play In-App Updates (Immediate)** blocking screen with Play Store fallback link.
- **Staging APK updater:** Manually installed staging builds use a normal download link to the latest staging pre-release APK so testers stay current.
- **Maintenance mode:** Driven by `/v1/config` — shows a localized EN/AR maintenance screen without needing an app update.

## Production Staged Rollout & Halt Rules

1. **Internal Testing** (team devices)
2. **Closed Beta** (selected testers)
3. **Production staged rollout:** `10%` → `25%` → `50%` → `100%`
4. **Halt gate:** Pause rollout immediately if **crash-free sessions drop below `99.5%`** or **ANR rate exceeds `0.4%`** (below Play's `0.47%` bad-behavior threshold). **Google Play does not auto-halt**, so a person or automated job must pause the rollout.

## Play Console Pre-Launch Checklist

1. Play Console developer account and app listing for `space.thefive.hr`.
2. Play App Signing enabled (keystore above used as upload key only).
3. Publish `assetlinks.json` with the **Play App Signing fingerprint** for verified web-to-app links.
4. Privacy policy URL, content rating, screenshots (EN + AR), feature graphic, and listing copy.
5. **Data Safety form** accurately declaring: account email, check-in location (in-use only), uploaded documents/photos, scrubbed crash logs, and **PostHog EU product analytics** (no session recording, no autocapture, no ad tracking, no data selling — do **not** claim "zero tracking").
6. **View-only Billing** verified: plain-text note about managing payments on the web, no direct link to any payment page, and no pay link inside invoice PDFs.
7. **Account Deletion** verified: both **in-app** AND a **web page that works without the app**; both must work when a workspace is suspended and state what data is kept by law (e.g., payroll records).
8. **Push payloads** verified: `id` and `type` only — zero names, amounts, or leave reasons on the lock screen.
