# Release signing

This page moved into `docs/RELEASE.md`, which covers flavors, the build number, the
signing key, the GitHub secrets and the Play steps in one place.

Short version:

- The upload key is `thefive-release.jks`, created once with `keytool`, never committed.
- Locally it is read from `keystore.properties`; in CI from `FIVEHR_KEYSTORE_BASE64`,
  `FIVEHR_KEYSTORE_PASSWORD`, `FIVEHR_KEY_ALIAS`, `FIVEHR_KEY_PASSWORD`.
- A release build without it fails on purpose.
- Play gets an AAB: `./gradlew bundleProductionRelease`.
