#!/usr/bin/env python3
"""Unit tests for .github/scripts/bump_version.py."""

import tempfile
import unittest
from pathlib import Path

import bump_version


class BumpVersionTest(unittest.TestCase):
    def test_next_semver_rollover(self) -> None:
        self.assertEqual((2, 0, 1), bump_version.next_semver(2, 0, 0))
        self.assertEqual((2, 0, 9), bump_version.next_semver(2, 0, 8))
        self.assertEqual((2, 1, 0), bump_version.next_semver(2, 0, 9))
        self.assertEqual((2, 1, 1), bump_version.next_semver(2, 1, 0))
        self.assertEqual((3, 0, 0), bump_version.next_semver(2, 9, 9))

    def test_compute_next_version_respects_higher_git_tag(self) -> None:
        code, ver = bump_version.compute_next_version(2, (2, 0, 0), None)
        self.assertEqual((3, (2, 0, 1)), (code, ver))

        code_from_9, ver_from_9 = bump_version.compute_next_version(11, (2, 0, 9), (2, 0, 9))
        self.assertEqual((12, (2, 1, 0)), (code_from_9, ver_from_9))

        # Even if gradle file still had 2.0.0 from a fresh sync while tag v2.0.4 existed:
        code_tag, ver_tag = bump_version.compute_next_version(2, (2, 0, 0), (2, 0, 4))
        self.assertEqual((7, (2, 0, 5)), (code_tag, ver_tag))

    def test_bump_file_preserves_formatting(self) -> None:
        sample = (
            "android {\n"
            "    defaultConfig {\n"
            '        applicationId = "com.aperture.app"\n'
            "        versionCode = 11\n"
            '        versionName = "2.0.9"\n'
            "    }\n"
            "}\n"
        )
        with tempfile.TemporaryDirectory() as tmp:
            p = Path(tmp) / "build.gradle.kts"
            p.write_text(sample, encoding="utf-8")
            code, name = bump_version.bump_file(p, use_git_tags=False)
            self.assertEqual(12, code)
            self.assertEqual("2.1.0", name)
            updated = p.read_text(encoding="utf-8")
            self.assertIn("        versionCode = 12\n", updated)
            self.assertIn('        versionName = "2.1.0"\n', updated)

    def test_is_already_bumped_respects_tags_and_previous_commit(self) -> None:
        from unittest import mock

        sample_203 = (
            "android {\n"
            "    defaultConfig {\n"
            "        versionCode = 5\n"
            '        versionName = "2.0.3"\n'
            "    }\n"
            "}\n"
        )
        with tempfile.TemporaryDirectory() as tmp:
            app_dir = Path(tmp) / "app"
            app_dir.mkdir(parents=True, exist_ok=True)
            p = app_dir / "build.gradle.kts"
            p.write_text(sample_203, encoding="utf-8")

            with mock.patch.object(bump_version, "read_highest_git_tag", return_value=(2, 0, 2)):
                self.assertTrue(bump_version.is_already_bumped(p, use_git_tags=True))

            with mock.patch.object(bump_version, "read_highest_git_tag", return_value=(2, 0, 3)):
                self.assertFalse(bump_version.is_already_bumped(p, use_git_tags=True))

            with mock.patch.object(bump_version, "read_highest_git_tag", return_value=None), \
                 mock.patch.object(bump_version, "read_previous_commit_semver", return_value=(2, 0, 2)):
                self.assertTrue(bump_version.is_already_bumped(p, use_git_tags=True))

            with mock.patch.object(bump_version, "read_highest_git_tag", return_value=None), \
                 mock.patch.object(bump_version, "read_previous_commit_semver", return_value=(2, 0, 3)):
                self.assertFalse(bump_version.is_already_bumped(p, use_git_tags=True))


if __name__ == "__main__":
    unittest.main()
