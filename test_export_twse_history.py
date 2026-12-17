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

    def test_archive_directory_rejects_git_and_symlink(self):
        from export_twse_history import read_archive_bars
        link = self.folder.parent / "archive-link"
        link.symlink_to(self.folder, target_is_directory=True)
        with self.assertRaises(ValueError):
            read_archive_bars(link, TODAY)
        output = self.folder.parent / "link-output.json"
        with patch("sys.argv", ["export", "--archive-dir", str(link), "--output", str(output)]):
            with self.assertRaises(SystemExit) as exc:
                main()
            self.assertEqual(exc.exception.code, 2)
        self.assertFalse(output.exists())
        with patch("export_twse_history.REPO", self.folder.parent):
            with self.assertRaises(ValueError):
                read_archive_bars(self.folder, TODAY)
        marker = self.folder / ".git"
        marker.mkdir()
        with self.assertRaises(ValueError):
            read_archive_bars(self.folder, TODAY)

    def test_inspect_both_pilots_read_only(self):
        import io
        before = {p.name: p.read_bytes() for p in self.folder.iterdir()}
        with patch("sys.argv", ["export", "--archive-dir", str(self.folder), "--inspect"]), \
                patch("sys.stdout", new_callable=io.StringIO) as output, \
                patch("collect_twse.fetch") as fetch, \
                patch("export_twse_history.write_private_output") as write:
            main()
        fetch.assert_not_called()
        write.assert_not_called()
        self.assertEqual(json.loads(output.getvalue()), {"pilots": [
            dict(code="2317", status="empty", sessions=0, sessions_missing=15,
                 first_date=None, last_date=None),
            dict(code="2330", status="ready", sessions=15, sessions_missing=0,
                 first_date=str(TODAY - timedelta(days=28)), last_date=str(TODAY))]})
        self.assertEqual({p.name: p.read_bytes() for p in self.folder.iterdir()}, before)

    def test_inspect_insufficient_selection_and_conflict(self):
        import io
        self.last.unlink()
        with patch("sys.argv", ["export", "--archive-dir", str(self.folder), "--inspect",
                                "--code", "2330"]), patch("sys.stdout", new_callable=io.StringIO) as output:
            main()
        report = json.loads(output.getvalue())["pilots"]
        self.assertEqual(len(report), 1)
        self.assertEqual((report[0]["status"], report[0]["sessions_missing"]), ("insufficient", 1))
        with self.assertRaises(ValueError):
            history(self.folder, TODAY)
        with patch("sys.argv", ["export", "--archive-dir", str(self.folder), "--inspect",
                                "--output", str(self.last)]), self.assertRaises(SystemExit) as exc:
            main()
        self.assertEqual(exc.exception.code, 2)
        self.assertFalse(self.last.exists())

    def test_inspect_invalid_pilot_isolated_and_no_paths(self):
        import io
        self.last.write_text("invalid")
        with patch("sys.argv", ["export", "--archive-dir", str(self.folder), "--inspect"]), \
                patch("sys.stdout", new_callable=io.StringIO) as output:
            with self.assertRaises(SystemExit) as exc:
                main()
        self.assertEqual(exc.exception.code, 2)
        report = json.loads(output.getvalue())["pilots"]
        self.assertEqual(report[0]["status"], "empty")
        self.assertEqual(report[1], dict(code="2330", status="refused", error_type="JSONDecodeError"))
        self.assertNotIn(str(self.folder), output.getvalue())

    def test_inspect_refuses_broken_git_marker(self):
        from export_twse_history import inspect_archives
        (self.folder / ".git").symlink_to(self.folder / "nonexistent")
        reports = inspect_archives(self.folder, TODAY, ["2317", "2330"])
        self.assertTrue(all(item["status"] == "refused" for item in reports))

    def test_python_ci_covers_twse_dependencies(self):
        from pathlib import Path
        workflow = (Path(__file__).resolve().parent / ".github/workflows/tests.yml").read_text(encoding="utf-8")
        paths = {line.strip()[2:] for line in workflow.splitlines() if line.startswith("      - ")}
        self.assertTrue({"merge_twse_history.py", "export_twse_history.py", "collect_twse.py",
                         "test_collect_twse.py", "twse_calendar.py", "test_twse_calendar.py",
                         "test_export_twse_history.py"}.issubset(paths))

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


