from datetime import date
import io
import csv
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import json

import collect_twse

from collect_twse import HEADER, archive, parse


def fixture(*rows):
    buf = io.StringIO(newline="")
    writer = csv.writer(buf)
    writer.writerow(HEADER)
    writer.writerows(rows)
    return buf.getvalue().encode("utf-8-sig")


ROW = ("1151214", "2330", "Synthetic", "1", "1", "10", "12", "9", "11", "1", "1")
TODAY = date(2026, 12, 14)


class TwseTests(unittest.TestCase):
    def test_licensed_date_boundary_and_archive_refusal(self):
        for code in ("2330", "2317"):
            with self.subTest(code=code):
                for roc in ("1051230", "1060522"):
                    with self.assertRaisesRegex(ValueError, "couverture autorisée"):
                        parse(fixture((roc, code, *ROW[2:])), TODAY, selected_code=code)
                item = parse(fixture(("1060523", code, *ROW[2:])), TODAY, selected_code=code)
                self.assertEqual(item["date"], "2017-05-23")
                with tempfile.TemporaryDirectory() as folder:
                    for invalid in ("2017-05-22", "../other", "2017-02-30", None):
                        with self.assertRaises(ValueError):
                            archive(dict(item, date=invalid), folder, selected_code=code)
                    self.assertEqual(list(Path(folder).iterdir()), [])
                    self.assertEqual(archive(item, folder, selected_code=code), "archived")

    def test_taipei_day_rollover(self):
        from datetime import datetime, timezone
        with patch("collect_twse.datetime") as clock:
            for hour, minute, expected in ((15, 59, date(2026, 12, 14)),
                                            (16, 0, date(2026, 12, 15))):
                clock.now.return_value = datetime(2026, 12, 14, hour, minute, tzinfo=timezone.utc)
                self.assertEqual(collect_twse.taipei_today(), expected)
                clock.now.assert_called_with(timezone.utc)

    def test_explicit_session_and_source(self):
        item = parse(fixture(ROW), TODAY)
        self.assertEqual(item["date"], "2026-12-14")
        self.assertFalse(item["adjusted"])
        self.assertEqual(item["currency"], "TWD")
        self.assertEqual(item["schema"], "orion.twse.session.v3")
        self.assertEqual(item["rows"][0], dict(symbol="XTAI:2330", open=10, high=12, low=9, close=11, comparison_hint="unflagged_numeric"))
        self.assertEqual(len(item["source"]["csv_sha256"]), 64)

    def test_exchange_marker_is_not_a_zero_change(self):
        for cell, expected in (("X0.00", "not_compared"), ("X0.0000", "not_compared"),
                               ("0.00", "unflagged_numeric"), ("+40.0000", "unflagged_numeric"),
                               ("", "unknown"), ("--", "unknown"), ("X4.0", "unknown")):
            with self.subTest(cell=cell):
                parsed = parse(fixture((*ROW[:9], cell, ROW[10])), TODAY)
                self.assertEqual(parsed["rows"][0]["comparison_hint"], expected)
                self.assertEqual(parsed["rows"][0]["close"], 11)

    def test_missing_price_does_not_invent_a_quote(self):
        blank = ("1151214", "2330", "Synthetic", "0", "0", "", "", "", "", "", "0")
        with self.assertRaisesRegex(ValueError, "sans cotation exploitable"):
            parse(fixture(blank), TODAY)

    def test_skips_all_unverified_currencies(self):
        foreign = (ROW[0], "00636K", *ROW[2:])
        unknown_numeric = (ROW[0], "9999", *ROW[2:])
        item = parse(fixture(ROW, foreign, unknown_numeric), TODAY)
        self.assertEqual(item["unverified_currency"], 2)
        self.assertEqual(item["missing_ohlc"], 0)
        self.assertEqual([x["symbol"] for x in item["rows"]], ["XTAI:2330"])
        with self.assertRaisesRegex(ValueError, "sans cotation exploitable"):
            parse(fixture(foreign, unknown_numeric), TODAY)

    def test_mixed_date_future_duplicate_and_partial(self):
        for other in (("1151213", "1000", *ROW[2:]), ("1151215", "1000", *ROW[2:]), ROW):
            with self.subTest(other=other), self.assertRaises(ValueError):
                parse(fixture(ROW, other), TODAY)

    def test_malformed_verified_quote(self):
        for opening in ("", "99"):
            with self.subTest(opening=opening), self.assertRaises(ValueError):
                parse(fixture((*ROW[:5], opening, *ROW[6:])), TODAY)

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
            self.assertTrue((Path(folder) / "twse-v3-2026-12-14.json").is_file())
            self.assertEqual(len(list(Path(folder).iterdir())), 1)

    def test_legacy_archive_kept_separate(self):
        with tempfile.TemporaryDirectory() as folder:
            legacy = Path(folder) / "twse-2026-12-14.json"
            legacy.write_text("legacy", encoding="utf-8")
            self.assertEqual(archive(parse(fixture(ROW), TODAY), folder), "archived")
            self.assertEqual(legacy.read_text(encoding="utf-8"), "legacy")
            prior = Path(folder) / "twse-v2-2026-12-14.json"
            prior.write_text("version 2", encoding="utf-8")
            self.assertEqual(archive(parse(fixture(ROW), TODAY), folder), "already_archived")
            self.assertEqual(prior.read_text(encoding="utf-8"), "version 2")

    def test_refuses_git_checkout(self):
        with tempfile.TemporaryDirectory() as folder:
            (Path(folder) / ".git").touch()
            with self.assertRaises(ValueError):
                archive(parse(fixture(ROW), TODAY), Path(folder) / "data")

    def test_refuses_unsafe_archive_paths_before_network(self):
        item = parse(fixture(ROW), TODAY)
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            real = root / "real"
            real.mkdir()
            link = root / "link"
            link.symlink_to(real, target_is_directory=True)
            plain = root / "file"
            plain.write_text("unchanged")
            checkout = root / "checkout"
            checkout.mkdir()
            git = root / "git"
            git.mkdir()
            (git / ".git").mkdir()
            unsafe = (link, plain, plain / "child", checkout / "archive", git / "archive")
            with patch("collect_twse.REPO", checkout), patch("collect_twse.fetch") as fetch:
                for destination in unsafe:
                    with self.subTest(destination=destination):
                        with self.assertRaises((ValueError, OSError)):
                            archive(item, destination)
                        with self.assertRaises((ValueError, OSError)):
                            collect_twse.collect_pilots(destination, TODAY)
                        for selection in ([], ["--all-pilots"]):
                            with patch("sys.argv", ["collect", "--archive-dir", str(destination), *selection]):
                                with self.assertRaises(SystemExit) as exc:
                                    collect_twse.main()
                                self.assertEqual(exc.exception.code, 2)
                fetch.assert_not_called()
            self.assertEqual(list(real.iterdir()), [])
            self.assertEqual(plain.read_text(), "unchanged")
            self.assertFalse((checkout / "archive").exists())
            self.assertFalse((git / "archive").exists())

    def test_non_regular_archive_is_refused_without_reading(self):
        item = parse(fixture(ROW), TODAY)
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "twse-v3-2026-12-14.json"
            path.mkdir()
            with self.assertRaises(ValueError):
                archive(item, folder)
            self.assertTrue(path.is_dir())
            self.assertEqual(list(Path(folder).iterdir()), [path])


