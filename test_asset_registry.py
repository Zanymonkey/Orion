import json
import csv
import io
from datetime import date
import pathlib
import tempfile
import unittest
from unittest.mock import patch
import asset_registry as registry


def sample():
    return {"fields": ["cik", "name", "ticker", "exchange"], "data": [[1, "Example", "EX", "X"], [1, "Example", "EX", "X"], [1, "Example", "EX", "Y"], [2, "Other", None, "X"]]}


class RegistryTests(unittest.TestCase):
    def test_identity_dedup_and_distinct_markets(self):
        self.assertEqual(registry.transform(sample()), [dict(cik=1, name="Example", ticker="EX", market="X"), dict(cik=1, name="Example", ticker="EX", market="Y")])

    def test_distinct_names_not_silently_discarded(self):
        data = sample()
        data["data"].append([1, "Alias", "EX", "X"])
        expected = registry.transform(data)
        self.assertEqual(len(expected), 3)
        self.assertEqual({a["name"] for a in expected if a["market"] == "X"}, {"Example", "Alias"})
        data["data"].reverse()
        self.assertCountEqual(registry.transform(data), expected)

    def test_invalid_rows(self):
        for row in ([1, "Example"], [True, "Example", "EX", "X"], [1.5, "Example", "EX", "X"], [1, " ", "EX", "X"], [1, "a\n", "EX", "X"], [1, "a\u202e", "EX", "X"], [1, "😀" * 151, "EX", "X"], [1, "Example", "T" * 65, "X"], [1, "Example", "EX", "X" * 101], [10**10, "Example", "EX", "X"]):
            data = sample()
            data["data"] = [row]
            with self.subTest(row=row), self.assertRaises(ValueError):
                registry.transform(data)

    def test_checkout_and_symlink_rejected_before_network(self):
        with tempfile.TemporaryDirectory() as root, patch.object(registry.urllib.request, "build_opener") as fetch:
            folder = pathlib.Path(root)
            (folder / "repo").mkdir()
            (folder / "repo" / ".git").touch()
            (folder / "alias").symlink_to(folder / "repo", target_is_directory=True)
            for path in (registry.REPO / "data/assets.json", folder / "alias/out.json"):
                with self.assertRaises(ValueError):
                    registry.export(path, "test@example.invalid")
            fetch.assert_not_called()

    def test_missing_contact_before_network(self):
        with tempfile.TemporaryDirectory() as root, patch.object(registry.urllib.request, "build_opener") as fetch:
            with self.assertRaises(ValueError):
                registry.export(pathlib.Path(root) / "out.json", "")
            fetch.assert_not_called()

    def test_atomic_export_and_no_contact_in_output(self):
        with tempfile.TemporaryDirectory() as root, patch.object(registry.urllib.request, "build_opener") as fetch:
            out = pathlib.Path(root) / "out.json"
            response = fetch.return_value.open.return_value.__enter__.return_value
            response.read.return_value = json.dumps(sample()).encode()
            self.assertEqual(registry.export(out, "test@example.invalid"), 2)
            self.assertIsInstance(fetch.call_args.args[0], registry.NoRedirect)
            saved = out.read_bytes()
            self.assertNotIn(b"example.invalid", saved)
            self.assertEqual(len(json.loads(saved)["assets"]), 2)
            with patch.object(registry, "MAX_EXPORT_BYTES", 10):
                with self.assertRaises(ValueError):
                    registry.export(out, "test@example.invalid")
            response.read.return_value = b"x" * (registry.MAX_BYTES + 1)
            with self.assertRaises(ValueError):
                registry.export(out, "test@example.invalid")
            self.assertEqual(out.read_bytes(), saved)
            self.assertEqual(list(pathlib.Path(root).iterdir()), [out])

    def test_unsafe_destinations_rejected_before_network(self):
        with tempfile.TemporaryDirectory() as root, patch.object(registry.urllib.request, "build_opener") as fetch:
            folder = pathlib.Path(root)
            target = folder / "previous.json"
            target.write_bytes(b"previous")
            for destination in (target, folder / "absent.json"):
                link = folder / "alias.json"
                link.symlink_to(destination)
                with self.assertRaises(ValueError):
                    registry.export(link, "test@example.invalid")
                self.assertTrue(link.is_symlink())
                link.unlink()
            with self.assertRaises(ValueError):
                registry.export(folder, "test@example.invalid")
            fetch.assert_not_called()
            self.assertEqual(target.read_bytes(), b"previous")
            self.assertFalse((folder / "absent.json").exists())

    def test_output_changed_during_collection_rejected(self):
        with tempfile.TemporaryDirectory() as root, patch.object(registry.urllib.request, "build_opener") as fetch:
            folder = pathlib.Path(root)
            target = folder / "previous.json"
            target.write_bytes(b"previous")
            out = folder / "new.json"
            def changed(_size):
                out.symlink_to(target)
                return json.dumps(sample()).encode()
            fetch.return_value.open.return_value.__enter__.return_value.read.side_effect = changed
            with self.assertRaises(ValueError):
                registry.export(out, "test@example.invalid")
            self.assertEqual(target.read_bytes(), b"previous")
            self.assertTrue(out.is_symlink())

    def test_failed_sync_or_replace_preserves_previous(self):
        with tempfile.TemporaryDirectory() as root, patch.object(registry.urllib.request, "build_opener") as fetch:
            folder = pathlib.Path(root)
            target = folder / "previous.json"
            target.write_bytes(b"previous")
            fetch.return_value.open.return_value.__enter__.return_value.read.return_value = json.dumps(sample()).encode()
            for failure in (patch.object(registry.os, "fsync", side_effect=OSError("test")),
                            patch.object(pathlib.Path, "replace", side_effect=OSError("test"))):
                with failure, self.assertRaises(OSError):
                    registry.export(target, "test@example.invalid")
                self.assertEqual(target.read_bytes(), b"previous")
                self.assertEqual(list(folder.iterdir()), [target])

    def test_entry_limit_rejects_without_truncating(self):
        with patch.object(registry, "MAX_ENTRIES", 2):
            self.assertEqual(len(registry.transform(sample())), 2)
            data = sample()
            data["data"].append([3, "Third", "TH", "X"])
            with self.assertRaises(ValueError):
                registry.transform(data)

    def test_redirect_is_not_followed(self):
        handler = registry.NoRedirect()
        req = registry.urllib.request.Request(registry.URL)
        for code in (301, 302, 303, 307, 308):
            with self.subTest(code=code):
                self.assertIsNone(handler.redirect_request(req, None, code, "redirect", {}, "https://example.invalid/"))

    
