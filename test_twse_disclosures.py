import csv
import datetime as dt
import io
import unittest
from urllib.error import URLError

from collector import collect
from twse_disclosures import CATALOG, HEADER, SOURCE, URL, parse

NOW = dt.datetime(2026, 12, 14, 17, tzinfo=dt.timezone.utc)
ROW = ("1151214", "1151214", "153544", "2330", "Private name fixture",
       "Unpublished subject fixture", "第10款", "1151214", "Private description fixture")


def fixture(*rows):
    buf = io.StringIO(newline="")
    writer = csv.writer(buf)
    writer.writerow(HEADER)
    writer.writerows(rows)
    return buf.getvalue().encode("utf-8-sig")


class DisclosuresTests(unittest.TestCase):
    def test_selects_pilot_without_publishing_source_text(self):
        other = ROW[:3] + ("1111",) + ROW[4:]
        notices, date = parse(fixture(ROW, ROW, other), NOW)
        self.assertEqual(date, "2026-12-14")
        self.assertEqual(len(notices), 1)
        self.assertEqual(notices[0]["published"], "2026-12-14T07:35:44+00:00")
        self.assertEqual(notices[0]["url"], CATALOG)
        self.assertEqual(notices[0]["status"], "unreviewed")
        self.assertEqual(notices[0]["source"], SOURCE)
        self.assertTrue(notices[0]["title"].endswith("(clause 10)"))
        self.assertNotIn("fixture", repr(notices))

    def test_no_pilot_disclosure_is_valid_not_news(self):
        other = ROW[:3] + ("1111",) + ROW[4:]
        self.assertEqual(parse(fixture(other), NOW), ([], "2026-12-14"))

    def test_unknown_edition_and_future_announcement_rejected(self):
        future = (ROW[0], "1151215", "020000") + ROW[3:]
        stale = ("1151210",) + ROW[1:]
        for raw in (b"<html>not a CSV</html>", fixture(), fixture(future), fixture(stale)):
            with self.subTest(raw=raw[:12]), self.assertRaises(ValueError):
                parse(raw, NOW)

    def test_network_failure_does_not_remove_existing_notice(self):
        prev = collect({}, NOW, lambda _: fixture(ROW), {SOURCE: URL})
        def down(_):
            raise URLError("unavailable")
        result = collect(prev, NOW + dt.timedelta(hours=1), down, {SOURCE: URL})
        self.assertFalse(result["sources"][SOURCE]["ok"])
        self.assertEqual(prev["items"], result["items"])
        self.assertEqual(result["sources"][SOURCE]["last_ok_at"], NOW.isoformat())


class TpexCoverageTests(unittest.TestCase):
    def test_only_dated_aggregate_and_no_article(self):
        from unittest.mock import patch
        from twse_disclosures import TPEX_CATALOG, TPEX_URL
        other = ROW[:3] + ("1111",) + ROW[4:]
        calls = []
        def retrieve(url):
            calls.append(url)
            if url == URL:
                return fixture(ROW)
            self.assertEqual(url, TPEX_URL)
            return fixture(ROW, ROW, other)
        with patch("collector.SOURCES", {SOURCE: URL}):
            snapshot = collect({}, NOW, retrieve)
        self.assertEqual(calls, [URL, TPEX_URL])
        self.assertEqual(len(snapshot["items"]), 1)
        self.assertEqual(list(snapshot["sources"]), [SOURCE])
        otc = snapshot["tpex_coverage"]
        self.assertEqual(otc["distinct_issuer_codes"], 2)
        self.assertEqual(otc["edition_date"], "2026-12-14")
        self.assertEqual(otc["url"], TPEX_CATALOG)
        self.assertIn("2015", otc["attribution"])
        self.assertIn("Important daily information for OTC companies", otc["attribution"])
        self.assertEqual(otc["last_ok_at"], NOW.isoformat())
        self.assertTrue(otc["ok"])
        self.assertNotIn("fixture", repr(otc))
        self.assertNotIn("1111", repr(otc))

    def test_failure_retains_last_valid_count_and_recovers(self):
        from http.client import IncompleteRead
        from collector import collect_tpex
        seed = collect_tpex({}, NOW, lambda _: fixture(ROW))
        later = NOW + dt.timedelta(hours=1)
        previous_day = ("1151213",) + ROW[1:]
        tomorrow = ("1151216",) + ROW[1:]
        malformed_code = ROW[:3] + ("private name",) + ROW[4:]
        for raw in (fixture(), b"<html>not CSV</html>", fixture(previous_day),
                    fixture(tomorrow), fixture(ROW, previous_day),
                    fixture(malformed_code), b"x" * 4_000_001, IncompleteRead(b"")):
            def retrieve(_):
                if isinstance(raw, Exception):
                    raise raw
                return raw
            with self.subTest(case=type(raw).__name__, start=str(raw)[:18]):
                failed = collect_tpex(seed, later, retrieve)
                self.assertEqual(failed, dict(seed, ok=False))
        recovered = collect_tpex(failed, later, lambda _: fixture(ROW))
        self.assertEqual(recovered, dict(seed, last_ok_at=later.isoformat()))

    def test_invalid_cached_coverage_is_not_forwarded(self):
        from collector import collect_tpex
        def unavailable(_):
            raise TimeoutError
        previous = {"last_ok_at": "private text", "edition_date": "bad",
                    "distinct_issuer_codes": 3, "raw": "never copied"}
        result = collect_tpex(previous, NOW, unavailable)
        self.assertEqual(set(result), {"ok", "url", "license", "attribution"})
        self.assertFalse(result["ok"])

    def test_aggregate_cannot_turn_news_outage_into_success(self):
        import json
        from pathlib import Path
        from tempfile import TemporaryDirectory
        from unittest.mock import patch
        from collector import run
        from twse_disclosures import TPEX_URL
        def retrieve(url):
            if url == TPEX_URL:
                return fixture(ROW)
            raise TimeoutError
        with TemporaryDirectory() as folder, patch("collector.SOURCES", {SOURCE: URL}):
            path = Path(folder) / "radar.json"
            self.assertFalse(run(path, NOW, retrieve))
            data = json.loads(path.read_text())
        self.assertTrue(data["tpex_coverage"]["ok"])
        self.assertFalse(data["sources"][SOURCE]["ok"])
        self.assertEqual(data["items"], [])
