from datetime import date, timedelta
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

from export_twse_history import history, main

TODAY = date(2026, 12, 15)


class HistoryTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.folder = Path(self.tmp.name) / "archives"
        self.folder.mkdir()
        for n in reversed(range(15)):
            day = (TODAY - timedelta(days=2 * n)).isoformat()
            obj = dict(schema="orion.twse.session.v3", date=day, currency="TWD", adjusted=False,
                       source=dict(dataset="https://data.gov.tw/en/datasets/11549",
                                   csv="https://www.twse.com.tw/exchangeReport/STOCK_DAY_ALL?response=open_data",
                                   license="Open Government Data License, version 1.0", csv_sha256="a" * 64),
                       rows=[dict(symbol="XTAI:2330", open=10, high=12, low=9, close=11,
                                  comparison_hint="not_compared")])
            (self.folder / f"twse-v3-{day}.json").write_text(json.dumps(obj), encoding="utf-8")
        self.last = self.folder / f"twse-v3-{TODAY}.json"
        self.clock = patch("export_twse_history.taipei_today", return_value=TODAY)
        self.clock.start()
        self.addCleanup(self.clock.stop)

    def test_licensed_boundary_in_imported_archives(self):
        original = json.loads(self.last.read_text())
        self.last.unlink()
        for day in ("2017-05-22", "2017-05-23"):
            path = self.folder / f"twse-v3-{day}.json"
            path.write_text(json.dumps(dict(original, date=day)), encoding="utf-8")
            if day.endswith("22"):
                with self.assertRaises(ValueError):
                    history(self.folder, TODAY)
                path.unlink()
            else:
                self.assertEqual(history(self.folder, TODAY)["bars"][0]["date"], day)

    def test_cli_uses_taipei_date_for_both_pilots(self):
        for code in ("2330", "2317"):
            output = self.folder.parent / f"history-{code}.json"
            with patch("export_twse_history.history", return_value={"bars": []}) as convert:
                with patch("sys.argv", ["export", "--archive-dir", str(self.folder),
                                        "--output", str(output), "--code", code]):
                    main()
                convert.assert_called_once_with(self.folder.resolve(), TODAY, selected_code=code)

    def test_sorted_read_only_contract_and_gaps(self):
        data = history(self.folder, TODAY)
        self.assertEqual(len(data["bars"]), 15)
        self.assertEqual(data["bars"][-1]["date"], str(TODAY))
        self.assertEqual(data["bars"][0]["date"], str(TODAY - timedelta(days=28)))
        self.assertFalse(data["adjusted"])
        self.assertNotIn("price_basis", data)
        self.assertEqual(data["bars"][-1]["comparison_hint"], "not_compared")
        self.assertEqual(data["bars"][-1]["csv_sha256"], "a" * 64)

    def test_invalid_archive_fails_entire_export(self):
        original = self.last.read_text()
        for key, value in (("adjusted", True), ("currency", "USD"), ("schema", "orion.twse.session.v2"),
                           ("date", "2026-12-16"), ("rows", []), ("source", {})):
            obj = json.loads(original)
            obj[key] = value
            self.last.write_text(json.dumps(obj))
            with self.subTest(key=key), self.assertRaises(ValueError):
                history(self.folder, TODAY)

    def test_wrong_symbol_and_bad_prices(self):
        original = self.last.read_text()
        for key, value in (("symbol", "XTAI:9999"), ("close", True), ("low", 13),
                           ("close", float("nan")), ("comparison_hint", [])):
            obj = json.loads(original)
            obj["rows"][0][key] = value
            self.last.write_text(json.dumps(obj))
            with self.subTest(key=key), self.assertRaises(ValueError):
                history(self.folder, TODAY)

    def test_duplicate_keys_oversize_and_minimum(self):
        self.last.write_text('{"date":1,"date":2}')
        with self.assertRaises(ValueError):
            history(self.folder, TODAY)
        self.last.write_bytes(b"x" * 16385)
        with self.assertRaises(ValueError):
            history(self.folder, TODAY)
        self.last.unlink()
        with self.assertRaises(ValueError):
            history(self.folder, TODAY)

    def test_cli_preserves_existing_output_on_invalid_input(self):
        output = self.folder.parent / "history.json"
        output.write_text("previous")
        self.last.write_text("bad")
        with patch("sys.argv", ["export", "--archive-dir", str(self.folder), "--output", str(output)]):
            with self.assertRaises(SystemExit) as exc:
                main()
        self.assertEqual(exc.exception.code, 2)
        self.assertEqual(output.read_text(), "previous")

    def test_cli_success_and_git_destination_refusal(self):
        output = self.folder.parent / "history.json"
        with patch("sys.argv", ["export", "--archive-dir", str(self.folder), "--output", str(output)]):
            main()
            self.assertEqual(json.loads(output.read_text()), history(self.folder, TODAY))
        git = self.folder.parent / "checkout"
        git.mkdir()
        (git / ".git").touch()
        with patch("sys.argv", ["export", "--archive-dir", str(self.folder), "--output", str(git / "data.json")]):
            with self.assertRaises(SystemExit):
                main()
        self.assertFalse((git / "data.json").exists())

    def test_cli_refuses_symlink_output(self):
        target = self.folder.parent / "existing.json"
        target.write_text("previous")
        link = self.folder.parent / "alias.json"
        link.symlink_to(target)
        with patch("sys.argv", ["export", "--archive-dir", str(self.folder), "--output", str(link)]):
            with self.assertRaises(SystemExit) as exc:
                main()
            self.assertEqual(exc.exception.code, 2)
        self.assertTrue(link.is_symlink())
        self.assertEqual(target.read_text(), "previous")

    def test_cli_refuses_archive_as_output(self):
        before = self.last.read_bytes()
        with patch("sys.argv", ["export", "--archive-dir", str(self.folder), "--output", str(self.last)]):
            with self.assertRaises(SystemExit):
                main()
        self.assertEqual(self.last.read_bytes(), before)


if __name__ == "__main__":
    unittest.main()
