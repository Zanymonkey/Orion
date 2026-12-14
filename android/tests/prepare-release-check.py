"""Synthetic checks; real release assembly is exercised in Android CI."""
import argparse
from pathlib import Path
import runpy
import tempfile
import unittest

P = runpy.run_path(str(Path(__file__).resolve().parents[1] / "prepare-release.py"))
BADGING = "package: name='org.orion.radar' versionCode='3' versionName='0.1'\nsdkVersion:'26'\n"


class PrepareReleaseCheck(unittest.TestCase):
    def test_version(self):
        for valid in ("1", "3", "2100000000"):
            self.assertEqual(P["version_code"](valid), int(valid))
        for invalid in ("0", "-1", "01", "1.5", "2100000001", "abc", "1\n"):
            with self.subTest(value=invalid), self.assertRaises(argparse.ArgumentTypeError):
                P["version_code"](invalid)

    def test_manifest(self):
        P["check_badging"](BADGING, 3)
        for bad in (BADGING.replace("'3'", "'2'"), BADGING.replace("'26'", "'27'"),
                    BADGING.replace("org.orion.radar", "another.app"),
                    BADGING + "application-debuggable\n", BADGING + BADGING):
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                P["check_badging"](bad, 3)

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


if __name__ == "__main__":
    unittest.main()
