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


LEGACY_MOBILE_DIR = Path("app/src/main/java/space/thefive/hr/mobile")
LEGACY_IMPORT_PREFIX = "import space.thefive.hr.mobile."
APP_JAVA_ROOT = Path("app/src/main/java")


def check_legacy_imports(errors: list[str]) -> None:
    """Fail if deprecated mobile/ directory exists or any Kotlin source imports it."""
    legacy_dir = ROOT / LEGACY_MOBILE_DIR
    if legacy_dir.exists():
        errors.append(
            f"Forbidden deprecated directory exists: {LEGACY_MOBILE_DIR} (retired and must stay deleted)"
        )

    base = ROOT / APP_JAVA_ROOT
    if not base.is_dir():
        return
    for kt_file in sorted(base.rglob("*.kt")):
        text = kt_file.read_text(encoding="utf-8")
        for lineno, line in enumerate(text.splitlines(), start=1):
            if line.lstrip().startswith(LEGACY_IMPORT_PREFIX):
                rel_path = kt_file.relative_to(ROOT)
                errors.append(
                    f"Forbidden legacy import in {rel_path}:{lineno}: {line.strip()}"
                )


def check_prototype_parity_guards(errors: list[str]) -> None:
    """Enforce permanent Prototype v13 UI & contract invariants across app/src/main/java."""
    base = ROOT / APP_JAVA_ROOT
    if not base.is_dir():
        return

    chrome_path = base / "space/thefive/hr/ui/components/FiveChrome.kt"
    known_glyphs: set[str] = set()
    if chrome_path.is_file():
        chrome_text = chrome_path.read_text(encoding="utf-8")
        # Extract all string-literal case keys inside FiveGlyph's `when(name)` block.
        in_when = False
        for line in chrome_text.splitlines():
            stripped = line.strip()
            if stripped.startswith("when(name)") or stripped.startswith("when (name)"):
                in_when = True
                continue
            if in_when:
                if stripped.startswith("else ->"):
                    in_when = False
                    continue
                if "->" in stripped:
                    lhs = stripped.split("->", 1)[0]
                    known_glyphs.update(re.findall(r'"([a-z0-9_-]+)"', lhs))

    glyph_call_re = re.compile(
        r'(?:FiveGlyph|FiveHrIconButton)\(\s*(?:name\s*=\s*|glyph\s*=\s*)?"([a-z0-9_-]+)"'
    )
    glyph_arg_re = re.compile(r'\bglyph\s*=\s*"([a-z0-9_-]+)"')

    for kt_file in sorted(base.rglob("*.kt")):
        rel_path = kt_file.relative_to(ROOT)
        text = kt_file.read_text(encoding="utf-8")

        # 1. Owner rule: zero Dina woman portrait drawable usage in code (blue star only).
        if re.search(r"R\.drawable\.dina_guide\b", text):
            errors.append(
                f"Forbidden Dina portrait drawable 'R.drawable.dina_guide' in {rel_path} "
                "(owner rule: use FiveHrDinaMark blue star only)"
            )

        # 2. Owner rule: zero Hiring AI % match score UI references in code.
        if re.search(r"R\.string\.hir_match_score\b", text):
            errors.append(
                f"Forbidden Hiring AI match score reference 'R.string.hir_match_score' in {rel_path} "
                "(owner rule: no AI score in Hiring)"
            )

        # 3. Contract regression guard: never reintroduce combined ProfileUpdateRequest
        #    or guessed PeopleSetupCompletenessCard.
        if re.search(r"\bclass\s+ProfileUpdateRequest\b", text):
            errors.append(
                f"Forbidden combined ProfileUpdateRequest in {rel_path} "
                "(deployed PATCH /v1/profile requires strict single-branch payloads returning {changed})"
            )
        if re.search(r"\bfun\s+PeopleSetupCompletenessCard\b", text):
            errors.append(
                f"Forbidden guessed PeopleSetupCompletenessCard in {rel_path} "
                "(do not compute setup readiness from filtered directory fields)"
            )

        # 4. Valid FiveGlyph guard: fail if any literal glyph name is missing from FiveChrome.kt.
        if known_glyphs and kt_file != chrome_path:
            for lineno, line in enumerate(text.splitlines(), start=1):
                for pattern in (glyph_call_re, glyph_arg_re):
                    for match in pattern.finditer(line):
                        glyph = match.group(1)
                        if glyph not in known_glyphs:
                            errors.append(
                                f"Unknown FiveGlyph '{glyph}' in {rel_path}:{lineno} "
                                "(add vector path to FiveChrome.kt or use an existing glyph)"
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
    check_prototype_parity_guards(errors)

    if errors:
        print("Architecture & documentation check FAILED:")
        for err in errors:
            print(f"  - {err}")
        return 1

    print("Architecture & documentation check passed.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
