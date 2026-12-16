"""Synthetic orchestration checks; real SDK verification is separate in CI."""
from pathlib import Path
import runpy
import subprocess
import tempfile
import unittest
from unittest.mock import patch

P = runpy.run_path(str(Path(__file__).resolve().parents[1] / "verify-distribution.py"))
PREPARED, SIGNED, CERT = "a" * 64, "b" * 64, "c" * 64


class DistributionCheck(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.unsigned = self.root / "unsigned.apk"
        self.signed = self.root / "signed.apk"
        self.previous = self.root / "previous.apk"
        for path in (self.unsigned, self.signed, self.previous):
            path.touch()
        self.signature = {"candidate": {"apk_sha256": SIGNED, "version_code": 3,
                                        "certificate_sha256": CERT, "debug": False,
                                        "package": "org.orion.radar"}, "previous": None}
        self.payload = {"status": "zip_payload_matches", "unsigned_sha256": PREPARED,
                        "signed_sha256": SIGNED}

    def verify(self, previous=None, prepared=PREPARED, version=3, legacy=None):
        with patch.object(subprocess, "run") as sdk, patch.dict(P["verify"].__globals__) as env:
            with patch.dict(env, {"run_json": unittest.mock.Mock(side_effect=[self.signature, self.payload])}):
                result = P["verify"](self.root, self.unsigned, self.signed, prepared, CERT, version, previous, legacy)
                self.assertEqual(sdk.call_args.args[0][1:5], ["-c", "-P", "16", "4"])
                command = env["run_json"].call_args_list[0].args
                self.assertEqual("--previous" in command, previous is not None)
                if previous is not None:
                    self.assertIn(previous, command)
                return result

    def test_first_release_and_update(self):
        self.assertEqual(self.verify()["status"], "distribution_checks_passed")
        self.assertTrue(self.verify(self.previous)["alignment_verified"])

    def test_wrong_preparation_digest(self):
        with self.assertRaises(ValueError):
            self.verify(prepared="d" * 64)

    def test_mismatched_signed_digest(self):
        self.payload["signed_sha256"] = "d" * 64
        with self.assertRaises(ValueError):
            self.verify()

    def test_wrong_version_or_debug(self):
        with self.assertRaises(ValueError):
            self.verify(version=4)
        self.signature["candidate"]["debug"] = True
        with self.assertRaises(ValueError):
            self.verify()

    def test_exact_preview_warns_without_weakening_candidate_checks(self):
        preview = P["PREVIEW_7D9913B"]
        check = P["verified_preview"]
        with patch.dict(check.__globals__, {"runpy": unittest.mock.Mock()}):
            check.__globals__["runpy"].run_path.return_value = {"apk_details": unittest.mock.Mock(return_value=preview)}
            result = self.verify(legacy=self.previous)
            self.assertEqual(result["status"], "distribution_checks_passed_preview_update_not_supported")
            self.assertFalse(result["legacy_preview"]["apk_update_supported"])
            self.assertFalse(result["legacy_preview"]["encrypted_positions_export"])
            self.assertTrue(result["legacy_preview"]["preserve_existing_installation"])
            self.assertEqual(result["signature"]["candidate"]["certificate_sha256"], CERT)
            self.assertNotEqual(result["legacy_preview"]["certificate_sha256"], CERT)

    def test_wrong_preview_is_not_treated_as_known(self):
        preview = {**P["PREVIEW_7D9913B"], "apk_sha256": "e" * 64}
        check = P["verified_preview"]
        with patch.dict(check.__globals__, {"runpy": unittest.mock.Mock()}):
            check.__globals__["runpy"].run_path.return_value = {"apk_details": unittest.mock.Mock(return_value=preview)}
            with self.assertRaisesRegex(ValueError, "pinned APK"):
                self.verify(legacy=self.previous)

    def test_debug_certificate_refused_before_sdk_calls(self):
        with patch.object(subprocess, "run") as sdk:
            with self.assertRaisesRegex(ValueError, "debug certificate"):
                P["verify"](self.root, self.unsigned, self.signed, PREPARED,
                            P["PREVIEW_7D9913B"]["certificate_sha256"], 3)
            sdk.assert_not_called()

    def test_previous_release_and_preview_modes_cannot_mix(self):
        with self.assertRaisesRegex(ValueError, "either"):
            self.verify(previous=self.previous, legacy=self.previous)

    def test_alignment_failure_stops_checks(self):
        with patch.object(subprocess, "run", side_effect=subprocess.CalledProcessError(1, "zipalign")):
            with self.assertRaises(subprocess.CalledProcessError):
                P["verify"](self.root, self.unsigned, self.signed, PREPARED, CERT, 3)


if __name__ == "__main__":
    unittest.main()