class BatchTests(unittest.TestCase):
    HON = (ROW[0], "2317", "Synthetic", "1", "1", "20", "22", "19", "21", "1", "1")

    def test_single_fetch_distinct_archives_and_replay(self):
        raw = fixture(ROW, self.HON)
        with tempfile.TemporaryDirectory() as folder, patch("collect_twse.fetch", return_value=raw) as fetch:
            results = collect_twse.collect_pilots(folder, TODAY)
            fetch.assert_called_once_with()
            self.assertEqual({x["code"]: x["status"] for x in results},
                             {"2317": "archived", "2330": "archived"})
            paths = sorted(Path(folder).glob("*.json"))
            self.assertEqual(len(paths), 2)
            items = [json.loads(p.read_text()) for p in paths]
            self.assertEqual({x["rows"][0]["symbol"]: x["rows"][0]["close"] for x in items},
                             {"XTAI:2317": 21, "XTAI:2330": 11})
            self.assertEqual(items[0]["source"]["csv_sha256"], items[1]["source"]["csv_sha256"])
            self.assertTrue(all(x["adjusted"] is False for x in items))
            before = [p.read_bytes() for p in paths]
            replay = collect_twse.collect_pilots(folder, TODAY)
            self.assertTrue(all(x["status"] == "already_archived" for x in replay))
            self.assertEqual([p.read_bytes() for p in paths], before)
            self.assertEqual(fetch.call_count, 2)

    def test_missing_or_invalid_pilot_is_isolated(self):
        for raw in (fixture(ROW), fixture(ROW, (*self.HON[:5], "bad", *self.HON[6:]))):
            with self.subTest(raw=raw), tempfile.TemporaryDirectory() as folder, patch("collect_twse.fetch", return_value=raw) as fetch:
                results = collect_twse.collect_pilots(folder, TODAY)
                fetch.assert_called_once_with()
                self.assertEqual({x["code"]: x["status"] for x in results},
                                 {"2317": "refused", "2330": "archived"})
                self.assertEqual([p.name for p in Path(folder).iterdir()], ["twse-v3-2026-12-14.json"])

    def test_common_invalid_response_refuses_both(self):
        for raw in (fixture(ROW, ROW, self.HON), b"not csv", fixture(ROW, ("1151213", *self.HON[1:]))):
            with self.subTest(raw=raw), tempfile.TemporaryDirectory() as folder, patch("collect_twse.fetch", return_value=raw) as fetch:
                results = collect_twse.collect_pilots(folder, TODAY)
                fetch.assert_called_once_with()
                self.assertTrue(all(x["status"] == "refused" for x in results))
                self.assertEqual(list(Path(folder).iterdir()), [])

    def test_conflict_preserves_existing_and_other_pilot(self):
        with tempfile.TemporaryDirectory() as folder, patch("collect_twse.fetch", return_value=fixture(ROW, self.HON)):
            existing = Path(folder) / "twse-2317-v3-2026-12-14.json"
            existing.write_text("previous")
            results = collect_twse.collect_pilots(folder, TODAY)
            self.assertEqual({x["code"]: x["status"] for x in results},
                             {"2317": "refused", "2330": "archived"})
            self.assertEqual(existing.read_text(), "previous")

    def test_cli_partial_nonzero_and_options_exclusive(self):
        with tempfile.TemporaryDirectory() as folder, patch("collect_twse.fetch", return_value=fixture(ROW)) as fetch, patch("collect_twse.datetime") as clock:
            from datetime import datetime, timezone
            clock.now.return_value = datetime(2026, 12, 14, 12, tzinfo=timezone.utc)
            output = io.StringIO()
            with patch("sys.argv", ["collect", "--archive-dir", folder, "--all-pilots"]), patch("sys.stdout", output):
                with self.assertRaises(SystemExit) as exc:
                    collect_twse.main()
                self.assertEqual(exc.exception.code, 2)
            self.assertEqual(json.loads(output.getvalue())["status"], "partial")
            fetch.assert_called_once_with()
            for code in ("2330", "2317"):
                for options in (["--all-pilots", "--code", code], ["--code", code, "--all-pilots"]):
                    with self.subTest(options=options), patch("sys.argv", ["collect", "--archive-dir", folder, *options]), patch("sys.stderr", io.StringIO()) as error, patch("sys.stdout", io.StringIO()) as invalid_output:
                        with self.assertRaises(SystemExit) as exc:
                            collect_twse.main()
                        self.assertEqual(exc.exception.code, 2)
                        self.assertIn("not allowed with argument", error.getvalue())
                        self.assertEqual(invalid_output.getvalue(), "")
                    fetch.assert_called_once_with()

    def test_cli_default_and_explicit_single_pilot(self):
        from datetime import datetime, timezone
        for options, code in (([], "2330"), (["--code", "2330"], "2330"), (["--code", "2317"], "2317")):
            with self.subTest(options=options), tempfile.TemporaryDirectory() as folder, patch("collect_twse.fetch", return_value=fixture(ROW, self.HON)) as fetch, patch("collect_twse.datetime") as clock:
                clock.now.return_value = datetime(2026, 12, 14, 12, tzinfo=timezone.utc)
                with patch("sys.argv", ["collect", "--archive-dir", folder, *options]), patch("sys.stdout", io.StringIO()) as output:
                    collect_twse.main()
                self.assertEqual(json.loads(output.getvalue())["status"], "archived")
                fetch.assert_called_once_with()
                paths = list(Path(folder).glob("*.json"))
                self.assertEqual(len(paths), 1)
                self.assertEqual(json.loads(paths[0].read_text())["rows"][0]["symbol"], f"XTAI:{code}")

    def test_group_control_report_has_only_metadata_and_correct_exit(self):
        from datetime import datetime, timezone
        for raw, expected, valid in ((fixture(ROW, self.HON), "ok", {"2317", "2330"}),
                                     (fixture(ROW), "partial", {"2330"}),
                                     (fixture(), "refused", set())):
            with self.subTest(status=expected), tempfile.TemporaryDirectory() as folder, patch("collect_twse.fetch", return_value=raw) as fetch, patch("collect_twse.datetime") as clock:
                clock.now.return_value = datetime(2026, 12, 14, 12, tzinfo=timezone.utc)
                output = io.StringIO()
                with patch("sys.argv", ["collect", "--archive-dir", folder, "--all-pilots"]), patch("sys.stdout", output):
                    if expected == "ok":
                        collect_twse.main()
                    else:
                        with self.assertRaises(SystemExit) as exc:
                            collect_twse.main()
                        self.assertEqual(exc.exception.code, 2)
                fetch.assert_called_once_with()
                report = json.loads(output.getvalue())
                self.assertEqual(set(report), {"status", "pilots"})
                self.assertEqual(report["status"], expected)
                self.assertEqual([x["code"] for x in report["pilots"]], ["2317", "2330"])
                for item in report["pilots"]:
                    if item["code"] in valid:
                        self.assertEqual(set(item), {"code", "status", "date", "session_age_days", "session_status", "csv_sha256"})
                        self.assertEqual(item["status"], "archived")
                        self.assertEqual(item["date"], "2026-12-14")
                        self.assertEqual(item["session_age_days"], 0)
                        self.assertEqual(item["session_status"], "same_day")
                        self.assertEqual(item["csv_sha256"], collect_twse.sha256(raw).hexdigest())
                    else:
                        self.assertEqual(set(item), {"code", "status", "error_type"})
                        self.assertEqual(item["status"], "refused")
                self.assertEqual(len(list(Path(folder).glob("*.json"))), len(valid))
