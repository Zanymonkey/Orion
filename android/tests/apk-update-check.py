"""Deterministic negative tests; emulator smoke also uses real SDK binaries."""
import hashlib
from pathlib import Path
import runpy
import tempfile
import unittest
from unittest.mock import patch

VERIFY = runpy.run_path(str(Path(__file__).with_name("verify-apk-update.py")))
DETAILS = VERIFY["apk_details"]
UPDATE = VERIFY["validate_update"]
CERT = "a" * 64
OTHER = "b" * 64
BADGING = "package: name='org.orion.radar' versionCode='2' versionName='0.1'\nsdkVersion:'26'\ntargetSdkVersion:'35'\n"
SIGNERS = f"Signer #1 certificate SHA-256 digest: {CERT}\n"


class ApkUpdateCheck(unittest.TestCase):
    def details(self, certs=SIGNERS, badging=BADGING):
        with tempfile.TemporaryDirectory() as tmp:
            apk = Path(tmp) / "fixture.apk"
            apk.write_bytes(b"synthetic")
            with patch.dict(DETAILS.__globals__, {"sdk_output": lambda _, tool, *args:
                                                  certs if tool == "apksigner" else badging}):
                return DETAILS(Path(tmp), apk)

    def test_receipt(self):
        actual = self.details()
        self.assertEqual(actual["certificate_sha256"], CERT)
        self.assertEqual(actual["apk_sha256"], hashlib.sha256(b"synthetic").hexdigest())
        self.assertEqual(actual["version_code"], 2)
        self.assertFalse(actual["debug"])
        self.assertTrue(self.details(badging=BADGING + "application-debuggable\n")["debug"])

    def test_refuse_unexpected_package_sdk_or_certificates(self):
        for certs, badging in (
            ("", BADGING),
            (SIGNERS + f"Signer #2 certificate SHA-256 digest: {OTHER}\n", BADGING),
            (SIGNERS, BADGING.replace("org.orion.radar", "other.app")),
            (SIGNERS, BADGING.replace("'26'", "'27'")),
        ):
            with self.subTest(certs=certs, badging=badging), self.assertRaises(ValueError):
                self.details(certs, badging)

    def test_strict_release_and_debug_upgrade(self):
        candidate = self.details()
        previous = dict(candidate, version_code=1)
        UPDATE(None, candidate, CERT, False)
        UPDATE(previous, candidate, CERT, False)
        UPDATE(dict(previous, debug=True), dict(candidate, debug=True), None, True)
        for earlier, next_apk, trusted, debug in (
            (None, candidate, None, False),
            (None, candidate, OTHER, False),
            (dict(previous, certificate_sha256=OTHER), candidate, CERT, False),
            (candidate, candidate, CERT, False),
            (dict(previous, version_code=3), candidate, CERT, False),
            (previous, dict(candidate, debug=True), CERT, False),
            (dict(previous, debug=True), candidate, None, True),
        ):
            with self.subTest(earlier=earlier, next_apk=next_apk, trusted=trusted, debug=debug):
                with self.assertRaises(ValueError):
                    UPDATE(earlier, next_apk, trusted, debug)


if __name__ == "__main__":
    unittest.main()