def twse_fixture(*rows):
    stream = io.StringIO(newline="")
    writer = csv.writer(stream)
    writer.writerow(registry.collect_twse.HEADER)
    for roc, code, name in rows:
        writer.writerow([roc, code, name, "1", "2", "10", "20", "9", "15", "1", "2"])
    return stream.getvalue().encode("utf-8")


class TwseRegistryTests(unittest.TestCase):
    today = date(2026, 12, 18)

    def test_identity_only_and_leading_zero(self):
        raw = twse_fixture(("1151217", "2330", "台積電"), ("1151217", "0050", "Synthetic ETF"))
        day, assets = registry.twse_identities(raw, self.today)
        self.assertEqual(day, date(2026, 12, 17))
        self.assertEqual(assets, [
            dict(name="Synthetic ETF", ticker="0050", market="XTAI"),
            dict(name="台積電", ticker="2330", market="XTAI")])
        self.assertNotIn("currency", assets[0])

    def test_refuse_malformed_or_ambiguous_snapshot(self):
        good = ("1151217", "2330", "Example")
        for rows in ((), (good, good), (good, ("1151218", "0050", "Other")),
                     (("1151219", "2330", "Example"),), (("1060522", "2330", "Example"),),
                     (("1150230", "2330", "Example"),), (("1151217", "50", "Example"),),
                     (("1151217", "2330", "bad" + chr(10) + "name"),), (("1151217", "2330", ""),)):
            with self.subTest(rows=rows), self.assertRaises(ValueError):
                registry.twse_identities(twse_fixture(*rows), self.today)
        with self.assertRaises(ValueError):
            registry.twse_identities(b"not csv", self.today)
        with patch.object(registry.collect_twse, "MAX_BYTES", 1), self.assertRaises(ValueError):
            registry.twse_identities(twse_fixture(good), self.today)
        with patch.object(registry, "MAX_ENTRIES", 1), self.assertRaises(ValueError):
            registry.twse_identities(twse_fixture(good, ("1151217", "0050", "Other")), self.today)

    def test_private_export_and_provenance(self):
        raw = twse_fixture(("1151217", "0050", "Synthetic ETF"))
        with tempfile.TemporaryDirectory() as root, patch.object(registry.collect_twse, "fetch", return_value=raw) as fetch, patch.object(registry.collect_twse, "taipei_today", return_value=self.today):
            out = pathlib.Path(root) / "registry.json"
            self.assertEqual(registry.export_twse(out), 1)
            fetch.assert_called_once_with()
            saved = out.read_bytes()
            payload = json.loads(saved)
            self.assertEqual(payload["assets"], [dict(name="Synthetic ETF", ticker="0050", market="XTAI")])
            self.assertIn("2026-12-17", payload["source"])
            self.assertIn(registry.sha256(raw).hexdigest(), payload["source"])
            self.assertIn("11549", payload["source"])
            fetch.return_value = b"invalid"
            with self.assertRaises(ValueError):
                registry.export_twse(out)
            self.assertEqual(out.read_bytes(), saved)
            self.assertEqual(list(pathlib.Path(root).iterdir()), [out])

    def test_refuse_older_and_conflicting_same_session(self):
        newest = twse_fixture(("1151218", "0050", "Synthetic ETF"))
        with tempfile.TemporaryDirectory() as root:
            out = pathlib.Path(root) / "registry.json"
            self.assertEqual(registry.write_twse_snapshot(out, out, newest, self.today), 1)
            saved = out.read_bytes()
            for raw in (twse_fixture(("1151217", "0050", "Synthetic ETF")),
                        twse_fixture(("1151218", "0050", "Changed"))):
                with self.subTest(raw=raw), self.assertRaises(ValueError):
                    registry.write_twse_snapshot(out, out, raw, self.today)
                self.assertEqual(out.read_bytes(), saved)
            self.assertEqual(registry.write_twse_snapshot(out, out, newest, self.today), 1)
            self.assertEqual(json.loads(out.read_bytes())["source"], json.loads(saved)["source"])

    def test_newer_session_replaces_registry(self):
        with tempfile.TemporaryDirectory() as root:
            out = pathlib.Path(root) / "registry.json"
            for day in ("1151217", "1151218"):
                raw = twse_fixture((day, "0050", "Synthetic ETF"))
                self.assertEqual(registry.write_twse_snapshot(out, out, raw, self.today), 1)
            self.assertIn("session 2026-12-18", json.loads(out.read_bytes())["source"])

    def test_invalid_prior_twse_provenance_preserved(self):
        raw = twse_fixture(("1151218", "0050", "Synthetic ETF"))
        with tempfile.TemporaryDirectory() as root:
            out = pathlib.Path(root) / "registry.json"
            saved = json.dumps({"source": "TWSE dataset 11549 | invalid"}).encode()
            out.write_bytes(saved)
            with self.assertRaises(ValueError):
                registry.write_twse_snapshot(out, out, raw, self.today)
            self.assertEqual(out.read_bytes(), saved)

    def test_refuse_checkout_before_network(self):
        with tempfile.TemporaryDirectory() as root, patch.object(registry.collect_twse, "fetch") as fetch:
            folder = pathlib.Path(root)
            (folder / ".git").symlink_to(folder / "missing")
            for output in (registry.REPO / "data/assets.json", folder / "registry.json"):
                with self.assertRaises(ValueError):
                    registry.export_twse(output)
            fetch.assert_not_called()


