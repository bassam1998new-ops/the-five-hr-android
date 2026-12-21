# The Five HR — Android Documentation Map

Start at [../AGENTS.md](../AGENTS.md) (`CLAUDE.md` points there). Open only the guide relevant to your task.

## Root Authorities

| Document | Purpose |
| --- | --- |
| [../AGENTS.md](../AGENTS.md) | Shared engineering rules, public-repo safety, architecture rules, and hard constraints |
| [../DESIGN.md](../DESIGN.md) | Web mobile UI parity (Settings V85, frozen entry board, EN/AR RTL, Undo-first, Request Access) |
| [../TESTING.md](../TESTING.md) | Local toolchain, standard verification commands (`python3 scripts/check-architecture.py`), and staging verification |

## Architecture Catalog

| Document | Purpose |
| --- | --- |
| [../architecture/SYSTEM.md](../architecture/SYSTEM.md) | Layers, target package layout, API/network contract, uploads/SSE, and legacy policy |
| [../architecture/COMPONENTS.yaml](../architecture/COMPONENTS.yaml) | Active foundation, deprecated legacy, and proposed clean-rebuild modules |
| [../architecture/INVARIANTS.yaml](../architecture/INVARIANTS.yaml) | Security, architecture, UX parity, Play Store, and observability invariants |

## Topic Guides

| If you are changing... | Read this guide |
| --- | --- |
| Branching, isolated Gradle cache, staging PR delivery | [agent-delivery.md](agent-delivery.md) |
| CI workflows, configs, Firebase keys, logging, docs | [PUBLIC-REPO-SAFETY.md](PUBLIC-REPO-SAFETY.md) |
| Crash reporting, Sentry EU, `X-Request-Id`, analytics, scrubbing | [OBSERVABILITY.md](OBSERVABILITY.md) |
| Flavors, versioning, signing, In-App Updates, Play Store rollout | [RELEASE.md](RELEASE.md) |
| Legacy backend notes (historical only — superseded) | [BACKEND-PLAN.md](BACKEND-PLAN.md) |

## Where New Documentation Goes

- **Shared rules & constraints:** root `AGENTS.md` (keep `CLAUDE.md` as `@AGENTS.md`).
- **UI parity & design rules:** root `DESIGN.md`.
- **Verification & test commands:** root `TESTING.md`.
- **System design & module/invariant catalogs:** `architecture/`.
- **Workflow & operational guides:** `docs/`.
- Run `python3 scripts/check-architecture.py` after moving or adding docs to verify links and catalog structure.
