"""Deterministic policy tests; SDK signature verification remains in Android CI."""
import hashlib
from pathlib import Path
import runpy
import tempfile
import unittest
from unittest.mock import patch

P = runpy.run_path(str(Path(__file__).with_name("verify-apk-update.py")))
CERT = "a" * 64
OTHER = "b" * 64
REPORT = f"Signer #1 certificate SHA-256 digest: {CERT}\n"
BADGING = ("package: name='org.orion.radar' versionCode='3' versionName='0.1'\n"
           "sdkVersion:'26'\ntargetSdkVersion:'35'\n")


class ApkUpdateCheck(unittest.TestCase):
    def details(self, badging=BADGING, report=REPORT):
        with tempfile.TemporaryDirectory() as tmp:
            apk = Path(tmp) / "fixture.apk"
            apk.write_bytes(b"not an APK; SDK output is mocked")
            with patch.dict(P["apk_details"].__globals__,
                            {"sdk_output": lambda sdk, tool, *args: report if tool == "apksigner" else badging}):
                return P["apk_details"](Path(tmp), apk)

    def test_receipt(self):
        receipt = self.details()
        self.assertEqual(receipt["target_sdk"], 35)
        self.assertEqual(receipt["min_sdk"], 26)
        self.assertEqual(receipt["version_code"], 3)
        self.assertEqual(receipt["certificate_sha256"], CERT)
        self.assertEqual(receipt["apk_sha256"], hashlib.sha256(b"not an APK; SDK output is mocked").hexdigest())

    def test_mutation_during_sdk_checks(self):
        for changed_by in ("apksigner", "aapt"):
            with self.subTest(tool=changed_by), tempfile.TemporaryDirectory() as tmp:
                apk = Path(tmp) / "fixture.apk"
                apk.write_bytes(b"original fixture")

                def sdk_output(sdk, tool, *args):
                    if tool == changed_by:
                        apk.write_bytes(b"modified fixture")
                    return REPORT if tool == "apksigner" else BADGING

                with patch.dict(P["apk_details"].__globals__, {"sdk_output": sdk_output}):
                    with self.assertRaisesRegex(ValueError, "APK changed during SDK verification"):
                        P["apk_details"](Path(tmp), apk)

    def test_invalid_manifest(self):
        for bad in (BADGING.replace("'35'", "'34'"), BADGING.replace("targetSdkVersion:'35'\n", ""),
                    BADGING + "targetSdkVersion:'35'\n", BADGING.replace("'26'", "'25'"),
                    BADGING.replace("versionCode='3'", "versionCode='0'"),
                    BADGING.replace("versionCode='3'", "versionCode='2100000001'"),
                    BADGING.replace("org.orion.radar", "another.app"), BADGING + BADGING):
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                self.details(badging=bad)

    def test_invalid_signer_report(self):
        for report in ("", REPORT + REPORT, REPORT.replace(CERT, "not-a-digest")):
            with self.subTest(report=report), self.assertRaises(ValueError):
                self.details(report=report)

    def test_release_policy(self):
        candidate = self.details()
        previous = dict(candidate, version_code=2)
        validate = P["validate_update"]
        validate(None, candidate, CERT, False, 3)
        validate(previous, candidate, CERT, False, 3)
        for old, new, trusted, expected in (
                (None, candidate, None, 3), (None, candidate, OTHER, 3),
                (None, candidate, CERT, 4), (candidate, candidate, CERT, 3),
                (dict(previous, certificate_sha256=OTHER), candidate, CERT, 3),
                (previous, dict(candidate, debug=True), CERT, 3)):
            with self.subTest(old=old, trusted=trusted, expected=expected), self.assertRaises(ValueError):
                validate(old, new, trusted, False, expected)

    def test_debug_fixture_remains_supported(self):
        candidate = self.details(BADGING + "application-debuggable\n")
        P["validate_update"](dict(candidate, version_code=2), candidate, None, True)


if __name__ == "__main__":
    unittest.main()