class TwseBundleTests(unittest.TestCase):
    today = date(2026, 12, 18)
    raw = twse_fixture(("1151217", "2330", "Synthetic A"),
                       ("1151217", "2317", "Synthetic B"),
                       ("1151217", "0050", "Synthetic ETF"))

    def test_one_fetch_shared_provenance_and_replay(self):
        with tempfile.TemporaryDirectory() as root, patch.object(registry.collect_twse, "fetch", return_value=self.raw) as fetch, patch.object(registry.collect_twse, "taipei_today", return_value=self.today):
            out, directory = pathlib.Path(root) / "registry.json", pathlib.Path(root) / "archives"
            report = registry.collect_twse_bundle(out, directory)
            fetch.assert_called_once_with()
            self.assertEqual(report["status"], "ok")
            self.assertEqual(report["registry"], dict(
                status="exported", identities=3, date="2026-12-17",
                session_age_days=1, session_status="prior_session_calendar_unknown",
                csv_sha256=registry.sha256(self.raw).hexdigest()))
            payload = json.loads(out.read_bytes())
            self.assertIn("0050", [row["ticker"] for row in payload["assets"]])
            self.assertTrue(all(set(row) == {"name", "ticker", "market"} for row in payload["assets"]))
            archives = sorted(directory.glob("*.json"))
            self.assertEqual(len(archives), 2)
            before = [p.read_bytes() for p in archives]
            for content in before:
                self.assertIn(json.loads(content)["source"]["csv_sha256"], payload["source"])
            replay = registry.collect_twse_bundle(out, directory)
            self.assertEqual(replay["status"], "ok")
            self.assertTrue(all(row["status"] == "already_archived" for row in replay["pilots"]))
            self.assertEqual([p.read_bytes() for p in archives], before)
            self.assertEqual(fetch.call_count, 2)

    def test_partial_failures_keep_previous_outputs_and_other_results(self):
        with tempfile.TemporaryDirectory() as root, patch.object(registry.collect_twse, "fetch", return_value=self.raw), patch.object(registry.collect_twse, "taipei_today", return_value=self.today):
            out, directory = pathlib.Path(root) / "registry.json", pathlib.Path(root) / "archives"
            out.write_bytes(b"previous")
            with patch.object(registry, "MAX_EXPORT_BYTES", 1):
                report = registry.collect_twse_bundle(out, directory)
            self.assertEqual(report["status"], "partial")
            self.assertEqual(report["registry"]["status"], "refused")
            self.assertEqual(out.read_bytes(), b"previous")
            self.assertTrue(all(row["status"] == "archived" for row in report["pilots"]))
            conflict = directory / "twse-2317-v3-2026-12-17.json"
            conflict.write_bytes(b"previous archive")
            report = registry.collect_twse_bundle(out, directory)
            self.assertEqual(report["status"], "partial")
            self.assertEqual(report["registry"]["status"], "exported")
            self.assertEqual({row["code"]: row["status"] for row in report["pilots"]},
                             {"2317": "refused", "2330": "already_archived"})
            self.assertEqual(conflict.read_bytes(), b"previous archive")

    def test_older_snapshot_preserves_registry_and_archives_pilots(self):
        with tempfile.TemporaryDirectory() as root, patch.object(registry.collect_twse, "fetch", return_value=self.raw) as fetch, patch.object(registry.collect_twse, "taipei_today", return_value=self.today):
            out, directory = pathlib.Path(root) / "registry.json", pathlib.Path(root) / "archives"
            newer = twse_fixture(("1151218", "0050", "Synthetic ETF"))
            registry.write_twse_snapshot(out, out, newer, self.today)
            saved = out.read_bytes()
            report = registry.collect_twse_bundle(out, directory)
            fetch.assert_called_once_with()
            self.assertEqual(report["status"], "partial")
            self.assertEqual(report["registry"]["status"], "refused")
            self.assertEqual(out.read_bytes(), saved)
            self.assertTrue(all(row["status"] == "archived" for row in report["pilots"]))

    def test_registry_report_distinguishes_planned_closure_and_stale_session(self):
        raw = twse_fixture(("1151224", "2330", "Synthetic A"),
                           ("1151224", "2317", "Synthetic B"))
        with tempfile.TemporaryDirectory() as root, patch.object(registry.collect_twse, "fetch", return_value=raw) as fetch:
            out, directory = pathlib.Path(root) / "registry.json", pathlib.Path(root) / "archives"
            for today, expected in ((date(2026, 12, 24), "same_day"),
                                    (date(2026, 12, 25), "last_planned_session_on_closure"),
                                    (date(2026, 12, 28), "prior_session_on_planned_trading_day")):
                with self.subTest(today=today), patch.object(registry.collect_twse, "taipei_today", return_value=today):
                    result = registry.collect_twse_bundle(out, directory)
                    self.assertEqual(result["status"], "ok")
                    meta = result["registry"]
                    self.assertEqual(meta["date"], "2026-12-24")
                    self.assertEqual(meta["session_age_days"], (today - date(2026, 12, 24)).days)
                    self.assertEqual(meta["session_status"], expected)
                    self.assertEqual(meta["csv_sha256"], registry.sha256(raw).hexdigest())
                    self.assertTrue(all(p["csv_sha256"] == meta["csv_sha256"] for p in result["pilots"]))
            self.assertEqual(fetch.call_count, 3)

    def test_ambiguous_or_excessively_nested_prior_registry_isolated(self):
        bad_inputs = (b'{"source":"TWSE dataset 11549 | invalid","source":"other"}',
                      b'{"assets":[{"ticker":"A","ticker":"B"}]}',
                      b'{"assets":' + b'[' * 40 + b'0' + b']' * 40 + b'}',
                      b'{"assets":' + b'[' * 5000 + b'0' + b']' * 5000 + b'}')
        for previous in bad_inputs:
            with self.subTest(length=len(previous)), tempfile.TemporaryDirectory() as root, patch.object(registry.collect_twse, "fetch", return_value=self.raw) as fetch, patch.object(registry.collect_twse, "taipei_today", return_value=self.today):
                out, directory = pathlib.Path(root) / "registry.json", pathlib.Path(root) / "archives"
                out.write_bytes(previous)
                report = registry.collect_twse_bundle(out, directory)
                fetch.assert_called_once_with()
                self.assertEqual(report["status"], "partial")
                self.assertEqual(report["registry"]["status"], "refused")
                self.assertEqual(out.read_bytes(), previous)
                self.assertTrue(all(p["status"] == "archived" for p in report["pilots"]))
                self.assertEqual(len(list(directory.glob("*.json"))), 2)

    def test_previous_registry_brackets_inside_strings_do_not_count_as_depth(self):
        with tempfile.TemporaryDirectory() as root:
            out = pathlib.Path(root) / "registry.json"
            out.write_text(json.dumps({"note": '[{"' * 100}), encoding="utf-8")
            self.assertEqual(registry.write_twse_snapshot(out, out, self.raw, self.today), 3)

    def test_unsafe_or_overlapping_paths_rejected_before_fetch(self):
        with tempfile.TemporaryDirectory() as root, patch.object(registry.collect_twse, "fetch") as fetch:
            folder = pathlib.Path(root)
            directory = folder / "archives"
            for out, target in ((directory / "registry.json", directory),
                                (directory, directory),
                                (folder / "parent.json", folder / "parent.json" / "archives"),
                                (folder / "twse-v3-2026-12-17.json", directory),
                                (registry.REPO / "registry.json", directory),
                                (folder / "registry.json", registry.REPO / "archives")):
                with self.subTest(out=out, target=target), self.assertRaises(ValueError):
                    registry.collect_twse_bundle(out, target)
            fetch.assert_not_called()
            self.assertEqual(list(folder.iterdir()), [])

    def test_cli_partial_returns_nonzero_and_only_metadata(self):
        with tempfile.TemporaryDirectory() as root, patch.object(registry.collect_twse, "fetch", return_value=twse_fixture(("1151217", "2330", "Synthetic A"))), patch.object(registry.collect_twse, "taipei_today", return_value=self.today):
            out, directory = pathlib.Path(root) / "registry.json", pathlib.Path(root) / "archives"
            with patch("sys.argv", ["registry", "--twse", "--output", str(out), "--archive-dir", str(directory)]), patch("sys.stdout", io.StringIO()) as stdout:
                with self.assertRaises(SystemExit) as exc:
                    registry.main()
                self.assertEqual(exc.exception.code, 2)
            report = json.loads(stdout.getvalue())
            self.assertEqual(report["status"], "partial")
            self.assertEqual(report["registry"]["identities"], 1)
            self.assertNotIn("Synthetic", stdout.getvalue())
            self.assertNotIn(str(out), stdout.getvalue())
            self.assertNotIn('"close"', stdout.getvalue())


if __name__ == "__main__":
    unittest.main()
