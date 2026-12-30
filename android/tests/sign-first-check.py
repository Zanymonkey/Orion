"""No key generation, signing or Android installation in these tests."""
import hashlib
from pathlib import Path
import runpy
import tempfile
import unittest
from unittest.mock import patch

S = runpy.run_path(str(Path(__file__).resolve().parents[1] / "sign-first-mac.py"))


class Checks(unittest.TestCase):
    def test_digest(self):
        with tempfile.TemporaryDirectory() as root:
            a = Path(root) / "x.apk"
            a.write_bytes(b"one")
            digest = hashlib.sha256(b"one").hexdigest()
            S["check_prepared"](a, digest)
            for wrong in ("", "0" * 64, "xyz"):
                with self.assertRaises(ValueError):
                    S["check_prepared"](a, wrong)
            a.write_bytes(b"two")
            with self.assertRaises(ValueError):
                S["check_prepared"](a, digest)

    def test_private_key(self):
        with tempfile.TemporaryDirectory() as root:
            folder = Path(root) / "private"
            k = S["key_path"](folder)
            self.assertFalse(k.exists())
            k.symlink_to(folder / "missing")
            with self.assertRaises(ValueError):
                S["key_path"](folder)
            k.unlink()
            k.write_bytes(b"fixture")
            k.chmod(0o644)
            with self.assertRaises(ValueError):
                S["key_path"](folder)
            k.chmod(0o600)
            with patch("subprocess.check_output", return_value=b"fixture"), patch("subprocess.run") as run:
                S["first_key"]("keytool", k)
                run.assert_not_called()
            self.assertEqual(k.read_bytes(), b"fixture")

    def test_no_creation_without_confirmation(self):
        with tempfile.TemporaryDirectory() as root:
            k = S["key_path"](Path(root) / "private")
            with patch("builtins.input", return_value=""), patch("subprocess.run") as run:
                with self.assertRaises(ValueError):
                    S["first_key"]("keytool", k)
                run.assert_not_called()
            self.assertFalse(k.exists())


if __name__ == "__main__":
    unittest.main()
