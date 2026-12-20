"""Synthetic checks; real release assembly is exercised in Android CI."""
import argparse
from pathlib import Path
import runpy
import subprocess
import tempfile
import unittest

P = runpy.run_path(str(Path(__file__).resolve().parents[1] / "prepare-release.py"))
BADGING = "package: name='org.orion.radar' versionCode='6' versionName='0.1'\nsdkVersion:'26'\n"


class PrepareReleaseCheck(unittest.TestCase):
    def test_version(self):
        for valid in ("6", "7", "2100000000"):
            self.assertEqual(P["version_code"](valid), int(valid))
        for invalid in ("0", "1", "2", "3", "4", "5", "-1", "01", "1.5", "2100000001", "abc", "1\n"):
            with self.subTest(value=invalid), self.assertRaises(argparse.ArgumentTypeError):
                P["version_code"](invalid)

    def test_manifest(self):
        P["check_badging"](BADGING, 6)
        for bad in (BADGING.replace("'6'", "'5'"), BADGING.replace("'26'", "'27'"),
                    BADGING.replace("org.orion.radar", "another.app"),
                    BADGING + "application-debuggable\n", BADGING + BADGING):
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                P["check_badging"](bad, 6)

    def test_pinned_clean_source(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            def git(*args):
                return subprocess.check_output(
                    ["git", "-C", tmp, *args], text=True, stderr=subprocess.PIPE).strip()
            git("init", "--quiet")
            source = root / "source.txt"
            source.write_text("test fixture", encoding="utf-8")
            git("add", source.name)
            git("-c", "user.name=ORION test", "-c", "user.email=fixture@example.invalid",
                "commit", "--quiet", "-m", "Synthetic checkout")
            head = git("rev-parse", "HEAD")
            self.assertEqual(P["check_source"](head, root), head)
            for wrong in ("0" * 40, head[:12]):
                with self.assertRaises(ValueError):
                    P["check_source"](wrong, root)
            (root / "untracked.txt").touch()
            with self.assertRaises(ValueError):
                P["check_source"](head, root)
            (root / "untracked.txt").unlink()
            source.write_text("locally modified", encoding="utf-8")
            with self.assertRaises(ValueError):
                P["check_source"](head, root)
            git("add", source.name)
            with self.assertRaises(ValueError):
                P["check_source"](head, root)

    def test_output(self):
        with tempfile.TemporaryDirectory() as tmp:
            parent = Path(tmp)
            repo = parent / "repo"
            repo.mkdir()
            self.assertEqual(P["output_path"](parent / "new.apk", repo), parent / "new.apk")
            (parent / "old.apk").touch()
            (parent / "link").symlink_to(repo, target_is_directory=True)
            for path in (repo / "new.apk", parent / "link/new.apk", parent / "old.apk",
                         parent / "new.zip", parent / "missing/new.apk"):
                with self.subTest(path=path), self.assertRaises(ValueError):
                    P["output_path"](path, repo)

    def test_release_payload(self):
        import sys
        subprocess.run([sys.executable, "-B", str(Path(__file__).with_name("release-payload-check.py"))], check=True)


if __name__ == "__main__":
    unittest.main()