class MergeHistoryTests(unittest.TestCase):
    def setUp(self):
        HistoryTests.setUp(self)
        self.a = self.folder.parent / "a.json"
        self.b = self.folder.parent / "b.json"
        self.out = self.folder.parent / "merged.json"
        self.first = history(self.folder, TODAY)
        self.second = json.loads(json.dumps(self.first))
        # Android writer emits floating point OHLC and can omit terminal newline.
        # Distinct earlier date and overlap, still 15 ascending sessions.
        self.second["bars"] = [dict(self.first["bars"][0],
                                    date=str(TODAY - timedelta(days=29)))] + self.second["bars"][1:]
        for row in self.second["bars"]:
            for key in ("open", "high", "low", "close"):
                row[key] = float(row[key])
        self.save_inputs()

    def save_inputs(self):
        self.a.write_text(json.dumps(self.first), encoding="utf-8")
        self.b.write_text(json.dumps(self.second), encoding="utf-8")

    def test_merge_overlap_order_and_both_pilots(self):
        from merge_twse_history import merge
        for code in ("2330", "2317"):
            self.first["symbol"] = self.second["symbol"] = "XTAI:" + code
            self.save_inputs()
            data = merge([self.a, self.b], code, TODAY)
            self.assertEqual(data, merge([self.b, self.a], code, TODAY))
            self.assertEqual(len(data["bars"]), 16)
            self.assertEqual(data["bars"][0]["date"], str(TODAY - timedelta(days=29)))
            self.assertEqual(data["bars"][-1]["csv_sha256"], "a" * 64)
            self.assertFalse(data["adjusted"])
            self.assertNotIn("price_basis", data)

    def test_merge_refuses_conflicts_in_price_hash_or_hint(self):
        from merge_twse_history import merge
        for key, value in (("close", 10), ("csv_sha256", "b" * 64),
                           ("comparison_hint", "unknown")):
            original = self.second["bars"][-1][key]
            self.second["bars"][-1][key] = value
            self.save_inputs()
            with self.subTest(key=key), self.assertRaisesRegex(ValueError, "conflictuelle"):
                merge([self.a, self.b], "2330", TODAY)
            self.second["bars"][-1][key] = original

    def test_merge_rejects_lossy_integer_conversion(self):
        from merge_twse_history import merge
        self.second["bars"][-1].update(open=9007199254740993, high=9007199254740993,
                                       low=9007199254740993, close=9007199254740993)
        self.save_inputs()
        with self.assertRaisesRegex(ValueError, "précision"):
            merge([self.a, self.b], "2330", TODAY)

    def test_merge_refuses_wrong_contract_and_duplicate_dates(self):
        from merge_twse_history import merge
        for key, value in (("currency", "USD"), ("symbol", "XTAI:2317"),
                           ("adjusted", True), ("price_basis", "raw"),
                           ("position", "private")):
            bad = dict(self.second, **{key: value})
            self.b.write_text(json.dumps(bad))
            with self.subTest(key=key), self.assertRaises(ValueError):
                merge([self.a, self.b], "2330", TODAY)
        self.second["bars"][1]["date"] = self.second["bars"][0]["date"]
        self.save_inputs()
        with self.assertRaises(ValueError):
            merge([self.a, self.b], "2330", TODAY)

    def test_merge_cli_preserves_output_and_inputs(self):
        from merge_twse_history import main as merge_main
        argv = ["merge", "--code", "2330", "--input", str(self.a),
                "--input", str(self.b), "--output", str(self.out)]
        original_a = self.a.read_bytes()
        with patch("merge_twse_history.taipei_today", return_value=TODAY), patch("sys.argv", argv):
            merge_main()
            previous = self.out.read_bytes()
            self.assertEqual(len(json.loads(previous)["bars"]), 16)
            self.b.write_text('{"bars": [], "bars": []}')
            with self.assertRaises(SystemExit) as exc:
                merge_main()
            self.assertEqual(exc.exception.code, 2)
            self.assertEqual(self.out.read_bytes(), previous)
        self.assertEqual(self.a.read_bytes(), original_a)
        with patch("sys.argv", argv[:-1] + [str(self.a)]), self.assertRaises(SystemExit):
            merge_main()
        self.assertEqual(self.a.read_bytes(), original_a)

    def test_merge_adds_partial_private_archive(self):
        from merge_twse_history import merge
        for path in self.folder.glob("*.json"):
            if path != self.last:
                path.unlink()
        day = (TODAY - timedelta(days=1)).isoformat()
        obj = json.loads(self.last.read_text())
        obj["date"] = day
        (self.folder / f"twse-v3-{day}.json").write_text(json.dumps(obj))
        # Standalone exports still need 15 sessions.
        with self.assertRaises(ValueError):
            history(self.folder, TODAY)
        data = merge([self.a], "2330", TODAY, archive_dir=self.folder)
        self.assertEqual(len(data["bars"]), 16)
        self.assertTrue(all(type(row[k]) is float for row in data["bars"]
                            for k in ("open", "high", "low", "close")))
        with self.assertRaises(ValueError):
            merge([self.a], "2330", TODAY)
        self.assertEqual(data["bars"][-2]["date"], day)
        self.assertFalse(data["adjusted"])
        self.assertNotIn("price_basis", data)
        self.assertEqual(data["bars"][-2]["csv_sha256"], "a" * 64)
        for path in self.folder.glob("*.json"):
            path.unlink()
        with self.assertRaises(ValueError):
            merge([self.a], "2330", TODAY, archive_dir=self.folder)

    def test_partial_archive_conflict_and_invalid_price_refused(self):
        from merge_twse_history import merge
        obj = json.loads(self.last.read_text())
        obj["rows"][0]["close"] = 10
        self.last.write_text(json.dumps(obj))
        with self.assertRaisesRegex(ValueError, "conflictuelle"):
            merge([self.a], "2330", TODAY, archive_dir=self.folder)
        obj["rows"][0].update(open=9007199254740993, high=9007199254740993,
                              low=9007199254740993, close=9007199254740993)
        self.last.write_text(json.dumps(obj))
        with self.assertRaisesRegex(ValueError, "précision"):
            history(self.folder, TODAY)
        with self.assertRaisesRegex(ValueError, "précision"):
            merge([self.a], "2330", TODAY, archive_dir=self.folder)

    def test_merge_archive_cli_and_destination_guard(self):
        from merge_twse_history import main as merge_main
        argv = ["merge", "--code", "2330", "--input", str(self.a),
                "--archive-dir", str(self.folder), "--output", str(self.out)]
        with patch("merge_twse_history.taipei_today", return_value=TODAY):
            with patch("sys.argv", argv):
                merge_main()
            self.assertEqual(len(json.loads(self.out.read_text())["bars"]), 15)
            bad = self.folder / "result.json"
            with patch("sys.argv", argv[:-1] + [str(bad)]), self.assertRaises(SystemExit):
                merge_main()
            self.assertFalse(bad.exists())

    def test_merge_refuses_invalid_paths(self):
        from merge_twse_history import merge
        link = self.folder.parent / "link.json"
        link.symlink_to(self.a)
        checkout = self.folder.parent / "git"
        checkout.mkdir()
        (checkout / ".git").touch()
        inside = checkout / "history.json"
        inside.write_bytes(self.a.read_bytes())
        for paths in ([self.a, self.a], [self.a, link], [self.a, inside]):
            with self.assertRaises(ValueError):
                merge(paths, "2330", TODAY)


if __name__ == "__main__":
    unittest.main()
