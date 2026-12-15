"""Synthetic ZIP fixtures only; no signing key or device required."""
from pathlib import Path
import runpy
import tempfile
import unittest
import warnings
import zipfile
from unittest.mock import patch

P = runpy.run_path(str(Path(__file__).resolve().parents[1] / "verify-release-payload.py"))
BASE = [("AndroidManifest.xml", b"fixture"), ("classes.dex", b"code"),
        ("META-INF/notice.txt", b"notice")]


class ReleasePayloadCheck(unittest.TestCase):
    def test_allowed_signature_additions(self):
        with tempfile.TemporaryDirectory() as tmp:
            a, b = Path(tmp) / "a.apk", Path(tmp) / "b.apk"
            self.write(a, BASE)
            for extra in ([], [("META-INF/ORION.SF", b"s"), ("META-INF/ORION.RSA", b"r"),
                                ("META-INF/MANIFEST.MF", b"m")]):
                self.write(b, list(reversed(BASE)) + extra)
                report = P["compare"](a, b)
                self.assertEqual(report["entries_checked"], 3)
                self.assertEqual(report["v1_entries_added"], len(extra))
                self.assertNotEqual(report["unsigned_sha256"], report["signed_sha256"])

    def test_reject_modified_payload(self):
        with tempfile.TemporaryDirectory() as tmp:
            a, b = Path(tmp) / "a.apk", Path(tmp) / "b.apk"
            self.write(a, BASE)
            for entries in (BASE[:-1], BASE[:1] + [("classes.dex", b"evil")] + BASE[2:],
                            BASE + [("assets/extra", b"x")], BASE + [("META-INF/sub/X.SF", b"x")],
                            BASE[:2] + [("META-INF/notice.txt", b"changed")]):
                self.write(b, entries)
                with self.assertRaises(ValueError):
                    P["compare"](a, b)
            self.write(b, BASE, zipfile.ZIP_DEFLATED)
            with self.assertRaises(ValueError):
                P["compare"](a, b)

    def test_ambiguous_archives(self):
        with tempfile.TemporaryDirectory() as tmp:
            a, b = Path(tmp) / "a.apk", Path(tmp) / "b.apk"
            self.write(a, BASE)
            for entries in (BASE + [BASE[0]], BASE + [("../bad", b"x")], BASE[1:]):
                with warnings.catch_warnings():
                    warnings.simplefilter("ignore", UserWarning)
                    self.write(b, entries)
                with self.assertRaises(ValueError):
                    P["compare"](a, b)
            with self.assertRaises(ValueError):
                P["compare"](a, a)
            b.write_bytes(b"not a zip")
            with self.assertRaises(zipfile.BadZipFile):
                P["compare"](a, b)

    def test_hardlink_is_not_a_distinct_apk(self):
        with tempfile.TemporaryDirectory() as tmp:
            a, b = Path(tmp) / "a.apk", Path(tmp) / "b.apk"
            self.write(a, BASE)
            b.hardlink_to(a)
            with self.assertRaises(ValueError):
                P["compare"](a, b)

    def test_change_during_inventory_is_refused(self):
        for changed in ("a.apk", "b.apk"):
            with self.subTest(changed=changed), tempfile.TemporaryDirectory() as tmp:
                a, b = Path(tmp) / "a.apk", Path(tmp) / "b.apk"
                self.write(a, BASE)
                self.write(b, BASE + [("META-INF/ORION.SF", b"s")])
                original = P["inventory"]

                def replace_after_read(path):
                    result = original(path)
                    if path.name == changed:
                        self.write(path, BASE[:1] + [("classes.dex", b"changed")] + BASE[2:])
                    return result

                with patch.dict(P["compare"].__globals__, {"inventory": replace_after_read}):
                    with self.assertRaises(ValueError):
                        P["compare"](a, b)

    @staticmethod
    def write(path, entries, compression=zipfile.ZIP_STORED):
        with zipfile.ZipFile(path, "w", compression=compression) as archive:
            for name, data in entries:
                archive.writestr(name, data)


if __name__ == "__main__":
    unittest.main()
