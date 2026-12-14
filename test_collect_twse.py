from datetime import date
import io
import csv
from pathlib import Path
import tempfile
import unittest

from collect_twse import HEADER, archive, parse


def fixture(*rows):
    buf = io.StringIO(newline="")
    writer = csv.writer(buf)
    writer.writerow(HEADER)
    writer.writerows(rows)
    return buf.getvalue().encode("utf-8-sig")


ROW = ("1151214", "00400A", "Synthetic", "1", "1", "10", "12", "9", "11", "1", "1")
TODAY = date(2026, 12, 14)


class TwseTests(unittest.TestCase):
    def test_explicit_session_and_source(self):
        item = parse(fixture(ROW), TODAY)
        self.assertEqual(item["date"], "2026-12-14")
        self.assertFalse(item["adjusted"])
        self.assertEqual(item["rows"][0], dict(symbol="XTAI:00400A", open=10, high=12, low=9, close=11))
        self.assertEqual(len(item["source"]["csv_sha256"]), 64)

    def test_missing_prices_not_zero_or_invented(self):
        blank = ("1151214", "9999", "Synthetic", "0", "0", "", "", "", "", "", "0")
        item = parse(fixture(ROW, blank), TODAY)
        self.assertEqual(item["missing_ohlc"], 1)
        self.assertEqual(len(item["rows"]), 1)

    def test_mixed_date_future_duplicate_and_partial(self):
        for other in (("1151213", "1000", *ROW[2:]), ("1151215", "1000", *ROW[2:]), ROW,
                      (ROW[0], "1001", *ROW[2:5], "", *ROW[6:]), (ROW[0], "1001", *ROW[2:5], "99", *ROW[6:])):
            with self.subTest(other=other), self.assertRaises(ValueError):
                parse(fixture(ROW, other), TODAY)

    def test_html_empty_oversize(self):
        for raw in (b"<html>not CSV</html>", fixture(), b"x" * 2_000_001):
            with self.subTest(size=len(raw)), self.assertRaises(ValueError):
                parse(raw, TODAY)

    def test_idempotent_archive_and_revision_refusal(self):
        item = parse(fixture(ROW), TODAY)
        with tempfile.TemporaryDirectory() as folder:
            self.assertEqual(archive(item, folder), "archived")
            self.assertEqual(archive(item, folder), "already_archived")
            revised = parse(fixture((*ROW[:8], "11.1", *ROW[9:])), TODAY)
            with self.assertRaises(ValueError):
                archive(revised, folder)
            self.assertTrue((Path(folder) / "twse-2026-12-14.json").is_file())
            self.assertEqual(len(list(Path(folder).iterdir())), 1)

    def test_refuses_git_checkout(self):
        with tempfile.TemporaryDirectory() as folder:
            (Path(folder) / ".git").touch()
            with self.assertRaises(ValueError):
                archive(parse(fixture(ROW), TODAY), Path(folder) / "data")
