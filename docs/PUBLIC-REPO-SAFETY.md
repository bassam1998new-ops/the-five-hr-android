# Public Repository Safety Rules

`the-five-hr-android` is **PUBLIC** so Android builds and checks can run on GitHub-hosted Actions runners. Treat every commit, PR title, issue, and workflow log as readable by anyone on the internet.

## Strictly Forbidden
- Any server secret or private credential (Supabase service-role or secret keys, API admin keys, webhook secrets, SMTP/AWS secret keys, GitHub personal access tokens or private-repo checkout tokens).
- Keystore files (`*.jks`, `*.keystore`, `keystore.properties`) or signing passwords.
- Workflows that check out, build, test, or print logs from any **private** repository.
- Internal infrastructure identifiers, private hostnames, server IPs, runner details, deployment credentials, or customer/employee data.
- Test account passwords or real personal data (emails, phone numbers, national IDs, salaries, photos).

## Allowed (By Design)
- Public Android application source code, resources, fonts, and localized strings.
- Public client endpoints (`https://api.staging.thefive.space`, `https://api.thefive.space`) and public auth hostnames.
- `google-services.json` **only when restricted** in Google Cloud Console (see checklist below).
- Public-safe documentation, unit tests using synthetic fake fixtures, and Android CI workflows.

## Firebase Android API Key Restriction Checklist
Because `google-services.json` lives in a public repo, the Firebase Android API key **must** be restricted in Google Cloud Console:
1. Application restriction: **Android apps**.
2. Allowed package names + SHA-1 certificate fingerprints for **both** package names (`space.thefive.hr.staging` and `space.thefive.hr`):
   - **Play App Signing key SHA-1**
   - **Upload key SHA-1**
   - **Debug key SHA-1**
3. API restriction — allow **only** these APIs (never Gemini API):
   - `Firebase Installations API`
   - `FCM Registration API`
   - `Firebase Management API`
   - `Cloud Logging API`

## Workflow Secret & Privacy Gate
All PR and `staging` CI runs must fail immediately if any forbidden credential pattern (service-role key, secret key prefix, or GitHub token prefix) appears in tracked source files or committed configs. Scanner regexes should be assembled in the CI workflow so docs do not self-match.
