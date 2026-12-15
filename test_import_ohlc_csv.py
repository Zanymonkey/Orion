from datetime import date, datetime, timezone
import json
import pathlib
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

from import_ohlc_csv import REPO, convert, write_private_output


class CsvImportTests(unittest.TestCase):
    def setUp(self):
        self.header = "date,open,high,low,close"
        self.rows = [f"2026-01-{i:02},10,12,9,11" for i in range(1, 16)]

    def convert(self, rows, header=None, **extra):
        payload = "\n".join([header or self.header, *rows]).encode()
        return convert(payload, symbol="XPAR:TEST", currency="EUR",
                       source="Fixture synthétique", today=date(2026, 1, 31), **extra)

    def test_reverse_order_and_default_adjusted_flag(self):
        result = self.convert(reversed(self.rows))
        self.assertFalse(result["adjusted"])
        self.assertNotIn("price_basis", result)
        self.assertEqual(result["bars"][0],
                         {"date": "2026-01-01", "open": 10, "high": 12, "low": 9, "close": 11})

    def test_semicolon_bom_and_explicit_adjustment(self):
        result = self.convert([row.replace(",", ";") for row in self.rows],
                              header="\ufeffDATE;OPEN;HIGH;LOW;CLOSE",
                              adjusted=True, delimiter=";")
        self.assertTrue(result["adjusted"])
        self.assertNotIn("price_basis", result)

    def test_explicit_raw_basis_matches_android_contract(self):
        result = self.convert(self.rows, declared_raw=True)
        self.assertIs(result["adjusted"], False)
        self.assertEqual(result["price_basis"], "raw")

    def test_contradictory_basis_refused_by_library(self):
        with self.assertRaises(ValueError):
            self.convert(self.rows, adjusted=True, declared_raw=True)

    def test_malformed_headers(self):
        for header in ("date,open,high,low,close,volume", "date,open,high,low,high"):
            with self.subTest(header=header), self.assertRaises(ValueError):
                self.convert(self.rows, header=header)

    def test_invalid_rows(self):
        for bad in (self.rows[0], "2026-02-01,10,12,9,11", "2026-01-00,10,12,9,11",
                    "2026-01-16,15,12,9,11", "2026-01-16,10,nan,9,11", "2026-01-16,0,12,9,10"):
            with self.subTest(row=bad), self.assertRaises(ValueError):
                self.convert([*self.rows, bad])

    def test_volume_is_optional_and_not_exported(self):
        expected = self.convert(self.rows, declared_raw=True)
        with_volume = self.convert([row + ",1000" for row in self.rows],
                                   header=self.header + ",volume", declared_raw=True)
        self.assertEqual(with_volume, expected)
        semicolon = self.convert([(row + ",").replace(",", ";") for row in self.rows],
                                 header=(self.header + ",VOLUME").replace(",", ";"),
                                 delimiter=";", declared_raw=True)
        self.assertEqual(semicolon, expected)

    def test_volume_column_does_not_relax_ohlc_validation(self):
        valid = [row + ",100" for row in self.rows]
        for bad in ("2026-01-16,15,12,9,11,100", "2026-01-16,10,12,9,11,100,extra",
                    "2026-01-16,10,12,9,11", "2026-01-01,10,12,9,11,100"):
            with self.subTest(row=bad), self.assertRaises(ValueError):
                self.convert([*valid, bad], header=self.header + ",volume")
        with self.assertRaises(ValueError):
            self.convert(valid, header=self.header + ",adjusted_close")

    def test_default_session_date_uses_utc(self):
        payload = "\n".join([self.header, *self.rows, "2026-01-16,10,12,9,11"]).encode()
        with patch("import_ohlc_csv.datetime") as clock:
            clock.now.return_value = datetime(2026, 1, 15, 23, 59, tzinfo=timezone.utc)
            with self.assertRaises(ValueError):
                convert(payload, symbol="XPAR:TEST", currency="EUR", source="Synthetic")
            clock.now.assert_called_once_with(timezone.utc)
            clock.now.return_value = datetime(2026, 1, 16, 0, 0, tzinfo=timezone.utc)
            result = convert(payload, symbol="XPAR:TEST", currency="EUR", source="Synthetic")
            self.assertEqual(result["bars"][-1]["date"], "2026-01-16")

    def test_short_history(self):
        with self.assertRaises(ValueError):
            self.convert(self.rows[:14])


class PrivateOhlcOutputTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.folder = pathlib.Path(self.tmp.name)
        self.target = self.folder / "history.json"
        self.target.write_bytes(b"previous")
        self.csv = ("date,open,high,low,close\n" + "".join(
            f"2000-01-{i:02},10,12,9,11\n" for i in range(1, 16))).encode()

    def run_cli(self, raw, *args):
        return subprocess.run([sys.executable, str(REPO / "import_ohlc_csv.py"),
                               "--symbol", "TEST:FAKE", "--currency", "EUR",
                               "--source", "Synthetic fixture", *args], input=raw,
                              capture_output=True, check=False)

    def test_valid_export_matches_stdout_and_replaces(self):
        standard = self.run_cli(self.csv)
        private = self.run_cli(self.csv, "--output", str(self.target))
        self.assertEqual((standard.returncode, private.returncode), (0, 0))
        self.assertEqual(private.stdout, b"")
        self.assertEqual(self.target.read_bytes(), standard.stdout)
        self.assertEqual(len(json.loads(standard.stdout)["bars"]), 15)
        self.assertEqual(list(self.folder.iterdir()), [self.target])

    def test_volume_export_preserves_output_contract_and_previous_on_bad_row(self):
        standard = self.run_cli(self.csv, "--raw")
        volume = self.csv.replace(b"close\n", b"close,volume\n").replace(b",11\n", b",11,100\n")
        private = self.run_cli(volume, "--raw", "--output", str(self.target))
        self.assertEqual((standard.returncode, private.returncode), (0, 0))
        self.assertEqual(self.target.read_bytes(), standard.stdout)
        bad = volume + b"2000-01-16,10,12,9,11\n"
        failed = self.run_cli(bad, "--raw", "--output", str(self.target))
        self.assertEqual(failed.returncode, 2)
        self.assertEqual(self.target.read_bytes(), standard.stdout)

    def test_raw_export_and_conflicting_flags(self):
        private = self.run_cli(self.csv, "--raw", "--output", str(self.target))
        self.assertEqual(private.returncode, 0)
        before = self.target.read_bytes()
        result = json.loads(before)
        self.assertIs(result["adjusted"], False)
        self.assertEqual(result["price_basis"], "raw")
        conflict = self.run_cli(self.csv, "--raw", "--adjusted", "--output", str(self.target))
        self.assertEqual(conflict.returncode, 2)
        self.assertEqual(self.target.read_bytes(), before)

    def test_invalid_export_preserves_previous(self):
        failed = self.run_cli(b"invalid", "--output", str(self.target))
        self.assertEqual(failed.returncode, 2)
        self.assertEqual(self.target.read_bytes(), b"previous")

    def test_existing_and_dangling_output_symlinks_refused(self):
        for destination in (self.target, self.folder / "absent.json"):
            link = self.folder / "alias.json"
            link.symlink_to(destination)
            try:
                with self.subTest(destination=destination), self.assertRaises(ValueError):
                    write_private_output(link, b"new")
                self.assertTrue(link.is_symlink())
                self.assertEqual(self.target.read_bytes(), b"previous")
                self.assertFalse((self.folder / "absent.json").exists())
            finally:
                link.unlink()

    def test_failed_sync_preserves_previous_and_cleans_temp(self):
        with patch("import_ohlc_csv.os.fsync", side_effect=OSError("test")):
            with self.assertRaises(OSError):
                write_private_output(self.target, b"new")
        self.assertEqual(self.target.read_bytes(), b"previous")
        self.assertEqual(list(self.folder.iterdir()), [self.target])

    def test_directory_destination_refused(self):
        with self.assertRaises(ValueError):
            write_private_output(self.folder, b"new")
        self.assertEqual(self.target.read_bytes(), b"previous")

    def test_failed_replace_preserves_previous_and_cleans_temp(self):
        with patch.object(pathlib.Path, "replace", side_effect=OSError("test")):
            with self.assertRaises(OSError):
                write_private_output(self.target, b"new")
        self.assertEqual(self.target.read_bytes(), b"previous")
        self.assertEqual(list(self.folder.iterdir()), [self.target])

    def test_checkout_and_git_worktree_refused(self):
        with self.assertRaises(ValueError):
            write_private_output(REPO / "private.json", b"new")
        checkout = self.folder / "checkout"
        checkout.mkdir()
        (checkout / ".git").mkdir()
        with self.assertRaises(ValueError):
            write_private_output(checkout / "private.json", b"new")
        self.assertFalse((checkout / "private.json").exists())

    def test_symlink_to_worktree_refused(self):
        checkout = self.folder / "checkout"
        checkout.mkdir()
        (checkout / ".git").write_text("gitdir: synthetic")
        link = self.folder / "linked"
        link.symlink_to(checkout, target_is_directory=True)
        with self.assertRaises(ValueError):
            write_private_output(link / "private.json", b"new")
        self.assertFalse((checkout / "private.json").exists())
