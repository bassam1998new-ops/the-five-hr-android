# Android Agent Delivery Guide

Short guide for shipping changes safely in the public `the-five-hr-android` repository.

## Isolated Checkout & Gradle Environment
- Work in an isolated clone or worktree for your assigned slice.
- Use a private Gradle user home to avoid cache locks across parallel tasks:
  ```bash
  export GRADLE_USER_HOME="$PWD/.gradle-user-home"
  ```
- Never touch unrelated worktrees or commit local Gradle caches, keystores, or `.env*` files.

## Branch & PR Rules
- Always branch off `main` (this Android repo uses a single `main` branch; the `staging` Gradle flavor points to `https://api.staging.thefive.space`).
- Always open pull requests targeting `main`.
- Never push directly to `main`.
- Keep each PR tightly scoped to one feature slice or engineering task, delete the replaced legacy screen in the same slice (do not defer cleanup), and update affected docs/catalog entries in the same PR.

## PR Delivery Checklist
1. **Confirm slice scope:** Verify assigned branch, base (`main`), and exact slice acceptance criteria.
2. **Run local checks:**
   - `./gradlew --no-daemon assembleStagingDebug assembleStagingDebugAndroidTest testStagingDebugUnitTest lintStagingDebug`
   - `python3 scripts/check-architecture.py` (also checks that new `app/`, `core/`, `feature/` code does not import `space.thefive.hr.mobile.` outside `LegacyBridge.kt` / `LegacyRoute.kt`)
   - Run the public-repo secret scan (see [PUBLIC-REPO-SAFETY.md](PUBLIC-REPO-SAFETY.md)).
3. **Record evidence in the PR:** Paste exact commands, results, EN (LTR) and AR (RTL) screenshots at `360–412dp` for UI changes, and staging APK verification against `https://api.staging.thefive.space`.
4. **Merge only when authorized:** Wait for automatic PR checks on `main` (`.github/workflows/android.yml`) and review approval. Never claim unperformed checks passed.

## Where New Documentation Goes
- Root `AGENTS.md` — shared engineering rules and hard constraints.
- Root `CLAUDE.md` — `@AGENTS.md` pointer only (do not duplicate rules).
- Root `DESIGN.md` — web mobile UI parity rules (Settings V85, frozen entry board, EN/AR RTL, Undo-first, Request Access).
- Root `TESTING.md` — local toolchain, standard verification commands, and staging verification rules.
- `architecture/` — `SYSTEM.md`, `COMPONENTS.yaml`, and `INVARIANTS.yaml`.
- `docs/` — repository map (`README.md`) and topic-specific guides (`agent-delivery.md`, `PUBLIC-REPO-SAFETY.md`, `OBSERVABILITY.md`, `RELEASE.md`).
