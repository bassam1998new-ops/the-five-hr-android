# Release signing

Release builds stay unsigned until a keystore exists. Nothing here is committed.

## 1. Create the keystore (once, keep it forever)

    keytool -genkeypair -v \
      -keystore thefive-release.jks \
      -alias thefive \
      -keyalg RSA -keysize 4096 -validity 10000

Use a real password and store it in your password manager. If this file or its
password is lost, you cannot ship an update to the same Play Store listing.

## 2. Point the build at it

Create `keystore.properties` in the repo root (already git-ignored):

    storeFile=/absolute/path/to/thefive-release.jks
    storePassword=...
    keyAlias=thefive
    keyPassword=...

The same four values can come from the environment instead:
`FIVEHR_KEYSTORE_FILE`, `FIVEHR_KEYSTORE_PASSWORD`, `FIVEHR_KEY_ALIAS`,
`FIVEHR_KEY_PASSWORD`. CI should use the environment, never a committed file.

## 3. Build

    ./gradlew assembleRelease

Output: `app/build/outputs/apk/release/app-release.apk` (signed).

If `keystore.properties` is missing or incomplete, `assembleRelease` still runs
and produces an unsigned APK; `assembleDebug` is never affected.

## 4. Play Store

Play needs an Android App Bundle, not an APK:

    ./gradlew bundleRelease

Upload `app/build/outputs/bundle/release/app-release.aab`. Keep the keystore as
the upload key and let Play App Signing hold the app signing key.
