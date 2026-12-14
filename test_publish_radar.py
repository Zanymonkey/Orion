import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

import publish_radar as publisher


class PublishTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.remote = self.root / "remote.git"
        self.local = self.root / "local"
        self.other = self.root / "other"
        self.git(self.root, "init", "--bare", "--initial-branch=main", str(self.remote))
        self.git(self.root, "clone", str(self.remote), str(self.local))
        self.configure(self.local)
        (self.local / "data").mkdir()
        (self.local / publisher.PATH).write_text("old")
        self.git(self.local, "add", ".")
        self.git(self.local, "commit", "-m", "initial")
        self.git(self.local, "push", "origin", "main")
        self.git(self.root, "clone", str(self.remote), str(self.other))
        self.configure(self.other)
        self.previous_cwd = Path.cwd()
        os.chdir(self.local)
        self.addCleanup(os.chdir, self.previous_cwd)

    def git(self, cwd, *args):
        return subprocess.check_output(["git", *args], cwd=cwd, text=True,
                                       stderr=subprocess.DEVNULL).strip()

    def configure(self, repo):
        self.git(repo, "config", "user.name", "Synthetic test")
        self.git(repo, "config", "user.email", "test@example.invalid")
        self.git(repo, "config", "commit.gpgsign", "false")

    def remote_text(self, path):
        return self.git(self.remote, "show", "main:" + path)

    def advance(self, path, value):
        (self.other / path).write_text(value)
        self.git(self.other, "add", path)
        self.git(self.other, "commit", "-m", "concurrent edit")
        self.git(self.other, "push", "origin", "main")

    def test_normal_and_no_change(self):
        original = self.git(self.remote, "rev-parse", "main")
        publisher.publish()
        self.assertEqual(self.git(self.remote, "rev-parse", "main"), original)
        Path(publisher.PATH).write_text("new")
        publisher.publish()
        self.assertEqual(self.remote_text(publisher.PATH), "new")

    def test_concurrent_unrelated_commit_is_preserved(self):
        self.advance("other.txt", "keep")
        Path(publisher.PATH).write_text("new")
        publisher.publish()
        self.assertEqual(self.remote_text("other.txt"), "keep")
        self.assertEqual(self.remote_text(publisher.PATH), "new")

    def test_concurrent_radar_is_never_overwritten(self):
        self.advance(publisher.PATH, "newer remote")
        Path(publisher.PATH).write_text("local candidate")
        with self.assertRaisesRegex(RuntimeError, "radar changed"):
            publisher.publish()
        self.assertEqual(self.remote_text(publisher.PATH), "newer remote")

    def test_refusal_without_movement_is_not_retried(self):
        hook = self.remote / "hooks/pre-receive"
        hook.write_text("#!/bin/sh\nexit 1\n")
        hook.chmod(0o755)
        Path(publisher.PATH).write_text("new")
        with self.assertRaisesRegex(RuntimeError, "without a concurrent"):
            publisher.publish()
        self.assertEqual(self.remote_text(publisher.PATH), "old")

    def test_already_published_after_lost_response(self):
        Path(publisher.PATH).write_text("new")
        original = publisher.git
        def lost(*args, **kwargs):
            result = original(*args, **kwargs)
            if args[0] == "push":
                result.returncode = 1
            return result
        with patch.object(publisher, "git", side_effect=lost):
            publisher.publish()
        self.assertEqual(self.remote_text(publisher.PATH), "new")


if __name__ == "__main__":
    unittest.main()
