# Testing & Verification

Every PR must run the relevant checks below and paste the actual results in the PR template. Never claim unperformed checks passed.

## Local Toolchain
- JDK 17
- Android SDK 36 (`ANDROID_HOME`)
- Optional isolated Gradle user home: `export GRADLE_USER_HOME="$PWD/.gradle-user-home"`

## Standard Commands
```bash
# Build staging APK + test APK, run unit tests, run lint
./gradlew --no-daemon assembleStagingDebug assembleStagingDebugAndroidTest testStagingDebugUnitTest lintStagingDebug

# Verify docs, links, and architecture catalog consistency
python3 scripts/check-architecture.py

# Verify release bundle compiles (requires signing configuration)
./gradlew --no-daemon bundleProductionRelease
```

## Public-Repo Secret Scan
Run the repository secret scan before pushing any commit (checks tracked files for service-role keys, secret key prefixes, and GitHub personal access token prefixes — see `.github/workflows/android.yml` and [docs/PUBLIC-REPO-SAFETY.md](docs/PUBLIC-REPO-SAFETY.md)).

## Required Test Coverage by Change Type
| Change | Required Tests |
| --- | --- |
| Networking / serialization / error handling | Unit tests for success/error envelopes, `401` single-flight refresh, `426` update gate, integer version codes (`minSupportedCode`, `recommendedCode`, `latestCode`), `429` `Retry-After`, and `Idempotency-Key` |
| Auth / session / cache | Tests verifying MFA blocks `aal1`, `core/auth` is the single refresh token owner, sign-out/org-switch wipes DataStore preferences and Keystore token |
| Telemetry / observability | Tests proving PII scrubber drops tokens, passwords, emails, national IDs, salaries, and biometrics |
| Any UI screen | Compose UI / screenshot tests in **both EN (LTR) and AR (RTL)** at phone widths (`360–412dp`) plus rotation survival |
| Hardware flows (Camera, QR, Face Liveness, GPS, Push) | Real Android device test against `https://api.staging.thefive.space` |

## Staging Verification Rule
- Automated/unit tests and fake previews are **not** proof that a feature works end-to-end.
- A feature slice is only complete after verifying the real staging APK against `https://api.staging.thefive.space` in both English and Arabic.
