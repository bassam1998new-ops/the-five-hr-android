# Shipping The Five HR for Android

Two flavors, one build number, one signed bundle for Google Play. This guide covers the full release, update, and rollout lifecycle.

## Flavors

| | `staging` | `production` |
|---|---|---|
| Package | `space.thefive.hr.staging` | `space.thefive.hr` |
| API Base URL | `https://api.staging.thefive.space` | `https://api.thefive.space` |
| Auth host | `supabase-staging.preview.thefive.space` | `voszttqkdosyqqdfgvnu.supabase.co` |
| Launcher name | "The Five HR staging" | "The Five HR" |
| Store build | never uploaded | the only one that goes to Play |

Both can sit on one phone, and installing one can never replace the other. Allowed hosts are compiled in per flavor so a staging build cannot talk to production and a production build cannot talk to staging.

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

- **PR & `staging` checks** (`.github/workflows/android.yml`): public-repo secret scan, unit tests, lint, EN/AR Compose UI checks.
- **Staging APK** (`.github/workflows/release-staging.yml`): builds and publishes the signed staging APK on the `staging-latest` pre-release for 1-tap phone installs.
- **Production Bundle** (`.github/workflows/release-production.yml`): on release tag `vX.Y.Z`, builds R8-minified signed `bundleProductionRelease` (`.aab`), uploads R8 mapping files to **Sentry EU**, and publishes to Google Play **Internal Testing**.

## In-App Updates, Version Gate & Maintenance Mode

Every API request sends `X-App-Version: <versionName>+<versionCode>`, and startup fetches `GET /v1/config`:

- **Soft update (`current < recommendedVersion`):** Production uses **Google Play In-App Updates (Flexible)** — downloads in the background and prompts calmly to restart.
- **Force update (`current < minSupportedVersion` or HTTP `426 Upgrade Required`):** Production uses **Google Play In-App Updates (Immediate)** blocking screen with Play Store fallback link.
- **Staging APK updater:** Staging flavor displays a direct in-app banner linking to the latest staging pre-release APK so testers stay current.
- **Maintenance mode:** Driven by `/v1/config` — shows a localized EN/AR maintenance screen without needing an app update.

## Production Staged Rollout & Auto-Halt Rules

1. **Internal Testing** (team devices)
2. **Closed Beta** (selected testers)
3. **Production staged rollout:** `10%` → `25%` → `50%` → `100%`
4. **Auto-halt gate:** Pause rollout immediately if **crash-free sessions drop below `99.5%`** or **ANR rate exceeds `0.4%`**.

## Play Console Pre-Launch Checklist

1. Play Console developer account and app listing for `space.thefive.hr`.
2. Play App Signing enabled (keystore above used as upload key only).
3. Privacy policy URL, content rating, screenshots (EN + AR), feature graphic, and listing copy.
4. **Data Safety form** accurately declaring: account email, check-in location (in-use only), uploaded documents/photos, scrubbed crash logs — zero ad tracking, zero data selling.
5. **View-only Billing** verified (no external payment checkout buttons or links in-app).
6. **In-app Account Deletion** verified (works even when a workspace is suspended).
