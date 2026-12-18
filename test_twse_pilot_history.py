"""Synthetic end-to-end checks for explicitly selected TWSE archives."""
import csv
from datetime import date, timedelta
import io
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import collect_twse
import export_twse_history

TODAY = date(2026, 12, 14)


def fixture(day, *codes):
    roc = f"{day.year - 1911:03d}{day.month:02d}{day.day:02d}"
    buf = io.StringIO(newline="")
    writer = csv.writer(buf)
    writer.writerow(collect_twse.HEADER)
    for code in codes:
        close = "11" if code == "2330" else "21"
        writer.writerow((roc, code, "Synthetic", "1", "1", close, close, close,
                         close, "X0.00", "1"))
    return buf.getvalue().encode("utf-8-sig")


class PilotHistoryTests(unittest.TestCase):
    def test_select_hon_hai_without_changing_default(self):
        raw = fixture(TODAY, "2330", "2317", "9999")
        default = collect_twse.parse(raw, TODAY)
        self.assertEqual(default["rows"][0]["symbol"], "XTAI:2330")
        self.assertEqual(default["unverified_currency"], 2)
        selected = collect_twse.parse(raw, TODAY, selected_code="2317")
        self.assertEqual([row["symbol"] for row in selected["rows"]], ["XTAI:2317"])
        self.assertEqual(selected["rows"][0]["close"], 21)
        self.assertEqual(selected["source"]["csv_sha256"], default["source"]["csv_sha256"])
        self.assertEqual(selected["rows"][0]["comparison_hint"], "not_compared")

    def test_missing_selected_code_never_substituted(self):
        with self.assertRaises(ValueError):
            collect_twse.parse(fixture(TODAY, "2330"), TODAY, selected_code="2317")
        with self.assertRaises(ValueError):
            collect_twse.parse(fixture(TODAY, "9999"), TODAY, selected_code="9999")

    def test_independent_archives_and_exports(self):
        with tempfile.TemporaryDirectory() as folder:
            for i in range(15):
                day = TODAY - timedelta(days=i * 2)
                raw = fixture(day, "2330", "2317")
                for code in ("2330", "2317"):
                    item = collect_twse.parse(raw, TODAY, selected_code=code)
                    self.assertEqual(collect_twse.archive(item, folder, selected_code=code), "archived")
                    self.assertEqual(collect_twse.archive(item, folder, selected_code=code), "already_archived")
            self.assertEqual(len(list(Path(folder).iterdir())), 30)
            for code, close in (("2330", 11), ("2317", 21)):
                data = export_twse_history.history(folder, TODAY, selected_code=code)
                self.assertEqual(data["symbol"], "XTAI:" + code)
                self.assertEqual(data["currency"], "TWD")
                self.assertEqual(len(data["bars"]), 15)
                self.assertEqual(data["bars"][-1]["close"], close)
                self.assertFalse(data["adjusted"])
                self.assertNotIn("price_basis", data)
            self.assertTrue((Path(folder) / f"twse-v3-{TODAY}.json").is_file())
            self.assertTrue((Path(folder) / f"twse-2317-v3-{TODAY}.json").is_file())

    def test_explicit_mediatek_history_preserves_default_pilots(self):
        with tempfile.TemporaryDirectory() as folder:
            for i in range(15):
                day = TODAY - timedelta(days=i * 2)
                raw = fixture(day, "2330", "2317", "2454", "9999")
                item = collect_twse.parse(raw, TODAY, selected_code="2454")
                self.assertEqual(item["currency"], "TWD")
                self.assertEqual(item["rows"][0]["symbol"], "XTAI:2454")
                self.assertEqual(collect_twse.archive(item, folder, selected_code="2454"), "archived")
                self.assertEqual(collect_twse.archive(item, folder, selected_code="2454"), "already_archived")
            data = export_twse_history.history(folder, TODAY, selected_code="2454")
            self.assertEqual(data["symbol"], "XTAI:2454")
            self.assertEqual(data["currency"], "TWD")
            self.assertFalse(data["adjusted"])
            self.assertNotIn("price_basis", data)
            self.assertEqual(len(data["bars"]), 15)
            self.assertEqual(len(list(Path(folder).glob("twse-2454-v3-*.json"))), 15)
            with self.assertRaises(ValueError):
                collect_twse.parse(fixture(TODAY, "2330"), TODAY, selected_code="2454")
            with self.assertRaises(ValueError):
                collect_twse.parse(raw, TODAY, selected_code="9999")
            with patch("collect_twse.fetch", return_value=fixture(TODAY, "2330", "2317", "2454")) as fetch:
                result = collect_twse.collect_pilots(folder, TODAY)
                self.assertEqual([x["code"] for x in result], ["2317", "2330"])
                fetch.assert_called_once_with()

    def test_mediatek_explicit_cli_and_inspection(self):
        with tempfile.TemporaryDirectory() as folder:
            with patch("collect_twse.taipei_today", return_value=TODAY), \
                    patch("sys.argv", ["collect", "--archive-dir", folder, "--code", "2454"]), \
                    patch("collect_twse.fetch", return_value=fixture(TODAY, "2454")) as fetch:
                collect_twse.main()
                fetch.assert_called_once_with()
            result = export_twse_history.inspect_archives(folder, TODAY, ["2454"])
            self.assertEqual(result[0]["status"], "insufficient")
            self.assertEqual(result[0]["sessions_missing"], 14)

    def test_mislabeled_archive_refused(self):
        with tempfile.TemporaryDirectory() as folder:
            item = collect_twse.parse(fixture(TODAY, "2330"), TODAY)
            with self.assertRaises(ValueError):
                collect_twse.archive(item, folder, selected_code="2317")
            path = Path(folder) / f"twse-2317-v3-{TODAY}.json"
            path.write_text(json.dumps(item))
            with self.assertRaisesRegex(ValueError, "Titre"):
                export_twse_history.history(folder, TODAY, selected_code="2317")

    def test_cli_single_fetch_and_reserved_output(self):
        with tempfile.TemporaryDirectory() as folder:
            with patch("sys.argv", ["collect", "--archive-dir", folder, "--code", "2317"]), \
                    patch("collect_twse.fetch", return_value=fixture(TODAY, "2317")) as fetch:
                collect_twse.main()
                fetch.assert_called_once_with()
            self.assertTrue((Path(folder) / f"twse-2317-v3-{TODAY}.json").is_file())
            output = Path(folder).parent / "twse-2317-v3-reserved.json"
            with patch("sys.argv", ["export", "--archive-dir", folder, "--code", "2317",
                                    "--output", str(output)]), \
                    patch("export_twse_history.history") as history:
                with self.assertRaises(SystemExit) as exc:
                    export_twse_history.main()
                self.assertEqual(exc.exception.code, 2)
                history.assert_not_called()


if __name__ == "__main__":
    unittest.main()
