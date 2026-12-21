# The Five HR — Android

Native **Kotlin + Jetpack Compose** Android client for **The Five HR** (English LTR & Arabic RTL), connected to the standalone `/v1/...` API.

- **Start here (rules & workflow):** [AGENTS.md](AGENTS.md)
- **Documentation map:** [docs/README.md](docs/README.md)

## Flavors

| Flavor | Package ID | API Base URL | Purpose |
| --- | --- | --- | --- |
| `staging` | `space.thefive.hr.staging` | `https://api.staging.thefive.space` | Internal testing against fake-data staging |
| `production` | `space.thefive.hr` | `https://api.thefive.space` | Google Play release (`space.thefive.hr`) |

Both flavors can be installed side by side on the same phone.

## Quickstart

Requires **JDK 17** and **Android SDK 36** (`ANDROID_HOME`).

```bash
export GRADLE_USER_HOME="$PWD/.gradle-user-home"
./gradlew --no-daemon assembleStagingDebug assembleStagingDebugAndroidTest testStagingDebugUnitTest lintStagingDebug
```

See [docs/TESTING.md](docs/TESTING.md) for verification requirements, [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for package structure and network contracts, [docs/UI-PARITY.md](docs/UI-PARITY.md) for web mobile UI parity rules, and [docs/RELEASE.md](docs/RELEASE.md) for signing, In-App Updates, and Play Store rollout.

> **Public repository:** Never commit secrets, signing keystores, private tokens, or customer data. See [docs/PUBLIC-REPO-SAFETY.md](docs/PUBLIC-REPO-SAFETY.md).
