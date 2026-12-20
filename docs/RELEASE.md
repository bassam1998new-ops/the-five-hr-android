# Shipping The Five HR for Android

Two flavors, one build number, one signed bundle for Play. This page is the whole release
path; anything not here is not part of shipping.

## Flavors

| | `staging` | `production` |
|---|---|---|
| package | `space.thefive.hr.staging` | `space.thefive.hr` |
| API | `https://staging.thefive.space` | `https://hr.thefive.space` |
| auth host | `supabase-staging.preview.thefive.space` | `voszttqkdosyqqdfgvnu.supabase.co` |
| launcher name | "The Five HR staging" | "The Five HR" |
| store build | never uploaded | the only one that goes to Play |

Both can sit on one phone, and installing one can never replace the other. The allowed
hosts are compiled in per flavor (`MobileHosts.current`), so a staging build cannot be
pointed at production and a production build cannot be pointed at staging, not even by an
environment variable. The staging flavor is the only one that shows the "staging test
accounts" wording: those strings live in `app/src/staging/res`, so they are not in the
production APK at all.

Build one:

    ./gradlew assembleStagingDebug      # app/build/outputs/apk/staging/debug/
    ./gradlew assembleProductionDebug
    ./gradlew bundleProductionRelease   # app/build/outputs/bundle/productionRelease/

## The build number

`version.properties` at the repo root is the only place `versionCode` and `versionName` live.
Play refuses an upload whose versionCode is not higher than the last one it accepted, so
raise it before every Play upload:

    ./gradlew bumpVersion                        # versionCode 1 -> 2, versionName unchanged
    ./gradlew bumpVersion -PversionName=1.1.0    # both at once

The CI builds read the same file; `FIVEHR_VERSION_CODE` / `FIVEHR_VERSION_NAME` can override
it for a one-off build but are not used by the workflows.

## Signing

A release build without a signing key now fails instead of producing an unsigned artifact.

Create the upload key once, and keep it forever. Losing it means you cannot ship an update
to the same listing (unless Play App Signing holds the app signing key and only the upload
key is lost, in which case Google can reset the upload key).

    keytool -genkeypair -v -keystore thefive-release.jks -alias thefive \
      -keyalg RSA -keysize 4096 -validity 10000

Locally, put it in `keystore.properties` at the repo root (git-ignored):

    storeFile=/absolute/path/to/thefive-release.jks
    storePassword=...
    keyAlias=thefive
    keyPassword=...

In CI the same four values come from environment variables, never from a committed file.

The keystore is PKCS12 (what `keytool` produces by default on any current JDK), and the build
sets no store type on purpose so the signer detects the file. Do not add `-storetype JKS` to a
workflow or a Gradle block: naming JKS explicitly makes a PKCS12 keystore fail to open.

## The secrets to add to GitHub

Repository → Settings → Secrets and variables → Actions → New repository secret:

| Secret | What it is |
|---|---|
| `FIVEHR_KEYSTORE_BASE64` | the `.jks` file, base64 encoded: `base64 -w0 thefive-release.jks` |
| `FIVEHR_KEYSTORE_PASSWORD` | the keystore password |
| `FIVEHR_KEY_ALIAS` | `thefive` (or whatever alias was used) |
| `FIVEHR_KEY_PASSWORD` | the key password |

`FIVEHR_KEYSTORE_BASE64` is only needed by the release workflows; the local build reads
`keystore.properties`. The staging workflow uses the same four so a staging APK can also be
signed; without them it falls back to a debug-signed APK, which is fine for sideloading.

## Workflows

- **Production bundle** (`.github/workflows/release-production.yml`) — manual. Builds
  `bundleProductionRelease`, prints the versionCode/versionName and the SHA-256, and uploads
  the `.aab` as a workflow artifact. It does not talk to Play.
- **Staging APK** (`.github/workflows/release-staging.yml`) — manual. Publishes the staging
  APK on the `staging-latest` GitHub release, which is the link the phone installs from.
- **Android checks** (`.github/workflows/android.yml`) — manual, paused at the owner's
  request. Runs lint, unit tests and the emulator walk for the staging flavor.

## Play Console steps that are not in this repo

These cannot be automated from here and are still owed before the first upload:

1. A Play Console developer account (one-time $25).
2. The app created with package `space.thefive.hr`.
3. Play App Signing enabled, with the keystore above used only as the upload key.
4. A privacy policy URL, the data safety form, content rating, screenshots, feature graphic
   and listing copy.
5. Account deletion: Play requires a route for any app with accounts. Not built yet.

## Telling the app it is too old

Every request carries `X-App-Version: <versionName>+<versionCode>`. Two ways the server can
force an update:

- `/api/mobile/v1/config` may answer `"minSupportedVersion": <versionCode>` (and optionally
  `"updateUrl": "https://..."`). A build below it shows a blocking update screen at start-up.
- Any API route may answer **426 Upgrade Required**. The next screen render stops at the same
  update screen.

The update screen opens `updateUrl` when the server gave one, otherwise the Play listing for
the installed package. It is one screen with no way past it, because everything behind it
would fail anyway.
