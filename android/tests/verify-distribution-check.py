"""Synthetic orchestration checks; real SDK verification is separate in CI."""
import hashlib
from pathlib import Path
import runpy
import subprocess
import tempfile
import unittest
from unittest.mock import patch

P = runpy.run_path(str(Path(__file__).resolve().parents[1] / "verify-distribution.py"))
PREPARED = hashlib.sha256(b"prepared fixture").hexdigest()
SIGNED = hashlib.sha256(b"signed fixture").hexdigest()
CERT = "c" * 64


class DistributionCheck(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.unsigned = self.root / "unsigned.apk"
        self.signed = self.root / "signed.apk"
        self.previous = self.root / "previous.apk"
        self.unsigned.write_bytes(b"prepared fixture")
        self.signed.write_bytes(b"signed fixture")
        self.previous.touch()
        self.previous_digest = hashlib.sha256(b"").hexdigest()
        # Only the synthetic preview fingerprint is substituted; the real pin is unchanged.
        fixture_pin = patch.dict(P["PREVIEW_7D9913B"], {"apk_sha256": self.previous_digest})
        fixture_pin.start()
        self.addCleanup(fixture_pin.stop)
        self.signature = {"candidate": {"apk_sha256": SIGNED, "version_code": 6,
                                        "certificate_sha256": CERT, "debug": False,
                                        "package": "org.orion.radar"}, "previous": None}
        self.payload = {"status": "zip_payload_matches", "unsigned_sha256": PREPARED,
                        "signed_sha256": SIGNED}

    def verify(self, previous=None, prepared=PREPARED, version=6, legacy=None):
        with patch.object(subprocess, "run") as sdk, patch.dict(P["verify"].__globals__) as env:
            with patch.dict(env, {"run_json": unittest.mock.Mock(side_effect=[self.signature, self.payload])}):
                result = P["verify"](self.root, self.unsigned, self.signed, prepared, CERT, version, previous, legacy)
                self.assertEqual(sdk.call_args.args[0][1:5], ["-c", "-P", "16", "4"])
                command = env["run_json"].call_args_list[0].args
                self.assertEqual("--previous" in command, previous is not None)
                if previous is not None:
                    self.assertIn(previous, command)
                return result

    def test_retired_candidates_rejected_even_when_receipt_matches(self):
        for code in (1, 2, 3, 4, 5):
            self.signature["candidate"]["version_code"] = code
            with self.subTest(code=code), self.assertRaisesRegex(ValueError, "Invalid expected version"):
                self.verify(version=code)

    def test_first_release_and_update(self):
        self.assertEqual(self.verify()["status"], "distribution_checks_passed")
        self.signature["previous"] = self.previous_receipt()
        self.assertTrue(self.verify(self.previous)["alignment_verified"])

    def previous_receipt(self):
        return dict(self.signature["candidate"], apk_sha256=self.previous_digest, version_code=2)

    def test_previous_receipt_must_match_requested_file(self):
        for receipt in (None, dict(self.previous_receipt(), apk_sha256="d" * 64)):
            with self.subTest(receipt=receipt):
                self.signature["previous"] = receipt
                with self.assertRaises(ValueError):
                    self.verify(self.previous)
        self.signature["previous"] = self.previous_receipt()
        with self.assertRaises(ValueError):
            self.verify()

    def test_previous_change_during_verification_is_refused(self):
        for phase in ("alignment", "payload"):
            with self.subTest(phase=phase):
                self.previous.write_bytes(b"")
                self.signature["previous"] = self.previous_receipt()

                def align(*args, **kwargs):
                    if phase == "alignment":
                        self.previous.write_bytes(b"replacement previous")
                        self.signature["previous"]["apk_sha256"] = hashlib.sha256(
                            self.previous.read_bytes()).hexdigest()

                def receipt(*args):
                    if str(args[0]).endswith("verify-release-payload.py"):
                        if phase == "payload":
                            self.previous.write_bytes(b"replacement previous")
                        return self.payload
                    return self.signature

                with patch.object(subprocess, "run", side_effect=align), patch.dict(
                        P["verify"].__globals__, {"run_json": receipt}):
                    with self.assertRaises(ValueError):
                        P["verify"](self.root, self.unsigned, self.signed, PREPARED, CERT, 6,
                                    previous=self.previous)

    def test_preview_change_after_receipt_is_refused(self):
        def preview(*args):
            self.previous.write_bytes(b"replacement preview")
            return P["PREVIEW_7D9913B"]

        with patch.dict(P["verify"].__globals__, {"verified_preview": preview}):
            with self.assertRaises(ValueError):
                self.verify(legacy=self.previous)


    def test_wrong_preparation_digest(self):
        with self.assertRaises(ValueError):
            self.verify(prepared="d" * 64)

    def test_mismatched_signed_digest(self):
        self.payload["signed_sha256"] = "d" * 64
        with self.assertRaises(ValueError):
            self.verify()

    def test_wrong_version_or_debug(self):
        with self.assertRaises(ValueError):
            self.verify(version=7)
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
                            P["PREVIEW_7D9913B"]["certificate_sha256"], 6)
            sdk.assert_not_called()

    def test_previous_release_and_preview_modes_cannot_mix(self):
        with self.assertRaisesRegex(ValueError, "either"):
            self.verify(previous=self.previous, legacy=self.previous)

    def test_signed_change_after_alignment_is_refused(self):
        def align(*args, **kwargs):
            self.signed.write_bytes(b"replacement signed fixture")
            digest = hashlib.sha256(self.signed.read_bytes()).hexdigest()
            self.signature["candidate"]["apk_sha256"] = digest
            self.payload["signed_sha256"] = digest

        with patch.object(subprocess, "run", side_effect=align), patch.dict(
                P["verify"].__globals__, {"run_json": unittest.mock.Mock(
                    side_effect=[self.signature, self.payload])}):
            # Both later receipts agree, but not with the APK checked for alignment.
            with self.assertRaises(ValueError):
                P["verify"](self.root, self.unsigned, self.signed, PREPARED, CERT, 6)

    def test_change_after_payload_receipt_is_refused(self):
        for path, contents in ((self.unsigned, b"prepared fixture"),
                               (self.signed, b"signed fixture")):
            with self.subTest(path=path):
                def receipt(*args):
                    if str(args[0]).endswith("verify-release-payload.py"):
                        path.write_bytes(b"replacement fixture")
                        return self.payload
                    return self.signature

                try:
                    with patch.object(subprocess, "run"), patch.dict(
                            P["verify"].__globals__, {"run_json": receipt}):
                        with self.assertRaises(ValueError):
                            P["verify"](self.root, self.unsigned, self.signed, PREPARED, CERT, 6)
                finally:
                    path.write_bytes(contents)

    def test_alignment_failure_stops_checks(self):
        with patch.object(subprocess, "run", side_effect=subprocess.CalledProcessError(1, "zipalign")):
            with self.assertRaises(subprocess.CalledProcessError):
                P["verify"](self.root, self.unsigned, self.signed, PREPARED, CERT, 6)


if __name__ == "__main__":
    unittest.main()
