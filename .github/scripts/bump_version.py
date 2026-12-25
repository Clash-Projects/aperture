#!/usr/bin/env python3
"""Increment Android versionName by 0.0.1 (rolling .9 -> +0.1.0) and versionCode in app/build.gradle.kts."""

from __future__ import annotations

import argparse
import os
import re
import subprocess
from pathlib import Path

VERSION_CODE_RE = re.compile(r"(^\s*versionCode\s*=\s*)(\d+)", re.MULTILINE)
VERSION_NAME_RE = re.compile(r'(^\s*versionName\s*=\s*")(\d+)\.(\d+)\.(\d+)([^"]*")', re.MULTILINE)
TAG_RE = re.compile(r"^v?(\d+)\.(\d+)\.(\d+)$")


def next_semver(major: int, minor: int, patch: int) -> tuple[int, int, int]:
    patch += 1
    if patch >= 10:
        patch = 0
        minor += 1
    if minor >= 10:
        minor = 0
        major += 1
    return major, minor, patch


def parse_gradle_version(content: str) -> tuple[int, tuple[int, int, int]]:
    code_match = VERSION_CODE_RE.search(content)
    name_match = VERSION_NAME_RE.search(content)
    if not code_match or not name_match:
        raise ValueError("Could not locate versionCode and semantic versionName in Gradle file.")
    code = int(code_match.group(2))
    semver = (int(name_match.group(2)), int(name_match.group(3)), int(name_match.group(4)))
    return code, semver


def read_highest_git_tag(repo_root: Path) -> tuple[int, int, int] | None:
    try:
        out = subprocess.check_output(
            ["git", "tag", "--list"],
            cwd=str(repo_root),
            text=True,
            stderr=subprocess.DEVNULL,
        )
    except Exception:
        return None
    best: tuple[int, int, int] | None = None
    for line in out.splitlines():
        m = TAG_RE.match(line.strip())
        if not m:
            continue
        candidate = (int(m.group(1)), int(m.group(2)), int(m.group(3)))
        if best is None or candidate > best:
            best = candidate
    return best


def compute_next_version(
    gradle_code: int,
    gradle_semver: tuple[int, int, int],
    highest_tag_semver: tuple[int, int, int] | None = None,
) -> tuple[int, tuple[int, int, int]]:
    base_semver = (
        max(gradle_semver, highest_tag_semver)
        if highest_tag_semver is not None
        else gradle_semver
    )
    new_semver = next_semver(*base_semver)
    # 2.0.0 starts at versionCode 2 -> (200 - 198 = 2), 2.0.1 -> 3, 2.1.0 -> 12, etc.
    semver_ordinal_code = new_semver[0] * 100 + new_semver[1] * 10 + new_semver[2] - 198
    new_code = max(gradle_code + 1, semver_ordinal_code)
    return new_code, new_semver


def apply_version_to_gradle(content: str, new_code: int, new_semver: tuple[int, int, int]) -> str:
    new_name = f"{new_semver[0]}.{new_semver[1]}.{new_semver[2]}"
    updated, code_subs = VERSION_CODE_RE.subn(rf"\g<1>{new_code}", content, count=1)
    updated, name_subs = VERSION_NAME_RE.subn(rf"\g<1>{new_name}\g<5>", updated, count=1)
    if code_subs != 1 or name_subs != 1:
        raise ValueError("Failed to update versionCode and versionName cleanly.")
    return updated


def read_previous_commit_semver(repo_root: Path, gradle_rel_path: str) -> tuple[int, int, int] | None:
    try:
        out = subprocess.check_output(
            ["git", "show", f"HEAD~1:{gradle_rel_path}"],
            cwd=str(repo_root),
            text=True,
            stderr=subprocess.DEVNULL,
        )
        _, semver = parse_gradle_version(out)
        return semver
    except Exception:
        return None


def is_already_bumped(gradle_path: Path, use_git_tags: bool = True) -> bool:
    content = gradle_path.read_text(encoding="utf-8")
    _, gradle_semver = parse_gradle_version(content)
    resolved_gradle = gradle_path.resolve()
    repo_root = resolved_gradle.parent.parent
    highest_tag = read_highest_git_tag(repo_root) if use_git_tags else None
    if highest_tag is not None:
        return gradle_semver > highest_tag
    rel_path = resolved_gradle.relative_to(repo_root).as_posix()
    prev_semver = read_previous_commit_semver(repo_root, rel_path)
    if prev_semver is not None:
        return gradle_semver > prev_semver
    return False


def bump_file(gradle_path: Path, use_git_tags: bool = True) -> tuple[int, str]:
    content = gradle_path.read_text(encoding="utf-8")
    gradle_code, gradle_semver = parse_gradle_version(content)
    highest_tag = read_highest_git_tag(gradle_path.parent.parent) if use_git_tags else None
    new_code, new_semver = compute_next_version(gradle_code, gradle_semver, highest_tag)
    updated = apply_version_to_gradle(content, new_code, new_semver)
    gradle_path.write_text(updated, encoding="utf-8")
    new_name = f"{new_semver[0]}.{new_semver[1]}.{new_semver[2]}"
    return new_code, new_name


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--gradle-file",
        default="app/build.gradle.kts",
        help="Path to the Android app module build.gradle.kts file.",
    )
    parser.add_argument(
        "--no-git-tags",
        action="store_true",
        help="Ignore git tags when determining the current highest version.",
    )
    parser.add_argument(
        "--is-already-bumped",
        action="store_true",
        help="Exit 0 if the gradle file version is already ahead of git tags / HEAD~1, else exit 1.",
    )
    args = parser.parse_args()

    gradle_path = Path(args.gradle_file)
    if args.is_already_bumped:
        return 0 if is_already_bumped(gradle_path, use_git_tags=not args.no_git_tags) else 1

    new_code, new_name = bump_file(gradle_path, use_git_tags=not args.no_git_tags)
    print(f"Bumped version to {new_name} (versionCode={new_code})")

    github_output = os.environ.get("GITHUB_OUTPUT")
    if github_output:
        with open(github_output, "a", encoding="utf-8") as f:
            f.write(f"version_name={new_name}\n")
            f.write(f"version_code={new_code}\n")
            f.write(f"tag_name=v{new_name}\n")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
