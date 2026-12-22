#!/usr/bin/env python3
"""Validate Android repository documentation, relative markdown links, and architecture catalog."""

from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

REQUIRED_FILES = [
    "AGENTS.md",
    "CLAUDE.md",
    "DESIGN.md",
    "TESTING.md",
    "docs/README.md",
    "docs/agent-delivery.md",
    "docs/PUBLIC-REPO-SAFETY.md",
    "architecture/SYSTEM.md",
    "architecture/COMPONENTS.yaml",
    "architecture/INVARIANTS.yaml",
    ".github/pull_request_template.md",
]

VALID_COMPONENT_STATUSES = {"active", "deprecated", "proposed"}
VALID_INVARIANT_STATUSES = {"enforced", "partial", "proposed"}

LINK_RE = re.compile(r"!?\[[^\]]*\]\(([^)]+)\)")


def check_required_files(errors: list[str]) -> None:
    for rel in REQUIRED_FILES:
        path = ROOT / rel
        if not path.is_file():
            errors.append(f"Missing required file: {rel}")

    claude_path = ROOT / "CLAUDE.md"
    if claude_path.is_file():
        content = claude_path.read_text(encoding="utf-8").strip()
        if content != "@AGENTS.md":
            errors.append(f"CLAUDE.md must contain only '@AGENTS.md' (got {content!r})")


def iter_markdown_files() -> list[Path]:
    files: list[Path] = []
    files.extend(sorted(ROOT.glob("*.md")))
    for subdir in ("docs", "architecture"):
        base = ROOT / subdir
        if base.is_dir():
            files.extend(sorted(base.rglob("*.md")))
    github_dir = ROOT / ".github"
    if github_dir.is_dir():
        files.extend(sorted(github_dir.glob("*.md")))
    return files


def check_markdown_links(errors: list[str]) -> None:
    for md_file in iter_markdown_files():
        text = md_file.read_text(encoding="utf-8")
        # Ignore fenced code blocks when scanning links.
        in_fence = False
        for lineno, line in enumerate(text.splitlines(), start=1):
            stripped = line.lstrip()
            if stripped.startswith("```") or stripped.startswith("~~~"):
                in_fence = not in_fence
                continue
            if in_fence:
                continue
            for match in LINK_RE.finditer(line):
                raw_target = match.group(1).strip()
                if not raw_target:
                    continue
                target = raw_target.split()[0].strip("<>")
                if target.startswith(("http://", "https://", "mailto:", "#")):
                    continue
                target_path = target.split("#", 1)[0].split("?", 1)[0]
                if not target_path:
                    continue
                resolved = (md_file.parent / target_path).resolve()
                if not resolved.exists():
                    rel_md = md_file.relative_to(ROOT)
                    errors.append(f"Broken link in {rel_md}:{lineno}: {target}")


def check_catalog_yaml(
    rel_path: str,
    list_key: str,
    valid_statuses: set[str],
    errors: list[str],
) -> None:
    path = ROOT / rel_path
    if not path.is_file():
        return

    text = path.read_text(encoding="utf-8")
    lines = text.splitlines()

    if not any(re.match(r"^version:\s*\d+\s*$", line) for line in lines):
        errors.append(f"{rel_path}: missing top-level 'version:' integer field")

    if not any(re.match(rf"^{re.escape(list_key)}:\s*$", line) for line in lines):
        errors.append(f"{rel_path}: missing top-level '{list_key}:' section")

    ids: list[str] = []
    statuses: list[str] = []
    for lineno, line in enumerate(lines, start=1):
        id_match = re.match(r"^\s*-\s+id:\s*(.*)\s*$", line)
        if id_match:
            item_id = id_match.group(1).strip().strip("'\"")
            if not item_id:
                errors.append(f"{rel_path}:{lineno}: empty id value")
            else:
                ids.append(item_id)
        status_match = re.match(r"^\s+status:\s*(.*)\s*$", line)
        if status_match:
            status = status_match.group(1).strip().strip("'\"")
            statuses.append(status)
            if status not in valid_statuses:
                errors.append(
                    f"{rel_path}:{lineno}: invalid status '{status}' "
                    f"(expected one of {sorted(valid_statuses)})"
                )

    if not ids:
        errors.append(f"{rel_path}: no entries with 'id:' found under '{list_key}:'")
    elif len(ids) != len(set(ids)):
        seen: set[str] = set()
        for item_id in ids:
            if item_id in seen:
                errors.append(f"{rel_path}: duplicate id '{item_id}'")
            seen.add(item_id)

    if len(statuses) < len(ids):
        errors.append(
            f"{rel_path}: found {len(ids)} entries but only {len(statuses)} status fields"
        )


ALLOWED_LEGACY_BRIDGE_FILENAMES = {"LegacyBridge.kt", "LegacyRoute.kt"}
LEGACY_IMPORT_PREFIX = "import space.thefive.hr.mobile."
NEW_CODE_ROOTS = (
    "app/src/main/java/space/thefive/hr/app",
    "app/src/main/java/space/thefive/hr/core",
    "app/src/main/java/space/thefive/hr/feature",
)


def check_legacy_imports(errors: list[str]) -> None:
    """Prevent new app/core/feature code from importing deprecated mobile/ classes."""
    for rel_root in NEW_CODE_ROOTS:
        base = ROOT / rel_root
        if not base.is_dir():
            continue
        for kt_file in sorted(base.rglob("*.kt")):
            if kt_file.name in ALLOWED_LEGACY_BRIDGE_FILENAMES:
                continue
            text = kt_file.read_text(encoding="utf-8")
            for lineno, line in enumerate(text.splitlines(), start=1):
                if line.lstrip().startswith(LEGACY_IMPORT_PREFIX):
                    rel_path = kt_file.relative_to(ROOT)
                    errors.append(
                        f"Forbidden legacy import in {rel_path}:{lineno}: "
                        f"{line.strip()} (only allowed in LegacyBridge.kt or LegacyRoute.kt)"
                    )


def main() -> int:
    errors: list[str] = []
    check_required_files(errors)
    check_markdown_links(errors)
    check_catalog_yaml(
        "architecture/COMPONENTS.yaml",
        "components",
        VALID_COMPONENT_STATUSES,
        errors,
    )
    check_catalog_yaml(
        "architecture/INVARIANTS.yaml",
        "invariants",
        VALID_INVARIANT_STATUSES,
        errors,
    )
    check_legacy_imports(errors)

    if errors:
        print("Architecture & documentation check FAILED:")
        for err in errors:
            print(f"  - {err}")
        return 1

    print("Architecture & documentation check passed.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
